# DoomPet scene format

A frame scene is an animation the phone plays over reel apps. A small pet (an animal, a car, anything) sits on screen and takes a hit for every reel scrolled, and reaches its end at the daily limit. The phone is a player: nothing about any one scene is coded in the app, so the pet, the moves, the damage and the ending are all yours.

A scene is a `.doompet` file: a zip holding `manifest.json`, `scene.json` and the frames.

This folder is the format's one definition:

- `scene.schema.json`: the JSON Schema for `scene.json`.
- `examples/valid/`: scenes the app accepts.
- `examples/broken/`: scenes the app refuses, with `expected.json` giving a piece of each reason. A checker for this format should refuse the same files.
- `examples/server-made.doompet`: a pack made by the Our AI server's writer, which the app's reader is tested on.

To make a pack from a folder holding `scene.json` and its frames, run `python3 tools/frames/pack.py <folder> <out.doompet>`.

## The zip

- Every entry sits at the top level, with no folders. A Mac's `__MACOSX` entries make the pack invalid, so zip with `zip -X -j`.
- Allowed names: `manifest.json`, `scene.json`, and frames matching `[a-z0-9][a-z0-9_-]{0,39}.webp`.
- Entries can be in any order, compressed or stored.
- The zip holds exactly the files `scene.json` names, plus `scene.json` and `manifest.json`. Nothing extra.

## Caps

| What | Cap |
|---|---|
| Frames in a scene | 300 |
| Frame width and height | 1024 px |
| Any one file | 1 MiB |
| The whole pack, unzipped | 32 MiB |
| Entries in the zip | 302 |

Frames are WebP with transparency. The test scenes' frames are at most 384 px and run 2-30 KB.

## manifest.json

```json
{
  "format": "doompet",
  "schema": 2,
  "minRenderer": 1,
  "id": "3f0c2a4e-8d1b-4f6a-9b7e-2c5d8e1f4a70",
  "revision": 1,
  "files": {
    "scene.json": "<SHA-256 in lowercase hex>",
    "f000.webp": "<SHA-256 in lowercase hex>"
  }
}
```

- `id`: 8 to 64 letters, digits and hyphens. Installing never overwrites a scene, even one with the same id.
- `files`: every file except the manifest itself.
- The scene's name comes from `scene.json`. A `name` here is ignored.

## scene.json

```json
{
  "format": 1,
  "name": "Pigeon and pebbles",
  "frames": ["f000.webp", "f001.webp", "f002.webp", "f003.webp", "f004.webp", "f005.webp"],
  "weights": [100, 40, 100, 100, 100, 100],
  "clips": {
    "calm": { "frames": [0, 1], "fps": 2 },
    "flinch": { "frames": [2, 2, 0], "fps": 8 },
    "fall": { "frames": [3, 4], "fps": 6 },
    "dead": { "frames": [4], "fps": 1 },
    "pebble": { "frames": [5], "fps": 1 }
  },
  "stages": [
    { "from": 0, "idle": "calm", "hit": "flinch" },
    { "from": 1, "idle": "dead", "enter": "fall" }
  ],
  "box": { "size": 1.5, "widgetX": 0.1, "widgetY": 0.1 },
  "throw": {
    "edges": ["LEFT", "RIGHT"],
    "thrown": { "clip": "pebble", "size": 0.12, "to": { "x": 0.45, "y": 0.4 }, "lift": 0.3, "ms": 700 }
  },
  "about": { "description": "A pigeon hit by pebbles", "madeBy": "your AI" }
}
```

Extra fields are ignored.

- **`format`**: always 1.
- **`name`**: 1 to 60 characters, not blank.
- **`frames`**: every picture, each named once. A frame's id is its index in this list.
- **`weights`** (optional): one per frame, 1 to 100, for users who choose to show fewer frames. Give the frames that tell the story the highest weights, the frames that make a motion readable the middle ones, and in-betweens that only add smoothness the lowest. At the fewest frames each clip shows only its highest-weight frame, so a hit clip that ends on the calm pose gives its flinch 100 too. With no weights, every frame is 100.
- **`clips`**: named runs of frame ids at a frame rate of 1 to 60. Repeating an id holds that picture, so few frames can still have timing. Idle and in-flight clips loop; everything else plays once.
- **`stages`**: 2 to 64, in order. Each starts at a fraction of the daily limit: the first at 0, and the last at 1, which is the end. Fractions keep a scene working at any limit.
  - `idle`: plays while nothing is happening.
  - `hit` (optional): plays when a reel lands a hit in this stage.
  - `enter` (optional): plays instead of `hit` when a hit moves the pet into this stage. On the end stage, this is the death.
- **`box`** (optional): the square the pet's frames cover, in widget widths, so smoke or a falling flag can spill outside the 80 dp widget. `size` is its side (1 to 3.3), and `widgetX`, `widgetY` say where the widget's top-left sits inside it (0 to 0.5, and 0 to 0.7). It may reach at most 2 widths right of the widget's left edge and 1.6 below its top. The widget starts 8 dp from the screen's left edge, so art more than about 0.1 widths left of it is off screen. The user can drag it to the right side, where it sits far enough in to show the whole box.
- **`throw`** (optional): things that come on their own, like bees, have no thrower.
  - `edges`: which screen edges it may come from, picked at random. Default: all four.
  - `thrower` (optional): `clip`, `size` (0.1 to 1.5 widths), `faces` (which way the art looks, so it can be mirrored to face the pet: `LEFT`, `RIGHT` or `NONE`) and `release` (the position in the clip's frames where the thrown thing leaves).
  - `thrown`: `clip`, `size` (0.05 to 1 widths), `to` (where it lands, as fractions of the stage square), `lift` (how far the path arcs up, 0 to 1 of its length), `ms` (travel time, 100 to 10000) and `turns` (the art, pointing right, turns to follow the path).
  - `after` (optional): after landing it travels `dx`, `dy` stage widths (-2 to 2) with `lift`, over `ms`, playing `clip` once (or its thrown clip if none), then it's gone. With no `after` it vanishes on landing.
- **`about`** (optional): `description` and `madeBy`.

## What only the app can check

A schema can't check these, so a checker needs its own code for them. `examples/broken/references/` has one file for each.

- A clip's frame ids exist in `frames`.
- Every clip a stage or throw names exists.
- The first stage starts at 0, the last at 1, and each starts after the one before.
- `weights` has one entry per frame.
- `thrower.release` is a position in its clip.
- `box`: the widget fits inside it, and it stays within the reach above.
- `manifest.json` lists exactly the files in the zip, with matching hashes, and they're the files `scene.json` names.

Checks cover structure only, never what a scene shows.
