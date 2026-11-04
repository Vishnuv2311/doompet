import { randomUUID } from "node:crypto";
import { getApps, initializeApp } from "firebase-admin/app";
import { Firestore, getFirestore } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import sharp from "sharp";
import { Deps, runRedo, runScene, startScene } from "../../sceneJobs";
import { goodPlan } from "../planFixture";

if (!getApps().length) initializeApp({ projectId: "demo-doompet", storageBucket: "demo-doompet.appspot.com" });
export const db: Firestore = getFirestore();
export const bucket = getStorage().bucket();

const svg = (body: string) => Buffer.from(`<svg width="256" height="256">${body}</svg>`);
export const png = (x = 90, y = 90): Promise<Buffer> => sharp(svg(`<rect x="${x}" y="${y}" width="80" height="80" fill="#c42"/>`)).png().toBuffer();
// A picture the fake otherwise never returns, to tell a remade frame from the old one
export const repainted = (): Promise<Buffer> => sharp(svg('<rect x="90" y="90" width="80" height="80" fill="#2a7"/>')).png().toBuffer();
// An opaque background where a clear one should be
export const patchy = (): Promise<Buffer> => sharp(svg('<rect width="256" height="256" fill="#fff"/>')).png().toBuffer();

// A sheet with one figure in each cell, sized like png()'s after the fit, leaving out the cells in `missing`
export function sheetPng(grid: number, missing: number[] = []): Promise<Buffer> {
  const side = 1024 / grid;
  const figure = (80 / 256) * 0.87 * side;
  const rects = Array.from({ length: grid * grid }, (_, i) => i)
    .filter((i) => !missing.includes(i))
    .map((i) => `<rect x="${(i % grid) * side + (side - figure) / 2}" y="${Math.floor(i / grid) * side + (side - figure) / 2}" width="${figure}" height="${figure}" fill="#c42"/>`);
  return sharp(Buffer.from(`<svg width="1024" height="1024">${rects.join("")}</svg>`)).png().toBuffer();
}

const sheetGrid = (prompt: string) => (prompt.startsWith("The given image is a sprite sheet") ? Number(/(\d) columns/.exec(prompt)![1]) : null);

export interface ImageCall {
  prompt: string;
  sources: Buffer[];
  uid: string;
}

// Deps with a fake OpenAI and a clock that sleeps move. A test overrides any field to script a failure.
export function fakeDeps() {
  const imageCalls: ImageCall[] = [];
  const planCalls: string[] = [];
  const sleeps: number[] = [];
  const scenes: { jobId: string; run: number }[] = [];
  const redos: { jobId: string; redoId: string }[] = [];
  const notes: { uid: string; jobId: string; status: string }[] = [];
  const state = { now: Date.parse("2026-11-01T00:00:00Z") };
  const deps: Deps = {
    db,
    bucket,
    format: "FORMAT",
    now: () => state.now,
    sleep: async (ms) => {
      sleeps.push(ms);
      state.now += ms;
    },
    enqueueScene: async (data) => {
      scenes.push(data);
    },
    enqueueRedo: async (data) => {
      redos.push(data);
    },
    plan: async (_instructions, input) => {
      planCalls.push(input);
      return goodPlan(Number(/using (\d+) frames/.exec(input)![1]));
    },
    image: async (req) => {
      imageCalls.push(req);
      const grid = sheetGrid(req.prompt);
      return grid === null ? png() : sheetPng(grid);
    },
    flagged: async () => false,
    notify: async (uid, jobId, status) => {
      notes.push({ uid, jobId, status });
    },
  };
  return { deps, imageCalls, planCalls, sleeps, scenes, redos, notes, state };
}

export type Fake = ReturnType<typeof fakeDeps>;

// The database, with every transaction first passing through a test's hook: to lose a race, or to land late
export function hookedDb(before: (call: number) => Promise<void>): Firestore {
  let call = 0;
  return new Proxy(db, {
    get(target, name) {
      if (name === "runTransaction") {
        return async (run: never, options: never) => {
          await before(++call);
          return target.runTransaction(run, options);
        };
      }
      const value = Reflect.get(target, name);
      return typeof value === "function" ? value.bind(target) : value;
    },
  });
}

// What Firestore throws when a transaction keeps losing to other writers
export const aborted = () => Object.assign(new Error("10 ABORTED: Transaction lock timeout"), { code: 10 });

export const setRate = (rate: unknown) =>
  db.collection("config").doc("pricing").set({ creditsPerFrame: rate, creditsPerSheetFrame: rate, creditsPerRedoFrame: rate, frameStops: [10, 20, 30], defaultFrames: 20 });

