# DoomPet website: design

Date: 2026-11-17. Replaces the home page of the public site (`hosting/doompet/`, served at https://doompet.app and https://doompet.web.app).

The look was settled in the visual companion. The mockup is `.agent/website/.superpowers/brainstorm/50362-1794893762/content/page-v3.html` (untracked, local only; it uses `story.js` and `scenes.js` from the same folder). Research notes are in `.agent/website/research/patterns.md`. This document repeats everything a builder needs, so the mockup is a reference, not a dependency.

## Intent

DoomPet needs a home page that sells the idea in seconds, the way https://thebrainrotapp.com sells Brainrot: a scroll-driven story in which the visitor watches scrolling hurt something. The current page is a short, static one from the first release (a cat, three stills, no motion) and still talks about pets dying at the limit, which built-in scenes no longer do.

**Who lands on it, and what they should do (my call; the owner did not answer this).** People who tapped a DoomPet Reels ad or found DoomPet by search, mostly on phones. The page has one job: get them to install from Google Play. Everything else on it (how it works, App limits, own scenes, questions) exists to make that tap feel safe.

## Goals

- In the first screen, the visitor sees a pet sitting on a reel and getting hit, and a Google Play button.
- The scroll story (owner's pick: A+B mixed, take 1) shows 30 reels hurting the pet, the limit, and midnight bringing it back.
- A visitor can try it without scrolling: drag a slider and watch the pet get worse (from Brainrot's "See for yourself").
- App limits are shown working: a reels app, then the "Go study." stop screen covering it.
- It feels like the app: the same pets, frames, colours, fonts and feedback motion rules (`RcMotion`).
- Fast on a mid-range Android phone on mobile data.

## Non-goals

- No blog, no extra pages, no languages other than English.
- No dark mode for the home page (the story's world is drawn light; the privacy, delete and 404 pages keep their dark mode).
- No analytics, Meta pixel or cookies. Adding any of them needs the privacy page changed first.
- No App Store button until the iPhone app is on the App Store.

## Anti-goals (failures even if it works)

- Invented social proof: no made-up reviews, ratings, press logos, user counts or statistics. The only big number on the page is computed from the visitor's own input.
- Any real app's name or logo inside a picture (owner's rule for store images, 11 Nov). The reels app on the page is a stand-in. Naming the supported apps in plain text ("Works on", the FAQ) is fine; the Play listing does the same.
- Any mention of battery (owner's rule).
- A pet that dies, bleeds or looks limp. Scenes end hurt ("isn't okay"; the baby "is very sick"), never dead, the same as the app.
- A heavy page: shipping all five pets, full fonts or unshrunk photos up front.
- Breaking the privacy or delete pages: Play's listing and the app link to them.

## Constraints

- Firebase Hosting site `doompet` (`firebase.json`, public `hosting/doompet`, `cleanUrls`, no trailing slash). Two sites share the project; deploy with `--only hosting:doompet`.
- The site's Content Security Policy stays strict: no inline scripts and no inline styles. Style attributes written in HTML (or through `innerHTML`/`setAttribute('style')`) are blocked; setting `element.style.x` from a script file is allowed, and so are classes and CSS custom properties set that way. The mockup uses inline `style=""` in several places (clouds, flowers, the fake reels in `phone()`); the build must move those into the stylesheet or set them through `element.style`.
- `/privacy`, `/delete` and `/404.html` keep their content and `site.css`, with three exceptions: their head and header switch from the old cat picture to the app icon and `og.png`; the privacy page's "This website" paragraph is rewritten, because it says the site has no scripts and uses Google Fonts (see Privacy page); and the 404 page's picture changes (see Files).
- Every figure and claim on the page must match the app and the privacy page (see Copy facts).
- Works from 320 px wide up, with a 16 px side gutter and no horizontal scroll. Honors `prefers-reduced-motion`.

## Approaches

| | What | Trade-off |
|---|---|---|
| **A (picked)** | Hand-written static page in `hosting/doompet/`: one HTML file, one stylesheet, two plain scripts, files copied from the app | No build step, nothing installed, fastest page; the mockup is most of the code. Brainrot's site is made the same way. Asset shrinking is done once by a small copy script. |
| B | Vite, like `admin/` | Image processing and hashed file names for free, but more setup, packages and a CI job for one page. |
| C | Astro or Next | Good for a blog or many pages later; too much for one landing page, and a build on every deploy. |

The owner picked A (17 Nov).

## Files

```
hosting/doompet/
  index.html            the new home page (replaces the old one)
  home.css              its styles (site.css stays for the other pages)
  js/story.js           the scene player: Pet, Volley, beat, stageIdx (from the mockup's story.js)
  js/home.js            the page: hero loop, story, slider, App limits phone, calculator, dock
  scenes/<id>/          scene.json + the frames each scene uses, for baby, wet_cat, duckling, stung_dog, brain
  img/                  icon, og.png, the stop-screen photo, three reel photos
  fonts/                Manrope (all pages), Anton cut down to "Go study." only
  site.css              keeps working for privacy, delete and 404; loads Manrope from fonts/
  privacy/, delete/, 404.html   new icon, logo and og image; local font; privacy's "This website" paragraph; 404's picture
tools/site/copy_scenes.mjs      copies the five scenes from app/src/main/assets/builtin/<id>/ into hosting/doompet/scenes/
```

The privacy, delete and 404 pages use `img/cat-healthy.webp` as icon, header logo and og image; they switch to the app icon and `og.png`. The 404 page shows `cat-dead.webp` (a dead pet, which the anti-goals rule out); it shows the duckling's first frame instead (alt "The duckling, fine"), with its words unchanged. Then the three `img/cat-*.webp` are deleted.

## The page, top to bottom

One pet is picked at random per visit from baby, kitten (`wet_cat`), duckling, puppy (`stung_dog`) and brain, and used everywhere on the page (owner: "randomly use different"). Every `.petname` shows its name. Endings: baby "is very sick", the others "isn't okay".

1. **Top bar** (sticky): app icon + "DoomPet"; links "How it works" (to the story), "Questions" (to the FAQ); a dark "Get the app" button (opens Google Play). A hairline appears under it once the page has scrolled.
2. **Hero.** Headline "Every reel you scroll *hits your pet.*" (the second half in orange). Lede: "A pet sits on your reels and takes a hit for each one. Stay under your limit and it's fine." Button "Get it on Google Play" with a small four-colour play mark (drawn, not Google's badge); under it "Free · iPhone soon". Beside it (under it on phones) a phone plays a loop: a reel swipes every 1.8 s, the count goes up by 3 (0/30 … 24/30, the pill turns red from 24), the pet takes a shot and a speech bubble says "Ow." (1-3 swipes), "Ouch." (4-6), "Please stop." (7-8); after 8 swipes it resets to 0 and the pet hops.
3. **Works on**: "Instagram Reels · YouTube Shorts · Facebook Reels · Snapchat Spotlight" as plain text pills.
4. **The scroll story** (id `how`, 340vh tall, a full-screen stage pinned while it scrolls). A sunny hill with drifting clouds and flowers; a health meter at the top ("Kitten 100%", green → amber under 60 → red under 30); the phone in the middle with reels; the pet on the reel; notification cards that pile up on both sides behind the phone (eight stand-in apps: Feed, Clips, Chat, Shop, with lines like "New reel for you", "Because you watched 20 / Here are 20 more"). Scroll progress p drives it (`beat()`):
   - p < 0.08, intro: "This is your kitten" / "Now watch what 30 reels do to it."
   - 0.08 to 0.62, the reels: count = round(rot × 30); one reel per count; the sky and hill go grey with rot; cards appear in order; "This is your kitten on reels" / "**N** reels today".
   - At 29 reels, DoomPet's real heads-up drops from the top of the phone, as the app sends it (`note_last_reel_*`): "DoomPet · now", "Last reel.", "One more and Kitten takes the last hit." (the pet's label, capitalised). It stays until the limit phase ends.
   - 0.62 to 0.76, the limit: "Your kitten isn't okay." / "That was your daily limit."
   - from 0.76, midnight: the screen goes dark with "12:00 Midnight", the world heals, the count is 0, then the pet hops (from 0.88); "Midnight. It's back." / "Keep it under 30 tomorrow."
   - Shots follow the app's volley rule: one shot on screen at a time; fast scrolling only moves the count, and the next shot shows the newest stage. Scrolling back up lowers the stage without a shot.
5. **See for yourself** (soft band): "Drag it. Watch it hurt." / "Every built-in pet gets worse as the reels add up." Five pet chips (the visit's pet chosen), the pet, a big count with "reels", a state line, and a 0-30 slider ("0" … "Your limit: 30"). State: 0 "Fine" (green), 1-9 "A bit hurt" (green), 10-19 "Not doing well" (amber), 20-29 "Really not okay" (red), 30 "Kitten isn't okay" (red). A chip switches the pet; its frames load on that tap.
6. **How it works** (id for the nav is on the story; this is the steps): "Three steps. Then scroll like always." 1 "Pick a pet": "A baby, a kitten, a duckling, a puppy or a brain. Or make your own." 2 "Set a daily limit": "30 reels to start. Change it any time." 3 "Open your feed": "Your pet sits on top and counts every reel. At midnight it's fresh again."
7. **App limits** (soft band, text left, phone right; stacked on phones): "When time's up, the app closes." / "Give any app a daily timer. When it runs out, the app shuts until midnight, behind a stop screen you design." Bullets: "Your photo, your words: "Go study."" and "Need a little longer? Open in 5s gives 15 more minutes, 3 times a day." The phone (spec below).
8. **Your own scene**: "Put anything in the spotlight." / "Your car, a snowman, your boss's plant. If it can take a hit, it can be a scene." Tiles: the first frame of baby, kitten, duckling, puppy, then "+ Yours". Three cards: "Our AI" ("Write a few words or add a photo. DoomPet makes the scene. Uses credits."), "Your AI" ("Send DoomPet's prompt to the AI app you already use, bring the pictures back. Free."), "The market" ("Scenes other people made, checked by a person. Free to use.").
9. **Reels a year** (soft band): "How many reels a day?" slider 10-300, step 10, default 60, "60 a day"; a big red number = n × 365, rolling to each new value (450 ms, ease-out), "reels a year."; "Your kitten would feel every one."
10. **Questions** (id `faq`), native `<details>`:
    - "Can DoomPet see what I watch?" No. To count a reel it reads a few labels on screen, like who posted it, and turns them into a code in memory. The labels are never saved or sent. Only the number of reels stays, on your phone.
    - "Which apps does it work on?" Instagram Reels, YouTube Shorts, Facebook Reels and Snapchat Spotlight.
    - "What happens at my limit?" Your pet is done for the day: very sick or not okay, never gone. Nothing is blocked unless you set an app limit. At midnight it's back.
    - "Does it cost anything?" DoomPet is free, with no ads. Only Our AI scenes use credits, which you buy in the app.
    - "Is there an iPhone app?" Not yet. It's coming.
11. **Final** (id `get`): the pet, fresh, hops when 60% in view; "Your kitten will thank you."; "Free on Google Play."; orange "Get it on Google Play".
12. **Footer**: "© 2026 DoomPet", Privacy, Delete your account, Google Play.
13. **Dock** (phones only, ≤ 820 px): icon, "DoomPet" / "Free on Google Play", orange "Get". Shown once the hero button has scrolled off the top; hidden while the story is pinned (its middle 20% is on screen) and while the final section is in view.

### The App limits phone

A stand-in reels app with no real app's name or logo: status bar "9:41", header "Reels" and a camera icon, a side rail (heart with count, comment with count, share, more), avatar + handle + "Follow", a one-line caption, "♪ original audio", a progress line, and a bottom bar (home, search, new, reels in a filled square, profile). Reel photos: a skateboarder (`sk8.daily`, "golden hour push", 48.2K, 1,204), a meadow at sunset (`wild.meadow`, "wait for the sun", 212K, 3,881), a surfer (`swell.report`, "cleanest set this year", 91.5K, 2,047). Captions and counts get a soft text shadow so they read on bright photos.

The stop screen is the owner's graduate design from 11 Nov (`play-store-studio/public/app/captures/CAPTURES.md`, "Graduate block screen"): the cap-toss photo, "Go study." in Anton, white on a black rounded box near the top; "Future you / is waiting." in Manrope ExtraBold on a black box below it; at the bottom over a dark shade, the orange "Close Short videos" pill, an outlined "Open in 5s" and "Change the limit". It covers the app from 11% down, so the reels app's dimmed header shows above it.

Loop, about 8.6 s, starting when 35% of the phone is visible and stopping when it leaves:
- 0: first reel. 0.45 s: swipe to the meadow. 0.8 s: the heart pops red, the count becomes 212K.
- 1.5 s: the app dims to 50%, the stop screen springs up (0.6 s, slight overshoot). The owner asked for it early (17 Nov: visitors won't wait).
- No "Short videos closes in 1 minute" toast: the mockup had one, but the app shows it only a minute before an "Open in 5s" opening ends, never before the first stop screen (`ReelService.warnClosing`).
- 2.9 s to 6.9 s: "Open in 4s" … "Open in 1s", then "Open" (white, ready), one second per step as in the app.
- 7.7 s: Close is pressed (0.96). 7.9 s: the stop screen drops away, the screen goes black ("closed"). 8.6 s: start again.
- Reduced motion: no loop; the stop screen sits over the app.

## Motion and feel

Taken from the app's `RcMotion` rules and Brainrot's welcome video:
- A hit: the pet squashes and jolts, with a red radial glow behind it. No vibration on a hit (app rule).
- Counts and the yearly number roll; the story's count is driven by scroll.
- Notification cards and the heads-up drop in on a spring.
- At midnight and in the final section the pet hops.
- Every button and chip shrinks to 0.96 while pressed and springs back.
- Sections rise in (18 px, fade) once as they enter.
- Clouds drift slowly.
- With `prefers-reduced-motion`, things change in place: no loops, jolts, hops, drifting or rise-ins; the story still follows scroll without shots.
- Nothing animates off screen: loops stop when out of view (`IntersectionObserver`), and the scroll handler runs once per animation frame.

## Pets and frames

`js/story.js` is the mockup's engine, with one change: it reads scenes from `/scenes/<id>/scene.json` and frame files instead of `window.SCENES` data URIs. It plays clips at their own fps, idles each stage's `idle` clip, plays the `hit` clip on a hit, and flies the scene's `throw` (thrown clip from a random allowed edge, a lifted path, then the `after` clip fading away) before the hit. Stages are picked by `from` ≤ count / limit, as in `FramePlayer`.

Loading: the visit's pet loads first; its frames are fetched and decoded before it plays (show its first frame while the rest load). Other pets load only when a chip is tapped. The four tiles use each scene's first frame only.

`tools/site/copy_scenes.mjs` copies `scene.json` and the frames it lists for the five scenes. Re-run it when a built-in scene changes. Frames are 384 px WebP (about 350-600 KB per scene in total).

## Fonts, images and size

- Manrope from the app's `res/font/manrope.ttf`, converted to WOFF2 and cut to Latin; used by every page of the site (the privacy, delete and 404 pages switch from Google Fonts to it).
- Anton (`res/font/anton_regular.ttf`) only for "Go study.": cut down to those glyphs, or the phrase drawn as an SVG. Never the whole 170 KB font.
- Photos are CC0 from Wikimedia Commons, saved as WebP or JPEG at most 720 px on the long side: "Enjoy The Moment (Unsplash).jpg" (the graduate), "Man carrying skateboard (Unsplash).jpg", "Dancing in the meadow at dusk (Unsplash).jpg", "Surfing with yachts (Unsplash).jpg". Keep their source names in a comment or a credits note in the repo.
- `og.png` (1200 × 630): the pet on a reel with "Every reel you scroll hits your pet." Made once from the page with the existing Playwright set-up.
- Budget: HTML + CSS + JS under 60 KB compressed; the first screen (hero with its pet, icon, fonts) under 1 MB; photos and other pets load only when needed (`loading="lazy"` or on demand).

## Head, links and hosting

- Title "DoomPet: Stop Doomscrolling". Description: "A pet takes a hit for every reel you scroll. Quit scrolling, limit screen time." (the Play short description). Canonical `https://doompet.app/`. Open Graph and Twitter card with `og.png`. Icon and apple-touch icon from the app icon.
- Play link everywhere: `https://play.google.com/store/apps/details?id=dev.vishnuv.realitycheck&utm_source=doompet.app&utm_campaign=home`, so Play Console shows visits from the site. Every install button opens it directly: the top bar's "Get the app", the hero button, the dock's "Get" and the final button. None of them scrolls to the final section first (the mockup's `#get` was a placeholder).
- `firebase.json`, site `doompet`, Content Security Policy becomes: `default-src 'none'; script-src 'self'; style-src 'self'; font-src 'self'; img-src 'self'; connect-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`. The other headers stay.
- Before deploying, check it in a preview channel (`firebase hosting:channel:deploy <name> --only doompet`) with the real headers; the owner looks at it; then `firebase deploy --only hosting:doompet`. Deploying is the owner's go-ahead, not the builder's.

## Privacy page

The privacy page's "This website" paragraph becomes: "This site has no cookies and no analytics. Its scripts only play the pictures on the page and send nothing. Its fonts and pictures come from this site, and Firebase Hosting serves the pages." The date at the top changes to the day the new site goes live. The owner reads it in the preview before deploying.

## Copy facts (keep in step with the app)

- Reel counts, limits and scenes stay on the phone; labels become a code in memory and are never saved or sent; DoomPet never reads typing (privacy page, 15 Nov).
- Supported: Instagram Reels, YouTube Shorts, Facebook Reels, Snapchat Spotlight (the Play listing's four). TikTok, Instagram Lite and Facebook Lite are built but not checked on a phone, so the page doesn't claim them.
- Notes the page shows are the app's own: "Last reel." / "One more and X takes the last hit." at one reel before the limit.
- Default limit 30 reels. The five listed scenes never die. App limits: Open in 5s gives 15 minutes, at most 3 times per app a day; a blocked app opens again at midnight.
- Free, no ads; Our AI uses credits bought in the app. Android on Google Play; iPhone not released.

## Checking it

- Playwright (from `admin/node_modules`, system Chrome) at 360, 390, 768 and 1280 wide: no page errors, no CSP violations (serve with the real headers, e.g. the hosting emulator), no horizontal scroll; screenshots of the hero, the story at p = 0.02, 0.4, 0.68, 0.95, the slider at 0, 15, 30, the App limits phone at 0.3 s and 3 s, and the rest.
- The same with reduced motion on.
- `node --test` for the pure parts of `story.js` (`beat`, `stageIdx`, the volley rule), kept in `tools/site/`.
- Every link works: Play (with its UTM), `/privacy`, `/delete`, the in-page anchors; the privacy and delete pages still look right with the local font.
- Lighthouse on a mobile profile as a sanity check; no hard score target.

## Left to the builder

- How `home.js` is split into functions, and CSS naming.
- Exact spring curves and timings not listed above (keep them close to the mockup).
- Cache headers for `/scenes/**`, `/img/**` and `/fonts/**` (longer caching is fine if file names change with content).
- The WOFF2 conversion and Anton cut (a throwaway Python venv with `fonttools` and `brotli` works; nothing is added to the repo's tools).
- Whether the scenes copy script also has a `--check` mode.

## Open items (owner)

- When to deploy: version 7 ("3.0") is at 10% of production since 16 Nov. Until it reaches 100%, someone installing from this page may get the first-release app (a cat that dies, no baby).

- "iPhone soon" in the hero and FAQ: change when the iPhone app ships.
- Reviews or ratings: none yet; add a section only once real ones exist.
- Meta pixel or any analytics: needs a privacy page change first; not in this work.
- Update CLAUDE.md's hosting line to describe the new page once it ships.
