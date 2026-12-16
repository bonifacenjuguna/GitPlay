/**
 * Pure helpers for the GitHub account records GitPlay keeps (no database, no Node APIs, so the browser
 * dashboard and the tests can import this file too).
 *
 * What is kept per account, and nothing else: GitHub numeric ID, username, primary verified email,
 * scopes granted, avatar URL, first sign-in and last sign-in. Tokens, codes and the client secret are
 * never stored, and neither is anything from the person's repositories or activity.
 */

/** A row of `github_users` as the dashboard and the deletion page see it. */
export type Account = {
  githubId: string;
  username: string;
  email: string | null;
  scopes: string[];
  avatarUrl: string | null;
  firstSignIn: string; // ISO 8601
  lastSignIn: string; // ISO 8601
  /** When deletion was scheduled. The daily purge removes the row once this is PURGE_DAYS old. */
  deletionRequestedAt: string | null;
};

export const PURGE_DAYS = 30;
export const DORMANT_DAYS = 90;
export const DAY_MS = 86_400_000;

/** What the sign-in asks GitHub for (OAuth App). Used to spot accounts that still need to approve something. */
export const EXPECTED_SCOPES = ["repo", "workflow", "gist", "admin:org", "user", "delete_repo", "project"] as const;

/** A broader scope includes the narrower ones GitHub would otherwise list separately. */
const IMPLIES: Record<string, string[]> = {
  "admin:org": ["write:org", "read:org"],
  "write:org": ["read:org"],
  user: ["read:user", "user:email", "user:follow"],
  repo: ["public_repo", "repo:status", "repo_deployment", "repo:invite", "security_events"],
};

export const hasScope = (granted: readonly string[], need: string): boolean =>
  granted.includes(need) || granted.some((g) => IMPLIES[g]?.includes(need));

/** Scopes from the `X-OAuth-Scopes` header ("repo, user"). A GitHub App token sends none, which gives []. */
export function parseScopes(header: string | null | undefined): string[] {
  const list = (header ?? "").split(/[\s,]+/).map((s) => s.trim()).filter((s) => /^[a-z0-9:_.-]{1,64}$/i.test(s));
  return [...new Set(list)].sort();
}

/** Expected scopes this account lacks. Empty for an account with no scope list (GitHub App sign-in). */
export function missingScopes(scopes: readonly string[]): string[] {
  if (scopes.length === 0) return [];
  return EXPECTED_SCOPES.filter((s) => !hasScope(scopes, s));
}

