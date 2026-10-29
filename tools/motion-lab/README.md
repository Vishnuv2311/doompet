# Motion Lab

The throwaway web prototype of living scenes, approved on 2026-10-29
(https://claude.ai/artifact/Kb5k4pakTwnMbJDZg1uTUk). The design that ports it to the app is
`docs/superpowers/specs/2026-10-29-living-scenes-design.md`.

- `template.html`: the whole engine and UI in one file. The app ports its logic by function name
  (`logicGuard`, `woundAt`, `residueAt`, `stickPoint`, `idleMove`, `hurtMove`, `deadMove`, `finalPose`,
  `slump`, `edgeFrom`, `flyPos`, `launch`, `launcherPose`, `canDoze`, `shock`).
- `build.py`: inlines art into `motion-lab.html` (it expects the scratchpad layout it was written in).
- `tests/`: headless Chrome checks of the lab (Node 24, Chrome DevTools protocol).
- `real/`: the 18 test scenes. `scenes.py` writes their recipes to `scenes/`; `gen.mjs` makes their
  images with the Our AI server's OpenAI settings (reads the key with `firebase functions:secrets:access`);
  `web/` holds the images as WebP (big looks 384 px, small things 192 px).
