import { safeEqual } from "@/lib/crypto";
import { fail, json } from "@/lib/http";
import { purgeDue } from "@/lib/users-db";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

/**
 * Daily Vercel cron job (vercel.json). Deletes every account whose deletion date is 30 days old.
 * Vercel calls it with `Authorization: Bearer $CRON_SECRET`; without that variable the route refuses to run,
 * so it can never be triggered by anyone else.
 */
export async function GET(req: Request) {
  const secret = process.env.CRON_SECRET?.trim() ?? "";
  if (secret.length < 16) return fail(500, "not_configured");
  if (!safeEqual(req.headers.get("authorization") ?? "", `Bearer ${secret}`)) return fail(401, "unauthorized");
  try {
    const r = await purgeDue();
    return json({ ok: true, removed: r.removed, logsTrimmed: r.logsTrimmed });
  } catch {
    return fail(503, "unavailable");
  }
}
