// Our AI: the paid path that makes a scene's images on the server. The app uploads the user's photo,
// calls startJob (one credit, reserved up front), and the generateJob task makes every image with
// OpenAI's image model, screens them, stores them and pushes the result. A job refunds its credit only
// when it failed before anything billable was made. Credits come from Play credit packs through
// redeemPurchase; voided purchases take their credits back. Frame scenes are their own jobs: see sceneJobs.ts,
// which runs beside the stage-still jobs here until the builder moves over. Deleting an account is account.ts.

import { createHash } from "node:crypto";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { DocumentReference, FieldValue, getFirestore, Timestamp } from "firebase-admin/firestore";
import { getFunctions } from "firebase-admin/functions";
import { getMessaging } from "firebase-admin/messaging";
import { getStorage } from "firebase-admin/storage";
import { logger } from "firebase-functions";
import { defineSecret, defineString } from "firebase-functions/params";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { onDocumentUpdated } from "firebase-functions/v2/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { onTaskDispatched } from "firebase-functions/v2/tasks";
import { google } from "googleapis";
import OpenAI, { toFile } from "openai";
import { AccountDeps, deleteAccount as removeAccount, grantPurchase, refuseDeleted, sweepDeleted, voidPurchase } from "./account";
import type { MarketDeps } from "./market";
import { cleanUpMarket as removeOldMarket, reportListing as addReport } from "./marketCleanUp";
import { imageType } from "./mime";
import { openaiServices } from "./openaiDeps";
import { Kit, parentOf, parseKit, promptFor, Slot, slotsFor, sourceOf } from "./prompts";
import { packCredits, parsePricing } from "./pricing";
import { cleanUpReports, fileReport } from "./reports";
import { cleanUpScenes as removeOldScenes, Deps, options, quote, runRedo, runScene, startRedo as beginRedo, startScene, sweep } from "./sceneJobs";
import { accountTag } from "./tags";

initializeApp();
const db = getFirestore();
const bucket = () => getStorage().bucket();

const OPENAI_API_KEY = defineSecret("OPENAI_API_KEY");
// Which image model makes the images; it must support transparent backgrounds
const IMAGE_MODEL = defineString("IMAGE_MODEL", { default: "gpt-image-2.5-flare" });
const IMAGE_QUALITY = defineString("IMAGE_QUALITY", { default: "medium" });
// Which text model plans a frame scene
const PLAN_MODEL = defineString("PLAN_MODEL", { default: "gpt-6.1-sol" });

const PACKAGE_NAME = "dev.vishnuv.realitycheck";
const MAX_UPLOAD_BYTES = 10 * 1024 * 1024;
// Jobs refused by moderation before a user can't start more (reviewed by hand)
const MAX_REFUSALS = 5;
// Uploaded photos and made images are deleted after this long; the app copies results when they arrive
const KEEP_DAYS = 7;

type Status = "queued" | "running" | "done" | "failed";

interface Job {
  uid: string;
  kit: Kit;
  status: Status;
  createdAt: Timestamp;
  outputs?: Partial<Record<Slot, string>>;
  error?: string;
  refunded?: boolean;
}

const uploadPath = (uid: string, jobId: string) => `uploads/${uid}/${jobId}`;
const resultPath = (uid: string, jobId: string, slot: Slot) => `results/${uid}/${jobId}/${slot}.png`;
const JOB_ID = /^[0-9a-f-]{36}$/;

