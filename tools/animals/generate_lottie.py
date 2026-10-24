#!/usr/bin/env python3
"""Generates the Doom Scroll animal and arrow Lottie files.

    python3 tools/animals/generate_lottie.py            # writes app/src/main/res/raw/*.json

Every animal shares one rig and one marker contract so the app can treat them alike:
idle_0..idle_4 (looping, progressively hurt), hit, death, dead (looping).
Hurt is cartoon-style only: bandages, droopy ears, tears, dizzy stars, X eyes, halo.
"""
import json
import math
from pathlib import Path

FPS = 30
SIZE = 512
OUT = Path(__file__).resolve().parents[2] / "app/src/main/res/raw"

# Marker name -> (start frame, end frame exclusive)
SEGMENTS = {
    "idle_0": (0, 60),
    "idle_1": (60, 120),
    "idle_2": (120, 180),
    "idle_3": (180, 240),
    "idle_4": (240, 300),
    "hit": (300, 316),
    "death": (316, 361),
    "dead": (361, 421),
}
IDLES = ["idle_0", "idle_1", "idle_2", "idle_3", "idle_4"]
OP = 421

EASE = ({"x": [0.42], "y": [0]}, {"x": [0.58], "y": [1]})
SETTLE = ({"x": [0.0], "y": [0.65]}, {"x": [0.51], "y": [0.99]})


def rgb(hex_color, alpha=1.0):
    h = hex_color.lstrip("#")
    return [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)] + [alpha]


# ---------- property helpers ----------

def static(v):
    return {"a": 0, "k": v}


def track(keys):
    """keys: list of (frame, value, mode) with mode in hold|ease|settle|linear. Sorted, unique frames."""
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
            o, i = EASE if mode == "ease" else SETTLE
            kf["o"], kf["i"] = o, i
        out.append(kf)
    return {"a": 1, "k": out}


def per_segment(values, default):
    """Hold a value per segment: values maps segment name -> value."""
    return track([(start, values.get(name, default), "hold") for name, (start, _) in SEGMENTS.items()])


def visible_in(names):
    return per_segment({n: 100 for n in names}, 0)


def transform(p=(0, 0), a=(0, 0), s=(100, 100), r=0, o=100):
    def prop(v):
        return v if isinstance(v, dict) else static(list(v) if isinstance(v, tuple) else v)
    return {"ty": "tr", "p": prop(p), "a": prop(a), "s": prop(s), "r": prop(r), "o": prop(o)}


def group(name, items, **tr):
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


def star(cx, cy, outer, inner, points=5, rotation=0):
    return {"ty": "sr", "sy": 1, "d": 1, "pt": static(points), "p": static([cx, cy]), "r": static(rotation),
            "ir": static(inner), "is": static(0), "or": static(outer), "os": static(0)}


def fluffy_blob(cx, cy, rx, ry, bumps, puff, phase=0.0):
    """Cloud outline for long fur: round tufts bulging out between valley points on an ellipse.
    puff scales tuft height relative to tuft width (0.5 is about a semicircle)."""
    verts, ins, outs = [], [], []
    for k in range(bumps):
        t = 2 * math.pi * k / bumps + phase
        x, y = cx + rx * math.cos(t), cy + ry * math.sin(t)
        # Outward normal of the ellipse at this point
        nx, ny = math.cos(t) / rx, math.sin(t) / ry
        norm = math.hypot(nx, ny)
        nx, ny = nx / norm, ny / norm
        tuft = 2 * math.pi * math.hypot(rx, ry) / math.sqrt(2) / bumps
        h = puff * tuft * 1.33
        tx, ty = -ny, nx  # tangent, direction of travel
        verts.append([round(x, 2), round(y, 2)])
        outs.append([round(nx * h + tx * tuft * 0.08, 2), round(ny * h + ty * tuft * 0.08, 2)])
        ins.append([round(nx * h - tx * tuft * 0.08, 2), round(ny * h - ty * tuft * 0.08, 2)])
    return {"ty": "sh", "ks": static({"c": True, "v": verts, "i": ins, "o": outs})}


def fill(color, opacity=100):
    return {"ty": "fl", "c": static(color), "o": static(opacity), "r": 1}


def stroke(color, width, opacity=100):
    return {"ty": "st", "c": static(color), "o": static(opacity), "w": static(width), "lc": 2, "lj": 2}


