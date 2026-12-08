// Our AI frame scenes: a paid job turns a description and/or photo plus a frame count into a .doompet pack. startScene
// charges the price the user saw. runScene plans the scene and makes its frames, saving each as it goes, so a long
// job can re-queue itself before the function time limit without paying for a frame twice. A job that fails for a
// technical reason refunds in full; one refused by moderation refunds only if no picture was billed, and counts toward
// pausing the account unless violence alone refused it. Services come in as Deps, so all of this runs against the emulators with a fake OpenAI.

import { DocumentReference, FieldValue, Firestore, Timestamp } from "firebase-admin/firestore";
import type { getStorage } from "firebase-admin/storage";
import { logger } from "firebase-functions";
import { HttpsError } from "firebase-functions/v2/https";
import { refuseDeleted } from "./account";
import { align, bordersClear, toFrameWebp } from "./frameImage";
import { cutCells, fitted, readSheet, startingSheet, unfitted } from "./frameSheet";
import { eachPage, PAGE_BUDGET_MS } from "./pages";
import { freeFixLeft, freeSceneLeft, MIN_FRAMES, parsePricing, Pricing, paidCredits } from "./pricing";
import { Style, STYLE_WORDS } from "./prompts";
import { enoughWords } from "./sceneWords";
import { MAX_FRAMES } from "./sceneCheck";
import { buildPack } from "./scenePack";
import { frameName, framePrompt, plannerInput, plannerInstructions, planProblems, redoPrompt, redoSources, ScenePlan, sceneFromPlan } from "./scenePlan";
import { imageCeiling, packSheets, Sheet, sheetPrompt } from "./sheetPlan";

export interface Deps {
  db: Firestore;
  bucket: ReturnType<ReturnType<typeof getStorage>["bucket"]>;
  // The format reference the planner is given
  format: string;
  now(): number;
  sleep(ms: number): Promise<void>;
  enqueueScene(data: { jobId: string; run: number }): Promise<void>;
  enqueueRedo(data: { jobId: string; redoId: string }): Promise<void>;
  plan(instructions: string, input: string): Promise<unknown>;
  image(req: { prompt: string; sources: Buffer[]; uid: string }): Promise<Buffer>;
  // true: refused, with a strike. "violence": refused for violence alone, with no strike. false: fine.
  flagged(input: { text?: string; image?: Buffer }): Promise<boolean | "violence">;
  notify(uid: string, jobId: string, status: string): Promise<void>;
}

// The user's input or a made picture was flagged: said to the user as is
export class Refusal extends Error {
  constructor(message: string, readonly strike = true) {
    super(message);
  }
}

export class PriceChanged extends HttpsError {
  constructor(readonly credits: number) {
    super("failed-precondition", "The price changed", { credits });
  }
}

export const RUN_MS = 25 * 60_000;
export const STALE_RUNNING_MS = 45 * 60_000;
// A queued job may be waiting its turn behind others
export const STALE_QUEUED_MS = 6 * 3600_000;
const MAX_REFUSALS = 5;
const MAX_UPLOAD_BYTES = 10 * 1024 * 1024;
const MAX_DESCRIPTION = 500;
const MAX_NOTE = 200;
const KEEP_PHOTO_MS = 7 * 24 * 3600_000;
// A photo with no job after this long was never started (or the start was refused)
const ORPHAN_PHOTO_MS = 24 * 3600_000;
const ORPHAN_BATCH = 100;
const KEEP_RESULT_MS = 30 * 24 * 3600_000;
// Each old job is three Storage clean-ups and a delete, so its pages are small and the time check comes round often
const RESULT_PAGE = 50;
const FRAMES_AT_ONCE = 4;
const TRIES = 3;
const BORDER_REMAKES = 2;
const PLAN_REPAIRS = 2;
const MAX_RATE_WAIT_MS = 10 * 60_000;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;

export type Status = "queued" | "running" | "done" | "failed";

export interface SceneJob {
  uid: string;
  description: string;
  style: Style;
  frames: number;
  hasPhoto: boolean;
  price: number;
  status: Status;
  run: number;
  framesTotal: number;
  framesDone: number;
  billed: boolean;
  revision: number;
  packPath?: string;
  // Made one image per frame; false means from sprite sheets. A job with no such field was made per frame.
  ultra?: boolean;
  // Paid image calls so far
  images?: number;
  // Image calls that failed; on a sheet job these count toward the ceiling
  failedCalls?: number;
  // The first fix of a sheet scene is free, up to the settings' free frames
  freeFixUsed?: boolean;
  // The market listing this scene was made from
  fromListing?: string;
}

const jobRef = (deps: Deps, jobId: string) => deps.db.collection("sceneJobs").doc(jobId);
const userRef = (deps: Deps, uid: string) => deps.db.collection("users").doc(uid);
const uploadPath = (uid: string, jobId: string) => `uploads/${uid}/${jobId}`;
export const dataPrefix = (uid: string, jobId: string) => `sceneData/${uid}/${jobId}/`;
const planPath = (uid: string, jobId: string) => `${dataPrefix(uid, jobId)}plan.json`;
const sourcePath = (uid: string, jobId: string, id: number) => `${dataPrefix(uid, jobId)}src/f${String(id).padStart(3, "0")}.png`;
const webpPath = (uid: string, jobId: string, id: number) => `${dataPrefix(uid, jobId)}frames/${frameName(id)}`;
const sheetPath = (uid: string, jobId: string, key: string) => `${dataPrefix(uid, jobId)}sheets/${key}.png`;
const packPath = (uid: string, jobId: string, revision: number) => `results/${uid}/${jobId}/r${revision}.doompet`;
const stamp = (deps: Deps) => Timestamp.fromMillis(deps.now());

const pricingRef = (deps: Deps) => deps.db.collection("config").doc("pricing");

const notAvailable = () => new HttpsError("failed-precondition", "Our AI isn't available right now");

// A rate the settings don't hold means that method can't be sold right now
function rateOr(rate: number | null): number {
  if (rate === null) throw notAvailable();
  return rate;
}

const sceneRate = (pricing: Pricing, ultra: boolean) => rateOr(ultra ? pricing.ultraRate : pricing.sheetRate);

export interface QuoteRequest {
  frames: unknown;
  redo?: boolean;
  ultra?: boolean;
  jobId?: unknown;
}

