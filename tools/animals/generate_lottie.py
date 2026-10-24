#!/usr/bin/env python3
"""Generates the Doom Scroll animal and arrow Lottie files.

    python3 tools/animals/generate_lottie.py            # writes app/src/main/res/raw/*.json

Every animal shares one rig and one marker contract so the app can treat them alike:
idle_0..idle_4 (looping, progressively hurt), hit, death, dead (looping).

Art direction (owner research + design review):
- Cute through baby-schema proportions; cartoon only, never gore.
- Alive = small, separate "decisions" (glance, then head follows, ear twitch, meow) and visible breathing.
- Each hurt stage changes posture, not just accessories; raised inner brows carry distress.
- Death is a failed attempt to recover, a fall with weight, eyes closing, one last breath, then total stillness
  before a quiet spirit appears.
- Pale outer rim and darker contour keep the pet readable over busy video at ~112 dp.
"""
import json
import math
from pathlib import Path

FPS = 30
SIZE = 512
H = 390  # visible pet height, ears to paws, in canvas units
OUT = Path(__file__).resolve().parents[2] / "app/src/main/res/raw"

# Marker name -> (start frame, end frame exclusive)
SEGMENTS = {
    "idle_0": (0, 180),
    "idle_1": (180, 360),
    "idle_2": (360, 480),
    "idle_3": (480, 600),
    "idle_4": (600, 720),
    "hit": (720, 752),
    "death": (752, 922),
    "dead": (922, 982),
}
IDLES = ["idle_0", "idle_1", "idle_2", "idle_3", "idle_4"]
OP = 982
FEET = [256, 470]

EASE = ({"x": [0.42], "y": [0]}, {"x": [0.58], "y": [1]})
SETTLE = ({"x": [0.0], "y": [0.65]}, {"x": [0.51], "y": [0.99]})
FALL = ({"x": [0.55], "y": [0]}, {"x": [0.9], "y": [1]})


def rgb(hex_color, alpha=1.0):
    h = hex_color.lstrip("#")
    return [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)] + [alpha]


# ---------- property helpers ----------

def static(v):
    return {"a": 0, "k": v}


class Keys:
    """Keyframe builder; a later key at the same frame replaces the earlier one."""

    def __init__(self):
        self.k = {}

    def add(self, t, v, mode="ease"):
        self.k[int(round(t))] = (v, mode)
        return self

    def track(self):
        return track([(t, v, m) for t, (v, m) in sorted(self.k.items())])


def track(keys):
    """keys: list of (frame, value, mode) with mode in hold|ease|settle|fall|linear. Sorted, unique frames."""
    keys = sorted(keys, key=lambda k: k[0])
    frames = [k[0] for k in keys]
    assert len(frames) == len(set(frames)), f"duplicate keyframe times {frames}"
    out = []
    for t, v, mode in keys:
        kf = {"t": t, "s": v if isinstance(v, list) else [v]}
        if mode == "hold":
            kf["h"] = 1
        elif mode == "linear":
            kf["o"], kf["i"] = {"x": [0], "y": [0]}, {"x": [1], "y": [1]}
        else:
            kf["o"], kf["i"] = {"ease": EASE, "settle": SETTLE, "fall": FALL}[mode]
        out.append(kf)
    return {"a": 1, "k": out}


def seg(name, f=0):
    return SEGMENTS[name][0] + f


def span(name, start=0, end=None):
    s, e = SEGMENTS[name]
    return (s + start, e if end is None else s + end)


def vis_track(spans):
    """Opacity 100 inside the given (start, end) absolute frame spans, 0 elsewhere."""
    keys = {0: 0}
    for _, e in spans:
        if e < OP:
            keys[e] = 0
    for st, _ in spans:
        keys[st] = 100
    return track([(t, v, "hold") for t, v in sorted(keys.items())])


def transform(p=(0, 0), a=(0, 0), s=(100, 100), r=0, o=100):
    def prop(v):
        return v if isinstance(v, dict) else static(list(v) if isinstance(v, tuple) else v)
    return {"ty": "tr", "p": prop(p), "a": prop(a), "s": prop(s), "r": prop(r), "o": prop(o)}


def group(name, items, **tr):
    """items are listed top-first, as Lottie draws them."""
    return {"ty": "gr", "nm": name, "it": items + [transform(**tr)]}


def ellipse(cx, cy, w, h):
    return {"ty": "el", "p": static([cx, cy]), "s": static([w, h])}


def rect(cx, cy, w, h, r):
    return {"ty": "rc", "p": static([cx, cy]), "s": static([w, h]), "r": static(r)}


def path(points, closed=False, smooth=0.0):
    """Polyline; smooth > 0 rounds corners with Catmull-Rom style tangents."""
    n = len(points)
    ins, outs = [], []
    for k, (x, y) in enumerate(points):
        if smooth and (closed or 0 < k < n - 1):
            px, py = points[(k - 1) % n]
            nx, ny = points[(k + 1) % n]
            tx, ty = (nx - px) * smooth, (ny - py) * smooth
            ins.append([-tx, -ty])
            outs.append([tx, ty])
        else:
            ins.append([0, 0])
            outs.append([0, 0])
    return {"ty": "sh", "ks": static({"c": closed, "v": [list(p) for p in points], "i": ins, "o": outs})}


