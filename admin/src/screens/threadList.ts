import type { ThreadView } from "../../../functions/src/adminTypes";

export type ThreadTab = "new" | "read" | "done" | "all";

export function kindLabel(kind: string): string {
  return kind === "bug" ? "Bug" : kind === "idea" ? "Idea" : "Other";
}

export function inTab(list: ThreadView[], tab: ThreadTab): ThreadView[] {
  return tab === "all" ? list : list.filter((t) => t.status === tab);
}

/** The next page after the loaded ones; a thread that moved between pages is kept once. */
export function appendPage(have: ThreadView[], next: ThreadView[]): ThreadView[] {
  const seen = new Set(have.map((t) => t.id));
  return [...have, ...next.filter((t) => !seen.has(t.id))];
}

export const lastWriter = (from: string): string => (from === "dev" ? "You wrote last" : "They wrote last");

export const phoneLine = (t: ThreadView): string => `App ${t.appVersion} · Android API ${t.sdk} · ${t.model}`;
