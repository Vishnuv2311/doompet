export class Problem extends Error {
  code: string;
  constructor(message: string, code: string) {
    super(message);
    this.code = code;
  }
}

export const OFFLINE = "Can't reach the server.";
const SHOWN = ["invalid-argument", "failed-precondition", "not-found", "aborted"];

const browserOnline = () => typeof navigator === "undefined" || navigator.onLine !== false;

// The Functions SDK reports a failed fetch (no network, server down) as a bare `internal`; offline browsers say so.
export function problemOf(e: unknown, online: boolean = browserOnline()): Problem {
  if (e instanceof Problem) return e;
  const raw = (e as { code?: unknown } | null)?.code;
  const code = typeof raw === "string" ? raw.replace(/^functions\//, "") : "unknown";
  if (SHOWN.includes(code)) return new Problem((e as Error).message, code);
  if (code === "permission-denied" || code === "unauthenticated") return new Problem("This account can't do that.", code);
  if (code === "unavailable" || code === "deadline-exceeded" || (code === "internal" && !online) || (code === "unknown" && !online)) return new Problem(OFFLINE, code);
  return new Problem("Something went wrong. Try again.", code);
}
