// Our AI: the paid path that makes a scene on the server. Frame scene jobs are sceneJobs.ts; this file wires them up.
// Credits come from Play credit packs through redeemPurchase; voided purchases take their credits back. Deleting an
// account is account.ts. The first release's stage-still jobs (startJob, generateJob) are gone; cleanUp still removes
// what they left in `jobs` and Storage, until the last of it is past KEEP_DAYS.

import { createHash } from "node:crypto";
import { readFileSync } from "node:fs";
import { join } from "node:path";
import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore, Timestamp } from "firebase-admin/firestore";
import { getFunctions } from "firebase-admin/functions";
import { getMessaging } from "firebase-admin/messaging";
import { getStorage } from "firebase-admin/storage";
import { logger } from "firebase-functions";
import { defineSecret, defineString } from "firebase-functions/params";
import { HttpsError, onCall, onRequest } from "firebase-functions/v2/https";
import { onDocumentCreated, onDocumentUpdated } from "firebase-functions/v2/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { onTaskDispatched } from "firebase-functions/v2/tasks";
import OpenAI from "openai";
import { runAdmin, verifiedAuth } from "./admin";
import { fileErrorOf, serveFile } from "./adminFile";
import { refuseUsedToken } from "./appCheck";
import { AccountDeps, deleteAccount as removeAccount, grantPurchase, refuseDeleted, sweepDeleted, voidPurchase } from "./account";
import type { MarketDeps } from "./market";
import { cleanUpMarket as removeOldMarket, reportListing as addReport } from "./marketCleanUp";
import { isRemoval } from "./marketIds";
import { countUse, rollUp } from "./marketUses";
import { openaiIdeas, openaiServices } from "./openaiDeps";
import { eachPage } from "./pages";
import { checkPurchase, isWarmUp, keepOnce, playFailure } from "./playPurchase";
import { packCredits, parsePricing } from "./pricing";
import { cleanUpFeedback, deleteThread, readReplies, replyArrived, sendMessage } from "./feedback";
import { isPermanentPushError } from "./pushErrors";
import { cleanUpReports, fileReport } from "./reports";
import { refreshIdeas } from "./sceneIdeas";
import { runSteps } from "./steps";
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
// A stage-still job's photo and images were deleted after this long
const KEEP_DAYS = 7;

const uploadPath = (uid: string, jobId: string) => `uploads/${uid}/${jobId}`;

// A data message to the user's phone; the app downloads the images itself
async function notify(uid: string, jobId: string, status: string, type = "job") {
  const token = (await db.collection("users").doc(uid).get()).get("fcmToken");
  // Empty: the app signed out of this account (Account.signOut)
  if (typeof token !== "string" || !token) return;
  await getMessaging()
    .send({ token, data: { type, jobId, status }, android: { priority: "high" } })
    .catch((e) => logger.warn("Push failed", { jobId, error: e instanceof Error ? e.name : "unknown", code: (e as { code?: unknown })?.code }));
}

// Loaded only here: googleapis costs about 130 MiB, and every function loads this file on a 256 MiB instance by default.
// Made once per instance with its token, since loading it takes seconds; a warm-up call makes it before a purchase.
const playPublisher = keepOnce(async () => {
  const { google } = await import("googleapis");
  const auth = new google.auth.GoogleAuth({ scopes: ["https://www.googleapis.com/auth/androidpublisher"] });
  await auth.getAccessToken();
  return google.androidpublisher({ version: "v3", auth });
});