// Starts a job for the photo the app uploaded under this job id. The job id is made by the app, so a
// retried call finds the job it already started instead of charging again.
export const startJob = onCall({ enforceAppCheck: true, region: "us-central1" }, async (req) => {
  const uid = req.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in first");
  const jobId = String(req.data?.jobId ?? "");
  if (!JOB_ID.test(jobId)) throw new HttpsError("invalid-argument", "Bad job id");
  let kit: Kit;
  try {
    kit = parseKit(req.data?.kit);
  } catch (e) {
    throw new HttpsError("invalid-argument", (e as Error).message);
  }
  const [meta] = await bucket().file(uploadPath(uid, jobId)).getMetadata().catch(() => [null]);
  if (!meta) throw new HttpsError("failed-precondition", "Upload the photo first");
  if (Number(meta.size) > MAX_UPLOAD_BYTES || !String(meta.contentType).startsWith("image/")) {
    throw new HttpsError("invalid-argument", "That photo can't be used");
  }

  const jobRef = db.collection("jobs").doc(jobId);
  const userRef = db.collection("users").doc(uid);
  const created = await db.runTransaction(async (tx) => {
    await refuseDeleted(tx, db, uid);
    const job = await tx.get(jobRef);
    if (job.exists) {
      if (job.get("uid") !== uid) throw new HttpsError("permission-denied", "Not your job");
      return false;
    }
    const user = await tx.get(userRef);
    if ((user.get("refusals") ?? 0) >= MAX_REFUSALS) throw new HttpsError("permission-denied", "Our AI is paused for this account");
    if ((user.get("credits") ?? 0) < 1) throw new HttpsError("resource-exhausted", "No credits left");
    tx.set(userRef, { credits: FieldValue.increment(-1) }, { merge: true });
    tx.set(jobRef, { uid, kit, status: "queued", createdAt: FieldValue.serverTimestamp() });
    return true;
  });
  if (created) await getFunctions().taskQueue("generateJob").enqueue({ jobId });
  return { jobId };
});

// Makes every image for one job. One attempt only: a retry would pay for the images twice. The credit is
// refunded only if nothing billable was made; a refusal by moderation also counts against the user.
export const generateJob = onTaskDispatched(
  {
    region: "us-central1",
    secrets: [OPENAI_API_KEY],
    timeoutSeconds: 1800,
    memory: "1GiB",
    retryConfig: { maxAttempts: 1 },
    rateLimits: { maxConcurrentDispatches: 5 },
  },
  async (req) => {
    const jobId = String(req.data?.jobId ?? "");
    const jobRef = db.collection("jobs").doc(jobId);
    const job = await db.runTransaction(async (tx) => {
      const snap = await tx.get(jobRef);
      if (!snap.exists || snap.get("status") !== "queued") return null;
      tx.update(jobRef, { status: "running" });
      return snap.data() as Job;
    });
    if (!job) return;
    const progress: Progress = { billed: false };
    let status: Status;
    try {
      const outputs = await generate(jobId, job, progress);
      await jobRef.update({ status: "done", outputs, finishedAt: FieldValue.serverTimestamp() });
      status = "done";
    } catch (e) {
      const refused = e instanceof Refusal;
      logger.error("Job failed", { jobId, refused, billed: progress.billed, error: String(e) });
      await fail(jobRef, job.uid, refused ? e.message : "Something went wrong making the images", !progress.billed, refused);
      status = "failed";
    } finally {
      // The photo is needed only while the images are made
      await bucket().file(uploadPath(job.uid, jobId)).delete({ ignoreNotFound: true });
    }
    await notify(job.uid, jobId, status);
  },
);

// The user's input or a made image was flagged: said to the user as is
class Refusal extends Error {}

// Whether the job has paid for any image yet, so a failure knows if it may refund
interface Progress {
  billed: boolean;
}

