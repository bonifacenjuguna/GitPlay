/**
 * Neon Postgres access. One small seam for the whole site: `query` for a single statement,
 * `batch` for several statements that must succeed or fail together (one HTTP round trip).
 *
 * Uses Neon's serverless HTTP driver, so it works on Vercel without connection pools.
 * Tables are created on first use, so connecting the database is the only setup step.
 */
import { neon } from "@neondatabase/serverless";

export class StoreError extends Error {
  constructor(message: string, readonly unconfigured = false) {
    super(message);
  }
}

export type Row = Record<string, unknown>;
export type Statement = readonly [text: string, params?: readonly unknown[]];

export type Executor = {
  query(text: string, params?: readonly unknown[]): Promise<Row[]>;
  batch(statements: readonly Statement[]): Promise<Row[][]>;
};

/** Vercel's Neon integration sets DATABASE_URL (pooled) and POSTGRES_URL; either works. */
function connectionString(): string | null {
  const url = process.env.DATABASE_URL?.trim() || process.env.POSTGRES_URL?.trim();
  return url || null;
}

export const storeConfigured = (): boolean => override !== null || connectionString() !== null;

// ---------- executors ----------

let override: Executor | null = null;
/** Tests only: run the same SQL against another Postgres client. */
export function setExecutor(e: Executor | null): void {
  override = e;
  schemaReady = null;
}

let neonExecutor: { url: string; exec: Executor } | null = null;

function defaultExecutor(): Executor {
  const url = connectionString();
  if (!url) throw new StoreError("database is not configured", true);
  if (neonExecutor?.url === url) return neonExecutor.exec;
  const sql = neon(url);
  const exec: Executor = {
    query: (text, params) => sql.query(text, params ? [...params] : []) as Promise<Row[]>,
    batch: (statements) =>
      sql.transaction((txn) => statements.map(([text, params]) => txn.query(text, params ? [...params] : []))) as Promise<Row[][]>,
  };
  neonExecutor = { url, exec };
  return exec;
}

const executor = (): Executor => override ?? defaultExecutor();

function wrap(e: unknown): never {
  if (e instanceof StoreError) throw e;
  // Keep the real reason in the server log (never the connection string); callers only see "unavailable".
  const msg = e instanceof Error ? e.message : String(e);
  console.error("[db]", msg.slice(0, 300));
  throw new StoreError("database error");
}

// ---------- schema ----------

const SCHEMA: string[] = [
  `CREATE TABLE IF NOT EXISTS feedback (
     id BIGSERIAL PRIMARY KEY,
     category TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL,
     steps TEXT, area TEXT, impact TEXT, author TEXT, version TEXT, android TEXT, device TEXT,
     status TEXT, reply TEXT,
     likes INTEGER NOT NULL DEFAULT 0,
     created_at BIGINT NOT NULL
   )`,
  `CREATE INDEX IF NOT EXISTS feedback_new_idx ON feedback (created_at DESC, id DESC)`,
  `CREATE INDEX IF NOT EXISTS feedback_cat_new_idx ON feedback (category, created_at DESC, id DESC)`,
  `CREATE INDEX IF NOT EXISTS feedback_top_idx ON feedback (likes DESC, created_at DESC, id DESC)`,
  `CREATE INDEX IF NOT EXISTS feedback_cat_top_idx ON feedback (category, likes DESC, created_at DESC, id DESC)`,
  `CREATE TABLE IF NOT EXISTS feedback_likes (
     feedback_id BIGINT NOT NULL REFERENCES feedback(id) ON DELETE CASCADE,
     voter TEXT NOT NULL,
     PRIMARY KEY (feedback_id, voter)
   )`,
  `ALTER TABLE feedback ADD COLUMN IF NOT EXISTS pinned BOOLEAN NOT NULL DEFAULT false`,
  `ALTER TABLE feedback ADD COLUMN IF NOT EXISTS hidden BOOLEAN NOT NULL DEFAULT false`,
  `CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)`,
  `CREATE TABLE IF NOT EXISTS announcements (
     id BIGSERIAL PRIMARY KEY, message TEXT NOT NULL, link TEXT, places TEXT NOT NULL,
     pinned BOOLEAN NOT NULL DEFAULT false, active BOOLEAN NOT NULL DEFAULT true
   )`,
  `CREATE TABLE IF NOT EXISTS mod_log (id BIGSERIAL PRIMARY KEY, who TEXT NOT NULL, what TEXT NOT NULL, at TIMESTAMPTZ NOT NULL DEFAULT now())`,
  `ALTER TABLE feedback ADD COLUMN IF NOT EXISTS approved BOOLEAN NOT NULL DEFAULT true`,
  `ALTER TABLE feedback ADD COLUMN IF NOT EXISTS shots TEXT`,
  `CREATE TABLE IF NOT EXISTS feedback_images (
     feedback_id BIGINT NOT NULL REFERENCES feedback(id) ON DELETE CASCADE,
     n INTEGER NOT NULL, data BYTEA NOT NULL, PRIMARY KEY (feedback_id, n)
   )`,
  `CREATE TABLE IF NOT EXISTS rate_limits (
     key TEXT PRIMARY KEY,
     count INTEGER NOT NULL,
     reset_at TIMESTAMPTZ NOT NULL
   )`,
  // One row per GitHub account that signed in to the app. See src/lib/accounts.ts for what is (and is not) kept.
  `CREATE TABLE IF NOT EXISTS github_users (
     github_id BIGINT PRIMARY KEY,
     username TEXT NOT NULL,
     email TEXT,
     scopes TEXT NOT NULL DEFAULT '',
     avatar_url TEXT,
     first_sign_in TIMESTAMPTZ NOT NULL DEFAULT now(),
     last_sign_in TIMESTAMPTZ NOT NULL DEFAULT now(),
     deletion_requested_at TIMESTAMPTZ
   )`,
  `CREATE INDEX IF NOT EXISTS github_users_seen_idx ON github_users (last_sign_in DESC)`,
  `CREATE INDEX IF NOT EXISTS github_users_joined_idx ON github_users (first_sign_in DESC)`,
  `CREATE INDEX IF NOT EXISTS github_users_name_idx ON github_users (lower(username))`,
  `CREATE INDEX IF NOT EXISTS github_users_pending_idx ON github_users (deletion_requested_at) WHERE deletion_requested_at IS NOT NULL`,
  // What the admins did. Kept apart from mod_log so moderators never see account details. Trimmed after 90 days.
  `CREATE TABLE IF NOT EXISTS admin_log (id BIGSERIAL PRIMARY KEY, who TEXT NOT NULL, what TEXT NOT NULL, at TIMESTAMPTZ NOT NULL DEFAULT now())`,
];

let schemaReady: Promise<void> | null = null;

function ensureSchema(): Promise<void> {
  if (!schemaReady) {
    schemaReady = executor()
      .batch(SCHEMA.map((s) => [s] as const))
      .then(() => undefined)
      .catch((e) => {
        schemaReady = null; // try again on the next request
        throw e;
      });
  }
  return schemaReady;
}

// ---------- public API ----------

/** Runs one statement. Throws StoreError if the database is missing or the statement fails. */
export async function query(text: string, params?: readonly unknown[]): Promise<Row[]> {
  try {
    await ensureSchema();
    return await executor().query(text, params);
  } catch (e) {
    return wrap(e);
  }
}

/** Runs several statements as one transaction and returns each statement's rows. */
export async function batch(statements: readonly Statement[]): Promise<Row[][]> {
  try {
    await ensureSchema();
    return await executor().batch(statements);
  } catch (e) {
    return wrap(e);
  }
}
