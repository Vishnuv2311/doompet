// Deleting an account: everything the server keeps under a uid goes, except purchase records, which are the record
// of sales (the privacy policy says so). A scene still being made stops when its job document goes, and isn't
// refunded. A frame it saved just before noticing can still land in Storage, so a tombstone lets the daily clean-up
// sweep the account once more an hour later. While the tombstone stands, a sign-in token issued before the deletion
// (valid for up to an hour, perhaps on another phone) can't buy credits or start a job: every call that charges or
// grants credits checks it in the same transaction. No client rule matches deletedAccounts.

import { FieldValue, Firestore, Timestamp, Transaction } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import { HttpsError } from "firebase-functions/v2/https";
import { deleteMarketAccount } from "./marketCleanUp";
import { eachPage, PAGE_BUDGET_MS } from "./pages";
import type { Deps } from "./sceneJobs";

export interface AccountDeps extends Pick<Deps, "db" | "bucket" | "now"> {
  deleteUser(uid: string): Promise<void>;
}

// How long after a deletion the account is swept again: longer than a running job takes to notice
export const SWEEP_AFTER_MS = 60 * 60_000;
const BATCH = 500;
// Deleted accounts the sweep takes a page at a time
const SWEEP_PAGE = 50;

const tombstone = (db: Firestore, uid: string) => db.collection("deletedAccounts").doc(uid);
const prefixes = (uid: string) => [`uploads/${uid}/`, `results/${uid}/`, `sceneData/${uid}/`, `submissions/${uid}/`];

// The first read of a transaction that charges or grants credits. The deletion writes its tombstone before it looks
// for jobs, so either this sees the tombstone, or the job it writes is there for the deletion to find.
export async function refuseDeleted(tx: Transaction, db: Firestore, uid: string): Promise<void> {
  if ((await tx.get(tombstone(db, uid))).exists) throw new HttpsError("unauthenticated", "Sign in first");
}

async function deleteFolders(deps: AccountDeps, uid: string) {
  for (const prefix of prefixes(uid)) await deps.bucket.deleteFiles({ prefix });
}

// Every document in the collection with this uid, a batch at a time. Returns how many went.
async function deleteOwned(deps: AccountDeps, collection: string, uid: string): Promise<number> {
  let count = 0;
  for (;;) {
    const page = await deps.db.collection(collection).where("uid", "==", uid).limit(BATCH).get();
    if (page.empty) return count;
    const batch = deps.db.batch();
    for (const doc of page.docs) batch.delete(doc.ref);
    await batch.commit();
    count += page.size;
    if (page.size < BATCH) return count;
  }
}

// The account's reports, with the `by` marks under them (a batch delete would leave those behind)
async function deleteReports(deps: AccountDeps, uid: string): Promise<void> {
  for (;;) {
    const page = await deps.db.collection("sceneReports").where("uid", "==", uid).limit(BATCH).get();
    for (const doc of page.docs) await deps.db.recursiveDelete(doc.ref);
    if (page.size < BATCH) return;
  }
}

async function deleteSignIn(deps: AccountDeps, uid: string) {
  try {
    await deps.deleteUser(uid);
  } catch (e) {
    // Already gone: an earlier call got this far
    if ((e as { code?: unknown }).code !== "auth/user-not-found") throw e;
  }
}

// In this order, so a call cut off anywhere can simply be made again. The jobs go before the user document: that
// stops a running one, and a job that fails after it finds no job to refund, so it can't bring the user back.
export async function deleteAccount(deps: AccountDeps, uid: string): Promise<{ deleted: true }> {
  // A retry moves the time later, which only delays the sweep
  await tombstone(deps.db, uid).set({ at: Timestamp.fromMillis(deps.now()) });
  const scenes = await deleteOwned(deps, "sceneJobs", uid);
  const jobs = await deleteOwned(deps, "jobs", uid);
  await deleteReports(deps, uid);
  await deleteMarketAccount(deps, uid);
  await deps.db.collection("users").doc(uid).delete();
  await deleteFolders(deps, uid);
  await deleteSignIn(deps, uid);
  logger.info("Deleted an account", { scenes, jobs });
  return { deleted: true };
}

