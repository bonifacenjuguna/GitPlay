import { cookies } from "next/headers";
import { fail, json, readJson } from "@/lib/http";
import { DELETE_COOKIE, readSession, sameOrigin } from "@/lib/session";
import { deleteOwnData, logAdmin } from "@/lib/users-db";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

/**
 * The owner's own deletion. The cookie only exists for someone who just signed in with GitHub on /delete-data,
 * so only the real owner of the account can get here. The row is removed immediately.
 */
export async function POST(req: Request) {
  const jar = await cookies();
  const who = readSession("delete", jar.get(DELETE_COOKIE)?.value);
  if (!sameOrigin(req) || !who) return fail(401, "unauthorized");
  const body = (await readJson(req, 1024)) as { feedback?: unknown } | undefined;
  try {
    const done = await deleteOwnData(who.id, who.login, body?.feedback === true);
    // No name or ID in the log, so the record of a deletion does not keep what was deleted.
    if (done.account) await logAdmin("user", "an account deleted its own data");
    jar.delete(DELETE_COOKIE);
    return json({ ok: true, account: done.account, posts: done.posts });
  } catch {
    return fail(503, "unavailable");
  }
}

/** "Not me": ends the deletion session without deleting anything. */
export async function DELETE(req: Request) {
  if (!sameOrigin(req)) return fail(401, "unauthorized");
  (await cookies()).delete(DELETE_COOKIE);
  return json({ ok: true });
}
