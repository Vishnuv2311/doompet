#!/usr/bin/env python3
"""Copies the Motion Lab's real-image test scenes into the app, for debug and profile builds only.

Reads real/scenes/<id>.json (the lab's recipe shape) and real/web/<id>/*.webp, and writes
app/src/labScenes/assets/living/<id>/ with recipe.json (the app's Recipe shape, see
scene/living/Recipe.kt), the images and label.txt (the chip label). Replaces what is there.

Usage: python3 tools/motion-lab/to_app.py
"""
import json
import pathlib
import shutil

HERE = pathlib.Path(__file__).resolve().parent
SCENES = HERE / "real" / "scenes"
WEB = HERE / "real" / "web"
OUT = HERE.parent.parent / "app" / "src" / "labScenes" / "assets" / "living"
SLOTS = ("victim", "woken", "hurt", "final", "thrown", "mark", "stays", "thrower")


def pt(p):
    return None if p is None else {"x": p[0], "y": p[1]}


def emoji(art, slot):
    return (art.get(slot) or {}).get("emoji")


def recipe(lab):
    art = lab["art"]
    state = lab["state"]
    thrown = lab["thrown"]
    damage = lab["damage"]
    stays = lab["stays"]
    thrower = lab.get("thrower")
    creature = lab["life"] == "CREATURE"
    return {
        "being": lab["life"],
        # The real-image scenes carry no eye points; a creature has a face
        "face": creature,
        "sleep": {"start": state["start"], "dozesOff": state["dozesOff"], "zzzFrom": pt(state["zzzFrom"])},
        "thrower": None if thrower is None else {
            "action": thrower["action"], "faces": thrower["faces"], "size": thrower["size"],
        },
        "thrown": {
            "arrives": thrown["arrives"],
            "spin": thrown.get("spin", True),
            "pointFirst": thrown.get("pointFirst", False),
            "tip": thrown.get("tip", "UP"),
            "size": thrown["size"],
            "target": pt(thrown.get("target")),
            "then": thrown.get("then", "AUTO"),
            # What stays is the thrown thing itself when the lab drew both with the same art
            "staysIsThrown": stays["mode"] != "NONE" and emoji(art, "stays") is not None
            and emoji(art, "stays") == emoji(art, "thrown"),
        },
        "impact": {"burst": lab["impact"]["burst"]},
        "damage": {
            "kind": damage["kind"],
            "where": [pt(p) for p in (damage.get("where") or [])],
            "color": damage.get("color"),
            # A scene without damage leaves these out; the app's defaults
            "size": damage.get("size", 0.18),
            "swells": damage.get("swells", False),
            "redness": damage.get("redness", False),
        },
        "stays": {"mode": stays["mode"], "at": pt(stays["at"]), "size": stays["size"], "cap": stays["cap"]},
        "idle": {k: (pt(v) if k == "at" else v) for k, v in lab["idle"].items()},
        "hurt": {k: (pt(v) if k == "at" else v) for k, v in lab["hurt"].items()},
        "dead": lab["dead"]["move"],
        "perReel": {k: (pt(v) if k in ("at", "smokeFrom") else v) for k, v in lab["perReel"].items()},
        "finale": {
            "transition": lab["atLimit"]["transition"], "then": lab["atLimit"]["then"], "at": pt(lab["atLimit"]["at"]),
        },
        "needsFrames": lab.get("needsFrames") or [],
    }


def main():
    if OUT.exists():
        shutil.rmtree(OUT)
    for path in sorted(SCENES.glob("*.json")):
        scene_id = path.stem
        scene = json.loads(path.read_text())
        out = OUT / scene_id
        out.mkdir(parents=True)
        (out / "recipe.json").write_text(json.dumps(recipe(scene["recipe"]), ensure_ascii=False, indent=1) + "\n")
        (out / "label.txt").write_text(scene["label"] + "\n")
        for slot in SLOTS:
            src = WEB / scene_id / f"{slot}.webp"
            if src.exists():
                shutil.copyfile(src, out / f"{slot}.webp")
        print(scene_id)


if __name__ == "__main__":
    main()
