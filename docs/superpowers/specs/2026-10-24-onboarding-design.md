# First-run onboarding — design

Date: 2026-10-24
Status: draft for approval

## Intent

Today a new user lands on the App Limits tab and is hit with a "Permissions needed" dialog that sends them to system settings one permission at a time, with no explanation. The Doom Scroll pet only works once the user finds the accessibility card on its tab. Many users never get there.

Onboarding fixes that: from install to a working app in a few screens. Every screen either sets something the app needs or collects a permission the app can't run without. Nothing persuasive, nothing sold.

## Permission mechanics

**Onboarding uses these permission mechanics:**

- A checklist screen with an Allow button per permission and a tick when granted.
- An accessibility disclosure sheet before sending the user to Settings (Play policy requires prominent disclosure).
- After opening the Settings screen, a translucent activity (`taskAffinity=""`, `excludeFromRecents`, `supportsPictureInPicture`) shows a card with numbered steps. "Got it" calls `enterPictureInPictureMode`, so the steps keep playing in a small floating window (about 400×533 px, bottom-right) while the user works in Settings.
- Phone-maker-specific step text (Samsung, Xiaomi, Vivo, Realme, Motorola, plus a generic version).
- Auto-return. When the accessibility service connects, the app closes the PiP window and brings its main activity to the front, about 1.5 s after the user taps Allow.
- A friendly accessibility-service label and summary in Settings ("Tap here to enable").

## Goals

1. First launch runs a short onboarding before the tabs appear.
2. Onboarding sets Doom Scroll's watched reel apps and daily reel limit, and the user's pet.
3. Onboarding collects every permission the app uses, with in-context guidance for the ones that live deep in Settings.
4. The user returns to the app automatically after granting a permission in Settings.
5. Onboarding ends with a Google Play in-app review request.

## Non-goals

- App Limits setup (choosing apps and minutes) stays in the App Limits tab.
- No story, guilt, statistics or "cost of scrolling" screens.
- No salary/income questions, offers, discounts, paywall, payment, login, widget or friend features.
- No tutorial videos in this version (see Guide content).

## Anti-goals (a failure even if it works)

- Any dark pattern: fake timers, guilt copy, or a review prompt gated on "do you like us?".
- Locking the user out of the app because they declined accessibility. App Limits must still work without it.
- Copying another app's text, images or videos.

## Flow

```
Welcome → Reel apps → Daily limit (+ pet) → Permissions → Done (review ask) → tabs
```

Back works on every screen except Welcome, where it exits the app. A step indicator ("2 of 4") sits on the setup screens.

### 1. Welcome

One screen: app name, one or two lines on what the app does (daily limits for apps; a pet that counts your reels and takes a hit for each one), and a "Get started" button.

### 2. Reel apps

