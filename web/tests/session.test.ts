import { test } from "node:test";
import assert from "node:assert/strict";
import { TTL_MS, createSession, readSession, sameOrigin } from "../src/lib/session.ts";

process.env.WEB_SESSION_SECRET = "0123456789abcdef0123456789abcdef";
const who = { id: "583231", login: "octocat" };
const NOW = 1_800_000_000_000;

test("a session round-trips", () => {
  const v = createSession("admin", who, NOW)!;
  assert.deepEqual(readSession("admin", v, NOW + 1000), who);
});

test("a cookie made for one purpose is refused for the other", () => {
  const v = createSession("delete", who, NOW)!;
  assert.equal(readSession("admin", v, NOW + 1000), null);
  assert.deepEqual(readSession("delete", v, NOW + 1000), who);
});

test("expiry: 4 hours for admin, 10 minutes for deletion", () => {
  const a = createSession("admin", who, NOW)!;
  assert.ok(readSession("admin", a, NOW + TTL_MS.admin - 1));
  assert.equal(readSession("admin", a, NOW + TTL_MS.admin + 1), null);
  const d = createSession("delete", who, NOW)!;
  assert.ok(readSession("delete", d, NOW + 9 * 60_000));
  assert.equal(readSession("delete", d, NOW + 11 * 60_000), null);
});

test("tampering is rejected", () => {
  const v = createSession("admin", who, NOW)!;
  const [body, sig] = v.split(".");
  const forged = Buffer.from(JSON.stringify({ i: "1", l: "root", e: NOW + 1e9 })).toString("base64url");
  assert.equal(readSession("admin", `${forged}.${sig}`, NOW + 1), null);
  assert.equal(readSession("admin", `${body}.${sig}x`, NOW + 1), null);
  assert.equal(readSession("admin", `${body}`, NOW + 1), null);
  assert.equal(readSession("admin", "", NOW + 1), null);
  assert.equal(readSession("admin", undefined, NOW + 1), null);
  assert.equal(readSession("admin", `${body}.${sig}.extra`, NOW + 1), null);
});

test("no secret (or a short one) means no sessions", () => {
  const saved = process.env.WEB_SESSION_SECRET;
  process.env.WEB_SESSION_SECRET = "short";
  assert.equal(createSession("admin", who, NOW), null);
  process.env.WEB_SESSION_SECRET = saved;
});

test("a different secret cannot read the cookie", () => {
  const v = createSession("admin", who, NOW)!;
  const saved = process.env.WEB_SESSION_SECRET;
  process.env.WEB_SESSION_SECRET = "fedcba9876543210fedcba9876543210";
  assert.equal(readSession("admin", v, NOW + 1), null);
  process.env.WEB_SESSION_SECRET = saved;
});

test("sameOrigin compares the Origin host with the Host header", () => {
  const req = (h: Record<string, string>) => new Request("https://x.test/api", { headers: h });
  assert.equal(sameOrigin(req({ origin: "https://gitplay.test", host: "gitplay.test" })), true);
  assert.equal(sameOrigin(req({ origin: "https://evil.test", host: "gitplay.test" })), false);
  assert.equal(sameOrigin(req({ host: "gitplay.test" })), false);
});
