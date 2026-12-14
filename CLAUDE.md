# Instructions for Claude

Read this file and the files it names at the start of every task in this repository. Do not skip the final steps.

## Files to read first

- [COMMITS.md](COMMITS.md): how commit messages are written
- [VERSIONING.md](VERSIONING.md): how release notes and versions are written
- [PERMISSIONS.md](PERMISSIONS.md): what GitPlay asks GitHub for. Read it when a change touches sign-in or scopes

## Final steps after every implementation

Do all of these, in order, every time. A task is not finished until they are done.

1. **Release notes.** Add a new `## vX.Y.Z-stage.N — YYYY-MM-DD` heading at the top of `web/releases/app.md` (Android app changes), `web/releases/web.md` (website or backend changes), or both. Follow VERSIONING.md: bump the version, keep the format, one `- Title: what changed` line per note.
2. **Commit message.** Write a title and description that follow COMMITS.md. Give it to the person at the end of the reply.
3. **Repackage.** Rebuild the full project zip from the repository root (excluding `node_modules` and `.git`), save it to `/mnt/user-data/outputs/`, and present it. Do a full repackage even for a one-line fix, and never hand back loose files.
4. **Reply.** Say what changed, what was not tested, and give the commit message.

## Rules

- Never leave the repackage for the person to ask for.
- If a file named here is missing, say so instead of guessing its rules.
- Release notes are the only changelog. Do not edit CHANGELOG.md.
