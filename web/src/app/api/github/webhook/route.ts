import { NextRequest, NextResponse } from "next/server";
import { verifyGitHubSignature } from "@/lib/crypto";
import { handleEvent } from "@/lib/webhook-handlers";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const MAX_BODY_BYTES = 4 * 1024 * 1024; // Vercel's request limit is 4.5 MB
const EVENT_RE = /^[a-z_]{1,64}$/;
const DELIVERY_RE = /^[A-Za-z0-9-]{1,64}$/;

function json(status: number, body: Record<string, unknown>, extra?: HeadersInit) {
  return NextResponse.json(body, { status, headers: { "Cache-Control": "no-store", ...extra } });
}

export async function POST(request: NextRequest) {
  const secret = process.env.GITHUB_WEBHOOK_SECRET?.trim();
  if (!secret) {
    console.error("[webhook] GITHUB_WEBHOOK_SECRET is not configured");
    return json(500, { error: "server_misconfigured" });
  }

  const declaredLength = Number(request.headers.get("content-length") ?? "0");
  if (Number.isFinite(declaredLength) && declaredLength > MAX_BODY_BYTES) {
    return json(413, { error: "payload_too_large" });
  }

  // Signature must be verified against the exact raw bytes GitHub sent.
  const raw = Buffer.from(await request.arrayBuffer());
  if (raw.length > MAX_BODY_BYTES) return json(413, { error: "payload_too_large" });

  if (!verifyGitHubSignature(raw, request.headers.get("x-hub-signature-256"), secret)) {
    console.warn("[webhook] rejected: invalid signature");
    return json(401, { error: "invalid_signature" });
  }

  const event = request.headers.get("x-github-event") ?? "";
  if (!EVENT_RE.test(event)) return json(400, { error: "invalid_event" });

  const deliveryHeader = request.headers.get("x-github-delivery") ?? "";
  const delivery = DELIVERY_RE.test(deliveryHeader) ? deliveryHeader : "unknown";

  if (!(request.headers.get("content-type") ?? "").toLowerCase().startsWith("application/json")) {
    return json(415, { error: "unsupported_content_type" });
  }

  let payload: Record<string, unknown>;
  try {
    const parsed: unknown = JSON.parse(raw.toString("utf8"));
    if (typeof parsed !== "object" || parsed === null || Array.isArray(parsed)) throw new Error("not an object");
    payload = parsed as Record<string, unknown>;
  } catch {
    return json(400, { error: "invalid_json" });
  }

  try {
    const result = await handleEvent(event, payload, delivery);
    return json(result.status, result.body);
  } catch {
    console.error(`[webhook] handler failed event=${event} delivery=${delivery}`);
    return json(500, { error: "handler_error" }, { "Retry-After": "60" });
  }
}
