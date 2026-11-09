# DoomPet widget studio

Run from the repository root:

```sh
python3 -m http.server 8766 --bind 127.0.0.1 --directory tools/widget-lab
```

Open http://127.0.0.1:8766. No build, external fonts, or runtime dependencies. All artwork and fonts are local. This is a design comparison website, not a native widget implementation.

Three alternatives: Pet Window (recommended, character first), Health Dial (remaining health first), Daily Note (Cat's voice first). Each has small/wide and light/dark presentations. The slider demonstrates all six stages at a sample daily limit of 50 reels. Tracking off supersedes health, limit reached shows midnight recovery, and tomorrow resets usage without implicitly enabling tracking. Tap any widget to open a simulated app view; Escape, back button, or backdrop returns to the comparison. Reconnect is explicitly a demo. Favorite selection is saved locally.

Uses the existing Manrope font, orange accent #FE7A02, and Cat artwork from ios/Shared, plus the current Android Today model's state thresholds and copy. No native files were modified.

## Research

20 Appllama screens downloaded and visually reviewed as two contact sheets in research/. screens.json records stable app/screen IDs and original metadata (media URLs expire).

- Luvu 6747844405/onb_hw8y7: character and widget in one contextual invitation; supports Pet Window.
- Opal 1497465230/oth_jsci1: hero separated from compact supporting status; supports Pet Window's hierarchy.
- BePresent 1644737181/oth_s0kn0: dominant remaining-time gauge; adapted to remaining health for Health Dial.
- Color Widgets 1531594277/oth_612bo: high-contrast compact typography and readable widget tiles; informs Daily Note.
- Widgetsmith 1523682319/oth_7nrh0: size and preview choices with clear labels.
- ThemeKit 1602458018/oth_kv6ah: preview remains central during appearance changes.
- Other references include Jomo, AppBlock, Blockin, Brainrot, widget placement and setup screens. Revenue/popularity alone is not evidence of UX effectiveness.

These are layout references, not evidence of competitor animation behavior. Proposed motion: 120 ms press feedback, 260 ms app preview entrance, 240 ms in-app hit feedback and health transition. Reduced-motion media preference removes motion. The launcher widgets stay still between updates; their state changes immediately for comparison. Actual Android launch transitions depend on the OS/launcher. See https://developer.android.com/develop/ui/views/appwidgets.

Current native WidgetPace updates stages immediately and numeric values at most once a minute; midnight uses a non-waking alarm. The preview does not claim continuous native widget animation or measured native performance.

## Verification

Browser screenshots are under verification/. Browser interaction checks cover all three entry paths in both sizes/themes at all six stages, reconnect, simulated reel, reset, persisted selection, narrow viewport overflow, and reduced motion. Browser checks do not replace native device testing before implementation.
