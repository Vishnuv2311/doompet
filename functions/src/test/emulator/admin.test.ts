import assert from "node:assert/strict";
import { test } from "node:test";
import { AdminDeps, OPS, Op, runAdmin } from "../../admin";
import { bucket, db } from "./fakes";

const deps: AdminDeps = { db, bucket, now: () => 1_800_000_000_000 };
const boss = { uid: "boss", token: { admin: true } };
const fake: Record<string, Op> = {
  read: { write: false, run: async () => ({ n: 1 }) },
  save: { write: true, run: async (_d, i, ctx) => { ctx.target(String(i.id)); ctx.note({ before: 1 }); return { ok: true }; } },
  // Takes no id, so whatever the input carries isn't its target
  config: { write: true, run: async () => ({ ok: true }) },
};

test("a signed-out or plain account is refused before any operation runs", async () => {
  for (const auth of [undefined, { uid: "u", token: {} }])
    await assert.rejects(runAdmin(deps, auth, { op: "read" }, fake), { code: "permission-denied" });
});

test("an unknown operation is refused", () => assert.rejects(runAdmin(deps, boss, { op: "nope" }, fake), { code: "invalid-argument" }));

test("a write leaves one log entry and a read leaves none", async () => {
  await runAdmin(deps, boss, { op: "read" }, fake);
  await runAdmin(deps, boss, { op: "save", id: "x1" }, fake);
  const log = await db.collection("adminLog").get();
  assert.equal(log.size, 1);
  assert.deepEqual({ ...log.docs[0].data(), at: 0 }, { at: 0, by: "boss", op: "save", target: "x1", before: 1 });
});

// BUG-50: the entry named input.id ?? input.jobId, whatever the operation had checked or written
test("the log names only the target the operation checked", async () => {
  await runAdmin(deps, boss, { op: "config", id: { not: "an id" }, jobId: "someone-else" }, fake);
  const log = (await db.collection("adminLog").get()).docs.map((d) => d.data()).filter((l) => l.op === "config");
  assert.equal(log.length, 1);
  assert.equal(log[0].target, null);
});

test("a failed write logs nothing", async () => {
  const before = (await db.collection("adminLog").get()).size;
  const bad: Record<string, Op> = { boom: { write: true, run: async () => { throw new Error("no"); } } };
  await assert.rejects(runAdmin(deps, boss, { op: "boom" }, bad));
  assert.equal((await db.collection("adminLog").get()).size, before);
});

test("every real operation refuses a plain account", async () => {
  assert.ok(Object.keys(OPS).length > 0);
  for (const op of Object.keys(OPS)) await assert.rejects(runAdmin(deps, { uid: "u", token: {} }, { op }), { code: "permission-denied" });
});