def fluffy_blob(cx, cy, rx, ry, bumps, puff, phase=0.0, vary=0.0):
    """Cloud outline for long fur: round tufts bulging out between valley points on an ellipse.
    puff scales tuft height relative to tuft width; vary makes tufts uneven so it doesn't read as a rosette."""
    verts, ins, outs = [], [], []
    angles = []
    for k in range(bumps):
        jitter = vary * 0.35 * math.sin(k * 2.3 + 1.1) * (2 * math.pi / bumps)
        angles.append(2 * math.pi * k / bumps + phase + jitter)
    for k, t in enumerate(angles):
        x, y = cx + rx * math.cos(t), cy + ry * math.sin(t)
        nx, ny = math.cos(t) / rx, math.sin(t) / ry
        norm = math.hypot(nx, ny)
        nx, ny = nx / norm, ny / norm
        tuft = 2 * math.pi * math.hypot(rx, ry) / math.sqrt(2) / bumps
        h = puff * tuft * 1.33 * (1 + vary * 0.3 * math.sin(k * 1.7))
        tx, ty = -ny, nx
        verts.append([round(x, 2), round(y, 2)])
        outs.append([round(nx * h + tx * tuft * 0.08, 2), round(ny * h + ty * tuft * 0.08, 2)])
        ins.append([round(nx * h - tx * tuft * 0.08, 2), round(ny * h - ty * tuft * 0.08, 2)])
    return {"ty": "sh", "ks": static({"c": True, "v": verts, "i": ins, "o": outs})}


def fill(color, opacity=100):
    return {"ty": "fl", "c": static(color), "o": static(opacity), "r": 1}


def stroke(color, width, opacity=100):
    return {"ty": "st", "c": static(color), "o": static(opacity), "w": static(width), "lc": 2, "lj": 2}


RIM = rgb("#FFF8EF")
CONTOUR_W = 8
INNER_W = 5
FACE_W = 6.5


def silhouette(shape, color, a, rim=True):
    """Outer-silhouette part: fill, dark contour, and a pale rim just outside it for contrast over video."""
    items = [shape, stroke(rgb(a["outline"]), CONTOUR_W), fill(color)]
    if rim:
        items += [shape, stroke(RIM, CONTOUR_W + 8, 85)]
    return items


def inner(shape, color, a):
    return [shape, stroke(rgb(a["inner_line"]), INNER_W), fill(color)]


def shape_layer(name, groups, ind, ks=None):
    """groups are listed bottom-to-top; Lottie draws the first item on top, so they are reversed."""
    return {
        "ddd": 0, "ind": ind, "ty": 4, "nm": name, "sr": 1, "ip": 0, "op": OP, "st": 0, "bm": 0,
        "ks": ks or {"o": static(100), "r": static(0), "p": static([0, 0, 0]), "a": static([0, 0, 0]),
                     "s": static([100, 100, 100])},
        "shapes": list(reversed(groups)),
    }


# ---------- animals ----------

ANIMALS = {
    # White Persian: flat round face, long fur with a ruff, small low ears, big blue eyes
    "cat": {
        "main": "#FFF8EF", "light": "#FFFFFF", "dark": "#EBD8C5", "inner_ear": "#F6B3C2", "nose": "#DE8C9D",
        "outline": "#80685E", "inner_line": "#AD9281", "face_line": "#433A45", "iris": "#79B4E8", "pupil": "#303440",
        "ears": "persian", "tail": "plume", "marks": "none", "fluffy": True,
        "eye_dx": 48, "eye_size": (71, 73), "eye_y": 219, "face_dy": -4, "muzzle": (92, 60), "nose_scale": 0.85,
    },
    "dog": {
        "main": "#E9C49A", "light": "#FFF3E2", "dark": "#9C6B43", "inner_ear": "#9C6B43", "nose": "#3A2A26",
        "outline": "#5E3B22", "inner_line": "#8A6040", "face_line": "#3A2A26", "pupil": "#2B2B3A",
        "ears": "floppy", "tail": "short", "marks": "patch",
        "eye_dx": 50, "eye_size": (50, 59), "eye_y": 219, "face_dy": 0, "muzzle": (100, 64), "nose_scale": 0.88,
    },
    "bunny": {
        "main": "#F4F0F2", "light": "#FFFFFF", "dark": "#D9CCD3", "inner_ear": "#F7B3C4", "nose": "#F27A93",
        "outline": "#7A6570", "inner_line": "#A8929E", "face_line": "#3E3440", "pupil": "#2B2B3A",
        "ears": "long", "tail": "pom", "marks": "none", "head_scale": 1.1,
        "eye_dx": 52, "eye_size": (56, 62), "eye_y": 222, "face_dy": 2, "muzzle": (100, 66), "nose_scale": 1.0,
    },
    "panda": {
        "main": "#FAFAFA", "light": "#FFFFFF", "dark": "#45414C", "inner_ear": "#45414C", "nose": "#242735",
        "outline": "#2E2E36", "inner_line": "#6E6A76", "face_line": "#242735", "pupil": "#242735",
        "ears": "round", "tail": "pom", "marks": "panda",
        "eye_dx": 50, "eye_size": (46, 54), "eye_y": 219, "face_dy": 0, "muzzle": (104, 66), "nose_scale": 1.0,
    },
}

