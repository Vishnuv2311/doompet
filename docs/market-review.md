# Market review

For whoever builds the admin website. People offer scenes to the market; nothing goes live until a person here approves it. This page is the contract between the website and the server (Cloud Functions in project `reality-check-36679`, Firestore `(default)` and Storage in `us-central1`).

The website writes through the Admin SDK (the app's rules let no client write any of this). It writes only the fields listed here. The server does the rest: when a submission changes status, a trigger publishes it, refuses it or tells the creator, so the website never touches `listings` except to remove one.

## The queue

```
submissions where status == "waiting" order by at asc
```

Oldest first. Show the flagged ones first. A submission is flagged when any of these is true:

- `screening.name` or `screening.idea` is not `false` (`true`, or `"violence"`, which is allowed on its own but worth a look)
- `screening.frames` is not empty (a list of `{frame, flag}`, only the flagged frames; `frame` is the frame's file name, as `scene.json`'s `frames` lists it, and `flag` is `true` or `"violence"`)
- `screening.copied.frames` is above 0 (frames that match another creator's live listing; `copied.listings` names them)

`submissions` has indexes for `(status, at)` and `(uid, at)`.

## What to open

A waiting submission has `files`: a Storage folder path ending in `/`. Open from it:

- `{files}clean.doompet`: the scene as it would be published. Play it with the same player as the app, or unzip it (a zip with `manifest.json`, `scene.json` and WebP frames).
- `{files}s0.webp`, `s1.webp`, ...: one still per stage, in stage order.

Read these two, not the creator's upload (`submissions/{uid}/{id}.doompet`, which can hold anything and is never shown to anyone).

When `jobId` is set (`madeWith` is `our_ai`), the words the scene was made from are in `sceneJobs/{jobId}` (`description`, `style`, `frames`).

## Submission fields

Written by the creator's call or the server. The website reads them.

| Field | Meaning |
|---|---|
| `uid` | The creator. Never copied to a listing |
| `handle` | The creator's handle when the check ran, to show beside the submission. Written by the check (on `waiting` and on the server's own refusals). The listing shows the handle the creator holds when it is published, which may be newer. `joinMarket` screens handles and refuses any containing `doompet`, `official`, `admin`, `support`, `moderator`, `staff` or `team` (dots and underscores ignored) |
| `name`, `idea`, `style`, `madeWith` | What the creator typed. `madeWith` is `our_ai`, `your_ai` or `other`. `style` is one of the 28 style names in `STYLES` (`functions/src/prompts.ts`: `CARTOON`, `CLAY`, `PIXEL`, `ANIME` … `PHOTO`, shown as Realistic) |
| `jobId`, `replaces` | The Our AI job; the live listing id this one would replace as a new revision |
| `status` | `checking`, `waiting`, `approved`, `live`, `refused`, `removed`, `withdrawn` |
| `at` | When it was submitted |
| `queuedAt` | When its check was last queued |
| `uploadMd5` | The hash of the upload the creator submitted; the check refuses a changed upload |
| `files` | Folder of the checked copy (see above). Set with `screening` and `cleanHashes` by the same check run |
| `screening` | `{name, idea, frames, copied}`: `name` and `idea` are `false`, `true` or `"violence"`; `frames` the flagged frames, each `{frame, flag}` with the frame's file name and `true` or `"violence"`; `copied` is `{frames, listings}`. Screening records, it refuses nothing about what a scene shows |
| `cleanHashes`, `frameHashes` | Hashes of the clean frames and of the originals. The server compares them to find copies |
| `localName`, `bytes`, `frames` | The scene's own name (from its file), the clean pack's size, its frame count |
| `listingId`, `revision` | Reserved when it is approved; the listing it publishes into |
| `notifiedAt`, `noticeAt` | The creator's notice: `noticeAt` while it is being sent, `notifiedAt` once sent. Don't write them |
| `publishProblem` | See below |
| `reason`, `note` | The decision |

## Deciding

Set these on a `waiting` submission.

| Field | Allowed values |
|---|---|
| `status` | `approved` or `refused` |
| `reason` | Required with `refused`: `copied`, `real_person_no_consent`, `sexual`, `violent`, `hate`, `broken`, `other` |
| `note` | Optional text. The creator sees it under the refusal, as written, up to its first 300 characters. Don't put a file name or anything from inside the upload in it |
| `name` | Optional edit, 1 to 40 characters, no leading or trailing space |
| `idea` | Optional edit, up to 500 characters (it may be empty) |
| `sets` | Optional list of collection ids from `config/market.collections`, up to 20 |
| `rank` | Optional integer. Under Hot, Trending and Popular a tie goes to the higher `rank`; Name ignores it. Default 0 |

Set `name`, `idea`, `sets` and `rank` before or in the same write as `approved`. Changing `name` or `idea` on a listing that is already live does nothing; to change a live listing's `sets` or `rank`, write them on `listings/{id}`.

What the server does:

- `approved`: builds the pack again with the approved `name` and `idea`, writes it and its stills under `market/{listingId}/`, creates or updates `listings/{listingId}` (a new revision if `replaces` is set), sets the submission to `live`, and pushes "Your scene is in the market".
- `refused`: pushes the reason to the creator. The files stay 30 days (see Clean-up).

### When it can't publish: `publishProblem`

If an approved submission can't be published, the server leaves it `approved` and writes `publishProblem`:

| Value | Meaning | Fix |
|---|---|---|
| `name` | The `name` is empty, over 40 characters or has spaces at the ends | Edit `name`. The server tries again when `name`, `idea`, `rank` or `sets` changes |
| `idea` | The `idea` is over 500 characters | Edit `idea` |
| `rank` | The `rank` is not a whole number | Edit `rank`. The server tries again when it changes |
| `sets` | `sets` is not a list, has more than 20 entries, or holds an id that isn't in `config/market.collections` | Edit `sets` |
| `no_handle` | The creator has no handle (they deleted the account's market data) | Nothing to edit: the creator must join the market again. After that, set `status` to `waiting` and then to `approved` again, or refuse it |
| `not_checked` | It was approved before its check finished, so it has no `files` to publish (only a `waiting` submission should be approved) | Set `status` back to `checking`: the hourly sweep queues its check again if it was submitted under 24 hours ago, and refuses it after that. Or refuse it |
| `broken` | Its checked copy (`{files}clean.doompet`) is missing or can't be read | Refuse it with `reason` `broken`; the creator can send it again |

`publishProblem` is removed when the scene goes live.

### Refusals the server makes on its own

These submissions never reach the queue. Show them in a "refused" list if you want to:

| `reason` | `note` | When |
|---|---|---|
| `broken` | `A file in the scene couldn't be read.` | The pack can't be read, breaks a cap (300 frames, 1 MiB a file, 32 MiB a pack, 1024 px a side) or fails its hashes. The note is fixed words: what was wrong can name files from the upload |
| `broken` | `A picture can't be decoded` | A frame passed the header checks but won't decode |
| `broken` | `The upload changed` | The file differs from the one submitted |
| `broken` | `The upload is missing` | The file is gone |
| `broken` | `The check didn't finish` | Still checking after 24 hours |
| `copied` | `Most of the pictures are already in the market` | At least 80% of the frames are already in other creators' live listings. A frame matches by the hash of its upload bytes or of its clean re-encode, so re-saving a market frame doesn't hide it |
| `other` | `The scene it replaces isn't in the market any more.` | A replacement whose listing was removed |
| `other` | `A newer version of this scene was published.` | A replacement approved after a newer revision went live |

## Listings

`listings/{listingId}` is what the app shows. It never holds a uid: a creator appears as `handle` and `creator` (the first 16 hex characters of SHA-256 of `"doompet-market:" + uid`).

| Field | Meaning |
|---|---|
| `status` | `live`, `removed` or `withdrawn` (by the creator). The app lists `status == "live"`. It opens on Hot, and the user picks Hot, Trending, Popular or Name. Under Hot, Trending and Popular a tie goes to the higher `rank`, then the newer `publishedAt`; Name ignores both |
| `name`, `idea`, `style` | As approved |
| `frames`, `bytes`, `stages` | The scene's size; the daily-limit fractions where each stage starts |
| `stills`, `pack`, `revision` | Storage paths of the current revision |
| `handle`, `creator` | The maker |
| `sets` | Collection ids |
| `rank` | Integer. Breaks ties under Hot, Trending and Popular, higher first; Name ignores it |
| `uses`, `week`, `lastWeek`, `hot` | How often the scene was put to use: all time, the last 7 days, the 7 days before, and a score that favours recent days. The server writes them every hour to live listings. Show them if you like, but never write them |
| `publishedAt` | When this revision went live |
| `goneAt` | Set when the listing leaves the market (removed or withdrawn). The 30 days before clean-up start here |
| `cleanedAt` | Set after the clean-up removed its files. The document stays as a record |

The website may write `rank` and `sets` on a live listing, and `status` to remove it. Nothing else.

`listingUses/{listingId}` holds the counts behind `uses`, `week`, `lastWeek` and `hot` (a total and the last 14 days). It is server-only: the website doesn't read or write it, and it is deleted with the listing's other data at clean-up.

### Removing a listing

Set `listings/{id}.status` from `live` to `removed`. The server marks the creator's submission `removed`, sets `goneAt`, deletes the listing's files under `market/{id}/` at once, and tells the creator. The app stops showing the scene at its next refresh; copies people already installed keep working. The checked copy under the submission's `files` stays for you to review (until the clean-up). A creator who withdraws a scene also has its `market/` files deleted at once. Only a `live` listing can be removed this way.

## Reports

People report a listing from the app. `marketReports/{listingId}`:

| Field | Meaning |
|---|---|
| `count` | Reports from signed-in users. Each user counts once per listing |
| `reasons` | Map of reason to count, for signed-in reports. Reasons: `sexual`, `violent`, `hate`, `real_person`, `copied`, `other` |
| `anonCount`, `anonReasons` | The same for reports made signed out. Anyone can send these, so weigh them lower than `count`. They stop counting at 50 |
| `lastAt` | The latest signed-in report, or when the report was first made. Signed-out reports never move it |

Only a live listing can be reported. Under each report, `marketReports/{listingId}/by/{uid}` records who reported (private; only the server uses it to count a user once). A report acts on nothing. A person reads the tally and removes the listing if it needs to go. Reports and their `by` records go 30 days after `lastAt`, and a user's own `by` records go when they delete their account.

## `config/market`

Public, read by the app and the server. A bad value takes its default.

| Field | Type | Meaning | Default |
|---|---|---|---|
| `termsVersion` | whole number | The lowest version of the app's market rules that counts as accepted. The app shows its own copy of the rules and sends that copy's version (`RULES_VERSION`, 1 now) when someone joins; the server keeps it as `users/{uid}.marketTerms`. Joining with an older version is refused (`failed-precondition`, details `{reason: "old_rules"}`), and submitting needs `marketTerms` at or above it. Raise it only to a version a released app shows: an app with older rules says "Update DoomPet to read the new market rules." and can't join | 0 |
| `maxWaiting` | whole number, 1 or more | Submissions a creator may have checking or waiting | 3 |
| `maxPerDay` | whole number, 1 or more | Submissions a creator may make in 24 hours | 10 |
| `collections` | list of `{id, label, order}` | The sections down the market's tray (for example Trending, Animals, Vehicles), top to bottom by `order`; `id` and `label` text, `order` a whole number. A listing shows in every collection named in its `sets`; listings in none come last under "More scenes". With no collection holding a live listing, the tray is one plain grid. A bad entry (an `order` of 1.5 too), a repeated `id`, or the ids `all` and `rest` are dropped | none |

### Categories

The market has two ways to narrow it:

- **Across the top, style chips:** All, then each style that some live listing has (any of the 28 styles, such as Cartoon, Watercolour or Realistic). They come from each listing's `style`, so the website does nothing for them.
- **Down the tray, collections:** the website makes them in `config/market.collections` and puts a scene in one or more with `sets` (on the submission when approving it, or on `listings/{id}` once live). Removing a collection from the list hides its section; listings that named it fall to "More scenes" until their `sets` change, and approving a submission whose `sets` names a missing collection fails with `publishProblem: sets`.

## Clean-up

The server runs a daily clean-up (with `cleanUpScenes`, 03:45 India time, `Asia/Kolkata`; the hourly sweep uses the same time zone):

- A refused submission goes with all its files 30 days after it was submitted.
- A removed or withdrawn listing already lost its `market/` files when it was taken down. 30 days after `goneAt` its frames, reports and checked copies go (and any `market/` file still there). The listing document stays with `cleanedAt`.
- Files of a revision that isn't current go once 30 days old.
- A report goes 30 days after its last one.
- An upload (`submissions/{uid}/{id}.doompet`) more than a day old with no submission goes.

An hourly sweep queues a check that has been stuck for 30 minutes again and refuses one after 24 hours.

Files under `market/` can be fetched by their path but not listed. They are deleted when a listing is removed or withdrawn, so a removed scene's files aren't left readable.

## Access

`firebase/firestore.rules` lets the app read live listings, its own submissions and `config/market`, and write nothing in the market. `handles`, `marketReports`, `listingFrames` and `listingRevisions` are closed to every client. The website reaches all of it through the `admin` function (`functions/src/admin*.ts`), which checks the `admin` claim on every call and uses the Admin SDK; the rules are unchanged, and stored files come through the `adminFile` function.
