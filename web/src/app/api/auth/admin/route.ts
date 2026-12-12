import { randomBytes } from "node:crypto";
import { NextResponse } from "next/server";
import { readEnv } from "@/lib/env";

export const dynamic = "force-dynamic";

export async function GET() {
  const env = readEnv(["GITHUB_CLIENT_ID", "GITHUB_CALLBACK_URL", "ADMIN_GITHUB_IDS", "ADMIN_SESSION_SECRET"] as const);
  if (!env) return new NextResponse("Admin is not configured.", { status: 500 });
  const state = randomBytes(32).toString("base64url");
  const url = new URL("https://github.com/login/oauth/authorize");
  url.searchParams.set("client_id", env.GITHUB_CLIENT_ID);
  url.searchParams.set("redirect_uri", env.GITHUB_CALLBACK_URL);
  url.searchParams.set("state", state);
  const res = NextResponse.redirect(url);
  const opts = { path: "/api/auth", maxAge: 600, httpOnly: true, secure: true, sameSite: "lax" as const };
  res.cookies.set("gitplay_oauth_state", state, opts);
  res.cookies.set("gitplay_admin_flow", "1", opts);
  res.cookies.set("gitplay_pkce_verifier", "", { ...opts, maxAge: 0 });
  res.cookies.set("gitplay_app_key", "", { ...opts, maxAge: 0 });
  return res;
}