/** The primary verified address from GitHub's `/user/emails`. Anything else (unverified, secondary) is ignored. */
export function primaryVerifiedEmail(list: unknown): string | null {
  if (!Array.isArray(list)) return null;
  for (const e of list) {
    if (e && typeof e === "object" && (e as { primary?: unknown }).primary === true && (e as { verified?: unknown }).verified === true) {
      const addr = (e as { email?: unknown }).email;
      if (typeof addr === "string" && addr.length <= 254 && /^[^\s@<>"]+@[^\s@<>"]+\.[^\s@<>"]+$/.test(addr)) return addr;
    }
  }
  return null;
}

export const isGithubId = (v: unknown): v is string => typeof v === "string" && /^\d{1,20}$/.test(v);
export const isGithubLogin = (v: unknown): v is string => typeof v === "string" && /^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$/.test(v);

/** Only GitHub's own avatar host is kept, so a stored value can never point somewhere else. */
export function cleanAvatar(url: unknown): string | null {
  if (typeof url !== "string" || url.length > 300) return null;
  try {
    const u = new URL(url);
    return u.protocol === "https:" && /^(avatars|private-avatars)\.githubusercontent\.com$/.test(u.hostname) ? u.toString() : null;
  } catch {
    return null;
  }
}

// ---------- deletion schedule ----------

export const purgeDate = (requestedAt: string | Date): Date => new Date(new Date(requestedAt).getTime() + PURGE_DAYS * DAY_MS);

/** Whole days until the purge (0 = due today or overdue). */
export function daysUntilPurge(requestedAt: string | Date, now = new Date()): number {
  return Math.max(0, Math.ceil((purgeDate(requestedAt).getTime() - now.getTime()) / DAY_MS));
}

// ---------- segments ----------

export const SEGMENTS = [
  { id: "all", label: "All" },
  { id: "new", label: "New, 7 days" },
  { id: "active", label: "Active, 7 days" },
  { id: "dormant", label: `Dormant, ${DORMANT_DAYS}+ days` },
  { id: "limited", label: "Needs approval" },
  { id: "noemail", label: "No email" },
  { id: "pending", label: "Deletion pending" },
] as const;
export type SegmentId = (typeof SEGMENTS)[number]["id"];
export const isSegment = (v: unknown): v is SegmentId => SEGMENTS.some((s) => s.id === v);

export const SORTS = [
  { id: "seen", label: "Last sign-in" },
  { id: "joined", label: "First sign-in" },
  { id: "name", label: "Username" },
] as const;
export type SortId = (typeof SORTS)[number]["id"];
export const isSort = (v: unknown): v is SortId => SORTS.some((s) => s.id === v);

// ---------- dashboard data ----------

export type Overview = {
  total: number;
  new1d: number; new7d: number; new30d: number;
  active1d: number; active7d: number; active30d: number;
  dormant: number; pending: number; noEmail: number; noScopeList: number; limited: number;
};
export type DayPoint = { day: string; created: number; seen: number };
export type ScopeRow = { scope: string; granted: number };
export type Cohort = { week: string; size: number; returned: number; active7d: number; active30d: number };

export const pct = (part: number, whole: number): number => (whole ? Math.round((part / whole) * 100) : 0);

/** One point per day for the last `days` days (UTC), oldest first, with zero for days that had none. */
export function fillDays(created: Record<string, number>, seen: Record<string, number>, days: number, now = new Date()): DayPoint[] {
  const out: DayPoint[] = [];
  for (let i = days - 1; i >= 0; i--) {
    const day = new Date(now.getTime() - i * DAY_MS).toISOString().slice(0, 10);
    out.push({ day, created: created[day] ?? 0, seen: seen[day] ?? 0 });
  }
  return out;
}

// ---------- CSV export ----------

/** One CSV cell. A leading = + - @ is neutralised so a spreadsheet never runs a username or email as a formula. */
export function csvCell(value: string | number | null | undefined): string {
  let s = value == null ? "" : String(value);
  if (/^[=+\-@\t\r]/.test(s)) s = `'${s}`;
  return /[",\n\r]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
}

export function accountsToCsv(accounts: readonly Account[]): string {
  const head = ["github_id", "username", "email", "scopes", "avatar_url", "first_sign_in", "last_sign_in", "deletion_requested_at"];
  const rows = accounts.map((a) =>
    [a.githubId, a.username, a.email, a.scopes.join(" "), a.avatarUrl, a.firstSignIn, a.lastSignIn, a.deletionRequestedAt].map(csvCell).join(","),
  );
  return [head.join(","), ...rows].join("\r\n") + "\r\n";
}

// ---------- row mapping and time ----------

const iso = (v: unknown): string => (v instanceof Date ? v.toISOString() : new Date(String(v)).toISOString());

export function accountFromRow(r: Record<string, unknown>): Account {
  return {
    githubId: String(r.github_id),
    username: String(r.username),
    email: r.email == null ? null : String(r.email),
    scopes: String(r.scopes ?? "").split(" ").filter(Boolean),
    avatarUrl: r.avatar_url == null ? null : String(r.avatar_url),
    firstSignIn: iso(r.first_sign_in),
    lastSignIn: iso(r.last_sign_in),
    deletionRequestedAt: r.deletion_requested_at == null ? null : iso(r.deletion_requested_at),
  };
}

/** "just now", "5 min ago", "3 h ago", "12 d ago", then a date. */
export function ago(isoTime: string, now = new Date()): string {
  const ms = now.getTime() - new Date(isoTime).getTime();
  if (ms < 60_000) return "just now";
  if (ms < 3_600_000) return `${Math.floor(ms / 60_000)} min ago`;
  if (ms < DAY_MS) return `${Math.floor(ms / 3_600_000)} h ago`;
  if (ms < 60 * DAY_MS) return `${Math.floor(ms / DAY_MS)} d ago`;
  return new Date(isoTime).toISOString().slice(0, 10);
}
