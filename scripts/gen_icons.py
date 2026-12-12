"""Generate all ImbaTok launcher icons (6 adaptive sets + defaults + mipmaps)
with strict bounding-box cropping, 56% safe-zone scaling, exact mathematical
centering, and automated post-render centering assertions.
"""

from __future__ import annotations

import os
import sys
from typing import Tuple

from PIL import Image, ImageChops, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEFAULT_SRC = r"C:\Users\Legion\Downloads\5235968401648330610.jpg"


def extract_glyphs(src_path: str) -> Tuple[Image.Image, Image.Image, Image.Image]:
    """Crop the bright center glyph strictly by luminance (excluding card rim)."""
    with Image.open(src_path) as opened:
        src = opened.convert("RGBA")
    w, h = src.size
    px = src.load()

    # Core glyph threshold > 90 eliminates subtle dark card bevel / background glow
    core_mask = Image.new("L", (w, h), 0)
    cm = core_mask.load()
    soft_mask = Image.new("L", (w, h), 0)
    sm = soft_mask.load()
    for y in range(h):
        for x in range(w):
            r, g, b, _ = px[x, y]
            lum = max(r, g, b)
            if lum > 90:
                cm[x, y] = 255
            if lum > 68:
                sm[x, y] = int(min(255, max(0, (lum - 68) * 255 / 42)))

    bbox = core_mask.getbbox()
    if bbox is None:
        raise RuntimeError("Could not find foreground glyph in source image: " + src_path)

    # Keep soft anti-aliased edge ONLY within a 2px halo of the strict core bbox,
    # never picking up distant background rim artifacts.
    x0 = max(0, bbox[0] - 2)
    y0 = max(0, bbox[1] - 2)
    x1 = min(w, bbox[2] + 2)
    y1 = min(h, bbox[3] + 2)
    crop_box = (x0, y0, x1, y1)

    cropped_src = src.crop(crop_box)
    cropped_alpha = soft_mask.crop(crop_box)
    # Trim any outer fully-zero rows/cols and re-measure exact non-zero bbox
    tight = cropped_alpha.getbbox()
    if tight is None:
        raise RuntimeError("Cropped alpha mask is empty")
    cropped_src = cropped_src.crop(tight)
    cropped_alpha = cropped_alpha.crop(tight)

    glyph_color = Image.new("RGBA", cropped_src.size, (0, 0, 0, 0))
    glyph_color.paste(cropped_src, (0, 0), cropped_alpha)

    glyph_white = Image.new("RGBA", cropped_src.size, (255, 255, 255, 0))
    glyph_white.putalpha(cropped_alpha)

    glyph_dark = Image.new("RGBA", cropped_src.size, (24, 20, 36, 0))
    glyph_dark.putalpha(cropped_alpha)
    return glyph_color, glyph_white, glyph_dark


def place_centered(glyph: Image.Image, canvas_size: int = 432, ratio: float = 0.56) -> Image.Image:
    """Scale `glyph` to `ratio` of `canvas_size` and paste at exact mathematical center."""
    canvas = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
    gw, gh = glyph.size
    target = round(canvas_size * ratio)
    sc = min(target / gw, target / gh)
    nw = max(1, int(round(gw * sc)))
    nh = max(1, int(round(gh * sc)))
    resized = glyph.resize((nw, nh), Image.LANCZOS)
    x = (canvas_size - nw) // 2
    y = (canvas_size - nh) // 2
    canvas.paste(resized, (x, y), resized)
    return canvas


def assert_centered(img: Image.Image, name: str, alpha_thresh: int = 128, max_diff: int = 1) -> None:
    """Verify drawn glyph margins on an RGBA transparent layer are balanced within <= 1px."""
    w, h = img.size
    alpha = img.getchannel("A")
    mask = alpha.point(lambda a: 255 if a > alpha_thresh else 0)
    bbox = mask.getbbox()
    if bbox is None:
        raise AssertionError(f"{name}: rendered foreground is completely empty")
    left = bbox[0]
    top = bbox[1]
    right = w - bbox[2]
    bottom = h - bbox[3]
    dx = abs(left - right)
    dy = abs(top - bottom)
    if dx > max_diff or dy > max_diff:
        raise AssertionError(
            f"{name}: glyph off-center! margins left={left}, right={right} (dx={dx}), "
            f"top={top}, bottom={bottom} (dy={dy}) on {w}x{h}"
        )


