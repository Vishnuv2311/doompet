import type { ReactNode } from "react";
import { ProblemLine } from "./ProblemLine";

export function Field({ label, hint, problem, children }: { label: string; hint?: string; problem?: string | null; children: ReactNode }) {
  return (
    <label className="block my-3">
      <span className="block text-sm font-semibold">{label}</span>
      {hint ? <span className="block text-xs text-stone-600">{hint}</span> : null}
      {children}
      <ProblemLine problem={problem} />
    </label>
  );
}
