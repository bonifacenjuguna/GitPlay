# Changelog

## Unreleased
Notifications and the website now use the real logo mark (the play shape with the branch cut-out, no square tile) and the notification icon is larger, so it no longer looks like a music app. The square tile stays only on the app icon. The website footer lost its Overview and Features links, and the phone preview no longer makes the page drag sideways on phones.
Menu (hamburger) redesigned and organized into Library, Create and Activity, with Settings and About pinned at the bottom. Library has Starred, the new Bookmarks and Recent, Gists and Organizations; Create has New repository and New gist; Activity has Notifications (with an unread badge), Downloads and Statistics. The header got a ring around your picture, "1 follower" (no more "1 followers") and a Switch pill.
Real multi-account: Switch account sits in the menu header and on your profile. Tap an account to switch instantly (tokens stay encrypted on the device), add another account, remove one, or log out of the current one and the next takes over. The sign-in screen offers "Continue as" for accounts already signed in. Bookmarks, pins and recent history are kept per account.
New Bookmarks: save repositories for later from a repository's menu or the long-press menu on the list; long-press a bookmark to remove it (with Undo). New Recent: the last 20 repositories you opened, with clear and per-row remove. Both load details as you scroll.
Home redesigned: the greeting now says what needs you ("2 reviews waiting · 1 issue assigned" or "You’re all caught up") and when it last synced, a row of shortcuts (New repo, Bookmarks, Starred, Recent, Gists), "Continue where you left off" and "Bookmarks" carousels with See all, "Recently active" repositories, and "Your code" insights with correct singular labels.
Upload: tap a New, Changed or Delete row in “What will change” to open it and see the lines in green (added) and red (removed) with line numbers, long unchanged stretches folded; the checkbox on the left still ticks the file. The commit result was redesigned: an animated badge, a summary card with New / Changed / Deleted counts, branch, size and a copyable commit id; a failed commit now has its own screen with Try again and Back to my files.
Downloads moved from Settings into the menu (hamburger) and was redesigned: totals at the top, a card per ZIP with share and delete (with confirmation).
Settings → Data & privacy is now three tiles (Recent, Searches, Cache) with their sizes and a Clear button each. The profile followers/following card is a slim bar. Recently viewed cards on Home are all the same size. The website footer is one slim row.
Upload was rebuilt. Add files, whole folders and zips in any mix. A zip is never unpacked on its own, not even when you add several: each zip has its own choice, “Upload as .zip” (default) or “Extract contents”. When extracting, a wrapper folder (like repo-main/) is removed for you, with a switch to keep it. Folders can keep or drop their own name. Before anything is committed a preview compares every file with the branch and marks it New, Changed, Identical, Skipped, Conflict or Delete; identical files are never committed and you can untick any file. Everything goes in ONE commit (not one commit per file), nothing appears until every file is uploaded, and you can cancel safely. Also: junk-file filter (.DS_Store, __MACOSX…), optional “Replace folder contents” with a confirmation, protection against unsafe zip paths and zip bombs, password-protected and damaged zip detection, duplicate-path and capital-letter clash warnings, empty-repository support, executable files stay executable, and a success summary.
Profile: on your own profile the top-right link button became an accounts menu (add account, coming soon, and log out), and the profile link moved next to Joined. Settings no longer shows the account card. The nav highlight glides slower, and the notification scope buttons no longer wrap.
Navigation bar: the highlight now glides between tabs like liquid on one spring, stretches while it travels and settles on arrival, and you can press and slide it across the bar (the tab changes when you let go). Shallower, cleaner glass edges so icons stay crisp, and the highlight starts moving a frame before the screen changes.
Settings, Notifications and About were redesigned: related options sit in titled cards with consistent rows, values show on the right, and destructive actions are marked. Every option works as before.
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
