<div align="center">

<img src="branding/readme-banner.png" alt="GitPlay" width="100%" />

# GitPlay

**Your repositories, in your pocket. Browse, edit, review and ship from Android.**

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![License](https://img.shields.io/badge/License-All%20rights%20reserved-lightgrey)

[Website](https://gitplay-mobile.vercel.app) · [What’s new](web/releases/app.md) · [Feedback](https://gitplay-mobile.vercel.app/feedback) · [Setup](#-build-it)

</div>

---

GitPlay is a native Android client for GitHub, with repository browsing and reviews for **GitLab**, **Bitbucket** and **Azure DevOps**. It is an independent app and is not affiliated with any of those services.

## ✨ What you can do

| Area | What you get |
|---|---|
| **📂 Code** | Read with syntax highlighting and rendered Markdown, edit, upload files or whole archives, and commit to any branch with a type and a tag. |
| **🕘 History** | Amend a message, squash, drop, revert, cherry-pick or reset, with a backup branch by default. Restore an older file version or see blame. |
| **🔀 Collaborate** | Open, review and merge pull requests. Manage issues, labels, assignees and reactions. |
| **⚙️ Actions** | Follow runs live, re-run or cancel, start workflows, download build artifacts and get notified. |
| **🛠️ Manage** | Collaborators, deploy keys, webhooks, variables, branch protection, topics, licenses and transfer. |
| **📱 Offline** | Create repositories on your phone, commit locally, export a zip and publish when you are ready. |
| **✏️ Studio** | A code editor with projects, search, helper keys and autosave. |
| **🗑️ Trash** | Restore deleted branches, gists, files and repositories. |

Also included: Spaces for organizations, Projects boards, releases, gists, Explore, several accounts, home screen widgets, app lock, and light, dark and pure-black themes.

## 🚀 Build it

**You need:** Android Studio (Narwhal or newer), JDK 17 and Android SDK 36.

### 1. Create a GitHub App

In GitHub, open **Settings → Developer settings → GitHub Apps → New**.

- **Callback URL** and **Setup URL:** `https://<your-domain>/api/auth/callback`
- Turn on **Device Flow** and **Redirect on update**.
- Turn off **Expire user authorization tokens**.
- Grant the permissions listed in [PERMISSIONS.md](PERMISSIONS.md), then install the app on your account or organization.

### 2. Add your app’s details

Create `local.properties` in the project root. It is never committed.

```properties
GITHUB_CLIENT_ID=Iv1.xxxxxxxxxxxxxxxx
GITHUB_APP_SLUG=your-app-slug
```

### 3. Run

Open the project in Android Studio and run the `app` configuration, or use the included Gradle wrapper (Gradle 9.9.1). On Windows PowerShell, run `.\gradlew.bat :app:installDebug`.

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

<details>
<summary><b>Run the website and sign-in backend</b></summary>

<br>

The `web/` folder is a Next.js app that hosts the website, the feedback board and the sign-in endpoints.

```bash
cd web
npm install
cp .env.example .env.local   # fill in your values
npm run dev
```

On Vercel, set **Root Directory** to `web`. Every variable is described in [web/README.md](web/README.md).

</details>

<details>
<summary><b>Sign in with GitLab, Bitbucket or Azure DevOps</b></summary>

<br>

Each service needs its own OAuth application. Follow [OAUTH.md](OAUTH.md).

</details>

## 🧱 How it fits together

```mermaid
flowchart LR
    App["Android app<br/>Kotlin · Compose"] -->|REST and GraphQL| GitHub[(GitHub)]
    App -->|REST| Others[(GitLab · Bitbucket · Azure DevOps)]
    App -->|sign in| Web["web/ on Vercel<br/>Next.js"]
    Web -->|exchanges the code| GitHub
    Web -->|exchanges the code| Others
```

```text
GitPlay/
├── app/        Android app
│   └── …/com/gitplay/app/
│       ├── data/     API clients, sign-in, storage
│       ├── local/    repositories that live on the phone
│       ├── notify/   run watching and notifications
│       └── ui/       Compose screens and view models
├── web/        website and sign-in backend
└── branding/   icons and logo
```

## 🔒 Security and privacy

- Sign-in tokens are encrypted on the device with a key held in the Android Keystore.
- Client secrets stay on the server. None ship inside the app.
- The website keeps a small account record and never stores tokens. See [PERMISSIONS.md](PERMISSIONS.md).

## 📏 Good to know

- What you can do depends on the permissions you grant and your access to each repository.
- GitHub limits code search and only indexes default branches.
- Editing history works on recent commits without merges in the way.

## 🤝 Contributing

Changed something people can notice? Add a line to [`web/releases/app.md`](web/releases/app.md) or [`web/releases/web.md`](web/releases/web.md). The app’s version comes from those notes ([VERSIONING.md](VERSIONING.md)). Commit style is in [COMMITS.md](COMMITS.md).

## 📄 License

Copyright © 2026 Boniface Njuguna. All rights reserved. See [LICENSE](LICENSE).

---

<div align="center">

Made by **Boniface Njuguna** · [njugunaboniface211@gmail.com](mailto:njugunaboniface211@gmail.com)

</div>
