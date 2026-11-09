// The daily clean-ups go through their queries a page at a time, so a day with more than a page of old documents is
// still cleared in one run (the privacy policy's 7 and 30 days depend on it). A cursor moves past each page, so the
// documents a step keeps (a job still running, say) can't hold the loop on one page. It stops at a short page, or
// when its time is spent; the rest waits for tomorrow's run.

import type { Query, QueryDocumentSnapshot } from "firebase-admin/firestore";

export const PAGE = 500;
// Per query: cleanUpScenes runs several in one 540 s run
export const PAGE_BUDGET_MS = 60_000;

// size: smaller for a step whose every document costs many calls, so the time check comes round often enough
export async function eachPage(query: Query, run: (docs: QueryDocumentSnapshot[]) => Promise<void>, budgetMs = PAGE_BUDGET_MS, size = PAGE): Promise<void> {
  const stop = Date.now() + budgetMs;
  let last: QueryDocumentSnapshot | undefined;
  for (;;) {
    const page = await (last ? query.startAfter(last) : query).limit(size).get();
    if (page.empty) return;
    await run(page.docs);
    if (page.size < size || Date.now() >= stop) return;
    last = page.docs[page.docs.length - 1];
  }
}
