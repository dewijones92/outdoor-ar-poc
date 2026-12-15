#!/usr/bin/env python3
"""Render visual CI verification video and jitter diagnostics from Kotlin AR replay output."""

from __future__ import annotations

import argparse
import json
import math
import pathlib
import subprocess
import sys

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np
from PIL import Image, ImageDraw, ImageFont


def quat_to_rot_matrix(qx: float, qy: float, qz: float, qw: float) -> np.ndarray:
    """Return 3x3 worldFromCamera rotation matrix matching RotationMath.toOpenGlViewMatrix inverse."""
    n = math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw)
    if n < 1e-12:
        return np.eye(3, dtype=np.float32)
    x, y, z, w = qx / n, qy / n, qz / n, qw / n
    xx, yy, zz = x * x, y * y, z * z
    xy, xz, yz = x * y, x * z, y * z
    wx, wy, wz = w * x, w * y, w * z
    return np.array(
        [
            [1.0 - 2.0 * (yy + zz), 2.0 * (xy - wz), 2.0 * (xz + wy)],
            [2.0 * (xy + wz), 1.0 - 2.0 * (xx + zz), 2.0 * (yz - wx)],
            [2.0 * (xz - wy), 2.0 * (yz + wx), 1.0 - 2.0 * (xx + yy)],
        ],
        dtype=np.float32,
    )


def build_camera_rays(width: int, height: int, hfov_deg: float, vfov_deg: float) -> np.ndarray:
    """Precompute unit camera-space rays (H*W, 3) looking down -Z with +X right, +Y up."""
    tan_half_h = math.tan(math.radians(hfov_deg) * 0.5)
    tan_half_v = math.tan(math.radians(vfov_deg) * 0.5)
    xs = ((np.arange(width, dtype=np.float32) + 0.5) / width * 2.0 - 1.0) * tan_half_h
    ys = (1.0 - (np.arange(height, dtype=np.float32) + 0.5) / height * 2.0) * tan_half_v
    grid_x, grid_y = np.meshgrid(xs, ys)
    grid_z = -np.ones_like(grid_x)
    rays = np.stack([grid_x, grid_y, grid_z], axis=-1).reshape(-1, 3)
    norms = np.linalg.norm(rays, axis=1, keepdims=True)
    return rays / np.maximum(norms, 1e-8)


def probe_video_duration(video_path: pathlib.Path) -> float:
    out = subprocess.check_output(
        [
            "ffprobe",
            "-v",
            "error",
            "-show_entries",
            "format=duration",
            "-of",
            "default=noprint_wrappers=1:nokey=1",
            str(video_path),
        ],
        text=True,
    ).strip()
    return float(out)


def unwrap_degrees(values: np.ndarray) -> np.ndarray:
    return np.rad2deg(np.unwrap(np.deg2rad(values)))


def wrap_delta_deg(deltas: np.ndarray) -> np.ndarray:
    return (deltas + 180.0) % 360.0 - 180.0


