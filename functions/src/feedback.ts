// Talk to DoomPet: people write to the maker without an account. The phone makes a random thread id and secret; only
// the secret's hash is kept, so only that phone can read the replies. These functions never look at who is signed in,
// and nothing here logs a message's text, a secret or a push token. No client rule matches `feedback`, so only the
// server and the admin website see it. See docs/feedback.md.

import { createHash, timingSafeEqual } from "node:crypto";
import { FieldValue, Firestore, Timestamp } from "firebase-admin/firestore";
import { HttpsError } from "firebase-functions/v2/https";
import { MAX_TEXT } from "./adminTypes";
import { eachPage } from "./pages";
import { isPermanentPushError } from "./pushErrors";

export type FeedbackDeps = { db: Firestore; now(): number };

export const KEEP_FEEDBACK_MS = 90 * 24 * 60 * 60_000;
// One definition for the phone's messages and the website's replies (adminTypes.ts, which the site reads)
export { MAX_TEXT };
export const MAX_PER_DAY = 5;
export const DEFAULT_MAX_NEW_PER_DAY = 500;
const DAY_MS = 86_400_000;
const ID = /^[0-9a-f]{32}$/;

const sha256 = (s: string) => createHash("sha256").update(s).digest("hex");
const bad = () => new HttpsError("invalid-argument", "Bad request");
const whole = (v: unknown): v is number => typeof v === "number" && Number.isInteger(v);
const idOf = (v: unknown): string => {
  if (typeof v !== "string" || !ID.test(v)) throw bad();
  return v;
};
// A token longer than this is no FCM token
const tokenOf = (v: unknown): string | null => (typeof v === "string" && v.length > 0 && v.length < 4096 ? v : null);

function secretMatches(stored: unknown, secret: string): boolean {
  if (typeof stored !== "string") return false;
  const a = Buffer.from(stored);
  const b = Buffer.from(sha256(secret));
  return a.length === b.length && timingSafeEqual(a, b);
}

// The first message makes the thread (and counts toward the day's ceiling on new threads); later ones must carry its
// secret. A message id that is already stored is a retry: it answers from what's stored and spends nothing. Each
// thread may send MAX_PER_DAY a day.
export async function sendMessage(deps: FeedbackDeps, data: unknown): Promise<{ sent: true; at: number }> {
  const d = (data ?? {}) as Record<string, unknown>;
  const threadId = idOf(d.threadId);
  const secret = idOf(d.secret);
  const messageId = idOf(d.messageId);
  if (typeof d.text !== "string") throw bad();
  const text = d.text.trim();
  if (text.length < 1 || text.length > MAX_TEXT) throw bad();
  if (typeof d.appVersion !== "string" || typeof d.model !== "string" || !whole(d.sdk)) throw bad();
  const appVersion = d.appVersion.slice(0, 32);
  const model = d.model.slice(0, 100);
  const sdk = d.sdk;
  const pushToken = tokenOf(d.pushToken);
  const kind = d.kind === "bug" || d.kind === "idea" ? d.kind : "other";

  const { db } = deps;
  const now = deps.now();
  const dayKey = Math.floor(now / DAY_MS);
  const at = Timestamp.fromMillis(now);
  const thread = db.collection("feedback").doc(threadId);
  const message = thread.collection("messages").doc(messageId);
  const stats = db.collection("feedbackStats").doc(String(dayKey));

  return db.runTransaction(async (tx) => {
    const [t, m] = await Promise.all([tx.get(thread), tx.get(message)]);
    if (t.exists) {
      if (!secretMatches(t.get("secretHash"), secret)) throw new HttpsError("permission-denied", "Not allowed");
      if (m.exists) return { sent: true as const, at: (m.get("at") as Timestamp).toMillis() };
      const today = t.get("dayKey") === dayKey ? Number(t.get("dayCount") ?? 0) : 0;
      if (today >= MAX_PER_DAY) throw new HttpsError("resource-exhausted", "Too many messages today");
      tx.update(thread, {
        lastAt: at, lastFrom: "user", status: "new", appVersion, sdk, model, dayKey, dayCount: today + 1,
        ...(pushToken ? { pushToken } : {}),
      });
    } else {
      const [config, day] = await Promise.all([tx.get(db.collection("config").doc("feedback")), tx.get(stats)]);
      const ceiling = config.get("maxNewPerDay");
      const max = whole(ceiling) && ceiling > 0 ? ceiling : DEFAULT_MAX_NEW_PER_DAY;
      if (Number(day.get("count") ?? 0) >= max) throw new HttpsError("resource-exhausted", "Too many new conversations today");
      tx.set(stats, { count: FieldValue.increment(1) }, { merge: true });
      tx.set(thread, {
        secretHash: sha256(secret), kind, appVersion, sdk, model, pushToken, createdAt: at, lastAt: at,
        status: "new", lastFrom: "user", dayKey, dayCount: 1,
      });
    }
    tx.set(message, { from: "user", text, at });
    return { sent: true as const, at: now };
  });
}

