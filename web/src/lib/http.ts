import { NextResponse } from "next/server";

export const json = (body: unknown, status = 200, headers?: Record<string, string>) =>
  NextResponse.json(body, { status, headers });

export const fail = (status: number, error: string, extra?: Record<string, unknown>, headers?: Record<string, string>) =>
  json({ error, ...extra }, status, headers);

/** The caller's address as Vercel reports it. Used only to rate-limit, and only ever stored hashed. */
export function clientAddress(req: Request): string {
  const forwarded = req.headers.get("x-forwarded-for")?.split(",")[0]?.trim();
  return forwarded || req.headers.get("x-real-ip") || "unknown";
}

/** Reads a JSON body without trusting its size. Returns undefined for anything oversized or malformed. */
export async function readJson(req: Request, maxBytes = 16_384): Promise<unknown | undefined> {
  const declared = Number(req.headers.get("content-length") ?? 0);
  if (declared > maxBytes) return undefined;
  const text = await req.text();
  if (text.length > maxBytes) return undefined;
  try {
    return JSON.parse(text);
  } catch {
    return undefined;
  }
}
