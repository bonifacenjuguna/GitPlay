import { NextRequest, NextResponse } from "next/server";
import { readEnv } from "@/lib/env";
import { revokeGrant } from "@/lib/github-oauth";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const TOKEN_RE = /^[A-Za-z0-9_]{20,255}$/;

/**
 * Called by the Android app right before it re-opens sign-in to approve new permissions.
 * Clears the user's remembered consent so GitHub shows its permission page again.
 * The token arrives in the Authorization header, goes straight to GitHub and is never kept or logged.
 */
export async function POST(request: NextRequest) {
  const headers = { "Cache-Control": "no-store" };
  const token = /^Bearer (\S+)$/.exec(request.headers.get("authorization") ?? "")?.[1];
  if (!token || !TOKEN_RE.test(token)) return new NextResponse(null, { status: 400, headers });

  const env = readEnv(["GITHUB_CLIENT_ID", "GITHUB_CLIENT_SECRET"] as const);
  if (!env) return new NextResponse(null, { status: 500, headers });

  const ok = await revokeGrant(env.GITHUB_CLIENT_ID, env.GITHUB_CLIENT_SECRET, token);
  return new NextResponse(null, { status: ok ? 204 : 502, headers });
}