def shape_layer(name, groups, ind, ks=None, parent=None):
    """groups are listed bottom-to-top; Lottie draws the first item on top, so they are reversed."""
    layer = {
        "ddd": 0, "ind": ind, "ty": 4, "nm": name, "sr": 1, "ip": 0, "op": OP, "st": 0, "bm": 0,
        "ks": ks or {"o": static(100), "r": static(0), "p": static([0, 0, 0]), "a": static([0, 0, 0]),
                     "s": static([100, 100, 100])},
        "shapes": list(reversed(groups)),
    }
    if parent is not None:
        layer["parent"] = parent
    return layer


# ---------- animals ----------

ANIMALS = {
    # White Persian: flat round face, long fur with a ruff, small low ears, big blue eyes
    "cat": {
        "main": "#FFF7EE", "light": "#FFFFFF", "dark": "#EBD9C6", "inner_ear": "#F6B3C2",
        "nose": "#F08FA6", "outline": "#B49886", "ears": "persian", "tail": "plume", "marks": "none",
        "fluffy": True, "iris": "#6FAEE6", "eye_dx": 48, "eye_size": (66, 68), "face_dy": -6,
    },
    "dog": {
        "main": "#E9C49A", "light": "#FFF3E2", "dark": "#9C6B43", "inner_ear": "#9C6B43",
        "nose": "#3A2A26", "outline": "#5E3B22", "ears": "floppy", "tail": "short", "marks": "patch",
    },
    "bunny": {
        "main": "#F4F0F2", "light": "#FFFFFF", "dark": "#D9CCD3", "inner_ear": "#F7B3C4",
        "nose": "#F27A93", "outline": "#7A6570", "ears": "long", "tail": "pom", "marks": "none",
    },
    "panda": {
        "main": "#FAFAFA", "light": "#FFFFFF", "dark": "#2E2E36", "inner_ear": "#2E2E36",
        "nose": "#2E2E36", "outline": "#2E2E36", "ears": "round", "tail": "pom", "marks": "panda",
    },
}

EYE_DARK = rgb("#2B2B3A")
WHITE = rgb("#FFFFFF")
TEAR = rgb("#7EC8F2")
STAR_YELLOW = rgb("#FFD54A")
BANDAGE = rgb("#F6DFB5")
BANDAGE_EDGE = rgb("#D6B27F")


def ears(a):
    main, inner, outline = rgb(a["main"]), rgb(a["inner_ear"]), rgb(a["outline"])
    kind = a["ears"]
    # Droop from idle_2 on: ears rotate outward/down around their base
    droop = {"idle_2": 22, "idle_3": 30, "idle_4": 34, "hit": 30, "death": 40, "dead": 40}
    out = []
    for side in (-1, 1):
        x = lambda v: 256 + side * v  # mirror around the face centre
        if kind == "pointy":
            shapes = [path([(x(110), 172), (x(96), 66), (x(30), 128)], closed=True, smooth=0.08),
                      stroke(outline, 6), fill(main)]
            inner_shapes = [path([(x(100), 160), (x(92), 92), (x(48), 132)], closed=True, smooth=0.08), fill(inner)]
            base = (x(70), 150)
        elif kind == "persian":
            shapes = [path([(x(96), 150), (x(98), 92), (x(46), 134)], closed=True, smooth=0.2),
                      stroke(outline, 5), fill(main)]
            inner_shapes = [path([(x(90), 140), (x(92), 106), (x(60), 134)], closed=True, smooth=0.2), fill(inner),
                            path([(x(84), 142), (x(86), 118), (x(70), 136)], closed=True, smooth=0.2), fill(rgb(a["light"]))]
            base = (x(72), 146)
        elif kind == "floppy":
            shapes = [path([(x(70), 128), (x(122), 120), (x(140), 230), (x(108), 262), (x(84), 200)],
                           closed=True, smooth=0.18), stroke(outline, 6), fill(rgb(a["dark"]))]
            inner_shapes = []
            base = (x(96), 128)
        elif kind == "long":
            shapes = [ellipse(x(52), 70, 54, 150), stroke(outline, 6), fill(main)]
            inner_shapes = [ellipse(x(52), 76, 26, 110), fill(inner)]
            base = (x(52), 140)
        else:  # round
            shapes = [ellipse(x(92), 126, 70, 66), stroke(outline, 6), fill(rgb(a["dark"]))]
            inner_shapes = []
            base = (x(92), 150)
        rotation = per_segment({k: side * v for k, v in droop.items()}, 0)
        out.append(group(f"ear_{side}", [group("inner", inner_shapes), group("outer", shapes)][::-1],
                         p=base, a=base, r=rotation))
    return out


