import type { ReactNode } from "react";

export function Button({ busy, danger, disabled, onClick, children }: { busy?: boolean; danger?: boolean; disabled?: boolean; onClick: () => void; children: ReactNode }) {
  return (
    <button
      type="button"
      disabled={busy || disabled}
      onClick={onClick}
      className={`rounded-lg px-4 py-2 text-sm font-semibold text-white disabled:opacity-60 ${danger ? "bg-red-700" : "bg-orange-700"}`}
    >
      {children}{busy ? " …" : ""}
    </button>
  );
}
