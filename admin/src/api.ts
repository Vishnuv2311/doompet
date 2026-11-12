import { httpsCallable } from "firebase/functions";
import { auth, fileUrl, functions } from "./firebase";
import { OFFLINE, Problem, problemOf } from "./problem";

export { Problem };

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