def tail(a):
    main, outline = rgb(a["main"]), rgb(a["outline"])
    swish = track(
        [(s + f, v, "ease") for name in IDLES for s, _ in [SEGMENTS[name]] for f, v in ((0, -10), (30, 10), (59, -10))]
        + [(SEGMENTS["hit"][0], 25, "settle"), (SEGMENTS["death"][0], 0, "ease"), (SEGMENTS["dead"][0], -30, "hold")]
    )
    if a["tail"] == "plume":
        plume = group("plume", [fluffy_blob(396, 334, 40, 82, 10, 0.45), stroke(outline, 5), fill(main),
                                fluffy_blob(398, 326, 22, 56, 8, 0.4), fill(rgb(a["light"]))],
                      p=(396, 330), a=(396, 330), r=22)
        return group("tail", [plume], p=(340, 420), a=(340, 420), r=swish)
    if a["tail"] in ("long", "short"):
        points = [(330, 420), (410, 380), (420, 300), (392, 262)] if a["tail"] == "long" else [(330, 410), (372, 372), (380, 338)]
        # Outline pass under the colour pass, each in its own group so the strokes don't stack
        shapes = [group("tail_fill", [path(points, smooth=0.22), stroke(main, 22)]),
                  group("tail_outline", [path(points, smooth=0.22), stroke(outline, 34)])]
    else:  # pom
        shapes = [ellipse(346, 420, 56, 52), stroke(outline, 6), fill(rgb(a["light"]))]
    return group("tail", shapes, p=(330, 420), a=(330, 420), r=swish)


def eyes(a):
    open_in = ["idle_0", "idle_1", "idle_2", "idle_3", "idle_4"]
    blink = track(
        [(s + f, [100, v], "ease") for name in open_in for s, _ in [SEGMENTS[name]]
         for f, v in ((0, 100), (40, 100), (43, 8), (46, 100))]
        + [(SEGMENTS["hit"][0], [100, 100], "hold")]
    )
    groups = []
    ew, eh = a.get("eye_size", (44, 52))
    iris = a.get("iris")
    for side in (-1, 1):
        cx = 256 + side * a.get("eye_dx", 50)
        patch = []
        if a["marks"] == "panda":
            patch = [group("patch", [ellipse(cx, 220, 74, 86), fill(rgb(a["dark"]))], r=side * -18,
                           p=(cx, 220), a=(cx, 220))]
        ball = [ellipse(cx, 215, ew, eh), fill(EYE_DARK)]
        if iris:
            ball = [ellipse(cx, 217, ew * 0.56, eh * 0.62), fill(EYE_DARK),
                    ellipse(cx, 215, ew, eh), fill(rgb(iris)), stroke(EYE_DARK, 4)]
        eye = group("eye", [ellipse(cx + ew * 0.2, 203, ew * 0.3, ew * 0.3), fill(WHITE),
                            ellipse(cx - ew * 0.16, 228, ew * 0.15, ew * 0.15), fill(WHITE)] + ball,
                    p=(cx, 215), a=(cx, 215), s=blink)
        groups += patch + [eye]
    open_eyes = group("eyes_open", groups[::-1], o=visible_in(open_in))

    # Sad brows from idle_2: raised inner ends ("puppy-dog eyes") read as sadness and prompt caretaking
    brows = group("brows", [
        path([(184, 178), (228, 166)]), stroke(EYE_DARK, 6),
        path([(328, 178), (284, 166)]), stroke(EYE_DARK, 6),
    ], o=visible_in(["idle_2", "idle_3", "idle_4"]))

    squeeze = group("eyes_squeeze", [
        path([(190, 200), (222, 215), (190, 230)]), stroke(EYE_DARK, 7),
        path([(322, 200), (290, 215), (322, 230)]), stroke(EYE_DARK, 7),
    ], o=track([(0, 0, "hold"), (SEGMENTS["hit"][0], 100, "hold"), (SEGMENTS["death"][0] + 8, 0, "hold")]))

    x_eyes = group("eyes_x", [
        path([(190, 199), (222, 231)]), stroke(EYE_DARK, 7), path([(222, 199), (190, 231)]), stroke(EYE_DARK, 7),
        path([(290, 199), (322, 231)]), stroke(EYE_DARK, 7), path([(322, 199), (290, 231)]), stroke(EYE_DARK, 7),
    ], o=track([(0, 0, "hold"), (SEGMENTS["death"][0] + 8, 100, "hold")]))
    return [open_eyes, brows, squeeze, x_eyes]


