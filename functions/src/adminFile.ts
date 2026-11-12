// Opens a reviewer's Storage files for the admin website, which has no Storage access of its own. Same rule as admin.ts:
// must not load sharp, googleapis or openai. The pack can be 32 MiB, so it is streamed, never buffered.
import type { getStorage } from "firebase-admin/storage";
import { isAdmin, verifiedAuth } from "./admin";
import { allowedFile } from "./adminRules";

type Bucket = ReturnType<ReturnType<typeof getStorage>["bucket"]>;

export type FileAnswer = { status: 200; type: string; stream: NodeJS.ReadableStream } | { status: 400 | 401 | 403 | 404 };

// What went wrong serving a file, for the log: the error's name and code only. Never its message, which can hold the
// path (and with it a creator's uid), and never the token.
export function fileErrorOf(e: unknown): string {
  if (typeof e !== "object" || e === null) return "unknown";
  const { code, name } = e as { code?: unknown; name?: unknown };
  const kind = typeof name === "string" && /^[A-Za-z]{1,40}$/.test(name) ? name : "Error";
  if ((typeof code === "string" && /^[A-Za-z0-9_.-]{1,40}$/.test(code)) || (typeof code === "number" && Number.isInteger(code))) return `${kind}:${code}`;
  return typeof name === "string" ? kind : "unknown";
}

export async function serveFile(
  deps: { bucket: Bucket; verify(token: string): Promise<Record<string, unknown>> },
  authorization: string | undefined,
  path: unknown,
): Promise<FileAnswer> {
  const auth = await verifiedAuth(authorization, deps.verify);
  if (!auth) return { status: 401 };
  if (!isAdmin(auth)) return { status: 403 };
  if (!allowedFile(path)) return { status: 400 };
  const file = deps.bucket.file(path);
  const [exists] = await file.exists();
  if (!exists) return { status: 404 };
  return { status: 200, type: path.endsWith(".webp") ? "image/webp" : "application/zip", stream: file.createReadStream() };
}
