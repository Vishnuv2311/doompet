#!/usr/bin/env python3
"""Generate self-contained illustrated pets. Run with Python 3, no dependencies.

Lottie masks isolate each atlas pose without resampling the approved artwork.
One atlas supplies the living poses; separate images supply the final dead pose and the
panicked "afraid" pose shown while an arrow is incoming. Android marker spans stay fixed;
`afraid` is appended after `dead` so no earlier span moves.
"""
import base64
import json
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ART = Path(__file__).resolve().parent / 'art'
OUT = ROOT / 'app/src/main/res/raw'
FPS, SIZE, OP = 30, 512, 1042
FEET = [256, 470, 0]
SEGMENTS = {
    'idle_0': (0, 180), 'idle_1': (180, 360), 'idle_2': (360, 480),
    'idle_3': (480, 600), 'idle_4': (600, 720), 'hit': (720, 752),
    'death': (752, 922), 'dead': (922, 982), 'afraid': (982, 1042),
}
POSES = ('healthy', 'blink', 'worried', 'hurt', 'flinch')
# Measured visible alpha bounds. The two atlas rows divide at y=568, not 512.
# Every pose uses the same animal scale and is anchored at its paw baseline.
ANIMALS = {
    'cat': {'height': 392, 'bounds': [
        [78, 81, 438, 520], [572, 81, 933, 521], [1068, 107, 1425, 521],
        [61, 631, 473, 929], [571, 627, 988, 929], [1062, 686, 1486, 928]]},
    'dog': {'height': 400, 'bounds': [
        [91, 74, 464, 530], [578, 75, 949, 530], [1081, 89, 1453, 531],
        [49, 617, 484, 941], [570, 613, 996, 942], [1036, 668, 1514, 940]]},
    'bunny': {'height': 438, 'bounds': [
        [161, 19, 447, 536], [630, 20, 918, 536], [1049, 129, 1452, 535],
        [59, 655, 495, 957], [576, 653, 989, 953], [1041, 705, 1491, 958]]},
    'panda': {'height': 400, 'bounds': [
        [84, 72, 478, 538], [571, 71, 964, 538], [1074, 91, 1472, 538],
        [71, 631, 482, 954], [557, 641, 968, 957], [1068, 664, 1492, 955]]},
}
EASE = ({'x': [0.42], 'y': [0]}, {'x': [0.58], 'y': [1]})
SETTLE = ({'x': [0], 'y': [0.65]}, {'x': [0.51], 'y': [0.99]})


def static(value):
    return {'a': 0, 'k': value}


class Keys:
    def __init__(self):
        self.values = {}

    def add(self, frame, value, mode='ease'):
        self.values[frame] = (value, mode)
        return self

    def track(self):
        keys = []
        for frame, (value, mode) in sorted(self.values.items()):
            key = {'t': frame, 's': value if isinstance(value, list) else [value]}
            if mode == 'hold':
                key['h'] = 1
            else:
                key['o'], key['i'] = SETTLE if mode == 'settle' else EASE
            keys.append(key)
        return {'a': 1, 'k': keys}


def visibility(spans):
    values = {0: 0}
    for start, end in spans:
        values[start] = 100
        values[end] = 0
    keys = Keys()
    for frame, value in sorted(values.items()):
        keys.add(frame, value, 'hold')
    return keys.track()


def identity():
    return {'o': static(100), 'p': static([0, 0, 0]), 'a': static([0, 0, 0]),
            's': static([100, 100, 100]), 'r': static(0)}


