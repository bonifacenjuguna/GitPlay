import { readEnv } from "@/lib/env";

const AZURE_SCOPE = "499b84ac-1321-427f-aa17-267ca6975798/.default offline_access"; // Azure DevOps

export type Tokens = { access_token: string; refresh_token: string; expires_in: number };

/** OAuth settings for a platform, or null when it is unknown or its variables are missing. */
export function platform(name: string) {
  const prefix = ({ gitlab: "GITLAB", bitbucket: "BITBUCKET", azure: "MICROSOFT" } as const)[name as "gitlab"];
  if (!prefix) return null;
  const env = readEnv([`${prefix}_CLIENT_ID`, `${prefix}_CLIENT_SECRET`, "NEXT_PUBLIC_SITE_URL"]);
  if (!env) return null;
  const tenant = process.env.MICROSOFT_TENANT?.trim() || "organizations";
  const base =
    name === "gitlab" ? "https://gitlab.com/oauth"
    : name === "bitbucket" ? "https://bitbucket.org/site/oauth2"
    : `https://login.microsoftonline.com/${tenant}/oauth2/v2.0`;
  return {
    id: env[`${prefix}_CLIENT_ID`],
    secret: env[`${prefix}_CLIENT_SECRET`],
    redirect: `${env.NEXT_PUBLIC_SITE_URL.replace(/\/$/, "")}/api/oauth/${name}/callback`,
    authorize: `${base}/authorize`,
    token: name === "bitbucket" ? `${base}/access_token` : `${base}/token`,
    // Bitbucket takes its scopes from the consumer's settings.
    scope: name === "gitlab" ? "api read_user" : name === "azure" ? AZURE_SCOPE : "",
    pkce: name !== "bitbucket",
    basic: name === "bitbucket",
  };
}

/** Exchanges a code or refresh token. Nothing here is logged or stored. */
export async function requestTokens(p: NonNullable<ReturnType<typeof platform>>, grant: Record<string, string>): Promise<Tokens | null> {
  const body = new URLSearchParams(grant);
  const headers: Record<string, string> = { Accept: "application/json", "Content-Type": "application/x-www-form-urlencoded" };
  if (p.basic) headers.Authorization = `Basic ${Buffer.from(`${p.id}:${p.secret}`).toString("base64")}`;
  else {
    body.set("client_id", p.id);
    body.set("client_secret", p.secret);
  }
  if (grant.grant_type === "authorization_code") body.set("redirect_uri", p.redirect);
  try {
    const res = await fetch(p.token, { method: "POST", headers, body, cache: "no-store", signal: AbortSignal.timeout(10_000) });
    const data = await res.json();
    if (!res.ok || typeof data.access_token !== "string") return null;
    return { access_token: data.access_token, refresh_token: String(data.refresh_token ?? grant.refresh_token ?? ""), expires_in: Number(data.expires_in) || 3600 };
  } catch {
    return null;
  }
}