// The price of a redo depends on the scene, which may have a free fix left
async function redoQuote(deps: Deps, uid: string, jobId: unknown, frames: number, pricing: Pricing): Promise<number> {
  if (typeof jobId !== "string" || !UUID.test(jobId)) throw new HttpsError("invalid-argument", "Bad job id");
  const snap = await jobRef(deps, jobId).get();
  if (!snap.exists) throw new HttpsError("not-found", "No such scene");
  if (snap.get("uid") !== uid) throw new HttpsError("permission-denied", "Not your scene");
  return paidCredits(frames, rateOr(pricing.redoRate), freeFixLeft(snap.data() as SceneJob, pricing));
}

// The credit price for this many frames at the current settings. A redo may be a single frame. A new account's
// first scene says how many of its frames are free (freeFrames, only when some are).
export async function quote(deps: Deps, uid: string, req: QuoteRequest): Promise<{ frames: number; credits: number; freeFrames?: number }> {
  const { redo = false, ultra = false } = req;
  if (!Number.isInteger(req.frames) || (req.frames as number) < (redo ? 1 : MIN_FRAMES) || (req.frames as number) > MAX_FRAMES) {
    throw new HttpsError("invalid-argument", "Bad frame count");
  }
  const frames = req.frames as number;
  const pricing = parsePricing((await pricingRef(deps).get()).data());
  if (redo) return { frames, credits: await redoQuote(deps, uid, req.jobId, frames, pricing) };
  const rate = sceneRate(pricing, ultra);
  const free = Math.min(frames, freeSceneLeft((await userRef(deps, uid).get()).data(), pricing));
  return { frames, credits: paidCredits(frames, rate, free), ...(free > 0 ? { freeFrames: free } : {}) };
}

// What the app offers. Never throws on bad settings, because the shop needs its packs whatever else is wrong, and
// never holds a rate: the price only comes from a quote.
export async function options(deps: Deps): Promise<{
  frameStops: number[];
  defaultFrames: number | null;
  packs: { productId: string; credits: number }[];
  freeFixFrames: number;
  freeSceneFrames: number;
  waitMinutes: Record<number, [number, number]>;
}> {
  const { frameStops, defaultFrames, packs, freeFixFrames, freeSceneFrames, waitMinutes } = parsePricing((await pricingRef(deps).get()).data());
  const offered = Object.entries(packs).filter(([, pack]) => pack.offered).map(([productId, pack]) => ({ productId, credits: pack.credits }));
  return { frameStops, defaultFrames, packs: offered.sort((a, b) => a.credits - b.credits), freeFixFrames, freeSceneFrames, waitMinutes };
}

interface StartScene {
  jobId: string;
  description: string;
  style: Style;
  frames: number;
  hasPhoto: boolean;
  credits: number;
  ultra: boolean;
  // A market listing to make again; its idea and style replace the description and style
  listingId?: string;
}

function parseStart(raw: unknown): StartScene {
  const r = (raw ?? {}) as Record<string, unknown>;
  const bad = (what: string) => new HttpsError("invalid-argument", `Bad ${what}`);
  const jobId = String(r.jobId ?? "");
  if (!UUID.test(jobId)) throw bad("job id");
  if (typeof r.hasPhoto !== "boolean") throw bad("photo flag");
  const description = typeof r.description === "string" ? r.description.trim() : null;
  if (description === null || description.length > MAX_DESCRIPTION || (!r.hasPhoto && !enoughWords(description))) throw bad("description");
  if (!Object.prototype.hasOwnProperty.call(STYLE_WORDS, r.style as string)) throw bad("style");
  if (!Number.isInteger(r.frames) || (r.frames as number) < MIN_FRAMES || (r.frames as number) > MAX_FRAMES) throw bad("frame count");
  if (!Number.isInteger(r.credits)) throw bad("price");
  if (r.ultra !== undefined && typeof r.ultra !== "boolean") throw bad("choice");
  let listingId: string | undefined;
  if (r.listingId !== undefined) {
    if (typeof r.listingId !== "string" || !UUID.test(r.listingId)) throw bad("listing");
    if (!r.hasPhoto) throw bad("photo flag");
    listingId = r.listingId;
  }
  return { jobId, description, style: r.style as Style, frames: r.frames as number, hasPhoto: r.hasPhoto, credits: r.credits as number, ultra: r.ultra === true, listingId };
}

// A start or redo the app sends again queues its task again only this long after the last time
const REQUEUE_AFTER_MS = 10 * 60_000;
const requeueDue = (deps: Deps, queuedAt: unknown) => !(queuedAt instanceof Timestamp) || queuedAt.toMillis() <= deps.now() - REQUEUE_AFTER_MS;

