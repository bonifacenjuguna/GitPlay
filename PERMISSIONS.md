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
| Collaborators, repository invitations, deploy keys, branch protection, transfer | Administration: Read and write | |
| Webhooks | Webhooks: Read and write | |
| Actions variables | Variables: Read and write | |
| Edit history, tags, publish local repositories | Contents: Read and write | |
| Watch / unwatch | Metadata: Read-only | Watching: Read and write |
| Star | | Starring: Read and write |
| Follow / unfollow | | Followers: Read and write |
| Block / unblock a person on your own account | | Block another user: Read and write |
| Edit profile | | Profile: Read and write |
| Gists | | Gists: Read and write |
| Organizations list | | Organization permission **Members**: Read, or install the app on the organization |
| Organization people, teams and invitations (view) | | Organization permission **Members**: Read |
| Invite, remove, make owner, create and delete teams, block users, edit organization profile and rules | | Organization permissions **Members**: Read and write, **Administration**: Read and write |
| Projects (organization boards: view, move cards) | | Organization permission **Projects**: Read and write |

Notes
- After you raise an app's permissions, GitHub asks **each installation** to approve them, and the sign-in token only
  carries what was approved. Approve the request on github.com, then sign out and in again in GitPlay.
- A GitHub App token only sees repositories the app is **installed** on.
- GitHub can still refuse some things to GitHub Apps (for example creating repositories in a personal account).
  GitPlay shows GitHub's own message when that happens.

## Contributing to other people’s repositories

**Contribute a change** forks the repository, creates a branch in your fork and opens a pull request against the original. An OAuth App sign-in with `repo` can do this for public repositories. A GitHub App token is usually refused (403) for repositories the app is not installed on; GitPlay then offers GitHub’s own fork or compare page instead.

Reverting a merged pull request (GraphQL `revertPullRequest`) needs Pull requests and Contents write. Deleting workflow runs needs Actions write.

## OAuth App

`/api/auth/start` and the device-flow fallback request `repo workflow gist write:org admin:org user delete_repo project`.
`project`, `user`, `write:org` and `admin:org` are always added, even when `GITHUB_OAUTH_SCOPES` or `GITHUB_SCOPES` is shorter.
`admin:org` is what GitHub requires to invite or remove people, change roles, edit an organization's profile and rules, and block users; `write:org` alone covers listing organizations and teams.

GitPlay reads the `X-OAuth-Scopes` header GitHub sends with every answer, compares it with what it asks for, and shows an
**Approve** banner (Repositories tab) when one is missing. Approving opens GitHub's authorization page with just the new
permissions; nothing has to be revoked. A 403 that GitHub blames on a missing scope names the permission to approve.
Organizations that haven't been granted to the app are fixed on `github.com/settings/connections/applications/<client id>`
(the Organizations screen links there).
`user` is also what blocks a person on your own GitHub account (`PUT /user/blocks/{login}`). Without it the block still hides them in GitPlay, and the app says GitHub was not updated and offers **Approve**.
Override with `GITHUB_OAUTH_SCOPES` (web) and `GITHUB_SCOPES` (`local.properties`, Android).

## What the website keeps from a sign-in

When someone signs in to the app with GitHub, the website reads `GET /user` and `GET /user/emails` with the new token and keeps: numeric ID, username, primary verified email, the scopes GitHub reports in `X-OAuth-Scopes`, avatar URL, and the first and last sign-in dates. Nothing else, and never the token.

- The email comes from `/user/emails`, which needs the `user` scope (OAuth App) or the account permission **Email addresses: Read** (GitHub App). Without it the account is saved with no email, and an email saved earlier is left as it was.
- A GitHub App token sends no scope list, so those accounts are saved with an empty list and are not counted as missing permissions.
- The admin dashboard (`/admin`) and the data deletion page ask GitHub for **no** permissions. They only read the numeric ID and revoke the token at once.
- Deleting is described in the Privacy Policy and on `/delete-data`.

## Spaces

Choosing an organization as your Space adds no new permission. It uses these calls, each with the access the Organizations screen already needs:

| What the app shows | Call | Needs |
|---|---|---|
| Your organizations and your role in each | `GET /user/orgs`, `GET /user/memberships/orgs`, app installations | Organization permission **Members**: Read (or the app installed on the organization) |
| Every repository of the organization | `GET /orgs/{org}/repos` (up to 10 pages of 100) | `repo` / `read:org`, or the app installed with **Metadata**. A refusal keeps the list already on screen |
| People count in the organization's Pulse | `GET /orgs/{org}/members?per_page=1` (the count is the last page in the `Link` header) | `read:org`, or Members: Read. Shows a dash when refused |
| Your reviews, issues and pull requests there, and its open totals | `GET /search/issues` with `org:<login>` added | Same as Home |
| "Needs attention" (latest failed run) | `GET /repos/{owner}/{repo}/actions/runs?status=failure&per_page=1` for up to 6 repositories | Repository permission **Actions**: Read. The section is hidden when every repository refuses |
| Leave organization | `DELETE /orgs/{org}/members/{you}` | `write:org`. GitHub's own message is shown if it refuses, for example for the last owner |

Which Space you last used, and the cached list of organization names, are stored on the phone only, per account.

## Organizations

