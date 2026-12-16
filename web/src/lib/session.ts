import { createHmac, timingSafeEqual } from "node:crypto";

/**
 * Short signed cookies for the two web sign-ins that are not the moderators' one:
 *   "admin"  the /admin dashboard (4 hours), only for IDs in ADMIN_GITHUB_IDS
 *   "delete" the data deletion page (10 minutes), for whoever just proved they own a GitHub account
 *
 * The kind is part of what is signed, so a cookie made for one purpose can never be used for the other
 * (or for the moderators' cookie, which uses its own format and secret).
 * Nothing secret goes in a cookie: a numeric GitHub ID, a username and an expiry.
 */
export type SessionKind = "admin" | "delete";
export type Session = { id: string; login: string };

export const ADMIN_COOKIE = "gp_admin";
export const DELETE_COOKIE = "gp_del";
export const TTL_MS: Record<SessionKind, number> = { admin: 4 * 3600_000, delete: 10 * 60_000 };

const secret = (): string | null => {
  const s = process.env.WEB_SESSION_SECRET?.trim() ?? "";
  return s.length >= 32 ? s : null;
};
const mac = (kind: SessionKind, body: string, key: string) =>
  createHmac("sha256", key).update(`gitplay:${kind}:${body}`).digest("base64url");

const same = (a: string, b: string) => {
  const x = Buffer.from(a);
  const y = Buffer.from(b);
  return x.length === y.length && timingSafeEqual(x, y);
};

export const sessionConfigured = (): boolean => secret() !== null;

export function createSession(kind: SessionKind, who: Session, now = Date.now()): string | null {
  const key = secret();
  if (!key) return null;
  const body = Buffer.from(JSON.stringify({ i: who.id, l: who.login, e: now + TTL_MS[kind] })).toString("base64url");
  return `${body}.${mac(kind, body, key)}`;
}

export function readSession(kind: SessionKind, value: string | undefined, now = Date.now()): Session | null {
  const key = secret();
  if (!key || !value) return null;
  const [body, sig, ...rest] = value.split(".");
  if (!body || !sig || rest.length || !same(sig, mac(kind, body, key))) return null;
  try {
    const p = JSON.parse(Buffer.from(body, "base64url").toString("utf8")) as { i?: unknown; l?: unknown; e?: unknown };
    if (typeof p.i !== "string" || typeof p.l !== "string" || typeof p.e !== "number" || p.e <= now) return null;
    return { id: p.i, login: p.l };
  } catch {
    return null;
  }
}

/** Same-origin check for state-changing requests (cookies are SameSite=Lax, this is the second lock). */
export function sameOrigin(req: Request): boolean {
  try {
    return new URL(req.headers.get("origin") ?? "").host === req.headers.get("host");
  } catch {
    return false;
  }
}
