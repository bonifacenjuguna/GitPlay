# GitPlay

By Boniface Njuguna · njugunaboniface211@gmail.com

> **Changed something users can notice?** Add it to `web/releases/app.md` or `web/releases/web.md` ([VERSIONING.md](VERSIONING.md)).

Native Android client for browsing **and editing** GitHub repositories, with repository browsing and reviews for GitLab, Bitbucket and Azure DevOps. Kotlin · Jetpack Compose · Material 3 Expressive.

## Repository layout

```
GitPlay/
├── app/        Android app (Kotlin, Compose)
├── web/        Website + GitHub App backend (Next.js, deploy to Vercel)
└── ...         Gradle project files
```

Deploying `web/` on Vercel: **Project Settings → General → Root Directory → `web`**. See `web/README.md`.

## Setup

1. **Create a GitHub App** (GitHub → Settings → Developer settings → GitHub Apps → New).
   - Callback URL: `https://<your-vercel-domain>/api/auth/callback` (needed for browser sign-in).
   - Enable **Device Flow** ("Enable Device Flow" under Identifying and authorizing users).
   - Uncheck **Expire user authorization tokens** (v0.0.0 does not implement token refresh).
   - Uncheck **Webhook → Active**. Callback URL is not required for Device Flow.
   - Repository permissions: see `PERMISSIONS.md` (Contents, Issues, Pull requests, Actions, Workflows, Administration: Read and write).
   - Account permissions: **Starring: Read and write**, **Followers: Read and write**, **Email addresses: Read-only** (optional).
   - Organization permissions (optional, for the Organizations screen): **Members: Read-only**.
2. Install the app on your account/organizations (**All repositories** or selected). GitHub App tokens only see repositories where the app is installed.
   - Set **Setup URL** to the same `https://<your-vercel-domain>/api/auth/callback` and tick **Redirect on update**, so GitHub sends people back into GitPlay after they change access.
   - The app handles this for users: after sign-in, if GitPlay isn't installed anywhere it opens GitHub's repository-access page once; afterwards the Repos tab shows a banner when repositories may be missing (no installation, "selected repositories" only, or organizations without the app).
3. Add to `local.properties` (not committed):
   ```
   GITHUB_CLIENT_ID=Iv1.xxxxxxxxxxxxxxxx
   GITHUB_APP_SLUG=your-app-slug
   ```
4. Open in Android Studio (Narwhal or newer, JDK 17) and run the `app` configuration. If `gradlew` is missing, run `gradle wrapper --gradle-version 8.13` once.

## Architecture

- `data/` — Retrofit + kotlinx.serialization GitHub client, Device Flow auth, Keystore-encrypted token store (AES-256-GCM), error mapping.
- `ui/` — Compose screens, Navigation, ViewModels (manual DI via `AppContainer`).
- Auth: browser sign-in through the Vercel backend (`web/`, holds the client secret; token returns to the app encrypted via `gitplay://auth`), with OAuth Device Flow as a fallback ("Use a code instead"). No client secret is shipped in the app. A `401` response clears the token and returns to sign-in.

## What's in 1.0

- **Navigation** — hamburger drawer (profile, Starred, Organizations, Settings, repository access) plus a bottom bar: Home · Repos · Work · Explore (and People inside an organization). Every feature lives in exactly one place.
- **Spaces** — your account is the Personal space; each organization is another. A pill in the top bar switches between them: Home becomes the organization's Pulse, and Repos, Work, Search, Projects and the create flows show only that organization. See [SPACES.md](SPACES.md) for details.
- **Home** — greeting, "needs your attention" counters (assigned issues, your PRs, review requests), recently viewed, language/stat overview.
- **Repos** — search, type filter, language filter, sorting.
- **Work** — your issues and pull requests across GitHub (assigned / created / mentioned / review requested, open or closed).
- **Explore** — trending repositories, repository and people search, recent searches.
- **Repository** — Code, README, Issues, Pull requests, Commits, Releases and Actions tabs; branch switcher; real GitHub star; contributors; create issues.
- **Issues & PRs** — full conversation, comment, close / reopen, and a coloured diff viewer for pull requests and commits.
- **Files** — syntax highlighting, find in file, go to line, rendered Markdown (tables, images, task lists), image preview with zoom, per-file history.
- **Find in repository** — jump to any file by name or search code (GitHub code search).
- **People** — profiles for users and organizations, followers, following, follow / unfollow.
- **Settings** — theme (system / light / dark), Material You colors, pure-black mode, code font size, wrapping, line numbers, start screen, haptic feedback on/off, **app lock** (fingerprint / face / screen lock, with a timeout and a blank app-switcher card), cache and history controls, and **per-area reset** (appearance, code & reading, general, notifications, security, bookmarks & history, statistics, all settings, or erase everything), sign out.
- Blue "Azure" design system; responses are cached with ETags so refreshes cost no rate limit.

## Feedback (beta)

Content reporting: repositories, issues, pull requests, comments, gists and profiles have a **Report** entry in their ⋮ menu, and About has **Report & safety**. Reports open GitHub's own report form pre-filled with the link, because only GitHub can remove content; GitPlay can also notify the developer. About states plainly that GitPlay is an unofficial app.

Menu → **Feedback** (right after Settings) opens a form: pick a category (Bug, Crash, Error, Idea, Design, Speed, Praise, Other), add a title and details, and for technical reports steps, impact and device details. The post appears on the website's public **/feedback** page with a category tag and a like button. People can post anonymously, and the private email option is still in About and on the form. Setup (storage, moderation) is in `web/README.md`.

## New in 1.1 (beta): read and write

- **Files** — create, edit (with Markdown preview), rename/move, delete, and upload files from your phone. Commit straight to a branch, or to a new branch and continue to a pull request.
- **Branches** — create from any branch, delete, switch.
- **Pull requests** — create (with a compare summary), merge (merge / squash / rebase), review (approve, request changes, comment), update branch, edit, close and reopen.
- **Issues** — edit, labels, assignees, close as completed or not planned, edit/delete comments, emoji reactions.
- **Actions** — re-run all or failed jobs, cancel, start a workflow manually.
- **Releases** — publish or draft with generated notes, delete.
- **Repositories** — create (personal or organization), settings (name, description, topics, visibility, features, default branch, archive), fork, watch, delete.
- **Profile** — edit name, bio, company, location, website.
- **Gists** — list, view, create, edit, delete.

See `PERMISSIONS.md` for what the GitHub App must allow. Write actions are hidden when you lack push access.

## Limits

Notifications aren't available to GitHub App user tokens. Code search is limited by GitHub to 10 requests a minute and only indexes default branches.

## Other platforms

Browser sign-in for GitLab, Bitbucket and Azure DevOps is set up in [OAUTH.md](OAUTH.md).
