import { NextRequest, NextResponse } from "next/server";
import { safeEqual, sealToken } from "@/lib/crypto";
import { platform, requestTokens } from "@/lib/platform-oauth";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

function page(status: number, title: string, link?: string) {
  const action = link
    ? `<p>If GitPlay doesn’t open, tap the button.</p><a href="${link}">Open GitPlay</a><meta http-equiv="refresh" content="0;url=${link}">`
    : "<p>Go back to GitPlay and try again.</p>";
  const res = new NextResponse(
    `<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>${title} · GitPlay</title><style>:root{color-scheme:dark light}body{font:16px/1.5 system-ui,sans-serif;text-align:center;padding:30vh 2rem}</style><h1>${title}</h1>${action}`,
    {
      status,
      headers: {
        "Content-Type": "text/html; charset=utf-8",
        "Cache-Control": "no-store",
        "Referrer-Policy": "no-referrer",
        "Content-Security-Policy": "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'",
      },
    },
  );
  for (const name of ["gp_state", "gp_verifier", "gp_key"]) res.cookies.set(name, "", { path: "/api/oauth", maxAge: 0 });
  return res;
}

export async function GET(request: NextRequest, { params }: { params: Promise<{ provider: string }> }) {
  const { provider } = await params;
  const query = request.nextUrl.searchParams;
  const code = query.get("code");
  const state = query.get("state");
  const expected = request.cookies.get("gp_state")?.value;
  const key = request.cookies.get("gp_key")?.value;
  const verifier = request.cookies.get("gp_verifier")?.value;
  const p = platform(provider);
  // The state cookie is mandatory, and tied to the platform that started the flow.
  if (!p || !code || !state || !expected || !key || !verifier || !safeEqual(expected, `${provider}.${state}`)) {
    return page(400, "Sign-in failed");
  }
  const tokens = await requestTokens(p, { grant_type: "authorization_code", code, ...(p.pkce ? { code_verifier: verifier } : {}) });
  if (!tokens) return page(502, "Sign-in failed");
  try {
    return page(200, "You’re signed in", `gitplay://oauth?d=${sealToken(JSON.stringify(tokens), key)}`);
  } catch {
    return page(400, "Sign-in failed");
  }
}
