import { useEffect, useState } from "react";
import type { Counts } from "../../../functions/src/adminTypes";
import { call, type Problem } from "../api";
import { routeHash, type Route } from "../route";
import { ProblemLine } from "../ui/ProblemLine";

const LABELS: { key: keyof Counts; text: string; to: Route }[] = [
  { key: "waiting", text: "waiting for review", to: { screen: "queue" } },
  { key: "flagged", text: "flagged by a check", to: { screen: "queue" } },
  { key: "stuck", text: "stuck after approval", to: { screen: "queue" } },
  { key: "marketReports", text: "market reports", to: { screen: "listings" } },
  { key: "sceneReports", text: "scene reports", to: { screen: "scene-reports" } },
  { key: "threads", text: "new messages", to: { screen: "threads" } },
];

export function Home({ counts, problem }: { counts: Counts | null; problem: Problem | null }) {
  return (
    <div>
      <h1 className="text-xl font-bold mb-3">Home</h1>
      <ProblemLine problem={problem} />
      <ul className="grid grid-cols-2 gap-3 list-none p-0">
        {LABELS.map((l) => (
          <li key={l.key}>
            <a href={routeHash(l.to)} data-count={l.key} className="block rounded-lg bg-white border border-stone-200 p-3 no-underline text-inherit">
              <span className="block text-3xl font-bold">{counts ? counts[l.key] : "–"}</span>
              <span className="text-sm">{l.text}</span>
            </a>
          </li>
        ))}
      </ul>
    </div>
  );
}

/** Read again whenever `screen` changes, so a count is right after something was decided. */
export function useCounts(screen?: string) {
  const [counts, setCounts] = useState<Counts | null>(null);
  const [problem, setProblem] = useState<Problem | null>(null);
  useEffect(() => {
    let live = true;
    call<Counts>("counts").then(
      (c) => {
        if (!live) return;
        setCounts(c);
        setProblem(null);
      },
      (e) => live && setProblem(e),
    );
    return () => { live = false; };
  }, [screen]);
  return { counts, problem };
}
