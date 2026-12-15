#!/usr/bin/env python3
"""Deterministic generator for app/src/main/assets/sample_garden_sphere.png.

Reads landmark coordinates, labels, and colors from the single canonical manifest
`app/src/main/assets/garden_landmarks.json` so assets, runtime code, and regression
tests never drift out of sync.
"""

import json
import os
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

REPO_ROOT = Path(__file__).resolve().parent.parent
MANIFEST_PATH = REPO_ROOT / "app/src/main/assets/garden_landmarks.json"
OUTPUT_PATH = REPO_ROOT / "app/src/main/assets/sample_garden_sphere.png"

FONT_BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FONT_REG = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"


def hex_to_rgba(hex_color: str, alpha: int = 250) -> tuple[int, int, int, int]:
    cleaned = hex_color.lstrip("#")
    return (
        int(cleaned[0:2], 16),
        int(cleaned[2:4], 16),
        int(cleaned[4:6], 16),
        alpha,
    )


def az_el_to_xy(az_deg: float, el_deg: float, width: int, height: int) -> tuple[int, int]:
    wrapped = ((az_deg + 180.0) % 360.0) - 180.0
    u = (wrapped / 360.0) + 0.5
    v = 0.5 - (el_deg / 180.0)
    return int(round(u * width)) % width, int(round(v * height))


def draw_dashed_hline(draw, y: int, width: int, color, shadow_color, stroke=2, dash=18, gap=16):
    for x in range(0, width, dash + gap):
        x2 = min(width - 1, x + dash)
        draw.line([(x, y + 1), (x2, y + 1)], fill=shadow_color, width=stroke + 1)
        draw.line([(x, y), (x2, y)], fill=color, width=stroke)


def draw_reticle(draw, cx: int, cy: int, radius: int, accent_rgba):
    draw.ellipse(
        [cx - radius - 2, cy - radius - 2, cx + radius + 2, cy + radius + 2],
        outline=(0, 0, 0, 175),
        width=5,
    )
    draw.ellipse(
        [cx - radius, cy - radius, cx + radius, cy + radius],
        outline=accent_rgba,
        width=3,
    )
    draw.ellipse(
        [cx - radius + 8, cy - radius + 8, cx + radius - 8, cy + radius - 8],
        fill=(8, 20, 26, 170),
    )
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        p1 = (cx + dx * (radius + 5), cy + dy * (radius + 5))
        p2 = (cx + dx * (radius + 17), cy + dy * (radius + 17))
        draw.line([p1, p2], fill=accent_rgba, width=3)


