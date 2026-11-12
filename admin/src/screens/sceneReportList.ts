import type { SceneReportView } from "../../../functions/src/adminTypes";
import { reasonLabel } from "./decision";

export type ReportTab = "review" | "reviewed";

/** The tab's reports, the newest first. */
export function inReportTab(list: SceneReportView[], tab: ReportTab): SceneReportView[] {
  return list.filter((r) => r.reviewed === (tab === "reviewed")).sort((a, b) => b.at - a.at);
}

/** The app files `real_person`; the market's refusal reason is a different word. */
export const sceneReasonLabel = (value: string): string => (value === "real_person" ? "A real person" : reasonLabel(value));

/** "3 sexual, 1 other": the most common first. */
export function sceneTally(reasons: Record<string, number>): string {
  return Object.entries(reasons)
    .filter(([, n]) => n > 0)
    .sort((a, b) => b[1] - a[1])
    .map(([r, n]) => `${n} ${sceneReasonLabel(r).toLowerCase()}`)
    .join(", ");
}