def assert_centered_on_bg(
    combined: Image.Image,
    bg: Image.Image,
    name: str,
    diff_thresh: int = 24,
    max_diff: int = 1,
) -> None:
    """Verify the rendered logo pixels on top of background are centered within <= 1px."""
    w, h = combined.size
    # Restrict check inside safe interior (avoid squircle outer corner transparency differences)
    diff = ImageChops.difference(combined.convert("RGB"), bg.convert("RGB")).convert("L")
    pad = max(4, int(w * 0.12))
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).rectangle((pad, pad, w - 1 - pad, h - 1 - pad), fill=255)
    inner_diff = ImageChops.multiply(diff, mask)
    thresh = inner_diff.point(lambda v: 255 if v > diff_thresh else 0)
    bbox = thresh.getbbox()
    if bbox is None:
        raise AssertionError(f"{name}: logo invisible against background")
    left = bbox[0]
    top = bbox[1]
    right = w - bbox[2]
    bottom = h - bbox[3]
    dx = abs(left - right)
    dy = abs(top - bottom)
    if dx > max_diff or dy > max_diff:
        raise AssertionError(
            f"{name}: composited icon off-center! left={left}, right={right} (dx={dx}), "
            f"top={top}, bottom={bottom} (dy={dy}) on {w}x{h}"
        )


def squircle(img: Image.Image, radius_ratio: float = 0.24) -> Image.Image:
    sz = img.size[0]
    mask = Image.new("L", (sz, sz), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        (0, 0, sz - 1, sz - 1), radius=int(round(sz * radius_ratio)), fill=255
    )
    out = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out


def circle_mask(img: Image.Image) -> Image.Image:
    sz = img.size[0]
    mask = Image.new("L", (sz, sz), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, sz - 1, sz - 1), fill=255)
    out = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out


def make_glow_bg(size: int, base_rgb: Tuple[int, int, int], glow_rgba: Tuple[int, int, int, int]) -> Image.Image:
    bg = Image.new("RGBA", (size, size), (*base_rgb, 255))
    ov = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    pad = int(round(size * 0.14))
    ImageDraw.Draw(ov).ellipse((pad, pad, size - 1 - pad, size - 1 - pad), fill=glow_rgba)
    ov = ov.filter(ImageFilter.GaussianBlur(radius=int(size * 0.16)))
    return Image.alpha_composite(bg, ov)


def make_gradient_bg(size: int, top_rgb: Tuple[int, int, int], bot_rgb: Tuple[int, int, int]) -> Image.Image:
    bg = Image.new("RGBA", (size, size))
    d = ImageDraw.Draw(bg)
    for y in range(size):
        t = y / max(1, size - 1)
        r = int(round(top_rgb[0] * (1 - t) + bot_rgb[0] * t))
        g = int(round(top_rgb[1] * (1 - t) + bot_rgb[1] * t))
        b = int(round(top_rgb[2] * (1 - t) + bot_rgb[2] * t))
        d.line([(0, y), (size - 1, y)], fill=(r, g, b, 255))
    return bg


def extract_from_launcher() -> Tuple[Image.Image, Image.Image, Image.Image]:
    """Fallback glyph extractor using repo-checked classic/light/amoled foreground layers."""
    launcher_dir = os.path.join(ROOT, "icons", "launcher")
    with Image.open(os.path.join(launcher_dir, "classic_fg.png")) as im:
        color = im.convert("RGBA")
    with Image.open(os.path.join(launcher_dir, "amoled_fg.png")) as im:
        white = im.convert("RGBA")
    with Image.open(os.path.join(launcher_dir, "light_fg.png")) as im:
        dark = im.convert("RGBA")
    bbox = color.getchannel("A").point(lambda a: 255 if a > 20 else 0).getbbox()
    if bbox is None:
        raise RuntimeError("Existing classic_fg.png alpha is empty")
    return color.crop(bbox), white.crop(bbox), dark.crop(bbox)