WHITE = rgb("#FFFFFF")
TEAR = rgb("#89C3DE")
TEAR_EDGE = rgb("#4F8FB0")
BANDAGE = rgb("#E8BC78")
BANDAGE_PAD = rgb("#F4D7A5")
BANDAGE_EDGE = rgb("#98764E")

# Per-stage posture, from the design review (H = visible height)
HEAD_DROP = {"idle_0": 0, "idle_1": 0.015 * H, "idle_2": 0.035 * H, "idle_3": 0.06 * H, "idle_4": 0.10 * H}
EAR_OUT = {"idle_0": 0, "idle_1": 8, "idle_2": 18, "idle_3": 26, "idle_4": 34}
EYE_OPEN = {"idle_0": 100, "idle_1": 100, "idle_2": 85, "idle_3": 65, "idle_4": 40}
TAIL_DROOP = {"idle_0": 0, "idle_1": 4, "idle_2": 14, "idle_3": 28, "idle_4": 40}


# ---------- head parts ----------

def ear_shapes(a, side):
    main, inner_c = rgb(a["main"]), rgb(a["inner_ear"])
    x = lambda v: 256 + side * v
    kind = a["ears"]
    if kind == "persian":
        outer = path([(x(96), 150), (x(98), 92), (x(46), 134)], closed=True, smooth=0.2)
        inner_s = [path([(x(90), 140), (x(92), 106), (x(60), 134)], closed=True, smooth=0.2), fill(inner_c)]
        return outer, main, inner_s, (x(72), 146)
    if kind == "floppy":
        outer = path([(x(70), 128), (x(122), 120), (x(142), 240), (x(110), 274), (x(84), 208)], closed=True, smooth=0.18)
        return outer, rgb(a["dark"]), [], (x(96), 128)
    if kind == "long":
        outer = ellipse(x(54), 84, 56, 124)
        inner_s = [ellipse(x(54), 90, 26, 88), fill(inner_c)]
        return outer, main, inner_s, (x(54), 144)
    outer = ellipse(x(92), 126, 70, 66)  # round
    return outer, rgb(a["dark"]), [], (x(92), 150)


def ears(a):
    out = []
    h0, d0, z0 = seg("hit"), seg("death"), seg("dead")
    for side in (-1, 1):
        outer, color, inner_s, base = ear_shapes(a, side)
        k = Keys()
        for name in IDLES:
            k.add(seg(name), side * EAR_OUT[name], "hold")
        # Twitches: quick out, slower back (alive cue)
        twitches = {"idle_0": [88] if side > 0 else [150], "idle_1": [120] if side > 0 else []}
        for name, frames in twitches.items():
            for f in frames:
                d = side * EAR_OUT[name]
                k.add(seg(name, f), d).add(seg(name, f + 2), d - side * 12).add(seg(name, f + 7), d, "hold")
        # Hit: ears lag the head by two frames, flatten, then recover partway
        k.add(h0, side * 26, "hold").add(h0 + 2, side * 26).add(h0 + 6, side * 44).add(h0 + 18, side * 30, "hold")
        # Death: ears sink as the body gives up; head lag during the fall
        k.add(d0, side * 30).add(d0 + 38, side * 40).add(d0 + 54, side * 48, "hold")
        k.add(z0, side * 48, "hold")
        items = inner_s + silhouette(outer, color, a)
        out.append(group(f"ear_{side}", items, p=base, a=base, r=k.track()))
    return out


def eye_look():
    """Pupils lead a glance; the head follows six frames later (head_turn)."""
    k = Keys().add(0, [0, 0], "hold")
    k.add(seg("idle_0", 20), [0, 0]).add(seg("idle_0", 23), [7, -1], "hold").add(seg("idle_0", 62), [7, -1])
    k.add(seg("idle_0", 65), [0, 0], "hold")
    k.add(seg("idle_1"), [0, 2], "hold").add(seg("idle_1", 40), [0, 2]).add(seg("idle_1", 43), [-6, 2], "hold")
    k.add(seg("idle_1", 80), [-6, 2]).add(seg("idle_1", 83), [0, 2], "hold")
    k.add(seg("idle_2"), [0, 4], "hold").add(seg("idle_3"), [0, 6], "hold").add(seg("idle_4"), [-2, 7], "hold")
    k.add(seg("hit"), [0, 0], "hold")
    # Death: briefly looks at the viewer, then the gaze drops
    k.add(seg("death"), [0, -2], "hold").add(seg("death", 27), [0, -2]).add(seg("death", 38), [0, 5], "hold")
    return k.track()


