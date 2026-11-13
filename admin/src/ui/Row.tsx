import type { ReactNode } from "react";

export function Row({ children }: { children: ReactNode }) {
  return <div className="flex flex-wrap items-center gap-x-3 gap-y-1 border-b border-stone-200 py-2 min-w-0 break-words">{children}</div>;
}
