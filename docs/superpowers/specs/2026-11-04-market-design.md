# Market: design

Date: 2026-11-04. Status: waiting for the owner's approval. Mockup: `.agent/marketplace/site/` (untracked), option C, served by `python3 serve.py 8124`.

## Why

The spec has promised a curated market since 26 Oct (`.agent/spec.md`, section 6): people find scenes others made, use one, or keep its idea with their own victim. The app has no screen for it. Making a scene costs money (Our AI) or effort (Your AI); a market gives every user a way to a good scene in two taps, shows what a scene can be before anyone pays, and turns other people's scenes into Our AI jobs ("Make it mine").

## Owner decisions

| Date | Decision |
|---|---|
| 26 Oct | Curated: every submission is approved by hand before it is listed. Google Sign-In only. |
| 4 Nov | Layout: option C, "The audition" (stage on top, tray of scenes below). |
| 4 Nov | "Use it" is free. |
| 4 Nov | Creators show a handle they choose, no photo. |
| 4 Nov | Any kind of scene may be listed, real people included. The owner reviews every submission (animation included) on the admin website before it goes live. |
| 4 Nov | This release ships browsing, submitting, and the review queue. |
| standing | No price, count or pack is fixed in the app; all of it comes from `config/pricing`. Battery is a release gate. Both themes get the same care. |

## Goals

- Browse every live listing on one screen, each victim shown at today's stage, and try any of them on a stage before using it.
- Use a listing for free: it installs like an import and takes over at the next reel.
- Make it mine: the listing's idea with the user's photo as the victim, through Our AI (paid, the normal per-frame price) or Your AI (prompt filled in).
- Submit any of your own scenes, choose a handle once, and see where the submission stands.
- Report a listing in two taps and hide a creator, without leaving the app.
- Give the admin website everything it needs to review, approve, refuse and remove, written down in `docs/market-review.md`.

## Non-goals

- Search, likes, ratings, comments, follower counts, creator profile pages.
- Paying creators.
- Updating a scene someone already installed when its listing gets a new revision.
- Building the admin website (a separate project; this repo hands it a contract).
- iPhone.

## Anti-goals

- A market screen that warms the phone: more than one scene moving, scenes moving off screen, or packs downloading before a tap.
- Anything listed that the owner didn't approve, or a way to change a listing after approval without review.
- A creator's uid, email or Google name visible to other users.
- A market that feels like a different app: it must use Night stage, the same stage and spotlight as Home and Scenes, in light and dark.

## What people see

Copy below is the mockup's; the plan may polish it.

### Entry

A third card on the Scenes screen, beside "Make your own" (and "Being made" when a job runs): a pile of three small victims, **Market**, "N scenes, each checked by a person". Home keeps its four doors.

### Market screen (option C)