// Starts a job at the price the user saw. The job id is made by the app, so a retried call finds the job it
// already started instead of charging again. The rate is read inside the transaction, so the charge can't race it.
export async function startScene(deps: Deps, uid: string, raw: unknown): Promise<{ jobId: string }> {
  const req = parseStart(raw);
  const { jobId } = req;
  if (req.hasPhoto) {
    const [meta] = await deps.bucket.file(uploadPath(uid, jobId)).getMetadata().catch(() => [null]);
    if (!meta) throw new HttpsError("failed-precondition", "Upload the photo first");
    if (Number(meta.size) > MAX_UPLOAD_BYTES || !String(meta.contentType).startsWith("image/")) {
      throw new HttpsError("invalid-argument", "That photo can't be used");
    }
  }
  const job = jobRef(deps, jobId);
  const user = userRef(deps, uid);
  const run = await deps.db.runTransaction(async (tx) => {
    await refuseDeleted(tx, deps.db, uid);
    const existing = await tx.get(job);
    if (existing.exists) {
      if (existing.get("uid") !== uid) throw new HttpsError("permission-denied", "Not your job");
      // The first try may have been charged and lost its task. A second task is harmless (only one can claim the job),
      // but each holds a place in the queue, so a retry queues again only once the last queueing is a while old.
      if (existing.get("status") !== "queued" || !requeueDue(deps, existing.get("queuedAt"))) return null;
      tx.update(job, { queuedAt: stamp(deps) });
      return existing.get("run") as number;
    }
    const account = await tx.get(user);
    if ((account.get("refusals") ?? 0) >= MAX_REFUSALS) throw new HttpsError("permission-denied", "Our AI is paused for this account");
    const pricing = parsePricing((await tx.get(pricingRef(deps))).data());
    // A listing is untrusted input: only a live one with a usable idea and style can be made again
    let description = req.description;
    let style = req.style;
    if (req.listingId) {
      const listing = await tx.get(deps.db.collection("listings").doc(req.listingId));
      if (!listing.exists || listing.get("status") !== "live") throw new HttpsError("not-found", "This scene isn't in the market any more");
      const idea = listing.get("idea");
      const listed = listing.get("style");
      if (typeof idea !== "string" || !enoughWords(idea) || idea.length > MAX_DESCRIPTION || typeof listed !== "string" || !Object.prototype.hasOwnProperty.call(STYLE_WORDS, listed)) {
        throw new HttpsError("failed-precondition", "This scene can't be remade", { reason: "no_idea" });
      }
      description = idea.trim();
      style = listed as Style;
    }
    const freeFrames = Math.min(req.frames, freeSceneLeft(account.data(), pricing));
    const price = paidCredits(req.frames, sceneRate(pricing, req.ultra), freeFrames);
    if (price !== req.credits) throw new PriceChanged(price);
    if ((account.get("credits") ?? 0) < price) throw new HttpsError("resource-exhausted", "No credits left");
    // The free first scene is spent by this job; a refund gives it back (failJob)
    tx.set(user, { credits: FieldValue.increment(-price), ...(freeFrames > 0 ? { freeSceneJob: jobId } : {}) }, { merge: true });
    tx.set(job, {
      uid,
      description,
      style,
      frames: req.frames,
      hasPhoto: req.hasPhoto,
      ...(req.listingId ? { fromListing: req.listingId } : {}),
      price,
      ...(freeFrames > 0 ? { freeFrames } : {}),
      status: "queued",
      run: 1,
      framesTotal: req.frames,
      framesDone: 0,
      billed: false,
      revision: 0,
      ultra: req.ultra,
      images: 0,
      createdAt: stamp(deps),
      heartbeatAt: stamp(deps),
      queuedAt: stamp(deps),
      ...(req.hasPhoto ? { photoDueAt: stamp(deps) } : {}),
    });
    return 1;
  });
  if (run !== null) {
    try {
      await deps.enqueueScene({ jobId, run });
    } catch (e) {
      // Not queued after all: the retry must be allowed to queue it at once
      await job.update({ queuedAt: FieldValue.delete() }).catch(() => undefined);
      throw e;
    }
  }
  return { jobId };
}

// This run lost the job: the sweep failed it, or a newer run has it
class Stopped extends Error {}
// A wait would outlast this run; the next run picks the work up
class OutOfTime extends Error {}

interface Run {
  deps: Deps;
  jobId: string;
  run: number;
  job: SceneJob;
  deadline: number;
  // Paid image calls so far, across runs
  images: number;
  // Image calls that failed, across runs: a timed-out call may still have been billed, so these count toward the ceiling
  failedCalls: number;
}

// Checks this run still owns the job, then records progress. Everything paid for checks this first, so a run the
// sweep gave up on can't write files after its job's data was deleted.
async function touch(r: Run, changes: Record<string, unknown> = {}) {
  const ref = jobRef(r.deps, r.jobId);
  // Several frames report at once, and a transaction that keeps losing to them throws: that mustn't cost the job
  await retrying(r.deps, r.deadline, () => r.deps.db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (snap.get("status") !== "running" || snap.get("run") !== r.run) throw new Stopped();
    tx.update(ref, { ...changes, heartbeatAt: stamp(r.deps) });
  }));
}

export function isModerationBlock(e: unknown): boolean {
  return (e as { code?: unknown })?.code === "moderation_blocked";
}

// How long a 429 asks us to wait, or null if it asks for nothing. Being out of quota won't pass by waiting.
export function retryAfterMs(e: unknown): number | null {
  const err = e as { status?: unknown; code?: unknown; headers?: { get?: (name: string) => string | null } };
  if (err?.status !== 429 || err.code === "insufficient_quota") return null;
  const seconds = Number(err.headers?.get?.("retry-after"));
  return Number.isFinite(seconds) && seconds > 0 ? seconds * 1000 : 8000 + Math.random() * 8000;
}

// A call with its waits: a 429 waits its turn, and anything else gets TRIES attempts. A paid call isn't begun past
// the deadline, since the function is killed soon after it; finishing and saving what's paid for still may.
async function retrying<T>(deps: Deps, deadline: number, call: () => Promise<T>, paid = false): Promise<T> {
  let tries = 0;
  let waited = 0;
  for (;;) {
    if (paid && deps.now() >= deadline) throw new OutOfTime();
    try {
      return await call();
    } catch (e) {
      if (e instanceof Stopped) throw e;
      if (isModerationBlock(e)) throw new Refusal("This scene can't be made: the photo or words aren't allowed");
      const wait = retryAfterMs(e);
      if (wait === null) {
        if (++tries >= TRIES) throw e;
        await deps.sleep(2000);
        continue;
      }
      waited += wait;
      if (waited > MAX_RATE_WAIT_MS) throw e;
      if (deps.now() + wait > deadline) throw new OutOfTime();
      await deps.sleep(wait);
    }
  }
}

// Storage calls get the same tries: one network blip must not throw away frames already paid for
const readFile = (deps: Deps, deadline: number, path: string) => retrying(deps, deadline, () => deps.bucket.file(path).download().then(([bytes]) => bytes));
const writeFile = (deps: Deps, deadline: number, path: string, bytes: Buffer | string, contentType: string) =>
  retrying(deps, deadline, () => deps.bucket.file(path).save(bytes, { contentType, resumable: false }));
const fileThere = (deps: Deps, deadline: number, path: string) => retrying(deps, deadline, () => deps.bucket.file(path).exists().then(([there]) => there));
const namesUnder = (deps: Deps, deadline: number, prefix: string) => retrying(deps, deadline, () => deps.bucket.getFiles({ prefix }).then(([files]) => new Set(files.map((f) => f.name))));

async function refuseIfFlagged(deps: Deps, deadline: number, input: { text?: string; image?: Buffer }) {
  const verdict = await retrying(deps, deadline, () => deps.flagged(input));
  if (verdict) throw new Refusal("This scene can't be made: the photo or words aren't allowed", verdict !== "violence");
}

