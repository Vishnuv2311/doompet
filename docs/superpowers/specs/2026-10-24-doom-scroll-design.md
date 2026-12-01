# Doom Scroll: reel counter with a dying cat

Date: 2026-10-24
Status: draft for approval

## Intent

DoomPet blocks apps once a daily *time* limit is exceeded. This adds a
second, softer tool aimed at short-video feeds: count every reel the user
scrolls past, and make the cost visible. A small cute animal the user picked
(cat, dog, and others) floats over the reel feed. Every counted reel fires an
arrow up the screen into it. It gets more hurt with each reel and dies when the
user hits their daily reel limit. It does not block; the dead animal stays on
screen as a guilt trip while the user keeps scrolling.

Why this works (owner's words): cute animals getting hurt make people feel bad.
The emotional pull is the whole mechanism, so the animals must be genuinely
cute and the hurt states must read clearly at a glance.

Throughout this doc, "cat" means whichever animal the user selected.

## Goals

- Count reels per app per day for Instagram Reels, YouTube Shorts, TikTok and
  Snapchat Spotlight, with a count that matches what the user actually watched
  (one per distinct reel, not one per scroll event).
- Show a floating cat over the reel feed whose state reflects
  `count / dailyReelLimit`.
- On every counted reel, play a Lottie arrow that fires from bottom-centre of
  the screen and hits the cat, which reacts.
- When count reaches the limit, play a death animation; the cat stays dead for
  the rest of the day.
- Split the app into two tabs with a bottom navigation bar: the existing
  time-limit feature and the new Doom Scroll feature.

## Non-goals

- Blocking or covering the reel app when the cat dies. (Explicitly rejected.)
- Spawning the arrow from the user's real fingertip. Android does not expose
  touch coordinates inside other apps to an accessibility service or an overlay
  (`ACTION_OUTSIDE` reports 0,0 across UIDs). Bottom-centre was accepted as the
  substitute.
- A UsageStats-based fallback counter for when accessibility is off.
- Facebook, Instagram Lite, other apps.
- Server sync, friends, widgets, streaks, stats history beyond today.

## Anti-goals (would make this a failure even if it "works")

- Inflated counts: counting every scroll/content-change event, or recounting a
  reel when the user swipes back to it.
- The overlay getting in the way of using the reel app (blocking taps outside
  the small cat, or a full-screen layer that steals touches).
- Breaking or degrading the existing App Limits flow, including its permission
  dialog. Accessibility must not become a required permission for tab 1.
- Copying another app's art, Lottie files, or code.

## How it works

### 1. Navigation (owner's decision)

- Bottom `NavigationBar` with two tabs on phone:
  - **App Limits**: today's `AppListScreen`, unchanged, plus its existing
    `Config` and `OverlayEditor` routes.
  - **Doom Scroll**: new screen (section 5).
- The bar shows only on the two top-level routes. `Config` and
  `OverlayEditor` open full-screen with the bar hidden. *(my call)*
- Navigation stays inline in `MainActivity`'s `NavHost`; add routes to
  `ui/navigation/Screen.kt`. Use the standard save/restore-state tab pattern so
  each tab keeps its back stack.
- The existing permission dialog and `UsageTrackerService.start` logic stay as
  they are.

### 2. Reel counting: `ReelCounterService` (AccessibilityService)

New `AccessibilityService` in `service/reels/`, Hilt `@AndroidEntryPoint`.

Service config XML (`res/xml/reel_counter_service.xml`):
- `accessibilityEventTypes`: `typeViewScrolled|typeWindowStateChanged|typeWindowContentChanged`
- `accessibilityFlags`: `flagReportViewIds|flagIncludeNotImportantViews`
- `canRetrieveWindowContent="true"`
- `notificationTimeout` around 300–500 ms
- `packageNames` restricted to the four target packages *(my call; we don't
  need to listen to everything)*
- `isAccessibilityTool="false"`

Flow:
1. `onAccessibilityEvent` does no tree work. It records the event's package and
   pushes a signal into a conflated flow / debounce (~300 ms) so bursts of
   content-changed events collapse into one evaluation.
2. The evaluation grabs `rootInActiveWindow`, verifies its package matches, and
   runs the detector for that package.
3. A detector returns either `NotReelScreen`, `ReelScreenUnknown` (on the feed
   but couldn't fingerprint), or `Reel(fingerprint)`.
4. Counting rule: key = `"$packageName|$fingerprint"`. Count only if the key
   differs from the last key **and** isn't in today's seen-set. The seen-set
   resets at local midnight. This is what prevents recounting on swipe-back and
   on repeated events for the same reel.
5. Each counted reel increments the persisted count and emits a `ReelCounted`
   event to the overlay controller (section 3).

Detectors (view IDs are other apps' internals and will
drift with their updates, so keep each detector isolated and easy to patch):

| App | Package(s) | "On reel feed" check | Fingerprint |
|---|---|---|---|
| Instagram | `com.instagram.android` | `:id/clips_viewer_view_pager` visible; and no `:id/layout_comment_thread_edittext` or `:id/igds_snackbar` (comments open → not counting) | content description of visible `:id/clips_video_container` (fallback `:id/clips_media_component`) hashed, combined with longest content description under visible `:id/clips_caption_component` |
| YouTube | `com.google.android.youtube` | `:id/reel_recycler` visible; and no `:id/app_engagement_panel` or `:id/design_bottom_sheet` | BFS text/content-desc under `:id/reel_player_page_content` (fallback root), skipping seek-bar/progress nodes ("video progress", "N seconds of M"); prefer the `@handle` (regex `@([A-Za-z0-9_.\-]{3,30})`) plus first long (>20 char) text, truncated to ~40 chars |
| TikTok | `com.zhiliaoapp.musically`, `com.ss.android.ugc.trill` | visible `:id/view_rootview` | hash of `:id/title` text + `:id/desc` text inside it |
| Snapchat | `com.snapchat.android` | `:id/spotlight_container` present | set of distinct visible text/content-desc strings (excluding pure counters like "12.3K"), sorted, top 5 joined |

Ads count like normal reels. *(my call)*

BFS walks over the node tree must be capped (600–1500 nodes).

Detectors must be written against a small node abstraction (text, contentDesc,
viewId, visible, children, bounds) so they can be unit-tested on the JVM with
fake trees, without a device.

### 3. Overlay: floating cat + arrow

Owned by the accessibility service, so it can use
`TYPE_ACCESSIBILITY_OVERLAY` and doesn't depend on the "draw over apps"
permission. *(my call)* Compose views in a Service need the same hand-built
`LifecycleOwner` + `SavedStateRegistryOwner` setup that `UsageTrackerService`
uses for its overlay; reuse or extract that.

Two windows:
- **Cat window**: small (~96–120 dp), touchable only within itself,
  `FLAG_NOT_FOCUSABLE`. Draggable; last position persisted. Default position: a
  right-side corner above the reel action buttons is the builder's choice.
- **Arrow window**: full-screen, `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE`,
  added only while an arrow animation plays, then removed. Never intercepts
  touches.

Visibility: the cat shows only while a detector returns `Reel(fingerprint)` in
a target app, and hides when they leave (other screen, other app, home).
`ReelScreenUnknown` does **not** show the cat, so a detector whose fingerprint
IDs drifted fails silent instead of showing a healthy cat that never gets hit.
*(my call)* Short hide debounce (~1 s) so it doesn't flicker on transient
events.

Interaction with App Limits: while `UsageTrackerService` is showing its block
overlay for a package, the cat is hidden and reels for that package are not
counted. Expose the currently-blocked package from `UsageTrackerService` as a
process-wide `StateFlow` (both services run in the same process) that
`ReelCounterService` reads. *(my call)*

On `ReelCounted`:
1. Arrow Lottie plays from bottom-centre of the screen toward the cat's current
   centre (rotate/translate the arrow composition so it points at the cat).
2. On impact, cat plays a hit reaction, then settles into the idle pose for its
   new health stage.
3. If this reel reached the limit, play the death animation instead and switch
   to the dead state.
4. Rapid scrolling: queue or collapse arrows so at most one or two are in
   flight; never fall behind indefinitely. *(builder's choice of exact policy)*

After death: the cat stays dead for the rest of the day. Further reels still
fire arrows into the dead cat (small jolt, no revival). *(my call)* Count keeps
increasing past the limit.

Death is locked for the day: store a `diedOnDate` value (DataStore, section 6).
Raising the limit after death does not revive the cat; otherwise editing the
limit would dodge the guilt trip. Lowering the limit to or below today's count
kills the cat; the death animation plays the next time the cat appears. Stage
for a living cat is still computed from `count / limit`. *(my call)*

Health stages: 5 alive stages from healthy to badly hurt, mapped from
`count / limit` (0–20%, 20–40%, … 80–<100%), plus dead at ≥100%.

### 4. Lottie assets

- Add `com.airbnb.android:lottie-compose` to `libs.versions.toml` (current
  stable).
- Final art is in scope for this build (owner's decision), not placeholders.
- Animals: cat, dog, bunny, panda. *(my call on the set beyond cat and dog)*
  Adding another animal later should only mean adding its Lottie file(s) and one
  registry entry.
- Per animal: idle for each of the 5 health stages, hit reaction, death, and a
  dead idle. One file per animal with named markers per segment is suggested
  but left to the builder. One shared arrow animation.
- Style: cute, rounded cartoon, consistent across animals. Hurt is shown
  cartoon-style (bandages, droopy ears, teary eyes, dizzy stars; death as X eyes
  with a little halo/ghost floating up). No blood or gore. Sad enough to sting,
  never disturbing. *(my call)*
- Source: generated for this project with the text-to-Lottie tooling. No
  third-party Lottie files unless their license allows
  commercial app use.
- Show the owner each animal's stages for sign-off before wiring all four in.

### 4b. Animal picker

On the Doom Scroll tab, a picker showing each animal (healthy idle) to choose
from. Selection is stored in DataStore and applies immediately, including to an
already-visible overlay. Default: cat.

### 5. Doom Scroll tab

Contents *(my call on details)*:
- Master on/off. If the accessibility service isn't enabled, show a prominent
  disclosure explaining what the service reads (on-screen content of the four
  apps, only to detect and count reels, stays on device) and a button that opens
  Accessibility settings. Re-check on resume.
- Today's total reel count and per-app counts.
- Live preview of the selected animal at its current health stage, and the
  animal picker (section 4b).
- Daily reel limit: one number across all apps, default 30, range 5–500.
- Per-app toggles for the four apps.

### 6. Data

- Settings (enabled, daily limit, per-app toggles, selected animal, cat position, `diedOnDate`): DataStore
  Preferences. It's already a declared, unused dependency. *(my call)*
- Daily counts: Room. Add an entity like `ReelDayCount(date, packageName,
  count)`. This bumps `reality_check_db` from version 1 to 2 and **requires a
  real migration**, since there's no destructive fallback and users have tracked
  apps saved.
- The per-day seen-set of fingerprints lives in memory in the service; losing it
  on service restart is acceptable (may double count a reel at most once per
  restart). *(my call)*
- Day boundary = local midnight, same as the time-limit feature.

## Constraints

- minSdk 26, targetSdk 35, Kotlin, Compose M3, Hilt, Room. Follow existing
  patterns (repository singleton, `@HiltViewModel`).
- Release builds use R8; add keep rules if anything relies on reflection.
- Google Play: using an AccessibilityService for non-accessibility purposes
  needs the in-app prominent disclosure (section 5) and the Play Console
  accessibility declaration before release. Non-blocking for development.
- Third-party view IDs are unstable. Breakage must fail safe: no count and no
  cat, never a crash or a phantom count.

## Verifying view IDs

The view ID table hasn't been
checked against current app versions. Before writing each detector, capture
real accessibility node trees from the app on the owner's device (e.g.
`uiautomator dump` while on the reel feed, with comments open, and on a non-reel
screen) and correct the table. Those dumps become the fixtures for the JVM
detector tests.

Only YouTube is installed on the owner's device right now. YouTube is verified
fully. Instagram, TikTok and Snapchat ship with their per-app toggles labeled
"Experimental" until a dump from a real device confirms their IDs. *(my call;
the owner didn't pick, and can install the apps to upgrade them)*

## Testing

- JVM unit tests: each detector against fake node trees (on feed / not on feed
  / comments open / fingerprint extraction); counter dedupe logic (same key,
  swipe-back, midnight reset); health-stage mapping.
- Room migration test 1 → 2.
- Manual on device: scroll 10 reels in each app and compare with the displayed
  count; open comments mid-reel; swipe back; leave and return; verify the cat
  never blocks taps outside itself.

## Left to the builder

- Exact Compose/nav structure and file layout inside the guidance above.
- Arrow flight curve, timing, queueing policy.
- Cat default position, size, drag affordance.
- Lottie composition structure (one file with markers vs. several files).
- Debounce and timeout values within the ranges given.
