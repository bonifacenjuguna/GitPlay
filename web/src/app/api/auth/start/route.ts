import { createHash, randomBytes } from "node:crypto";
import { NextRequest, NextResponse } from "next/server";
import { readEnv } from "@/lib/env";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

// 32 random bytes from the app, base64url without padding = exactly 43 characters.
const APP_KEY_RE = /^[A-Za-z0-9_-]{43}$/;

// Space separated. Covers repositories, workflows, gists, organizations, profile and repository deletion.
const DEFAULT_SCOPES = "repo workflow gist write:org admin:org user delete_repo project";

const LOGIN_RE = /^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$/; // GitHub usernames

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
async function handle(request: NextRequest) {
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
  // Pre-selects the account that is already signed in to GitPlay, so GitHub's account picker can't send the
  // approval to a different account (a bot, a second login) that then has nothing to approve.
  const login = request.nextUrl.searchParams.get("l");
  if (login && LOGIN_RE.test(login)) url.searchParams.set("login", login);
  url.searchParams.set("state", state);
  url.searchParams.set("code_challenge", challenge);
  url.searchParams.set("code_challenge_method", "S256");
  // GitHub Apps ignore scopes (their permissions are set on the app itself). An OAuth App needs them
  // to read and write; set GITHUB_OAUTH_SCOPES to override the default.
  // GitPlay's Projects screen cannot work without "project", so it is always requested, even when
  // GITHUB_OAUTH_SCOPES is set to a shorter list.
  const requested = (process.env.GITHUB_OAUTH_SCOPES?.trim() || DEFAULT_SCOPES).split(/[\s,]+/).filter(Boolean);
  if (!requested.includes("project")) requested.push("project");
  // Following, editing your profile and blocking people on GitHub all need "user", so it is always requested too.
  if (!requested.includes("user")) requested.push("user");
  // Organizations need read and write (listing them, and the access the app shows). Always requested, so an older
  // GITHUB_OAUTH_SCOPES that still says read:org can't leave the app short of it.
  if (!requested.includes("write:org") && !requested.includes("admin:org")) requested.push("write:org");
  // Managing an organization (inviting and removing people, editing its settings) needs admin:org.
  if (!requested.includes("admin:org")) requested.push("admin:org");
  url.searchParams.set("scope", requested.join(" "));

  const res = NextResponse.redirect(url, 302);
  res.headers.set("Cache-Control", "no-store");
  res.headers.set("Referrer-Policy", "no-referrer");
  const opts = { path: "/api/auth", maxAge: 600, httpOnly: true, secure: true, sameSite: "lax" as const };
  res.cookies.set(STATE_COOKIE, state, opts);
  res.cookies.set(PKCE_COOKIE, verifier, opts);
  res.cookies.set(APP_KEY_COOKIE, key, opts);
  res.cookies.set("gitplay_mod_flow", "", { ...opts, maxAge: 0 });
  res.cookies.set("gitplay_admin_flow", "", { ...opts, maxAge: 0 });
  res.cookies.set("gitplay_del_flow", "", { ...opts, maxAge: 0 });
  return res;
}

export async function GET(request: NextRequest) {
  try {
    return await handle(request);
  } catch {
    console.error("[auth] start failed unexpectedly");
    return fail(500, "Something went wrong. Please try again from the app.");
  }
}