// One picture: made, remade if it comes back with opaque patches, and screened. One that still touches the edge after
// the remakes is kept: it is probably what was asked for, and failing would refund, so a scene that fills its square
// could never be made and could be asked for again for free.
export async function makePicture(deps: Deps, deadline: number, req: { prompt: string; sources: Buffer[]; uid: string }, billed: () => Promise<void>, canRemake: () => boolean = () => true): Promise<Buffer> {
  for (let remakes = 0; ; remakes++) {
    const png = await retrying(deps, deadline, () => deps.image(req), true);
    await billed();
    if (remakes >= BORDER_REMAKES || !canRemake() || (await bordersClear(png))) {
      await refuseIfFlagged(deps, deadline, { image: png });
      return png;
    }
  }
}

async function planFor(r: Run, photo: Buffer | null): Promise<ScenePlan> {
  const { deps, job } = r;
  const path = planPath(job.uid, r.jobId);
  if (await fileThere(deps, r.deadline, path)) return JSON.parse((await readFile(deps, r.deadline, path)).toString("utf8"));
  if (job.description) await refuseIfFlagged(deps, r.deadline, { text: job.description });
  if (photo) await refuseIfFlagged(deps, r.deadline, { image: photo });
  await touch(r);

  const sheets = job.ultra === false;
  const instructions = plannerInstructions(deps.format, sheets);
  const input = plannerInput({ description: job.description, style: job.style, frames: job.frames, hasPhoto: job.hasPhoto, sheets });
  let ask = input;
  for (let repairs = 0; ; repairs++) {
    const answer = await retrying(deps, r.deadline, () => deps.plan(instructions, ask), true);
    const problems = planProblems(answer, job.frames, sheets);
    if (!problems.length) {
      const plan = answer as ScenePlan;
      await touch(r);
      await writeFile(deps, r.deadline, path, JSON.stringify(plan), "application/json");
      await touch(r, { framesTotal: plan.frames.length });
      return plan;
    }
    if (repairs >= PLAN_REPAIRS) throw new Error(`The plan is still bad: ${problems.length} problems`);
    ask = `${input}\n\nYour last answer had these problems. Fix them and answer again in full:\n- ${problems.slice(0, 40).join("\n- ")}`;
  }
}

// A frame's WebP. A sheet scene shows every frame's drawing at the same fitted size.
const frameWebp = async (job: SceneJob, png: Buffer) => toFrameWebp(job.ultra === false ? await fitted(png) : png);

// Makes the frames not saved yet, at most FRAMES_AT_ONCE pictures at a time, each after the frame it edits. Returns
// whether all of them are saved; false means time ran out and the next run goes on from here.
async function makeFrames(r: Run, plan: ScenePlan, photo: Buffer | null): Promise<boolean> {
  const { deps, job, jobId } = r;
  const saved = await namesUnder(deps, r.deadline, `${dataPrefix(job.uid, jobId)}frames/`);
  await touch(r, { framesDone: plan.frames.filter((_, id) => saved.has(webpPath(job.uid, jobId, id))).length });

  const onSheets = job.ultra === false;
  const billed = () => {
    r.images++;
    return touch(r, { billed: true, images: FieldValue.increment(1) });
  };
  // Past this, only the first try of each picture is still made
  const underCeiling = () => !onSheets || r.images + r.failedCalls < imageCeiling(job.frames);
  // A 429 was turned away and bills nothing. Anything else is worth a log: nothing else says why a job ran long.
  const noted = (req: Parameters<Deps["image"]>[0]) => deps.image(req).catch(async (e) => {
    if (retryAfterMs(e) === null) {
      r.failedCalls++;
      logger.warn("Image call failed", { jobId, ...errorFacts(e) });
      await touch(r, { failedCalls: FieldValue.increment(1) });
    }
    throw e;
  });
  const sources = new Map<number, Promise<Buffer>>();
  const source = (id: number) => {
    if (!sources.has(id)) sources.set(id, readFile(deps, r.deadline, sourcePath(job.uid, jobId, id)));
    return sources.get(id)!;
  };
  let failure: { error: unknown } | null = null;
  let running = 0;
  const waiting: (() => void)[] = [];

  // Saved last: a frame counts as made once its picture is here
  const saveFrame = async (id: number, png: Buffer, webp: Buffer) => {
    await touch(r);
    await writeFile(deps, r.deadline, sourcePath(job.uid, jobId, id), png, "image/png");
    await writeFile(deps, r.deadline, webpPath(job.uid, jobId, id), webp, "image/webp");
    // An increment, because reports sent together can land in any order
    await touch(r, { framesDone: FieldValue.increment(1) });
  };

  const makeOne = async (id: number) => {
    const from = plan.frames[id].from;
    const start = from === null ? null : await source(from);
    const made = await makePicture({ ...deps, image: noted }, r.deadline, { prompt: framePrompt(plan, id, job.style), sources: start ? [start] : id === 0 && photo ? [photo] : [], uid: job.uid }, billed, underCeiling);
    const png = start ? await align(made, start, plan.frames[id].align) : made;
    await saveFrame(id, png, await frameWebp(job, png));
  };

  // A paid sheet is saved at once, so a later run cuts it again without paying again
  const paidSheet = async (sheet: Sheet, main: Buffer, path: string) => {
    const picture = await retrying(deps, r.deadline, async () => noted({ prompt: sheetPrompt(plan, sheet, job.style), sources: [await startingSheet(main, sheet.grid)], uid: job.uid }), true);
    await billed();
    await writeFile(deps, r.deadline, path, picture, "image/png");
    if (deps.now() >= r.deadline) throw new OutOfTime();
    return picture;
  };

  const makeSheet = async (sheet: Sheet) => {
    const mainPicture = await source(sheet.main);
    const main = await fitted(mainPicture);
    const path = sheetPath(job.uid, jobId, sheet.key);
    // Its own file, so a later run knows a sheet was already remade and doesn't pay for a third
    const remadePath = sheetPath(job.uid, jobId, `${sheet.key}-remade`);
    const remade = await fileThere(deps, r.deadline, remadePath);
    let picture = remade ? await readFile(deps, r.deadline, remadePath) : (await fileThere(deps, r.deadline, path)) ? await readFile(deps, r.deadline, path) : await paidSheet(sheet, main, path);
    await refuseIfFlagged(deps, r.deadline, { image: picture });
    const failedCells = async () => (await readSheet(picture, sheet.grid, main)).failedCells.filter((cell) => sheet.cells[cell] !== null);
    let failed = await failedCells();
    if (failed.length && !remade && underCeiling()) {
      picture = await paidSheet(sheet, main, remadePath);
      await refuseIfFlagged(deps, r.deadline, { image: picture });
      failed = await failedCells();
    }
    const good = sheet.cells.map((id, cell) => ({ id, cell })).filter(({ cell }) => !failed.includes(cell));
    const frames = await cutCells(picture, sheet.grid, main, good.map(({ id, cell }) => ({ cell, leftItsPlace: id !== null && plan.frames[id].align === "none" })));
    for (let i = 0; i < good.length; i++) {
      const id = good[i].id;
      if (id !== null && !saved.has(webpPath(job.uid, jobId, id))) await saveFrame(id, await unfitted(frames[i]), await toFrameWebp(frames[i]));
    }
    for (const cell of failed) {
      const id = sheet.cells[cell]!;
      if (saved.has(webpPath(job.uid, jobId, id))) continue;
      if (underCeiling()) await makeOne(id);
      // The scene still plays, and the user can fix this frame
      else await saveFrame(id, mainPicture, await toFrameWebp(main));
    }
  };

  // Takes a turn, and reports whether the work got done
  const inTurn = async (work: () => Promise<void>): Promise<boolean> => {
    if (running >= FRAMES_AT_ONCE) await new Promise<void>((go) => waiting.push(go));
    running++;
    try {
      if (failure || deps.now() >= r.deadline) return false;
      await work();
      return true;
    } catch (e) {
      if (e instanceof OutOfTime) return false;
      failure ??= { error: e };
      return false;
    } finally {
      running--;
      waiting.shift()?.();
    }
  };

  const frames = new Map<number, Promise<boolean>>();
  const frame = (id: number): Promise<boolean> => {
    if (!frames.has(id)) {
      frames.set(id, (async () => {
        if (saved.has(webpPath(job.uid, jobId, id))) return true;
        const from = plan.frames[id].from;
        if (from !== null && !(await frame(from))) return false;
        return inTurn(() => makeOne(id));
      })());
    }
    return frames.get(id)!;
  };
  const sheetDone = async (sheet: Sheet): Promise<boolean> => {
    if (sheet.cells.every((id) => id === null || saved.has(webpPath(job.uid, jobId, id)))) return true;
    if (!(await frame(sheet.main))) return false;
    return inTurn(() => makeSheet(sheet));
  };

  const packing = onSheets ? packSheets(plan) : null;
  const alone = packing ? [...packing.mains, ...packing.singles] : plan.frames.map((_, id) => id);
  const results = await Promise.all([...alone.map(frame), ...(packing?.sheets ?? []).map(sheetDone)]);
  if (failure) throw (failure as { error: unknown }).error;
  return results.every(Boolean);
}

