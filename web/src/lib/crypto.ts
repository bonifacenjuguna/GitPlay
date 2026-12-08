import { createHash, createHmac, timingSafeEqual } from "node:crypto";

/** Constant-time string comparison (length-independent via SHA-256 digests). */
export function safeEqual(a: string, b: string): boolean {
  const da = createHash("sha256").update(a).digest();
  const db = createHash("sha256").update(b).digest();
  return timingSafeEqual(da, db) && a.length === b.length;
}

/**
 * Verifies a GitHub `X-Hub-Signature-256` header against the raw request body.
 * Comparison is constant-time.
 */
export function verifyGitHubSignature(
  rawBody: Buffer | Uint8Array,
  signatureHeader: string | null,
  secret: string,
): boolean {
  if (!secret || !signatureHeader || !signatureHeader.startsWith("sha256=")) return false;
  const hex = signatureHeader.slice("sha256=".length);
  if (!/^[0-9a-fA-F]{64}$/.test(hex)) return false;

  const expected = createHmac("sha256", secret).update(rawBody).digest();
  const provided = Buffer.from(hex, "hex");
  return provided.length === expected.length && timingSafeEqual(expected, provided);
}
