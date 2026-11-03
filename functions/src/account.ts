// Deleting an account: everything the server keeps under a uid goes, except purchase records, which are the record
// of sales (the privacy policy says so). A scene still being made stops when its job document goes, and isn't
// refunded. A frame it saved just before noticing can still land in Storage, so a tombstone lets the daily clean-up
// sweep the account's folders once more an hour later. No client rule matches deletedAccounts.

import { FieldValue, Firestore, Timestamp } from "firebase-admin/firestore";
import { logger } from "firebase-functions";
import type { Deps } from "./sceneJobs";

export interface AccountDeps extends Pick<Deps, "db" | "bucket" | "now"> {
  deleteUser(uid: string): Promise<void>;
}

// How long after a deletion its folders are swept again: longer than a running job takes to notice
export const SWEEP_AFTER_MS = 60 * 60_000;
const BATCH = 500;

const tombstone = (deps: AccountDeps, uid: string) => deps.db.collection("deletedAccounts").doc(uid);
const prefixes = (uid: string) => [`uploads/${uid}/`, `results/${uid}/`, `sceneData/${uid}/`];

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

// In this order, so a call cut off anywhere can simply be made again. The jobs go before the user document: that
// stops a running one, and a job that fails after it finds no job to refund, so it can't bring the user back.
export async function deleteAccount(deps: AccountDeps, uid: string): Promise<{ deleted: true }> {
  // A retry moves the time later, which only delays the sweep
  await tombstone(deps, uid).set({ at: Timestamp.fromMillis(deps.now()) });
  const scenes = await deleteOwned(deps, "sceneJobs", uid);
  const jobs = await deleteOwned(deps, "jobs", uid);
  await deps.db.collection("users").doc(uid).delete();
  await deleteFolders(deps, uid);
  try {
    await deps.deleteUser(uid);
  } catch (e) {
    // Already gone: an earlier call got this far
    if ((e as { code?: unknown }).code !== "auth/user-not-found") throw e;
  }
  logger.info("Deleted an account", { scenes, jobs });
  return { deleted: true };
}

// Daily: sweeps the folders of accounts deleted over SWEEP_AFTER_MS ago once more, for files a stopping job saved late.
// The user document goes again too, in case a phone still holding a sign-in wrote its push token back.
// Returns how many tombstones it cleared; one that fails stays for the next run.
export async function sweepDeleted(deps: AccountDeps): Promise<number> {
  const due = await deps.db.collection("deletedAccounts").where("at", "<", Timestamp.fromMillis(deps.now() - SWEEP_AFTER_MS)).limit(BATCH).get();
  let cleared = 0;
  for (const doc of due.docs) {
    try {
      await deleteFolders(deps, doc.id);
      await deps.db.collection("users").doc(doc.id).delete();
      await doc.ref.delete();
      cleared++;
    } catch (e) {
      logger.warn("Couldn't sweep a deleted account", { name: (e as Error).name });
    }
  }
  return cleared;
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
