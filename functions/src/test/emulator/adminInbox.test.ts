import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";
import { beforeEach, test } from "node:test";
import { Timestamp } from "firebase-admin/firestore";
import { AdminDeps, runAdmin } from "../../admin";
import { bucket, db } from "./fakes";

const deps: AdminDeps = { db, bucket, now: () => 1_800_000_000_000 };
const boss = { uid: "boss", token: { admin: true } };
const run = (data: Record<string, unknown>) => runAdmin(deps, boss, data) as Promise<any>;
const replyId = "3f2b8c1e-5d4a-4b7e-9c1d-2a6e8f0b1c3d";
const seeded = { secretHash: "SECRET-HASH-VALUE", pushToken: "PUSH-TOKEN-VALUE", dayKey: 5, dayCount: 2, kind: "bug", status: "new", lastFrom: "user", appVersion: "2.0", sdk: 36, model: "Pixel 8", createdAt: Timestamp.fromMillis(1000), lastAt: Timestamp.fromMillis(2000) };

beforeEach(async () => {
  for (const doc of (await db.collection("feedback").get()).docs) await db.recursiveDelete(doc.ref);
  for (const c of ["adminLog"]) await Promise.all((await db.collection(c).get()).docs.map((d) => d.ref.delete()));
  await db.doc("feedback/t1").set(seeded);
  await db.doc("feedback/t1/messages/m1").set({ from: "user", text: "first", at: Timestamp.fromMillis(1000) });
  await db.doc("feedback/t1/messages/m2").set({ from: "user", text: "second", at: Timestamp.fromMillis(2000) });
});

test("a reply is one dev message with a server timestamp", async () => {
  await run({ op: "reply", id: "t1", replyId, text: "  Thanks  " });
  const m = (await db.doc(`feedback/t1/messages/${replyId}`).get()).data()!;
  assert.deepEqual([m.from, m.text, m.at instanceof Timestamp], ["dev", "Thanks", true]);
  assert.deepEqual((await db.doc("feedback/t1").get()).data(), seeded);
});

test("sending the same reply twice leaves one message", async () => {
  await run({ op: "reply", id: "t1", replyId, text: "Thanks" });
  await run({ op: "reply", id: "t1", replyId, text: "Thanks" });
  const dev = await db.collection("feedback/t1/messages").where("from", "==", "dev").get();
  assert.equal(dev.size, 1);
});

test("a reply to a deleted conversation is refused and leaves nothing", async () => {
  await assert.rejects(run({ op: "reply", id: "gone", replyId, text: "Hi" }), { code: "not-found", message: "This conversation was deleted." });
  assert.equal((await db.collection("feedback/gone/messages").get()).size, 0);
  assert.equal((await db.doc("feedback/gone").get()).exists, false);
});

test("an empty reply and one over 2000 characters are refused", async () => {
  await assert.rejects(run({ op: "reply", id: "t1", replyId, text: "   " }), { code: "invalid-argument" });
  await assert.rejects(run({ op: "reply", id: "t1", replyId, text: "x".repeat(2001) }), { code: "invalid-argument" });
  await assert.rejects(run({ op: "reply", id: "t1", replyId: "nope", text: "Hi" }), { code: "invalid-argument" });
  await run({ op: "reply", id: "t1", replyId, text: "x".repeat(2000) });
  assert.equal((await db.collection("feedback/t1/messages").get()).size, 3);
});

test("the status is the only thread field the site writes", async () => {
  await run({ op: "setThreadStatus", id: "t1", status: "done" });
  assert.deepEqual((await db.doc("feedback/t1").get()).data(), { ...seeded, status: "done" });
  await assert.rejects(run({ op: "setThreadStatus", id: "t1", status: "archived" }), { code: "invalid-argument" });
  await assert.rejects(run({ op: "setThreadStatus", id: "gone", status: "read" }), { code: "not-found" });
  assert.equal((await db.doc("feedback/gone").get()).exists, false);
});

test("threads come newest first and thread returns messages oldest first", async () => {
  await db.doc("feedback/t2").set({ ...seeded, lastAt: Timestamp.fromMillis(3000) });
  const { items } = await run({ op: "threads" });
  assert.deepEqual(items.map((t: any) => t.id), ["t2", "t1"]);
  const older = await run({ op: "threads", before: 3000 });
  assert.deepEqual(older.items.map((t: any) => t.id), ["t1"]);
  const { thread, messages } = await run({ op: "thread", id: "t1" });
  assert.equal(thread.id, "t1");
  assert.deepEqual(messages.map((m: any) => [m.id, m.from, m.text, m.at]), [["m1", "user", "first", 1000], ["m2", "user", "second", 2000]]);
  await assert.rejects(run({ op: "thread", id: "gone" }), { code: "not-found" });
});

test("nothing the site returns holds a secret or a token", async () => {
  const out = JSON.stringify([await run({ op: "threads" }), await run({ op: "thread", id: "t1" })]);
  assert.equal(out.includes("SECRET-HASH-VALUE"), false);
  assert.equal(out.includes("PUSH-TOKEN-VALUE"), false);
  assert.equal(out.includes("dayKey"), false);
});

test("the log of a reply has no text", async () => {
  await run({ op: "reply", id: "t1", replyId, text: "private words" });
  const log = (await db.collection("adminLog").get()).docs.map((d) => d.data()).filter((l) => l.op === "reply");
  assert.equal(log.length, 1);
  assert.deepEqual(Object.keys(log[0]).sort(), ["at", "by", "op", "target"]);
  assert.equal(log[0].target, "t1");
});
