import { randomBytes } from "node:crypto";
import { NextResponse } from "next/server";
import { readEnv } from "@/lib/env";

export const dynamic = "force-dynamic";

async function handle() {
  const env = readEnv(["GITHUB_CLIENT_ID", "GITHUB_CALLBACK_URL", "MODERATORS_GITHUB_IDS", "MODERATORS_SESSION_SECRET"] as const);
  if (!env) return new NextResponse("Moderation is not configured.", { status: 500 });
  const state = randomBytes(32).toString("base64url");
  const url = new URL("https://github.com/login/oauth/authorize");
  url.searchParams.set("client_id", env.GITHUB_CLIENT_ID);
  url.searchParams.set("redirect_uri", env.GITHUB_CALLBACK_URL);
  url.searchParams.set("state", state);
  const res = NextResponse.redirect(url);
  const opts = { path: "/api/auth", maxAge: 600, httpOnly: true, secure: true, sameSite: "lax" as const };
  res.cookies.set("gitplay_oauth_state", state, opts);
  res.cookies.set("gitplay_mod_flow", "1", opts);
  res.cookies.set("gitplay_pkce_verifier", "", { ...opts, maxAge: 0 });
  res.cookies.set("gitplay_app_key", "", { ...opts, maxAge: 0 });
  res.cookies.set("gitplay_admin_flow", "", { ...opts, maxAge: 0 });
  res.cookies.set("gitplay_del_flow", "", { ...opts, maxAge: 0 });
  return res;
}

export async function GET() {
  try {
    return await handle();
  } catch {
    console.error("[auth] moderator sign-in failed unexpectedly");
    return new NextResponse("Something went wrong. Please try again.", { status: 500 });
  }
}