def mouths(a):
    dark = rgb(a["outline"])
    smile = group("mouth_smile", [path([(234, 262), (245, 272), (256, 264), (267, 272), (278, 262)], smooth=0.2),
                                  stroke(dark, 5)], o=visible_in(["idle_0", "idle_1"]))
    flat = group("mouth_flat", [path([(240, 270), (272, 270)]), stroke(dark, 5)], o=visible_in(["idle_2"]))
    frown = group("mouth_frown", [path([(236, 278), (256, 266), (276, 278)], smooth=0.25), stroke(dark, 5)],
                  o=visible_in(["idle_3", "idle_4", "dead"]))
    gasp = group("mouth_gasp", [ellipse(256, 276, 18, 22), fill(dark)], o=visible_in(["hit", "death"]))
    return [smile, flat, frown, gasp]


def bandage(cx, cy, w, h, rotation):
    return [group("strip", [rect(cx, cy, w, h, h / 2), stroke(BANDAGE_EDGE, 2.5), fill(BANDAGE),
                            rect(cx, cy, w * 0.34, h * 0.8, 3), fill(rgb("#EBC994"))],
                  p=(cx, cy), a=(cx, cy), r=rotation)]


def tears():
    groups = []
    for side, delay in ((-1, 0), (1, 12)):
        cx = 256 + side * 58
        keys_y, keys_o = [], []
        for name in ("idle_3", "idle_4"):
            s, e = SEGMENTS[name]
            for loop in (0, 30):
                t0 = s + loop + delay % 30
                if t0 + 26 >= e:
                    t0 = s + loop
                keys_y += [(t0, [cx, 244], "ease"), (t0 + 26, [cx, 290], "hold")]
                keys_o += [(t0, 100, "ease"), (t0 + 26, 0, "hold")]
        drop = [path([(cx, -12 + 0), (cx + 7, 4), (cx, 10), (cx - 7, 4)], closed=True, smooth=0.25), fill(TEAR)]
        groups.append(group(f"tear_{side}", drop, p=track(keys_y + [(0, [cx, 244], "hold")] if keys_y[0][0] else keys_y),
                            a=(cx, 0), o=track(keys_o + ([(0, 0, "hold")] if keys_o[0][0] else []))))
    return group("tears", groups, o=visible_in(["idle_3", "idle_4"]))


