# About screen and Talk to DoomPet

Status: waiting for the owner's approval. Mock-ups: `.agent/about/site` (`python3 serve.py`, port 8133, section "Your mix"). The research is on the same site.

## Why

DoomPet has no way for someone to reach its maker except a Play review, and the Settings row "About DoomPet" has nothing behind it. The owner wants a real About screen that links to the project's source on GitHub, and a way to collect feedback and answer it.

Success: someone with a bug or an idea writes one message in under a minute, without an account, and later gets the owner's answer as a notification and in the app. The owner reads and answers everything from the admin website.

## Goals

- An About screen with the owner's line and the GitHub link.
- A feedback chat, "Talk to DoomPet", reached from Settings, with no sign-in.
- Replies from the admin website that reach that one phone as a notification and a chat bubble.
- Settings rows for Talk to DoomPet, Rate on Google Play, Share DoomPet and About DoomPet.

## Non-goals

- The admin website's screens. This repo defines the contract (`docs/feedback.md`); the website lives elsewhere.
- The iPhone app.
- Email, tickets, live chat or automatic AI answers.
- Translations (none exist yet).

## Anti-goals

These would make it a failure even if it works:

- Anyone uses a message to find out who wrote it. No uid, email or name is stored with it, and the website never shows or matches its push token (see "How far anonymity goes").
- The app calls a message anonymous. It isn't strictly true, so the app doesn't say it.
- Reel numbers, package names or the scene in use travel with a message (owner's rule, 2026-11-05).
- Technical words on screen (the **Errors** rule in `CLAUDE.md`).
- Anything that nags people to write. There are no prompts or cards; people come to it from Settings.

## What the owner decided

- **Layout:** About comes from option B and the chat from option C. Talk to DoomPet, Rate and Share sit in Settings, outside About.
- **Tapping Talk to DoomPet** opens C's chat thread with bubbles.
- **Feedback goes** to a list in Firebase, read on the admin website.
- **No user details;** the owner can still reply, through a notification and as a reply in the app. The phone's push token may be saved with the feedback for this.
- **The line:** the owner's reason was "To improve the people life save time". The screen says *"I made DoomPet to improve people's lives and save their time."* (grammar cleaned up by Claude; the owner can change it).
- **Signed nameless:** "The person who made DoomPet". Replies show as "DoomPet".
- **How far anonymity goes (A, 2026-11-07):** the system relies on nobody looking, not on it being impossible to link. Claude read the owner's answer as also saying no sentence about this appears in the app (no "Anonymous", no "No name or email needed").
- **Device details stay:** app version, Android version and phone model are sent with a message.
- **GitHub:** the Read the code card always shows, and the owner accepts a 404 until the repo is public.
- **Order:** the error redesign leftovers came first (done, `61d8d33`).

## Screens

### Settings

A new group, "DoomPet", holds these rows, in this order:

1. **Talk to DoomPet.** "Bugs, ideas, anything." An orange count shows when a reply is unread. Opens the chat.
2. **Rate on Google Play.** The existing Rate row moves here, keeping `openStoreListing`.
3. **Share DoomPet.** Android's share sheet with one line and the Play link.
4. **About DoomPet.** The existing row, now opening About.

A "Privacy" group keeps What DoomPet reads and Privacy policy. Licences moves to About.

### About (`Route.About`)

From the top:

- A still of the cat with the app icon badge.
- The owner's line, then "The person who made DoomPet".
- **Read the code** card: GitHub mark, "DoomPet is free and open source", opens the repo in the browser.
- Licences row.
- "Version 2.0 (6)" at the foot, from `BuildConfig`.

### Talk to DoomPet (`Route.Talk`)

One conversation per install, as a chat:

- **Greeting** (local, never sent): "Hi! Tell me what's broken or what you'd like. I read everything."
- **Kind chips** above the box, for the first message only: "Something's broken", "An idea". Optional; none picked means other.
- **Message box**, up to 2000 characters, with a send button.
- **Under the box**, before the first message: "Your app version and phone model are sent with it." It must not say "nothing else", because the push token goes too; the privacy page explains the token.
- **After sending:** the bubble rises, "Sent ✓", then a local line: "Got it, thanks. You'll get a notification when I reply."
- **Android 13+ with notifications off:** after the first send only, ask for the permission. If refused, replies still show in the chat.
- **Failure:** the message stays in the box or as a bubble marked not sent, with Try again through `ProblemLine`. It is never lost.
- **Overflow menu:** "Delete this conversation", with a confirmation. See Deletion.

The notification says "DoomPet replied" plus the start of the reply, and opens the chat. The tap must pass `guardStack`.

### Motion

Small, once, then still. Nothing loops. With animations off, everything just appears (`rememberMotionOn`). The site shows each one.

- About: the cat blinks once (260 ms); the icon grows 0.7 to 1 with a small overshoot (460 ms); the rest rises 8 px, 50 ms apart.
- Settings count: pops in (380 ms spring).
- Send: the bubble springs up from the box (360 ms); "Sent ✓" fades in (300 ms); the local line rises 400 ms later.
- A new reply: three dots bounce three times (1.5 s) and the bubble replaces them. This plays only the first time the chat opens on that reply.

## How replies reach a phone with no account

The phone makes a random `threadId` and `secret` (each 128 bits or more) on first send, and keeps them in `noBackupFilesDir`, along with its copy of the chat. Reinstalling or changing phones loses the conversation. That is the cost of not using an account, and the owner has accepted it.

### How far anonymity goes

Nothing stored with a message names anyone, but a message can be traced in three ways. The owner chose to rely on nobody doing so.

- **The push token.** `pushToken` on the thread is the same token as `users/{uid}.fcmToken` for anyone signed in, and the website has admin access to both. Rule: the website never shows, exports or matches it.
- **The signed-in ID.** Callable functions receive the signed-in user's ID token with every call. Rule: these functions never read `req.auth`, store it or log it.
- **Server logs.** Request logs may record IP addresses. The builder checks this project's log settings, and the privacy page says what is true.

The privacy page says plainly that the token is kept so a reply can reach the phone, and that it isn't used to find out who wrote the message.

### Firestore

No client rule matches these, so only the server and the website's admin access can read them.

`feedback/{threadId}`:

| Field | Meaning |
|---|---|
| `secretHash` | SHA-256 of the secret. The secret itself is never stored. |
| `kind` | `bug`, `idea` or `other`. |
| `appVersion`, `sdk`, `model` | From the latest message. |
| `pushToken` | The phone's FCM token, or null. |
| `createdAt`, `lastAt` | Timestamps. |
| `status` | `new` until the website changes it. The website owns this field. |
| `lastFrom` | `user` or `dev`, so the website can list what's waiting. |

`feedback/{threadId}/messages/{messageId}`: `from` (`user` or `dev`), `text`, `at`.

### Functions

All are `onCall` in `us-central1` with `enforceAppCheck`, and work signed out.

- **`sendFeedback`** (`consumeAppCheckToken`; the app uses `ONE_USE_TOKEN`). Takes `threadId`, `secret`, `messageId`, `text`, optional `kind`, `pushToken`, `appVersion`, `sdk`, `model`. The first message creates the thread; later ones must match `secretHash`. `messageId` is client-made, so a retry doesn't send twice. Limits: 1 to 2000 characters, 5 messages a day per thread, and a global ceiling on new threads a day (`config/feedback.maxNewPerDay`, default 500; a bad value takes the default).
- **`readFeedback`**. Takes `threadId`, `secret`, an optional `after` timestamp and an optional new `pushToken`. Returns only `from: dev` messages after `after`. A wrong secret gets the same answer as a thread that doesn't exist.
- **`deleteFeedback`**. Takes `threadId`, `secret`. Deletes the thread and its messages.
- **A Firestore trigger on a new `messages` document** with `from: dev`: updates `lastAt` and `lastFrom`, and sends a data-only push `{kind: "feedback", threadId}`. The reply's text never goes through FCM. A `messaging/*` error drops the token, except the temporary ones, as the other push code does.

`PushService` handles `kind == "feedback"`: it calls `readFeedback`, then posts the notification with the reply's start. If that fails, it posts "DoomPet replied" with no text.

The app checks for replies when Talk to DoomPet opens, and when the app opens (at most every 6 hours, only if this install has a thread). There is no polling and no background job, and the reel service isn't involved.

`onNewToken` today saves only for signed-in users. It should also remember the token locally so the next `readFeedback` can pass it on.

### Clean-up and deletion

- `cleanUpScenes` also deletes threads 90 days after `lastAt`, walking all pages (`pages.ts`).
- Delete this conversation calls `deleteFeedback`, then clears the phone's copy. A thread can't be tied to an account, so deleting an account can't reach it; the privacy page must say so.

### Admin website contract (`docs/feedback.md`, new)

- List `feedback` by `lastAt`, showing `kind`, `status`, `lastFrom`, `appVersion`, `sdk`, `model` and the messages.
- A reply is a new `messages` document with `from: "dev"`, `text` and `at`. The website does nothing else; the trigger sends the push.
- The website may set `status` (`new`, `read`, `done`).
- **`text` is untrusted.** Render it as plain text, never as HTML.
- Never show or export `secretHash` or `pushToken`, and never match `pushToken` against `users/{uid}.fcmToken`.

### GitHub link

The card always shows. Add `repoUrl` to `config/app` (`docs/remote-config.md`, `remote/AppConfig`). The built-in value is `https://github.com/Vishnuv2311/RealityCheck`. Accept only `https://github.com/...`; anything else keeps the built-in value. The server value is needed because the open-source plan (`.agent/open-source/plan.md`, decision D8) moves the code to a new repo.

Until the repo is public, the card opens a 404 while saying "DoomPet is free and open source". The owner accepts this (2026-11-07).

**Timing conflict to settle later:** on 2026-11-05 the owner chose to open-source only after both the Android and iPhone releases; on 2026-11-06 they said "at release". This work doesn't depend on which.

**Do not switch the current repo to public.** `key.jks`, `keystore.properties` and `app/google-services.json` are committed to it, so the signing key would be exposed to everyone, along with its whole history. The open-source plan (a new key and a purged new repo) has to happen first. Then set `repoUrl` to the new address.

## Other places this touches

- **Privacy page** (`hosting/doompet/privacy`): a Feedback section (what's sent, the push token, 90 days, how to delete, no link to an account) and a change to Notifications, which today says the token is saved with the account. The Play Data safety form must match. The owner does the form.
- **Statistics:** one new event, `feedback_sent`, no parameters. Screens `about` and `talk` through `screenName`. No text or ids. The privacy page's statistics section lists events, so it changes too.
- **Strings:** `res/values/strings_about.xml`.
- **Notification channel:** a new `replies` channel, "Replies from DoomPet". Not in the "Your pet" group, because it isn't about the pet.
- **`CLAUDE.md`:** a paragraph on this feature.

## How to check it

- **JVM:** the chat's state and store (sending, retry, not sent, unread count, dots shown once, kinds on the first message only, delete), and `repoUrl` validation.
- **Functions:** secret check, retry doesn't double, limits, wrong secret looks like no thread, no text in the push, token errors, clean-up, delete. Rules test: no client can read or write `feedback`.
- **On the Pixel** (the owner connects it when asked): every row and link, first send, a reply written by hand in Firestore arriving as a notification and a bubble, the notification tap, airplane mode showing not sent and Try again, notifications refused, delete, light and dark, animations off.

## Claude's calls, for the owner to check

The owner didn't decide these. Say if any is wrong.

1. **Kind chips stay** (asked, not answered). They sort the website's list, and they're optional.
2. **No screenshots in this version** (asked, not answered). A screenshot can show someone's reels, chats or name.
3. **Delete this conversation** was added, so someone with no account can still remove what they wrote.
4. **90 days** before deletion, and the limits (5 a day, 2000 characters, 500 new threads a day).
5. **The notification shows the start of the reply,** fetched by the phone, so no text passes through FCM.
6. **Share's wording,** the Settings subtitles and the line under the message box are Claude's drafts.
7. **No sentence about anonymity in the app,** which is how Claude read the owner's answer.

## Left to the builder

File and class layout, how the store is written, the exact share line, the cat's pose, and the order of the work.

## Still open

**"Write to us"** on a paused Our AI account opens the Play listing because the app has no support address. Claude suggested it could open Talk to DoomPet once this exists; the owner hasn't answered, so it stays as it is and is not part of this work.
