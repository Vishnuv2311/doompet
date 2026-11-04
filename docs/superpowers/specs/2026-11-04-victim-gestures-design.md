# Moving the victim and its gestures: design

Date: 2026-11-04. Status: draft for the owner's review. Changes the overlay engine (`overlay/`) and the service; the scene file, packs and the frame player's rules don't change.

## Why

On the phone the owner found the victim stuck in one place ("overlay victim position is fixed, I am not able to move it"). The first release (`feature/doom-scroll`, `AnimalOverlayController`) let you drag the pet, pinch it bigger or smaller, long-press to shrink it, tap for a count bubble and double-tap to open the app, and saved where it was. The rewrite made every overlay window `FLAG_NOT_TOUCHABLE` and fixed the widget 8 dp from the left at 52% of the screen height (`SceneOverlay.MARGIN_DP`, `TARGET_Y`). No spec or plan decided to drop those gestures; the rewrite never listed them. This brings moving back, with a gesture set chosen from how other floating widgets work.

## What the owner decided

From the conversation on 2026-11-03 and 2026-11-04.

1. **Move it by dragging it on top of the reel app**, not from a screen inside DoomPet.
2. **The count always shows, under the victim, centred.** Just the number (`12`), not `12 / 30`. No bubble.
3. **Over the limit, the count changes both its colour and its background colour.**
4. **When the count goes up, the changed digit rolls up and the count bounces** ("roll + bump").
5. **A tap pokes the victim:** it reacts and moves for a few seconds.
6. **A long press opens DoomPet.**
7. **Letting go snaps the victim to the nearer side**, left or right. The height stays where it was dropped. That's how chat heads and Android's picture-in-picture window behave, and it keeps the victim off the middle of the reel.
8. **A double-tap switches between two sizes:** normal (80 dp, today's size) and big (112 dp, the first release's default size). That's Android's picture-in-picture gesture for size. **Pinch is dropped:** with an 80 dp target the second finger lands outside the victim and goes to the reel app, so a pinch would rarely work.
9. **There's no gesture to dismiss or hide the victim**, and it never fades when idle. Chat heads and AssistiveTouch have both, but a victim you can throw away defeats the app.

How the owner got there:
- **Gestures (1, 5 to 9).** The owner first picked tap-for-count, double-tap-to-open and pinch / long-press resizing from the first release, then asked for the gestures to be chosen from research rather than from their list. Claude proposed 7 to 9 and the owner said "ok" on 2026-11-04. Picking tap-to-poke (5) and long-press-to-open (6) also replaced the bubble and the double-tap-to-open.
- **The count (2 to 4).** The owner chose 2 and 3 over Claude's mockups (a dark pill with `12 / 30`, a pill with a progress bar, outlined text). They chose 4 from four motions (roll + bump, roll, a floating `+1`, a bump).

Research (2026-11-03 and 11-04): Android's picture-in-picture docs and design guide, chat-head libraries and prototypes, AssistiveTouch, the reel-counter apps on Play, and rolling-number components (Apple's `numericText`, Mantine `RollingNumber`). Appllama wasn't connected in either session and Mobbin needs a paid plan, so neither was used; the saved Appllama research in `.agent/` has nothing on counters.

## How it behaves

| Gesture | What happens |
|---|---|
| Drag | The victim follows the finger, with the count under it. On release it slides to the nearer side and stays there for every scene, on every later show, until moved again. |
| Tap | Poke: the victim moves for a few seconds, as it does when a reel app comes to the front. |
| Double-tap | Normal ↔ big. The choice is saved and applies to every scene. |
| Long press | A haptic tick, then DoomPet opens on its home screen. |

- **Where it can go:** the victim and its count stay fully on screen, below the status bar and above the reel apps' bottom bar (the first release kept 88 dp clear at the bottom). Side margin is the existing 8 dp.
- **Where it starts:** today's spot (left, 52% down) until the user moves it.
- **What's saved:** the side (left or right), the height as a fraction of the screen height, so a different resolution or display size still puts it in the same place, and the size (normal or big). Settings DataStore, like the other settings.
- **Throws follow the victim.** Built-in scenes throw from the far side (today they always come from the right). Frame scenes already pick an allowed edge at least 0.9 widget widths away and mirror the thrower to face the victim (`chooseEdge`, `Thrower.faces`), so they only need the new position.
- **Poke:**
  - Frame scenes play the current stage's idle clip for 4 s (`FramePlayer.SHOW_IDLE_MS`).
  - The built-in pets and the car play one life moment (`SceneOverlay.liveAMoment`).
  - A dead pet, the motion policy at OFF (hot phone), and the built-in scenes at FEWEST (battery saver) don't move: the poke is only a haptic tick.
  - Poking again while it moves restarts the 4 s rather than stacking.
  - A poke during a volley is ignored.
