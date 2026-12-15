import { createHash, randomBytes } from "node:crypto";
import { NextRequest, NextResponse } from "next/server";
import { platform } from "@/lib/platform-oauth";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const APP_KEY_RE = /^[A-Za-z0-9_-]{43}$/;

/** Starts browser sign-in for GitLab, Bitbucket or Azure DevOps. `k` is the app's one-time key. */
export async function GET(request: NextRequest, { params }: { params: Promise<{ provider: string }> }) {
  const { provider } = await params;
  const key = request.nextUrl.searchParams.get("k");
  if (!key || !APP_KEY_RE.test(key)) return new NextResponse("Invalid request.", { status: 400 });
  const p = platform(provider);
  if (!p) return new NextResponse("This sign-in is not set up yet. Use a token in the app instead.", { status: 500 });

  const state = randomBytes(32).toString("base64url");
  const verifier = randomBytes(32).toString("base64url");
  const url = new URL(p.authorize);
  url.searchParams.set("client_id", p.id);
  url.searchParams.set("redirect_uri", p.redirect);
  url.searchParams.set("response_type", "code");
  url.searchParams.set("state", state);
  if (p.scope) url.searchParams.set("scope", p.scope);
  if (p.pkce) {
    url.searchParams.set("code_challenge", createHash("sha256").update(verifier).digest("base64url"));
    url.searchParams.set("code_challenge_method", "S256");
  }
  if (provider === "azure") url.searchParams.set("prompt", "select_account");

  const res = NextResponse.redirect(url, 302);
  res.headers.set("Cache-Control", "no-store");
  res.headers.set("Referrer-Policy", "no-referrer");
  const opts = { path: "/api/oauth", maxAge: 600, httpOnly: true, secure: true, sameSite: "lax" as const };
  res.cookies.set("gp_state", `${provider}.${state}`, opts);
  res.cookies.set("gp_verifier", verifier, opts);
  res.cookies.set("gp_key", key, opts);
  return res;
}
