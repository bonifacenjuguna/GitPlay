<!--
  WEBSITE RELEASE NOTES: the only place to write them. UPDATE THIS with every change users can notice.
  Website changes only; app changes go in app.md.
  Heading: ## vMAJOR.MINOR.PATCH[-alpha.N|-beta.N|-rc.N] — YYYY-MM-DD   (newest first; the date is required)
  One "- Title: what changed" line per note. See VERSIONING.md.
-->

## v1.2.0-alpha.2 — 2026-12-16
- Versions page: the Android app and Website selectors are now two plain tabs with an underline on the chosen one, instead of tinted cards with glowing dots

## v1.2.0-alpha.1 — 2026-12-16
- Accounts: signing in to the app with GitHub now keeps one record on the website: GitHub ID, username, primary verified email, permissions granted, avatar and first and last sign-in dates. Tokens, repositories and activity are never stored, and the sign-in still works if the database is down
- Data deletion: /delete-data now asks you to sign in with GitHub, shows exactly what is stored and deletes it immediately when you confirm; you can also delete the feedback posts that name your username
- Automatic deletion: a daily job removes any account whose scheduled deletion is 30 days old
- Admin dashboard: /admin for approved GitHub IDs only, with an overview and 30-day chart, a searchable user list with segments, permission coverage, weekly cohorts, a deletion queue, an activity log, a setup check and CSV export
- Privacy Policy: lists the account record (email, ID and username), how long it is kept and how to delete it

## v1.1.0-alpha.5 — 2026-12-16
- Versions page: the two selector cards (Android app and Website) are now compact, side by side even on a phone, and marked with each stream's color

## v1.1.0-alpha.4 — 2026-12-15
- Privacy: explains that a self-hosted GitLab server address is kept on your device and that the app talks to that server directly.

## v1.1.0-alpha.3 — 2026-12-15
- Privacy, terms and data deletion: updated for GitLab, Bitbucket and Azure DevOps accounts.
- Home page: describes what each platform can do in the app.

## v1.1.0-alpha.2 — 2026-12-15
- Sign-in backend: added browser sign-in and renewal for GitLab, Bitbucket and Azure DevOps.

## v1.1.0-alpha.1 — 2026-12-15
- Home page: introduces GitLab, Bitbucket and Azure DevOps support in the app.

## v1.0.0-beta.4 — 2026-12-14
- Sign-in: the "user" permission is now always requested, even when GITHUB_OAUTH_SCOPES is a shorter list, so blocking and following people on GitHub keeps working.

## v1.0.0-beta.3 — 2026-12-14
- Sign-in: the consent reset now says why it failed (the token belongs to a different GitHub app, GitHub refused, or GitHub was unreachable) instead of reporting success, and returns the app's public client ID so the app opens the right GitHub page.

## v1.0.0-beta.2 — 2026-12-14
- Sign-in: the app can now ask for its earlier consent to be cleared before approving new permissions, so GitHub shows its permission page again. The sign-in token is passed straight to GitHub and is never kept or logged.
- Sign-in: the app can name the account that is signed in, so GitHub opens with it already chosen.

## v1.0.0-beta.1 — 2026-12-13
- Header and footer: tidier on phones, and switching theme now swipes across.
- Home page: the phone preview is removed for now.
- Legal: added Privacy Policy, Terms of Use and Data deletion pages.
- Versions page: the Android app and website histories are now shown separately, each with release dates.
- Developer: the footer shows who makes GitPlay and how to reach them.
- Versions page: every app and website release, at /versions.
- Feedback board: public posts with categories, likes, screenshots and developer replies.
- Moderators: GitHub sign-in, a moderation panel and announcements on the board.
- Brand: the website uses the real logo mark and matches the app.
- The website footer lost its Overview and Features links, and the phone preview no longer makes the page drag sideways on phones.
- The website footer is one slim row.

## v0.1.0 — 2026-12-12
- sign-in requests configurable scopes (`GITHUB_OAUTH_SCOPES`).
