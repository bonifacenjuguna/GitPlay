/**
 * Minimal Redis-over-HTTP client (Upstash REST protocol, also what Vercel's Upstash / KV integration provides).
 * No dependency: one POST to /pipeline runs several commands in order.
 */

export class StoreError extends Error {
  constructor(message: string, readonly unconfigured = false) {
    super(message);
  }
}

type Command = ReadonlyArray<string | number>;

function config(): { url: string; token: string } | null {
  const url = process.env.KV_REST_API_URL || process.env.UPSTASH_REDIS_REST_URL;
  const token = process.env.KV_REST_API_TOKEN || process.env.UPSTASH_REDIS_REST_TOKEN;
  if (!url || !token) return null;
  return { url: url.replace(/\/+$/, ""), token };
}

export const storeConfigured = (): boolean => config() !== null;

/** Runs commands in order and returns each result. Throws StoreError if the store is missing or any command fails. */
export async function run(commands: Command[]): Promise<unknown[]> {
  const c = config();
  if (!c) throw new StoreError("feedback storage is not configured", true);
  let res: Response;
  try {
    res = await fetch(`${c.url}/pipeline`, {
      method: "POST",
      headers: { Authorization: `Bearer ${c.token}`, "Content-Type": "application/json" },
      body: JSON.stringify(commands.map((cmd) => cmd.map(String))),
      cache: "no-store",
      signal: AbortSignal.timeout(8000),
    });
  } catch {
    throw new StoreError("feedback storage is unreachable");
  }
  if (!res.ok) throw new StoreError(`feedback storage answered ${res.status}`);
  const replies = (await res.json()) as { result?: unknown; error?: string }[];
  return replies.map((r) => {
    if (r.error) throw new StoreError(r.error);
    return r.result;
  });
}