def draw_badge(draw, cx: int, y_top: int, title: str, subtitle: str, accent_rgba, font_title, font_sub):
    tb = draw.textbbox((0, 0), title, font=font_title)
    sb = draw.textbbox((0, 0), subtitle, font=font_sub)
    tw, th = tb[2] - tb[0], tb[3] - tb[1]
    sw, sh = sb[2] - sb[0], sb[3] - sb[1]
    bw = max(tw, sw) + 30
    bh = th + sh + 22
    x0 = cx - bw // 2
    draw.rounded_rectangle(
        [x0, y_top, x0 + bw, y_top + bh],
        radius=12,
        fill=(8, 20, 26, 225),
        outline=accent_rgba,
        width=2,
    )
    draw.text((cx - tw // 2, y_top + 7), title, font=font_title, fill=(255, 255, 255, 250))
    draw.text((cx - sw // 2, y_top + th + 13), subtitle, font=font_sub, fill=accent_rgba)


def draw_icon(draw, icon: str, cx: int, cy: int, accent_rgba):
    if icon == "cat":
        draw.ellipse([cx - 20, cy - 6, cx + 20, cy + 32], fill=accent_rgba)
        draw.ellipse([cx - 16, cy - 30, cx + 16, cy - 2], fill=accent_rgba)
        draw.polygon([(cx - 14, cy - 22), (cx - 16, cy - 42), (cx - 4, cy - 28)], fill=accent_rgba)
        draw.polygon([(cx + 14, cy - 22), (cx + 16, cy - 42), (cx + 4, cy - 28)], fill=accent_rgba)
        draw.ellipse([cx - 8, cy - 20, cx - 3, cy - 15], fill=(12, 22, 28, 255))
        draw.ellipse([cx + 3, cy - 20, cx + 8, cy - 15], fill=(12, 22, 28, 255))
        draw.arc([cx + 6, cy + 4, cx + 40, cy + 36], start=260, end=110, fill=accent_rgba, width=6)
    elif icon == "dog":
        draw.rectangle([cx - 38, cy + 24, cx + 38, cy + 30], fill=(220, 245, 240, 230))
        draw.rounded_rectangle([cx - 24, cy - 6, cx + 18, cy + 14], radius=9, fill=accent_rgba)
        for lx in (cx - 20, cx - 10, cx + 5, cx + 13):
            draw.rectangle([lx, cy + 8, lx + 5, cy + 24], fill=accent_rgba)
        draw.ellipse([cx + 8, cy - 24, cx + 30, cy - 4], fill=accent_rgba)
        draw.rounded_rectangle([cx + 21, cy - 18, cx + 37, cy - 9], radius=4, fill=accent_rgba)
        draw.ellipse([cx + 9, cy - 19, cx + 17, cy - 3], fill=(20, 105, 95, 255))
        draw.line([(cx - 23, cy - 2), (cx - 35, cy - 16)], fill=accent_rgba, width=5)
    elif icon == "bird":
        draw.polygon(
            [
                (cx - 42, cy - 12),
                (cx - 16, cy - 23),
                (cx - 3, cy - 5),
                (cx + 9, cy - 23),
                (cx + 42, cy - 12),
                (cx + 12, cy + 2),
                (cx + 20, cy + 20),
                (cx, cy + 9),
                (cx - 20, cy + 20),
                (cx - 12, cy + 2),
            ],
            fill=accent_rgba,
        )
    elif icon == "fort":
        draw.rectangle([cx - 30, cy - 20, cx - 12, cy + 22], fill=accent_rgba)
        draw.rectangle([cx + 12, cy - 20, cx + 30, cy + 22], fill=accent_rgba)
        draw.rectangle([cx - 12, cy - 9, cx + 12, cy + 22], fill=accent_rgba)
        draw.rectangle([cx - 7, cy + 4, cx + 7, cy + 22], fill=(10, 22, 28, 240))
        draw.pieslice([cx - 7, cy - 4, cx + 7, cy + 10], start=180, end=360, fill=(10, 22, 28, 240))
        for bx in (-30, -19, 12, 23):
            draw.rectangle([cx + bx, cy - 27, cx + bx + 7, cy - 20], fill=accent_rgba)
    else:
        draw.ellipse([cx - 18, cy - 18, cx + 18, cy + 18], fill=accent_rgba)


def main():
    manifest = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
    width = int(manifest["sphereWidth"])
    height = int(manifest["sphereHeight"])

    img = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img, "RGBA")

    font_deg = ImageFont.truetype(FONT_BOLD, 18)
    font_cardinal = ImageFont.truetype(FONT_BOLD, 21)
    font_title = ImageFont.truetype(FONT_BOLD, 20)
    font_sub = ImageFont.truetype(FONT_REG, 15)

    for el in (30, 15, -15):
        _, y = az_el_to_xy(0, el, width, height)
        draw_dashed_hline(draw, y, width, (170, 235, 228, 110), (0, 0, 0, 90))
        label = f"{el:+d} deg"
        for az in (-135, -45, 45, 135):
            lx, _ = az_el_to_xy(az, el, width, height)
            draw.text((lx + 8, y - 20), label, font=font_sub, fill=(195, 240, 235, 170))

    _, hy = az_el_to_xy(0, 0, width, height)
    draw.line([(0, hy + 2), (width, hy + 2)], fill=(0, 0, 0, 145), width=4)
    draw.line([(0, hy), (width, hy)], fill=(86, 216, 194, 210), width=3)

    cardinals = {0: "0 deg N", 90: "90 deg E", 180: "180 deg S", -90: "270 deg W"}
    for az in range(-180, 180, 15):
        x, _ = az_el_to_xy(az, 0, width, height)
        is_major = az % 45 == 0
        tick_h = 16 if is_major else 8
        draw.line(
            [(x + 1, hy - tick_h + 1), (x + 1, hy + tick_h + 1)],
            fill=(0, 0, 0, 160),
            width=3 if is_major else 2,
        )
        draw.line(
            [(x, hy - tick_h), (x, hy + tick_h)],
            fill=(235, 255, 250, 230 if is_major else 160),
            width=3 if is_major else 2,
        )
        if is_major and az != -180:
            az360 = az % 360
            text = cardinals.get(az, f"{az360} deg")
            fnt = font_cardinal if az in cardinals else font_deg
            col = (255, 255, 255, 245) if az in cardinals else (205, 242, 236, 225)
            bbox = draw.textbbox((0, 0), text, font=fnt)
            tw = bbox[2] - bbox[0]
            th = bbox[3] - bbox[1]
            tx = x - tw // 2
            ty = hy + 24
            draw.rounded_rectangle(
                [tx - 9, ty - 4, tx + tw + 9, ty + th + 8],
                radius=8,
                fill=(8, 22, 28, 195),
                outline=(86, 216, 194, 140),
                width=1,
            )
            draw.text((tx, ty), text, font=fnt, fill=col)

    for lm in manifest["landmarks"]:
        az = float(lm["azimuthDeg"])
        el = float(lm["elevationDeg"])
        cx, cy = az_el_to_xy(az, el, width, height)
        accent = hex_to_rgba(lm["color"])
        draw_reticle(draw, cx, cy, 56, accent)
        draw_icon(draw, lm["icon"], cx, cy, accent)
        subtitle = f"Az {int(round(az))} deg | El {int(round(el)):+d} deg"
        draw_badge(draw, cx, cy + 68, lm["label"], subtitle, accent, font_title, font_sub)

    img.save(OUTPUT_PATH, format="PNG", optimize=True)
    alpha_band = img.getchannel("A")
    transparent_px = alpha_band.histogram()[0]
    total_px = width * height
    size_kb = os.path.getsize(OUTPUT_PATH) / 1024.0
    print(
        f"Generated {OUTPUT_PATH} from {MANIFEST_PATH} "
        f"({width}x{height} RGBA, {size_kb:.1f} KB, {100.0 * transparent_px / total_px:.2f}% transparent)"
    )


if __name__ == "__main__":
    main()
