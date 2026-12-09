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

## Scope (v0.0.0)

Authentication · Dashboard · Repositories (refresh, loading/empty/error) · Repository details (files, folders, README, text file viewer) · Profile · Light/dark themes.

## Known limits

- Sign out removes the token locally; it does not revoke it on GitHub.
- README rendering is a lightweight Markdown subset (no images or tables).