def main() -> None:
    src_path = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_SRC
    if os.path.isfile(src_path):
        glyph_color, glyph_white, glyph_dark = extract_glyphs(src_path)
    else:
        glyph_color, glyph_white, glyph_dark = extract_from_launcher()
    print(f"Extracted tight glyph: {glyph_color.size}")

    SZ = 432
    RATIO = 0.56

    fg_neon = place_centered(glyph_color, SZ, RATIO)
    fg_white = place_centered(glyph_white, SZ, RATIO)
    fg_dark = place_centered(glyph_dark, SZ, RATIO)

    assert_centered(fg_neon, "fg_neon")
    assert_centered(fg_white, "fg_white")
    assert_centered(fg_dark, "fg_dark")

    # 1. ImbaTok Classic
    bg_classic = make_glow_bg(SZ, (13, 12, 16), (190, 65, 225, 52))
    # 2. ImbaTok Light
    bg_light = make_glow_bg(SZ, (246, 245, 250), (165, 110, 245, 34))
    # 3. Material You Dynamic
    bg_m3 = make_glow_bg(SZ, (48, 36, 74), (155, 120, 255, 65))
    # 4. Liquid Glass (smooth atmospheric glow without any harsh inner square plate border)
    bg_glass = make_glow_bg(SZ, (18, 24, 40), (110, 175, 255, 58))
    fg_glass = fg_neon
    assert_centered(fg_glass, "liquid_glass_fg")

    # 5. AMOLED Black
    bg_amoled = Image.new("RGBA", (SZ, SZ), (0, 0, 0, 255))
    # 6. Neon Pulse
    bg_neon = make_gradient_bg(SZ, (36, 10, 72), (175, 24, 125))
    fg_neon_glow = fg_white.filter(ImageFilter.GaussianBlur(radius=10))
    fg_pulse = Image.alpha_composite(fg_neon_glow, fg_white)
    assert_centered(fg_pulse, "neon_pulse_fg")
    # 7. New Year Edition (midnight winter sapphire glow + symmetric golden starlight sparkles)
    bg_new_year = make_glow_bg(SZ, (10, 26, 54), (245, 196, 81, 68))
    sparkle = Image.new("RGBA", (SZ, SZ), (0, 0, 0, 0))
    sp_draw = ImageDraw.Draw(sparkle)
    c = SZ // 2
    for dx, dy, rad, col in (
        (-112, -112, 6, (255, 244, 196, 220)),
        (112, -112, 6, (255, 244, 196, 220)),
        (-112, 112, 6, (255, 244, 196, 220)),
        (112, 112, 6, (255, 244, 196, 220)),
        (0, -138, 5, (255, 255, 255, 210)),
        (0, 138, 5, (255, 255, 255, 210)),
        (-138, 0, 5, (255, 255, 255, 210)),
        (138, 0, 5, (255, 255, 255, 210)),
    ):
        sp_draw.ellipse((c + dx - rad, c + dy - rad, c + dx + rad, c + dy + rad), fill=col)
    bg_new_year = Image.alpha_composite(bg_new_year, sparkle)

    SETS = [
        ("classic", bg_classic, fg_neon, fg_white),
        ("light", bg_light, fg_dark, fg_white),
        ("material_you", bg_m3, fg_white, fg_white),
        ("liquid_glass", bg_glass, fg_glass, fg_white),
        ("amoled", bg_amoled, fg_white, fg_white),
        ("neon_pulse", bg_neon, fg_pulse, fg_white),
        ("new_year", bg_new_year, fg_white, fg_white),
    ]

    launcher_dir = os.path.join(ROOT, "icons", "launcher")
    os.makedirs(launcher_dir, exist_ok=True)
    for fn in os.listdir(launcher_dir):
        if fn.endswith(".png"):
            os.remove(os.path.join(launcher_dir, fn))

    for key, bg, fg, mono in SETS:
        assert_centered(fg, f"{key}_fg")
        assert_centered(mono, f"{key}_mono")
        raw_combined = Image.alpha_composite(bg, fg)
        assert_centered_on_bg(raw_combined, bg, f"{key}_combined")

        bg.save(os.path.join(launcher_dir, f"{key}_bg.png"), "PNG", optimize=True)
        fg.save(os.path.join(launcher_dir, f"{key}_fg.png"), "PNG", optimize=True)
        mono.save(os.path.join(launcher_dir, f"{key}_mono.png"), "PNG", optimize=True)
        combined = raw_combined.crop((72, 72, 360, 360)).resize((256, 256), Image.LANCZOS)
        combined.save(os.path.join(launcher_dir, f"{key}.png"), "PNG", optimize=True)
        print(f"VERIFIED & SAVED: icons/launcher/{key}* (432x432 layers + 256x256 safe preview)")

    # Master 1024x1024 classic layers for icons/imbatok & icon_out & patcher
    bg_1024 = make_glow_bg(1024, (13, 12, 16), (190, 65, 225, 52))
    fg_1024 = place_centered(glyph_color, 1024, RATIO)
    mono_1024 = place_centered(glyph_white, 1024, RATIO)
    assert_centered(fg_1024, "master_1024_fg")
    assert_centered(mono_1024, "master_1024_mono")
    raw_1024 = Image.alpha_composite(bg_1024, fg_1024)
    assert_centered_on_bg(raw_1024, bg_1024, "master_1024_full")

    imbatok_dir = os.path.join(ROOT, "icons", "imbatok")
    os.makedirs(imbatok_dir, exist_ok=True)
    full_1024 = squircle(raw_1024)
    full_1024.save(os.path.join(imbatok_dir, "full.png"), "PNG", optimize=True)
    bg_1024.save(os.path.join(imbatok_dir, "background.png"), "PNG", optimize=True)
    fg_1024.save(os.path.join(imbatok_dir, "foreground.png"), "PNG", optimize=True)
    mono_1024.save(os.path.join(imbatok_dir, "monochrome.png"), "PNG", optimize=True)
    full_1024.resize((512, 512), Image.LANCZOS).save(
        os.path.join(imbatok_dir, "preview-512.png"), "PNG", optimize=True
    )

    play_dir = os.path.join(ROOT, "icon_out", "play")
    os.makedirs(play_dir, exist_ok=True)
    full_1024.resize((512, 512), Image.LANCZOS).save(
        os.path.join(play_dir, "ic_launcher-512.png"), "PNG", optimize=True
    )
    circle_mask(raw_1024.resize((512, 512), Image.LANCZOS)).save(
        os.path.join(play_dir, "ic_launcher-512-round.png"), "PNG", optimize=True
    )

    DENSITIES = (
        ("mipmap-mdpi", 48, 108),
        ("mipmap-hdpi", 72, 162),
        ("mipmap-xhdpi", 96, 216),
        ("mipmap-xxhdpi", 144, 324),
        ("mipmap-xxxhdpi", 192, 432),
    )

    for folder in (
        os.path.join(ROOT, "icon_out"),
        os.path.join(ROOT, "patcher", "app", "src", "main", "res"),
    ):
        include_mono = "patcher" in folder
        for mip, leg_sz, adp_sz in DENSITIES:
            out_dir = os.path.join(folder, mip)
            os.makedirs(out_dir, exist_ok=True)
            bg_d = bg_1024.resize((adp_sz, adp_sz), Image.LANCZOS)
            fg_d = place_centered(glyph_color, adp_sz, RATIO)
            assert_centered(fg_d, f"{mip}/ic_launcher_foreground")
            comp_d = Image.alpha_composite(bg_d, fg_d).resize((leg_sz, leg_sz), Image.LANCZOS)
            squircle(comp_d).save(os.path.join(out_dir, "ic_launcher.png"), "PNG", optimize=True)
            circle_mask(comp_d).save(os.path.join(out_dir, "ic_launcher_round.png"), "PNG", optimize=True)
            bg_d.save(os.path.join(out_dir, "ic_launcher_background.png"), "PNG", optimize=True)
            fg_d.save(os.path.join(out_dir, "ic_launcher_foreground.png"), "PNG", optimize=True)
            if include_mono:
                mono_d = place_centered(glyph_white, adp_sz, RATIO)
                assert_centered(mono_d, f"{mip}/ic_launcher_monochrome")
                mono_d.save(os.path.join(out_dir, "ic_launcher_monochrome.png"), "PNG", optimize=True)

    print("ALL LAUNCHER ICONS & MIPMAPS REGENERATED AND CENTER-VERIFIED.")


if __name__ == "__main__":
    main()