async function deliver(r: Run, plan: ScenePlan) {
  const { deps, job, jobId } = r;
  const frames = new Map<string, Buffer>();
  await Promise.all(plan.frames.map(async (_, id) => {
    frames.set(frameName(id), await readFile(deps, r.deadline, webpPath(job.uid, jobId, id)));
  }));
  const pack = buildPack({ id: jobId, revision: 1, scene: sceneFromPlan(plan, job.description), frames });
  const path = packPath(job.uid, jobId, 1);
  await touch(r);
  await writeFile(deps, r.deadline, path, pack, "application/octet-stream");
  await touch(r, { status: "done", revision: 1, packPath: path, finishedAt: stamp(deps) });
}

// Marks a job failed, refunding when told to; refused counts toward MAX_REFUSALS. Runs once whoever calls it:
// a job already finished is left alone, and so is one a newer run has taken over.
async function failJob(deps: Deps, jobId: string, reason: string, refund: (billed: boolean) => boolean, refused: boolean, onlyRun?: number, check?: (snap: FirebaseFirestore.DocumentSnapshot) => boolean): Promise<string | null> {
  const ref: DocumentReference = jobRef(deps, jobId);
  return deps.db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const status = snap.get("status");
    if (!snap.exists || status === "done" || status === "failed") return null;
    if (onlyRun !== undefined && snap.get("run") !== onlyRun) return null;
    if (check && !check(snap)) return null;
    const uid = snap.get("uid") as string;
    const back = refund(snap.get("billed") === true);
    tx.update(ref, { status: "failed", error: reason, refunded: back, finishedAt: stamp(deps) });
    const changes: Record<string, FieldValue> = {};
    if (back) changes.credits = FieldValue.increment(snap.get("price"));
    // A refunded free scene is free again: only one job can hold it, so it is this one
    if (back && (snap.get("freeFrames") ?? 0) > 0) changes.freeSceneJob = FieldValue.delete();
    if (refused) changes.refusals = FieldValue.increment(1);
    if (Object.keys(changes).length) tx.set(userRef(deps, uid), changes, { merge: true });
    return uid;
  });
}

// Tidying can fail on its own: the job is already refunded, and clean-up gets what's left at 30 days
async function afterFailure(deps: Deps, uid: string, jobId: string, prefix = dataPrefix(uid, jobId)) {
  await deps.bucket.deleteFiles({ prefix }).catch((e) => logger.warn("Couldn't delete a failed job's files", { jobId, name: (e as Error).name }));
  await deps.notify(uid, jobId, "failed").catch((e) => logger.warn("Couldn't send a failed job's notice", { jobId, name: (e as Error).name }));
}

// What a log may say about an error: a message could quote a prompt or a description
function errorFacts(e: unknown) {
  const { name, status, code } = e as { name?: unknown; status?: unknown; code?: unknown };
  return { name, status, code };
}

// Hands the job to its next run. If it can't be queued, nothing will ever pick it up, so it fails now.
async function requeue(r: Run) {
  const { deps, jobId } = r;
  const next = r.run + 1;
  await touch(r, { status: "queued", run: next });
  try {
    await retrying(deps, Infinity, () => deps.enqueueScene({ jobId, run: next }));
  } catch (e) {
    logger.error("Couldn't queue a scene job's next run", { jobId, ...errorFacts(e) });
    const uid = await failJob(deps, jobId, "Something went wrong making the scene", () => true, false, next);
    if (uid) await afterFailure(deps, uid, jobId);
  }
}

