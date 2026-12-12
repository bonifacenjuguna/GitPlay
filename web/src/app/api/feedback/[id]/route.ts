import { safeEqual } from "@/lib/crypto";
import { LIMITS, cleanText, isFeedbackId, isStatus } from "@/lib/feedback";
import { deleteFeedback, updateFeedback } from "@/lib/feedback-db";
import { fail, json, readJson } from "@/lib/http";
import { StoreError } from "@/lib/store";

export const runtime = "nodejs";

/** Moderation endpoints. Disabled (404) until FEEDBACK_ADMIN_TOKEN is set. */
function authorized(req: Request): "ok" | "off" | "denied" {
  const token = process.env.FEEDBACK_ADMIN_TOKEN?.trim();
  if (!token) return "off";
  const header = req.headers.get("authorization") ?? "";
  return header.startsWith("Bearer ") && safeEqual(header.slice(7), token) ? "ok" : "denied";
}

function guard(req: Request, id: string) {
  const auth = authorized(req);
  if (auth === "off" || !isFeedbackId(id)) return fail(404, "not_found");
  if (auth === "denied") return fail(401, "unauthorized");
  return null;
}

/** PATCH { "status": "planned" | "progress" | "done" | "declined" | null, "reply": "text" | null } */
export async function PATCH(req: Request, ctx: { params: Promise<{ id: string }> }) {
  const { id } = await ctx.params;
  const denied = guard(req, id);
  if (denied) return denied;

  const body = (await readJson(req)) as { status?: unknown; reply?: unknown } | undefined;
  if (!body || typeof body !== "object") return fail(400, "invalid_json");

  const patch: { status?: ReturnType<typeof asStatus>; reply?: string | null } = {};
  if ("status" in body) {
    if (body.status !== null && !isStatus(body.status)) return fail(400, "bad_status");
    patch.status = asStatus(body.status);
  }
  if ("reply" in body) {
    if (body.reply === null) patch.reply = null;
    else if (typeof body.reply === "string") {
      const reply = cleanText(body.reply.slice(0, 2000), true);
      if (reply.length > LIMITS.replyMax) return fail(400, "reply_too_long");
      patch.reply = reply || null;
    } else return fail(400, "bad_reply");
  }

  try {
    const item = await updateFeedback(id, patch);
    return item ? json({ item }) : fail(404, "not_found");
  } catch (e) {
    return e instanceof StoreError ? fail(503, "unavailable") : fail(500, "server_error");
  }
}

export async function DELETE(req: Request, ctx: { params: Promise<{ id: string }> }) {
  const { id } = await ctx.params;
  const denied = guard(req, id);
  if (denied) return denied;
  try {
    return (await deleteFeedback(id)) ? json({ deleted: true }) : fail(404, "not_found");
  } catch (e) {
    return e instanceof StoreError ? fail(503, "unavailable") : fail(500, "server_error");
  }
}

function asStatus(v: unknown) {
  return isStatus(v) ? v : null;
}
