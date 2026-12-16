import { NextRequest, NextResponse } from "next/server";
import { randomBytes } from "node:crypto";
import { safeEqual, sealToken } from "@/lib/crypto";
import { readEnv } from "@/lib/env";
import { SESSION_COOKIE, createSession, isModeratorId } from "@/lib/moderators";
import { exchangeAuthorizationCode, fetchProfile, fetchUserAndRevoke, verifyAuthorizationCode } from "@/lib/github-oauth";
import { isAdminId } from "@/lib/admin";
import { ADMIN_COOKIE, DELETE_COOKIE, TTL_MS, createSession as createWebSession } from "@/lib/session";
import { storeConfigured } from "@/lib/store";
import { logAdmin, saveSignIn } from "@/lib/users-db";
import { AUTH_COOKIES, clearAuthCookies } from "@/lib/web-signin";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const CODE_RE = /^[A-Za-z0-9_-]{10,255}$/;
const STATE_RE = /^[A-Za-z0-9._~-]{8,256}$/;
const VERIFIER_RE = /^[A-Za-z0-9._~-]{43,128}$/; // RFC 7636
const NUMERIC_RE = /^\d{1,20}$/;

const STATE_COOKIE = "gitplay_oauth_state";
const PKCE_COOKIE = "gitplay_pkce_verifier";
const APP_KEY_COOKIE = "gitplay_app_key";
const APP_KEY_RE = /^[A-Za-z0-9_-]{43}$/;
const SEALED_RE = /^[A-Za-z0-9_-]{40,1024}$/;

function page(status: number, title: string, message: string): NextResponse {
  const body = `<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex">
<title>${title} · GitPlay</title>
<style>
:root{color-scheme:dark light}
body{margin:0;min-height:100dvh;display:grid;place-items:center;font:16px/1.5 system-ui,sans-serif;background:#09090b;color:#f4f4f5}
main{max-width:28rem;padding:2rem;text-align:center}
h1{font-size:1.4rem;margin:0 0 .5rem}p{margin:0 0 1.5rem;color:#a1a1aa}
a{color:#9dbbff}
@media (prefers-color-scheme:light){body{background:#fff;color:#18181b}p{color:#52525b}a{color:#1558d6}}
</style></head><body><main><h1>${title}</h1><p>${message}</p><a href="/">Back to GitPlay</a></main></body></html>`;

  const res = new NextResponse(body, {
    status,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
      "Referrer-Policy": "no-referrer",
      "X-Content-Type-Options": "nosniff",
      "Content-Security-Policy":
        "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
    },
  });
  for (const name of AUTH_COOKIES) {
    res.cookies.set(name, "", { path: "/api/auth", maxAge: 0, httpOnly: true, secure: true, sameSite: "lax" });
  }
  return res;
}

/** Page that hands the encrypted token to the Android app through its gitplay:// link. */
function handoffPage(sealed: string): NextResponse {
  const link = `gitplay://auth?d=${sealed}`; // sealed is base64url only (validated by the caller)
  const nonce = randomBytes(16).toString("base64");
  const body = `<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex">
<title>Signed in · GitPlay</title>
<style>
:root{color-scheme:dark light}
body{margin:0;min-height:100dvh;display:grid;place-items:center;font:16px/1.5 system-ui,sans-serif;background:#09090b;color:#f4f4f5}
main{max-width:28rem;padding:2rem;text-align:center}
h1{font-size:1.4rem;margin:0 0 .5rem}p{margin:0 0 1.5rem;color:#a1a1aa}
a.btn{display:inline-block;padding:.9rem 1.6rem;border-radius:999px;background:#9dbbff;color:#0b1b4d;font-weight:600;text-decoration:none}
@media (prefers-color-scheme:light){body{background:#fff;color:#18181b}p{color:#52525b}a.btn{background:#1558d6;color:#fff}}
</style></head><body><main><h1>You're signed in</h1><p>Returning to GitPlay… If nothing happens, tap the button.</p>
<a class="btn" href="${link}">Open GitPlay</a>
<script nonce="${nonce}">setTimeout(function(){location.href=${JSON.stringify(link)}},300)</script>
</main></body></html>`;

  const res = new NextResponse(body, {
    status: 200,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
      "Referrer-Policy": "no-referrer",
      "X-Content-Type-Options": "nosniff",
      "Content-Security-Policy": `default-src 'none'; style-src 'unsafe-inline'; script-src 'nonce-${nonce}'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`,
    },
  });
  for (const name of AUTH_COOKIES) {
    res.cookies.set(name, "", { path: "/api/auth", maxAge: 0, httpOnly: true, secure: true, sameSite: "lax" });
  }
  return res;
}

