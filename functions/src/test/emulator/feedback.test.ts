import assert from "node:assert/strict";
import { createHash, randomBytes } from "node:crypto";
import { test } from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import {
  cleanUpFeedback, DEFAULT_MAX_NEW_PER_DAY, deleteThread, KEEP_FEEDBACK_MS, MAX_PER_DAY, readReplies, replyArrived, sendMessage,
} from "../../feedback";
import { db } from "./fakes";

const NOW = 1_800_000_000_000;
const deps = { db, now: () => NOW };
const hex = () => randomBytes(16).toString("hex");
const code = (c: string) => (e: { code?: string }) => e.code === c;

function thread() {
  return { threadId: hex(), secret: hex() };
}
const message = (t: { threadId: string; secret: string }, over: Record<string, unknown> = {}) => ({
  ...t, messageId: hex(), text: "hello", kind: "bug", pushToken: "t", appVersion: "1.0", sdk: 35, model: "Pixel 8", ...over,
});
const messages = (id: string) => db.collection("feedback").doc(id).collection("messages").get();

test("the first message makes a thread; the secret is stored only as its hash", async () => {
  const t = thread();
  const m = message(t);
  assert.deepEqual(await sendMessage(deps, m), { sent: true, at: NOW });
  const saved = (await db.collection("feedback").doc(t.threadId).get()).data()!;
  assert.equal(saved.secretHash, createHash("sha256").update(t.secret).digest("hex"));
  assert.equal("secret" in saved, false);
  assert.equal(saved.kind, "bug");
  assert.equal(saved.status, "new");
  assert.equal(saved.lastFrom, "user");
  assert.equal(saved.pushToken, "t");
  assert.equal(saved.sdk, 35);
  const stored = (await db.collection("feedback").doc(t.threadId).collection("messages").doc(m.messageId).get()).data()!;
  assert.equal(stored.from, "user");
  assert.equal(stored.text, "hello");
});

test("a retry of the same messageId stores one message and uses one of the day's five", async () => {
  const t = thread();
  const m1 = message(t);
  await sendMessage(deps, m1);
  assert.deepEqual(await sendMessage({ db, now: () => NOW + 1000 }, m1), { sent: true, at: NOW });
  for (let i = 0; i < MAX_PER_DAY - 1; i++) await sendMessage(deps, message(t));
  await assert.rejects(sendMessage(deps, message(t)), code("resource-exhausted"));
  assert.equal((await messages(t.threadId)).size, MAX_PER_DAY);
});

test("the day's five start again the next day", async () => {
  const t = thread();
  for (let i = 0; i < MAX_PER_DAY; i++) await sendMessage(deps, message(t));
  await sendMessage({ db, now: () => NOW + 86_400_000 }, message(t));
  assert.equal((await messages(t.threadId)).size, MAX_PER_DAY + 1);
});

test("the wrong secret can't add to a thread", async () => {
  const t = thread();
  await sendMessage(deps, message(t));
  await assert.rejects(sendMessage(deps, message({ threadId: t.threadId, secret: hex() })), code("permission-denied"));
  assert.equal((await messages(t.threadId)).size, 1);
});

test("text is 1 to 2000 characters after trimming", async () => {
  const t = thread();
  for (const text of ["   ", "x".repeat(2001), "", 4, null]) {
    await assert.rejects(sendMessage(deps, message(t, { text })), code("invalid-argument"));
  }
  assert.equal((await db.collection("feedback").doc(t.threadId).get()).exists, false);
  await sendMessage(deps, message(t, { text: "x".repeat(2000) }));
  const m = message(t, { text: "  hi  " });
  await sendMessage(deps, m);
  assert.equal((await db.collection("feedback").doc(t.threadId).collection("messages").doc(m.messageId).get()).get("text"), "hi");
});