// One stretch of work on a job. A task delivered twice, or after the sweep gave up, finds nothing to claim.
export async function runScene(deps: Deps, jobId: string, run: number): Promise<void> {
  const ref = jobRef(deps, jobId);
  const job = await deps.db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists || snap.get("status") !== "queued" || snap.get("run") !== run) return null;
    tx.update(ref, { status: "running", heartbeatAt: stamp(deps) });
    return snap.data() as SceneJob;
  });
  if (!job) return;
  const r: Run = { deps, jobId, run, job, deadline: deps.now() + RUN_MS, images: job.images ?? 0, failedCalls: job.failedCalls ?? 0 };
  try {
    const needsPhoto = job.hasPhoto && !(await fileThere(deps, r.deadline, webpPath(job.uid, jobId, 0)));
    const photo = needsPhoto ? await readFile(deps, r.deadline, uploadPath(job.uid, jobId)) : null;
    const plan = await planFor(r, photo);
    const finished = await makeFrames(r, plan, photo);
    if (!finished || deps.now() >= r.deadline) return await requeue(r);
    await deliver(r, plan);
    await deps.notify(job.uid, jobId, "done").catch((e) => logger.warn("Couldn't send a job's notice", { jobId, name: (e as Error).name }));
  } catch (e) {
    if (e instanceof Stopped) return;
    if (e instanceof OutOfTime) return await requeue(r).catch(() => undefined);
    const refused = e instanceof Refusal;
    logger.error("Scene job failed", { jobId, refused, ...errorFacts(e) });
    const uid = await failJob(deps, jobId, refused ? (e as Error).message : "Something went wrong making the scene", (billed) => !refused || !billed, refused && (e as Refusal).strike, run);
    if (uid) await afterFailure(deps, uid, jobId);
  }
}

// Fails jobs that stopped reporting: a function that died, or a task that never came. Refunds in full.
export async function sweep(deps: Deps): Promise<number> {
  let failed = 0;
  for (const [status, limit] of [["running", STALE_RUNNING_MS], ["queued", STALE_QUEUED_MS]] as const) {
    const cutoff = deps.now() - limit;
    const jobs = await deps.db.collection("sceneJobs").where("status", "==", status).get();
    for (const doc of jobs.docs) {
      if ((doc.get("heartbeatAt") as Timestamp).toMillis() > cutoff) continue;
      const uid = await failJob(deps, doc.id, "Something went wrong making the scene", () => true, false, undefined, (snap) => snap.get("status") === status && (snap.get("heartbeatAt") as Timestamp).toMillis() <= cutoff);
      if (!uid) continue;
      failed++;
      await afterFailure(deps, uid, doc.id);
    }
    const redos = await deps.db.collection("sceneJobs").where("redo.status", "==", status).get();
    for (const doc of redos.docs) {
      if ((doc.get("redo.heartbeatAt") as Timestamp).toMillis() > cutoff) continue;
      const redoId = doc.get("redo.id") as string;
      const uid = await failRedo(deps, doc.id, redoId, "Something went wrong remaking the frames", () => true, false, (snap) => snap.get("redo.status") === status && (snap.get("redo.heartbeatAt") as Timestamp).toMillis() <= cutoff);
      if (!uid) continue;
      failed++;
      await afterRedoFailure(deps, uid, doc.id, redoId);
    }
  }
  return failed;
}

// Redos: the user picks bad frames, and only those are made again, charged as frames. They're made aside and swapped
// in only when all are good, so a failed redo leaves the scene as it was.

interface StartRedo {
  jobId: string;
  redoId: string;
  frames: number[];
  note?: string;
  credits: number;
}

function parseRedo(raw: unknown): StartRedo {
  const r = (raw ?? {}) as Record<string, unknown>;
  const bad = (what: string) => new HttpsError("invalid-argument", `Bad ${what}`);
  const jobId = String(r.jobId ?? "");
  const redoId = String(r.redoId ?? "");
  if (!UUID.test(jobId) || !UUID.test(redoId)) throw bad("id");
  const frames = r.frames;
  if (!Array.isArray(frames) || frames.length === 0 || !frames.every((f) => Number.isInteger(f) && f >= 0) || new Set(frames).size !== frames.length) throw bad("frames");
  if (r.note !== undefined && (typeof r.note !== "string" || r.note.length > MAX_NOTE)) throw bad("note");
  if (!Number.isInteger(r.credits)) throw bad("price");
  const note = (r.note as string | undefined)?.trim();
  return { jobId, redoId, frames, credits: r.credits as number, ...(note ? { note } : {}) };
}

export async function startRedo(deps: Deps, uid: string, raw: unknown): Promise<{ redoId: string }> {
  const req = parseRedo(raw);
  const job = jobRef(deps, req.jobId);
  const user = userRef(deps, uid);
  const created = await deps.db.runTransaction(async (tx) => {
    await refuseDeleted(tx, deps.db, uid);
    const snap = await tx.get(job);
    if (!snap.exists) throw new HttpsError("not-found", "No such scene");
    if (snap.get("uid") !== uid) throw new HttpsError("permission-denied", "Not your scene");
    const current = snap.get("redo");
    // Queued again in case the first try lost its task (only one can claim the redo), once the last queueing is a while old
    if (current?.id === req.redoId) {
      if (current.status !== "queued" || !requeueDue(deps, current.queuedAt)) return false;
      tx.update(job, { "redo.queuedAt": stamp(deps) });
      return true;
    }
    if (snap.get("status") !== "done") throw new HttpsError("failed-precondition", "The scene isn't finished");
    if ((snap.get("createdAt") as Timestamp).toMillis() + KEEP_RESULT_MS <= deps.now()) throw new HttpsError("failed-precondition", "This scene is too old to redo");
    if (current?.status === "queued" || current?.status === "running") throw new HttpsError("failed-precondition", "A redo is already running");
    if (req.frames.some((f) => f >= (snap.get("framesTotal") as number))) throw new HttpsError("invalid-argument", "Bad frames");
    const account = await tx.get(user);
    if ((account.get("refusals") ?? 0) >= MAX_REFUSALS) throw new HttpsError("permission-denied", "Our AI is paused for this account");
    const pricing = parsePricing((await tx.get(pricingRef(deps))).data());
    const freeLeft = freeFixLeft(snap.data() as SceneJob, pricing);
    const price = paidCredits(req.frames.length, rateOr(pricing.redoRate), freeLeft);
    if (price !== req.credits) throw new PriceChanged(price);
    if (price > 0) {
      if ((account.get("credits") ?? 0) < price) throw new HttpsError("resource-exhausted", "No credits left");
      tx.set(user, { credits: FieldValue.increment(-price) }, { merge: true });
    }
    tx.update(job, {
      ...(freeLeft > 0 ? { freeFixUsed: true } : {}),
      redo: { id: req.redoId, frames: req.frames, ...(req.note ? { note: req.note } : {}), price, usedFreeFix: freeLeft > 0, status: "queued", billed: false, framesDone: 0, heartbeatAt: stamp(deps), queuedAt: stamp(deps) },
    });
    return true;
  });
  if (created) {
    try {
      await deps.enqueueRedo({ jobId: req.jobId, redoId: req.redoId });
    } catch (e) {
      await job.update({ "redo.queuedAt": FieldValue.delete() }).catch(() => undefined);
      throw e;
    }
  }
  return { redoId: req.redoId };
}

