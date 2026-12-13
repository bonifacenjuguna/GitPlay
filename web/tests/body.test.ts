import { test } from "node:test";
import assert from "node:assert/strict";
import { readJson } from "../src/lib/body.ts";

const post = (body: string, headers: Record<string, string> = {}) => new Request("http://x/", { method: "POST", body, headers });

test("readJson accepts normal JSON", async () => {
  assert.deepEqual(await readJson(post('{"a":1}')), { a: 1 });
});

test("readJson rejects malformed and oversized bodies", async () => {
  assert.equal(await readJson(post("{nope")), undefined);
  assert.equal(await readJson(post(JSON.stringify({ a: "x".repeat(100) })), 50), undefined);
});

test("readJson counts bytes, not characters", async () => {
  const body = JSON.stringify({ a: "é".repeat(40) }); // short in characters, long in bytes
  assert.equal(await readJson(post(body), body.length + 5), undefined);
});
