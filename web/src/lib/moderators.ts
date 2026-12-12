import { createHmac } from "node:crypto";
import { safeEqual } from "@/lib/crypto";

export const SESSION_COOKIE = "gp_mod";

const secret = () => {
  const s = process.env.MODERATORS_SESSION_SECRET?.trim() ?? "";
  return s.length >= 32 ? s : null;
};
const sign = (data: string, key: string) => createHmac("sha256", key).update(data).digest("base64url");

/** Numeric GitHub user IDs, because usernames can be renamed and re-registered. */
export const isModeratorId = (id: string) =>
  (process.env.MODERATORS_GITHUB_IDS ?? "").split(",").map((s) => s.trim()).includes(id);

export function createSession(id: string, login: string): string | null {
  const key = secret();
  if (!key) return null;
  const data = `${id}.${login}.${Date.now() + 8 * 3600_000}`;
  return `${data}.${sign(data, key)}`;
}

export function readSession(value: string | undefined): { login: string } | null {
  const key = secret();
  const [id, login, exp, mac] = value?.split(".") ?? [];
  if (!key || !mac || !safeEqual(mac, sign(`${id}.${login}.${exp}`, key))) return null;
  return Number(exp) > Date.now() && isModeratorId(id) ? { login } : null;
}
