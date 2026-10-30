#!/usr/bin/env python3
"""Free few-frame test scenes from the Motion Lab's pictures.

    python3 tools/frames/from_lab.py pigeon panda catbooks dog

Reads app/src/labScenes/assets/living/<id>/ (the recipe engine's test scenes: victim, woken?, hurt,
final, thrower?, thrown pictures, label.txt, recipe.json) and writes a frame scene to
app/src/labScenes/assets/scenes/<id>/: the pictures as f000.webp... and a scene.json that swaps them
by stage. Only debug and profile builds bundle these.
"""
import json
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
LAB = ROOT / "app/src/labScenes/assets/living"
OUT = ROOT / "app/src/labScenes/assets/scenes"


def convert(scene_id):
    src = LAB / scene_id
    recipe = json.loads((src / "recipe.json").read_text())
    dst = OUT / scene_id
    if dst.exists():
        shutil.rmtree(dst)
    dst.mkdir(parents=True)

    frames, ids = [], {}
    for slot in ("victim", "woken", "hurt", "final", "thrower", "thrown"):
        picture = src / f"{slot}.webp"
        if picture.is_file():
            name = f"f{len(frames):03d}.webp"
            shutil.copyfile(picture, dst / name)
            ids[slot] = len(frames)
            frames.append(name)

    v, h, f, t = ids["victim"], ids["hurt"], ids["final"], ids["thrown"]
    w = ids.get("woken", h)
    clips = {
        "idle0": {"frames": [v], "fps": 1},
        "hit0": {"frames": [w, w], "fps": 4},
        "idle1": {"frames": [h], "fps": 1},
        "hit1": {"frames": [f, h], "fps": 6},
        "death": {"frames": [h, f], "fps": 3},
        "dead": {"frames": [f], "fps": 1},
        "thrown": {"frames": [t], "fps": 1},
    }
    thrown = recipe.get("thrown", {})
    arrives = thrown.get("arrives")
    where = (recipe.get("damage") or {}).get("where") or [{"x": 0.5, "y": 0.5}]
    toss = {
        "edges": ["TOP"] if arrives == "DROP" else ["LEFT", "RIGHT", "TOP", "BOTTOM"],
        "thrown": {
            "clip": "thrown",
            "size": min(1.0, max(0.05, float(thrown.get("size", 0.2)))),
            "to": {"x": where[0]["x"], "y": where[0]["y"]},
            "lift": 0.3 if arrives == "THROW_ARC" else 0,
            "ms": 700,
            # A point-first picture points up, not right; it would need turning first
            "turns": False,
        },
    }
    if "thrower" in ids:
        clips["hand"] = {"frames": [ids["thrower"]] * 4, "fps": 8}
        toss["thrower"] = {"clip": "hand", "size": 0.4, "faces": "NONE", "release": 2}

    scene = {
        "format": 1,
        "name": (src / "label.txt").read_text().strip(),
        "frames": frames,
        "clips": clips,
        "stages": [
            {"from": 0, "idle": "idle0", "hit": "hit0"},
            {"from": 0.5, "idle": "idle1", "hit": "hit1"},
            {"from": 1, "idle": "dead", "enter": "death"},
        ],
        "throw": toss,
        "about": {"madeBy": "Motion Lab pictures"},
    }
    (dst / "scene.json").write_text(json.dumps(scene, indent=1) + "\n")
    print(f"{scene_id}: {len(frames)} frames")


if __name__ == "__main__":
    for scene_id in sys.argv[1:]:
        convert(scene_id)