The **Manage** screen (Organizations list row menu, or the people button on an organization's profile) shows whatever your
role allows. Owners can invite by username or email, change roles, remove people (also several at once with hold-to-select),
cancel invitations, create and delete teams and edit their members, remove outside collaborators, block users, edit the
profile, set the default repository permission and who can create repositories. Members can read people and teams and
change whether their own membership is public, or leave. GitHub's own message is shown when it refuses something.

## Projects

GitHub Projects (the current kind) are GraphQL-only, and who can reach them depends on the sign-in:

- **Personal projects** need an OAuth App sign-in that includes the `project` scope. A GitHub App can never open them (GitHub's rule, not GitPlay's).
- **Organization projects** work with an OAuth App (`project`) or a GitHub App that has the organization permission *Projects*.
- Viewing needs `read:project` at least; moving a card between columns needs `project`.
- After you change scopes or permissions, sign out and back in. The Projects screen explains this when GitHub refuses.

## Not available to either token type

Merging via the merge queue, the notifications inbox (`/notifications`), marking a draft ready for review (GraphQL only),
and uploading release assets are not implemented.

## Other platforms

| Platform | Browser sign-in | Token |
| --- | --- | --- |
| GitLab | `api read_user` | `api`, or `read_api` to only read |
| Bitbucket | account, workspace and project read; repositories, pull requests and pipelines write | `read:user`, `read:workspace`, `read:project`, and read and write for `repository`, `pullrequest` and `pipeline` |
| Azure DevOps | `vso.code_write vso.work_write vso.profile` | Code and Work Items, read (write to comment) |

### Self-hosted GitLab

Choose **Other ways to sign in**, then **Self-hosted GitLab**, and enter the server address (for example `gitlab.example.com`) and a personal access token with the `api` scope. Only https addresses are accepted, and the server needs a certificate Android trusts. Browser sign-in is for gitlab.com only, because it goes through GitPlay's website and its registered GitLab application. Each self-hosted account is a separate account, even when the usernames match.

### Labels, assignees and reviewers

| Platform | What it shows and changes | What it needs |
| --- | --- | --- |
| GitLab | Labels and assignees on issues and merge requests; the people list is the project's members (`GET /projects/{id}/members/all`) | `api` (`read_api` shows them, not edits) |
| Bitbucket | Reviewers on a pull request; the people list is the workspace's members (`GET /workspaces/{workspace}/members`). Bitbucket has no labels | Pull requests write, and workspace membership read |
| Azure DevOps | Tags and the assignee on work items; labels and reviewers on pull requests | Work Items write for tags and the assignee, Code write for pull request labels and reviewers |
| Azure DevOps (people list) | Choosing a person lists the members of the project's teams (`GET /_apis/projects/{project}/teams/{team}/members`) | Project and Team: Read (`vso.project`). Browser sign-in does not ask for it yet, so choosing a person may say it could not load the people; **Assign to me** still works, and a token with that scope does |

### Files on GitLab, Bitbucket and Azure DevOps

New file, upload, rename or move, delete and download use the same repository permissions as editing a file. Each change is one commit on the branch you are viewing.

| Platform | What it calls | Needs |
|---|---|---|
| GitLab | `POST /projects/{id}/repository/commits` (create, update, delete, move; uploads are sent as base64); download is `GET /projects/{id}/repository/files/{path}/raw` | `api` (`read_api` can download, not change) |
| Bitbucket | `POST /repositories/{workspace}/{repo}/src` (multipart; a move writes the new path and deletes the old one); download is `GET .../src/{commit}/{path}` | Repositories: read and write |
| Azure DevOps | `POST .../git/repositories/{repo}/pushes` (add, edit, delete, rename; uploads are base64); download is `GET .../items?download=true` | Code: read and write (`vso.code_write`) |

Files over 25 MB are refused on the phone. A protected branch refuses the commit on every platform, and the server's own message is shown.

### Releases, tags, compare and search on GitLab, Bitbucket and Azure DevOps

Reading these uses the same read access as browsing code. Making or deleting a tag, and making a release, are writes.

| Platform | What it calls | Needs |
|---|---|---|
| GitLab | `GET/POST /projects/{id}/releases`; `GET/POST/DELETE /projects/{id}/repository/tags`; `GET /projects/{id}/repository/compare`; `GET /projects/{id}/search?scope=blobs`; issue and merge request search is `?search=` | `api` (`read_api` can read, not tag or release) |
| Bitbucket | `GET/POST/DELETE /repositories/{workspace}/{repo}/refs/tags`; `GET .../commits?include&exclude` and `GET .../diff/{a}..{b}`; `GET /workspaces/{workspace}/search/code`; pull request search is a `title ~` query. Bitbucket has no releases and indexes the main branch only for code search | Repositories: read and write; Pull requests: read |
| Azure DevOps | `GET /git/repositories/{repo}/refs?filter=tags/`, `POST .../refs` and `POST .../annotatedtags`; `GET .../diffs/commits` and `GET .../commits` with a compare version; code search is `POST almsearch.dev.azure.com/{org}/{project}/_apis/search/codesearchresults`; work item search is a WIQL `CONTAINS` query. Azure DevOps has no releases in the repository | Code: read and write (`vso.code_write`); Code Search needs the extension on the organization and `vso.search`, which browser sign-in does not ask for yet, so code search may say it was refused until a token with that scope is used |

Setup is in [OAUTH.md](OAUTH.md).
