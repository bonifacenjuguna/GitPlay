-- GitPlay feedback board: Neon Postgres schema.
-- The app creates these tables by itself on first use (src/lib/store.ts keeps the same statements),
-- so running this file is optional. It is here so you can read, review or run it by hand.

CREATE TABLE IF NOT EXISTS feedback (
  id          BIGSERIAL PRIMARY KEY,
  category    TEXT    NOT NULL,
  title       TEXT    NOT NULL,
  body        TEXT    NOT NULL,
  steps       TEXT,
  area        TEXT,
  impact      TEXT,
  author      TEXT,                       -- GitHub login; NULL = anonymous
  version     TEXT,
  android     TEXT,
  device      TEXT,
  status      TEXT,                       -- planned | progress | done | declined | NULL
  reply       TEXT,                       -- public developer reply
  likes       INTEGER NOT NULL DEFAULT 0, -- kept in step with feedback_likes
  created_at  BIGINT  NOT NULL            -- epoch milliseconds
);
CREATE INDEX IF NOT EXISTS feedback_new_idx ON feedback (created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS feedback_cat_new_idx ON feedback (category, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS feedback_top_idx ON feedback (likes DESC, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS feedback_cat_top_idx ON feedback (category, likes DESC, created_at DESC, id DESC);

-- One row per (post, visitor). `voter` is a salted hash, never the raw id.
CREATE TABLE IF NOT EXISTS feedback_likes (
  feedback_id BIGINT NOT NULL REFERENCES feedback(id) ON DELETE CASCADE,
  voter       TEXT   NOT NULL,
  PRIMARY KEY (feedback_id, voter)
);

-- Fixed-window rate limits (keys hold hashes only).
CREATE TABLE IF NOT EXISTS rate_limits (
  key      TEXT PRIMARY KEY,
  count    INTEGER     NOT NULL,
  reset_at TIMESTAMPTZ NOT NULL
);

-- One row per GitHub account that signed in to the Android app.
-- Kept: numeric ID, username, primary verified email, scopes granted, avatar URL, first and last sign-in.
-- Never kept: tokens, codes, the client secret, repositories, activity.
-- Deleted at once when the owner confirms on /delete-data. A daily cron job (/api/cron/purge) also deletes
-- any row whose deletion_requested_at is 30 days old.
CREATE TABLE IF NOT EXISTS github_users (
  github_id             BIGINT PRIMARY KEY,
  username              TEXT        NOT NULL,
  email                 TEXT,
  scopes                TEXT        NOT NULL DEFAULT '',  -- space separated; empty for a GitHub App sign-in
  avatar_url            TEXT,
  first_sign_in         TIMESTAMPTZ NOT NULL DEFAULT now(),
  last_sign_in          TIMESTAMPTZ NOT NULL DEFAULT now(),
  deletion_requested_at TIMESTAMPTZ
);
CREATE INDEX IF NOT EXISTS github_users_seen_idx ON github_users (last_sign_in DESC);
CREATE INDEX IF NOT EXISTS github_users_joined_idx ON github_users (first_sign_in DESC);
CREATE INDEX IF NOT EXISTS github_users_name_idx ON github_users (lower(username));
CREATE INDEX IF NOT EXISTS github_users_pending_idx ON github_users (deletion_requested_at) WHERE deletion_requested_at IS NOT NULL;

-- What /admin users did. Separate from the moderators' log. Rows older than 90 days are removed by the daily cron job.
CREATE TABLE IF NOT EXISTS admin_log (
  id   BIGSERIAL PRIMARY KEY,
  who  TEXT        NOT NULL,
  what TEXT        NOT NULL,
  at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
