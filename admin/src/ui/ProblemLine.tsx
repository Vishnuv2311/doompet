import type { Problem } from "../api";

export function ProblemLine({ problem }: { problem: Problem | string | null | undefined }) {
  if (!problem) return null;
  const text = typeof problem === "string" ? problem : problem.message;
  return <p role="alert" className="text-sm text-red-700 my-1 break-words">{text}</p>;
}