def eye_open_track(side):
    k = Keys()
    for name in IDLES:
        s, e = SEGMENTS[name]
        base = EYE_OPEN[name] - (8 if name == "idle_4" and side < 0 else 0)  # one lid lower when worst
        k.add(s, [100, base], "hold")
        blinks = {"idle_0": [50, 140], "idle_1": [70, 150], "idle_2": [50], "idle_3": [40], "idle_4": [50]}[name]
        slow = IDLES.index(name) >= 2
        for b in blinks:
            # 2 frames closing, 1 closed, 4 reopening (slower when hurt)
            close, hold, reopen = (2, 1, 4) if not slow else (4, 3, 8)
            k.add(s + b, [100, base]).add(s + b + close, [100, 6], "hold").add(s + b + close + hold, [100, 6])
            k.add(s + b + close + hold + reopen, [100, base], "hold")
    h0, d0 = seg("hit"), seg("death")
    # Hit: eyes snap shut (squeeze eyes show), reopen into the hurt look at f13-20
    k.add(h0, [100, 6], "hold").add(h0 + 13, [100, 6]).add(h0 + 20, [100, 70], "hold")
    # Death: wide to the viewer, half-closed after buckling, then slowly closed (f64-79)
    k.add(d0, [100, 78], "hold").add(d0 + 27, [100, 78]).add(d0 + 38, [100, 50], "hold")
    k.add(d0 + 64, [100, 50]).add(d0 + 79, [100, 5], "hold")
    return k.track()


def eyes(a):
    h0, d0 = seg("hit"), seg("death")
    ew, eh = a["eye_size"]
    ey = a["eye_y"]
    pupil = rgb(a["pupil"])
    iris = a.get("iris")
    groups = []
    for side in (-1, 1):
        cx = 256 + side * a["eye_dx"]
        patch = []
        if a["marks"] == "panda":
            patch = [group("patch", [ellipse(cx, ey + 4, 67, 77), fill(rgb(a["dark"]))], r=side * -18,
                           p=(cx, ey + 4), a=(cx, ey + 4))]
        if iris:
            ball = [ellipse(cx, ey + 2, ew * 0.56, eh * 0.62), fill(pupil),
                    ellipse(cx, ey, ew, eh), fill(rgb(iris)), stroke(pupil, 4)]
        else:
            ring = [stroke(WHITE, 3)] if a["marks"] == "panda" else []
            ball = [ellipse(cx, ey, ew, eh), fill(pupil)] + ring
        # One dominant highlight only; tiny secondary ones vanish at small size
        eye = group("eye", [ellipse(cx + ew * 0.2, ey - 12, ew * 0.32, ew * 0.32), fill(WHITE)] + ball,
                    p=(cx, ey), a=(cx, ey), s=eye_open_track(side))
        groups += [eye] + patch
    open_eyes = group("eyes_open", groups, p=eye_look(), o=vis_track([(0, OP)]))

    line = rgb(a["face_line"])
    by = ey - 41 - (10 if a["marks"] == "panda" else 0)
    # Raised inner brow ends: distress rather than fatigue
    lift = Keys().add(0, [0, 0], "hold").add(seg("death"), [0, 0], "hold").add(seg("death", 14), [0, -4], "hold")
    brows = group("brows", [
        path([(256 - 74, by + 12), (256 - 28, by)]), path([(256 + 74, by + 12), (256 + 28, by)]), stroke(line, FACE_W),
    ], p=lift.track(), o=vis_track([span("idle_2"), span("idle_3"), span("idle_4"), (d0, d0 + 80)]))

    squeeze = group("eyes_squeeze", [
        path([(256 - 66, ey - 15), (256 - 34, ey), (256 - 66, ey + 15)]),
        path([(256 + 66, ey - 15), (256 + 34, ey), (256 + 66, ey + 15)]), stroke(line, 7),
    ], o=vis_track([(h0, h0 + 14)]))

    # Peacefully closed eyes once gone: it should read as a loss, not a joke
    closed = []
    for side in (-1, 1):
        cx = 256 + side * a["eye_dx"]
        closed.append(path([(cx - 20, ey - 1), (cx, ey + 9), (cx + 20, ey - 1)], smooth=0.3))
    closed_eyes = group("eyes_closed", closed + [stroke(line, FACE_W)], o=vis_track([(d0 + 79, OP)]))
    # Hide open eyes while squeezed or closed
    open_eyes["it"][-1]["o"] = vis_track([(0, h0), (h0 + 14, d0 + 79)])
    return [squeeze, closed_eyes, brows, open_eyes]


