import { createHash, randomBytes } from "node:crypto";
import { NextRequest, NextResponse } from "next/server";
import { readEnv } from "@/lib/env";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

// 32 random bytes from the app, base64url without padding = exactly 43 characters.
const APP_KEY_RE = /^[A-Za-z0-9_-]{43}$/;

const STATE_COOKIE = "gitplay_oauth_state";
const PKCE_COOKIE = "gitplay_pkce_verifier";
const APP_KEY_COOKIE = "gitplay_app_key";

function fail(status: number, message: string): NextResponse {
  return new NextResponse(message, {
    status,
    headers: { "Content-Type": "text/plain; charset=utf-8", "Cache-Control": "no-store" },
  });
}

/**
 * Starts the browser sign-in for the Android app. The app passes a fresh random key (`k`);
 * we keep it in a short-lived cookie so the callback can encrypt the token for the app.
 */
export async function GET(request: NextRequest) {
  const key = request.nextUrl.searchParams.get("k");
  if (!key || !APP_KEY_RE.test(key)) return fail(400, "Invalid request.");

  const env = readEnv(["GITHUB_CLIENT_ID", "GITHUB_CALLBACK_URL"] as const);
  if (!env) return fail(500, "Server not configured.");

  const state = randomBytes(32).toString("base64url");
  const verifier = randomBytes(32).toString("base64url");
  const challenge = createHash("sha256").update(verifier).digest("base64url");

  const url = new URL("https://github.com/login/oauth/authorize");
  url.searchParams.set("client_id", env.GITHUB_CLIENT_ID);
  url.searchParams.set("redirect_uri", env.GITHUB_CALLBACK_URL);
  // Required for OAuth Apps: without a scope the token only sees public data. GitHub Apps ignore this.
  url.searchParams.set("scope", process.env.GITHUB_OAUTH_SCOPE || "repo read:user read:org");
  url.searchParams.set("state", state);
  url.searchParams.set("code_challenge", challenge);
  url.searchParams.set("code_challenge_method", "S256");

  const res = NextResponse.redirect(url, 302);
  res.headers.set("Cache-Control", "no-store");
  res.headers.set("Referrer-Policy", "no-referrer");
  const opts = { path: "/api/auth", maxAge: 600, httpOnly: true, secure: true, sameSite: "lax" as const };
  res.cookies.set(STATE_COOKIE, state, opts);
  res.cookies.set(PKCE_COOKIE, verifier, opts);
  res.cookies.set(APP_KEY_COOKIE, key, opts);
  return res;
}
