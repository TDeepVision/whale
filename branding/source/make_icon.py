"""Builds whale's adaptive launcher icon from branding/source/orca-source.webp.

Usage: python make_icon.py <repo_root>
Needs Pillow. Writes:
  app/src/main/res/drawable-<dpi>/ic_launcher_foreground.png   (108dp canvas, orca inside the 66dp safe zone)
  app/src/main/res/mipmap-<dpi>/ic_launcher.png, ic_launcher_round.png  (legacy, pre-masked)
  app/src/main/res/values/ic_launcher_background.xml
  branding/playstore/ic_launcher-512.png, branding/whale-icon-1024.png
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(sys.argv[1])
SRC = ROOT / "branding/source/orca-source.webp"
RES = ROOT / "app/src/main/res"
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
ORCA_SHARE = 0.50  # longest orca side as a share of the 108dp canvas; keeps the fin and tail inside a circle mask


def is_navy(p):
    r, g, b = p[:3]
    return b > r + 25 and b > g + 10 and r < 60 and b < 140


def is_white(p):
    return min(p[:3]) > 200


def main():
    img = Image.open(SRC).convert("RGB")
    w, h = img.size
    px = img.load()
    step = 4
    navy, white = [], []
    for y in range(0, h, step):
        for x in range(0, w, step):
            p = px[x, y]
            if is_navy(p):
                navy.append((x, y, p))
    nx0 = min(x for x, _, _ in navy); nx1 = max(x for x, _, _ in navy)
    ny0 = min(y for _, y, _ in navy); ny1 = max(y for _, y, _ in navy)
    # White pixels strictly inside the navy square belong to the orca.
    m = int((nx1 - nx0) * 0.03)
    r = (nx1 - nx0) * 0.2  # stay clear of the rounded corners, where the light frame shows through

    def inside_rounded(x, y):
        cx = min(max(x, nx0 + r), nx1 - r)
        cy = min(max(y, ny0 + r), ny1 - r)
        return (x - cx) ** 2 + (y - cy) ** 2 <= (r - m) ** 2

    for y in range(ny0 + m, ny1 - m, step):
        for x in range(nx0 + m, nx1 - m, step):
            if inside_rounded(x, y) and is_white(px[x, y]):
                white.append((x, y))
    ox0 = min(x for x, _ in white); ox1 = max(x for x, _ in white)
    oy0 = min(y for _, y in white); oy1 = max(y for _, y in white)
    # Background color: median navy from the top-right inner area (no long shadow there).
    sample = sorted(p for x, y, p in navy if x > nx1 - (nx1 - nx0) * 0.25 and y < ny0 + (ny1 - ny0) * 0.25)
    bg = sample[len(sample) // 2]
    print(f"navy square {nx0},{ny0}-{nx1},{ny1}; orca {ox0},{oy0}-{ox1},{oy1}; bg #{bg[0]:02X}{bg[1]:02X}{bg[2]:02X}")

    # Paint everything outside the navy rounded square with the background, so the source frame never shows.
    flat = Image.new("RGB", img.size, bg)
    sq = Image.new("L", img.size, 0)
    ImageDraw.Draw(sq).rounded_rectangle((nx0 + 14, ny0 + 14, nx1 - 14, ny1 - 14), radius=int((nx1 - nx0) * 0.19), fill=255)
    flat.paste(img, (0, 0), sq)
    img = flat

    pad = int(max(ox1 - ox0, oy1 - oy0) * 0.04)
    crop = img.crop((ox0 - pad, oy0 - pad, ox1 + pad, oy1 + pad))
    # Feathered mask so the crop's edge blends into the flat background.
    mask = Image.new("L", crop.size, 0)
    ImageDraw.Draw(mask).rectangle((pad // 2, pad // 2, crop.size[0] - pad // 2, crop.size[1] - pad // 2), fill=255)
    mask = mask.filter(ImageFilter.GaussianBlur(pad / 3))

    def canvas(size: int) -> Image.Image:
        c = Image.new("RGB", (size, size), bg)
        side = size * ORCA_SHARE * (max(crop.size) / (max(crop.size) - 2 * pad))
        scale = side / max(crop.size)
        cw, ch = int(crop.size[0] * scale), int(crop.size[1] * scale)
        c.paste(crop.resize((cw, ch), Image.LANCZOS), ((size - cw) // 2, (size - ch) // 2), mask.resize((cw, ch), Image.LANCZOS))
        return c

    for name, f in DENSITIES.items():
        fg = canvas(int(108 * f))
        d = RES / f"drawable-{name}"; d.mkdir(parents=True, exist_ok=True)
        fg.save(d / "ic_launcher_foreground.png", optimize=True)
        # Legacy icons: the 72dp visible part of the 108dp canvas, masked.
        legacy_px = int(48 * f)
        full = canvas(int(108 * f * 4))
        inset = int(full.size[0] * 18 / 108)
        vis = full.crop((inset, inset, full.size[0] - inset, full.size[0] - inset)).resize((legacy_px, legacy_px), Image.LANCZOS)
        md = RES / f"mipmap-{name}"; md.mkdir(parents=True, exist_ok=True)
        for fname, shape in (("ic_launcher.png", "square"), ("ic_launcher_round.png", "circle")):
            big = vis.resize((legacy_px * 4, legacy_px * 4), Image.LANCZOS)
            msk = Image.new("L", big.size, 0)
            dr = ImageDraw.Draw(msk)
            if shape == "circle":
                dr.ellipse((0, 0, big.size[0] - 1, big.size[1] - 1), fill=255)
            else:
                dr.rounded_rectangle((0, 0, big.size[0] - 1, big.size[1] - 1), radius=big.size[0] // 5, fill=255)
            out = Image.new("RGBA", big.size, (0, 0, 0, 0)); out.paste(big, (0, 0), msk)
            out.resize((legacy_px, legacy_px), Image.LANCZOS).save(md / fname, optimize=True)

    for size, path in ((512, ROOT / "branding/playstore/ic_launcher-512.png"), (1024, ROOT / "branding/whale-icon-1024.png")):
        full = canvas(int(size * 108 / 72))
        inset = (full.size[0] - size) // 2
        full.crop((inset, inset, inset + size, inset + size)).save(path, optimize=True)

    (RES / "values/ic_launcher_background.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
        f'    <color name="ic_launcher_background">#{bg[0]:02X}{bg[1]:02X}{bg[2]:02X}</color>\n</resources>\n',
        encoding="utf-8",
    )


if __name__ == "__main__":
    main()
