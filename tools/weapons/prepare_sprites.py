"""Crop/resize generated artwork, assemble review images, and verify PNG exports.

No artwork is drawn here. All subject pixels come from the built-in generator.
Run from any directory with Python 3 and Pillow installed.
"""

import json
import math
import shutil
from pathlib import Path

from PIL import Image


ART = Path(__file__).resolve().parent / 'art'
ANDROID = ART.parents[2] / 'app/src/main/res/drawable-nodpi'


def verify(path, expected_size):
    with Image.open(path) as im:
        assert im.format == 'PNG', path
        assert im.mode == 'RGBA', (path, im.mode)
        assert im.size == tuple(expected_size), (path, im.size)
        alpha = im.getchannel('A')
        w, h = im.size
        for box in [(0, 0, w, 1), (0, h - 1, w, h), (0, 0, 1, h), (w - 1, 0, w, h)]:
            assert alpha.crop(box).getextrema() == (0, 0), (path, box)
        assert alpha.getextrema()[1] > 200, path
        bbox = alpha.getbbox()
        assert bbox is not None
        assert min(bbox[0], w - bbox[2]) >= math.ceil(w * 0.06), (path, bbox)
        assert min(bbox[1], h - bbox[3]) >= math.ceil(h * 0.06), (path, bbox)
        return {'file': path.name, 'size': list(im.size), 'mode': im.mode,
                'alpha_bounds': list(bbox), 'border_alpha': 0}


def main():
    manifest = json.loads((ART / 'prompts.json').read_text())
    ANDROID.mkdir(parents=True, exist_ok=True)
    report = []
    sprites = []
    for item in manifest['prompts']:
        with Image.open(ART / item['source']) as source:
            assert source.mode == 'RGBA'
            # Ignore almost invisible distant alpha speckles when measuring trim.
            # Only crop the image; never replace/repaint any RGB or alpha pixels.
            bounds = source.getchannel('A').point(lambda a: 255 if a > 8 else 0).getbbox()
            assert bounds
            left, top, right, bottom = bounds
            bounds = (max(0, left - 4), max(0, top - 4),
                      min(source.width, right + 4), min(source.height, bottom + 4))
            crop = source.crop(bounds)
        width, height = item['size']
        pad_x, pad_y = math.ceil(width * 0.06), math.ceil(height * 0.06)
        if item['name'] == 'projectile_pellet':
            # Preserve the requested upper-half ball placement and short tail.
            scale = min(68 / crop.width, 104 / crop.height)
        else:
            scale = min((width - 2 * pad_x) / crop.width,
                        (height - 2 * pad_y) / crop.height)
        size = (round(crop.width * scale), round(crop.height * scale))
        resized = crop.resize(size, Image.Resampling.LANCZOS)
        sprite = Image.new('RGBA', (width, height), (0, 0, 0, 0))
        x = (width - size[0]) // 2
        y = 24 if item['name'] == 'projectile_pellet' else (height - size[1]) // 2
        # Copy RGBA directly, avoiding applying the source alpha twice.
        sprite.paste(resized, (x, y))
        target = ART / item['filename']
        sprite.save(target)
        shutil.copyfile(target, ANDROID / item['filename'])
        result = verify(target, item['size'])
        verify(ANDROID / item['filename'], item['size'])
        assert target.read_bytes() == (ANDROID / item['filename']).read_bytes()
        result.update({'source_crop': list(bounds), 'resized_content': list(size),
                       'offset': [x, y], 'android_copy_identical': True})
        report.append(result)
        sprites.append(sprite)

    # Review-only contact sheet: composite existing sprites, without drawing art.
    # Six columns in manifest order; light row above dark row.
    preview = Image.new('RGB', (1320, 640), '#FAF6F0')
    for row, background in enumerate(['#FAF6F0', '#202028']):
        panel = Image.new('RGBA', (1320, 320), background)
        for index, sprite in enumerate(sprites):
            large = sprite.copy()
            large.thumbnail((192, 192), Image.Resampling.LANCZOS)
            panel.alpha_composite(large, (index * 220 + (220 - large.width) // 2,
                                         16 + (192 - large.height) // 2))
            small_height = 64 if index < 3 else (28 if index == 5 else 24)
            small = sprite.resize((round(sprite.width * small_height / sprite.height),
                                   small_height), Image.Resampling.LANCZOS)
            panel.alpha_composite(small, (index * 220 + (220 - small.width) // 2,
                                         240 + (64 - small.height) // 2))
        preview.paste(panel.convert('RGB'), (0, row * 320))
    preview.save(ART / 'preview.png')
    (ART / 'validation.json').write_text(json.dumps(report, indent=2) + '\n')
    for result in report:
        print(f"{result['file']}: {result['size']}, RGBA, border alpha 0, identical Android copy")


if __name__ == '__main__':
    main()