def render_jitter_plot(
    frames: list[dict],
    output_png: pathlib.Path,
) -> dict:
    times = np.array([f["timeSec"] for f in frames], dtype=np.float64)
    yaw_filt = np.array([f["yawDeg"] for f in frames], dtype=np.float64)
    yaw_ar = np.array([f["arYawDeg"] for f in frames], dtype=np.float64)
    yaw_imu = np.array([f["imuYawDeg"] for f in frames], dtype=np.float64)
    pitch_filt = np.array([f["pitchDeg"] for f in frames], dtype=np.float64)
    slerp_flags = np.array([bool(f["wasSlerpBlended"]) for f in frames], dtype=bool)

    filt_step = np.abs(wrap_delta_deg(np.diff(yaw_filt, prepend=yaw_filt[0])))
    ar_step = np.abs(wrap_delta_deg(np.diff(yaw_ar, prepend=yaw_ar[0])))
    imu_step = np.abs(wrap_delta_deg(np.diff(yaw_imu, prepend=yaw_imu[0])))
    phase_diff = np.abs(imu_step - ar_step)

    max_filt_step = float(np.max(filt_step))
    p95_phase_diff = float(np.percentile(phase_diff, 95))
    slerp_count = int(np.sum(slerp_flags))

    plt.style.use("dark_background")
    fig, axes = plt.subplots(3, 1, figsize=(12, 8.5), sharex=True, dpi=140)
    fig.patch.set_facecolor("#0B161C")

    axes[0].set_facecolor("#10212A")
    axes[0].plot(times, unwrap_degrees(yaw_imu), label="Raw IMU Yaw (unwrapped)", color="#FFB74D", alpha=0.75, lw=1.1)
    axes[0].plot(times, unwrap_degrees(yaw_ar), label="Raw ARCore Yaw (unwrapped)", color="#64B5F6", alpha=0.85, lw=1.3)
    axes[0].plot(times, unwrap_degrees(yaw_filt), label="Kotlin Filtered Yaw", color="#56D8C2", lw=1.4, ls="--")
    axes[0].set_ylabel("Yaw (deg)")
    axes[0].set_title(
        f"Pixel 7 Outdoor 63.5s Replay Diagnostics | {len(frames)} frames | "
        f"Slerp Blends: {slerp_count} | Max Step: {max_filt_step:.2f} deg | P95 |IMU-AR| Step: {p95_phase_diff:.2f} deg",
        fontsize=10.5,
        color="#E0F4F1",
    )
    axes[0].legend(loc="upper left", fontsize=8.5)
    axes[0].grid(alpha=0.2)

    axes[1].set_facecolor("#10212A")
    axes[1].plot(times, imu_step, label="|IMU Step| (deg/frame)", color="#FFB74D", alpha=0.65, lw=0.9)
    axes[1].plot(times, ar_step, label="|ARCore Step| (deg/frame)", color="#64B5F6", alpha=0.8, lw=1.0)
    axes[1].plot(times, filt_step, label="|Kotlin Filtered Step|", color="#56D8C2", lw=1.1)
    if slerp_count > 0:
        axes[1].scatter(times[slerp_flags], filt_step[slerp_flags], color="#EF5350", s=16, zorder=5, label="Slerp Blend")
    axes[1].axhline(4.0, color="#EF5350", ls=":", lw=0.9, alpha=0.7, label="Jump Threshold (4.0 deg)")
    axes[1].set_ylabel("Step (deg/frame)")
    axes[1].legend(loc="upper left", fontsize=8.5, ncol=2)
    axes[1].grid(alpha=0.2)

    axes[2].set_facecolor("#10212A")
    axes[2].plot(times, pitch_filt, label="Kotlin Filtered Pitch (deg)", color="#81C784", lw=1.2)
    axes[2].plot(times, phase_diff, label="|IMU Step - ARCore Step| Exposure Lead (deg)", color="#FF8A65", lw=1.0, alpha=0.85)
    axes[2].set_ylabel("Degrees")
    axes[2].set_xlabel("Time (seconds)")
    axes[2].legend(loc="upper left", fontsize=8.5)
    axes[2].grid(alpha=0.2)

    fig.tight_layout()
    output_png.parent.mkdir(parents=True, exist_ok=True)
    fig.savefig(output_png, facecolor=fig.get_facecolor())
    plt.close(fig)

    return {
        "frameCount": len(frames),
        "durationSeconds": float(times[-1] - times[0]),
        "slerpBlendCount": slerp_count,
        "maxFilteredYawStepDeg": max_filt_step,
        "p95ImuArPhaseDiffDeg": p95_phase_diff,
    }


