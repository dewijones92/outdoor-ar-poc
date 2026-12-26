#!/usr/bin/env python3
"""Turn a problem recording into a small motion trace that is safe to keep in this public repository.

Only the numbers of the motion are copied. Coordinates, notes, scene names, dates, logs, and pictures stay behind.
"""

from __future__ import annotations

import argparse
import gzip
import json
import pathlib
import re
import sys
import zipfile

TRACES = pathlib.Path(__file__).resolve().parent.parent / "app/src/test/resources/traces/recordings"
TRACE_ENTRY = "sensor_trace.json"
NUMBERS = (
    "dtSeconds",
    "imuYawDeg",
    "imuPitchDeg",
    "arYawDeg",
    "arPitchDeg",
    "posX",
    "posY",
    "posZ",
    "imuQx",
    "imuQy",
    "imuQz",
    "imuQw",
    "arQx",
    "arQy",
    "arQz",
    "arQw",
    "displayRotationDeg",
    "yawNudgeDeg",
)
TRACKING_STATES = ("TRACKING", "PAUSED", "STOPPED", "GYRO_3DOF", "NO_MOTION")
NAME = re.compile(r"[a-z0-9]+(-[a-z0-9]+)*")
LOOKS_LIKE_A_PLACE = re.compile(r"\d+[.,]\d{3,}")
NANOS_PER_SECOND = 1_000_000_000


class NotSafe(ValueError):
    pass


def safe_frame(frame: dict, index: int, first_time: float, first_nanos: int) -> dict:
    state = frame.get("trackingState")
    if state not in TRACKING_STATES:
        raise NotSafe(f"Frame {index} has a tracking state this tool does not know: {state!r}")
    kept = {
        "frame": index,
        "timeSec": round(float(frame["timeSec"]) - first_time, 5),
        "timestampNs": int(frame["timestampNs"]) - first_nanos,
        "trackingState": state,
    }
    for name in NUMBERS:
        if name in frame:
            kept[name] = round(float(frame[name]), 5)
    kept["wasSlerpBlended"] = frame.get("wasSlerpBlended") is True
    return kept


def safe_trace(recorded: dict, says: str, start: float, end: float) -> dict:
    if not says.strip():
        raise NotSafe("Say in your own words what the trace shows")
    if LOOKS_LIKE_A_PLACE.search(says) or '"' in says or "\\" in says:
        raise NotSafe("The description holds something like a coordinate, or a quotation mark")
    frames = []
    first_time = 0.0
    first_nanos = 0
    last_nanos = None
    for frame in recorded["frames"]:
        seconds = float(frame["timeSec"])
        nanos = int(frame["timestampNs"])
        if not start <= seconds <= end or (last_nanos is not None and nanos <= last_nanos):
            continue
        if last_nanos is None:
            first_time = seconds
            first_nanos = nanos
        last_nanos = nanos
        frames.append(safe_frame(frame, len(frames), first_time, first_nanos))
    if len(frames) < 2:
        raise NotSafe("There are fewer than two frames in that part of the recording")
    return {
        "description": says.strip(),
        "fps": max(1, min(120, int(recorded.get("fps", 30)))),
        "frameCount": len(frames),
        "frames": frames,
    }


def read_recording(path: pathlib.Path) -> dict:
    with zipfile.ZipFile(path) as recording:
        return json.loads(recording.read(TRACE_ENTRY))


def write_trace(trace: dict, target: pathlib.Path) -> None:
    target.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(trace, indent=1) + "\n"
    target.write_bytes(gzip.compress(text.encode("utf-8"), mtime=0))


def main(arguments: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("recording", type=pathlib.Path, help="the capture_....zip that somebody sent")
    parser.add_argument("name", help="a short name for the problem, such as tent-slides-left")
    parser.add_argument("--says", required=True, help="what the trace shows, in your own words and without a place")
    parser.add_argument("--from", dest="start", type=float, default=0.0, help="leave out what is before this second")
    parser.add_argument("--to", dest="end", type=float, default=float("inf"), help="leave out what is after it")
    options = parser.parse_args(arguments)
    if not NAME.fullmatch(options.name):
        parser.error("the name may hold small letters, digits and dashes only")
    try:
        trace = safe_trace(read_recording(options.recording), options.says, options.start, options.end)
    except NotSafe as problem:
        print(f"Nothing was written. {problem}.", file=sys.stderr)
        return 1
    target = TRACES / f"{options.name}.json.gz"
    write_trace(trace, target)
    print(f"Wrote {len(trace['frames'])} frames ({target.stat().st_size} bytes) to {target}")
    print("RecordedProblemsReplayTest now replays it. Add a test there for what went wrong, and see it fail first.")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
