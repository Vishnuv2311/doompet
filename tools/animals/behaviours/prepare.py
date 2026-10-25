"""Crop/resize generator art and make verification previews; never draw pet art."""
from pathlib import Path
import json
import shutil
from PIL import Image, ImageChops, ImageStat

ROOT = Path(__file__).resolve().parent
DEST = ROOT.parents[2] / 'app/src/main/res/drawable-nodpi'
PITCHES = {'cat': 887, 'panda': 828, 'dog': 885, 'bunny': 776}
SOURCES = {'cat': 'cat.png', 'panda': 'panda-attempt-1.png',
           'dog': 'dog-attempt-2.png', 'bunny': 'bunny-attempt-1.png'}
RESAMPLE = Image.Resampling.LANCZOS


def union(boxes):
    return (min(b[0] for b in boxes), min(b[1] for b in boxes),
            max(b[2] for b in boxes), max(b[3] for b in boxes))


def on_light(im):
    bg = Image.new('RGBA', im.size, (250, 247, 241, 255))
    bg.alpha_composite(im)
    return bg.convert('RGB')


report = {}
preview = Image.new('RGB', (1152, 1536), (250, 247, 241))
for row, (pet, pitch) in enumerate(PITCHES.items()):
    source = ROOT / 'source' / SOURCES[pet]
    sheet = Image.open(source)
    assert sheet.mode == 'RGBA'
    # One global outer-margin trim, then TWO equal, contiguous source cells.
    # Pitch was measured using stationary feet, never each frame's alpha bounds.
    start = (sheet.width - 2 * pitch) // 2
    cells = [sheet.crop((start + i * pitch, 0, start + (i + 1) * pitch, sheet.height))
             for i in range(2)]
    # Generator has isolated 1/255-alpha specks. A shared rectangular guard crop
    # discards outer specks without changing any alpha values or painting pixels.
    visible = union([c.getchannel('A').point(lambda a: 255 if a > 1 else 0).getbbox()
                     for c in cells])
    guard = (visible[0] - 2, visible[1] - 2, visible[2] + 2, visible[3] + 2)
    guarded = [c.crop(guard) for c in cells]
    bounds = union([c.getchannel('A').getbbox() for c in guarded])
    shared = (guard[0] + bounds[0], guard[1] + bounds[1],
              guard[0] + bounds[2], guard[1] + bounds[3])
    width, height = shared[2] - shared[0], shared[3] - shared[1]
    scale = min(336 / width, 322 / height)
    target = (round(width * scale), round(height * scale))
    offset = ((384 - target[0]) // 2, 346 - target[1])
    frames = []
    boxes = []
    visible_boxes = []
    for i, cell in enumerate(cells, 1):
        resized = cell.crop(shared).resize(target, RESAMPLE)
        frame = Image.new('RGBA', (384, 384), (0, 0, 0, 0))
        frame.paste(resized, offset)
        name = f'behaviour_{pet}_{i}.png'
        frame.save(ROOT / name)
        shutil.copyfile(ROOT / name, DEST / name)
        check = Image.open(ROOT / name)
        assert check.mode == 'RGBA' and check.size == (384, 384)
        alpha = check.getchannel('A')
        for border in [(0, 0, 384, 1), (0, 383, 384, 384),
                       (0, 0, 1, 384), (383, 0, 384, 384)]:
            assert alpha.crop(border).getextrema() == (0, 0)
        assert (ROOT / name).read_bytes() == (DEST / name).read_bytes()
        boxes.append(alpha.getbbox())
        visible_boxes.append(alpha.point(lambda a: 255 if a > 1 else 0).getbbox())
        frames.append(check)
        preview.paste(on_light(check), ((i - 1) * 384, row * 384))
    # Verification visualization only: literal 50/50 overlay, no synthetic art.
    preview.paste(Image.blend(on_light(frames[0]), on_light(frames[1]), 0.5),
                  (768, row * 384))
    delta = [b - a for a, b in zip(boxes[0], boxes[1])]
    report[pet] = {
        'source': str(source.relative_to(ROOT)),
        'global_source_crop': [start, 0, start + 2 * pitch, sheet.height],
        'equal_cell_size': [pitch, sheet.height],
        'shared_guard_crop': guard,
        'shared_union_crop': shared,
        'resized_art_size': target,
        'identical_paste_offset': offset,
        'frame_alpha_bounds': boxes,
        'bbox_delta_ltrb_frame2_minus_frame1': delta,
        'visible_alpha_bounds_gt1': visible_boxes,
        'visible_bbox_delta_ltrb': [b - a for a, b in zip(*visible_boxes)],
        'rgba_384_transparent_borders': True,
        'copies_byte_identical': True,
    }

preview.save(ROOT / 'preview.png')
(ROOT / 'verification.json').write_text(json.dumps(report, indent=2) + '\n')
print(json.dumps(report, indent=2))