/** Shown after the GitHub App installation / Setup URL redirect: sends the user back into the Android app. */
function installedPage(): NextResponse {
  const link = "gitplay://installed";
  const nonce = randomBytes(16).toString("base64");
  const body = `<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex">
<title>Repository access saved · GitPlay</title>
<style>
:root{color-scheme:dark light}
body{margin:0;min-height:100dvh;display:grid;place-items:center;font:16px/1.5 system-ui,sans-serif;background:#09090b;color:#f4f4f5}
main{max-width:28rem;padding:2rem;text-align:center}
h1{font-size:1.4rem;margin:0 0 .5rem}p{margin:0 0 1.5rem;color:#a1a1aa}
a.btn{display:inline-block;padding:.9rem 1.6rem;border-radius:999px;background:#9dbbff;color:#0b1b4d;font-weight:600;text-decoration:none}
@media (prefers-color-scheme:light){body{background:#fff;color:#18181b}p{color:#52525b}a.btn{background:#1558d6;color:#fff}}
</style></head><body><main><h1>Repository access saved</h1><p>Returning to GitPlay… If nothing happens, tap the button.</p>
<a class="btn" href="${link}">Open GitPlay</a>
<script nonce="${nonce}">setTimeout(function(){location.href=${JSON.stringify(link)}},300)</script>
</main></body></html>`;

  return new NextResponse(body, {
    status: 200,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
      "Referrer-Policy": "no-referrer",
      "X-Content-Type-Options": "nosniff",
      "Content-Security-Policy": `default-src 'none'; style-src 'unsafe-inline'; script-src 'nonce-${nonce}'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`,
    },
  });
}

/**
 * Keeps the account record (see lib/accounts.ts for exactly what) when someone signs in to the app.
 * Best effort and time boxed: a slow or missing database must never stop the person from signing in.
 * The token is only used for the two reads and is never stored or logged.
 */
async function recordAccount(token: string): Promise<void> {
  if (!storeConfigured()) return;
  let timer: ReturnType<typeof setTimeout> | undefined;
  try {
    await Promise.race([
      (async () => {
        const profile = await fetchProfile(token);
        if (profile) await saveSignIn(profile);
      })(),
      new Promise<void>((resolve) => { timer = setTimeout(resolve, 6_000); }),
    ]);
  } catch {
    console.error("[auth] could not save the account record");
  } finally {
    clearTimeout(timer);
  }
}