interface RedoRun {
  deps: Deps;
  jobId: string;
  redoId: string;
  job: SceneJob;
  frames: number[];
  note?: string;
  deadline: number;
}

const redoPrefix = (uid: string, jobId: string, redoId: string) => `${dataPrefix(uid, jobId)}redo/${redoId}/`;

async function touchRedo(r: RedoRun, changes: Record<string, unknown> = {}) {
  const ref = jobRef(r.deps, r.jobId);
  await retrying(r.deps, r.deadline, () => r.deps.db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (snap.get("redo.id") !== r.redoId || snap.get("redo.status") !== "running") throw new Stopped();
    tx.update(ref, { ...changes, "redo.heartbeatAt": stamp(r.deps) });
  }));
}

// Makes the frames not made yet. Returns whether all are; false means time ran out.
async function makeRedoFrames(r: RedoRun, plan: ScenePlan): Promise<boolean> {
  const { deps, job, jobId, redoId } = r;
  const prefix = redoPrefix(job.uid, jobId, redoId);
  const saved = await namesUnder(deps, r.deadline, prefix);
  const webpOf = (id: number) => `${prefix}${frameName(id)}`;
  const todo = r.frames.filter((id) => !saved.has(webpOf(id)));
  const original = new Map<number, Promise<Buffer>>();
  const source = (id: number) => {
    if (!original.has(id)) original.set(id, readFile(deps, r.deadline, sourcePath(job.uid, jobId, id)));
    return original.get(id)!;
  };
  let failure: { error: unknown } | null = null;
  let timedOut = false;
  const makeOne = async (id: number) => {
    const made = await makePicture(deps, r.deadline, {
      prompt: redoPrompt(plan, id, job.style, r.note),
      sources: await Promise.all(redoSources(plan, id).map(source)),
      uid: job.uid,
    }, () => touchRedo(r, { "redo.billed": true, images: FieldValue.increment(1) }));
    const from = plan.frames[id].from;
    const png = from === null ? made : await align(made, await source(from), plan.frames[id].align);
    const webp = await frameWebp(job, png);
    await touchRedo(r);
    await writeFile(deps, r.deadline, `${prefix}src/${id}.png`, png, "image/png");
    await writeFile(deps, r.deadline, webpOf(id), webp, "image/webp");
    await touchRedo(r, { "redo.framesDone": FieldValue.increment(1) });
  };
  const next = todo[Symbol.iterator]();
  await Promise.all(Array.from({ length: FRAMES_AT_ONCE }, async () => {
    for (const id of next) {
      if (failure || timedOut || deps.now() >= r.deadline) {
        timedOut = timedOut || !failure;
        return;
      }
      try {
        await makeOne(id);
      } catch (e) {
        if (e instanceof OutOfTime) timedOut = true;
        else failure ??= { error: e };
      }
    }
  }));
  if (failure) throw (failure as { error: unknown }).error;
  return !timedOut;
}

// Swaps the remade frames in. The new pack is saved first, so until the job points at it the old one is still whole.
async function commitRedo(r: RedoRun, plan: ScenePlan) {
  const { deps, job, jobId, redoId } = r;
  const prefix = redoPrefix(job.uid, jobId, redoId);
  const remade = new Set(r.frames);
  const frames = new Map<string, Buffer>();
  await Promise.all(plan.frames.map(async (_, id) => {
    const path = remade.has(id) ? `${prefix}${frameName(id)}` : webpPath(job.uid, jobId, id);
    frames.set(frameName(id), await readFile(deps, r.deadline, path));
  }));
  const revision = job.revision + 1;
  const pack = buildPack({ id: jobId, revision, scene: sceneFromPlan(plan, job.description), frames });
  const path = packPath(job.uid, jobId, revision);
  await touchRedo(r);
  await writeFile(deps, r.deadline, path, pack, "application/octet-stream");
  try {
    for (const id of r.frames) {
      await retrying(deps, r.deadline, () => deps.bucket.file(`${prefix}src/${id}.png`).copy(deps.bucket.file(sourcePath(job.uid, jobId, id))));
      await retrying(deps, r.deadline, () => deps.bucket.file(`${prefix}${frameName(id)}`).copy(deps.bucket.file(webpPath(job.uid, jobId, id))));
    }
    await touchRedo(r, { revision, packPath: path, "redo.status": "done" });
  } catch (e) {
    await deps.bucket.file(path).delete({ ignoreNotFound: true }).catch(() => undefined);
    throw e;
  }
  // The redo has landed; a leftover file here goes at clean-up
  await Promise.allSettled([job.packPath ? deps.bucket.file(job.packPath).delete({ ignoreNotFound: true }) : null, deps.bucket.deleteFiles({ prefix })]);
}

// Marks a redo failed, once; the scene itself stays done and its pack stays whole
async function failRedo(deps: Deps, jobId: string, redoId: string, reason: string, refund: (billed: boolean) => boolean, refused: boolean, check?: (snap: FirebaseFirestore.DocumentSnapshot) => boolean): Promise<string | null> {
  const ref = jobRef(deps, jobId);
  return deps.db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const status = snap.get("redo.status");
    if (snap.get("redo.id") !== redoId || status === "done" || status === "failed") return null;
    if (check && !check(snap)) return null;
    const uid = snap.get("uid") as string;
    const back = refund(snap.get("redo.billed") === true);
    const price = snap.get("redo.price") as number;
    tx.update(ref, {
      "redo.status": "failed",
      "redo.error": reason,
      "redo.refunded": back && price > 0,
      ...(back && snap.get("redo.usedFreeFix") === true ? { freeFixUsed: false } : {}),
    });
    const changes: Record<string, FieldValue> = {};
    if (back && price > 0) changes.credits = FieldValue.increment(price);
    if (refused) changes.refusals = FieldValue.increment(1);
    if (Object.keys(changes).length) tx.set(userRef(deps, uid), changes, { merge: true });
    return uid;
  });
}

