import assert from "node:assert/strict";
import { spawnSync } from "node:child_process";
import { resolve } from "node:path";
import { test } from "node:test";
import OpenAI from "openai";
import sharp from "sharp";
import { openaiServices } from "../openaiDeps";
import { isModerationBlock, retryAfterMs } from "../sceneJobs";
import { PLAN_SCHEMA } from "../scenePlan";

const settings = { planModel: "plan-model", imageModel: "image-model", imageQuality: "medium" as const };

test("moderation_blocked is a refusal; other errors aren't", () => {
  assert.equal(isModerationBlock({ code: "moderation_blocked" }), true);
  assert.equal(isModerationBlock({ code: "rate_limit_exceeded" }), false);
  assert.equal(isModerationBlock(new Error("x")), false);
  assert.equal(isModerationBlock(undefined), false);
});

test("a 429's Retry-After is read in seconds; none gives a short wait; anything else gives null", () => {
  assert.equal(retryAfterMs({ status: 429, headers: new Headers({ "retry-after": "7" }) }), 7000);
  const wait = retryAfterMs({ status: 429 })!;
  assert.ok(wait >= 8000 && wait <= 16000);
  assert.equal(retryAfterMs({ status: 500 }), null);
  assert.equal(retryAfterMs({ status: 429, code: "insufficient_quota" }), null);
  assert.equal(retryAfterMs(new Error("x")), null);
});

test("the plan uses the plan model with strict structured output", async () => {
  let sent: Record<string, any> = {};
  const client = { responses: { create: async (req: Record<string, any>) => ((sent = req), { output_text: '{"name":"x"}' }) } };
  const answer = await openaiServices(client as unknown as OpenAI, settings).plan("RULES", "INPUT");
  assert.deepEqual(answer, { name: "x" });
  assert.equal(sent.model, "plan-model");
  assert.equal(sent.instructions, "RULES");
  assert.equal(sent.input, "INPUT");
  assert.equal(sent.text.format.type, "json_schema");
  assert.equal(sent.text.format.strict, true);
  assert.equal(sent.text.format.schema, PLAN_SCHEMA);
});

test("a plan call has a time limit, so three tries can't outlast a run", async () => {
  let options: { timeout?: number } = {};
  const client = { responses: { create: async (_req: unknown, opts: { timeout?: number }) => ((options = opts), { output_text: "{}" }) } };
  await openaiServices(client as unknown as OpenAI, settings).plan("R", "I");
  assert.equal(options.timeout, 5 * 60_000);
});

test("a picture with sources is an edit of all of them, as a transparent PNG", async () => {
  const png = await sharp({ create: { width: 8, height: 8, channels: 4, background: "#fff" } }).png().toBuffer();
  let sent: Record<string, any> = {};
  const client = { images: { edit: async (req: Record<string, any>) => ((sent = req), { data: [{ b64_json: png.toString("base64") }] }) } };
  const made = await openaiServices(client as unknown as OpenAI, settings).image({ prompt: "P", sources: [png, png], uid: "u1" });
  assert.deepEqual(made, png);
  assert.equal(sent.model, "image-model");
  assert.equal(sent.prompt, "P");
  assert.equal(sent.background, "transparent");
  assert.equal(sent.output_format, "png");
  assert.equal(sent.size, "1024x1024");
  assert.equal(sent.quality, "medium");
  assert.equal(sent.image.length, 2);
  assert.equal(sent.image[0].type, "image/png");
  assert.match(sent.safety_identifier, /^[0-9a-f]{64}$/);
  assert.ok(!sent.safety_identifier.includes("u1"));
});

test("a picture with no source is made from words", async () => {
  let sent: Record<string, any> = {};
  const client = { images: { generate: async (req: Record<string, any>) => ((sent = req), { data: [{ b64_json: "AAAA" }] }) } };
  await openaiServices(client as unknown as OpenAI, settings).image({ prompt: "P", sources: [], uid: "u1" });
  assert.equal(sent.n, 1);
  assert.equal(sent.background, "transparent");
});

test("an answer with no picture is an error", async () => {
  const client = { images: { generate: async () => ({ data: [] }) } };
  await assert.rejects(openaiServices(client as unknown as OpenAI, settings).image({ prompt: "P", sources: [], uid: "u1" }));
});

test("screening sends words or one picture, and says if flagged", async () => {
  const sent: Record<string, any>[] = [];
  let flagged = false;
  const client = { moderations: { create: async (req: Record<string, any>) => (sent.push(req), { results: [{ flagged, categories: {}, category_scores: {} }] }) } };
  const png = await sharp({ create: { width: 8, height: 8, channels: 4, background: "#fff" } }).png().toBuffer();
  const services = openaiServices(client as unknown as OpenAI, settings);
  assert.equal(await services.flagged({ text: "words" }), false);
  flagged = true;
  assert.equal(await services.flagged({ image: png }), true);
  assert.equal(sent[0].model, "omni-moderation-latest");
  assert.deepEqual(sent[0].input, [{ type: "text", text: "words" }]);
  assert.match(sent[1].input[0].image_url.url, /^data:image\/png;base64,/);
});

const screen = async (categories: Record<string, boolean>, category_scores: Record<string, number>) => {
  const client = { moderations: { create: async () => ({ results: [{ flagged: Object.values(categories).some(Boolean), categories, category_scores }] }) } };
  return openaiServices(client as unknown as OpenAI, settings).flagged({ text: "words" });
};

test("cartoon violence passes: being hit is what a scene is", async () => {
  assert.equal(await screen({ violence: true, sexual: false }, { violence: 0.7, sexual: 0 }), false);
  assert.equal(await screen({ "violence/graphic": true }, { "violence/graphic": 0.89 }), false);
});

test("extreme violence alone is refused without a strike", async () => {
  assert.equal(await screen({ violence: true }, { violence: 0.9 }), "violence");
  assert.equal(await screen({ violence: true, "violence/graphic": true }, { violence: 0.2, "violence/graphic": 0.95 }), "violence");
});

test("flagged violence with no score is refused, since nothing says it's mild", async () => {
  assert.equal(await screen({ violence: true }, {}), "violence");
});

test("anything else flagged is still refused, with or beside violence", async () => {
  for (const category of ["sexual", "sexual/minors", "hate", "hate/threatening", "harassment", "harassment/threatening", "self-harm", "self-harm/intent", "self-harm/instructions", "illicit", "illicit/violent"]) {
    assert.equal(await screen({ [category]: true }, { [category]: 0.5 }), true, category);
    assert.equal(await screen({ violence: true, [category]: true }, { violence: 0.5, [category]: 0.5 }), true, category);
  }
});

// Every function loads index.js. A native module that fails on the runtime mustn't take today's paid flow with it.
test("loading the functions doesn't load sharp", () => {
  const script = `require("./lib/index.js"); console.log(Object.keys(require.cache).some((f) => f.includes("/node_modules/sharp/")));`;
  const run = spawnSync(process.execPath, ["-e", script], {
    cwd: resolve(__dirname, "../.."),
    env: { ...process.env, GCLOUD_PROJECT: "demo-doompet", FIREBASE_CONFIG: '{"projectId":"demo-doompet","storageBucket":"demo-doompet.appspot.com"}' },
    encoding: "utf8",
  });
  assert.equal(run.status, 0, run.stderr);
  assert.equal(run.stdout.trim().split("\n").pop(), "false");
});
