# Changelog

## Unreleased
Profile: on your own profile the top-right link button became an accounts menu (add account, coming soon, and log out), and the profile link moved next to Joined. Settings no longer shows the account card. The nav highlight glides slower, and the notification scope buttons no longer wrap.
Navigation bar: the highlight now glides between tabs like liquid on one spring, stretches while it travels and settles on arrival, and you can press and slide it across the bar (the tab changes when you let go). Shallower, cleaner glass edges so icons stay crisp, and the highlight starts moving a frame before the screen changes.
Settings, Notifications and About were redesigned: related options sit in titled cards with consistent rows, values show on the right, and destructive actions are marked. Every option works as before.
Smoother everywhere: screens glide in with a short decelerating slide, tabs switch without a long tail, lists move gently when items change, glass is cheaper to draw while scrolling, and the app asks for your screen's fastest refresh rate (90/120 Hz). Every search bar now matches the one on Home.
Auto refresh: Home, Work and an open issue or pull request now update by themselves while the app is open. Home shows a pulsing Live dot with the time of the last update, and a counter slides to its new number when it changes. Only what changes is re-checked (issues, pull requests, reviews, the open list and its comments), with no spinner and no flicker. Choose the seconds, or turn it off, in Settings → Auto refresh.
Colored file and folder icons, like VS Code: hundreds of file types (Kotlin, TypeScript, Gradle, Docker, lock files, licenses, READMEs and more) and smart folder icons (src, docs, tests, .github, assets…). Diffs show the file icon with an A / M / D badge. Pick Vivid, Tonal or Plain in Settings → Appearance.
The menu (hamburger) now appears only on your start screen. Pick it in Settings → Start screen.
New About page: what’s new, send feedback, repository access and GitHub links.
README now opens first on a repository, with Code next to it.
Long-press a repository in the list for a quick menu: pin to top, star, find in repository, notify me about runs, share, copy clone URL, open on GitHub and (for admins) repository settings. Pinned repositories stay at the top of the list.
New Statistics screen in the menu (Usage moved out of Settings): time in the app, activity heatmap, streaks, screens opened, most opened repositories, GitHub quota gauges, requests per hour and by area, cache savings. Everything is counted on the device and nothing is uploaded.
Neutral redesign with one Material blue accent for buttons, switches, selected states and links. Three distinct themes: Light, Dark (graphite) and AMOLED (true black, switch in Settings).
New black-and-white logo built from the original mark (launcher, splash, favicon, Play Store icon).
Liquid glass is now neutral, without colour fringing, and more legible over content. Hairlines, selected states and the sign-in screen were refined.
Website matches the app.

## 1.1.0-beta
Read and write. Files, branches, pull requests, issues, Actions, releases, repository settings, profile and gists.
Clearer GitHub error messages (permission problems, validation, conflicts). Cached reads are cleared after every write.
Web: sign-in requests configurable scopes (`GITHUB_OAUTH_SCOPES`).

## 1.0.0
Read-only client: browse, search, star, follow, comment, workflow notifications.
