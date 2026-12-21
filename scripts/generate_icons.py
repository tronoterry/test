"""Generates LetterCraft launcher icons (legacy + adaptive) with Pillow.

Dev-only helper: run `python3 scripts/generate_icons.py` from the repo root and
commit the PNGs, so the Android build needs no image tooling.
"""
from pathlib import Path

from PIL import Image, ImageDraw

RES = Path(__file__).resolve().parent.parent / "android/app/src/main/res"
NAVY = (31, 58, 104, 255)
PAPER = (255, 255, 255, 255)
LINE = (196, 205, 222, 255)
GOLD = (224, 163, 58, 255)

LEGACY = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
ADAPTIVE = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}
SS = 4  # supersampling factor for smooth edges


def draw_mark(d: ImageDraw.ImageDraw, size: int, scale: float) -> None:
    """Paper sheet with text lines and a gold quill stroke, centred."""
    c = size / 2
    w, h = size * 0.42 * scale, size * 0.52 * scale
    x0, y0 = c - w / 2, c - h / 2
    r = size * 0.035 * scale
    d.rounded_rectangle([x0, y0, x0 + w, y0 + h], radius=r, fill=PAPER)
    # folded corner
    f = w * 0.26
    d.polygon([(x0 + w - f, y0), (x0 + w, y0 + f), (x0 + w - f, y0 + f)], fill=LINE)
    # text lines
    lh = h * 0.055
    for i, frac in enumerate([0.55, 0.78, 0.78, 0.62, 0.0, 0.3]):
        if frac == 0:
            continue
        ly = y0 + h * 0.3 + i * h * 0.095
        d.rounded_rectangle([x0 + w * 0.14, ly, x0 + w * (0.14 + frac), ly + lh],
                            radius=lh / 2, fill=LINE)
    # gold signature swoosh along the bottom right
    sw = size * 0.022 * scale
    pts = [(x0 + w * 0.48, y0 + h * 0.9), (x0 + w * 0.62, y0 + h * 0.82),
           (x0 + w * 0.74, y0 + h * 0.9), (x0 + w * 0.92, y0 + h * 0.78)]
    d.line(pts, fill=GOLD, width=max(1, int(sw)), joint="curve")


def legacy(size: int) -> Image.Image:
    big = size * SS
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    pad = big * 0.04
    d.rounded_rectangle([pad, pad, big - pad, big - pad], radius=big * 0.22, fill=NAVY)
    draw_mark(d, big, 1.25)
    return img.resize((size, size), Image.LANCZOS)


def foreground(size: int) -> Image.Image:
    big = size * SS
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    draw_mark(ImageDraw.Draw(img), big, 0.95)  # stays inside the 66dp safe zone
    return img.resize((size, size), Image.LANCZOS)


def main() -> None:
    for density, px in LEGACY.items():
        out = RES / f"mipmap-{density}"
        out.mkdir(parents=True, exist_ok=True)
        legacy(px).save(out / "ic_launcher.png")
    for density, px in ADAPTIVE.items():
        foreground(px).save(RES / f"mipmap-{density}" / "ic_launcher_foreground.png")
    anydpi = RES / "mipmap-anydpi-v26"
    anydpi.mkdir(exist_ok=True)
    (anydpi / "ic_launcher.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@color/ic_launcher_background"/>\n'
        '    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>\n'
        '    <monochrome android:drawable="@mipmap/ic_launcher_foreground"/>\n'
        '</adaptive-icon>\n')
    values = RES / "values"
    (values / "colors.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
        '    <color name="ic_launcher_background">#1F3A68</color>\n'
        '    <color name="launch_background">#1F3A68</color>\n'
        '</resources>\n')


if __name__ == "__main__":
    main()