// Daily: runs the deletion once more for accounts deleted over SWEEP_AFTER_MS ago: files a stopping job saved late, a
// user document a phone still holding a sign-in wrote back (its push token), a job that slipped in, and a sign-in
// whose delete failed. A job found means something may still be running, so its tombstone stays and moves forward
// for another sweep. Returns how many tombstones it cleared; one that fails stays for the next run.
// A page at a time (pages.ts), so a day with many deletions still sweeps them all; a page is small, because each
// account is many calls. A tombstone moved forward has left the query, so it is read once a run.
export async function sweepDeleted(deps: AccountDeps): Promise<number> {
  const due = deps.db.collection("deletedAccounts").where("at", "<", Timestamp.fromMillis(deps.now() - SWEEP_AFTER_MS));
  let cleared = 0;
  await eachPage(due, async (docs) => {
    for (const doc of docs) {
      try {
        const late = (await deleteOwned(deps, "sceneJobs", doc.id)) + (await deleteOwned(deps, "jobs", doc.id));
        await deleteReports(deps, doc.id);
        await deleteMarketAccount(deps, doc.id);
        await deps.db.collection("users").doc(doc.id).delete();
        await deleteFolders(deps, doc.id);
        await deleteSignIn(deps, doc.id);
        if (late > 0) {
          await doc.ref.set({ at: Timestamp.fromMillis(deps.now()) });
          logger.info("Swept a deleted account's late jobs", { late });
        } else {
          await doc.ref.delete();
          cleared++;
        }
      } catch (e) {
        logger.warn("Couldn't sweep a deleted account", { name: (e as Error).name });
      }
    }
  }, PAGE_BUDGET_MS, SWEEP_PAGE);
  return cleared;
}

// Records a Play purchase as granted to this account and adds its credits, once per purchase. Returns the credits
// granted: 0 if this purchase was granted before. A deleted account is refused, so it can't come back with a balance;
// the purchase stays unconsumed, and Play refunds it.
export async function grantPurchase(db: Firestore, uid: string, purchaseId: string, sale: { productId: string; credits: number; orderId: string | null; test?: boolean }): Promise<number> {
  const purchaseRef = db.collection("purchases").doc(purchaseId);
  const userRef = db.collection("users").doc(uid);
  return db.runTransaction(async (tx) => {
    await refuseDeleted(tx, db, uid);
    const done = await tx.get(purchaseRef);
    if (done.exists) {
      if (done.get("uid") !== uid) throw new HttpsError("permission-denied", "Not your purchase");
      return 0;
    }
    tx.set(purchaseRef, { uid, ...sale, voided: false, at: FieldValue.serverTimestamp() });
    tx.set(userRef, { credits: FieldValue.increment(sale.credits) }, { merge: true });
    return sale.credits;
  });
}

// Marks a purchase Google Play voided and takes its credits back. An account deleted since keeps no balance: without
// the check, the refund would bring back a users document with a negative balance. Returns 0 if the purchase is
// missing or already voided, else 1.
export async function voidPurchase(db: Firestore, purchaseId: string): Promise<0 | 1> {
  const purchaseRef = db.collection("purchases").doc(purchaseId);
  return db.runTransaction<0 | 1>(async (tx) => {
    const purchase = await tx.get(purchaseRef);
    if (!purchase.exists || purchase.get("voided")) return 0;
    const userRef = db.collection("users").doc(purchase.get("uid"));
    const user = await tx.get(userRef);
    tx.update(purchaseRef, { voided: true, voidedAt: FieldValue.serverTimestamp() });
    if (user.exists) tx.update(userRef, { credits: FieldValue.increment(-purchase.get("credits")) });
    return 1;
  });
}
