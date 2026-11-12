import type { SceneReportView } from "../../../functions/src/adminTypes";
import { reasonLabel } from "./decision";

export type ReportTab = "review" | "reviewed";

/** The tab's reports, the newest first. A reviewed report reported again is back in "review" (the server says so). */
export function inReportTab(list: SceneReportView[], tab: ReportTab): SceneReportView[] {
  return list.filter((r) => r.reviewed === (tab === "reviewed")).sort((a, b) => b.at - a.at);
}

/** "2 new reports since you reviewed it" on a report that came back, else null. */
export function newSinceLine(r: SceneReportView): string | null {
  if (r.reviewed || r.newSinceReview < 1) return null;
  return `${r.newSinceReview} new ${r.newSinceReview === 1 ? "report" : "reports"} since you reviewed it`;
}

/**
 * A report's reason, for scene reports and market reports alike: both take the app's six (sexual, violent, hate,
 * real_person, copied, other). The app files `real_person`; the market's refusal reason is a different word.
 */
export const reportReasonLabel = (value: string): string => (value === "real_person" ? "A real person" : reasonLabel(value));

/** "3 sexual, 1 other": the most common first. */
export function reportTally(reasons: Record<string, number>): string {
  return Object.entries(reasons)
    .filter(([, n]) => n > 0)
    .sort((a, b) => b[1] - a[1])
    .map(([r, n]) => `${n} ${reportReasonLabel(r).toLowerCase()}`)
    .join(", ");
}
