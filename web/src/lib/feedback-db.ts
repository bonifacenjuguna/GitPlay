import { createHash } from "node:crypto";
import {
  CATEGORIES, isCategory, recordFromRow, toPublic,
  type CategoryId, type PublicItem, type StatusId, type Submission,
} from "@/lib/feedback";
import { batch, query } from "@/lib/store";

export type Sort = "new" | "top";
export type Counts = Record<CategoryId | "all", number>;

const sha = (s: string) => createHash("sha256").update(s).digest("hex");

/** Voters and visitors are only ever stored as salted hashes. */
const salt = () => process.env.FEEDBACK_SALT || "gitplay-feedback";
export const hashVoter = (voter: string) => sha(`${salt()}:voter:${voter}`).slice(0, 32);
export const hashAddress = (ip: string) => sha(`${salt()}:ip:${ip}`).slice(0, 24);

/** Fixed-window limiter. Returns false once `max` calls were made in `windowSec`. */
export async function allow(name: string, max: number, windowSec: number): Promise<boolean> {
  const rows = await query(
    `INSERT INTO rate_limits AS r (key, count, reset_at)
     VALUES ($1, 1, now() + make_interval(secs => $2::int))
     ON CONFLICT (key) DO UPDATE SET
       count    = CASE WHEN r.reset_at <= now() THEN 1 ELSE r.count + 1 END,
       reset_at = CASE WHEN r.reset_at <= now() THEN now() + make_interval(secs => $2::int) ELSE r.reset_at END
     RETURNING count`,
    [name, windowSec],
  );
  // Housekeeping: every so often drop windows that have ended, so the table never grows.
  if (Math.random() < 0.02) void query(`DELETE FROM rate_limits WHERE reset_at < now()`).catch(() => undefined);
  return Number(rows[0]?.count) <= max;
}

function emptyCounts(): Counts {
  const c = { all: 0 } as Counts;
  for (const cat of CATEGORIES) c[cat.id] = 0;
  return c;
}

export async function countByCategory(): Promise<Counts> {
  const rows = await query(`SELECT category, count(*)::int AS n FROM feedback WHERE NOT hidden AND approved GROUP BY category`);
  const counts = emptyCounts();
  for (const r of rows) {
    const cat = String(r.category);
    if (isCategory(cat)) {
      counts[cat] = Number(r.n) || 0;
      counts.all += counts[cat];
    }
  }
  return counts;
}

export async function createFeedback(sub: Submission, shots: string[] = [], approved = true): Promise<PublicItem> {
  const rows = await query(
    `WITH f AS (
       INSERT INTO feedback (category, title, body, steps, area, impact, author, version, android, device, created_at, approved, shots)
       VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13) RETURNING *
     ), i AS (
       INSERT INTO feedback_images (feedback_id, n, data)
       SELECT f.id, t.n, decode(t.d, 'base64') FROM f, unnest($14::text[]) WITH ORDINALITY AS t(d, n)
     )
     SELECT * FROM f`,
    [
      sub.category, sub.title, sub.body, sub.steps ?? null, sub.area ?? null, sub.impact ?? null,
      sub.author, sub.version ?? null, sub.android ?? null, sub.device ?? null, Date.now(),
      approved, shots.map((_, i) => i + 1).join(",") || null, shots,
    ],
  );
  const rec = recordFromRow(rows[0]);
  if (!rec) throw new Error("insert returned no row");
  return toPublic(rec, false);
}

export type Page = { items: PublicItem[]; total: number; counts: Counts; stages: Record<string, number> };

