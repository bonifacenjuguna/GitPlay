import { cookies } from "next/headers";
import { ADMIN_COOKIE, readSession, type Session } from "@/lib/session";

/**
 * Numeric GitHub user IDs allowed into /admin (ADMIN_GITHUB_IDS, comma separated).
 * Separate from MODERATORS_GITHUB_IDS on purpose: being a moderator gives no access here.
 * IDs, not usernames, because a username can be renamed and re-registered by someone else.
 */
export const isAdminId = (id: string): boolean =>
  (process.env.ADMIN_GITHUB_IDS ?? "").split(",").map((s) => s.trim()).filter(Boolean).includes(id);

/** The signed-in admin, or null. The ID is checked against the variable on every request, so removing an ID ends that session at once. */
export async function currentAdmin(): Promise<Session | null> {
  const s = readSession("admin", (await cookies()).get(ADMIN_COOKIE)?.value);
  return s && isAdminId(s.id) ? s : null;
}