def render_composited_video(
    input_mp4: pathlib.Path,
    frames: list[dict],
    sphere_png: pathlib.Path,
    output_mp4: pathlib.Path,
    out_width: int,
    out_height: int,
    out_fps: int,
    hfov_deg: float,
    vfov_deg: float,
    opacity: float,
    sample_frames_dir: pathlib.Path | None,
) -> dict:
    sphere_img = Image.open(sphere_png).convert("RGBA")
    sphere_arr = np.asarray(sphere_img, dtype=np.float32)
    tex_h, tex_w, _ = sphere_arr.shape
    tex_rgb = sphere_arr[:, :, :3]
    tex_alpha = (sphere_arr[:, :, 3:4] / 255.0) * opacity

    rays_cam = build_camera_rays(out_width, out_height, hfov_deg, vfov_deg)
    trace_times = np.array([f["timeSec"] for f in frames], dtype=np.float64)

    output_mp4.parent.mkdir(parents=True, exist_ok=True)
    if sample_frames_dir is not None:
        sample_frames_dir.mkdir(parents=True, exist_ok=True)

    # Raw Pixel 7 ARCore recording is 640x480 landscape; transpose=1 rotates 90 deg CW into upright portrait.
    decode_cmd = [
        "ffmpeg",
        "-v",
        "error",
        "-noautorotate",
        "-i",
        str(input_mp4),
        "-vf",
        f"fps={out_fps},transpose=1,scale={out_width}:{out_height}",
        "-f",
        "rawvideo",
        "-pix_fmt",
        "rgb24",
        "pipe:1",
    ]
    encode_cmd = [
        "ffmpeg",
        "-y",
        "-v",
        "error",
        "-f",
        "rawvideo",
        "-pix_fmt",
        "rgb24",
        "-s",
        f"{out_width}x{out_height}",
        "-r",
        str(out_fps),
        "-i",
        "pipe:0",
        "-c:v",
        "libx264",
        "-preset",
        "veryfast",
        "-crf",
        "24",
        "-pix_fmt",
        "yuv420p",
        "-movflags",
        "+faststart",
        str(output_mp4),
    ]

    decoder = subprocess.Popen(decode_cmd, stdout=subprocess.PIPE)
    encoder = subprocess.Popen(encode_cmd, stdin=subprocess.PIPE)
    assert decoder.stdout is not None and encoder.stdin is not None

    frame_bytes = out_width * out_height * 3
    font = ImageFont.load_default()
    rendered_frames = 0
    total_overlay_coverage = 0.0
    sample_capture_seconds = {8, 41}
    saved_samples: list[str] = []

    try:
        while True:
            raw = decoder.stdout.read(frame_bytes)
            if len(raw) < frame_bytes:
                break
            t_sec = rendered_frames / float(out_fps)
            idx = int(np.searchsorted(trace_times, t_sec))
            if idx >= len(frames):
                idx = len(frames) - 1
            pose = frames[idx]

            rot = quat_to_rot_matrix(pose["qx"], pose["qy"], pose["qz"], pose["qw"])
            rays_world = rays_cam @ rot.T
            wx = rays_world[:, 0]
            wy = np.clip(rays_world[:, 1], -1.0, 1.0)
            wz = rays_world[:, 2]

            azimuth = np.arctan2(wx, -wz)
            elevation = np.arcsin(wy)
            u = (azimuth / (2.0 * math.pi) + 0.5) % 1.0
            v = np.clip(0.5 - elevation / math.pi, 0.0, 1.0)

            tx = np.minimum((u * tex_w).astype(np.int32), tex_w - 1)
            ty = np.minimum((v * tex_h).astype(np.int32), tex_h - 1)

            ov_rgb = tex_rgb[ty, tx].reshape(out_height, out_width, 3)
            ov_a = tex_alpha[ty, tx].reshape(out_height, out_width, 1)

            total_overlay_coverage += float(np.mean(ov_a > 0.02))

            cam_rgb = np.frombuffer(raw, dtype=np.uint8).reshape(out_height, out_width, 3).astype(np.float32)
            blended = cam_rgb * (1.0 - ov_a) + ov_rgb * ov_a
            out_img = Image.fromarray(np.clip(blended, 0, 255).astype(np.uint8), mode="RGB")

            draw = ImageDraw.Draw(out_img, "RGBA")
            draw.rectangle([8, 8, out_width - 8, 56], fill=(11, 22, 28, 195))
            status_color = (239, 83, 80, 255) if pose["wasSlerpBlended"] else (86, 216, 194, 255)
            draw.ellipse([16, 17, 25, 26], fill=status_color)
            hud_line1 = f"CI AR REPLAY | t={t_sec:5.1f}s | f={pose['frame']:4d} | SLERP={'ON' if pose['wasSlerpBlended'] else 'OFF'}"
            hud_line2 = f"Yaw {pose['yawDeg']:+6.1f} deg | Pitch {pose['pitchDeg']:+5.1f} deg | Roll {pose['rollDeg']:+5.1f} deg"
            draw.text((32, 15), hud_line1, fill=(255, 255, 255, 255), font=font)
            draw.text((16, 35), hud_line2, fill=(224, 244, 241, 255), font=font)

            if sample_frames_dir is not None and rendered_frames % out_fps == 0:
                sec_int = rendered_frames // out_fps
                if sec_int in sample_capture_seconds:
                    sample_path = sample_frames_dir / f"preview_t{sec_int:02d}s.png"
                    out_img.save(sample_path)
                    saved_samples.append(str(sample_path))

            encoder.stdin.write(out_img.tobytes())
            rendered_frames += 1
    finally:
        decoder.stdout.close()
        encoder.stdin.close()
        dec_rc = decoder.wait()
        enc_rc = encoder.wait()

    if dec_rc != 0:
        raise RuntimeError(f"ffmpeg decoder exited with code {dec_rc}")
    if enc_rc != 0:
        raise RuntimeError(f"ffmpeg encoder exited with code {enc_rc}")

    mean_coverage = total_overlay_coverage / max(rendered_frames, 1)
    return {
        "renderedFrames": rendered_frames,
        "meanOverlayCoverage": mean_coverage,
        "savedSamples": saved_samples,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Render full 63.5s AR CI visual verification output.")
    parser.add_argument("--manifest", type=pathlib.Path, default=pathlib.Path("datasets/manifest.json"))
    parser.add_argument("--cache-dir", type=pathlib.Path, default=pathlib.Path("datasets/cache"))
    parser.add_argument("--dataset-id", type=str, default="pixel7_garden_63s")
    parser.add_argument(
        "--filtered-json",
        type=pathlib.Path,
        default=pathlib.Path("app/build/reports/ar-replay/pixel7_garden_63s_filtered.json"),
    )
    parser.add_argument(
        "--sphere-png",
        type=pathlib.Path,
        default=pathlib.Path("app/src/main/assets/sample_garden_sphere.png"),
    )
    parser.add_argument(
        "--output-dir",
        type=pathlib.Path,
        default=pathlib.Path("app/build/reports/ar-replay"),
    )
    parser.add_argument("--width", type=int, default=360)
    parser.add_argument("--height", type=int, default=480)
    parser.add_argument("--fps", type=int, default=15)
    parser.add_argument("--opacity", type=float, default=0.85)
    parser.add_argument("--save-sample-frames", action="store_true")
    args = parser.parse_args()

    manifest = json.loads(args.manifest.read_text(encoding="utf-8"))
    entry = next((item for item in manifest["datasets"] if item["id"] == args.dataset_id), None)
    if entry is None:
        print(f"[error] Dataset {args.dataset_id} not found in {args.manifest}", file=sys.stderr)
        return 2

    input_mp4 = args.cache_dir / entry["fileName"]
    if not input_mp4.is_file():
        print(f"[error] Missing dataset MP4 {input_mp4}. Run tools/fetch_datasets.py first.", file=sys.stderr)
        return 2
    if not args.filtered_json.is_file():
        print(f"[error] Missing Kotlin replay export {args.filtered_json}. Run testDebugUnitTest first.", file=sys.stderr)
        return 2

    replay_doc = json.loads(args.filtered_json.read_text(encoding="utf-8"))
    frames = replay_doc["frames"]
    if len(frames) < 1800:
        raise AssertionError(f"Expected full untrimmed capture (>= 1800 frames), got {len(frames)}")

    jitter_png = args.output_dir / "jitter_report.png"
    output_mp4 = args.output_dir / "ci_ar_output.mp4"
    sample_dir = (args.output_dir / "sample_frames") if args.save_sample_frames else None

    plot_stats = render_jitter_plot(frames, jitter_png)
    render_stats = render_composited_video(
        input_mp4=input_mp4,
        frames=frames,
        sphere_png=args.sphere_png,
        output_mp4=output_mp4,
        out_width=args.width,
        out_height=args.height,
        out_fps=args.fps,
        hfov_deg=float(entry.get("portraitHorizontalFovDeg", 41.5)),
        vfov_deg=float(entry.get("portraitVerticalFovDeg", 67.9)),
        opacity=args.opacity,
        sample_frames_dir=sample_dir,
    )

    # Automated CI output assertions
    if not output_mp4.is_file() or output_mp4.stat().st_size < 500_000:
        raise AssertionError(f"Output video missing or suspiciously small: {output_mp4}")
    if not jitter_png.is_file() or jitter_png.stat().st_size < 20_000:
        raise AssertionError(f"Jitter report PNG missing or suspiciously small: {jitter_png}")

    actual_duration = probe_video_duration(output_mp4)
    expected_duration = float(entry["durationSeconds"])
    if abs(actual_duration - expected_duration) > 2.5:
        raise AssertionError(
            f"Output video duration {actual_duration:.2f}s diverges from expected {expected_duration:.2f}s"
        )
    if render_stats["meanOverlayCoverage"] < 0.005:
        raise AssertionError(
            f"Transparent 360 sphere overlay coverage too low: {render_stats['meanOverlayCoverage']:.4%}"
        )
    if plot_stats["slerpBlendCount"] > 5:
        raise AssertionError(f"Too many false slerp blends on smooth capture: {plot_stats['slerpBlendCount']}")
    if plot_stats["maxFilteredYawStepDeg"] > 8.0:
        raise AssertionError(f"Max filtered yaw step exceeded 8 deg: {plot_stats['maxFilteredYawStepDeg']:.2f}")

    summary = {
        "outputMp4": str(output_mp4),
        "outputMp4Bytes": output_mp4.stat().st_size,
        "outputDurationSec": round(actual_duration, 3),
        "jitterReportPng": str(jitter_png),
        "jitterReportBytes": jitter_png.stat().st_size,
        **plot_stats,
        **render_stats,
    }
    print(json.dumps(summary, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