// Grants a credit pack bought in the app. Google Play is asked whether the purchase is real and whether it
// was made for this account (the app tags each purchase with accountTag(uid)); each purchase token is
// granted once, then consumed so the pack can be bought again.
export const redeemPurchase = onCall({ enforceAppCheck: true, region: "us-central1", memory: "512MiB" }, async (req) => {
  const uid = req.auth?.uid;
  if (!uid) throw new HttpsError("unauthenticated", "Sign in first");
  // The shop opened: Firestore, googleapis and Play's token are readied now, so a grant takes about 2 s, not 13 cold
  if (isWarmUp(req.data)) {
    await Promise.all([db.collection("config").doc("pricing").get(), playPublisher()]);
    return { warm: true };
  }
  const productId = String(req.data?.productId ?? "");
  const token = String(req.data?.purchaseToken ?? "");
  const credits = packCredits(parsePricing((await db.collection("config").doc("pricing").get()).data()), productId);
  if (!credits || !token) throw new HttpsError("invalid-argument", "Unknown purchase");

  const publisher = await playPublisher();
  // Play's own error would be logged with the request URL, which holds the token; playFailure logs only its status
  const { data } = await publisher.purchases.products.get({ packageName: PACKAGE_NAME, productId, token }).catch((e) => {
    throw playFailure(e);
  });
  checkPurchase(data, productId, accountTag(uid));
  // purchaseType 0 is a licence tester's test purchase, which Play never charges. Only the Play Console's licence
  // testers can make one, and they get the credits, so the paid path can be tried end to end; the record says so.
  const test = data.purchaseType === 0;

  const userRef = db.collection("users").doc(uid);
  const granted = await grantPurchase(db, uid, createHash("sha256").update(token).digest("hex"), { productId, credits, orderId: data.orderId ?? null, ...(test ? { test: true } : {}) });
  if (data.consumptionState === 0) {
    await publisher.purchases.products
      .consume({ packageName: PACKAGE_NAME, productId, token })
      // Never String(e): Play's error holds the URL, and so the token
      .catch((e) => logger.warn("Consume failed; the app consumes it too", { error: e instanceof Error ? e.name : "unknown", status: typeof e?.status === "number" ? e.status : null }));
  }
  const balance = (await userRef.get()).get("credits") ?? 0;
  return { granted, credits: balance };
});