def mouths(a):
    line = rgb(a["face_line"])
    h0, d0 = seg("hit"), seg("death")
    meow = (seg("idle_0", 110), seg("idle_0", 122))
    smile_pts = [(234, 262), (245, 272), (256, 264), (267, 272), (278, 262)]
    soft_pts = [(238, 266), (247, 270), (256, 266), (265, 270), (274, 266)]
    smile = group("smile", [path(smile_pts, smooth=0.2), stroke(line, 5)], o=vis_track([(0, meow[0]), (meow[1], seg("idle_1"))]))
    soft = group("soft_smile", [path(soft_pts, smooth=0.2), stroke(line, 5)], o=vis_track([span("idle_1")]))
    flat = group("flat", [path([(244, 270), (268, 270)]), stroke(line, 5)], o=vis_track([span("idle_2"), (d0 + 40, OP)]))
    frown = group("frown", [path([(238, 278), (256, 268), (274, 278)], smooth=0.25), stroke(line, 5)],
                  o=vis_track([span("idle_3"), span("idle_4"), (h0 + 12, h0 + 32)]))
    open_mouth = group("open", [ellipse(256, 276, 18, 22), fill(line)], o=vis_track([meow, (h0, h0 + 12), (d0 + 27, d0 + 40)]))
    return [open_mouth, frown, flat, soft, smile]


def bandage(cx, cy, w, h, rotation):
    """One rounded strip with a central pad: reads as a plaster, not a bow."""
    return group("bandage", [rect(cx, cy, w * 0.34, h * 0.78, 3), fill(BANDAGE_PAD),
                             rect(cx, cy, w, h, h / 2), stroke(BANDAGE_EDGE, 3), fill(BANDAGE)],
                 p=(cx, cy), a=(cx, cy), r=rotation)


def tears(a):
    groups = []
    for side, delay in ((-1, 0), (1, 40)):
        cx = 256 + side * (a["eye_dx"] + 8)
        top = a["eye_y"] + 28
        ky, ko = Keys().add(0, [cx, top], "hold"), Keys().add(0, 0, "hold")
        for name in ("idle_3", "idle_4"):
            s, e = SEGMENTS[name]
            for start in range(delay + 4, e - s - 34, 80):
                t0 = s + start
                ky.add(t0, [cx, top]).add(t0 + 34, [cx, top + 46], "hold")
                ko.add(t0, 100).add(t0 + 34, 0, "hold")
        drop = [path([(cx, -16), (cx + 9, 6), (cx, 16), (cx - 9, 6)], closed=True, smooth=0.28),
                stroke(TEAR_EDGE, 2.5), fill(TEAR)]
        groups.append(group(f"tear_{side}", drop, p=ky.track(), a=(cx, 0), o=ko.track()))
    return group("tears", groups, o=vis_track([span("idle_3"), span("idle_4")]))


def head_turn():
    """Head follows the pupils by six frames; curious when healthy, a sustained lean when weak."""
    k = Keys().add(0, 0, "hold")
    k.add(seg("idle_0", 26), 0).add(seg("idle_0", 34), 3, "hold").add(seg("idle_0", 68), 3).add(seg("idle_0", 76), 0, "hold")
    # Meow: chin lifts a little
    k.add(seg("idle_0", 106), 0).add(seg("idle_0", 112), -3, "hold").add(seg("idle_0", 122), -3).add(seg("idle_0", 128), 0, "hold")
    k.add(seg("idle_1"), 0, "hold").add(seg("idle_1", 46), 0).add(seg("idle_1", 54), -2, "hold").add(seg("idle_1", 86), -2)
    k.add(seg("idle_1", 94), 0, "hold")
    k.add(seg("idle_2"), -2, "hold").add(seg("idle_3"), -4, "hold").add(seg("idle_4"), -6, "hold")
    h0, d0, z0 = seg("hit"), seg("death"), seg("dead")
    k.add(h0, 0).add(h0 + 3, -6).add(h0 + 9, -6).add(h0 + 15, 0, "hold")
    # Death: head lags the torso by ~10 degrees through the fall
    k.add(d0, 0, "hold").add(d0 + 30, 0).add(d0 + 41, -4).add(d0 + 46, 10).add(d0 + 58, 0, "hold")
    k.add(z0, 0, "hold")
    return k.track()


def head_drop():
    k = Keys()
    for name in IDLES:
        k.add(seg(name), [256, 300 + HEAD_DROP[name]], "hold")
    h0, d0, z0 = seg("hit"), seg("death"), seg("dead")
    k.add(h0, [256, 300 + HEAD_DROP["idle_2"]], "hold")
    # Attempted recovery: head lifts with the chest, then drops three frames after it
    k.add(d0, [256, 300 + HEAD_DROP["idle_4"]], "hold").add(d0 + 15, [256, 300 + HEAD_DROP["idle_4"]])
    k.add(d0 + 26, [256, 300 + HEAD_DROP["idle_4"] - 8], "hold").add(d0 + 30, [256, 300 + HEAD_DROP["idle_4"] - 8])
    k.add(d0 + 41, [256, 300 + HEAD_DROP["idle_4"] + 12], "hold")
    k.add(z0, [256, 300 + HEAD_DROP["idle_4"] + 12], "hold")
    return k.track()


