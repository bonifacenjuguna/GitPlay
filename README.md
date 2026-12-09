# GitPlay — v0.0.0 Beta

Native Android client for browsing GitHub repositories. Kotlin · Jetpack Compose · Material 3 Expressive.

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
   - Repository permissions: **Contents: Read-only**, **Metadata: Read-only**.
   - Account permissions (optional): **Email addresses: Read-only**.
2. Install the app on your account/organizations (**All repositories** or selected). GitHub App tokens only see repositories where the app is installed.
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

## Scope (v0.0.0-beta)

- **Home** — time-aware greeting, overview (repos, private, stars, languages + language bar), "Jump back in" (recently opened), Favorites, recently updated.
- **Repos** — search by name / topic / language, filters (All, Public, Private, Forks, Archived), sort (updated, name, stars), pull to refresh.
- **Explore** — search every public repository on GitHub, "Trending this week", language chips. Not limited to repos where the GitHub App is installed.
- **Repository** — header with stats, topics and language bar, **branch switcher**, breadcrumb file browser, README, **commit history** (paged), favorite / share / copy link.
- **Issues & pull requests** — Open / Closed lists with labels and status, paged. Detail screens render the description and full conversation as Markdown. Pull requests also show branches, +/− stats and a **Files changed** diff viewer (collapsible per file, add/remove tinting).
- **Code viewer** — line numbers, syntax highlighting (light + dark), wrap toggle, text selection, copy contents / link, share, open on GitHub.
- **Sign-in** — editorial welcome screen with a commit-graph illustration; browser sign-in or device code.
- **Profile** — stats, details, appearance (System / Light / Dark), code wrapping, manage repository access, sign out.
- **GitHub links** — `github.com/{owner}/{repo}` links open inside GitPlay (enable under *App info → Open by default → Add links*). Issue and pull request links open straight on that item. Other github.com links are handed to your browser.

Visual language: custom stroke icon set (`res/drawable/ic_*.xml`), generated language-tinted repo avatars, a floating pill navigation bar, a language donut on Home, and animated list/tab transitions.

Design system lives in `ui/theme` (palette "paper & moss", typography, shapes) and `ui/components/Design.kt` (rows, tiles, stat strip, language bar, skeleton loaders). Swap fonts in one place: `ui/theme/Type.kt`.

## Sign-in type

GitPlay works with either a **GitHub App** or an **OAuth App** client ID.
- **OAuth App:** access is decided by *scopes*, which the app now requests at sign-in (`repo read:user read:org`). Tick **Enable Device Flow** on the OAuth App for the code sign-in. Organization repos may need the org to approve the app (GitHub → Settings → Applications → Authorized OAuth Apps → grant access). Existing users must **sign out and sign in again** to receive the new scopes.
- **GitHub App:** access is decided by the app's permissions *and* which repositories it is installed on; scopes are ignored.

## Permissions

Browsing, code and commits need **Contents: Read-only** and **Metadata: Read-only**. Explore uses public data.
Issues and pull requests (lists, conversations, diffs) additionally need **Issues: Read-only** and **Pull requests: Read-only** on the GitHub App. After you enable them, accept the updated permissions on GitHub (Settings → Applications → your app). Until then those two tabs show a message explaining what to enable.
Later features would need Actions (read), Commit statuses (read) and account **Starring**.
The Notifications API does not accept GitHub App tokens, so a notifications tab would need a different auth route.

## Known limits

- Sign out removes the token locally; it does not revoke it on GitHub.
- README rendering is a lightweight Markdown subset (no images or tables yet).
- Repos list only shows repositories the GitHub App can access (Explore covers public ones).
- Search is rate limited by GitHub (30 requests/minute); the app debounces typing.
- Diffs show the first 500 lines per file and the first 100 files per pull request; use *Open on GitHub* for the rest.
- Issues and pull requests are read-only for now (no commenting yet).

## Roadmap

Markdown images + tables · offline cache (Room + ETags) · Actions runs · releases · tablet / foldable layout · custom fonts (Inter + JetBrains Mono) · review comments on diffs.
