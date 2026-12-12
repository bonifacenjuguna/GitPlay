/**
 * Feedback: shared vocabulary, validation and the public shape of a post.
 * Pure (no imports, no I/O) so the Android app's rules, the API and the tests all read the same file.
 */

export const CATEGORIES = [
  { id: "bug", label: "Bug", color: "#ef4444", hint: "Something doesn’t work the way it should." },
  { id: "crash", label: "Crash", color: "#f97316", hint: "The app closed or froze on its own." },
  { id: "error", label: "Error", color: "#f59e0b", hint: "You saw an error message or a failed action." },
  { id: "idea", label: "Idea", color: "#8b5cf6", hint: "A feature or change you’d like to see." },
  { id: "design", label: "Design", color: "#ec4899", hint: "Something looks, feels or reads wrong." },
  { id: "speed", label: "Speed", color: "#14b8a6", hint: "Slow, laggy or heavy on the battery." },
  { id: "praise", label: "Praise", color: "#22c55e", hint: "Something you love and want kept." },
  { id: "other", label: "Other", color: "#8a8f9c", hint: "Anything that doesn’t fit above." },
] as const;

export type CategoryId = (typeof CATEGORIES)[number]["id"];

const CATEGORY_IDS: readonly string[] = CATEGORIES.map((c) => c.id);
export function isCategory(v: unknown): v is CategoryId {
  return typeof v === "string" && CATEGORY_IDS.includes(v);
}

/** Categories where steps, impact and device details make sense. */
export const TECHNICAL: readonly CategoryId[] = ["bug", "crash", "error", "speed"];
export const isTechnical = (c: CategoryId) => TECHNICAL.includes(c);

export const AREAS = [
  "Home", "Repositories", "Work", "Explore", "Repository page", "Files & editor", "Issues & PRs",
  "Profile", "Settings", "Notifications", "Sign-in", "Menu", "Other",
] as const;

export const IMPACTS = [
  { id: "minor", label: "Minor" },
  { id: "annoying", label: "Annoying" },
  { id: "blocking", label: "Blocks me" },
] as const;

export const STATUSES = [
  { id: "planned", label: "Planned", color: "#3b82f6" },
  { id: "progress", label: "Working on it", color: "#f59e0b" },
  { id: "done", label: "Fixed", color: "#22c55e" },
  { id: "declined", label: "Not planned", color: "#8a8f9c" },
] as const;
export type StatusId = (typeof STATUSES)[number]["id"];
export function isStatus(v: unknown): v is StatusId {
  return typeof v === "string" && STATUSES.some((s) => s.id === v);
}

export const LIMITS = {
  titleMin: 4, titleMax: 80,
  bodyMin: 10, bodyMax: 2000,
  stepsMax: 1000,
  replyMax: 600,
  maxLinks: 2,
} as const;

export type Submission = {
  category: CategoryId;
  title: string;
  body: string;
  steps?: string;
  area?: string;
  impact?: string;
  /** GitHub login when the person chose to be named; null means anonymous. */
  author: string | null;
  version?: string;
  android?: string;
  device?: string;
};

export type FeedbackRecord = Submission & {
  id: string;
  createdAt: number;
  likes: number;
  status?: StatusId;
  reply?: string;
  pinned?: boolean;
  hidden?: boolean;
  pending?: boolean;
  shots?: number[];
};

export type PublicItem = {
  id: string;
  category: CategoryId;
  title: string;
  body: string;
  steps?: string;
  area?: string;
  impact?: string;
  author: string | null;
  version?: string;
  android?: string;
  device?: string;
  createdAt: number;
  likes: number;
  liked: boolean;
  status?: StatusId;
  reply?: string;
  pinned?: boolean;
  shots?: number[];
};

// ---------- text hygiene ----------

