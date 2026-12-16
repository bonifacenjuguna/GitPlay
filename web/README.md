# GitPlay — Website & GitHub Integration Backend

Official homepage and serverless endpoints for [GitPlay](#), an independent native Android GitHub client.

- **Next.js 15** (App Router, TypeScript) · **Tailwind CSS 4** · deploys on **Vercel**
- `/` — landing page (dark-first, light toggle)
- `/api/auth/start` — begins browser sign-in for the Android app (sets short-lived cookies, redirects to GitHub)
- `/api/auth/callback` — GitHub App authorization / setup callback; for app sign-ins it returns the token to the app **encrypted** (AES-256-GCM with a one-time key the app generated) via `gitplay://auth?d=...`
- `/api/github/webhook` — GitHub App webhook receiver
- `/feedback` — public feedback board: posts from the app, category tags, likes, optional developer replies. Responsive: sticky category sidebar on desktop, wrapped chips on tablet, scrolling chip bar on phones
- `/api/feedback` — list and post feedback; `/api/feedback/:id/like` toggles a like
- No accounts, no analytics. The only stored data is feedback posts and likes (see *Feedback board*).

## Environment variables

Copy `.env.example` to `.env.local` for local development. **Never commit real secrets** (`.env*` is git-ignored except `.env.example`).

| Variable | Used by | Notes |
|---|---|---|
| `GITHUB_APP_ID` | reserved | App ID (not needed by current endpoints; kept for future App JWT use) |
| `GITHUB_CLIENT_ID` | callback | GitHub App Client ID |
| `GITHUB_CLIENT_SECRET` | callback | **Server only.** Generate on the App page |
| `GITHUB_WEBHOOK_SECRET` | webhook | Random string, same value as in the App's webhook settings |
| `GITHUB_CALLBACK_URL` | callback | Exactly equals a registered Callback URL, e.g. `https://your-domain.com/api/auth/callback` |
| `NEXT_PUBLIC_SITE_URL` | site | e.g. `https://your-domain.com` |
| `DATABASE_URL` | feedback | Neon Postgres connection string (also read as `POSTGRES_URL`). Added automatically by Vercel's Neon integration |
| `FEEDBACK_ADMIN_TOKEN` | feedback | Optional. Enables reply / status / delete |
| `FEEDBACK_SALT` | feedback | Optional. Extra secret for the like and rate-limit hashes |
| `ADMIN_GITHUB_IDS` | /admin | Comma-separated numeric GitHub IDs allowed into `/admin`. Not the moderators' list |
| `WEB_SESSION_SECRET` | /admin, /delete-data | 32+ characters. Signs the two session cookies |
| `CRON_SECRET` | daily purge | 16+ characters. Vercel sends it to `/api/cron/purge`, which refuses to run without it |

Generate a webhook secret: `openssl rand -hex 32`

## Accounts, admin dashboard and data deletion

Every GitHub sign-in in the Android app leaves one row in `github_users`: numeric ID, username, primary verified email, scopes granted, avatar URL, first and last sign-in. Never tokens, codes, the client secret, repositories or activity. The sign-in never waits on or fails because of this: if the database is slow or down, the row is skipped.

- **`/admin`** (set `ADMIN_GITHUB_IDS` and `WEB_SESSION_SECRET`): overview and 30-day chart, searchable user list with segments, permission coverage, weekly cohorts, deletion queue, activity log, a setup check and CSV export. Admin actions are logged for 90 days in `admin_log`, which moderators cannot see.
- **`/delete-data`**: the person signs in with GitHub (no permissions asked, token revoked at once), sees what is stored and confirms; the row is deleted immediately. They can also delete the feedback posts that name their username.
- **Daily purge**: `vercel.json` runs `/api/cron/purge` at 03:00 UTC. It deletes rows whose scheduled deletion (set from `/admin`) is 30 days old and trims the admin log. Set `CRON_SECRET`.

## Feedback board

The Android app posts feedback to `POST /api/feedback`; `/feedback` shows it publicly, with a category tag on every post and a like button.

**Storage.** Neon Postgres, through Neon's serverless HTTP driver (no connection pool to manage). On Vercel: *Storage → Marketplace → Neon → Connect Project*; it adds `DATABASE_URL`. Then redeploy. The tables (`feedback`, `feedback_likes`, `rate_limits`) are created automatically on the first request; `db/schema.sql` documents them and can be run by hand. Without `DATABASE_URL` the page says the board is being set up and the app falls back to email. The same database can serve the future `/admin`.

**What is public.** Category, title, details, optional steps/impact/area, app version, Android version, the GitHub username (only if the person didn't choose anonymous) and, for technical reports only, the device model. Likes are stored as salted hashes of a random id the browser or app keeps; addresses are only used, hashed, for rate limits.

**Limits.** 5 posts per hour per address; 60 likes per 10 minutes per visitor; at most 2 links per post; text is stored as plain text and never rendered as HTML.

**Moderating.** Set `FEEDBACK_ADMIN_TOKEN` (otherwise these endpoints answer 404), then:

```bash
# mark as planned / progress / done / declined (null clears) and add a public reply
curl -X PATCH https://your-domain.com/api/feedback/12 \
  -H "Authorization: Bearer $FEEDBACK_ADMIN_TOKEN" -H "Content-Type: application/json" \
  -d '{"status":"planned","reply":"Thanks, this is on the list for 1.2."}'

# remove a post
curl -X DELETE https://your-domain.com/api/feedback/12 -H "Authorization: Bearer $FEEDBACK_ADMIN_TOKEN"
```

Note: a post names the GitHub login the app reports. It is not verified, so treat names as a convenience, not proof.

## Create the GitHub App

GitHub → **Settings → Developer settings → GitHub Apps → New GitHub App**

| Field | Value |
|---|---|
| Name | `GitPlay` (must be globally unique) |
| Homepage URL | `https://your-domain.com` |
| Callback URL | `https://your-domain.com/api/auth/callback` |
| Expire user authorization tokens | **Off** (GitPlay v0.0.0 does not refresh tokens) |
| Request user authorization (OAuth) during installation | Optional |
| Setup URL (optional) | `https://your-domain.com/api/auth/callback` |
| Enable Device Flow | **On** (used by the Android app) |
| Webhook → Active | On |
| Webhook URL | `https://your-domain.com/api/github/webhook` |
| Webhook secret | value of `GITHUB_WEBHOOK_SECRET` |
| SSL verification | Enabled |
| Repository permissions | **Contents: Read-only**, **Metadata: Read-only** |
| Account permissions (optional) | Email addresses: Read-only |
| Where can this app be installed | Any account (or only yours while testing) |

After creating it:
1. Note the **App ID** and **Client ID**.
2. Click **Generate a new client secret** and copy it immediately.
3. Add all values to Vercel (below), then use the same **Client ID** in the Android app's `local.properties` (`GITHUB_CLIENT_ID`) and the App's slug as `GITHUB_APP_SLUG`.
4. **Install App** on your account and grant repository access.

## Deploy to Vercel

1. Push the repository to GitHub (without `.env` files).
2. Vercel → **Add New → Project** → import the repository and set **Root Directory** to `web` (framework auto-detected as Next.js).
3. **Settings → Environment Variables**: add the six variables for Production (and Preview if needed).
4. Deploy. Then set the real domain in the GitHub App's Homepage, Callback and Webhook URLs, and in `GITHUB_CALLBACK_URL` / `NEXT_PUBLIC_SITE_URL`, and redeploy.
5. In the GitHub App → **Advanced → Recent Deliveries**, press **Redeliver** on the `ping` event; it should return `200`.

Local development: `npm install && npm run dev` → http://localhost:3000

## Endpoints

### `GET /api/auth/callback`
- Handles GitHub `error` responses, App **setup redirects** (`installation_id`), and authorization `code` + `state` callbacks.
- Strictly validates `code`, `state` and PKCE verifier formats.
- If an `HttpOnly` `gitplay_oauth_state` cookie exists it must match `state` (constant-time compare).
- If an `HttpOnly` `gitplay_pkce_verifier` cookie exists (RFC 7636), it is sent as `code_verifier` in the exchange.
- Exchanges the code server-side with `GITHUB_CLIENT_SECRET`. **The access token is never returned, logged or stored**; it is revoked right after the exchange succeeds. The endpoint confirms the web authorization flow works and returns a minimal HTML status page (`200`, `400`, `403`, `500`, `502`). All responses are `no-store`.
- Note: with no database, this backend cannot hand a token to the app. GitPlay's Android app signs in directly with Device Flow, which needs no backend or secret.

### `POST /api/github/webhook`
- Verifies `X-Hub-Signature-256` (HMAC-SHA256) over the **raw request body** with a constant-time comparison; invalid → `401`.
- Requires `Content-Type: application/json` (configure the webhook this way) and a valid `X-GitHub-Event`.
- Responses: `200` handled · `202` valid but unhandled event · `400` malformed · `401` bad signature · `413` too large · `415` wrong content type · `500` misconfigured.
- Add events in `src/lib/webhook-handlers.ts`. Handlers log only event, action and delivery id; no GitHub user data is stored.

Test locally:

```bash
BODY='{"zen":"test"}'
SIG="sha256=$(printf '%s' "$BODY" | openssl dgst -sha256 -hmac "$GITHUB_WEBHOOK_SECRET" | sed 's/^.* //')"
curl -i -X POST http://localhost:3000/api/github/webhook \
  -H "Content-Type: application/json" -H "X-GitHub-Event: ping" \
  -H "X-GitHub-Delivery: 00000000-0000-0000-0000-000000000000" \
  -H "X-Hub-Signature-256: $SIG" -d "$BODY"
```

## Releases

**Don’t forget:** website changes go in `releases/web.md`, app changes in `releases/app.md`. Both appear on `/versions`. See `../VERSIONING.md`. The app build reads these files too, so keep them here.

## Scripts

`npm run dev` · `npm run build` · `npm run typecheck` · `npm test` (signature tests, Node 22.6+)

## Customize

- Android download link: set `ANDROID_APP_URL` in `src/lib/config.ts` (button switches from "coming soon").
- Logo: `src/components/Logo.tsx` and `src/app/icon.svg` (master files live in `../branding`).
