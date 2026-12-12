import { isFeedbackId, isVoterId } from "@/lib/feedback";
import { allow, hashAddress, hashVoter, toggleLike } from "@/lib/feedback-db";
import { clientAddress, fail, json } from "@/lib/http";
import { StoreError } from "@/lib/store";

export const runtime = "nodejs";

/** POST /api/feedback/:id/like — toggles the caller's like. The caller is the x-gp-voter header. */
export async function POST(req: Request, ctx: { params: Promise<{ id: string }> }) {
  const { id } = await ctx.params;
  const voter = req.headers.get("x-gp-voter");
  if (!isFeedbackId(id)) return fail(404, "not_found");
  if (!isVoterId(voter)) return fail(400, "bad_voter");

  try {
    const ok =
      (await allow(`like:v:${hashVoter(voter)}`, 60, 600)) &&
      (await allow(`like:a:${hashAddress(clientAddress(req))}`, 200, 600));
    if (!ok) return fail(429, "rate_limited", {}, { "Retry-After": "600" });

    const result = await toggleLike(id, voter);
    return result ? json(result) : fail(404, "not_found");
  } catch (e) {
    if (e instanceof StoreError) {
      console.error("[feedback]", e.message);
      return fail(503, "unavailable");
    }
    return fail(500, "server_error");
  }
}
