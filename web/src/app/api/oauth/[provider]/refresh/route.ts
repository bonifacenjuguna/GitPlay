import { NextRequest, NextResponse } from "next/server";
import { platform, requestTokens } from "@/lib/platform-oauth";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

/** Renews an expired sign-in. The client secret stays here; tokens are passed through and never kept. */
export async function POST(request: NextRequest, { params }: { params: Promise<{ provider: string }> }) {
  const headers = { "Cache-Control": "no-store" };
  const p = platform((await params).provider);
  if (!p) return new NextResponse(null, { status: 500, headers });
  const token = await request.json().then((b) => b?.refresh_token).catch(() => null);
  if (typeof token !== "string" || !token || token.length > 8192) return new NextResponse(null, { status: 400, headers });
  const tokens = await requestTokens(p, { grant_type: "refresh_token", refresh_token: token });
  return tokens ? NextResponse.json(tokens, { headers }) : new NextResponse(null, { status: 401, headers });
}
