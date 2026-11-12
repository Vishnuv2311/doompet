// Opens a reviewer's Storage files for the admin website, which has no Storage access of its own. Same rule as admin.ts:
// must not load sharp, googleapis or openai. The pack can be 32 MiB, so it is streamed, never buffered.
import type { getStorage } from "firebase-admin/storage";
import { isAdmin, verifiedAuth } from "./admin";
import { allowedFile } from "./adminRules";

type Bucket = ReturnType<ReturnType<typeof getStorage>["bucket"]>;

export type FileAnswer = { status: 200; type: string; stream: NodeJS.ReadableStream } | { status: 400 | 401 | 403 | 404 };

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
