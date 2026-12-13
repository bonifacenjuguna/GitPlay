/** Reads a JSON body without trusting its size. Returns undefined for anything oversized or malformed. */
export async function readJson(req: Request, maxBytes = 16_384): Promise<unknown | undefined> {
  const declared = Number(req.headers.get("content-length") ?? 0);
  if (declared > maxBytes) return undefined;
  let text: string;
  try {
    text = await req.text();
  } catch {
    return undefined; // the caller hung up mid-upload
  }
  if (Buffer.byteLength(text, "utf8") > maxBytes) return undefined;
  try {
    return JSON.parse(text);
  } catch {
    return undefined;
  }
}
