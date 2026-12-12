import { cookies } from "next/headers";
import { isFeedbackId } from "@/lib/feedback";
import { fail } from "@/lib/http";
import { SESSION_COOKIE, readSession } from "@/lib/moderators";
import { query } from "@/lib/store";

export const runtime = "nodejs";

/** Screenshots of hidden or unapproved posts are only visible to moderators. */
export async function GET(_req: Request, ctx: { params: Promise<{ id: string; n: string }> }) {
  const { id, n } = await ctx.params;
  if (!isFeedbackId(id) || !/^[1-3]$/.test(n)) return fail(404, "not_found");
  try {
    const [row] = await query(
      `SELECT encode(i.data, 'base64') AS d, (f.approved AND NOT f.hidden) AS open
         FROM feedback_images i JOIN feedback f ON f.id = i.feedback_id WHERE i.feedback_id = $1::bigint AND i.n = $2::int`,
      [id, n],
    );
    if (!row || (row.open !== true && !readSession((await cookies()).get(SESSION_COOKIE)?.value))) return fail(404, "not_found");
    return new Response(Buffer.from(String(row.d), "base64"), {
      headers: { "Content-Type": "image/jpeg", "X-Content-Type-Options": "nosniff", "Cache-Control": "private, max-age=60" },
    });
  } catch {
    return fail(503, "unavailable");
  }
}
