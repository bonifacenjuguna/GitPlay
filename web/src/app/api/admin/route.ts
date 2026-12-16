import { cookies } from "next/headers";
import { isGithubId, isSegment, isSort, type SegmentId, type SortId } from "@/lib/accounts";
import { currentAdmin } from "@/lib/admin";
import { fail, json, readJson } from "@/lib/http";
import { ADMIN_COOKIE, sameOrigin, sessionConfigured } from "@/lib/session";
import { query } from "@/lib/store";
import {
  adminActivity, cancelDeletion, cohorts, dailySeries, deleteAccount, getAccount, lastPurge, listAccounts, logAdmin,
  overview, pendingQueue, purgeDue, scheduleDeletion, scopeCoverage,
} from "@/lib/users-db";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const PAGE_SIZE = 25;

const set = (...names: string[]) => names.every((n) => (process.env[n]?.trim() ?? "") !== "");

/** Which settings the site has, by name only. Values never leave the server. */
function checks() {
  return [
    { label: "Database", ok: set("DATABASE_URL") || set("POSTGRES_URL"), fix: "DATABASE_URL" },
    { label: "GitHub sign-in", ok: set("GITHUB_CLIENT_ID", "GITHUB_CLIENT_SECRET", "GITHUB_CALLBACK_URL"), fix: "GITHUB_CLIENT_ID, GITHUB_CLIENT_SECRET, GITHUB_CALLBACK_URL" },
    { label: "Admin dashboard", ok: set("ADMIN_GITHUB_IDS") && sessionConfigured(), fix: "ADMIN_GITHUB_IDS, WEB_SESSION_SECRET (32+ characters)" },
    { label: "Data deletion sign-in", ok: sessionConfigured(), fix: "WEB_SESSION_SECRET (32+ characters)" },
    { label: "Daily purge", ok: (process.env.CRON_SECRET?.trim().length ?? 0) >= 16, fix: "CRON_SECRET (16+ characters)" },
    { label: "Moderators", ok: set("MODERATORS_GITHUB_IDS", "MODERATORS_SESSION_SECRET"), fix: "MODERATORS_GITHUB_IDS, MODERATORS_SESSION_SECRET" },
  ];
}

async function system() {
  const t = Date.now();
  await query(`SELECT 1`);
  const dbMs = Date.now() - t;
  const [c] = await query(`SELECT (SELECT count(*) FROM github_users)::int AS accounts, (SELECT count(*) FROM feedback)::int AS posts,
    (SELECT count(*) FROM feedback WHERE approved = false)::int AS waiting, (SELECT count(*) FROM announcements WHERE active)::int AS notices`);
  return {
    checks: checks(), dbMs,
    counts: { accounts: Number(c.accounts), posts: Number(c.posts), waiting: Number(c.waiting), notices: Number(c.notices) },
    purge: await lastPurge(),
    deploy: { env: process.env.VERCEL_ENV ?? "local", commit: (process.env.VERCEL_GIT_COMMIT_SHA ?? "").slice(0, 7) || null },
  };
}

export async function GET(req: Request) {
  if (!(await currentAdmin())) return fail(401, "unauthorized");
  const p = new URL(req.url).searchParams;
  try {
    switch (p.get("view")) {
      case "overview": {
        const [o, series, scopes] = await Promise.all([overview(), dailySeries(30), scopeCoverage()]);
        return json({ overview: o, series, scopes });
      }
      case "users": {
        const segment: SegmentId = isSegment(p.get("segment")) ? (p.get("segment") as SegmentId) : "all";
        const sort: SortId = isSort(p.get("sort")) ? (p.get("sort") as SortId) : "seen";
        const page = Math.min(Math.max(Number(p.get("page")) || 0, 0), 10_000);
        const r = await listAccounts({ q: (p.get("q") ?? "").slice(0, 100), segment, sort, page, pageSize: PAGE_SIZE });
        return json({ ...r, page, pageSize: PAGE_SIZE });
      }
      case "retention":
        return json({ cohorts: await cohorts(12) });
      case "deletions":
        return json({ queue: await pendingQueue(), purge: await lastPurge() });
      case "activity":
        return json({ log: await adminActivity(100) });
      case "system":
        return json(await system());
      default:
        return fail(400, "unknown_view");
    }
  } catch {
    return fail(503, "unavailable");
  }
}

/** Every change is written to the admin log with who made it. */
export async function POST(req: Request) {
  const admin = await currentAdmin();
  if (!sameOrigin(req) || !admin) return fail(401, "unauthorized");
  const b = (await readJson(req, 2048)) as { action?: unknown; id?: unknown; confirm?: unknown } | undefined;
  if (!b) return fail(400, "invalid_json");
  try {
    if (b.action === "purge") {
      const r = await purgeDue();
      await logAdmin(admin.login, `ran the purge: ${r.removed} account(s) removed`);
      return json({ ok: true, removed: r.removed });
    }
    if (!isGithubId(b.id)) return fail(400, "invalid_id");
    const account = await getAccount(b.id);
    if (!account) return fail(404, "not_found");
    const who = `${account.username} (${account.githubId})`;
    if (b.action === "schedule") {
      const done = await scheduleDeletion(b.id);
      if (done) await logAdmin(admin.login, `scheduled deletion of ${who}`);
      return json({ ok: true, changed: done });
    }
    if (b.action === "cancel") {
      const done = await cancelDeletion(b.id);
      if (done) await logAdmin(admin.login, `cancelled the scheduled deletion of ${who}`);
      return json({ ok: true, changed: done });
    }
    if (b.action === "delete") {
      if (typeof b.confirm !== "string" || b.confirm.trim().toLowerCase() !== account.username.toLowerCase()) return fail(400, "confirm_username");
      const done = await deleteAccount(b.id);
      if (done) await logAdmin(admin.login, `deleted ${who} now`);
      return json({ ok: true, changed: done });
    }
    return fail(400, "unknown_action");
  } catch {
    return fail(503, "unavailable");
  }
}

export async function DELETE(req: Request) {
  if (!sameOrigin(req)) return fail(401, "unauthorized");
  (await cookies()).delete(ADMIN_COOKIE);
  return json({ ok: true });
}