// Only the maker's replies, from `after` (epoch millis, inclusive so two in one millisecond aren't missed) on. A wrong
// secret, a thread that doesn't exist and one that has no replies all answer the same. A new push token replaces the
// old one, but only for the right secret.
export async function readReplies(deps: FeedbackDeps, data: unknown): Promise<{ replies: { id: string; text: string; at: number }[] }> {
  const d = (data ?? {}) as Record<string, unknown>;
  const threadId = idOf(d.threadId);
  const secret = idOf(d.secret);
  if (d.after !== undefined && d.after !== null && (typeof d.after !== "number" || !Number.isFinite(d.after))) throw bad();
  const after = typeof d.after === "number" ? d.after : 0;
  const pushToken = tokenOf(d.pushToken);
  const thread = deps.db.collection("feedback").doc(threadId);
  const t = await thread.get();
  if (!t.exists || !secretMatches(t.get("secretHash"), secret)) return { replies: [] };
  if (pushToken && pushToken !== t.get("pushToken")) await thread.update({ pushToken });
  const found = await thread.collection("messages").where("at", ">=", Timestamp.fromMillis(after)).orderBy("at").get();
  return {
    replies: found.docs
      .filter((m) => m.get("from") === "dev")
      .map((m) => ({ id: m.id, text: String(m.get("text") ?? ""), at: (m.get("at") as Timestamp).toMillis() })),
  };
}

// The thread and its messages. A wrong secret changes nothing and gets the same answer.
export async function deleteThread(deps: FeedbackDeps, data: unknown): Promise<{ deleted: true }> {
  const d = (data ?? {}) as Record<string, unknown>;
  const threadId = idOf(d.threadId);
  const secret = idOf(d.secret);
  const thread = deps.db.collection("feedback").doc(threadId);
  const t = await thread.get();
  if (t.exists && secretMatches(t.get("secretHash"), secret)) await deps.db.recursiveDelete(thread);
  return { deleted: true };
}

// Daily. Threads quiet for 90 days go with their messages. Returns how many went.
export async function cleanUpFeedback(deps: FeedbackDeps): Promise<number> {
  let removed = 0;
  await eachPage(deps.db.collection("feedback").where("lastAt", "<=", Timestamp.fromMillis(deps.now() - KEEP_FEEDBACK_MS)), async (docs) => {
    for (const doc of docs) await deps.db.recursiveDelete(doc.ref);
    removed += docs.length;
  });
  return removed;
}

// A message was added by the admin website (or the phone: those push nothing). A reply moves the thread's lastAt and
// lastFrom, then pushes only the thread id; the text never goes through FCM. A permanent push error drops the token, and a
// temporary one throws so the trigger retries.
export async function replyArrived(
  deps: FeedbackDeps & { push(token: string, threadId: string): Promise<void>; dropToken(threadId: string): Promise<void> },
  threadId: string,
  message: { from?: unknown; at?: unknown },
): Promise<void> {
  if (message.from !== "dev") return;
  const ref = deps.db.collection("feedback").doc(threadId);
  const t = await ref.get();
  if (!t.exists) return;
  await ref.update({ lastFrom: "dev", lastAt: message.at instanceof Timestamp ? message.at : Timestamp.fromMillis(deps.now()) });
  const token = tokenOf(t.get("pushToken"));
  if (!token) return;
  try {
    await deps.push(token, threadId);
  } catch (e) {
    if (!isPermanentPushError(e)) throw e;
    await deps.dropToken(threadId);
  }
}