async function generate(jobId: string, job: Job, progress: Progress): Promise<Partial<Record<Slot, string>>> {
  const openai = new OpenAI({ apiKey: OPENAI_API_KEY.value() });
  const user = createHash("sha256").update(job.uid).digest("hex");
  const [photo] = await bucket().file(uploadPath(job.uid, jobId)).download();

  await screen(openai, [`${job.kit.subject}. Thrown at it: ${job.kit.thrown}`], [photo]);

  const made: Partial<Record<Slot, Buffer>> = {};
  for (const slot of slotsFor(job.kit)) {
    const prompt = promptFor(job.kit, slot);
    const common = {
      model: IMAGE_MODEL.value(),
      prompt,
      background: "transparent" as const,
      output_format: "png" as const,
      size: "1024x1024",
      quality: IMAGE_QUALITY.value() as "low" | "medium" | "high",
      safety_identifier: user,
    };
    const source = sourceOf(slot);
    const from = source === "photo" ? photo : source === "start" ? made.START : source === "parent" ? made[parentOf(slot)!] : null;
    const res = from
      ? await openai.images.edit({ ...common, image: await toFile(from, `${slot}.${imageType(from).split("/")[1]}`, { type: imageType(from) }) })
      : await openai.images.generate({ ...common, n: 1 });
    progress.billed = true;
    const b64 = res.data?.[0]?.b64_json;
    if (!b64) throw new Error(`No image for ${slot}`);
    made[slot] = Buffer.from(b64, "base64");
  }

  await screen(openai, [], Object.values(made) as Buffer[]);

  const outputs: Partial<Record<Slot, string>> = {};
  for (const [slot, png] of Object.entries(made) as [Slot, Buffer][]) {
    const path = resultPath(job.uid, jobId, slot);
    await bucket().file(path).save(png, { contentType: "image/png", resumable: false });
    outputs[slot] = path;
  }
  return outputs;
}

// OpenAI moderation over the user's words and photo, and over every made image
async function screen(openai: OpenAI, texts: string[], images: Buffer[]) {
  const input = [
    ...texts.map((text) => ({ type: "text" as const, text })),
    ...images.map((image) => ({ type: "image_url" as const, image_url: { url: `data:${imageType(image)};base64,${image.toString("base64")}` } })),
  ];
  // The moderation endpoint takes one image per request
  const batches = [input.filter((i) => i.type === "text"), ...input.filter((i) => i.type === "image_url").map((i) => [i])]
    .filter((b) => b.length > 0);
  for (const batch of batches) {
    const res = await openai.moderations.create({ model: "omni-moderation-latest", input: batch });
    if (res.results.some((r) => r.flagged)) throw new Refusal("This scene can't be made: the photo or words aren't allowed");
  }
}

// Marks the job failed. refund: nothing billable was made. refused: moderation said no, which counts
// toward MAX_REFUSALS. A job that already finished is left alone.
async function fail(jobRef: DocumentReference, uid: string, reason: string, refund: boolean, refused: boolean) {
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(jobRef);
    if (snap.get("status") === "done" || snap.get("status") === "failed") return;
    tx.update(jobRef, { status: "failed", error: reason, refunded: refund, finishedAt: FieldValue.serverTimestamp() });
    const changes: Record<string, FieldValue> = {};
    if (refund) changes.credits = FieldValue.increment(1);
    if (refused) changes.refusals = FieldValue.increment(1);
    if (Object.keys(changes).length) tx.set(db.collection("users").doc(uid), changes, { merge: true });
  });
}

// A data message to the user's phone; the app downloads the images itself
async function notify(uid: string, jobId: string, status: string, type = "job") {
  const token = (await db.collection("users").doc(uid).get()).get("fcmToken");
  if (typeof token !== "string") return;
  await getMessaging()
    .send({ token, data: { type, jobId, status }, android: { priority: "high" } })
    .catch((e) => logger.warn("Push failed", { jobId, error: String(e) }));
}