- "Which apps should your pet watch?" A list built from `Detectors.SUPPORTED`, filtered to packages installed on the device.
- Every installed app is ticked by default. TikTok and Snapchat (`Detectors.EXPERIMENTAL`) show the same "Experimental" tag the Doom Scroll tab uses.
- If none are installed, show a short note ("None of the supported apps are installed yet; you can change this later in Doom Scroll") and let the user continue.
- If at least one supported app is installed, Continue needs at least one ticked. *My call:* otherwise the pet has nothing to watch.
- Saves through `DoomScrollSettingsRepository.setAppEnabled` for every supported package (including ones that aren't installed, which stay enabled so they work if installed later).

### 3. Daily limit and pet

- "How many reels a day?" Presets 15 / 30 / 50 / 100, with 30 preselected (`AnimalHealth.DEFAULT_LIMIT`), plus "Custom", which accepts a number in `AnimalHealth.LIMIT_RANGE` (5–500).
- One plain line beneath: each reel hurts the pet, and at the limit it's done for the day.
- Pet picker: Cat / Dog / Bunny / Panda (reuse the Doom Scroll tab's private `AnimalPicker`, moved somewhere shared), defaulting to the current setting.
- Saves through `setDailyLimit` and `setAnimal`.

### 4. Permissions

A checklist, in this order:

| Permission | Why (shown on the row) | How it's granted | Required to continue |
|---|---|---|---|
| Usage Access | See how long you use each app | `ACTION_USAGE_ACCESS_SETTINGS` + guide | yes |
| Display over other apps | Show the block screen and your pet | `ACTION_MANAGE_OVERLAY_PERMISSION` + guide | yes |
| Notifications (API 33+) | Keep the tracker running | runtime `POST_NOTIFICATIONS` request | yes |
| Accessibility | Count reels for your pet | disclosure sheet → `ACTION_ACCESSIBILITY_SETTINGS` + guide | no (see below) |
| Battery: unrestricted | Stop the phone killing the tracker | existing `launchBatteryOptimizationSettings` | no, marked "Recommended" |

- Each row shows Allow or a tick. State is re-checked on every `ON_RESUME` using the existing `PermissionUtils` checks.
- "Continue" turns on once the three required rows are ticked.
- If accessibility isn't granted, Continue shows a one-line confirm ("Your pet won't count reels until this is on. You can turn it on later from the Doom Scroll tab.") with "Continue anyway" and "Turn it on". *My call:* declining must not block App Limits.
- Accessibility disclosure: a bottom sheet that says what the service reads (only what's on screen in the chosen reel apps), what it never does (read typing, other apps, or send anything off the phone), and "Turn on" / "Not now". Reuse the `doom_scroll_disclosure` text or align with it.
- A "Why these permissions?" link at the bottom opens a sheet with one line per permission.

### 5. Done

"You're set." A short summary (watching N apps, limit X reels, pet name), then the Play in-app review request, then the tabs. The review flow's result is ignored. Whether or not Google shows the dialog, the user lands on the tabs.

## Permission guide (floating steps)

A new `PermissionGuideActivity`:

- Manifest: translucent/dialog theme, `taskAffinity=""`, `excludeFromRecents=true`, `supportsPictureInPicture=true`, `resizeableActivity=true`, `launchMode="singleTask"`.
- Launched right after the Settings intent, with an extra naming the permission (`USAGE`, `OVERLAY`, `ACCESSIBILITY`).
- Full card: a title, an animated step illustration (Compose, cycles through the steps), the numbered steps as text, and "Got it".
- "Got it" calls `enterPictureInPictureMode` (aspect 3:4). In PiP it shows only the step illustration and the step number. If PiP is unavailable or fails (some OEMs, or the user disabled it for the app), it just finishes; the Settings screen stays.
- **Step text by phone maker** (`Build.MANUFACTURER`): generic/Pixel, Samsung, Xiaomi/Redmi/POCO. Anything else uses the generic text. Exact Settings labels per maker need checking on real devices or emulator images. Adding Vivo, Oppo/Realme and Motorola later only takes a string table.

### Auto-return

- **Accessibility:** in `ReelCounterService.onServiceConnected`, if a "guide pending" flag is set, start `MainActivity` (`NEW_TASK | CLEAR_TOP | SINGLE_TOP`), finish the guide activity, and clear the flag. Starting an activity from the background is allowed here because the system has bound the accessibility service.
- **Usage Access and Overlay:** no service callback exists, so the guide activity watches for the grant with `AppOpsManager.startWatchingMode` (`OPSTR_GET_USAGE_STATS`, `OPSTR_SYSTEM_ALERT_WINDOW`), falling back to polling every 500 ms. On grant it starts `MainActivity` and finishes. Its PiP window counts as visible, which allows the activity start; **verify this on API 29+ and on Android 14/15**.
- On returning, onboarding re-checks and shows the new tick.

## Settings-screen polish (small)

- Give `ReelCounterService` an `android:label` and an `android:summary` in `reel_counter_service.xml` that say what it does and "Tap to turn on". Keep the existing description.

## State and existing users

- New flag `onboarding_completed` in a small DataStore (`app_prefs`), or in `doom_scroll_settings` if the builder prefers fewer stores.
- Start destination: `onboarding` when the flag is false, otherwise `app_list`.
- **Existing users** (upgrading): if the flag is missing but Usage Access and Overlay are already granted, set the flag and skip onboarding. *My call:* they've already set up the app.
- While onboarding is showing, `MainActivity`'s current `PermissionDialog` is suppressed. After onboarding it keeps working as today for permissions revoked later.
- `UsageTrackerService.start` still runs once the core permissions are granted, during or after onboarding.

## Review request

- Add `com.google.android.play:review` (plus `review-ktx`) to `libs.versions.toml`.
- `ReviewManagerFactory.create(context).requestReviewFlow()` → `launchReviewFlow(activity, info)` on the Done screen. Failures are logged (debug only) and ignored.
- Ask only once (onboarding never repeats). Note: Google may silently skip the dialog because of its quota. That's expected and needs no fallback in this version.

## UI

- Use the existing design system (`RcTheme`, `RcPrimaryButton`, `RcListRow`, Manrope, colors in `ui/theme`) and `design/app_design.png` for look and spacing.
- Bottom bar hidden on all onboarding routes.
- All copy in `strings.xml`.

## Testing

- JVM: the onboarding ViewModel (step order, defaults from settings, limit preset/custom validation within `LIMIT_RANGE`, saves to the store, existing-user skip logic, Continue enablement from a fake permission checker).
- Manual on device: a fresh install walks through all screens. For each Settings-based permission: guide card appears, PiP works, granting returns to the app automatically. Declining accessibility still reaches the tabs. Upgrade over an existing install skips onboarding.

## Left to the builder

- Screen-level layout and animation details within the design system.
- Whether onboarding is one NavHost route with internal pager state or several routes.
- Where the "guide pending" flag lives (in-memory singleton is fine since the service and activity share a process).
- Analytics events (Firebase Analytics is already in the app): optional, step-shown/permission-granted only.