test("ids, device fields and the push token are checked or capped", async () => {
  const t = thread();
  const cases: Record<string, unknown>[] = [
    { threadId: "../x" }, { secret: "ABC" }, { messageId: hex() + "0" }, { sdk: 35.5 }, { sdk: "35" }, { appVersion: 1 }, { model: null },
  ];
  for (const over of cases) await assert.rejects(sendMessage(deps, message(t, over)), code("invalid-argument"));
  await assert.rejects(sendMessage(deps, null), code("invalid-argument"));
  await sendMessage(deps, message(t, { appVersion: "v".repeat(40), model: "m".repeat(150), kind: "rant", pushToken: "p".repeat(4096) }));
  const saved = (await db.collection("feedback").doc(t.threadId).get()).data()!;
  assert.equal(saved.appVersion.length, 32);
  assert.equal(saved.model.length, 100);
  assert.equal(saved.kind, "other");
  assert.equal(saved.pushToken, null);
  // Kind is set when the thread is made, and a later message doesn't change it
  await sendMessage(deps, message(t, { kind: "idea", pushToken: 5 }));
  const after = (await db.collection("feedback").doc(t.threadId).get()).data()!;
  assert.equal(after.kind, "other");
  assert.equal(after.pushToken, null);
});

test("the new-thread ceiling comes from config/feedback and a bad value takes the default", async () => {
  const day = Math.floor(NOW / 86_400_000);
  const reset = async (config: Record<string, unknown> | null) => {
    await db.collection("feedbackStats").doc(String(day)).delete();
    if (config) await db.collection("config").doc("feedback").set(config);
    else await db.collection("config").doc("feedback").delete();
  };
  try {
    await reset({ maxNewPerDay: 1 });
    const first = thread();
    await sendMessage(deps, message(first));
    await assert.rejects(sendMessage(deps, message(thread())), code("resource-exhausted"));
    await sendMessage(deps, message(first));

    await reset({ maxNewPerDay: "lots" });
    await db.collection("feedbackStats").doc(String(day)).set({ count: DEFAULT_MAX_NEW_PER_DAY - 1 });
    await sendMessage(deps, message(thread()));
    await assert.rejects(sendMessage(deps, message(thread())), code("resource-exhausted"));
  } finally {
    await reset(null);
  }
});

async function seedThread(t: { threadId: string; secret: string }) {
  await sendMessage(deps, message(t));
  const ref = db.collection("feedback").doc(t.threadId).collection("messages");
  await ref.doc("a").set({ from: "dev", text: "first", at: Timestamp.fromMillis(10) });
  await ref.doc("b").set({ from: "user", text: "mine", at: Timestamp.fromMillis(15) });
  await ref.doc("c").set({ from: "dev", text: "second", at: Timestamp.fromMillis(20) });
}

test("readFeedback returns only replies from `after` on, in order, and the same empty answer for a wrong secret or no thread", async () => {
  const t = thread();
  await seedThread(t);
  assert.deepEqual(await readReplies(deps, { ...t }), {
    replies: [{ id: "a", text: "first", at: 10 }, { id: "c", text: "second", at: 20 }],
  });
  assert.deepEqual(await readReplies(deps, { ...t, after: 20 }), { replies: [{ id: "c", text: "second", at: 20 }] });
  assert.deepEqual(await readReplies(deps, { ...t, after: 21 }), { replies: [] });
  assert.deepEqual(await readReplies(deps, { threadId: t.threadId, secret: hex() }), { replies: [] });
  assert.deepEqual(await readReplies(deps, thread()), { replies: [] });
  await assert.rejects(readReplies(deps, { ...t, after: "x" }), code("invalid-argument"));
  await assert.rejects(readReplies(deps, { threadId: "x", secret: t.secret }), code("invalid-argument"));
});

test("readFeedback replaces the push token when given one, only for the right secret", async () => {
  const t = thread();
  await sendMessage(deps, message(t));
  const token = async () => (await db.collection("feedback").doc(t.threadId).get()).get("pushToken");
  await readReplies(deps, { threadId: t.threadId, secret: hex(), pushToken: "stolen" });
  assert.equal(await token(), "t");
  await readReplies(deps, { ...t, pushToken: "new" });
  assert.equal(await token(), "new");
  await readReplies(deps, { ...t, pushToken: 7 });
  assert.equal(await token(), "new");
});

test("deleteFeedback removes the thread and messages; a wrong secret changes nothing and gets the same answer", async () => {
  const t = thread();
  await seedThread(t);
  assert.deepEqual(await deleteThread(deps, { threadId: t.threadId, secret: hex() }), { deleted: true });
  assert.equal((await db.collection("feedback").doc(t.threadId).get()).exists, true);
  assert.equal((await messages(t.threadId)).size, 4);
  assert.deepEqual(await deleteThread(deps, t), { deleted: true });
  assert.equal((await db.collection("feedback").doc(t.threadId).get()).exists, false);
  assert.equal((await messages(t.threadId)).size, 0);
  assert.deepEqual(await deleteThread(deps, t), { deleted: true });
});

