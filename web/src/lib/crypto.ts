import { createCipheriv, createDecipheriv, createHash, createHmac, randomBytes, timingSafeEqual } from "node:crypto";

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

/**
 * Encrypts an access token for hand-off to the Android app (AES-256-GCM).
 * `keyB64u` is the 32-byte key the app generated and sent at login start; it only ever
 * travelled app -> browser -> this server, never back through the redirect URL.
 * Output (base64url): 12-byte IV || ciphertext || 16-byte tag (the layout Java's GCM expects).
 */
export function sealToken(token: string, keyB64u: string): string {
  const key = Buffer.from(keyB64u, "base64url");
  if (key.length !== 32) throw new Error("invalid key");
  const iv = randomBytes(12);
  const cipher = createCipheriv("aes-256-gcm", key, iv);
  const ct = Buffer.concat([cipher.update(token, "utf8"), cipher.final()]);
  return Buffer.concat([iv, ct, cipher.getAuthTag()]).toString("base64url");
}

/** Inverse of sealToken (used by tests; the app does this natively). */
export function openToken(sealed: string, keyB64u: string): string {
  const key = Buffer.from(keyB64u, "base64url");
  const raw = Buffer.from(sealed, "base64url");
  const decipher = createDecipheriv("aes-256-gcm", key, raw.subarray(0, 12));
  decipher.setAuthTag(raw.subarray(raw.length - 16));
  return Buffer.concat([decipher.update(raw.subarray(12, raw.length - 16)), decipher.final()]).toString("utf8");
}