def character_layer(a, ind):
    main, light, dark, outline = rgb(a["main"]), rgb(a["light"]), rgb(a["dark"]), rgb(a["outline"])
    limb = dark if a["marks"] == "panda" else main

    fluffy = a.get("fluffy", False)
    body_shape = fluffy_blob(256, 392, 94, 76, 12, 0.32) if fluffy else ellipse(256, 382, 212, 172)
    body = [
        group("body", [body_shape, stroke(outline, 6 if not fluffy else 5), fill(main)]),
        group("belly", [ellipse(256, 398, 120, 112), fill(light)]),
        group("feet", [ellipse(204, 458, 74, 40), stroke(outline, 6), fill(limb),
                       ellipse(308, 458, 74, 40), stroke(outline, 6), fill(limb)]),
        group("paws", [ellipse(214, 418, 50, 62), stroke(outline, 6), fill(limb),
                       ellipse(298, 418, 50, 62), stroke(outline, 6), fill(limb)]),
    ]

    if fluffy:
        head_parts = ears(a) + [
            # Ruff: the long fur framing a Persian's face
            group("ruff", [fluffy_blob(256, 238, 138, 116, 16, 0.42, phase=0.1), stroke(outline, 5), fill(rgb(a["dark"]))]),
            group("head", [fluffy_blob(256, 226, 118, 100, 18, 0.14), fill(main)]),
        ]
    else:
        head_parts = ears(a) + [
            group("head", [ellipse(256, 222, 252, 210), stroke(outline, 6), fill(main)]),
        ]
    if a["marks"] == "stripes":
        head_parts.append(group("stripes", [
            path([(234, 126), (238, 150)]), stroke(dark, 8),
            path([(256, 120), (256, 148)]), stroke(dark, 8),
            path([(278, 126), (274, 150)]), stroke(dark, 8),
        ]))
    if a["marks"] == "patch":
        head_parts.append(group("patch", [ellipse(316, 206, 74, 70), fill(rgb("#D9A876"))]))
    face_dy = a.get("face_dy", 0)
    head_parts += [
        group("muzzle", [ellipse(256, 262 + face_dy, 92 if fluffy else 112, 60 if fluffy else 72), fill(light)]),
        group("blush", [ellipse(176, 256, 36, 18), fill(rgb("#F7A1B0"), 55),
                        ellipse(336, 256, 36, 18), fill(rgb("#F7A1B0"), 55)]),
    ] + eyes(a) + [
        group("nose", [path([(246, 242), (266, 242), (256, 253)], closed=True, smooth=0.12) if fluffy
                       else path([(243, 242), (269, 242), (256, 257)], closed=True, smooth=0.12),
                       fill(rgb(a["nose"]))], p=(0, face_dy)),
        group("mouth", mouths(a), p=(0, face_dy - (6 if fluffy else 0))),
    ]
    if a["ears"] in ("pointy", "long", "persian"):
        head_parts.append(group("whiskers", [
            path([(204, 258), (150, 250)]), path([(204, 268), (150, 276)]),
            path([(308, 258), (362, 250)]), path([(308, 268), (362, 276)]),
            stroke(outline, 3, 70),
        ]))
    head_parts += [
        group("bandage_head", bandage(306, 138, 72, 24, 40) + bandage(306, 138, 72, 24, -40),
              o=visible_in(["idle_1", "idle_2", "idle_3", "idle_4", "hit", "death", "dead"])),
        group("bandage_cheek", bandage(174, 236, 56, 20, -22),
              o=visible_in(["idle_2", "idle_3", "idle_4", "hit", "death", "dead"])),
        tears(),
    ]
    tilt = per_segment({"idle_3": -4, "idle_4": 0, "dead": -6}, 0)
    head = group("head_rig", head_parts[::-1], p=(256, 300), a=(256, 300), r=tilt)

    groups = [tail(a)] + body + [head]

    # Whole-body motion, anchored at the feet so squash grows from the ground
    breathe, sway, pos, fade = [], [], [], []
    for name in IDLES:
        s, _ = SEGMENTS[name]
        breathe += [(s, [100, 100], "ease"), (s + 30, [101.5, 103], "ease"), (s + 59, [100, 100], "hold")]
        amp = 5 if name == "idle_4" else 0
        sway += [(s, -amp, "ease"), (s + 30, amp, "ease"), (s + 59, -amp, "hold")]
    h0, d0, z0 = SEGMENTS["hit"][0], SEGMENTS["death"][0], SEGMENTS["dead"][0]
    breathe += [(h0, [114, 86], "settle"), (h0 + 5, [94, 106], "settle"), (h0 + 10, [100, 100], "hold"),
                (d0, [100, 100], "ease"), (d0 + 24, [104, 90], "hold"), (z0, [104, 90], "hold")]
    sway += [(h0, 0, "hold"), (d0, 0, "ease"), (d0 + 24, -5, "hold"), (z0, -5, "hold")]
    pos = [(0, [256, 470], "hold"), (h0, [256, 470], "linear")]
    for k, dx in enumerate((-14, 12, -9, 6, -3, 0)):
        pos.append((h0 + 1 + k * 2, [256 + dx, 470], "linear"))
    pos[-1] = (pos[-1][0], pos[-1][1], "hold")
    pos += [(d0, [256, 470], "ease"), (d0 + 24, [256, 486], "hold")]
    ks = {
        "o": static(100), "r": track(sway), "p": track(pos), "a": static([256, 470]),
        "s": track(breathe),
    }
    return shape_layer("character", groups, ind, ks=ks)


def stars_layer(ind):
    s, e = SEGMENTS["idle_4"]
    groups = []
    for k in range(3):
        keys = []
        for f in range(s, e, 3):
            ang = 2 * math.pi * ((f - s) / (e - s)) + k * 2 * math.pi / 3
            keys.append((f, [256 + 92 * math.cos(ang), 98 + 22 * math.sin(ang)], "linear"))
        keys.append((e - 1, keys[0][1], "hold"))
        spin = track([(s, k * 40, "linear"), (e - 1, k * 40 + 360, "hold")])
        groups.append(group(f"star_{k}", [star(0, 0, 15, 6.5), stroke(rgb("#E0A800"), 2.5), fill(STAR_YELLOW)],
                            p=track(keys), r=spin))
    return shape_layer("dizzy_stars", groups, ind, ks={
        "o": visible_in(["idle_4"]), "r": static(0), "p": static([0, 0, 0]), "a": static([0, 0, 0]),
        "s": static([100, 100, 100])})