export async function listFeedback(opts: {
  category: CategoryId | "all";
  sort: Sort;
  offset: number;
  limit: number;
  voter?: string;
  status?: StatusId;
  q?: string;
}): Promise<Page> {
  const order = opts.sort === "top" ? "f.likes DESC, f.created_at DESC, f.id DESC" : "f.created_at DESC, f.id DESC";
  const voter = opts.voter ? hashVoter(opts.voter) : null;
  const [rows, counts, staged] = await Promise.all([
    query(
      `SELECT f.*, count(*) OVER()::int AS matched,
              ($4::text IS NOT NULL AND EXISTS (
                 SELECT 1 FROM feedback_likes l WHERE l.feedback_id = f.id AND l.voter = $4::text)) AS liked
         FROM feedback f
        WHERE NOT f.hidden AND f.approved AND ($1::text = 'all' OR f.category = $1::text)
          AND ($5::text IS NULL OR f.status = $5::text)
          AND ($6::text IS NULL OR strpos(lower(f.title || ' ' || f.body), lower($6::text)) > 0)
        ORDER BY f.pinned DESC, ${order}
        OFFSET $2 LIMIT $3`,
      [opts.category, opts.offset, opts.limit, voter, opts.status ?? null, opts.q || null],
    ),
    countByCategory(),
    query(`SELECT status, count(*)::int AS n FROM feedback WHERE NOT hidden AND approved AND status IS NOT NULL GROUP BY status`),
  ]);
  const items: PublicItem[] = [];
  for (const row of rows) {
    const rec = recordFromRow(row);
    if (rec) items.push(toPublic(rec, row.liked === true));
  }
  const stages = Object.fromEntries(staged.map((r) => [String(r.status), Number(r.n)]));
  return { items, total: Number(rows[0]?.matched) || 0, counts, stages };
}

/** Flips this voter's like. Returns null when the post does not exist. */
export async function toggleLike(id: string, voter: string): Promise<{ liked: boolean; likes: number } | null> {
  const v = hashVoter(voter);
  const [toggled, recount] = await batch([
    // Remove the like if it exists, otherwise add it (only for a post that exists).
    [
      `WITH del AS (DELETE FROM feedback_likes WHERE feedback_id = $1::bigint AND voter = $2 RETURNING 1),
            ins AS (INSERT INTO feedback_likes (feedback_id, voter)
                    SELECT $1::bigint, $2
                     WHERE NOT EXISTS (SELECT 1 FROM del)
                       AND EXISTS (SELECT 1 FROM feedback WHERE id = $1::bigint)
                    ON CONFLICT DO NOTHING
                    RETURNING 1)
       SELECT EXISTS (SELECT 1 FROM ins) AS liked`,
      [id, v],
    ],
    // The counter is recounted from the likes table, so it can never drift.
    [
      `UPDATE feedback SET likes = (SELECT count(*)::int FROM feedback_likes WHERE feedback_id = $1::bigint)
        WHERE id = $1::bigint RETURNING likes`,
      [id],
    ],
  ]);
  if (!recount[0]) return null;
  return { liked: toggled[0]?.liked === true, likes: Number(recount[0].likes) || 0 };
}

/** Moderation. `reply: null` or `status: null` clears the field. */
export async function updateFeedback(
  id: string,
  patch: { status?: StatusId | null; reply?: string | null },
): Promise<PublicItem | null> {
  const sets: string[] = [];
  const params: unknown[] = [id];
  if (patch.status !== undefined) { params.push(patch.status); sets.push(`status = $${params.length}`); }
  if (patch.reply !== undefined) { params.push(patch.reply || null); sets.push(`reply = $${params.length}`); }
  const rows = sets.length
    ? await query(`UPDATE feedback SET ${sets.join(", ")} WHERE id = $1::bigint RETURNING *`, params)
    : await query(`SELECT * FROM feedback WHERE id = $1::bigint`, params);
  const rec = recordFromRow(rows[0]);
  return rec ? toPublic(rec, false) : null;
}

export async function deleteFeedback(id: string): Promise<boolean> {
  const rows = await query(`DELETE FROM feedback WHERE id = $1::bigint RETURNING id`, [id]);
  return rows.length > 0;
}
