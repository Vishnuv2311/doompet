// The market's housekeeping: reports, the daily clean-up and deleting an account's part of the market. Logs carry
// counts and error class names only, never anything a user wrote.

import { DocumentReference, FieldValue, Firestore, Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { HttpsError } from "firebase-functions/v2/https";
import type { MarketDeps } from "./market";
import { BATCH, checkedFolder, creatorId, MAX_ID, uploadFile } from "./marketIds";
import { eachPage } from "./pages";
import { MAX_ANON_REPORTS, REASONS } from "./reports";

export const KEEP_MS = 30 * 24 * 3600_000;

// Adds a report to the listing's tally. Works signed out and acts on nothing: a person reads the tally. Only a live
// listing can be reported. A signed-in user counts once per listing (marketReports/{id}/by/{uid}, which no client
// can read); a signed-out report is tallied apart in anonCount / anonReasons, for a person to weigh lower. Anyone can
// send those, so they stop at MAX_ANON_REPORTS and set lastAt only on a new report: a loop can't keep one alive.
export async function reportListing(deps: { db: Firestore; now(): number }, raw: unknown, uid?: string): Promise<{ reported: true }> {
  const { listingId, reason } = (typeof raw === "object" && raw !== null ? raw : {}) as { listingId?: unknown; reason?: unknown };
  if (typeof listingId !== "string" || listingId.length < 1 || listingId.length > MAX_ID || listingId.includes("/")) throw new HttpsError("invalid-argument", "Bad listing");
  if (typeof reason !== "string" || !REASONS.has(reason)) throw new HttpsError("invalid-argument", "Bad reason");
  const { db } = deps;
  const report = db.collection("marketReports").doc(listingId);
  const by = uid ? report.collection("by").doc(uid) : null;
  await db.runTransaction(async (tx) => {
    const listing = await tx.get(db.collection("listings").doc(listingId));
    if (!listing.exists || listing.get("status") !== "live") throw new HttpsError("not-found", "That scene isn't in the market");
    const at = Timestamp.fromMillis(deps.now());
    if (by) {
      if ((await tx.get(by)).exists) return;
      tx.set(by, { uid, reason, at });
      tx.set(report, { count: FieldValue.increment(1), reasons: { [reason]: FieldValue.increment(1) }, lastAt: at }, { merge: true });
    } else {
      const tally = await tx.get(report);
      if ((tally.get("anonCount") ?? 0) >= MAX_ANON_REPORTS) return;
      tx.set(report, { anonCount: FieldValue.increment(1), anonReasons: { [reason]: FieldValue.increment(1) }, ...(tally.exists ? {} : { lastAt: at }) }, { merge: true });
    }
  });
  return { reported: true };
}

type Store = Pick<MarketDeps, "db" | "bucket">;

async function deleteAll(db: Firestore, refs: DocumentReference[]): Promise<void> {
  for (let i = 0; i < refs.length; i += BATCH) {
    const batch = db.batch();
    for (const r of refs.slice(i, i + BATCH)) batch.delete(r);
    await batch.commit();
  }
}

// Everything the market keeps about one listing except the listing document itself
async function deleteListingData(deps: Store, id: string): Promise<void> {
  const { db, bucket } = deps;
  await bucket.deleteFiles({ prefix: `market/${id}/` });
  const frames = await db.collection("listingFrames").where("listingId", "==", id).get();
  await deleteAll(db, [...frames.docs.map((d) => d.ref), db.collection("listingRevisions").doc(id)]);
  // The report's per-user marks go with it
  await db.recursiveDelete(db.collection("marketReports").doc(id));
}

// The checked copies and the upload of every submission that made this listing
async function deleteSubmissionFiles(deps: Store, listingId: string): Promise<void> {
  const subs = await deps.db.collection("submissions").where("listingId", "==", listingId).get();
  for (const s of subs.docs) {
    const uid = s.get("uid");
    // A scene still on its way to the market (a replacement waiting for a fix, say) keeps its files
    if (typeof uid !== "string" || ["checking", "waiting", "approved"].includes(s.get("status"))) continue;
    await deps.bucket.deleteFiles({ prefix: checkedFolder(uid, s.id) });
    await deps.bucket.file(uploadFile(uid, s.id)).delete({ ignoreNotFound: true });
  }
}

const DAY_MS = 24 * 3600_000;
const uploadName = /^submissions\/[^/]+\/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\.doompet$/;
const revisionOf = /^market\/([^/]+)\/r(\d+)(?:\.doompet|\/)/;
type Page = [{ name: string; metadata: { updated?: string; timeCreated?: string } }[], { pageToken?: string } | null];

// Daily. Returns how much it removed (submissions, listings, revision files and reports).
//  - A refused submission goes with all its files 30 days after it was made.
//  - A removed or withdrawn listing has already lost its files (takedown); 30 days after `goneAt` its frames, reports and revision counter. The
//    listing document stays as the record, with `cleanedAt`. (`goneAt` is replaced by `cleanedAt` once done.)
//  - A live listing keeps its current revision. Files of any other revision go once 30 days old: reservations that
//    never published, refused replacements, and replaced revisions. A listing that doesn't exist counts as having none.
//  - A report goes 30 days after its last one.
//  - An upload more than a day old with no submission goes.
export async function cleanUpMarket(deps: MarketDeps): Promise<number> {
  const { db, bucket } = deps;
  const cutoff = Timestamp.fromMillis(deps.now() - KEEP_MS);
  let removed = 0;
  // One step failing leaves the others to run; it is tried again tomorrow
  const step = async (what: string, run: () => Promise<number>) => {
    try {
      removed += await run();
    } catch (e) {
      logger.warn("A market clean-up step failed", { what, error: e instanceof Error ? e.name : "unknown" });
    }
  };

  await step("submissions", async () => {
    let count = 0;
    await eachPage(db.collection("submissions").where("status", "==", "refused").where("at", "<=", cutoff), async (docs) => {
      for (const s of docs) {
        const uid = s.get("uid");
        // A crashed check can leave run folders the document doesn't name, so the whole folder goes
        if (typeof uid === "string") {
          await bucket.deleteFiles({ prefix: checkedFolder(uid, s.id) });
          await bucket.file(uploadFile(uid, s.id)).delete({ ignoreNotFound: true });
        }
        await s.ref.delete();
        count++;
      }
    });
    return count;
  });

  await step("gone listings", async () => {
    let count = 0;
    // goneAt is dropped when a listing is cleaned, so a cleaned one leaves this query
    await eachPage(db.collection("listings").where("goneAt", "<=", cutoff), async (docs) => {
      for (const l of docs) {
        if (l.get("status") === "live") continue;
        try {
          await deleteListingData(deps, l.id);
          await deleteSubmissionFiles(deps, l.id);
          await l.ref.update({ cleanedAt: Timestamp.fromMillis(deps.now()), goneAt: FieldValue.delete() });
          count++;
        } catch (e) {
          logger.warn("Cleaning a gone listing failed", { listing: l.id, error: e instanceof Error ? e.name : "unknown" });
        }
      }
    });
    return count;
  });

  await step("old revisions", async () => {
    // One pass over market/ in pages, keeping the files that are old enough, by listing
    const stale = new Map<string, { name: string; revision: number }[]>();
    let token: string | undefined;
    do {
      const [files, next] = (await bucket.getFiles({ prefix: "market/", autoPaginate: false, maxResults: 1000, pageToken: token })) as unknown as Page;
      for (const f of files) {
        const m = revisionOf.exec(f.name);
        const when = Date.parse(f.metadata.updated ?? f.metadata.timeCreated ?? "");
        if (!m || !Number.isFinite(when) || when > cutoff.toMillis()) continue;
        const list = stale.get(m[1]) ?? [];
        list.push({ name: f.name, revision: Number(m[2]) });
        stale.set(m[1], list);
      }
      token = next?.pageToken;
    } while (token);
    let count = 0;
    const ids = [...stale.keys()];
    for (let i = 0; i < ids.length; i += BATCH) {
      const listings = await db.getAll(...ids.slice(i, i + BATCH).map((id) => db.collection("listings").doc(id)));
      for (const l of listings) {
        // Removed and withdrawn listings go whole, by their own date
        if (l.exists && l.get("status") !== "live") continue;
        const current = l.get("revision");
        for (const f of stale.get(l.id)!) {
          if (l.exists && (typeof current !== "number" || f.revision === current)) continue;
          await bucket.file(f.name).delete({ ignoreNotFound: true });
          count++;
        }
      }
    }
    return count;
  });

  await step("orphan uploads", async () => {
    // An upload whose submit never came. Anything under a day old may still be on its way.
    const limit = deps.now() - DAY_MS;
    let count = 0;
    let token: string | undefined;
    do {
      const [files, next] = (await bucket.getFiles({ prefix: "submissions/", autoPaginate: false, maxResults: 1000, pageToken: token })) as unknown as Page;
      const old = files.flatMap((f) => {
        const m = uploadName.exec(f.name);
        const when = Date.parse(f.metadata.updated ?? f.metadata.timeCreated ?? "");
        return m && Number.isFinite(when) && when <= limit ? [{ name: f.name, id: m[1] }] : [];
      });
      for (let i = 0; i < old.length; i += BATCH) {
        const chunk = old.slice(i, i + BATCH);
        const subs = await db.getAll(...chunk.map((u) => db.collection("submissions").doc(u.id)));
        for (const [n, sub] of subs.entries()) {
          if (sub.exists) continue;
          await bucket.file(chunk[n].name).delete({ ignoreNotFound: true });
          count++;
        }
      }
      token = next?.pageToken;
    } while (token);
    return count;
  });

  await step("reports", async () => {
    let count = 0;
    await eachPage(db.collection("marketReports").where("lastAt", "<=", cutoff), async (docs) => {
      for (const r of docs) await db.recursiveDelete(r.ref);
      count += docs.length;
    });
    return count;
  });

  logger.info("Cleaned up the market", { removed });
  return removed;
}

// Everything the market holds for one account, in an order that a call cut off anywhere can simply be made again:
// the listings come down first and go with their files, then the submissions, and the handles last, because freeing a
// handle while a listing still shows it would let someone else pass as the creator. Handles are found by their
// owner, not through users/{uid}, which a sweep may find already gone.
export async function deleteMarketAccount(deps: Store, uid: string): Promise<void> {
  const { db, bucket } = deps;
  const creator = creatorId(uid);

  const listings = await db.collection("listings").where("creator", "==", creator).get();
  // Taken down first: a withdrawn listing is out of the market while its files are deleted
  for (let i = 0; i < listings.docs.length; i += BATCH) {
    const batch = db.batch();
    for (const l of listings.docs.slice(i, i + BATCH)) if (l.get("status") === "live") batch.update(l.ref, { status: "withdrawn" });
    await batch.commit();
  }
  const ids = new Set(listings.docs.map((l) => l.id));
  // A publish that was cut off can leave files and a counter for a listing that was never made
  const subs = await db.collection("submissions").where("uid", "==", uid).get();
  for (const s of subs.docs) {
    const id = s.get("listingId");
    if (typeof id !== "string" || id.length < 1 || id.length > MAX_ID || id.includes("/") || ids.has(id)) continue;
    if (!(await db.collection("listings").doc(id).get()).exists) ids.add(id);
  }
  for (const id of ids) await deleteListingData(deps, id);
  const frames = await db.collection("listingFrames").where("creator", "==", creator).get();
  await deleteAll(db, [...frames.docs.map((d) => d.ref), ...listings.docs.map((l) => l.ref)]);

  for (;;) {
    const page = await db.collection("submissions").where("uid", "==", uid).limit(BATCH).get();
    await deleteAll(db, page.docs.map((d) => d.ref));
    if (page.size < BATCH) break;
  }
  await bucket.deleteFiles({ prefix: `submissions/${uid}/` });

  // This user's marks on other listings' reports (the tallies stay)
  const marks = await db.collectionGroup("by").where("uid", "==", uid).get();
  await deleteAll(db, marks.docs.map((d) => d.ref));

  const handles = await db.collection("handles").where("uid", "==", uid).get();
  await deleteAll(db, handles.docs.map((d) => d.ref));
}
