import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { parseReleases, rank } from "../src/lib/releases.ts";

for (const name of ["app", "web"])
  test(`${name}.md is well formed and newest first`, () => {
    const list = parseReleases(readFileSync(new URL(`../releases/${name}.md`, import.meta.url), "utf8"));
    assert.ok(list.length);
    for (const r of list) {
      assert.ok(r.notes.length, `${r.version} has no notes`);
      assert.ok(r.date, `${r.version} has no date (use "## ${r.version} — YYYY-MM-DD")`);
    }
    for (let i = 1; i < list.length; i++) assert.ok(list[i - 1].date! >= list[i].date!, `${list[i].version} is dated after a newer release`);
    for (let i = 1; i < list.length; i++) assert.ok(rank(list[i - 1].version) > rank(list[i].version), list[i].version);
  });
