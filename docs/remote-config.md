# Remote config: `config/app` and `config/detectors`

Two Firestore documents that steer copies of the Android app already on phones, with no app release. Anyone can read them (`firebase/firestore.rules`); no client can write them. Edit them in the Firebase console or from the admin website.

The app reads both when it opens (at most every 6 hours) and twice a day in the background (`health/DailyCheck`). It caches the last answer in `filesDir/remote/`, so a change reaches a phone within about 12 hours, or at once if the user opens the app after the 6-hour spacing. A missing document means "use the built-in values". A field that is missing, of the wrong type or out of range also keeps its built-in value. A typo can't stop counting or lock anyone out, except through a wrong `minVersion` number itself; while the update screen shows, the app reads again every minute, so a corrected number lifts it within a minute.

## Access

The admin website reads and writes both documents through the `admin` function (`functions/src/admin*.ts`), which checks the `admin` claim on every call. The rules are unchanged: anyone reads, no client writes.

## `config/app`

| Field | Type | Meaning |
|---|---|---|
| `minVersion` | integer | Apps with a `versionCode` below this show only "Time to update" and an Update button (Play's in-app update, or the Play listing). Use when a server change breaks old versions, or a version has a bad bug. `0` or absent: no floor. |
| `nudgeVersion` | integer | Apps below this get Play's update screen once per new version Play offers. Backing out carries on as before. `0` or absent: never. |
| `repoUrl` | string | Where the About screen's "Read the code" card opens. Must start with `https://github.com/` and have a path after it. There's no built-in address: while it's missing or bad, the card doesn't show. Leave it unset until the code is public (after both releases, in its new repo), then set it to that repo. |

`versionCode` is in `app/build.gradle.kts` (6 is "2.0"). Raise `minVersion` only after the newer version is live on Play for everyone in the rollout, or those users will see an Update button with nothing to update to.

Event: `update_asked` with `kind` `required` or `nudge`.

## `config/detectors`

What the reel detectors (`reel/Detectors.kt`) look for. When Instagram, YouTube, Snapchat, Facebook, TikTok or one of the Lite apps renames a view in an update, or a language's label isn't covered, counting stops silently. Fix it here, then fix the built-in default in `reel/DetectorConfig.kt` in the next release.

View ids are the part after `:id/` (letters, digits, `_`, up to 100).

**Every field is a list, so old and new app versions work at once.** Play rolls an update out over weeks, and some people never update. When Instagram renames a view, list the new name first and keep the old one, for example `"pager": ["clips_pager_v2", "clips_viewer_view_pager"]`. Each phone finds the name its version uses and tries that one first from then on, so it costs one lookup per read. Only screens without the view (the home feed) try every name, so list at most 4. A single string is also accepted for one name. Drop the old name once `detect_check` shows that version is gone.

Labels are lists of strings (up to 60 characters, up to 30 of them), and every label in a list counts. A list replaces the built-in one, so include the English label too.

```json
{
  "instagram": {
    "pager": ["clips_viewer_view_pager"],
    "video": ["clips_video_container"],
    "caption": ["clips_caption_component"],
    "reelBy": ["Reel by "],
    "sheet": ["bottom_sheet_container"],
    "sponsored": ["Sponsored "]
  },
  "youtube": {
    "recycler": ["reel_recycler"],
    "overlay": ["reel_player_overlay_root", "reel_player_page_container"],
    "timeBar": ["reel_time_bar"],
    "channel": ["Go to channel "],
    "of": [" of "],
    "panel": ["app_engagement_panel"]
  },
  "snapchat": {
    "container": ["spotlight_container"],
    "viewer": ["opera_viewer"],
    "page": ["opera_content_index"],
    "survey": ["spotlight_cta_survey"]
  },
  "facebook": {
    "viewer": ["Reels tab details", "Reel details"],
    "author": ["View %s's reels"]
  },
  "tiktok": { "player": ["player_view"] },
  "tiktokLite": { "player": ["simplayer_api_player_view"] },
  "instagramLite": { "player": ["video_view"], "top": ["main_layout"] },
  "facebookLite": { "player": ["video_view"] }
}
```

The values above are the built-in ones, except Facebook's, which are only the English ones of its 73 built-in languages (`FacebookLabels` in `reel/DetectorConfig.kt`).

From 3.0.2, YouTube identity uses the current channel and caption. `timeBar` and `of` remain accepted for compatibility with older clients but do not affect the new detector. Facebook also finds its viewer by shape (Facebook 588 labels it just "Reel"), but only with the author's label inside, so `facebook.author` labels matter for both ways.

- `instagram.reelBy`: how a reel's video describes itself ("Reel by name. ...").
- `instagram.sponsored` (from 3.0.3): how an ad's video describes itself ("Sponsored Reel by name. ..."), matched with `startsWith`. An ad keeps the pet on screen but isn't counted. In a language with no listed label, ads are counted as before.
- `youtube.channel`: the channel button's description ("Go to channel @name").
- `youtube.of`: the time bar's separator ("0:05 of 0:31").
- `youtube.panel` (from 3.0.3): the comments and description panel. While it covers a quarter of the screen or more, the short is covered: the pet hides and nothing is counted.
- `instagram.sheet` (from 3.0.3): the comments sheet (any bottom sheet). While it covers a quarter of the screen or more, or the reel's video is under 90% of the pager's width, the reel is covered.
- `snapchat.page`: not a view id. It is a label list: the start of the page's content description (matched with `startsWith`), with the same limits as every label list: at most 30 entries (the app reads only the first 30), each at most 60 characters, not blank (a blank prefix would match every description) and with no control characters; an entry that breaks one is dropped, and a list left empty keeps the built-in one. Only `container`, `viewer` and `survey` are view ids.
- `facebook.viewer`: the full-screen reel's description: "Reels tab details" on the Reels tab, "Reel details" for a reel opened from the feed or a profile. Facebook strips its view ids, so the viewer is found by layout (the full-screen nodes) and this label confirms it. Facebook's language is its own in-app setting, apart from the phone's.
- `tiktok.player`, `tiktokLite.player`, `instagramLite.player`, `facebookLite.player`: the video player's view id, one per page (`PlayerReels`). These apps are known by their player alone. The ids come from other open-source reel blockers (Scrolless, 2026-11-11), not from dumps of our own, so these are the first boxes to check when `detect_check` shows `not_found` for one of them. `tiktok` also serves TikTok Asia (`com.ss.android.ugc.trill`) and Douyin (`com.ss.android.ugc.aweme`), each under its own package's prefix. A reel is the words on its page with the counters left out, so there are no labels to translate.
- How each viewer is told from the app's other screens is code (`PlayerViewer`), not config: TikTok's player fills the screen; Facebook Lite's fills a view group that can't be clicked, in a scrolling list (its feed posts can be clicked).
- `instagramLite.top`: the view the reel list must start at the top of. Instagram Lite plays its feed, Explore and Stories through the same `video_view`; only the Reels list has no header above it. Only Instagram Lite has this box; a `top` sent for another app is ignored.
- YouTube Kids (`com.google.android.apps.youtube.kids`) and ReVanced (`app.revanced.android.youtube`) use the `youtube` boxes, looked up under their own package (ReVanced's under YouTube's too).
- `facebook.author`: the author's button, with `%s` for the name ("View %s's reels", "%s की रील्स देखें"). Exactly one `%s`, with words around it. Spaces next to `%s` don't matter.

**Facebook's lists are added to the built-in ones, not instead of them.** The built-in lists cover English, Hindi, Malayalam, Tamil, Urdu, Bengali, Telugu, Marathi, Gujarati, Punjabi, Assamese, Nepali (Reels tab only), Spanish, Portuguese, Arabic, French, Vietnamese and Thai, so send only a new language's labels. Adding labels costs nothing per read: the viewer's label is looked up in a set.

These are translated by the apps. A phone in a language with no listed label is still counted: Instagram by the first sentence of the reel's description ("Reel de name"), YouTube by the `@handle` in the channel button. Without a listed `youtube.of`, two shorts in a row from one channel count once, because the duration can't be read. Facebook has no such fallback: in a language whose `facebook.viewer` label isn't listed, nothing is counted and `detect_check` shows `not_found`, so list the language's viewer label (and its author labels, or two reels in a row with no caption from one author count once). Listing a language's labels makes its counting exact again. To add one, take a dump with the phone in that language, on the reel, and add the label. `uiautomator dump` fails while a video plays; a debug build can dump the tree itself (`service/DebugDump.kt`).

### Knowing when a detector broke

Each day, every reel app that was used logs one `detect_check` event (`health/DetectHealth`) with these parameters:

- `app`: `instagram`, `youtube`, `snapchat`, `facebook`, `tiktok` (TikTok and TikTok Asia), `douyin`, `tiktok_lite`, `instagram_lite`, `facebook_lite`, `youtube_kids` or `revanced`.
- `app_version`: that app's version name.
- `result`:
  - `counted`: at least one reel was counted.
  - `viewer_only`: the reel viewer was found, but no reel could be told apart. An inner view or a label changed, or the language isn't covered.
  - `not_found`: the app was used enough and the viewer was never found. This is also what home-feed-only use looks like, so watch for jumps, not the level.

In Analytics, break `detect_check` down by `app_version` and `result`. A new version whose share of `counted` falls while the older ones hold is a broken detector.