- **Stage, top.** 430 dp tall at rest. The selected listing's victim at today's stage, 240 dp, in the spotlight, live. Top bar: back, "Market", and today's count ("18 of 30 reels today"). Bottom of the stage: the name with a chevron (opens the scene page), "by @handle · style", and a **Throw one** button that throws one hit and moves the stage's own count forward by 3 (today's real count never changes).
- **Tray, below.** Chips: All and the collections from `config/market`. (A "Light on battery" chip was dropped 2026-11-04: the owner felt it told users the app uses a lot of battery.) Then 3 columns of tiles: each tile is the listing's still at today's stage on a small spotlight, and its name in two lines at most. The selected tile has an orange edge; the scene in use has the ink edge and a check.
- **Collapse.** Scrolling the tray shrinks the stage to 136 dp and the victim to 80 dp, the widget's real size, moved to the right; the line "Real size: this is how big it sits on a reel" fades in under the name. The chips stick under the shrunk stage.
- **Bottom bar,** pinned over the tray: **Use it** (orange) and **Make it mine**.
- **End of the list:** "That's all of them. A person checks every scene, so this list has an end." and a "Make your own" link.
- **First open:** the first listing is selected. **Empty:** "Nothing here yet. Yours could be first." with Make your own. **No network:** "Can't reach the market." with Try again; what was loaded stays.

Tapping a tile selects it: its pack downloads (a small spinner on the stage while the still stands in), the old victim tips out, the new one drops in, and the floor pulses.

### Scene page

Reached from the stage's name or the victim. Back and a flag in the top bar. A 344 dp stage with a **Big / On a reel** switch: "On a reel" puts the victim at 80 dp over a pretend reel, with "Scroll a reel" to swipe and throw one. Under it: name, "by @handle", **Its day** (a slider from 0 to the daily limit with a tick at each stage; the stage follows it), facts (style, frames, size), the idea text, then "Free. It takes over at the next reel." over **Use it** and **Make it mine**. The overflow or the report sheet's end offers "Hide scenes by @handle".

### Use it

Free and needs no sign-in. The button fills with the real download progress (the pack is usually cached already from the stage), then reads **In use**, and a toast says "It takes over at the next reel." The pack goes through `PackReader` like any import, installs under a new local id, and becomes the picked scene. The phone remembers which listing and revision each local id came from; using a listing whose revision is already installed just picks that scene, and that is how the tray knows which tile is in use.

### Make it mine

A sheet: "Keep the idea. Change the victim." Theirs (the listing's still) beside an empty "Add your photo" slot, then two rows:

- **Our AI:** "We make it. You get a notification." Frame chips from `frameStops`, preselected at the stop nearest the listing's frames. Your balance above the button, the price on it from `sceneQuote`, nothing shown until the quote answers. Needs sign-in and a photo. Starts a normal Our AI job (sheet method, Ultra Thinking off) and goes to the waiting screen.
- **Your AI:** "Copy the prompt into ChatGPT or Gemini." Opens the Your AI tab with the idea, style and frame count filled in.

A scene made either way remembers its source, and its scene page says "Idea from {name} by @handle".

### Report and hide

The flag opens the app's report sheet with its six reasons (`cloud/SceneReport.kt`). After sending: "Thanks, we got it. A person will look at this scene." plus "Hide scenes by @handle". Hiding is kept on the phone (a set of creator ids) and filters them out of the market; Settings gets a row to clear it. Reporting works signed out.

### Submitting

On the scene page of any installed scene that didn't come from the market: a **Put in the market** tile.

1. First time only: choose a handle (3 to 20 characters, a-z, 0-9, `_` and `.`, unique ignoring case), then the market rules with one checkbox, "These are my scenes to share, and DoomPet may list them and let people remake them." Needs sign-in.
2. The sheet: name (prefilled from the scene, up to 40 characters), "What's the idea?" (prefilled from the Our AI job's words or `about.description`, up to 500 characters; people see it, and Make it mine uses it), style (the Make style tiles, prefilled from the job), and a line saying a person checks every scene.
3. Send uploads the pack and shows the status on the scene page: **Checking**, **Waiting for review**, **In the market**, **Not accepted** with the reason, or **Taken out**. A push says when it goes live or is refused.

A listed scene's page offers **Take it out of the market**. Submitting again from a listed scene sends a new revision; the live one stays until the new one is approved.

### Motion

As built in the mockup, with the Compose names in its Motion section: walk-on (out 200 ms, in 520 ms with squash, floor pulse 460 ms), stage collapse tied to scroll, press-and-spring on tiles, Its day thumb pop with a haptic tick per stage, the victim flying from the stage to the scene page (shared element, 400 ms), Use filling with download progress then a confirm haptic, the photo snapping into Make it mine, chip changes reflowing. With animations turned off in system settings, stills only and no flights.

## Server

New code goes in `functions/src/market.ts` (and its tests), following the `sceneJobs.ts` style: pure functions over `Deps`, wired in `index.ts`, App Check enforced on every callable.

### Data

| Where | What | Who reads |
|---|---|---|
| `listings/{listingId}` | `status` (`live`, `removed`, `withdrawn`), `name`, `idea`, `style`, `frames`, `bytes`, `stages` (each stage's `from`), `stills` (Storage paths, one per stage), `pack` (Storage path), `revision`, `handle`, `creator` (an opaque id: SHA-256 of `doompet-market:` + uid, first 16 hex characters), `sets` (collection ids), `rank`, `publishedAt`. Never a uid. | Anyone, only while `live` |
| `submissions/{submissionId}` | `uid`, `localName`, `name`, `idea`, `style`, `madeWith` (claimed: `our_ai`, `your_ai`, `other`), `jobId` if Our AI, `replaces` (listing id), `status` (`checking`, `waiting`, `approved`, `live`, `refused`, `removed`, `withdrawn`), `reason`, `note`, `screening` (flagged categories per frame and text), `frameHashes`, `listingId`, `at` | The owner's own; the admin website |
| `handles/{handle}` | `uid` | Server only |
| `users/{uid}` | adds `handle`, `marketTerms` (version accepted); still written only by the server | Owner |
| `marketReports/{listingId}` | `count`, `reasons` (count per reason), `lastAt` | Admin website |
| `config/market` | `collections` (id, label, order), `termsVersion`, `maxWaiting`, `maxPerDay` | App (read rule for this one document) |
| Storage `submissions/{uid}/{submissionId}.doompet` | the uploaded pack, as sent | Server, admin website |
| Storage `submissions/{uid}/{submissionId}/clean.doompet`, `.../s{n}.webp` | the checked pack and per-stage stills | Server, admin website |
| Storage `market/{listingId}/r{revision}.doompet`, `.../r{revision}/s{n}.webp` | what the app downloads | Anyone |

Rules: `listings` readable when `resource.data.status == "live"`; `submissions` readable by their `uid`; `config/market` readable by all; nothing else in the market writable by clients. Storage: create on `submissions/{uid}/{id}.doompet` by that uid, id a UUID, under 32 MiB; read on `market/**` for all. Firestore and Storage enforce App Check (console). A composite index for `listings` on `status`, `rank`, `publishedAt`.

### Functions

- **`joinMarket({ handle, termsVersion })`** (signed in): checks the pattern, screens the handle with `flagged` (text), claims `handles/{handle}` in a transaction, sets `users/{uid}.handle` and `marketTerms`. A changed handle frees the old one and rewrites `handle` on the creator's live listings.
- **`submitScene({ submissionId, name, idea, style, madeWith, jobId?, replaces? })`** (signed in, has a handle, current terms, not tombstoned): the client makes `submissionId`, so a retry doesn't submit twice. Refuses over `maxWaiting` waiting or `maxPerDay` a day, or `replaces` not owned by the caller. Writes the submission as `checking` and queues **`checkSubmission`**.
- **`checkSubmission`** (task queue, like `generateScene`): unzips the upload with `fflate`, counting bytes as it inflates; applies the app's caps (300 frames, 1 MiB a file, 32 MiB a pack, 1024 px a side) and the manifest's hashes; checks `scene.json` with `sceneProblems`; decodes and re-encodes every frame with `sharp` to WebP under the same names; builds `clean.doompet` with `buildPack`; cuts one still per stage (the first frame of each stage's idle clip); screens the name, idea and every frame with `flagged`, recording results without refusing; and hashes each original frame. A broken pack is `refused` with reason `broken`. A pack whose frames all match a live listing by another creator is `refused` with reason `copied`. Otherwise `waiting`.
- **Approval** (Firestore trigger on `submissions`): when the admin website sets `approved` (optionally with edited `name`/`idea`, `sets`, `rank`), copies the clean pack and stills to `market/`, writes or updates the listing (a new revision when `replaces` is set), sets the submission `live` with its `listingId`, and pushes "Your scene is in the market". `refused` pushes the reason.
- **Removal** (trigger on `listings`): `removed` by the admin website marks the submission `removed` and pushes; files stay 30 days for review, then go.
- **`withdrawListing({ listingId })`** (the creator): sets `withdrawn`.
- **`reportListing({ listingId, reason })`** (signed in or out): merges into `marketReports/{listingId}`; acts on nothing.
- **`startSceneJob`** gains an optional `listingId`. With it, the server reads the live listing, uses its `idea` as the description and its `style`, requires a photo, and records `fromListing` on the job. Price and charging are unchanged.
- **`cleanUpMarket`** (daily): uploads and clean files of refused submissions after 30 days; files of removed or withdrawn listings after 30 days; reports 30 days after their last report.
- **Account deletion** also deletes the uid's submissions and their files, frees the handle, takes down and deletes its listings with their files and reports.

### Admin website contract

`docs/market-review.md`, in the style of `docs/pricing-settings.md` and `docs/scene-reports.md`: the review queue (`submissions` where `status == "waiting"`, oldest first, flagged first), what to open (the clean pack and stills; the job's words under `sceneJobs` when `jobId` is set), the fields it may write and the values allowed (`approved` / `refused` with `reason` from `copied`, `real_person_no_consent`, `sexual`, `violent`, `hate`, `broken`, `other`, plus `note`, `name`, `idea`, `sets`, `rank`), removing a listing, `marketReports`, and `config/market`.

## App

- `market/` (pure Kotlin where it can be, JVM-tested): `Listing` and its parser (untrusted input; a bad document is dropped, never a crash), `MarketLinks` (local id to listing and revision; local id to submission; local id to remix source), the hidden-creators set, and the stage pick for a listing at a count (from `stages`).
- `cloud/Market.kt`: the listings query (live, by `rank` then `publishedAt`, up to 200), `config/market`, stills from Storage decoded at tile size into a bounded cache, pack downloads into `cacheDir/market/` (least recently used out past 32 MiB, each read through `PackReader` before it plays), `joinMarket`, upload plus `submitScene`, the submission's status as a flow, `withdrawListing`, `reportListing`.
- `ui/market/`: the Market screen, the market scene page, the Make it mine sheet, the handle and rules steps, the submit sheet. Routes `Route.Market` and `Route.MarketScene(listingId)`, encoded like the others. `Route.Make` gains the listing to fill Your AI from.
- Changes: the Scenes screen's third card; on the scene detail screen, Put in the market / its status / Take it out, and "Idea from ..."; Settings gets the handle and "Hidden creators".
- `OurAi.startScene` passes `listingId`.

## Battery and memory

The market is an app screen, not the overlay, but the spec's rule holds: one scene moves at a time (the stage, or the scene page while it is open), and only while the screen is resumed; tiles are stills; nothing downloads until a tap, except stills, which are small. The stage plays through the same `ScenePlayer` and `FrameArt` limits as everywhere else (300 frames, 8 MiB decoded). The overlay over reels is untouched.

## Privacy and Play

- The privacy policy (`hosting/doompet/privacy/`) must add: the public handle, published scenes and their idea text, reports, and that deleting the account removes them. The owner deploys it.
- Play: terms are accepted before posting (the rules step), reporting is in the app for listings and for Our AI results, hiding creators stands in for blocking (there is no messaging), and every listing is reviewed. The Data safety form gains user-generated content.

## Setup outside the repo

`config/market` with its collections and terms version; App Check enforcement for Firestore and Storage; the new composite index deployed; the admin website's queue; the rules page on the website; the privacy update.

## My calls (not the owner's)

1. Submissions upload the pack from the phone, for every kind of scene, and the server re-encodes it; the server's own Our AI results aren't reused, because they are deleted at 30 days.
2. Any installed scene may be submitted except ones from the market; what made it is claimed, not trusted, and review decides. Reposting a listed scene is refused by frame hashes.
3. The checks only record moderation results for the reviewer; they refuse only broken packs and copies.
4. Make it mine uses the listing's idea text as the description of a normal Our AI job, so no new price and no new generation code. It needs a photo. Ultra Thinking is off.
5. The licence is a grant to DoomPet and its users to list and remake the scene inside the app, not CC BY; remakes credit the source anyway. The owner approves the rules text during the build.
6. Hiding creators is per phone.
7. Handles can change; listings follow.
8. Installed market scenes don't update to new revisions.
9. Tiles show per-stage stills cut by the server, so the tray never downloads packs.
10. Limits: 3 waiting submissions and 10 a day per account, from `config/market`.
11. No paging: a curated market stays under 200 listings for a while.

## Left to the builder

Exact copy and spacing (follow the mockup), how stills are loaded and cached, the task-queue settings for `checkSubmission`, test fixtures, and the order of work.

## Testing

- JVM: listing parser against hostile documents, stage pick by count, `MarketLinks`, hidden creators, `Route` round trips.
- Server (`npm test` and the emulator suite): `checkSubmission` with hostile zips (the cases `PackFormatTest` covers, plus bad hashes and bad images), re-encode, stills, the copy check, rate limits, approval and removal triggers, account deletion, `startSceneJob` with `listingId`, rules tests for every collection and Storage path.
- Phone: both themes, TalkBack labels on tiles, stage and sheets, CPU on the profile build while the stage plays (one scene, stops when the screen is left).
