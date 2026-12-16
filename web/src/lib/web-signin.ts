import { randomBytes } from "node:crypto";
import { NextResponse } from "next/server";
import { readEnv } from "@/lib/env";
import { sessionConfigured } from "@/lib/session";

/** The cookies that tell the shared callback which sign-in is in progress. Only one is ever set at a time. */
export const FLOW_COOKIES = ["gitplay_mod_flow", "gitplay_admin_flow", "gitplay_del_flow"] as const;
export const AUTH_COOKIES = ["gitplay_oauth_state", "gitplay_pkce_verifier", "gitplay_app_key", ...FLOW_COOKIES] as const;

const gone = { path: "/api/auth", maxAge: 0, httpOnly: true, secure: true, sameSite: "lax" as const };
export const clearAuthCookies = (res: NextResponse, except: readonly string[] = []) => {
  for (const name of AUTH_COOKIES) if (!except.includes(name)) res.cookies.set(name, "", gone);
};

/**
 * Starts a plain "prove you own this GitHub account" sign-in (no permissions asked, the token is revoked right
 * after it has been used to read the account's ID). Used by /admin and the deletion page.
 */
export function startWebSignIn(flowCookie: "gitplay_admin_flow" | "gitplay_del_flow", extraEnv: readonly string[] = []): NextResponse {
  const env = readEnv(["GITHUB_CLIENT_ID", "GITHUB_CALLBACK_URL", ...extraEnv]);
  if (!env || !sessionConfigured()) return new NextResponse("This sign-in is not configured.", { status: 500, headers: { "Cache-Control": "no-store" } });
  const state = randomBytes(32).toString("base64url");
  const url = new URL("https://github.com/login/oauth/authorize");
  url.searchParams.set("client_id", env.GITHUB_CLIENT_ID);
  url.searchParams.set("redirect_uri", env.GITHUB_CALLBACK_URL);
  url.searchParams.set("state", state);
  const res = NextResponse.redirect(url);
  res.headers.set("Cache-Control", "no-store");
  res.headers.set("Referrer-Policy", "no-referrer");
  clearAuthCookies(res, ["gitplay_oauth_state", flowCookie]);
  const opts = { path: "/api/auth", maxAge: 600, httpOnly: true, secure: true, sameSite: "lax" as const };
  res.cookies.set("gitplay_oauth_state", state, opts);
  res.cookies.set(flowCookie, "1", opts);
  return res;
}
