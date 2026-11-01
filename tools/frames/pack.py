#!/usr/bin/env python3
"""Makes a .doompet pack from a scene folder (scene.json and its frames).

Usage: python3 tools/frames/pack.py <scene dir> <out.doompet>

The format is defined in docs/scene-format/. The phone checks the pack in full when it is imported, so this
only refuses what would make a pack it can't build: no scene.json, or a frame that isn't there.
"""
import hashlib
import json
import os
import sys
import uuid
import zipfile


def main(scene_dir, out):
    with open(os.path.join(scene_dir, "scene.json"), "rb") as f:
        scene_bytes = f.read()
    names = json.loads(scene_bytes)["frames"]
    missing = [n for n in names if not os.path.isfile(os.path.join(scene_dir, n))]
    if missing:
        sys.exit(f"Missing frames: {', '.join(missing)}")

    files = {"scene.json": scene_bytes}
    for name in names:
        with open(os.path.join(scene_dir, name), "rb") as f:
            files[name] = f.read()
    manifest = {
        "format": "doompet",
        "schema": 2,
        "minRenderer": 1,
        "id": str(uuid.uuid4()),
        "revision": 1,
        "files": {name: hashlib.sha256(data).hexdigest() for name, data in files.items()},
    }
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("manifest.json", json.dumps(manifest, indent=2))
        for name, data in files.items():
            z.writestr(name, data)
    print(f"{out}: {len(names)} frames, {os.path.getsize(out) // 1024} KB")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
