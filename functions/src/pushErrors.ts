// Every messaging/ error but these is permanent for that token (not registered, invalid, another project's): retrying
// can't deliver it, and the token is the user's to write, so a bad one must not keep a trigger retrying.
const PASSING = new Set(["messaging/internal-error", "messaging/server-unavailable", "messaging/message-rate-exceeded", "messaging/unknown-error"]);

export function isPermanentPushError(e: unknown): boolean {
  const code = (e as { code?: unknown } | null)?.code;
  return typeof code === "string" && code.startsWith("messaging/") && !PASSING.has(code);
}
