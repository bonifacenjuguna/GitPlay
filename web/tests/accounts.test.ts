import { test } from "node:test";
import assert from "node:assert/strict";
import {
  EXPECTED_SCOPES, accountFromRow, accountsToCsv, ago, cleanAvatar, csvCell, daysUntilPurge, fillDays, hasScope,
  isGithubId, isGithubLogin, missingScopes, parseScopes, pct, primaryVerifiedEmail, purgeDate,
} from "../src/lib/accounts.ts";

test("parseScopes reads GitHub's header and ignores junk", () => {
  assert.deepEqual(parseScopes("repo, user,  gist"), ["gist", "repo", "user"]);
  assert.deepEqual(parseScopes(""), []);
  assert.deepEqual(parseScopes(null), []);
  assert.deepEqual(parseScopes("repo, repo, <script>"), ["repo"]);
});

test("missingScopes: none for GitHub App sign-ins, and a broader scope covers a narrower one", () => {
  assert.deepEqual(missingScopes([]), []);
  assert.deepEqual(missingScopes([...EXPECTED_SCOPES]), []);
  assert.deepEqual(missingScopes(["repo", "user"]).sort(), ["admin:org", "delete_repo", "gist", "project", "workflow"]);
  assert.equal(hasScope(["admin:org"], "write:org"), true);
  assert.equal(hasScope(["user"], "user:email"), true);
  assert.equal(hasScope(["repo"], "gist"), false);
});

test("primaryVerifiedEmail takes only the primary verified address", () => {
  const list = [
    { email: "old@example.com", primary: false, verified: true },
    { email: "me@example.com", primary: true, verified: true },
  ];
  assert.equal(primaryVerifiedEmail(list), "me@example.com");
  assert.equal(primaryVerifiedEmail([{ email: "me@example.com", primary: true, verified: false }]), null);
  assert.equal(primaryVerifiedEmail([{ email: "x@example.com", primary: false, verified: true }]), null);
  assert.equal(primaryVerifiedEmail([{ email: "not an email", primary: true, verified: true }]), null);
  assert.equal(primaryVerifiedEmail({ message: "Not Found" }), null);
  assert.equal(primaryVerifiedEmail(null), null);
});

test("id, login and avatar validation", () => {
  assert.equal(isGithubId("583231"), true);
  assert.equal(isGithubId("12a"), false);
  assert.equal(isGithubId(583231), false);
  assert.equal(isGithubLogin("octocat"), true);
  assert.equal(isGithubLogin("-bad"), false);
  assert.equal(isGithubLogin("a".repeat(40)), false);
  assert.equal(cleanAvatar("https://avatars.githubusercontent.com/u/583231?v=4"), "https://avatars.githubusercontent.com/u/583231?v=4");
  assert.equal(cleanAvatar("https://evil.example.com/a.png"), null);
  assert.equal(cleanAvatar("http://avatars.githubusercontent.com/u/1"), null);
  assert.equal(cleanAvatar("javascript:alert(1)"), null);
  assert.equal(cleanAvatar(undefined), null);
});

test("deletion schedule is 30 days", () => {
  const asked = "2026-12-01T00:00:00.000Z";
  assert.equal(purgeDate(asked).toISOString(), "2026-12-31T00:00:00.000Z");
  assert.equal(daysUntilPurge(asked, new Date("2026-12-16T00:00:00Z")), 15);
  assert.equal(daysUntilPurge(asked, new Date("2026-12-30T12:00:00Z")), 1);
  assert.equal(daysUntilPurge(asked, new Date("2027-01-05T00:00:00Z")), 0);
});

test("csvCell quotes, and neutralises spreadsheet formulas", () => {
  assert.equal(csvCell("plain"), "plain");
  assert.equal(csvCell('a,"b"'), '"a,""b"""');
  assert.equal(csvCell("=HYPERLINK(1)"), "'=HYPERLINK(1)");
  assert.equal(csvCell("+1"), "'+1");
  assert.equal(csvCell(null), "");
  assert.equal(csvCell(42), "42");
});

test("accountsToCsv has a header and one line per account", () => {
  const a = accountFromRow({
    github_id: "583231", username: "octocat", email: "octo@example.com", scopes: "repo user", avatar_url: null,
    first_sign_in: new Date("2026-12-01T10:00:00Z"), last_sign_in: "2026-12-10T10:00:00Z", deletion_requested_at: null,
  });
  assert.deepEqual(a.scopes, ["repo", "user"]);
  assert.equal(a.firstSignIn, "2026-12-01T10:00:00.000Z");
  const lines = accountsToCsv([a]).trim().split("\r\n");
  assert.equal(lines.length, 2);
  assert.equal(lines[0].split(",")[0], "github_id");
  assert.equal(lines[1], "583231,octocat,octo@example.com,repo user,,2026-12-01T10:00:00.000Z,2026-12-10T10:00:00.000Z,");
});

test("fillDays returns one point per day, oldest first, zero where empty", () => {
  const now = new Date("2026-12-16T12:00:00Z");
  const pts = fillDays({ "2026-12-16": 3, "2026-12-14": 1 }, { "2026-12-15": 2 }, 4, now);
  assert.deepEqual(pts.map((p) => p.day), ["2026-12-13", "2026-12-14", "2026-12-15", "2026-12-16"]);
  assert.deepEqual(pts.map((p) => p.created), [0, 1, 0, 3]);
  assert.deepEqual(pts.map((p) => p.seen), [0, 0, 2, 0]);
});

test("pct and ago", () => {
  assert.equal(pct(1, 3), 33);
  assert.equal(pct(5, 0), 0);
  const now = new Date("2026-12-16T12:00:00Z");
  assert.equal(ago("2026-12-16T11:59:50Z", now), "just now");
  assert.equal(ago("2026-12-16T11:30:00Z", now), "30 min ago");
  assert.equal(ago("2026-12-16T09:00:00Z", now), "3 h ago");
  assert.equal(ago("2026-12-04T12:00:00Z", now), "12 d ago");
  assert.equal(ago("2026-08-01T12:00:00Z", now), "2026-08-01");
});
