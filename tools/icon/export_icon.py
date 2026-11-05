"""Export the launcher icon from the generated artwork.

No artwork is drawn here. The source is an untouched generator output with a
flat background; this script keys that background out, resizes, and writes the
Android resources, the Play Store icon and a review sheet.
Run from any directory with Python 3, Pillow and numpy installed.
"""

from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
SOURCE = HERE / 'art/scroll/scroll_07_bandaged.png'
RES = HERE.parents[1] / 'app/src/main/res'
IOS_ICON = HERE.parents[1] / 'ios/DoomPet/Assets.xcassets/AppIcon.appiconset/AppIcon.png'

# The full source square is the 108 dp adaptive-icon layer; launchers show the
# central 72 dp and keep the central 66 dp circle unmasked.
BACKGROUND = (1, 115, 133)
DENSITIES = {'mdpi': 1, 'hdpi': 1.5, 'xhdpi': 2, 'xxhdpi': 3, 'xxxhdpi': 4}


def smoothstep(x, lo, hi):
    t = np.clip((x - lo) / (hi - lo), 0, 1)
    return t * t * (3 - 2 * t)


def foreground(src):
    """Key out the background region connected to the border."""
    rgb = np.asarray(src, dtype=np.float32)
    dist = np.linalg.norm(rgb - BACKGROUND, axis=2)
    # A copy, since floodfill silently changes nothing on a fromarray image in Pillow 13.
    near = Image.fromarray(np.where(dist < 60, 255, 0).astype(np.uint8)).copy()
    ImageDraw.floodfill(near, (0, 0), 128)
    outside = np.asarray(near) == 128
    alpha = np.where(outside, smoothstep(dist, 12, 60), 1.0)
    # Undo the background blend on edge pixels so they hold the subject colour.
    a = np.maximum(alpha, 1e-3)[..., None]
    colour = np.clip((rgb - (1 - a) * BACKGROUND) / a, 0, 255)
    out = np.dstack([colour, alpha * 255]).round().astype(np.uint8)
    return Image.fromarray(out, 'RGBA')


def monochrome(fg):
    """Light shapes stay; outlines, eyes and the teal screen become gaps."""
    px = np.asarray(fg, dtype=np.float32)
    light = smoothstep(px[..., :3].max(axis=2), 165, 200)
    alpha = (px[..., 3] / 255) * light
    out = np.zeros(px.shape, dtype=np.uint8)
    out[..., :3] = 255
    out[..., 3] = (alpha * 255).round()
    return Image.fromarray(out, 'RGBA')


def visible(img):
    """The central 72 dp a launcher shows."""
    c = img.width * 18 // 108
    return img.crop((c, c, img.width - c, img.height - c))


def masked(img, size, shape):
    img = img.resize((size, size), Image.LANCZOS).convert('RGBA')
    mask = Image.new('L', (size * 4, size * 4), 0)
    draw = ImageDraw.Draw(mask)
    if shape == 'circle':
        draw.ellipse((0, 0, size * 4 - 1, size * 4 - 1), fill=255)
    else:
        draw.rounded_rectangle((0, 0, size * 4 - 1, size * 4 - 1), radius=size * 4 * 0.2, fill=255)
    img.putalpha(mask.resize((size, size), Image.LANCZOS))
    return img


def flat(fg):
    full = Image.new('RGBA', fg.size, BACKGROUND + (255,))
    full.alpha_composite(fg)
    return full.convert('RGB')


def preview(fg, mono, path):
    """Top: circle, rounded square, themed. Bottom: the same at 48/64/96 px on light and dark."""
    tile, pad = 192, 24
    icon = visible(flat(fg))
    tint = Image.new('RGBA', fg.size, (40, 70, 40, 255))
    tint.putalpha(mono.getchannel('A'))
    themed = Image.new('RGBA', fg.size, (205, 232, 200, 255))
    themed.alpha_composite(tint)
    themed = visible(themed)
    sheet = Image.new('RGB', (pad + 3 * (tile + pad), pad + 2 * (tile + pad)), '#f2efe9')
    sheet.paste('#1c1c22', (0, tile + 2 * pad, sheet.width, sheet.height))
    for i, (im, shape) in enumerate(((icon, 'circle'), (icon, 'rounded'), (themed, 'circle'))):
        m = masked(im, tile, shape)
        sheet.paste(m, (pad + i * (tile + pad), pad), m)
    x = pad
    for s in (48, 64, 96):
        for im in (icon, themed):
            m = masked(im, s, 'circle')
            sheet.paste(m, (x, 2 * pad + tile + (tile - s) // 2), m)
            x += s + pad
    sheet.save(path)


def save_webp(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path, 'WEBP', lossless=True, quality=100, method=6)


def main():
    src = Image.open(SOURCE).convert('RGB')
    fg = foreground(src)
    mono = monochrome(fg)
    icon = visible(flat(fg))
    for name, scale in DENSITIES.items():
        layer = round(108 * scale)
        legacy = round(48 * scale)
        folder = RES / f'mipmap-{name}'
        save_webp(fg.resize((layer, layer), Image.LANCZOS), folder / 'ic_launcher_foreground.webp')
        save_webp(mono.resize((layer, layer), Image.LANCZOS), folder / 'ic_launcher_monochrome.webp')
        save_webp(masked(icon, legacy, 'rounded'), folder / 'ic_launcher.webp')
        save_webp(masked(icon, legacy, 'circle'), folder / 'ic_launcher_round.webp')
    icon.resize((512, 512), Image.LANCZOS).convert('RGBA').save(HERE / 'art/ic_launcher-playstore.png')
    # iOS masks the full square itself and rejects an icon with alpha.
    icon.resize((1024, 1024), Image.LANCZOS).convert('RGB').save(IOS_ICON)
    preview(fg, mono, HERE / 'art/preview.png')


if __name__ == '__main__':
    main()
