# DoomPet size interaction studies

Run from the repository root:

```sh
python3 -m http.server 8765 --bind 127.0.0.1 --directory tools/pet-size-lab
```

Open http://127.0.0.1:8765. All assets are local, with no build or dependency installation required.

Three functional web prototypes: preview sheet (recommended), inline home preview, and full reel editor with drag resizing. Start from home to walk the entry flow. Save persists each option independently in localStorage; Cancel/Escape discards the draft. Reset is a draft until saved. Range is an illustrative 60–160%, not a native implementation specification. Light/dark themes, keyboard sliders, reduced-motion CSS, and pause controls are provided.

The reel is a local animated SVG illustration. Cat artwork and orange/dark palette come from the app. Native app source was not modified. Home navigation is illustrative.

## Appllama research

60 screens fetched and reviewed in four contact sheets under research/. Durable app/screen IDs and metadata are in research/screens.json; downloaded screenshots are in research/img/.

Selected patterns:
- Evoto, oth_zxl7o: compact preview-size sheet.
- Reeder, oth_3ozak: inline adjustment controls and reset.
- Dumb Phone, oth_jpbut: preview above sliders.
- AI Song, oth_f4v2u: context preserved above bottom sheet.
- Baby Connect, oth_c91t1: named size presets.
- Stella, oth_fuirg: numeric slider feedback, Cancel and Save.

Motion is proposed, not evidenced by reference stills: 300ms sheet entrance, 160ms size transition, direct pointer manipulation and reduced-motion fallback. Browser validation does not establish native performance or haptic behavior.
