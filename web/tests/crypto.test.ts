import { test } from "node:test";
import assert from "node:assert/strict";
import { createHmac, randomBytes } from "node:crypto";
import { openToken, safeEqual, sealToken, verifyGitHubSignature } from "../src/lib/crypto.ts";

const secret = "It's a Secret to Everybody";
const body = Buffer.from("Hello, World!");
const sign = (b: Buffer, s = secret) => "sha256=" + createHmac("sha256", s).update(b).digest("hex");

test("GitHub documented test vector", () => {
  assert.equal(
    sign(body),
    "sha256=757107ea0eb2509fc211221cce984b8a37570b6d7586c22c46f4379c8b043e17",
  );
  assert.equal(verifyGitHubSignature(body, sign(body), secret), true);
});

test("rejects tampered body, wrong secret, bad formats", () => {
  assert.equal(verifyGitHubSignature(Buffer.from("Hello, World?"), sign(body), secret), false);
  assert.equal(verifyGitHubSignature(body, sign(body, "other"), secret), false);
  assert.equal(verifyGitHubSignature(body, null, secret), false);
  assert.equal(verifyGitHubSignature(body, "sha1=abc", secret), false);
  assert.equal(verifyGitHubSignature(body, "sha256=abc", secret), false);
  assert.equal(verifyGitHubSignature(body, sign(body), ""), false);
});

test("safeEqual", () => {
  assert.equal(safeEqual("abc", "abc"), true);
  assert.equal(safeEqual("abc", "abd"), false);
  assert.equal(safeEqual("abc", "abcd"), false);
});

test("sealToken round-trips and rejects the wrong key", () => {
  const key = randomBytes(32).toString("base64url");
  const sealed = sealToken("ghu_exampletoken123", key);
  assert.match(sealed, /^[A-Za-z0-9_-]+$/);
  assert.equal(openToken(sealed, key), "ghu_exampletoken123");
  assert.throws(() => openToken(sealed, randomBytes(32).toString("base64url")));
  assert.throws(() => sealToken("x", "short"));
});