async function handle(request: NextRequest) {
  const params = request.nextUrl.searchParams;

  // GitHub reported an error (e.g. the user denied access).
  if (params.has("error")) {
    const denied = params.get("error") === "access_denied";
    return page(
      denied ? 403 : 400,
      denied ? "Authorization declined" : "Authorization failed",
      denied
        ? "You chose not to authorize GitPlay. You can close this page and try again from the app."
        : "GitHub could not complete the authorization. Please try again from the app.",
    );
  }

  const code = params.get("code");

  // GitHub App installation / Setup URL redirect (no authorization code).
  if (!code) {
    const installationId = params.get("installation_id");
    if (installationId && NUMERIC_RE.test(installationId)) {
      return installedPage();
    }
    return page(400, "Invalid request", "The authorization response is missing required parameters.");
  }

  const state = params.get("state");
  if (!CODE_RE.test(code) || !state || !STATE_RE.test(state)) {
    return page(400, "Invalid request", "The authorization response is malformed.");
  }

  // CSRF check: when the flow set a state cookie, it must match exactly.
  const stateCookie = request.cookies.get(STATE_COOKIE)?.value;
  if (stateCookie !== undefined && !safeEqual(stateCookie, state)) {
    return page(400, "Invalid request", "The authorization state did not match. Please start again from the app.");
  }

  // PKCE: include the verifier when the flow stored one.
  const verifierCookie = request.cookies.get(PKCE_COOKIE)?.value;
  if (verifierCookie !== undefined && !VERIFIER_RE.test(verifierCookie)) {
    return page(400, "Invalid request", "The PKCE verifier is invalid. Please start again from the app.");
  }

  const env = readEnv(["GITHUB_CLIENT_ID", "GITHUB_CLIENT_SECRET", "GITHUB_CALLBACK_URL"] as const);
  if (!env) return page(500, "Server not configured", "Authorization is temporarily unavailable.");

  // Admin dashboard and data deletion sign-ins: prove who the person is, then drop the token.
  const adminFlow = request.cookies.get("gitplay_admin_flow") !== undefined;
  if (adminFlow || request.cookies.get("gitplay_del_flow") !== undefined) {
    const kind = adminFlow ? "admin" : "delete";
    const back = adminFlow ? "/admin" : "/delete-data";
    if (!stateCookie) return page(400, "Invalid request", `Please start again from ${back}.`);
    const got = await exchangeAuthorizationCode({
      clientId: env.GITHUB_CLIENT_ID, clientSecret: env.GITHUB_CLIENT_SECRET, redirectUri: env.GITHUB_CALLBACK_URL, code,
    });
    if (!got.ok) return page(400, "Sign-in failed", `Please try again from ${back}.`);
    const user = await fetchUserAndRevoke(env.GITHUB_CLIENT_ID, env.GITHUB_CLIENT_SECRET, got.token);
    if (!user) return page(502, "GitHub unavailable", "Could not read your GitHub account. Please try again in a moment.");
    if (kind === "admin" && !isAdminId(user.id)) return page(403, "No access", "This GitHub account is not an admin.");
    const session = createWebSession(kind, { id: user.id, login: user.login });
    if (!session) return page(500, "Server not configured", "Sign-in is temporarily unavailable.");
    const res = NextResponse.redirect(new URL(back, request.url));
    res.cookies.set(kind === "admin" ? ADMIN_COOKIE : DELETE_COOKIE, session, {
      path: "/", maxAge: TTL_MS[kind] / 1000, httpOnly: true, secure: true, sameSite: "lax",
    });
    clearAuthCookies(res);
    if (kind === "admin") await logAdmin(user.login, "signed in to the dashboard");
    return res;
  }

  if (request.cookies.get("gitplay_mod_flow")) {
    if (!stateCookie) return page(400, "Invalid request", "Please start again from /moderators.");
    const got = await exchangeAuthorizationCode({
      clientId: env.GITHUB_CLIENT_ID, clientSecret: env.GITHUB_CLIENT_SECRET, redirectUri: env.GITHUB_CALLBACK_URL, code,
    });
    if (!got.ok) return page(400, "Sign-in failed", "Please try again from /moderators.");
    const user = await fetchUserAndRevoke(env.GITHUB_CLIENT_ID, env.GITHUB_CLIENT_SECRET, got.token);
    const session = user && isModeratorId(user.id) ? createSession(user.id, user.login) : null;
    if (!session) return page(403, "No access", "This GitHub account is not a moderator.");
    const res = NextResponse.redirect(new URL("/moderators", request.url));
    res.cookies.set(SESSION_COOKIE, session, { path: "/", maxAge: 8 * 3600, httpOnly: true, secure: true, sameSite: "lax" });
    res.cookies.set("gitplay_mod_flow", "", { path: "/api/auth", maxAge: 0 });
    return res;
  }

  // App sign-in: the app's key cookie is present, so hand the (encrypted) token back to the app.
  const appKey = request.cookies.get(APP_KEY_COOKIE)?.value;
  if (appKey !== undefined) {
    if (!APP_KEY_RE.test(appKey)) {
      return page(400, "Invalid request", "The sign-in request is invalid. Please start again from the app.");
    }
    const exchanged = await exchangeAuthorizationCode({
      clientId: env.GITHUB_CLIENT_ID,
      clientSecret: env.GITHUB_CLIENT_SECRET,
      redirectUri: env.GITHUB_CALLBACK_URL,
      code,
      codeVerifier: verifierCookie,
    });
    if (exchanged.ok) {
      await recordAccount(exchanged.token);
      const sealed = sealToken(exchanged.token, appKey);
      if (SEALED_RE.test(sealed)) return handoffPage(sealed);
      return page(500, "Sign-in failed", "Something went wrong. Please try again from the app.");
    }
    switch (exchanged.reason) {
      case "invalid_code":
        return page(400, "Authorization expired", "This authorization code is invalid or has expired. Please try again from the app.");
      case "redirect_mismatch":
        return page(500, "Server not configured", "Authorization is temporarily unavailable.");
      default:
        return page(502, "GitHub unavailable", "Could not reach GitHub. Please try again in a moment.");
    }
  }

  const result = await verifyAuthorizationCode({
    clientId: env.GITHUB_CLIENT_ID,
    clientSecret: env.GITHUB_CLIENT_SECRET,
    redirectUri: env.GITHUB_CALLBACK_URL,
    code,
    codeVerifier: verifierCookie,
  });

  if (result.ok) {
    return page(200, "Authorization complete", "GitHub authorization succeeded. You can close this page and return to the GitPlay app.");
  }
  switch (result.reason) {
    case "invalid_code":
      return page(400, "Authorization expired", "This authorization code is invalid or has expired. Please try again from the app.");
    case "redirect_mismatch":
      return page(500, "Server not configured", "Authorization is temporarily unavailable.");
    default:
      return page(502, "GitHub unavailable", "Could not reach GitHub. Please try again in a moment.");
  }
}

export async function GET(request: NextRequest) {
  try {
    return await handle(request);
  } catch (e) {
    console.error(`[auth] callback failed unexpectedly: ${e instanceof Error ? e.name : "error"}`);
    return page(500, "Something went wrong", "Please try again from the app.");
  }
}
