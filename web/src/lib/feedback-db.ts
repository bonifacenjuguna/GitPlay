import { createHash } from "node:crypto";
import {
  CATEGORIES, isCategory, recordFromHash, recordToHashArgs, toPublic, topScore,
  type CategoryId, type FeedbackRecord, type PublicItem, type StatusId, type Submission,
} from "@/lib/feedback";
import { run } from "@/lib/store";

const P = "gp:fb:";
const k = {
  seq: `${P}seq`,
  item: (id: string) => `${P}item:${id}`,
  likes: (id: string) => `${P}likes:${id}`,
  index: (sort: Sort, cat: CategoryId | "all") => `${P}idx:${sort}:${cat}`,
  counts: `${P}counts`,
  limit: (name: string) => `${P}rl:${name}`,
};

export type Sort = "new" | "top";
export type Counts = Record<CategoryId | "all", number>;

const sha = (s: string) => createHash("sha256").update(s).digest("hex");

/** Voters and visitors are only ever stored as salted hashes. */
const salt = () => process.env.FEEDBACK_SALT || "gitplay-feedback";
export const hashVoter = (voter: string) => sha(`${salt()}:voter:${voter}`).slice(0, 32);
export const hashAddress = (ip: string) => sha(`${salt()}:ip:${ip}`).slice(0, 24);

/** Fixed-window limiter. Returns false once `max` calls were made in `windowSec`. */
export async function allow(name: string, max: number, windowSec: number): Promise<boolean> {
  const key = k.limit(name);
  const [count] = await run([["INCR", key], ["EXPIRE", key, windowSec, "NX"]]);
  return Number(count) <= max;
}

function emptyCounts(): Counts {
  const c = { all: 0 } as Counts;
  for (const cat of CATEGORIES) c[cat.id] = 0;
  return c;
}

function parseCounts(flat: unknown): Counts {
  const counts = emptyCounts();
  if (Array.isArray(flat)) {
    for (let i = 0; i + 1 < flat.length; i += 2) {
      const key = String(flat[i]);
      if (key === "all" || isCategory(key)) counts[key] = Math.max(0, Math.trunc(Number(flat[i + 1]) || 0));
    }
  }
  return counts;
}

export async function createFeedback(sub: Submission): Promise<PublicItem> {
  const [seq] = await run([["INCR", k.seq]]);
  const rec: FeedbackRecord = { ...sub, id: String(seq), createdAt: Date.now(), likes: 0 };
  await run([
    ["HSET", k.item(rec.id), ...recordToHashArgs(rec)],
    ["ZADD", k.index("new", "all"), rec.createdAt, rec.id],
    ["ZADD", k.index("new", rec.category), rec.createdAt, rec.id],
    ["ZADD", k.index("top", "all"), topScore(0, rec.createdAt), rec.id],
    ["ZADD", k.index("top", rec.category), topScore(0, rec.createdAt), rec.id],
    ["HINCRBY", k.counts, "all", 1],
    ["HINCRBY", k.counts, rec.category, 1],
  ]);
  return toPublic(rec, false);
}

export type Page = { items: PublicItem[]; total: number; counts: Counts };

export async function listFeedback(opts: {
  category: CategoryId | "all";
  sort: Sort;
  offset: number;
  limit: number;
  voter?: string;
}): Promise<Page> {
  const key = k.index(opts.sort, opts.category);
  const [ids, total, counts] = await run([
    ["ZREVRANGE", key, opts.offset, opts.offset + opts.limit - 1],
    ["ZCARD", key],
    ["HGETALL", k.counts],
  ]);
  const idList = (Array.isArray(ids) ? ids : []).map(String);
  if (idList.length === 0) return { items: [], total: Number(total) || 0, counts: parseCounts(counts) };

  const voter = opts.voter ? hashVoter(opts.voter) : null;
  const cmds = idList.flatMap((id) => [
    ["HGETALL", k.item(id)] as const,
    voter ? (["SISMEMBER", k.likes(id), voter] as const) : (["ECHO", "0"] as const),
  ]);
  const replies = await run(cmds.map((c) => [...c]));

  const items: PublicItem[] = [];
  for (let i = 0; i < idList.length; i++) {
    const rec = recordFromHash(replies[i * 2]);
    if (rec) items.push(toPublic(rec, Number(replies[i * 2 + 1]) === 1));
  }
  return { items, total: Number(total) || 0, counts: parseCounts(counts) };
}

/** Flips this voter's like. Returns null when the post does not exist. */
export async function toggleLike(id: string, voter: string): Promise<{ liked: boolean; likes: number } | null> {
  const v = hashVoter(voter);
  const [meta, had] = await run([
    ["HMGET", k.item(id), "category", "createdAt"],
    ["SISMEMBER", k.likes(id), v],
  ]);
  const [category, createdAtRaw] = Array.isArray(meta) ? meta : [];
  if (!isCategory(category)) return null;
  const createdAt = Number(createdAtRaw) || 0;

  const liked = Number(had) !== 1;
  const [, card] = await run([[liked ? "SADD" : "SREM", k.likes(id), v], ["SCARD", k.likes(id)]]);
  const likes = Number(card) || 0;
  const score = topScore(likes, createdAt);
  await run([
    ["HSET", k.item(id), "likes", likes],
    // XX: only touch posts that still exist, so a like racing a delete cannot bring one back.
    ["ZADD", k.index("top", "all"), "XX", score, id],
    ["ZADD", k.index("top", category), "XX", score, id],
  ]);
  return { liked, likes };
}

/** Moderation. `reply: ""` or `status: null` clears the field. */
export async function updateFeedback(
  id: string,
  patch: { status?: StatusId | null; reply?: string | null },
): Promise<PublicItem | null> {
  const key = k.item(id);
  const cmds: (string | number)[][] = [];
  if (patch.status !== undefined) cmds.push(patch.status ? ["HSET", key, "status", patch.status] : ["HDEL", key, "status"]);
  if (patch.reply !== undefined) cmds.push(patch.reply ? ["HSET", key, "reply", patch.reply] : ["HDEL", key, "reply"]);
  const [exists] = await run([["EXISTS", key]]);
  if (Number(exists) !== 1) return null;
  if (cmds.length) await run(cmds);
  const [flat] = await run([["HGETALL", key]]);
  const rec = recordFromHash(flat);
  return rec ? toPublic(rec, false) : null;
}

export async function deleteFeedback(id: string): Promise<boolean> {
  const [category] = await run([["HGET", k.item(id), "category"]]);
  if (!isCategory(category)) return false;
  await run([
    ["DEL", k.item(id)],
    ["DEL", k.likes(id)],
    ["ZREM", k.index("new", "all"), id],
    ["ZREM", k.index("new", category), id],
    ["ZREM", k.index("top", "all"), id],
    ["ZREM", k.index("top", category), id],
    ["HINCRBY", k.counts, "all", -1],
    ["HINCRBY", k.counts, category, -1],
  ]);
  return true;
}