def impact_layer(ind):
    h0 = SEGMENTS["hit"][0]
    burst = group("burst", [star(0, 0, 70, 34, points=8), fill(rgb("#FFF3B0")), stroke(rgb("#FFC93C"), 4)])
    return shape_layer("impact", [burst], ind, ks={
        "o": track([(0, 0, "hold"), (h0, 100, "ease"), (h0 + 9, 0, "hold")]),
        "r": static(12), "p": static([256, 370, 0]), "a": static([0, 0, 0]),
        "s": track([(0, [0, 0], "hold"), (h0, [30, 30], "settle"), (h0 + 9, [130, 130], "hold")]),
    })


def ghost_layer(a, ind):
    d0, z0 = SEGMENTS["death"][0], SEGMENTS["dead"][0]
    ghost_white = rgb("#FFFFFF")
    edge = rgb("#B9C6E3")
    shapes = [
        group("ghost_body", [path([(-46, 10), (-46, -30), (0, -66), (46, -30), (46, 10), (30, 34), (15, 18),
                                   (0, 36), (-15, 18), (-30, 34)], closed=True, smooth=0.14),
                             stroke(edge, 4), fill(ghost_white)]),
        group("ghost_ears", [path([(-38, -40), (-34, -76), (-12, -58)], closed=True, smooth=0.1),
                             path([(38, -40), (34, -76), (12, -58)], closed=True, smooth=0.1),
                             stroke(edge, 4), fill(ghost_white)]),
        group("ghost_face", [path([(-24, -26), (-12, -14)]), path([(-12, -26), (-24, -14)]),
                             path([(12, -26), (24, -14)]), path([(24, -26), (12, -14)]),
                             stroke(rgb("#8090B0"), 4), path([(-8, 0), (8, 0)], smooth=0), stroke(rgb("#8090B0"), 3)]),
        group("halo", [ellipse(0, -98, 74, 20), stroke(rgb("#FFC93C"), 7)],
              s=track([(0, [0, 0], "hold"), (d0 + 22, [0, 0], "settle"), (d0 + 34, [100, 100], "hold")]),
              p=(0, -98), a=(0, -98)),
    ]
    bob = [(0, [256, 190], "hold"), (d0 + 8, [256, 190], "ease"), (d0 + 40, [256, 118], "hold"),
           (z0, [256, 118], "ease"), (z0 + 30, [256, 108], "ease"), (z0 + 59, [256, 118], "hold")]
    return shape_layer("ghost", shapes, ind, ks={
        "o": track([(0, 0, "hold"), (d0 + 8, 0, "ease"), (d0 + 26, 85, "hold")]),
        "r": track([(0, 0, "hold"), (z0, -4, "ease"), (z0 + 30, 4, "ease"), (z0 + 59, -4, "hold")]),
        "p": track(bob), "a": static([0, 0, 0]), "s": static([80, 80, 100]),
    })


def animal(name):
    a = ANIMALS[name]
    layers = [ghost_layer(a, 1), impact_layer(2), stars_layer(3), character_layer(a, 4)]
    return {
        "v": "5.12.1", "fr": FPS, "ip": 0, "op": OP, "w": SIZE, "h": SIZE, "nm": f"Doom Scroll {name}",
        "ddd": 0, "assets": [], "layers": layers,
        "markers": [{"tm": s, "cm": m, "dr": e - s} for m, (s, e) in SEGMENTS.items()],
    }


def arrow():
    w, h, op = 96, 256, 10
    shaft = group("shaft", [rect(48, 140, 10, 170, 5), fill(rgb("#8B5A2B")), stroke(rgb("#5E3B22"), 2)])
    head = group("head", [path([(48, 8), (70, 62), (48, 52), (26, 62)], closed=True), fill(rgb("#C9D3DD")),
                          stroke(rgb("#6B7785"), 3)])
    fletch = group("fletching", [
        path([(44, 196), (20, 214), (20, 246), (44, 228)], closed=True), path([(52, 196), (76, 214), (76, 246), (52, 228)], closed=True),
        fill(rgb("#E85A5A")), stroke(rgb("#A83A3A"), 2.5)])
    wobble = {"a": 1, "k": [
        {"t": 0, "s": [-4], "o": EASE[0], "i": EASE[1]},
        {"t": 5, "s": [4], "o": EASE[0], "i": EASE[1]},
        {"t": op, "s": [-4], "h": 1},
    ]}
    layer = shape_layer("arrow", [fletch, shaft, head], 1, ks={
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