// Grants a credit pack bought in the app. Google Play is asked whether the purchase is real and whether it
// was made for this account (the app tags each purchase with accountTag(uid)); each purchase token is
// granted once, then consumed so the pack can be bought again.
export const redeemPurchase = onCall({ enforceAppCheck: true, region: "us-central1" }, async (req) => {
  const uid = req.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in first");
  const productId = String(req.data?.productId ?? "");
  const token = String(req.data?.purchaseToken ?? "");
  const credits = packCredits(parsePricing((await db.collection("config").doc("pricing").get()).data()), productId);
  if (!credits || !token) throw new HttpsError("invalid-argument", "Unknown purchase");

  const publisher = google.androidpublisher({
    version: "v3",
    auth: new google.auth.GoogleAuth({ scopes: ["https://www.googleapis.com/auth/androidpublisher"] }),
  });
  const { data } = await publisher.purchases.products.get({ packageName: PACKAGE_NAME, productId, token });
  // 0 = purchased
  if (data.purchaseState !== 0) throw new HttpsError("failed-precondition", "The purchase isn't complete");
  if (data.obfuscatedExternalAccountId !== accountTag(uid)) throw new HttpsError("permission-denied", "Not your purchase");

  const userRef = db.collection("users").doc(uid);
  const granted = await grantPurchase(db, uid, createHash("sha256").update(token).digest("hex"), { productId, credits, orderId: data.orderId ?? null });
  if (data.consumptionState === 0) {
    await publisher.purchases.products
      .consume({ packageName: PACKAGE_NAME, productId, token })
      .catch((e) => logger.warn("Consume failed; the app consumes it too", { error: String(e) }));
  }
  const balance = (await userRef.get()).get("credits") ?? 0;
  return { granted, credits: balance };
});

// Daily: takes the credits back for purchases Google Play voided (refunds, chargebacks). The balance
// may go negative, which blocks new jobs until more credits are bought.
export const revokeVoided = onSchedule({ schedule: "every day 04:00", region: "us-central1" }, async () => {
  const publisher = google.androidpublisher({
    version: "v3",
    auth: new google.auth.GoogleAuth({ scopes: ["https://www.googleapis.com/auth/androidpublisher"] }),
  });
  // Play keeps voided purchases for 30 days; look back a little over two days to cover a missed run
  const startTime = String(Date.now() - 3 * 24 * 3600 * 1000);
  let pageToken: string | undefined;
  let revoked = 0;
  do {
    const { data } = await publisher.purchases.voidedpurchases.list({ packageName: PACKAGE_NAME, startTime, token: pageToken });
    for (const voided of data.voidedPurchases ?? []) {
      if (!voided.purchaseToken) continue;
      revoked += await voidPurchase(db, createHash("sha256").update(voided.purchaseToken).digest("hex"));
    }
    pageToken = data.tokenPagination?.nextPageToken ?? undefined;
  } while (pageToken);
  logger.info("Revoked voided purchases", { revoked });
});

// Daily: removes photos, made images and jobs older than KEEP_DAYS. Nothing of the user's is kept longer.
export const cleanUp = onSchedule({ schedule: "every day 03:30", region: "us-central1" }, async () => {
  const cutoff = Timestamp.fromMillis(Date.now() - KEEP_DAYS * 24 * 3600 * 1000);
  const old = await db.collection("jobs").where("createdAt", "<", cutoff).limit(500).get();
  for (const job of old.docs) {
    const uid = job.get("uid");
    await bucket().deleteFiles({ prefix: `results/${uid}/${job.id}/` }).catch(() => undefined);
    await bucket().file(uploadPath(uid, job.id)).delete({ ignoreNotFound: true });
    await job.ref.delete();
  }
  logger.info("Cleaned up jobs", { count: old.size });
});

// Frame scenes. The callables never reach OpenAI, so they don't get the key.
function sceneDeps(ai?: Pick<Deps, "plan" | "image" | "flagged">): Deps {
  const noAi = async (): Promise<never> => {
    throw new Error("No OpenAI here");
  };
  return {
    db,
    bucket: bucket(),
    format: readFileSync(join(__dirname, "scene-format.md"), "utf8"),
    now: () => Date.now(),
    sleep: (ms) => new Promise((go) => setTimeout(go, ms)),
    enqueueScene: (data) => getFunctions().taskQueue("generateScene").enqueue(data),
    enqueueRedo: (data) => getFunctions().taskQueue("generateRedo").enqueue(data),
    plan: noAi,
    image: noAi,
    flagged: noAi,
    ...ai,
    notify: (uid, jobId, status) => notify(uid, jobId, status, "scene"),
  };
}