def body_motion(name):
    """Grounded breathing, recoil, a sideways collapse, then complete stillness."""
    scale, pos, rot = Keys(), Keys(), Keys()
    healthy_period = {'cat': 90, 'dog': 60, 'bunny': 60, 'panda': 90}[name]
    for stage in range(5):
        start, end = SEGMENTS[f'idle_{stage}']
        period = healthy_period if stage < 2 else 60
        base = [100, 100, 98.5, 100, 97][stage]
        breath = [1.5, 1.1, 0.8, 0.75, 0.5][stage]
        for frame in range(start, end - 1, period):
            scale.add(frame, [base, base, 100])
            scale.add(min(frame + period // 2, end - 2), [base + breath * 0.25, base + breath, 100])
        scale.add(end - 1, [base, base, 100], 'hold')
        lean = [0, -0.5, -1.4, -1, -2][stage]
        rot.add(start, lean).add(start + (end - start) // 2, lean + (0.8 if stage < 2 else 0.25))
        rot.add(end - 1, lean, 'hold')
        pos.add(start, FEET, 'hold')
        if stage == 4:
            for offset, dx in [(30, 0), (32, -1.1), (34, 1.1), (36, -0.7), (38, 0)]:
                pos.add(start + offset, [256 + dx, 470, 0])
        pos.add(end - 1, FEET, 'hold')
    hit = SEGMENTS['hit'][0]
    scale.add(hit, [100, 100, 100]).add(hit + 3, [102, 96, 100])
    scale.add(hit + 12, [99, 99, 100], 'settle').add(hit + 31, [100, 100, 100], 'hold')
    rot.add(hit, 0).add(hit + 3, -3).add(hit + 13, 0, 'settle').add(hit + 31, 0, 'hold')
    pos.add(hit, FEET).add(hit + 3, [253, 470, 0]).add(hit + 16, FEET, 'settle').add(hit + 31, FEET, 'hold')
    death = SEGMENTS['death'][0]
    scale.add(death, [97, 97, 100]).add(death + 20, [97.5, 98, 100])
    scale.add(death + 33, [100, 94, 100], 'settle').add(death + 45, [100, 100, 100], 'hold')
    scale.add(OP - 1, [100, 100, 100], 'hold')
    rot.add(death, -2).add(death + 20, -1).add(death + 33, -10, 'hold')
    rot.add(death + 34, -2, 'settle').add(death + 45, 0, 'hold')
    rot.add(OP - 1, 0, 'hold')
    pos.add(death, FEET, 'hold').add(OP - 1, FEET, 'hold')
    return {'o': static(100), 'p': pos.track(), 'a': static(FEET),
            's': scale.track(), 'r': rot.track()}


def pose_spans():
    return {
        'healthy': [(0, 52), (56, 137), (141, 180)],
        'blink': [(52, 56), (137, 141)],
        'worried': [(180, 480)],
        # The last living stage gets the weakest pose (eyes shut, bandaged), one step from death,
        # and death carries on from it rather than opening its eyes again before the collapse
        'hurt': [(480, 600), (732, 752)],
        'flinch': [(600, 732), (752, 786)],
        'dead': [(786, 982)],
        'afraid': [(982, OP)],
    }


def rectangle_mask(left, top, right, bottom):
    return {'inv': False, 'mode': 'a', 'nm': 'isolate atlas pose',
            'pt': static({'c': True, 'v': [[left, top], [right, top], [right, bottom], [left, bottom]],
                          'i': [[0, 0]] * 4, 'o': [[0, 0]] * 4}),
            'o': static(100), 'x': static(0)}


def embedded_png(path, asset_id, halve=False):
    source = path.read_bytes()
    assert source[:8] == b'\x89PNG\r\n\x1a\n', 'Expected a PNG atlas'
    width, height = struct.unpack('>II', source[16:24])
    assert source[25] == 6, 'Pet PNG must retain RGBA transparency'
    if halve:
        width, height, pixels = halved(*decode_rgba(source))
        source = encode_rgba(width, height, pixels)
    return {'id': asset_id, 'w': width, 'h': height, 'u': '', 'e': 1,
            'p': 'data:image/png;base64,' + base64.b64encode(source).decode('ascii')}


def decode_rgba(data):
    pos, idat = 8, b''
    while pos < len(data):
        length, kind = struct.unpack('>I4s', data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + length]
        if kind == b'IHDR':
            width, height, depth, colour, _, _, interlace = struct.unpack('>IIBBBBB', body)
            assert (depth, colour, interlace) == (8, 6, 0), 'expects 8-bit RGBA, not interlaced'
        elif kind == b'IDAT':
            idat += body
        pos += 12 + length
    raw, stride = zlib.decompress(idat), width * 4
    rows, prev, i = [], bytearray(stride), 0
    for _ in range(height):
        f, line = raw[i], bytearray(raw[i + 1:i + 1 + stride])
        i += 1 + stride
        for x in range(stride):
            a = line[x - 4] if x >= 4 else 0
            b = prev[x]
            c = prev[x - 4] if x >= 4 else 0
            if f == 1:
                line[x] = (line[x] + a) & 255
            elif f == 2:
                line[x] = (line[x] + b) & 255
            elif f == 3:
                line[x] = (line[x] + (a + b) // 2) & 255
            elif f == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                line[x] = (line[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        rows.append(line)
        prev = line
    return width, height, rows


# Half size, averaging each 2x2 block weighted by alpha so transparent pixels' RGB doesn't fringe the edges
def halved(width, height, rows):
    w, h = width // 2, height // 2
    out = []
    for y in range(h):
        top, bottom, line = rows[2 * y], rows[2 * y + 1], bytearray(w * 4)
        for x in range(w):
            i = 8 * x
            quad = (top[i:i + 4], top[i + 4:i + 8], bottom[i:i + 4], bottom[i + 4:i + 8])
            alpha = sum(p[3] for p in quad)
            if alpha:
                for ch in range(3):
                    line[4 * x + ch] = (sum(p[ch] * p[3] for p in quad) + alpha // 2) // alpha
                line[4 * x + 3] = (alpha + 2) // 4
        out.append(line)
    return w, h, out


def encode_rgba(width, height, rows):
    def chunk(kind, body):
        return struct.pack('>I', len(body)) + kind + body + struct.pack('>I', zlib.crc32(kind + body))
    raw = bytearray()
    prev = bytearray(width * 4)
    for line in rows:
        # Per row, whichever of no filter and Up compresses smallest by the usual sum-of-bytes guess
        up = bytearray((line[x] - prev[x]) & 255 for x in range(len(line)))
        score = lambda r: sum(v if v < 128 else 256 - v for v in r)
        raw += (b'\x02' + up) if score(up) < score(line) else (b'\x00' + line)
        prev = line
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 6, 0, 0, 0)) +
            chunk(b'IDAT', zlib.compress(bytes(raw), 9)) + chunk(b'IEND', b''))


def animal(name):
    atlas = embedded_png(ART / f'{name}.png', 'pet_atlas')
    assert (atlas['w'], atlas['h']) == (1536, 1024), 'Update crop bounds when replacing the atlas'
    config = ANIMALS[name]
    original_height = config['bounds'][0][3] - config['bounds'][0][1]
    zoom = config['height'] / original_height * 100
    spans = pose_spans()
    rig = {'ddd': 0, 'ind': 1, 'ty': 3, 'nm': 'breathing and recoil', 'sr': 1,
           'ip': 0, 'op': OP, 'st': 0, 'ks': body_motion(name)}
    layers = [rig]
    for index, pose in enumerate(POSES):
        left, top, right, bottom = config['bounds'][index]
        column, row = index % 3, index // 3
        transform = identity()
        transform.update({'o': visibility(spans[pose]), 'p': static(FEET),
                          'a': static([(left + right) / 2, bottom, 0]),
                          's': static([zoom, zoom, 100])})
        layers.append({'ddd': 0, 'ind': index + 2, 'ty': 2, 'nm': pose,
                       'parent': 1, 'refId': 'pet_atlas', 'sr': 1, 'ip': 0, 'op': OP, 'st': 0,
                       'ks': transform, 'bm': 0,
                       'masksProperties': [rectangle_mask(column * 512, 0 if row == 0 else 568,
                                                          (column + 1) * 512, 568 if row == 0 else 1024)]})
    # A separate cutout preserves every approved living pose in the original atlas.
    # The cutout has about 2.4x the living poses' detail per frame pixel; halved it still has more,
    # and the decoded bitmap the app keeps in memory shrinks from 6 MB to 1.5 MB
    death_asset = embedded_png(ART / f'{name}_dead.png', 'pet_dead', halve=True)
    death_bounds = json.loads((ART / 'death-bounds.json').read_text())[name]
    left, top, right, bottom = (v / 2 for v in death_bounds)
    death_zoom = 440 / (right - left) * 100
    transform = identity()
    transform.update({'o': visibility(spans['dead']), 'p': static(FEET),
                      'a': static([(left + right) / 2, bottom, 0]),
                      's': static([death_zoom, death_zoom, 100])})
    layers.append({'ddd': 0, 'ind': 7, 'ty': 2, 'nm': 'dead', 'parent': 1,
                   'refId': 'pet_dead', 'sr': 1, 'ip': 0, 'op': OP, 'st': 0,
                   'ks': transform, 'bm': 0})
    # Panic while an arrow flies in: drawn on a 512x568 canvas at the healthy cell's scale,
    # so it shares the atlas zoom and stands on the same paw line
    afraid_asset = embedded_png(ART / f'{name}_afraid.png', 'pet_afraid')
    assert (afraid_asset['w'], afraid_asset['h']) == (512, 568), 'Afraid pose must match an atlas cell'
    left, top, right, bottom = json.loads((ART / 'afraid-bounds.json').read_text())[name]
    transform = identity()
    transform.update({'o': visibility(spans['afraid']), 'p': static(FEET),
                      'a': static([(left + right) / 2, bottom, 0]),
                      's': static([zoom, zoom, 100])})
    layers.append({'ddd': 0, 'ind': 8, 'ty': 2, 'nm': 'afraid', 'parent': 1,
                   'refId': 'pet_afraid', 'sr': 1, 'ip': 0, 'op': OP, 'st': 0,
                   'ks': transform, 'bm': 0})
    return {'v': '5.12.1', 'fr': FPS, 'ip': 0, 'op': OP, 'w': SIZE, 'h': SIZE,
            'nm': f'DoomPet illustrated {name}', 'ddd': 0,
            'assets': [atlas, death_asset, afraid_asset],
            'layers': layers,
            'markers': [{'tm': start, 'cm': marker, 'dr': end - start}
                        for marker, (start, end) in SEGMENTS.items()]}


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name in ANIMALS:
        path = OUT / f'animal_{name}.json'
        path.write_text(json.dumps(animal(name), separators=(',', ':')) + '\n')
        print(f'{path.relative_to(ROOT)}: {path.stat().st_size:,} bytes')
    # The existing vector arrow is independent artwork and is left untouched.


if __name__ == '__main__':
    main()