test("a thread cleaned up after 90 days can start again with the same ids", async () => {
  const t = thread();
  const young = thread();
  await sendMessage({ db, now: () => NOW - KEEP_FEEDBACK_MS + 1 }, message(young));
  await sendMessage({ db, now: () => NOW - KEEP_FEEDBACK_MS }, message(t));
  assert.ok((await cleanUpFeedback(deps)) >= 1);
  assert.equal((await db.collection("feedback").doc(t.threadId).get()).exists, false);
  assert.equal((await messages(t.threadId)).size, 0);
  assert.equal((await db.collection("feedback").doc(young.threadId).get()).exists, true);
  await sendMessage(deps, message(t));
  assert.equal((await messages(t.threadId)).size, 1);
});

function replyDeps(push: (token: string, threadId: string) => Promise<void>) {
  const pushed: [string, string][] = [];
  return {
    pushed,
    deps: {
      db, now: () => NOW,
      push: async (token: string, id: string) => { pushed.push([token, id]); await push(token, id); },
      dropToken: async (id: string) => { await db.collection("feedback").doc(id).update({ pushToken: null }); },
    },
  };
}
const threadDoc = async (id: string) => (await db.collection("feedback").doc(id).get()).data()!;

test("a reply updates the thread and pushes only the thread id", async () => {
  const t = thread();
  await sendMessage(deps, message(t));
  const r = replyDeps(async () => {});
  await replyArrived(r.deps, t.threadId, { from: "dev", at: Timestamp.fromMillis(NOW + 5000) });
  const saved = await threadDoc(t.threadId);
  assert.equal(saved.lastFrom, "dev");
  assert.equal((saved.lastAt as Timestamp).toMillis(), NOW + 5000);
  assert.deepEqual(r.pushed, [["t", t.threadId]]);
});

test("the phone's own messages push nothing", async () => {
  const t = thread();
  await sendMessage(deps, message(t));
  const r = replyDeps(async () => {});
  await replyArrived(r.deps, t.threadId, { from: "user", at: Timestamp.fromMillis(NOW + 5000) });
  assert.equal(r.pushed.length, 0);
  const saved = await threadDoc(t.threadId);
  assert.equal(saved.lastFrom, "user");
  assert.equal((saved.lastAt as Timestamp).toMillis(), NOW);
});

test("no token, no push, and no failure", async () => {
  const t = thread();
  await sendMessage(deps, message(t, { pushToken: null }));
  const r = replyDeps(async () => {});
  await replyArrived(r.deps, t.threadId, { from: "dev", at: Timestamp.fromMillis(NOW + 5000) });
  assert.equal(r.pushed.length, 0);
  assert.equal((await threadDoc(t.threadId)).lastFrom, "dev");
  // A thread that was already deleted is no failure either
  await replyArrived(r.deps, hex(), { from: "dev", at: Timestamp.fromMillis(NOW) });
  assert.equal(r.pushed.length, 0);
});

test("a permanent push error drops the token; a temporary one rethrows and keeps it", async () => {
  const t = thread();
  await sendMessage(deps, message(t));
  const temp = replyDeps(async () => { throw { code: "messaging/server-unavailable" }; });
  await assert.rejects(replyArrived(temp.deps, t.threadId, { from: "dev", at: Timestamp.fromMillis(NOW + 1) }));
  assert.equal((await threadDoc(t.threadId)).pushToken, "t");
  const perm = replyDeps(async () => { throw { code: "messaging/registration-token-not-registered" }; });
  await replyArrived(perm.deps, t.threadId, { from: "dev", at: Timestamp.fromMillis(NOW + 2) });
  assert.equal((await threadDoc(t.threadId)).pushToken, null);
});

test("a new message from the person makes a done thread new again", async () => {
  const t = thread();
  await sendMessage(deps, message(t));
  await db.collection("feedback").doc(t.threadId).update({ status: "done" });
  await sendMessage(deps, message(t));
  assert.equal((await db.doc(`feedback/${t.threadId}`).get()).get("status"), "new");
});
