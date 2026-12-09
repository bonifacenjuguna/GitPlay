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
- **Code viewer** — line numbers, syntax highlighting (light + dark), wrap toggle, text selection, copy contents / link, share, open on GitHub.
- **Profile** — stats, details, appearance (System / Light / Dark), code wrapping, manage repository access, sign out.
- **GitHub links** — `github.com/{owner}/{repo}` links open inside GitPlay (enable under *App info → Open by default → Add links*). Other github.com links are handed to your browser.

Design system lives in `ui/theme` (palette "paper & moss", typography, shapes) and `ui/components/Design.kt` (rows, tiles, stat strip, language bar, skeleton loaders). Swap fonts in one place: `ui/theme/Type.kt`.

## Permissions

The app only needs **Contents: Read-only** and **Metadata: Read-only** for everything above. Explore uses public data.
Future features need more on the GitHub App: Issues / Pull requests (read), Actions (read), Commit statuses (read), account **Starring**.
The Notifications API does not accept GitHub App tokens, so a notifications tab would need a different auth route.

## Known limits

- Sign out removes the token locally; it does not revoke it on GitHub.
- README rendering is a lightweight Markdown subset (no images or tables yet).
- Repos list only shows repositories the GitHub App can access (Explore covers public ones).
- Unauthenticated-style search is rate limited by GitHub (30 requests/minute); the app debounces typing.

## Roadmap

Markdown images + tables · offline cache (Room + ETags) · Issues & Pull Requests · Actions runs · releases · diff viewer · tablet / foldable layout · custom fonts (Inter + JetBrains Mono).
