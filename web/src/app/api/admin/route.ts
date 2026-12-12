import { cookies } from "next/headers";
import { SESSION_COOKIE, readSession } from "@/lib/admin";
import { LIMITS, cleanText, isFeedbackId, isStatus, recordFromRow } from "@/lib/feedback";
import { fail, json, readJson } from "@/lib/http";
import { DEFAULTS, getSettings } from "@/lib/settings";
import { query } from "@/lib/store";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const signedIn = async () => readSession((await cookies()).get(SESSION_COOKIE)?.value);
const sameOrigin = (req: Request) => {
  try { return new URL(req.headers.get("origin") ?? "").host === req.headers.get("host"); } catch { return false; }
};

export async function GET() {
  if (!(await signedIn())) return fail(401, "unauthorized");
  try {
    const rows = await query(`SELECT * FROM feedback ORDER BY pinned DESC, created_at DESC LIMIT 1000`);
    return json({ items: rows.map(recordFromRow).filter(Boolean), settings: await getSettings() });
  } catch {
    return fail(503, "unavailable");
  }
}

export async function POST(req: Request) {
  if (!sameOrigin(req) || !(await signedIn())) return fail(401, "unauthorized");
  const b = (await readJson(req, 65_536)) as Record<string, any> | undefined;
  if (!b) return fail(400, "invalid_json");
  try {
    if (b.action === "settings") {
      for (const key of Object.keys(DEFAULTS)) {
        if (typeof b.settings?.[key] !== "string") continue;
        const value = cleanText(b.settings[key].slice(0, 2000), key === "blocked_words");
        if (key === "app_url" && value && !value.startsWith("https://")) return fail(400, "App link must start with https://");
        await query(`INSERT INTO settings VALUES ($1, $2) ON CONFLICT (key) DO UPDATE SET value = $2`, [key, value]);
      }
      return json({ ok: true });
    }
    const ids = Array.isArray(b.ids) ? b.ids.filter(isFeedbackId).slice(0, 200) : [];
    if (!ids.length) return fail(400, "Nothing selected");
    const where = `WHERE id = ANY($1::bigint[])`;
    if (b.action === "delete") {
      await query(`DELETE FROM feedback ${where}`, [ids]);
      return json({ ok: true });
    }
    const p = b.patch ?? {};
    const sets: string[] = [];
    const params: unknown[] = [ids];
    const set = (col: string, v: unknown) => sets.push(`${col} = $${params.push(v)}`);
    if (typeof p.pinned === "boolean") set("pinned", p.pinned);
    if (typeof p.hidden === "boolean") set("hidden", p.hidden);
    if (p.status === null || isStatus(p.status)) set("status", p.status);
    for (const [col, max] of [["title", LIMITS.titleMax], ["body", LIMITS.bodyMax], ["reply", LIMITS.replyMax]] as const) {
      if (typeof p[col] !== "string") continue;
      const v = cleanText(p[col], col !== "title").slice(0, max);
      if (v || col === "reply") set(col, v || null);
    }
    if (sets.length) await query(`UPDATE feedback SET ${sets.join(", ")} ${where}`, params);
    return json({ ok: true });
  } catch {
    return fail(503, "unavailable");
  }
}

export async function DELETE(req: Request) {
  if (!sameOrigin(req)) return fail(401, "unauthorized");
  (await cookies()).delete(SESSION_COOKIE);
  return json({ ok: true });
}
