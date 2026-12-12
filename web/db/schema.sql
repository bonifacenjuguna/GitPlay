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
