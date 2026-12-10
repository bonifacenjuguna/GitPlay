# Permissions GitPlay 1.1 uses

GitPlay now reads **and writes**. Which write features work depends on what the GitHub App (or OAuth App) is allowed to do.

## GitHub App (recommended; no scopes, permissions live on the app)

| Feature | Repository permission | Account permission |
|---|---|---|
| Create / edit / rename / delete / upload files | Contents: Read and write | |
| Branches (create, delete), releases | Contents: Read and write | |
| Pull requests (create, merge, review, update branch) | Pull requests: Read and write, Contents: Read and write | |
| Issues, comments, labels, assignees, reactions | Issues: Read and write | |
| Re-run / cancel runs, run workflows | Actions: Read and write | |
| Edit workflow files | Workflows: Read and write | |
| Repository settings, topics, delete, fork, create | Administration: Read and write | |
| Watch / unwatch | Metadata: Read-only | Watching: Read and write |
| Star | | Starring: Read and write |
| Follow / unfollow | | Followers: Read and write |
| Edit profile | | Profile: Read and write |
| Gists | | Gists: Read and write |

Notes
- After you raise an app's permissions, GitHub asks **each installation** to approve them, and the sign-in token only
  carries what was approved. Approve the request on github.com, then sign out and in again in GitPlay.
- A GitHub App token only sees repositories the app is **installed** on.
- GitHub can still refuse some things to GitHub Apps (for example creating repositories in a personal account).
  GitPlay shows GitHub's own message when that happens.

## OAuth App

`/api/auth/start` and the device-flow fallback request `repo workflow gist read:org user delete_repo`.
Override with `GITHUB_OAUTH_SCOPES` (web) and `GITHUB_SCOPES` (`local.properties`, Android).

## Not available to either token type

Merging via the merge queue, the notifications inbox (`/notifications`), marking a draft ready for review (GraphQL only),
and uploading release assets are not implemented.
