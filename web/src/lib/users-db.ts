import {
  DORMANT_DAYS, EXPECTED_SCOPES, PURGE_DAYS, accountFromRow, fillDays,
  type Account, type Cohort, type DayPoint, type Overview, type ScopeRow, type SegmentId, type SortId,
} from "@/lib/accounts";
import { batch, query } from "@/lib/store";

export type Profile = {
  githubId: string;
  username: string;
  avatarUrl: string | null;
  scopes: string[];
  /** undefined = GitHub would not say (no permission, or the call failed); the saved email is then left alone. */
  email: string | null | undefined;
};

/** Creates the account on first sign-in; on later ones refreshes the username, scopes, avatar and last sign-in date. */
export async function saveSignIn(p: Profile): Promise<void> {
  await query(
    `INSERT INTO github_users AS u (github_id, username, email, scopes, avatar_url)
     VALUES ($1::bigint, $2, $3, $4, $5)
     ON CONFLICT (github_id) DO UPDATE SET
       username = EXCLUDED.username,
       email = CASE WHEN $6::boolean THEN EXCLUDED.email ELSE u.email END,
       scopes = EXCLUDED.scopes,
       avatar_url = EXCLUDED.avatar_url,
       last_sign_in = now()`,
    [p.githubId, p.username, p.email ?? null, p.scopes.join(" "), p.avatarUrl, p.email !== undefined],
  );
}

export async function getAccount(githubId: string): Promise<Account | null> {
  const rows = await query(`SELECT * FROM github_users WHERE github_id = $1::bigint`, [githubId]);
  return rows[0] ? accountFromRow(rows[0]) : null;
}

/** The owner's own deletion: the row goes at once. With `feedback`, their board posts (matched by username) go too. */
export async function deleteOwnData(githubId: string, username: string, feedback: boolean): Promise<{ account: boolean; posts: number }> {
  const statements: [string, unknown[]][] = [[`DELETE FROM github_users WHERE github_id = $1::bigint RETURNING github_id`, [githubId]]];
  if (feedback) statements.push([`DELETE FROM feedback WHERE lower(author) = lower($1) RETURNING id`, [username]]);
  const [gone, posts] = await batch(statements);
  return { account: gone.length > 0, posts: posts?.length ?? 0 };
}

export async function scheduleDeletion(githubId: string): Promise<boolean> {
  const r = await query(`UPDATE github_users SET deletion_requested_at = now() WHERE github_id = $1::bigint AND deletion_requested_at IS NULL RETURNING github_id`, [githubId]);
  return r.length > 0;
}
export async function cancelDeletion(githubId: string): Promise<boolean> {
  const r = await query(`UPDATE github_users SET deletion_requested_at = NULL WHERE github_id = $1::bigint AND deletion_requested_at IS NOT NULL RETURNING github_id`, [githubId]);
  return r.length > 0;
}
export async function deleteAccount(githubId: string): Promise<boolean> {
  return (await query(`DELETE FROM github_users WHERE github_id = $1::bigint RETURNING github_id`, [githubId])).length > 0;
}

export type PurgeResult = { at: string; removed: number; logsTrimmed: number };

/** Deletes every account whose deletion date is PURGE_DAYS old, and trims the admin log. Called by the daily cron job and by "Run purge now". */
export async function purgeDue(): Promise<PurgeResult> {
  const [gone, logs] = await batch([
    [`DELETE FROM github_users WHERE deletion_requested_at IS NOT NULL AND deletion_requested_at <= now() - make_interval(days => $1::int) RETURNING github_id`, [PURGE_DAYS]],
    [`DELETE FROM admin_log WHERE at < now() - interval '90 days' RETURNING id`],
  ]);
  const result: PurgeResult = { at: new Date().toISOString(), removed: gone.length, logsTrimmed: logs.length };
  await query(`INSERT INTO settings VALUES ('purge_last_run', $1) ON CONFLICT (key) DO UPDATE SET value = $1`, [JSON.stringify(result)]);
  return result;
}