// Daily: takes the credits back for purchases Google Play voided (refunds, chargebacks). The balance
// may go negative, which blocks new jobs until more credits are bought.
export const revokeVoided = onSchedule({ schedule: "every day 04:00", region: "us-central1", memory: "512MiB" }, async () => {
  const publisher = await playPublisher();
  // Play keeps voided purchases for 30 days; all of them are read, so missed runs are covered (voiding twice does nothing)
  const startTime = String(Date.now() - 30 * 24 * 3600 * 1000);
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

// Daily: removes what the stage-still jobs left (photos, made images and jobs) once older than KEEP_DAYS. Nothing of
// the user's is kept longer. Once `jobs` is empty this can go, with its rule and account.ts's mention of it.
export const cleanUp = onSchedule({ schedule: "every day 03:30", timeoutSeconds: 540, region: "us-central1" }, async () => {
  const cutoff = Timestamp.fromMillis(Date.now() - KEEP_DAYS * 24 * 3600 * 1000);
  let count = 0;
  await eachPage(db.collection("jobs").where("createdAt", "<", cutoff), async (docs) => {
    for (const job of docs) {
      const uid = job.get("uid");
      await bucket().deleteFiles({ prefix: `results/${uid}/${job.id}/` }).catch(() => undefined);
      await bucket().file(uploadPath(uid, job.id)).delete({ ignoreNotFound: true });
      await job.ref.delete();
      count++;
    }
  }, 480_000);
  logger.info("Cleaned up jobs", { count });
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

export const sweepScenes = onSchedule({ schedule: "every 30 minutes", timeoutSeconds: 540, region: "us-central1" }, async () => {
  logger.info("Swept scene jobs", { failed: await sweep(sceneDeps()) });
});

export const cleanUpScenes = onSchedule({ schedule: "every day 03:45", timeZone: "Asia/Kolkata", timeoutSeconds: 540, region: "us-central1" }, async () => {
  // One step failing leaves the rest to run; see steps.ts
  await runSteps([
    ["scene jobs", async () => logger.info("Cleaned up scene jobs", { removed: await removeOldScenes(sceneDeps()) })],
    ["deleted accounts", async () => logger.info("Swept deleted accounts", { swept: await sweepDeleted(accountDeps()) })],
    ["scene reports", async () => logger.info("Cleaned up scene reports", { removed: await cleanUpReports({ db, now: () => Date.now() }) })],
    ["feedback", async () => logger.info("Cleaned up feedback", { removed: await cleanUpFeedback({ db, now: () => Date.now() }) })],
    // Logs its own count
    ["market", async () => void (await removeOldMarket(marketDeps()))],
  ]);
});

// The ideas the app offers under the words field, in config/sceneIdeas. See sceneIdeas.ts
export const refreshSceneIdeas = onSchedule(
  { schedule: "every day 04:30", timeZone: "Asia/Kolkata", timeoutSeconds: 540, region: "us-central1", secrets: [OPENAI_API_KEY] },
  async () => {
    const openai = new OpenAI({ apiKey: OPENAI_API_KEY.value() });
    const flagged = openaiServices(openai, { planModel: PLAN_MODEL.value(), imageModel: IMAGE_MODEL.value(), imageQuality: "medium" }).flagged;
    const doc = db.collection("config").doc("sceneIdeas");
    const written = await refreshIdeas({
      read: async () => (await doc.get()).data(),
      write: async (ideas) => { await doc.set(ideas); },
      ask: openaiIdeas(openai, PLAN_MODEL.value()),
      flagged: (text) => flagged({ text }),
      now: () => Date.now(),
    });
    if (written) logger.info("Refreshed scene ideas", { written });
    else logger.warn("Too few scene ideas came back; kept the old ones");
  },
);

// Someone reports a scene Our AI made. Works signed out; see reports.ts
// consumeAppCheckToken: anyone may call these signed out, so each App Check token works once (the app asks for
// limited-use tokens here), and a token lifted from a real phone can't be replayed in a loop. The platform only marks a
// used token, so each of these refuses it itself (appCheck.ts).
export const reportScene = onCall({ enforceAppCheck: true, consumeAppCheckToken: true, region: "us-central1" }, (req) => {
  refuseUsedToken(req.app);
  return fileReport({ db, now: () => Date.now() }, req.auth?.uid, req.data);
});

// The admin website's one door (admin.ts). No App Check: the site is signed in with an account that has the admin claim.
// The dev server's origin is allowed only in the emulator.
const ADMIN_ORIGINS = [
  "https://doompet-admin.web.app",
  "https://doompet-admin.firebaseapp.com",
  ...(process.env.FUNCTIONS_EMULATOR === "true" ? ["http://127.0.0.1:5195"] : []),
];
// The ID token is verified again with revocation checked, so removing an admin takes effect at once.
export const admin = onCall({ region: "us-central1", cors: ADMIN_ORIGINS }, async (req) =>
  runAdmin(
    { db, bucket: bucket(), now: () => Date.now() },
    await verifiedAuth(req.rawRequest.headers.authorization, (t) => getAuth().verifyIdToken(t, true) as unknown as Promise<Record<string, unknown>>),
    req.data,
  ));

// A reviewer's scene files (packs and stills), streamed with the same revoked-token check. adminFile.ts has the rules.
export const adminFile = onRequest({ region: "us-central1", cors: ADMIN_ORIGINS }, async (req, res) => {
  if (req.method !== "GET") {
    res.set("Allow", "GET").status(405).end();
    return;
  }
  try {
    const answer = await serveFile(
      { bucket: bucket(), verify: (t) => getAuth().verifyIdToken(t, true) as unknown as Promise<Record<string, unknown>> },
      req.headers.authorization,
      req.query.path,
    );
    res.set({ "Cache-Control": "private, no-store", "X-Content-Type-Options": "nosniff" });
    if (answer.status !== 200) {
      res.status(answer.status).end();
      return;
    }
    res.status(200).set("Content-Type", answer.type);
    answer.stream.on("error", (e) => {
      logger.error("adminFile", { error: fileErrorOf(e) });
      res.destroy();
    });
    answer.stream.pipe(res);
  } catch (e) {
    logger.error("adminFile", { error: fileErrorOf(e) });
    res.status(500).end();
  }
});

// Talk to DoomPet: feedback without an account, by a thread id and secret the phone makes. Never reads req.auth; see
// feedback.ts. Only sending spends an App Check token, as reportScene.
export const sendFeedback = onCall({ enforceAppCheck: true, consumeAppCheckToken: true, region: "us-central1" }, (req) => {
  refuseUsedToken(req.app);
  return sendMessage({ db, now: () => Date.now() }, req.data);
});
export const readFeedback = onCall({ enforceAppCheck: true, region: "us-central1" }, (req) => readReplies({ db, now: () => Date.now() }, req.data));
export const deleteFeedback = onCall({ enforceAppCheck: true, region: "us-central1" }, (req) => deleteThread({ db, now: () => Date.now() }, req.data));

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

// A push for the creator's phone. No token is fine. A token that can't be delivered to is logged by class name only (the
// app saves a fresh one on its next start). A passing failure throws: notices are at-least-once, so the caller retries.
async function notifyMarket(uid: string, submissionId: string, status: string) {
  const token = (await db.collection("users").doc(uid).get()).get("fcmToken");
  // Empty: the app signed out of this account (Account.signOut)
  if (typeof token !== "string" || !token) return;
  try {
    await getMessaging().send({ token, data: { kind: "market", submissionId, status }, android: { priority: "high" } });
  } catch (e) {
    if (!isPermanentPushError(e)) throw e;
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

// Signed in or out; one use per App Check token, as reportScene
export const reportListing = onCall({ enforceAppCheck: true, consumeAppCheckToken: true, region: "us-central1" }, (req) => {
  refuseUsedToken(req.app);
  return addReport({ db, now: () => Date.now() }, req.data, req.auth?.uid);
});

// Counts one use of a live scene, for the market's sorts; signed in or out, one use per App Check token
export const countListingUse = onCall({ enforceAppCheck: true, consumeAppCheckToken: true, region: "us-central1" }, (req) => {
  refuseUsedToken(req.app);
  return countUse({ db, now: () => Date.now() }, req.data);
});

// Puts each listing's use stats on the listing every hour
export const rollUpUses = onSchedule({ schedule: "every 60 minutes", region: "us-central1", timeoutSeconds: 300 }, async () => {
  await rollUp({ db, now: () => Date.now() });
});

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

// A reply written by the admin website reaches the phone. Data only: the reply's text never goes through FCM.
export const onFeedbackMessage = onDocumentCreated({ ...WATCH, memory: "256MiB", document: "feedback/{threadId}/messages/{messageId}" }, (event) =>
  replyArrived(
    {
      db,
      now: () => Date.now(),
      push: async (token, threadId) => {
        await getMessaging().send({ token, data: { kind: "feedback", threadId }, android: { priority: "high" } });
      },
      dropToken: async (threadId) => {
        await db.collection("feedback").doc(threadId).update({ pushToken: null });
      },
    },
    event.params.threadId,
    event.data?.data() ?? {},
  ),
);

export const onListingUpdated = onDocumentUpdated({ ...WATCH, document: "listings/{id}" }, async (event) => {
  const before = event.data?.before.data(), after = event.data?.after.data();
  // The hourly roll-up writes every live listing; only a removal needs the market module (and its image library)
  if (!isRemoval(before, after)) return;
  await (await market()).onListingChanged(marketDeps(), event.params.id, before, after);
});

// Hourly: a check that never finished is queued again after 30 minutes, and refused after a day
export const sweepMarket = onSchedule({ schedule: "every 60 minutes", timeZone: "Asia/Kolkata", timeoutSeconds: 540, region: "us-central1" }, async () => {
  await (await market()).sweepChecking(marketDeps(), Date.now());
});