def head(a):
    main, light, dark = rgb(a["main"]), rgb(a["light"]), rgb(a["dark"])
    hs = a.get("head_scale", 1.0)
    parts = []  # bottom to top
    parts += ears(a)
    if a.get("fluffy"):
        parts.append(group("ruff", silhouette(fluffy_blob(256, 238, 138, 116, 13, 0.46, phase=0.1, vary=1.0), dark, a)))
        parts.append(group("face_fur", [fluffy_blob(256, 226, 118, 100, 13, 0.16, vary=0.8), fill(main)]))
    else:
        parts.append(group("head", silhouette(ellipse(256, 222, 252 * hs, 210 * hs), main, a)))
    if a["marks"] == "patch":
        parts.append(group("patch", [ellipse(316, 206, 70, 66), fill(rgb("#D9A876"))]))
    fdy = a["face_dy"]
    mw, mh = a["muzzle"]
    parts.append(group("muzzle", [ellipse(256, 262 + fdy, mw, mh), fill(light)]))
    parts.append(group("blush", [ellipse(176, 256, 29, 16), fill(rgb("#F7A1B0"), 55),
                                 ellipse(336, 256, 29, 16), fill(rgb("#F7A1B0"), 55)]))
    parts += list(reversed(eyes(a)))
    ns = a["nose_scale"]
    parts.append(group("nose", [path([(256 - 12 * ns, 242), (256 + 12 * ns, 242), (256, 242 + 13 * ns)], closed=True, smooth=0.12),
                                fill(rgb(a["nose"]))], p=(0, fdy)))
    parts.append(group("mouth", mouths(a), p=(0, fdy - (4 if a.get("fluffy") else 0))))
    if a["ears"] in ("persian", "long"):
        parts.append(group("whiskers", [path([(204, 258), (154, 250)]), path([(308, 258), (358, 250)]),
                                        stroke(rgb(a["inner_line"]), 3, 70)]))
    hurt_from = lambda first: vis_track([(seg(first), seg("hit")), (seg("hit"), OP)])
    parts.append(group("bandage_forehead", [bandage(300, 150, 0.12 * H, 0.045 * H, 20)], o=hurt_from("idle_1")))
    parts.append(group("bandage_cheek", [bandage(170, 286, 0.10 * H, 0.04 * H, -28)], o=hurt_from("idle_2")))
    parts.append(tears(a))
    return group("head_rig", list(reversed(parts)), p=head_drop(), a=(256, 300), r=head_turn())


# ---------- body parts ----------

