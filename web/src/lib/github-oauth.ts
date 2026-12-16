import { cleanAvatar, isGithubId, isGithubLogin, parseScopes, primaryVerifiedEmail } from "@/lib/accounts";

export type ExchangeFailure = { ok: false; reason: "invalid_code" | "redirect_mismatch" | "upstream" };
export type ExchangeResult = { ok: true } | ExchangeFailure;
export type TokenResult = { ok: true; token: string } | ExchangeFailure;

interface ExchangeInput {
  clientId: string;
  clientSecret: string;
  redirectUri: string;
  code: string;
  codeVerifier?: string;
}

/**
 * Exchanges an authorization code using the GitHub App credentials (server-side only).
 *
 * The resulting access token is NEVER returned, logged or stored: this endpoint has no
 * database and no session. It confirms the authorization flow works end to end, then
 * revokes the token on a best-effort basis so no unused credential is left behind.
 */
export async function verifyAuthorizationCode(input: ExchangeInput): Promise<ExchangeResult> {
  const result = await exchangeAuthorizationCode(input);
  if (!result.ok) return result;
  await revokeToken(input.clientId, input.clientSecret, result.token);
  return { ok: true };
}

/**
 * Exchanges an authorization code and returns the token. Only the app hand-off flow uses this:
 * the caller must encrypt the token before it leaves the server and must never log it.
 */
export async function exchangeAuthorizationCode(input: ExchangeInput): Promise<TokenResult> {
  let data: { access_token?: unknown; error?: unknown };
  try {
    const res = await fetch("https://github.com/login/oauth/access_token", {
      method: "POST",
      headers: {
        Accept: "application/json",
        "Content-Type": "application/json",
        "User-Agent": "GitPlay-Backend",
      },
      body: JSON.stringify({
        client_id: input.clientId,
        client_secret: input.clientSecret,
        code: input.code,
        redirect_uri: input.redirectUri,
        ...(input.codeVerifier ? { code_verifier: input.codeVerifier } : {}),
      }),
      cache: "no-store",
      signal: AbortSignal.timeout(10_000),
    });
    data = await res.json();
  } catch {
    console.error("[auth] token exchange failed: upstream error");
    return { ok: false, reason: "upstream" };
  }

  if (typeof data.access_token === "string" && data.access_token.length > 0) {
    return { ok: true, token: data.access_token };
  }

  const err = typeof data.error === "string" && /^[a-z_]{1,64}$/.test(data.error) ? data.error : "unknown";
  console.warn(`[auth] token exchange rejected: ${err}`);
  if (err === "redirect_uri_mismatch") return { ok: false, reason: "redirect_mismatch" };
  if (err === "bad_verification_code" || err === "incorrect_client_credentials") {
    return { ok: false, reason: "invalid_code" };
  }
  return { ok: false, reason: "upstream" };
}

async function revokeToken(clientId: string, clientSecret: string, token: string): Promise<void> {
  try {
    await fetch(`https://api.github.com/applications/${encodeURIComponent(clientId)}/token`, {
      method: "DELETE",
      headers: {
        Accept: "application/vnd.github+json",
        "Content-Type": "application/json",
        "User-Agent": "GitPlay-Backend",
        "X-GitHub-Api-Version": "2022-11-28",
        Authorization: `Basic ${Buffer.from(`${clientId}:${clientSecret}`).toString("base64")}`,
      },
      body: JSON.stringify({ access_token: token }),
      cache: "no-store",
      signal: AbortSignal.timeout(5_000),
    });
  } catch {
    // Best effort only.
  }
}

/**
 * Deletes the user's whole authorization of this OAuth app (every token plus the remembered consent).
 * GitHub skips its permission page for anyone who already authorized the app, even when new scopes are
 * requested; with the grant gone, the next sign-in shows the full permission page again.
 * The token is only used for this one call: it is not logged, stored or returned.
 */
export type GrantResult = "revoked" | "wrong_app" | "rejected" | "unreachable";

export async function revokeGrant(clientId: string, clientSecret: string, token: string): Promise<GrantResult> {
  try {
    const res = await fetch(`https://api.github.com/applications/${encodeURIComponent(clientId)}/grant`, {
      method: "DELETE",
      headers: {
        Accept: "application/vnd.github+json",
        "Content-Type": "application/json",
        "User-Agent": "GitPlay-Backend",
        "X-GitHub-Api-Version": "2022-11-28",
        Authorization: `Basic ${Buffer.from(`${clientId}:${clientSecret}`).toString("base64")}`,
      },
      body: JSON.stringify({ access_token: token }),
      cache: "no-store",
      signal: AbortSignal.timeout(8_000),
    });
    if (res.status === 204) return "revoked";
    // 404: GitHub does not know this token for this app (the app signed in with a different client ID, or the token is dead).
    if (res.status === 404) return "wrong_app";
    console.warn(`[auth] grant reset rejected: ${res.status}`);
    return "rejected";
  } catch {
    return "unreachable";
  }
}

/** Who signed in (moderators, admins and the deletion page): reads the account, then revokes the token straight away. */
export async function fetchUserAndRevoke(clientId: string, clientSecret: string, token: string) {
  try {
    const res = await fetch("https://api.github.com/user", {
      headers: { Authorization: `Bearer ${token}`, "User-Agent": "GitPlay-Backend" },
      cache: "no-store",
      signal: AbortSignal.timeout(10_000),
    });
    const u = await res.json();
    return res.ok ? { id: String(u.id), login: String(u.login), avatar: cleanAvatar(u.avatar_url) } : null;
  } catch {
    return null;
  } finally {
    await revokeToken(clientId, clientSecret, token);
  }
}

export type GithubProfile = {
  githubId: string;
  username: string;
  avatarUrl: string | null;
  scopes: string[];
  /** undefined = could not be read (no permission or GitHub did not answer), null = read, and there is no primary verified address. */
  email: string | null | undefined;
};

/**
 * App sign-in only. Reads the few fields GitPlay keeps (ID, username, avatar, granted scopes, primary verified email)
 * with the token the person just authorized. Nothing else is requested, and the token is not stored or logged here.
 * Returns null when GitHub does not answer in time; the sign-in itself must never depend on this.
 */
export async function fetchProfile(token: string): Promise<GithubProfile | null> {
  const get = (path: string) =>
    fetch(`https://api.github.com${path}`, {
      headers: { Authorization: `Bearer ${token}`, Accept: "application/vnd.github+json", "User-Agent": "GitPlay-Backend", "X-GitHub-Api-Version": "2022-11-28" },
      cache: "no-store",
      signal: AbortSignal.timeout(4_000),
    });
  try {
    const [user, emails] = await Promise.all([get("/user"), get("/user/emails").catch(() => null)]);
    if (!user.ok) return null;
    const u = await user.json();
    if (!isGithubId(String(u.id)) || !isGithubLogin(u.login)) return null;
    let email: string | null | undefined;
    if (emails?.ok) email = primaryVerifiedEmail(await emails.json().catch(() => null));
    return {
      githubId: String(u.id),
      username: u.login,
      avatarUrl: cleanAvatar(u.avatar_url),
      scopes: parseScopes(user.headers.get("x-oauth-scopes")),
      email,
    };
  } catch {
    return null;
  }
}
