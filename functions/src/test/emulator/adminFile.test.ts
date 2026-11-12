import assert from "node:assert/strict";
import { test } from "node:test";
import { serveFile } from "../../adminFile";
import { bucket } from "./fakes";

const path = "market/abc-1/r2/s3.webp";
const verify = async (t: string) => {
  if (t === "boss") return { uid: "boss", admin: true };
  if (t === "plain") return { uid: "u" };
  throw new Error("bad");
};
const deps = { bucket, verify };
const read = async (stream: NodeJS.ReadableStream) => {
  const parts: Buffer[] = [];
  for await (const c of stream) parts.push(Buffer.from(c as Buffer));
  return Buffer.concat(parts);
};

test("no token is 401, a plain account 403, a path outside the list 400, a missing file 404", async () => {
  assert.equal((await serveFile(deps, undefined, path)).status, 401);
  assert.equal((await serveFile(deps, "Bearer nope", path)).status, 401);
  assert.equal((await serveFile(deps, "Bearer plain", path)).status, 403);
  assert.equal((await serveFile(deps, "Bearer boss", "sceneData/u1/x/plan.json")).status, 400);
  assert.equal((await serveFile(deps, "Bearer boss", undefined)).status, 400);
  assert.equal((await serveFile(deps, "Bearer boss", "market/never/r1.doompet")).status, 404);
});

test("an admin gets the file's bytes with its type", async () => {
  await bucket.file(path).save(Buffer.from([1, 2, 3, 4, 5]));
  const a = await serveFile(deps, "Bearer boss", path);
  assert.equal(a.status, 200);
  if (a.status !== 200) return;
  assert.equal(a.type, "image/webp");
  assert.deepEqual([...(await read(a.stream))], [1, 2, 3, 4, 5]);
  await bucket.file("market/abc-1/r2.doompet").save(Buffer.from([9]));
  const p = await serveFile(deps, "Bearer boss", "market/abc-1/r2.doompet");
  assert.equal(p.status === 200 && p.type, "application/zip");
  if (p.status === 200) await read(p.stream);
});