function sceneAi() {
  // maxRetries 0: the job does its own waiting, and must see every 429
  return openaiServices(new OpenAI({ apiKey: OPENAI_API_KEY.value(), maxRetries: 0 }), {
    planModel: PLAN_MODEL.value(),
    imageModel: IMAGE_MODEL.value(),
    imageQuality: IMAGE_QUALITY.value() as "low" | "medium" | "high",
  });
}

const signedIn = (uid?: string): string => {
  if (!uid) throw new HttpsError("unauthenticated", "Sign in first");
  return uid;
};

// The credit price for a frame count, shown before the user pays
export const sceneQuote = onCall({ enforceAppCheck: true, region: "us-central1" }, (req) => {
  const { frames, redo, ultra, jobId } = req.data ?? {};
  return quote(sceneDeps(), signedIn(req.auth?.uid), { frames, redo: redo === true, ultra: ultra === true, jobId });
});

// What the app offers. No sign-in: the shop shows before it.
export const ourAiOptions = onCall({ enforceAppCheck: true, region: "us-central1" }, () => options(sceneDeps()));

export const startSceneJob = onCall({ enforceAppCheck: true, region: "us-central1" }, (req) => startScene(sceneDeps(), signedIn(req.auth?.uid), req.data));

export const startRedo = onCall({ enforceAppCheck: true, region: "us-central1" }, (req) => beginRedo(sceneDeps(), signedIn(req.auth?.uid), req.data));

const SCENE_TASK = {
  region: "us-central1",
  secrets: [OPENAI_API_KEY],
  timeoutSeconds: 1800,
  memory: "2GiB" as const,
  // A retry could pay twice; a job that dies is failed and refunded by sweepScenes instead
  retryConfig: { maxAttempts: 1 },
  // OpenAI allows 20 pictures a minute on our tier, and each job makes 4 at a time
  rateLimits: { maxConcurrentDispatches: 3 },
};

export const generateScene = onTaskDispatched(SCENE_TASK, (req) => runScene(sceneDeps(sceneAi()), String(req.data?.jobId ?? ""), Number(req.data?.run)));

export const generateRedo = onTaskDispatched(SCENE_TASK, (req) => runRedo(sceneDeps(sceneAi()), String(req.data?.jobId ?? ""), String(req.data?.redoId ?? "")));

export const sweepScenes = onSchedule({ schedule: "every 30 minutes", region: "us-central1" }, async () => {
  logger.info("Swept scene jobs", { failed: await sweep(sceneDeps()) });
});

export const cleanUpScenes = onSchedule({ schedule: "every day 03:45", timeZone: "Asia/Kolkata", timeoutSeconds: 540, region: "us-central1" }, async () => {
  logger.info("Cleaned up scene jobs", { removed: await removeOldScenes(sceneDeps()) });
  logger.info("Swept deleted accounts", { swept: await sweepDeleted(accountDeps()) });
  logger.info("Cleaned up scene reports", { removed: await cleanUpReports({ db, now: () => Date.now() }) });
  logger.info("Cleaned up the market", { removed: await removeOldMarket(marketDeps()) });
});

// Someone reports a scene Our AI made. Works signed out; see reports.ts
export const reportScene = onCall({ enforceAppCheck: true, region: "us-central1" }, (req) => fileReport({ db, now: () => Date.now() }, req.auth?.uid, req.data));

const accountDeps = (): AccountDeps => ({
  db,
  bucket: bucket(),
  now: () => Date.now(),
  deleteUser: (uid) => getAuth().deleteUser(uid),
});

// Deletes the caller's account: everything under its uid except purchase records, then its sign-in. Safe to call again.
// A big account's folders take a while; the app waits as long
export const deleteAccount = onCall({ enforceAppCheck: true, region: "us-central1", timeoutSeconds: 300 }, (req) => removeAccount(accountDeps(), signedIn(req.auth?.uid)));

// The market: scenes people share. market.ts holds the logic; it loads sharp, so it is loaded when a function runs and
// never when this file loads (a native module that fails must not take the paid flow with it).
const market = () => import("./market");