export async function lastPurge(): Promise<PurgeResult | null> {
  const rows = await query(`SELECT value FROM settings WHERE key = 'purge_last_run'`);
  try {
    return rows[0] ? (JSON.parse(String(rows[0].value)) as PurgeResult) : null;
  } catch {
    return null;
  }
}

// ---------- dashboard ----------

const EXPECTED = [...EXPECTED_SCOPES];
const LIMITED = `(scopes <> '' AND NOT (string_to_array(scopes, ' ') @> $EXP::text[]))`;

export async function overview(): Promise<Overview> {
  const r = (await query(
    `SELECT count(*)::int AS total,
       count(*) FILTER (WHERE first_sign_in >= now() - interval '1 day')::int AS new1d,
       count(*) FILTER (WHERE first_sign_in >= now() - interval '7 days')::int AS new7d,
       count(*) FILTER (WHERE first_sign_in >= now() - interval '30 days')::int AS new30d,
       count(*) FILTER (WHERE last_sign_in >= now() - interval '1 day')::int AS active1d,
       count(*) FILTER (WHERE last_sign_in >= now() - interval '7 days')::int AS active7d,
       count(*) FILTER (WHERE last_sign_in >= now() - interval '30 days')::int AS active30d,
       count(*) FILTER (WHERE last_sign_in < now() - make_interval(days => $2::int))::int AS dormant,
       count(*) FILTER (WHERE deletion_requested_at IS NOT NULL)::int AS pending,
       count(*) FILTER (WHERE email IS NULL)::int AS no_email,
       count(*) FILTER (WHERE scopes = '')::int AS no_scope_list,
       count(*) FILTER (WHERE ${LIMITED.replace("$EXP", "$1")})::int AS limited
     FROM github_users`,
    [EXPECTED, DORMANT_DAYS],
  ))[0] ?? {};
  const n = (k: string) => Number(r[k] ?? 0);
  return {
    total: n("total"), new1d: n("new1d"), new7d: n("new7d"), new30d: n("new30d"),
    active1d: n("active1d"), active7d: n("active7d"), active30d: n("active30d"),
    dormant: n("dormant"), pending: n("pending"), noEmail: n("no_email"), noScopeList: n("no_scope_list"), limited: n("limited"),
  };
}

/** New accounts and last-seen dates per day, 30 days. "Last seen" is the day of each person's latest sign-in. */
export async function dailySeries(days = 30): Promise<DayPoint[]> {
  const [created, seen] = await batch([
    [`SELECT to_char(first_sign_in AT TIME ZONE 'UTC', 'YYYY-MM-DD') AS d, count(*)::int AS n FROM github_users WHERE first_sign_in >= now() - make_interval(days => $1::int) GROUP BY 1`, [days]],
    [`SELECT to_char(last_sign_in AT TIME ZONE 'UTC', 'YYYY-MM-DD') AS d, count(*)::int AS n FROM github_users WHERE last_sign_in >= now() - make_interval(days => $1::int) GROUP BY 1`, [days]],
  ]);
  const map = (rows: Record<string, unknown>[]) => Object.fromEntries(rows.map((x) => [String(x.d), Number(x.n)]));
  return fillDays(map(created), map(seen), days);
}

export async function scopeCoverage(): Promise<ScopeRow[]> {
  const rows = await query(
    `SELECT s AS scope, count(*)::int AS granted FROM github_users, unnest(string_to_array(scopes, ' ')) AS s
     WHERE scopes <> '' GROUP BY s ORDER BY granted DESC, s`,
  );
  return rows.map((x) => ({ scope: String(x.scope), granted: Number(x.granted) }));
}

