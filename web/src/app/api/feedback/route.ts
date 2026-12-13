import { CATEGORIES, isCategory, isStatus, isVoterId, parseShots, parseSubmission } from "@/lib/feedback";
import { allow, createFeedback, hashAddress, listFeedback, type Sort } from "@/lib/feedback-db";
import { clientAddress, fail, json, readJson } from "@/lib/http";
import { getSettings, maskWords } from "@/lib/settings";
import { StoreError } from "@/lib/store";

export const runtime = "nodejs";

const PAGE = 20;

function unavailable(e: unknown) {
  if (e instanceof StoreError) {
    console.error("[feedback]", e.message);
    return fail(503, "unavailable", {}, { "Retry-After": "30" });
  }
  console.error("[feedback] unexpected failure");
  return fail(500, "server_error");
}

/** GET /api/feedback?category=bug&sort=top&offset=20  (optional header x-gp-voter marks the caller's likes) */
export async function GET(req: Request) {
  const url = new URL(req.url);
  const cat = url.searchParams.get("category") ?? "all";
  if (cat !== "all" && !isCategory(cat)) return fail(400, "bad_category", { known: CATEGORIES.map((c) => c.id) });
  const sort: Sort = url.searchParams.get("sort") === "top" ? "top" : "new";
  const offset = Math.min(5000, Math.max(0, Math.trunc(Number(url.searchParams.get("offset"))) || 0));
  const voterHeader = req.headers.get("x-gp-voter");
  const st = url.searchParams.get("st");
  try {
    const page = await listFeedback({
      status: isStatus(st) ? st : undefined,
      q: url.searchParams.get("q")?.slice(0, 60).trim(),
      category: cat,
      sort,
      offset,
      limit: PAGE,
      voter: isVoterId(voterHeader) ? voterHeader : undefined,
    });
    return json(page);
  } catch (e) {
    return unavailable(e);
  }
}

/** POST /api/feedback  (from the Android app) */
export async function POST(req: Request) {
  const body = await readJson(req, 3_200_000);
  if (body === undefined) return fail(400, "invalid_json", { message: "That request could not be read." });

  if ((body as { acceptedTerms?: unknown } | null)?.acceptedTerms !== true) {
    return fail(400, "invalid", { message: "Update GitPlay and accept the Terms of Use to post." });
  }

  const parsed = parseSubmission(body);
  if (!parsed.ok) return fail(400, "invalid", { message: parsed.error, field: parsed.field });

  const shots = parseShots((body as { images?: unknown }).images, parsed.value.category);
  if (!shots) return fail(400, "invalid", { message: "Those screenshots are too large or too many for this category.", field: "images" });

  try {
    // Five posts an hour per address is plenty for a beta tester and not enough to flood the page.
    if (!(await allow(`post:${hashAddress(clientAddress(req))}`, 5, 3600))) {
      return fail(429, "rate_limited", { message: "You’ve posted a lot in a short time. Please try again in a while." }, { "Retry-After": "3600" });
    }
    const site = await getSettings();
    if (site.feedback_open !== "1") return fail(403, "closed", { message: "Feedback is paused for now." });
    const v = parsed.value;
    const mask = (s: string) => maskWords(s, site.blocked_words);
    const approved = site.require_approval !== "1" && !(shots.length && site.hold_shots === "1");
    const item = await createFeedback({ ...v, title: mask(v.title), body: mask(v.body), steps: v.steps && mask(v.steps) }, shots, approved);
    return json({ item, pending: !approved }, 201);
  } catch (e) {
    return unavailable(e);
  }
}