## The count

```
 under the limit              from the limit on
     (o.o)                        (x.x)
    ╭────╮                       ╭────╮
    │ 12 │  white on dark        │ 30 │  dark on red
    ╰────╯                       ╰────╯
```

- **Look:**
  - a small capsule under the victim's widget, centred, a few dp below it;
  - the number only, in Manrope, bold, with tabular figures so the digits don't jiggle.
- **Under the limit:** white number on a black capsule at about 60% opacity, so it reads on bright and dark reels alike.
- **From the limit on:** the capsule turns red, `#FF6B6B` (the app's dark-theme `danger`), and the number turns near-black, `#1C1C1E`. The colours are Claude's call. "Over" starts at the limit, because that's where the victim reaches its final state.
- **Motion, "roll + bump":** the count changes when the throw lands, together with the stage, not when the reel is counted.
  - The digits that changed roll up: the old one slides out at the top, and the new one slides in from below.
  - At the same time the capsule scales 100% → 115% → 100%.
  - About 0.4 s in all. Crossing the limit fades the colours over the same bump.
- **No motion:** in battery saver, with a hot phone, when the scene has motion off, and when the count changes without a throw landing. The last covers showing on entering a reel app, a limit edited in the app, and a reel counted while the built-in scenes space their volleys (a new volley waits 2.5 s, so fast scrolling often has no throw). The number just switches.
- **Cost:** it draws only while it rolls. The roll rides the frame clock already running for the volley, so it adds no redraws at rest. The capsule's width follows the number of digits, and a width change happens in the bump, not as a separate step.
- **Size:** it scales with the victim (normal or big). Being under the widget, it's inside the frame scene's target window, which reaches 1.6 widgets below the widget's top. The built-in scenes' window is only the widget's square today, so it needs room below for the count.

## Constraints

- **Battery is a release gate** (CLAUDE.md, Architecture). Gestures cost nothing until touched. The big size draws about twice the pixels: frame scenes keep at most 8 MiB of decoded frames, so at 112 dp fewer stay decoded and more get re-decoded. Measure car, cat and a 64-frame scene at 112 dp on the profile build before release, against the existing budgets.
- **Only the widget's square takes touches.** A frame scene's target window is about 2.5 × 2.3 widgets, so it can't simply become touchable: it would swallow the reel app's taps and swipes over a large area. A transparent touch window the size of the widget sits over it. Everything else, the count included, stays `FLAG_NOT_TOUCHABLE`, so touches outside the square reach the reel app. A swipe that starts on the victim moves the victim, as in the first release.
- **No window changes during scene animation** still holds. Windows move only while a finger drags, and for the short snap after release, which the user caused.
- **Accessibility events:** moving windows during a drag sends window-change events to our own service. Overlays are never the active window, so the reel app must still read as in front. Check that a drag doesn't hide the overlay or trigger a front-app change.
- **No re-decoding on a move.** A move only changes where things draw. A size change may rebuild the overlay, since the size is a decode parameter of `Scenes.prepare`, the same way a scene change does today.
- Everything that shows a scene inside DoomPet's own screens (`LayoutHost`: the builder's preview, the home stage, the onboarding demo) stays as it is: its own size and spot, no count under the victim, no gestures.

## Non-goals

- Pinch resizing and sizes other than the two.
- Placing the victim from a settings screen, or a "reset position" button.
- Gestures for TalkBack users. The overlay stays hidden from accessibility (`IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS`).
- Changing anything about the iPhone app, which has no overlay.

## Left to the builder

- **The code's shape:**
  - one touch window class shared by `SceneOverlay` and `FrameOverlay`, or a gesture layer in `OverlayHost`;
  - how the count is drawn (inside the target views, or its own untouchable window), and where it learns that a throw landed (`SceneOverlay.onFrame` and `FramePlayer` both know);
  - how `FramePlayer` and `SceneOverlay` take a new position without a rebuild.
- **The constants:** gesture timings (use the platform's `ViewConfiguration` values), the snap's speed, the count's text size, padding and gap below the widget, the roll's easing, the exact top and bottom clearances.
- **A drag that starts mid-volley:** land the shots at once, or keep the volley aimed at the old spot until it ends. Whichever is simpler, as long as nothing draws in the wrong place.
- **JVM tests for the pure parts:**
  - clamping and snapping a drop point;
  - converting the saved side and height fraction to pixels;
  - picking the far side for built-in throws;
  - the poke's timing in `FramePlayer`.
