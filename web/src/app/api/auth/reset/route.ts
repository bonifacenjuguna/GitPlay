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

  const result = await revokeGrant(env.GITHUB_CLIENT_ID, env.GITHUB_CLIENT_SECRET, token);
  if (result === "revoked") return new NextResponse(null, { status: 204, headers });
  // The client ID is public (it is in every authorize link), so it is safe to return: it lets the app open the right GitHub page.
  return NextResponse.json(
    { error: result, clientId: env.GITHUB_CLIENT_ID },
    { status: result === "wrong_app" ? 409 : 502, headers },
  );
}