export async function cohorts(weeks = 12): Promise<Cohort[]> {
  const rows = await query(
    `SELECT to_char(date_trunc('week', first_sign_in AT TIME ZONE 'UTC'), 'YYYY-MM-DD') AS week,
       count(*)::int AS size,
       count(*) FILTER (WHERE last_sign_in >= first_sign_in + interval '1 day')::int AS returned,
       count(*) FILTER (WHERE last_sign_in >= now() - interval '7 days')::int AS active7d,
       count(*) FILTER (WHERE last_sign_in >= now() - interval '30 days')::int AS active30d
     FROM github_users
     WHERE first_sign_in >= date_trunc('week', now()) - make_interval(weeks => $1::int)
     GROUP BY 1 ORDER BY 1 DESC`,
    [weeks - 1],
  );
  return rows.map((x) => ({
    week: String(x.week), size: Number(x.size), returned: Number(x.returned), active7d: Number(x.active7d), active30d: Number(x.active30d),
  }));
}

export type UserQuery = { q: string; segment: SegmentId; sort: SortId; page: number; pageSize: number };

const likeEscape = (s: string) => s.replace(/[\\%_]/g, (c) => `\\${c}`);

export async function listAccounts(o: UserQuery): Promise<{ rows: Account[]; total: number }> {
  const params: unknown[] = [];
  const add = (v: unknown) => `$${params.push(v)}`;
  const where: string[] = [];
  const q = o.q.trim().replace(/^@/, "");
  if (q) {
    const like = add(`%${likeEscape(q.toLowerCase())}%`);
    where.push(/^\d{1,20}$/.test(q)
      ? `(github_id = ${add(q)}::bigint OR lower(username) LIKE ${like} OR lower(email) LIKE ${like})`
      : `(lower(username) LIKE ${like} OR lower(email) LIKE ${like})`);
  }
  // Built lazily: a placeholder that no statement uses makes Postgres refuse the query.
  const seg: Partial<Record<SegmentId, () => string>> = {
    new: () => `first_sign_in >= now() - interval '7 days'`,
    active: () => `last_sign_in >= now() - interval '7 days'`,
    dormant: () => `last_sign_in < now() - make_interval(days => ${add(DORMANT_DAYS)}::int)`,
    limited: () => LIMITED.replace("$EXP", add(EXPECTED)),
    noemail: () => `email IS NULL`,
    pending: () => `deletion_requested_at IS NOT NULL`,
  };
  const segment = seg[o.segment];
  if (segment) where.push(segment());
  const order = { seen: "last_sign_in DESC", joined: "first_sign_in DESC", name: "lower(username) ASC" }[o.sort];
  const limit = add(o.pageSize);
  const offset = add(o.page * o.pageSize);
  const rows = await query(
    `SELECT *, (count(*) OVER())::int AS total FROM github_users ${where.length ? `WHERE ${where.join(" AND ")}` : ""}
     ORDER BY ${order}, github_id LIMIT ${limit} OFFSET ${offset}`,
    params,
  );
  return { rows: rows.map(accountFromRow), total: Number(rows[0]?.total ?? 0) };
}

/** Everything for the CSV export (capped so one click can never pull an unbounded table). */
export async function allAccounts(max = 50_000): Promise<Account[]> {
  return (await query(`SELECT * FROM github_users ORDER BY first_sign_in, github_id LIMIT $1::int`, [max])).map(accountFromRow);
}

export async function pendingQueue(): Promise<Account[]> {
  return (await query(`SELECT * FROM github_users WHERE deletion_requested_at IS NOT NULL ORDER BY deletion_requested_at, github_id LIMIT 500`)).map(accountFromRow);
}

export async function logAdmin(who: string, what: string): Promise<void> {
  await query(`INSERT INTO admin_log (who, what) VALUES ($1, $2)`, [who, what.slice(0, 200)]).catch(() => undefined);
}

export async function adminActivity(limit = 100): Promise<{ who: string; what: string; at: string; source: "admin" | "moderator" }[]> {
  const rows = await query(
    `SELECT who, what, at, source FROM (
       SELECT who, what, at, 'admin' AS source FROM admin_log
       UNION ALL SELECT who, what, at, 'moderator' AS source FROM mod_log
     ) x ORDER BY at DESC LIMIT $1::int`,
    [limit],
  );
  return rows.map((x) => ({ who: String(x.who), what: String(x.what), at: new Date(String(x.at)).toISOString(), source: x.source as "admin" | "moderator" }));
}