def tail(a):
    main, light = rgb(a["main"]), rgb(a["light"])
    k = Keys()
    for name in IDLES:
        s, e = SEGMENTS[name]
        d = TAIL_DROOP[name]
        amp = {"idle_0": 13, "idle_1": 10, "idle_2": 5, "idle_3": 2, "idle_4": 0}[name]
        period = 90 if name in ("idle_0", "idle_1") else 120
        k.add(s, d - amp)
        f = period // 2
        while f < e - s - 1:
            k.add(s + f, d + (amp if (f // (period // 2)) % 2 else -amp))
            f += period // 2
        k.add(e - 1, d - amp, "hold")
    h0, d0, z0 = seg("hit"), seg("death"), seg("dead")
    k.add(h0, 20).add(h0 + 4, -10).add(h0 + 16, 22, "hold")
    # Tail follows the torso five frames late in the fall, then lies still
    k.add(d0, 40, "hold").add(d0 + 44, 40).add(d0 + 59, 70, "hold").add(z0, 70, "hold")
    if a["tail"] == "plume":
        plume = group("plume", [fluffy_blob(398, 326, 20, 52, 5, 0.4), fill(light)]
                      + silhouette(fluffy_blob(396, 334, 40, 82, 6, 0.5, vary=0.9), main, a),
                      p=(396, 330), a=(396, 330), r=22)
        return group("tail", [plume], p=(340, 420), a=(340, 420), r=k.track())
    if a["tail"] == "short":
        pts = [(330, 410), (372, 372), (382, 334)]
        items = [path(pts, smooth=0.25), stroke(main, 20), path(pts, smooth=0.25), stroke(rgb(a["outline"]), 34)]
        shapes = [group("fill", items[:2]), group("outline", items[2:])]
        return group("tail", shapes, p=(330, 410), a=(330, 410), r=k.track())
    return group("tail", silhouette(ellipse(346, 420, 56, 52), light, a), p=(330, 420), a=(330, 420), r=k.track())


def paw(a, side):
    limb = rgb(a["dark"]) if a["marks"] == "panda" else rgb(a["main"])
    cx = 256 + side * 42
    p = Keys()
    s = Keys()
    for name in IDLES:
        inward = -side * 0.015 * H if IDLES.index(name) >= 3 else 0
        p.add(seg(name), [cx + inward, 418], "hold")
        s.add(seg(name), [100, 85 if name == "idle_4" else 100], "hold")  # forelegs bend when weakest
    h0, d0, z0 = seg("hit"), seg("death"), seg("dead")
    p.add(h0, [cx, 418], "hold")
    s.add(h0, [100, 100], "hold")
    p.add(d0, [cx - side * 6, 418], "hold")
    s.add(d0, [100, 85], "hold")
    if side < 0:
        # The attempted recovery: one forepaw reaches forward, then slips
        p.add(d0 + 15, [cx + 6, 418]).add(d0 + 26, [cx - 4, 404], "hold").add(d0 + 27, [cx - 4, 404])
        p.add(d0 + 33, [cx + 2, 428], "hold")
        s.add(d0 + 15, [100, 85]).add(d0 + 26, [104, 104], "hold").add(d0 + 27, [104, 104]).add(d0 + 38, [100, 74], "hold")
    else:
        s.add(d0 + 27, [100, 85]).add(d0 + 38, [100, 74], "hold")
    s.add(z0, [100, 74], "hold")
    return group(f"paw_{side}", inner(ellipse(cx, 418, 50, 62), limb, a), p=p.track(), a=(cx, 418), s=s.track())


def body_parts(a):
    main, light = rgb(a["main"]), rgb(a["light"])
    limb = rgb(a["dark"]) if a["marks"] == "panda" else main
    body_shape = fluffy_blob(256, 392, 94, 76, 9, 0.34, vary=0.8) if a.get("fluffy") else ellipse(256, 382, 212, 172)
    return [
        group("body", silhouette(body_shape, main, a)),
        group("belly", [ellipse(256, 398, 120, 112), fill(light)]),
        group("feet", silhouette(ellipse(204, 458, 74, 40), limb, a, rim=False) + silhouette(ellipse(308, 458, 74, 40), limb, a, rim=False)),
        paw(a, -1),
        paw(a, 1),
    ]


def body_motion():
    """Whole-body motion anchored at the feet: breathing, hop, shivers, the hit and the fall."""
    scale, rot, pos = Keys(), Keys(), Keys()
    for name in IDLES:
        s, e = SEGMENTS[name]
        i = IDLES.index(name)
        period, ay = [(90, 2.6), (90, 2.2), (60, 1.8), (30, 1.3), (40, 1.0)][i]  # calm breaths → shallow panting
        f = 0
        while f + period <= e - s:
            scale.add(s + f, [100, 100]).add(s + f + period // 2, [100 + ay / 2, 100 + ay])
            f += period
        scale.add(e - 1, [100, 100], "hold")

        pos.add(s, FEET, "hold")
        if name == "idle_0":  # one small hop with anticipation
            scale.add(s + 150, [100, 100]).add(s + 154, [103, 96]).add(s + 158, [98, 103]).add(s + 166, [100, 100])
            pos.add(s + 154, FEET).add(s + 160, [256, 470 - 0.04 * H]).add(s + 166, FEET, "settle").add(s + 170, FEET, "hold")
        if i >= 3:  # shivering bursts
            for burst in (24,):
                for n in range(8):
                    pos.add(s + burst + n * 2, [256 + (2.2 if n % 2 else -2.2), 470], "linear")
                pos.add(s + burst + 16, FEET, "hold")

        if name == "idle_4":  # slow lean, an incomplete correction, a pause
            rot.add(s, 0).add(s + 40, -3, "hold").add(s + 60, -3).add(s + 80, -1.5, "hold").add(s + 100, -1.5).add(e - 1, 0, "hold")
        else:
            rot.add(s, 0, "hold")

    h0, d0, z0 = seg("hit"), seg("death"), seg("dead")
    # Hit: generic recoil (the app adds a push along the arrow's direction); paws stay planted
    scale.add(h0, [100, 100]).add(h0 + 3, [103, 97]).add(h0 + 12, [100, 100], "hold")
    rot.add(h0, 0).add(h0 + 3, -4).add(h0 + 12, 0, "hold")
    pos.add(h0, FEET, "hold")
    # Death, following the review's beats
    scale.add(d0, [100, 100], "hold").add(d0 + 15, [100, 100]).add(d0 + 26, [100, 101.5], "hold")  # chest rises: trying
    scale.add(d0 + 27, [100, 101.5]).add(d0 + 38, [103, 90], "hold")  # forelegs buckle, chest drops
    scale.add(d0 + 39, [103, 90]).add(d0 + 54, [92, 92], "hold")
    scale.add(d0 + 80, [92, 92]).add(d0 + 88, [92.6, 93.6]).add(d0 + 104, [92, 92], "hold")  # one last breath
    rot.add(d0, 0, "hold").add(d0 + 39, 0, "fall").add(d0 + 54, -80).add(d0 + 63, -79, "hold")  # tips over, settles
    pos.add(d0, FEET, "hold").add(d0 + 39, FEET, "fall").add(d0 + 54, [372, 372], "hold")
    # Dead: no breathing, no movement
    scale.add(z0, [92, 92], "hold")
    rot.add(z0, -79, "hold")
    pos.add(z0, [372, 372], "hold")
    return {"o": static(100), "r": rot.track(), "p": pos.track(), "a": static(FEET), "s": scale.track()}


def character_layer(a, ind):
    groups = [tail(a)] + body_parts(a) + [head(a)]
    return shape_layer("character", groups, ind, ks=body_motion())


def impact_layer(ind):
    """Three short cream strokes at the point of contact, three frames long."""
    h0 = seg("hit")
    cream = rgb("#FFF1D6")
    strokes = []
    for ang in (-35, 0, 35):
        r = math.radians(ang - 90)
        x1, y1 = 34 * math.cos(r), 34 * math.sin(r)
        x2, y2 = 60 * math.cos(r), 60 * math.sin(r)
        strokes.append(path([(x1, y1), (x2, y2)]))
    burst = group("impact", strokes + [stroke(cream, 9), ], r=0)
    return shape_layer("impact", [burst], ind, ks={
        "o": vis_track([(h0, h0 + 4)]), "r": static(0), "p": static([256, 378, 0]), "a": static([0, 0, 0]),
        "s": static([100, 100, 100])})


def ghost_layer(a, ind):
    d0, z0 = seg("death"), seg("dead")
    body = rgb("#C5CEDD")
    face = rgb("#7E8AA3")
    shapes = [
        group("halo", [ellipse(0, -96, 70, 18), stroke(rgb("#C8B77C"), 6, 60)]),
        group("face", [path([(-24, -24), (-16, -18), (-8, -24)], smooth=0.3), path([(8, -24), (16, -18), (24, -24)], smooth=0.3),
                       path([(-6, -4), (6, -4)]), stroke(face, 4)]),
        group("ghost_ears", [ellipse(-30, -60, 26, 30), ellipse(30, -60, 26, 30), fill(body, 55)]),
        # Rounded taper with two shallow scallops at the bottom
        group("ghost_body", [path([(-44, 6), (-46, -30), (0, -68), (46, -30), (44, 6), (26, 30), (0, 22), (-26, 30)],
                                  closed=True, smooth=0.2), fill(body, 55)]),
    ]
    # Appears only after the body has been still for 24 frames, rises 0.08H over 45 frames, then stays put
    still = d0 + 104
    appear = still + 24
    rise = 0.08 * H
    return shape_layer("ghost", shapes, ind, ks={
        "o": track([(0, 0, "hold"), (appear, 0, "ease"), (appear + 30, 100, "hold"),
                    (z0, 100, "ease"), (z0 + 30, 82, "ease"), (z0 + 59, 100, "hold")]),
        "r": static(0),
        "p": track([(0, [236, 210], "hold"), (appear, [236, 210], "ease"), (appear + 45 if appear + 45 < z0 else z0 - 1, [236, 210 - rise], "hold"),
                    (z0, [236, 210 - rise], "hold")]),
        "a": static([0, 0, 0]), "s": static([80, 80, 100]),
    })


def animal(name):
    a = ANIMALS[name]
    layers = [ghost_layer(a, 1), impact_layer(2), character_layer(a, 3)]
    return {
        "v": "5.12.1", "fr": FPS, "ip": 0, "op": OP, "w": SIZE, "h": SIZE, "nm": f"Doom Scroll {name}",
        "ddd": 0, "assets": [], "layers": layers,
        "markers": [{"tm": s, "cm": m, "dr": e - s} for m, (s, e) in SEGMENTS.items()],
    }


def arrow():
    """Readable over video: pale head with dark outline, coral fletching. Flight and trail are drawn by the app."""
    w, h, op = 96, 256, 10
    shaft = group("shaft", [rect(48, 140, 12, 170, 6), fill(rgb("#9B7455")), stroke(rgb("#39414C"), 3)])
    head_g = group("head", [path([(48, 6), (74, 64), (48, 52), (22, 64)], closed=True), fill(rgb("#E2E8EE")),
                            stroke(rgb("#39414C"), 4)])
    fletch = group("fletching", [
        path([(44, 194), (18, 214), (18, 248), (44, 228)], closed=True), path([(52, 194), (78, 214), (78, 248), (52, 228)], closed=True),
        fill(rgb("#C96570")), stroke(rgb("#39414C"), 3)])
    wobble = {"a": 1, "k": [
        {"t": 0, "s": [-3], "o": EASE[0], "i": EASE[1]},
        {"t": 5, "s": [3], "o": EASE[0], "i": EASE[1]},
        {"t": op, "s": [-3], "h": 1},
    ]}
    layer = shape_layer("arrow", [fletch, shaft, head_g], 1, ks={
        "o": static(100), "r": wobble, "p": static([48, 128, 0]), "a": static([48, 128, 0]),
        "s": static([100, 100, 100])})
    layer["op"] = op
    return {"v": "5.12.1", "fr": FPS, "ip": 0, "op": op, "w": w, "h": h, "nm": "Doom Scroll arrow",
            "ddd": 0, "assets": [], "layers": [layer]}


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name in ANIMALS:
        (OUT / f"animal_{name}.json").write_text(json.dumps(animal(name), separators=(",", ":")))
    (OUT / "arrow.json").write_text(json.dumps(arrow(), separators=(",", ":")))
    print(f"wrote {len(ANIMALS)} animals + arrow to {OUT}")


if __name__ == "__main__":
    main()
