# Browser sign-in for GitLab, Bitbucket and Azure DevOps

The app opens `/api/oauth/{provider}/start` with a one-time key. The website exchanges the code using the client secret, encrypts the tokens with that key and returns them through `gitplay://oauth`. Expired tokens are renewed through `/api/oauth/{provider}/refresh`. The website stores and logs no tokens.

Callback URLs below use the production site, `https://gitplay-mobile.vercel.app`. It must equal `NEXT_PUBLIC_SITE_URL`, and the app's `WEB_BASE_URL`.

## GitLab
1. Go to https://gitlab.com/-/user_settings/applications and add an application.
2. Redirect URI: `https://gitplay-mobile.vercel.app/api/oauth/gitlab/callback`
3. Keep **Confidential** ticked. Scopes: `api`, `read_user`.
4. Set `GITLAB_CLIENT_ID` (Application ID) and `GITLAB_CLIENT_SECRET`.

This application is registered on gitlab.com, so browser sign-in only works there. A self-hosted GitLab server signs in with a personal access token (see [PERMISSIONS.md](PERMISSIONS.md)).

## Bitbucket
1. In your workspace: Settings, OAuth consumers, Add consumer.
2. Callback URL: `https://gitplay-mobile.vercel.app/api/oauth/bitbucket/callback`
3. Leave "This is a private consumer" ticked.
4. Permissions: Account read, Workspace membership read, Projects read, Repositories read and write, Pull requests read and write, Pipelines read and write.
   Accounts connected before a permission change must be removed and connected again.
5. Set `BITBUCKET_CLIENT_ID` (Key) and `BITBUCKET_CLIENT_SECRET` (Secret).

## Azure DevOps (Microsoft Entra ID)
1. https://entra.microsoft.com, App registrations, New registration.
2. Accounts: any organizational directory.
3. Redirect URI (Web): `https://gitplay-mobile.vercel.app/api/oauth/azure/callback`
4. API permissions: Azure DevOps, delegated: `vso.code_write`, `vso.work_write`, `vso.profile`.
5. Certificates & secrets: create a client secret. It expires, so note the date.
6. Set `MICROSOFT_CLIENT_ID` and `MICROSOFT_CLIENT_SECRET`.

Personal Microsoft accounts may not work this way; use an access token for those. Some companies require an administrator to approve the app.

## On Vercel
Add the variables under Settings, Environment Variables, then redeploy. No new variables are needed in the Android app.