const afterRedoFailure = (deps: Deps, uid: string, jobId: string, redoId: string) => afterFailure(deps, uid, jobId, redoPrefix(uid, jobId, redoId));

export async function runRedo(deps: Deps, jobId: string, redoId: string): Promise<void> {
  const ref = jobRef(deps, jobId);
  const claimed = await deps.db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists || snap.get("redo.id") !== redoId || snap.get("redo.status") !== "queued") return null;
    tx.update(ref, { "redo.status": "running", "redo.heartbeatAt": stamp(deps) });
    return snap.data() as SceneJob & { redo: { frames: number[]; note?: string } };
  });
  if (!claimed) return;
  const r: RedoRun = { deps, jobId, redoId, job: claimed, frames: claimed.redo.frames, note: claimed.redo.note, deadline: deps.now() + RUN_MS };
  const requeue = async () => {
    await touchRedo(r, { "redo.status": "queued" });
    try {
      await retrying(deps, Infinity, () => deps.enqueueRedo({ jobId, redoId }));
    } catch (e) {
      logger.error("Couldn't queue a redo's next run", { jobId, redoId, ...errorFacts(e) });
      const uid = await failRedo(deps, jobId, redoId, "Something went wrong remaking the frames", () => true, false);
      if (uid) await afterRedoFailure(deps, uid, jobId, redoId);
    }
  };
  try {
    if (r.note) await refuseIfFlagged(deps, r.deadline, { text: r.note });
    const plan: ScenePlan = JSON.parse((await readFile(deps, r.deadline, planPath(claimed.uid, jobId))).toString("utf8"));
    const finished = await makeRedoFrames(r, plan);
    if (!finished || deps.now() >= r.deadline) return await requeue();
    await commitRedo(r, plan);
    await deps.notify(claimed.uid, jobId, "done").catch((e) => logger.warn("Couldn't send a redo's notice", { jobId, name: (e as Error).name }));
  } catch (e) {
    if (e instanceof Stopped) return;
    if (e instanceof OutOfTime) return await requeue().catch(() => undefined);
    const refused = e instanceof Refusal;
    logger.error("Redo failed", { jobId, redoId, refused, ...errorFacts(e) });
    const uid = await failRedo(deps, jobId, redoId, refused ? (e as Error).message : "Something went wrong remaking the frames", (billed) => !refused || !billed, refused && (e as Refusal).strike);
    if (uid) await afterRedoFailure(deps, uid, jobId, redoId);
  }
}

// Daily: the photo goes at 7 days. Everything else goes at 30, when redos end; the scene itself stays on the phone.
export async function cleanUpScenes(deps: Deps): Promise<number> {
  await eachPage(deps.db.collection("sceneJobs").where("photoDueAt", "<=", Timestamp.fromMillis(deps.now() - KEEP_PHOTO_MS)), async (docs) => {
    for (const job of docs) {
      await deps.bucket.file(uploadPath(job.get("uid"), job.id)).delete({ ignoreNotFound: true });
      await job.ref.update({ photoDueAt: FieldValue.delete() });
    }
  });
  let removed = 0;
  await eachPage(deps.db.collection("sceneJobs").where("createdAt", "<=", Timestamp.fromMillis(deps.now() - KEEP_RESULT_MS)), async (docs) => {
    for (const job of docs) {
      const busy = ["queued", "running"];
      if (busy.includes(job.get("status")) || busy.includes(job.get("redo.status"))) continue;
      const uid = job.get("uid");
      await deps.bucket.deleteFiles({ prefix: `results/${uid}/${job.id}/` });
      await deps.bucket.deleteFiles({ prefix: dataPrefix(uid, job.id) });
      await deps.bucket.file(uploadPath(uid, job.id)).delete({ ignoreNotFound: true });
      await job.ref.delete();
      removed++;
    }
  }, PAGE_BUDGET_MS, RESULT_PAGE);
  await cleanOrphanPhotos(deps);
  return removed;
}

// A photo whose start never came, or was refused (no credits, a changed price, a paused account), has no job, so
// the steps above never find it. Anything under a day old may still be on its way to startSceneJob.
async function cleanOrphanPhotos(deps: Deps): Promise<number> {
  const limit = deps.now() - ORPHAN_PHOTO_MS;
  type Page = [{ name: string; metadata: { updated?: string; timeCreated?: string } }[], { pageToken?: string } | null];
  let count = 0;
  let token: string | undefined;
  do {
    const [files, next] = (await deps.bucket.getFiles({ prefix: "uploads/", autoPaginate: false, maxResults: 1000, pageToken: token })) as unknown as Page;
    const old = files.flatMap((f) => {
      const m = /^uploads\/[^/]+\/([^/]+)$/.exec(f.name);
      const when = Date.parse(f.metadata.timeCreated ?? f.metadata.updated ?? "");
      return m && Number.isFinite(when) && when <= limit ? [{ name: f.name, id: m[1] }] : [];
    });
    for (let i = 0; i < old.length; i += ORPHAN_BATCH) {
      const chunk = old.slice(i, i + ORPHAN_BATCH);
      const jobs = await deps.db.getAll(...chunk.map((u) => deps.db.collection("sceneJobs").doc(u.id)));
      // The stage-still path's own clean-up (cleanUp in index.ts) still owns photos of jobs in `jobs`
      const oldJobs = await deps.db.getAll(...chunk.map((u) => deps.db.collection("jobs").doc(u.id)));
      for (const [n, job] of jobs.entries()) {
        if (job.exists || oldJobs[n].exists) continue;
        await deps.bucket.file(chunk[n].name).delete({ ignoreNotFound: true });
        count++;
      }
    }
    token = next?.pageToken;
  } while (token);
  if (count > 0) logger.info("Removed photos with no job", { count });
  return count;
}