export async function newUser(credits: number, extra: Record<string, unknown> = {}): Promise<string> {
  const uid = `user-${randomUUID()}`;
  await db.collection("users").doc(uid).set({ credits, ...extra });
  return uid;
}

export const userOf = async (uid: string) => (await db.collection("users").doc(uid).get()).data()!;
export const jobOf = async (jobId: string) => (await db.collection("sceneJobs").doc(jobId).get()).data()!;
export const dataFiles = async (uid: string, jobId: string) => (await bucket.getFiles({ prefix: `sceneData/${uid}/${jobId}/` }))[0].map((f) => f.name);
export const fileExists = async (path: string) => (await bucket.file(path).exists())[0];

export async function uploadPhoto(uid: string, jobId: string, bytes: Buffer, contentType = "image/png") {
  await bucket.file(`uploads/${uid}/${jobId}`).save(bytes, { contentType, resumable: false });
}

// A market submission's pack, where the app uploads it
export async function uploadPack(uid: string, submissionId: string, bytes: Uint8Array) {
  await bucket.file(`submissions/${uid}/${submissionId}.doompet`).save(Buffer.from(bytes), { contentType: "application/octet-stream", resumable: false });
}

// Storage that fails every Nth read, write, copy or list once, like a network blip
export function flakyBucket(every: number): { bucket: Deps["bucket"]; blips: () => number } {
  let calls = 0;
  let blips = 0;
  const blip = () => {
    if (++calls % every === 0) {
      blips++;
      throw Object.assign(new Error("socket hang up"), { name: "FetchError" });
    }
  };
  const guard = <T extends object>(target: T, methods: string[]): T =>
    new Proxy(target, {
      get(obj, prop) {
        const value = Reflect.get(obj, prop);
        if (typeof value !== "function") return value;
        return (...args: unknown[]) => {
          if (methods.includes(String(prop))) {
            try {
              blip();
            } catch (e) {
              return Promise.reject(e);
            }
          }
          return value.apply(obj, args);
        };
      },
    });
  const flaky = new Proxy(bucket, {
    get(obj, prop) {
      if (prop === "file") return (name: string) => guard(bucket.file(name), ["save", "download", "copy", "exists"]);
      if (prop === "getFiles") return (...args: Parameters<typeof bucket.getFiles>) => guard(obj, ["getFiles"]).getFiles(...args);
      const value = Reflect.get(obj, prop);
      return typeof value === "function" ? value.bind(obj) : value;
    },
  });
  return { bucket: flaky, blips: () => blips };
}

// A scene that was made at 0.1 credits a frame, ready for redos
export async function madeScene(frames = 8, balance = 100) {
  await setRate(0.1);
  const fake = fakeDeps();
  const uid = await newUser(balance);
  const jobId = randomUUID();
  await startScene(fake.deps, uid, { jobId, description: "a pigeon", style: "CARTOON", frames, hasPhoto: false, credits: Math.ceil(frames * 0.1), ultra: true });
  await drain(fake);
  fake.imageCalls.length = 0;
  fake.planCalls.length = 0;
  fake.notes.length = 0;
  return { fake, uid, jobId, credits: (await userOf(uid)).credits as number };
}

export const START_PRICES = { creditsPerSheetFrame: 0.05, creditsPerFrame: 0.2, creditsPerRedoFrame: 0.2, freeFixFrames: 3 };
export const setPricing = (settings: Record<string, unknown>) => db.collection("config").doc("pricing").set(settings);

// A scene made from sheets at the starting prices (8 frames: 1 credit), ready for redos
export async function sheetScene(frames = 8, balance = 100, prices: Record<string, unknown> = START_PRICES) {
  await setPricing(prices);
  const fake = fakeDeps();
  const uid = await newUser(balance);
  const jobId = randomUUID();
  await startScene(fake.deps, uid, { jobId, description: "a pigeon", style: "CARTOON", frames, hasPhoto: false, credits: Math.ceil(frames * 0.05) });
  await drain(fake);
  fake.imageCalls.length = 0;
  fake.planCalls.length = 0;
  fake.notes.length = 0;
  return { fake, uid, jobId, credits: (await userOf(uid)).credits as number };
}

// Runs what was queued until nothing is left, like the task queue would
export async function drain(fake: Fake) {
  for (;;) {
    const scene = fake.scenes.shift();
    if (scene) {
      await runScene(fake.deps, scene.jobId, scene.run);
      continue;
    }
    const redo = fake.redos.shift();
    if (redo) {
      await runRedo(fake.deps, redo.jobId, redo.redoId);
      continue;
    }
    return;
  }
}
