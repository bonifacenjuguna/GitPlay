import { test } from "node:test";
import assert from "node:assert/strict";
import {
  cleanText, countLinks, parseSubmission, recordFromRow, toPublic,
} from "../src/lib/feedback.ts";

const base = { category: "bug", title: "Diff view jumps", body: "Opening a diff scrolls to the top every time.", anonymous: true };

test("accepts a normal bug report and keeps it anonymous", () => {
  const r = parseSubmission({ ...base, author: "octocat", version: "1.1.0-beta", steps: "1. Open a PR\n2. Scroll" });
  assert.equal(r.ok, true);
  if (r.ok) {
    assert.equal(r.value.author, null);
    assert.equal(r.value.steps, "1. Open a PR\n2. Scroll");
    assert.equal(r.value.version, "1.1.0-beta");
  }
});

test("names the author only when asked and the login is valid", () => {
  const named = parseSubmission({ ...base, anonymous: false, author: "octocat" });
  assert.ok(named.ok && named.value.author === "octocat");
  const bad = parseSubmission({ ...base, anonymous: false, author: "<script>" });
  assert.ok(bad.ok && bad.value.author === null);
  const missing = parseSubmission({ ...base, anonymous: false });
  assert.ok(missing.ok && missing.value.author === null);
});

test("rejects unknown categories, short and long text", () => {
  assert.equal(parseSubmission({ ...base, category: "nope" }).ok, false);
  assert.equal(parseSubmission({ ...base, title: "hi" }).ok, false);
  assert.equal(parseSubmission({ ...base, body: "short" }).ok, false);
  assert.equal(parseSubmission({ ...base, title: "x".repeat(81) }).ok, false);
  assert.equal(parseSubmission({ ...base, body: "x".repeat(2001) }).ok, false);
  assert.equal(parseSubmission(null).ok, false);
  assert.equal(parseSubmission("text").ok, false);
});

test("limits links so the public page is not a spam board", () => {
  const spam = { ...base, body: "see https://a.example https://b.example https://c.example for more" };
  assert.equal(parseSubmission(spam).ok, false);
  assert.equal(countLinks("www.a.com and http://b.com"), 2);
});

test("steps, impact and device only apply to technical categories", () => {
  const idea = parseSubmission({
    ...base, category: "idea", steps: "ignored", impact: "blocking", device: "Pixel 8", area: "Home",
  });
  assert.ok(idea.ok);
  if (idea.ok) {
    assert.equal(idea.value.steps, undefined);
    assert.equal(idea.value.impact, undefined);
    assert.equal(idea.value.device, undefined);
    assert.equal(idea.value.area, "Home");
  }
  const crash = parseSubmission({ ...base, category: "crash", impact: "blocking", device: "Pixel 8", area: "Nowhere" });
  assert.ok(crash.ok);
  if (crash.ok) {
    assert.equal(crash.value.impact, "blocking");
    assert.equal(crash.value.device, "Pixel 8");
    assert.equal(crash.value.area, undefined);
  }
});

test("cleanText removes invisible and control characters", () => {
  assert.equal(cleanText("a\u200Bb\u202Ec\u0007d", false), "abcd");
  assert.equal(cleanText("one\r\n\r\n\r\n\r\ntwo  \n", true), "one\n\ntwo");
  assert.equal(cleanText("  many   spaces\there ", false), "many spaces here");
});

test("rows from Postgres become records and hide device info on non-technical posts", () => {
  const row = {
    id: "7", category: "bug", title: "Diff view jumps", body: "Opening a diff scrolls to the top.",
    steps: null, area: "Files & editor", impact: null, author: null, version: "1.1.0-beta", android: "14",
    device: "Pixel 8", status: "planned", reply: null, likes: 2, created_at: "1790000000000",
  };
  const rec = recordFromRow(row);
  assert.ok(rec);
  assert.equal(rec?.id, "7");
  assert.equal(rec?.createdAt, 1_790_000_000_000);
  assert.equal(rec?.likes, 2);
  assert.equal(rec?.status, "planned");
  assert.equal(rec?.author, null);
  assert.equal(rec?.steps, undefined);
  assert.equal(toPublic(rec!, true).liked, true);
  assert.equal(toPublic(rec!, false).device, "Pixel 8");
  assert.equal(toPublic({ ...rec!, category: "idea" }, false).device, undefined);
  assert.equal(recordFromRow({ ...row, status: "bogus" })?.status, undefined);
  assert.equal(recordFromRow({ ...row, category: "nope" }), null);
  assert.equal(recordFromRow({ ...row, id: "abc" }), null);
  assert.equal(recordFromRow(null), null);
});