// A push for the creator's phone. No token is fine. A token Google no longer knows is logged by class name only (the
// app saves a fresh one on its next start). Any other failure throws: notices are at-least-once, so the caller retries.
const DEAD_TOKEN = new Set(["messaging/registration-token-not-registered", "messaging/invalid-registration-token", "messaging/invalid-argument"]);
async function notifyMarket(uid: string, submissionId: string, status: string) {
  const token = (await db.collection("users").doc(uid).get()).get("fcmToken");
  if (typeof token !== "string") return;
  try {
    await getMessaging().send({ token, data: { kind: "market", submissionId, status }, android: { priority: "high" } });
  } catch (e) {
    const code = (e as { code?: unknown } | null)?.code;
    if (typeof code !== "string" || !DEAD_TOKEN.has(code)) throw e;
    logger.warn("Market push not delivered", { error: e instanceof Error ? e.name : "unknown" });
  }
}

// ai: only the functions that screen words or pictures get the OpenAI secret
function marketDeps(ai?: Pick<Deps, "flagged">): MarketDeps {
  return {
    db,
    bucket: bucket(),
    now: () => Date.now(),
    flagged:
      ai?.flagged ??
      (async () => {
        throw new Error("No OpenAI here");
      }),
    // No task id: the hourly sweep queues a stuck check again, and a fixed id would make the queue drop it
    enqueueCheck: (data) => getFunctions().taskQueue("checkSubmission").enqueue(data),
    notifyMarket,
  };
}

// Handles are screened, so this one gets the key
export const joinMarket = onCall({ enforceAppCheck: true, region: "us-central1", secrets: [OPENAI_API_KEY] }, async (req) =>
  (await market()).joinMarket(marketDeps(sceneAi()), signedIn(req.auth?.uid), req.data),
);

export const submitScene = onCall({ enforceAppCheck: true, region: "us-central1" }, async (req) =>
  (await market()).submitScene(marketDeps(), signedIn(req.auth?.uid), req.data),
);

export const withdrawListing = onCall({ enforceAppCheck: true, region: "us-central1" }, async (req) =>
  (await market()).withdrawListing(marketDeps(), signedIn(req.auth?.uid), req.data),
);

// Signed in or out
export const reportListing = onCall({ enforceAppCheck: true, region: "us-central1" }, (req) => addReport({ db, now: () => Date.now() }, req.data, req.auth?.uid));

// Checks one upload. Idempotent (each run writes its own folder), so the platform may retry it.
export const checkSubmission = onTaskDispatched(
  {
    region: "us-central1",
    secrets: [OPENAI_API_KEY],
    timeoutSeconds: 540,
    memory: "1GiB",
    retryConfig: { maxAttempts: 3 },
    rateLimits: { maxConcurrentDispatches: 5 },
  },
  async (req) => (await market()).checkSubmission(marketDeps(sceneAi()), String(req.data?.submissionId ?? "")),
);

// retry: a failed publish or notice runs again; both are safe to repeat
const WATCH = { region: "us-central1", retry: true, memory: "1GiB" as const, timeoutSeconds: 300 };

export const onSubmissionUpdated = onDocumentUpdated({ ...WATCH, document: "submissions/{id}" }, async (event) =>
  (await market()).onSubmissionChanged(marketDeps(), event.params.id, event.data?.before.data(), event.data?.after.data()),
);

export const onListingUpdated = onDocumentUpdated({ ...WATCH, document: "listings/{id}" }, async (event) =>
  (await market()).onListingChanged(marketDeps(), event.params.id, event.data?.before.data(), event.data?.after.data()),
);

// Hourly: a check that never finished is queued again after 30 minutes, and refused after a day
export const sweepMarket = onSchedule({ schedule: "every 60 minutes", timeZone: "Asia/Kolkata", timeoutSeconds: 540, region: "us-central1" }, async () => {
  await (await market()).sweepChecking(marketDeps(), Date.now());
});
