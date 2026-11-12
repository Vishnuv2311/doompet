import { httpsCallable } from "firebase/functions";
import { auth, fileUrl, functions } from "./firebase";

export class Problem extends Error {
  code: string;
  constructor(message: string, code: string) {
    super(message);
    this.code = code;
  }
}

const SHOWN = ["invalid-argument", "failed-precondition", "not-found", "aborted"];
const OFFLINE = "Can't reach the server.";

function problemOf(e: unknown): Problem {
  if (e instanceof Problem) return e;
  const raw = (e as { code?: unknown }).code;
  const code = typeof raw === "string" ? raw.replace(/^functions\//, "") : "unknown";
  if (SHOWN.includes(code)) return new Problem((e as Error).message, code);
  if (code === "permission-denied" || code === "unauthenticated") return new Problem("This account can't do that.", code);
  if (code === "unavailable" || code === "deadline-exceeded") return new Problem(OFFLINE, code);
  return new Problem("Something went wrong. Try again.", code);
}

export async function call<T>(op: string, input: Record<string, unknown> = {}): Promise<T> {
  try {
    const result = await httpsCallable<Record<string, unknown>, T>(functions, "admin")({ ...input, op });
    return result.data;
  } catch (e) {
    throw problemOf(e);
  }
}

export async function file(path: string): Promise<Blob> {
  let res: Response;
  try {
    const token = await auth.currentUser?.getIdToken();
    if (!token) throw new Problem("Sign in again.", "unauthenticated");
    res = await fetch(`${fileUrl}?path=${encodeURIComponent(path)}`, { headers: { Authorization: `Bearer ${token}` } });
  } catch (e) {
    if (e instanceof Problem) throw e;
    throw new Problem(OFFLINE, "unavailable");
  }
  if (res.status === 404) throw new Problem("That file isn't there any more.", "not-found");
  if (!res.ok) throw new Problem("Couldn't open that file.", String(res.status));
  return res.blob();
}
