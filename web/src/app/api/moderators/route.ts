import { cookies } from "next/headers";
import { SESSION_COOKIE, readSession } from "@/lib/moderators";
import { LIMITS, cleanText, isFeedbackId, isStatus, recordFromRow } from "@/lib/feedback";
import { fail, json, readJson } from "@/lib/http";
import { PLACES } from "@/lib/notices";
import { allNotices } from "@/lib/notices-db";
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
    return json({ items: rows.map(recordFromRow).filter(Boolean), settings: await getSettings(), notices: await allNotices(), log: await query(`SELECT who, what, at FROM mod_log ORDER BY id DESC LIMIT 8`) });
  } catch {
    return fail(503, "unavailable");
  }
}

/** Every change is recorded with who made it, so a team of moderators can trust each other's work. */
export async function POST(req: Request) {
  const who = await signedIn();
  if (!sameOrigin(req) || !who) return fail(401, "unauthorized");
  const b = (await readJson(req, 65_536)) as Record<string, any> | undefined;
  if (!b) return fail(400, "invalid_json");
  const res = await apply(b);
  if (res.ok) {
    const n = Array.isArray(b.ids) ? b.ids.length : 0;
    const what = b.action === "settings" ? "changed the board rules"
      : b.action === "notice" ? `${b.remove ? "deleted" : "saved"} an announcement`
      : b.action === "unshot" ? `removed a screenshot from post ${b.ids?.[0]}`
      : b.action === "delete" ? `deleted ${n} post(s)`
      : `changed ${Object.keys(b.patch ?? {}).join(", ")} on post ${b.ids?.slice(0, 5).join(", ")}`;
    await query(`INSERT INTO mod_log (who, what) VALUES ($1, $2)`, [who.login, what.slice(0, 200)]).catch(() => undefined);
  }
  return res;
}

async function apply(b: Record<string, any>) {
  try {
    if (b.action === "settings") {
      for (const key of Object.keys(DEFAULTS)) {
        if (typeof b.settings?.[key] !== "string") continue;
        const value = cleanText(b.settings[key].slice(0, 2000), key === "blocked_words");
        await query(`INSERT INTO settings VALUES ($1, $2) ON CONFLICT (key) DO UPDATE SET value = $2`, [key, value]);
      }
      return json({ ok: true });
    }
    if (b.action === "notice") {
      const n = b.notice ?? {};
      const id = isFeedbackId(n.id) ? n.id : null;
      if (b.remove && id) {
        await query(`DELETE FROM announcements WHERE id = $1::bigint`, [id]);
        return json({ ok: true });
      }
      const message = cleanText(String(n.message ?? "").slice(0, 500), true);
      const link = String(n.link ?? "").trim().slice(0, 300);
      const places = PLACES.map((p) => p.id).filter((p) => Array.isArray(n.places) && n.places.includes(p));
      if (!message || !places.length) return fail(400, "Write a message and pick at least one place");
      if (link && !link.startsWith("https://")) return fail(400, "Link must start with https://");
      const v = [message, link || null, places.join(","), n.pinned === true, n.active !== false];
      if (id) await query(`UPDATE announcements SET message=$1, link=$2, places=$3, pinned=$4, active=$5 WHERE id=$6::bigint`, [...v, id]);
      else await query(`INSERT INTO announcements (message, link, places, pinned, active) VALUES ($1,$2,$3,$4,$5)`, v);
      return json({ ok: true });
    }
    const ids = Array.isArray(b.ids) ? b.ids.filter(isFeedbackId).slice(0, 200) : [];
    if (!ids.length) return fail(400, "Nothing selected");
    const where = `WHERE id = ANY($1::bigint[])`;
    if (b.action === "unshot") {
      const gone = [ids[0], Number(b.n) || 0];
      await query(`DELETE FROM feedback_images WHERE feedback_id = $1::bigint AND n = $2::int`, gone);
      await query(`UPDATE feedback SET shots = (SELECT string_agg(n::text, ',' ORDER BY n) FROM feedback_images WHERE feedback_id = $1::bigint) WHERE id = $1::bigint`, [ids[0]]);
      return json({ ok: true });
    }
    if (b.action === "delete") {
      await query(`DELETE FROM feedback ${where}`, [ids]);
      return json({ ok: true });
    }
    const p = b.patch ?? {};
    const sets: string[] = [];
    const params: unknown[] = [ids];
    const set = (col: string, v: unknown) => sets.push(`${col} = $${params.push(v)}`);
    if (typeof p.approved === "boolean") set("approved", p.approved);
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
