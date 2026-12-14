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
| Organizations list | | Organization permission **Members**: Read, or install the app on the organization |
| Projects (organization boards: view, move cards) | | Organization permission **Projects**: Read and write |

Notes
- After you raise an app's permissions, GitHub asks **each installation** to approve them, and the sign-in token only
  carries what was approved. Approve the request on github.com, then sign out and in again in GitPlay.
- A GitHub App token only sees repositories the app is **installed** on.
- GitHub can still refuse some things to GitHub Apps (for example creating repositories in a personal account).
  GitPlay shows GitHub's own message when that happens.

## OAuth App

`/api/auth/start` and the device-flow fallback request `repo workflow gist write:org user delete_repo project`.
`project` and `write:org` are always added, even when `GITHUB_OAUTH_SCOPES` or `GITHUB_SCOPES` is shorter.

GitPlay reads the `X-OAuth-Scopes` header GitHub sends with every answer, compares it with what it asks for, and shows an
**Approve** banner (Repositories tab) when one is missing. Approving opens GitHub's authorization page with just the new
permissions; nothing has to be revoked. A 403 that GitHub blames on a missing scope names the permission to approve.
Organizations that haven't been granted to the app are fixed on `github.com/settings/connections/applications/<client id>`
(the Organizations screen links there).
Override with `GITHUB_OAUTH_SCOPES` (web) and `GITHUB_SCOPES` (`local.properties`, Android).

## Projects

GitHub Projects (the current kind) are GraphQL-only, and who can reach them depends on the sign-in:

- **Personal projects** need an OAuth App sign-in that includes the `project` scope. A GitHub App can never open them (GitHub's rule, not GitPlay's).
- **Organization projects** work with an OAuth App (`project`) or a GitHub App that has the organization permission *Projects*.
- Viewing needs `read:project` at least; moving a card between columns needs `project`.
- After you change scopes or permissions, sign out and back in. The Projects screen explains this when GitHub refuses.

## Not available to either token type

Merging via the merge queue, the notifications inbox (`/notifications`), marking a draft ready for review (GraphQL only),
and uploading release assets are not implemented.