// Zero-width and bidi-override characters are the usual way to hide or reverse text in a public post.
const INVISIBLE = /[\u200B-\u200F\u202A-\u202E\u2060-\u2069\uFEFF]/g;
// eslint-disable-next-line no-control-regex
const CONTROL = /[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g;

/** Trims, normalises newlines and strips control and invisible characters. */
export function cleanText(input: string, multiline: boolean): string {
  let s = input.replace(/\r\n?/g, "\n").replace(/\t/g, " ").replace(INVISIBLE, "").replace(CONTROL, "");
  if (multiline) {
    s = s.replace(/[ ]+\n/g, "\n").replace(/\n{3,}/g, "\n\n");
  } else {
    s = s.replace(/\s+/g, " ");
  }
  return s.trim();
}

export function countLinks(text: string): number {
  return (text.match(/https?:\/\/|www\./gi) ?? []).length;
}

const GITHUB_LOGIN = /^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$/;
const VERSION = /^[0-9A-Za-z.+_-]{1,24}$/;
const VOTER = /^[A-Za-z0-9_-]{16,64}$/;
export const isVoterId = (v: unknown): v is string => typeof v === "string" && VOTER.test(v);
export const isFeedbackId = (v: unknown): v is string => typeof v === "string" && /^\d{1,9}$/.test(v);

type Parsed = { ok: true; value: Submission } | { ok: false; error: string; field?: string };
const fail = (error: string, field?: string): Parsed => ({ ok: false, error, field });
const raw = (v: unknown, cap: number) => (typeof v === "string" ? v.slice(0, cap) : "");

/** Validates and cleans a submission from the app. Never trusts lengths, types or enum values. */
export function parseSubmission(input: unknown): Parsed {
  if (!input || typeof input !== "object") return fail("Invalid request.");
  const r = input as Record<string, unknown>;

  if (!isCategory(r.category)) return fail("Pick a category.", "category");
  const category = r.category;

  const title = cleanText(raw(r.title, 400), false);
  if (title.length < LIMITS.titleMin) return fail(`Give it a title of at least ${LIMITS.titleMin} characters.`, "title");
  if (title.length > LIMITS.titleMax) return fail(`Keep the title under ${LIMITS.titleMax} characters.`, "title");

  const body = cleanText(raw(r.body, 6000), true);
  if (body.length < LIMITS.bodyMin) return fail(`Add a few more details (at least ${LIMITS.bodyMin} characters).`, "body");
  if (body.length > LIMITS.bodyMax) return fail(`Keep the details under ${LIMITS.bodyMax} characters.`, "body");

  const technical = isTechnical(category);
  const steps = technical ? cleanText(raw(r.steps, 3000), true) : "";
  if (steps.length > LIMITS.stepsMax) return fail(`Keep the steps under ${LIMITS.stepsMax} characters.`, "steps");

  if (countLinks(`${title}\n${body}\n${steps}`) > LIMITS.maxLinks) {
    return fail(`Please include at most ${LIMITS.maxLinks} links.`, "body");
  }

  const area = typeof r.area === "string" && (AREAS as readonly string[]).includes(r.area) ? r.area : undefined;
  const impact =
    technical && typeof r.impact === "string" && IMPACTS.some((i) => i.id === r.impact) ? r.impact : undefined;

  const login = raw(r.author, 60).trim();
  const named = r.anonymous === false && GITHUB_LOGIN.test(login);

  const version = typeof r.version === "string" && VERSION.test(r.version) ? r.version : undefined;
  const android = cleanText(raw(r.android, 80), false).slice(0, 40) || undefined;
  const device = technical ? cleanText(raw(r.device, 120), false).slice(0, 60) || undefined : undefined;

  return {
    ok: true,
    value: {
      category, title, body,
      steps: steps || undefined,
      area, impact,
      author: named ? login : null,
      version, android, device,
    },
  };
}

// ---------- storage shape ----------

/** Rebuilds a record from a Postgres row (column names as in db/schema.sql). Returns null for a malformed row. */
export function recordFromRow(row: Record<string, unknown> | null | undefined): FeedbackRecord | null {
  if (!row) return null;
  const text = (v: unknown): string | undefined => (typeof v === "string" && v !== "" ? v : undefined);
  const id = String(row.id ?? "");
  const title = text(row.title);
  const body = text(row.body);
  if (!isFeedbackId(id) || !isCategory(row.category) || !title || !body) return null;
  const createdAt = Number(row.created_at);
  return {
    id,
    category: row.category,
    title,
    body,
    steps: text(row.steps),
    area: text(row.area),
    impact: text(row.impact),
    author: text(row.author) ?? null,
    version: text(row.version),
    android: text(row.android),
    device: text(row.device),
    createdAt: Number.isFinite(createdAt) ? createdAt : 0,
    likes: Math.max(0, Math.trunc(Number(row.likes) || 0)),
    status: isStatus(row.status) ? row.status : undefined,
    reply: text(row.reply),
    ...(row.pinned === true && { pinned: true }),
    ...(row.hidden === true && { hidden: true }),
    ...(row.approved === false && { pending: true }),
    ...(text(row.shots) && { shots: String(row.shots).split(",").map(Number) }),
  };
}

/** What the website and the API show. Device details only travel with technical reports. */
export function toPublic(rec: FeedbackRecord, liked: boolean): PublicItem {
  return {
    id: rec.id,
    category: rec.category,
    title: rec.title,
    body: rec.body,
    steps: rec.steps,
    area: rec.area,
    impact: rec.impact,
    author: rec.author,
    version: rec.version,
    android: rec.android,
    device: isTechnical(rec.category) ? rec.device : undefined,
    createdAt: rec.createdAt,
    likes: rec.likes,
    liked,
    status: rec.status,
    reply: rec.reply,
    ...(rec.pinned && { pinned: true }),
    ...(rec.shots && { shots: rec.shots }),
  };
}

// ---------- screenshots ----------

/** How many screenshots each category takes. The app has the same table. */
export const MAX_SHOTS: Record<CategoryId, number> = { bug: 3, crash: 2, error: 3, idea: 2, design: 3, speed: 2, praise: 0, other: 2 };
export const SHOT_BYTES = 700 * 1024;

/** Accepts base64 JPEGs only. Returns null if anything is over the limits. */
export function parseShots(input: unknown, category: CategoryId): string[] | null {
  if (input === undefined || input === null) return [];
  if (!Array.isArray(input) || input.length > MAX_SHOTS[category]) return null;
  const ok = (s: unknown) => typeof s === "string" && s.length <= Math.ceil(SHOT_BYTES / 3) * 4 && /^\/9j\/[A-Za-z0-9+/]+={0,2}$/.test(s);
  return input.every(ok) ? (input as string[]) : null;
}
