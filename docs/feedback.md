# Talk to DoomPet (feedback)

What the admin website reads and writes for the in-app chat. People write to the maker from Settings without an account; the maker answers from the website. The app calls `sendFeedback`, `readFeedback` and `deleteFeedback`; those functions never read the signed-in user.

Threads are in Firestore `feedback/{threadId}`, and messages in `feedback/{threadId}/messages/{messageId}`. No client rule matches them, so only the server and the website can read or write them, and the website does it through the `admin` function (`functions/src/admin*.ts`), with the rules unchanged.

| Field | Type | Meaning |
|---|---|---|
| `secretHash` | string | SHA-256 of the thread's secret. Never show or export it. |
| `kind` | string | `bug`, `idea` or `other`. Set by the first message. |
| `appVersion`, `sdk`, `model` | string, number, string | From the latest message. |
| `pushToken` | string or null | The phone's FCM token, so a reply can reach it. Never show, export or match it. |
| `createdAt`, `lastAt` | timestamp | When the thread began, and when its latest message was added. |
| `status` | string | `new` when the thread begins and again whenever the person writes; the website sets `read` or `done`. |
| `lastFrom` | string | `user` or `dev`, so the website can list what is waiting. |
| `dayKey`, `dayCount` | number | The server's own count of the day's messages from this thread. Do not write them. |

`feedback/{threadId}/messages/{messageId}`: `from` (`user` or `dev`), `text`, `at`.

`feedbackStats/{day}` (`count`) is the server's own tally of new threads for a day. Do not write it. `config/feedback.maxNewPerDay` (a whole number above 0, default 500) is the daily ceiling on new threads.

## What the website does

The website reaches all of this through the `admin` function (`threads`, `thread`, `reply`, `setThreadStatus`), never Firestore directly. The function returns only named fields: `canPush` (whether a reply will ring the phone) takes the place of the push token, and the secret hash and the day counters are never sent. A reply to a conversation the person deleted is refused ("This conversation was deleted."), and the same reply id sent twice stores one message.

- **List** `feedback` by `lastAt`, showing `kind`, `status`, `lastFrom`, `appVersion`, `sdk`, `model` and the messages.
- **Reply** by adding a `messages` document with `from: "dev"`, `text` and `at`. `at` is a Firestore Timestamp, set by the server (a server timestamp). The phone's `readFeedback` queries on `at`, so a number or a string would never be found. The website does nothing else: a Firestore trigger sees the new message, sets the thread's `lastAt` and `lastFrom: "dev"`, and sends the phone a push that carries only the thread id. The reply's text never goes through FCM.
- **Set `status`** (`new`, `read`, `done`) as it works through the list.

## Rules for the website

- **`text` is untrusted.** Render it as plain text, never as HTML.
- **Never show or export `secretHash` or `pushToken`, and never match `pushToken` against `users/{uid}.fcmToken`.** Nothing stored with a message names anyone, but the same token is on `users/{uid}` for anyone signed in. The system relies on nobody making that link, so the website must not.
- Do not write `dayKey`, `dayCount` or `feedbackStats`.
- Write only `status` on a thread and new `from: "dev"` messages. Do not edit or delete a user's message.

## Time limit

A thread with no new message for 90 days is deleted with its messages (daily clean-up). The person can also delete their conversation from the app. Answer soon: a reply to a thread that is gone has nowhere to go, and a thread deleted by its owner takes the whole conversation with it.

## Push errors

If the push fails permanently (the token is not registered, invalid or from another project), the server sets `pushToken` to null. The reply is still in the thread, and the phone reads it the next time the chat opens. A temporary error is retried.
