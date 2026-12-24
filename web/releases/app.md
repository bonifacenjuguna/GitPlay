<!--
  APP RELEASE NOTES: the only place to write them. UPDATE THIS with every change users can notice.
  Android app changes only; website changes go in web.md.
  Heading: ## vMAJOR.MINOR.PATCH[-alpha.N|-beta.N|-rc.N] — YYYY-MM-DD   (newest first; the date is required)
  One "- Title: what changed" line per note. See VERSIONING.md.
-->

## v3.1.0-alpha.3 — 2026-12-24
- Archives: browse inside ZIP, JAR, APK, AAR, 7z, TAR, RAR and more, search them and open the files inside, with a password when needed
- Documents and media: read the text of Word, Excel, PowerPoint, OpenDocument and EPUB files, view PDFs, play audio and video, preview fonts
- Programs and data: see inside class, DEX, compiled Android XML, native and Windows binaries and SQLite databases
- Any other file: readable strings and a hex view instead of “Can’t preview”, and Open with another app
- Refresh: reload a repository where you are, a file, releases or gists; it replaces Copy link, which Share link already offers

## v3.1.0-alpha.2 — 2026-12-24
- Revert: undo a merged pull request by opening a new one that reverses it
- Pull request branches: restore a deleted branch, or delete one that is finished with, from a closed pull request
- Contribute: fork a repository you can’t write to, start a branch and work there
- Pull requests from forks: send changes from your fork to the original repository, with a GitHub page as a fallback
- Delete a run: remove a finished workflow run, with its logs and artifacts, from its menu
- Clean up Actions: delete all failed, cancelled or skipped runs of a repository in one go, with progress and a Stop button

## v3.1.0-alpha.1 — 2026-12-23
- Manage a repository: invite and remove collaborators, set permission levels, cancel invitations, add public deploy keys, edit topics, webhooks, Actions variables and branch protection, and transfer ownership
- Invitations: accept or decline repositories others invite you to
- Studio projects: a solid, readable full page with search inside files, sorting, type filters, import from the phone, share, duplicate and zip export
- Sharing: send repository files and phone files to other apps
- Search: paste a GitHub address in any search box to go straight there
- Actions: running workflows show on the repository page and update live, and Re-run turns to queued at once
- Sign-in: the back arrow works when adding another account
- Repositories: refreshing takes you to the top
- Editor: the Files panel has a close button
- New outline icons for Local repositories and Trash
- Trash: deleted branches, gists, repository files, phone files and local repositories can be restored, with a choice to rename or overwrite when something is in the way; repositories can be moved to the trash (renamed and archived) instead of deleted; items are kept for ever unless you pick 7, 30 or 90 days
- Local repositories: create and commit on the phone, import files, images or whole folders, export a zip, and publish or push to GitHub only when you want, without overwriting newer work
- Edit history: from a commit, change its message, squash, drop, reset, revert, cherry-pick, merge, branch or tag it, with a backup branch by default
- Studio projects: turn a project into a repository
- Commits: one-tap types (feat, fix, docs and more) and an optional Git tag
- Actions: see and download the artifacts a run built (APKs included), also from a repository's menu
- License: “Custom…” is one of the choices, also when creating a repository, with its own page to type or upload it
- Pull requests show as merged the moment you merge them
- Files: the Downloads and Studio tabs are no longer squeezed, which left a large empty gap at the top
- Files: replace, rename or move, duplicate and copy the path from a file’s menu
- File history: restore an older version in one tap
- Blame: see who last changed each line and when
- Follow back: profiles and your followers list offer it for people you don't follow yet
- Fewer rate limits: saved answers are no longer thrown away after every change, Home counters are asked less often, and the app waits when GitHub says to
- Editor: the view follows the cursor, new keys move up, down and to line ends and add empty lines, autosave is on by default for phone files, and code font size is in Editor settings
- Markdown files open rendered in the phone-file editor too, and long lines wrap by default
- Delete confirmation: the button turns deep red once the words match
- Edit profile: the Save button at the top works again

## v3.0.0-alpha.26 — 2026-12-16
- Privacy: About now says that signing in with GitHub keeps an account record on GitPlay's website (ID, username, email and sign-in dates, never your token) and that Data deletion removes it at once

## v3.0.0-alpha.25 — 2026-12-16
- Shorter menu: removed the items that are available elsewhere (Notifications is the bell on Home, Assigned to me and Review requests are in the Work tab, Organizations is in Switch space, New branch and Upload files are in a repository's menu, Feedback is in About) and Recent
- Platform logo: the menu header of a GitLab, Bitbucket or Azure DevOps account shows the platform's logo next to the handle instead of its name
- Icons: Files uses an outline folder, and All accounts has its own icon instead of the Organizations one

## v3.0.0-alpha.24 — 2026-12-16
- Re-run: run a pinned pipeline again from the Re-run button on a failed pipeline notification or from Re-run latest in its ⋯ menu; GitLab retries the same pipeline, Azure DevOps queues the same build again, and Bitbucket starts a new pipeline on the branch

## v3.0.0-alpha.23 — 2026-12-16
- Review request alerts: a notification when someone newly asks you to review a pull or merge request on GitLab, Bitbucket or Azure DevOps; the first check only learns what is already waiting, and the Review alerts chip on All accounts switches them off
- Widget rows open the thing itself: a row in Failing pipelines opens that run's page
- Pipeline watch options: notify only on failures, mute a pin for an hour or a day, or watch a different branch than the default, from the ⋯ menu of each pinned repository
- All accounts: filter by GH, GL, BB or AZ, and the menu item shows how many review requests are waiting

## v3.0.0-alpha.22 — 2026-12-16
- All accounts: one screen, in the Home menu and in the menu of GitLab, Bitbucket and Azure DevOps, that combines what needs your review and what is assigned to you from GitHub and every connected account
- Provider mark: every row carries a small GH, GL, BB or AZ mark in its platform's color, so you can tell where it came from
- Unreachable accounts: if one platform can't be reached, its name is shown above the list instead of its items quietly disappearing; pull down to try again

## v3.0.0-alpha.21 — 2026-12-16
- Pipeline watch: a Pipelines pill in the Work tab and menu lists the repositories you pinned, each with its newest result in green or red; pin one with Watch pipelines in its menu, up to 12 across your GitLab, Bitbucket and Azure DevOps accounts
- Pipeline notifications: you are told when a pinned pipeline passes or fails, and the Notifications settings (what to notify about, quiet hours) apply; checks run about every minute while a run is going and every 15 minutes otherwise
- Failing pipelines widget: a home screen widget that shows the pinned pipelines that are red right now
- Pending reviews widget: a home screen widget with the review requests waiting for you on GitHub, GitLab, Bitbucket and Azure DevOps, one tap to open each
- Review requests on GitLab: merge requests where you were asked to review are now found too

## v3.0.0-alpha.20 — 2026-12-15
- Inline comments: tap any line in a merge or pull request’s changes on GitLab, Bitbucket or Azure DevOps to comment on exactly that line, added or removed, and see each thread right under the line it belongs to
- Threads: reply to a review thread, resolve it and reopen it; resolved threads fold down to one line, and the changes button shows how many are still open
- Checks: a new Checks button on every merge and pull request shows its pipeline jobs on GitLab, statuses on Bitbucket, and build policies and statuses on Azure DevOps, with the overall result first
- Swipe a request: in your lists of merge and pull requests, swipe right to approve without opening it, or left to open it in the browser
- Azure DevOps changes: each file now has its own header, so files and comments line up the same way as on the other platforms

## v3.0.0-alpha.19 — 2026-12-15
- Releases and tags: a new tab on every GitLab, Bitbucket and Azure DevOps repository; GitLab shows releases in the same card as GitHub, with a Tags switch, and Bitbucket and Azure DevOps list their tags
- New and delete tag: tap + to tag the latest commit of the branch in the pill, with an optional message that makes it an annotated tag, and delete a tag from its menu after a confirmation
- Release from a tag: on GitLab, turn a tag into a release with a title and notes
- Compare branches: pick two branches from the repository menu to see the commits and every file change, swap them, and open a merge or pull request for them in one tap
- Search: one search pill on every repository, from the new search button or the menu, with Code, Issues (or Work items) and Merge or Pull requests; code search now works on Bitbucket (main branch) and Azure DevOps (needs the Code Search extension)

## v3.0.0-alpha.18 — 2026-12-15
- New file: create a file from the repository menu on GitLab, Bitbucket and Azure DevOps, with folders made by typing a / in the name, and commit it in one step
- Upload files: pick one or many files from your phone into the folder you are viewing, add a commit message, and see how many replaced existing files; files over 25 MB are refused
- Download: save any file, including images and other non-text files, to your phone from the file’s menu
- Rename or move: change a file’s name or folder from its menu, and the app checks the new path is free first
- Delete file: remove a file in its own commit after a confirmation
- Copy path: copy a file’s path from its menu
- File list: it reloads by itself after you create, upload, move, delete or edit a file

## v3.0.0-alpha.17 — 2026-12-15
- Self-hosted GitLab: connect your company’s own GitLab server from Other ways to sign in, with its address and a token; the server name shows beside the account, and links and clone addresses use it
- GitLab labels and assignees: see them on issues and merge requests, and add or remove them from the new Labels & Assignees button
- Azure DevOps tags and people: work items show their tags and assignee, pull requests show their labels and reviewers, and all of them can be changed
- Bitbucket reviewers: see who was asked to review a pull request and change the list
- Comment box: a row of Markdown keys (bold, italic, code, link, lists, quote and task) shows above the comment box on GitLab, Bitbucket and Azure DevOps while you type, except on Azure DevOps work items

## v3.0.0-alpha.16 — 2026-12-15
- Azure DevOps pipelines: open a run to see its tasks, read a task's log in the code viewer, and retry a finished run
- Azure DevOps commits: tap a commit to see exactly what it changed
- Azure DevOps completing: choose to squash commits and delete the source branch when you complete a pull request
- Azure DevOps pull requests: the number of approvals shows beside the status
- Azure DevOps work items: assign a work item to yourself
- Azure DevOps pipelines: successful runs now show green instead of grey
- Repository menu: copy the link or share it on Azure DevOps too
- Offline: GitLab, Bitbucket and Azure DevOps show the same red "You’re offline" bar as GitHub, say so plainly when a request fails, and reload by themselves when the connection returns

## v3.0.0-alpha.15 — 2026-12-15
- Top bar: the account switch is gone from Home, Repos, Work, Explore and People, because the side menu already switches accounts; Repos, Work, Explore and People show their own name and Home shows none
- GitLab code search: search a project's code from the repository menu and open any match in the code viewer
- GitLab to-do: mark every to-do done at once
- GitLab assigning: assign an open issue or merge request to yourself
- GitLab pipelines: open a pipeline to see its jobs, read a job's log in the code viewer, and retry, run or cancel a job
- GitLab merge requests: view changes in the GitHub diff colours, approve or unapprove, see the approval count, and add to your to-do list
- GitLab merging: choose to squash commits and delete the source branch when you merge
- GitLab commits: tap a commit to see exactly what it changed
- GitLab create and clean up: open a new merge request from the plus button, and delete a branch from the repository menu
- Bitbucket pipelines: open a pipeline to see its steps and read a step's log in the code viewer
- Bitbucket commits: tap a commit to see exactly what it changed
- Bitbucket merging: choose to squash commits and close the source branch when you merge
- Bitbucket pull requests: the number of approvals shows beside the status
- Repository menu: copy the clone URL or share the link on GitLab and Bitbucket

## v3.0.0-alpha.14 — 2026-12-15
- Add another account: works again from GitLab, Bitbucket and Azure DevOps, and opens the sign-in screen
- Bottom bar: the Accounts tab is replaced by Starred (GitLab) or Projects (Bitbucket and Azure DevOps); accounts open from the top of the side menu
- Side menu: the second Accounts row is replaced by Open on GitLab, Bitbucket or Azure DevOps
- Repositories: Starred and Groups moved from the pill strip to their own tab

## v3.0.0-alpha.13 — 2026-12-15
- Accounts: GitLab, Bitbucket and Azure DevOps now open the same Accounts window as GitHub instead of a separate page
- Account rows: your real profile picture with the platform's small logo beneath it, and the platform name no longer repeated in the text
- Account menu: the three dots work on every account, with switch, copy username, open on its platform and log out
- Sign-in: the "Continue as" card is gone, and a Back arrow at the top left returns to your previous account when you are adding another one

## v3.0.0-alpha.12 — 2026-12-15
- Azure DevOps menu: a side menu with Repositories, Projects, My work items, My pull requests and To review, like Bitbucket and GitLab
- Azure DevOps pull requests: create, view changes, approve, request changes, complete, abandon and reopen
- Azure DevOps work items: create with a type, change state and comment
- Azure DevOps tools: create branches, edit files and commit, and run or stop pipelines
- Reconnect Azure DevOps: use a token with Code, Work Items and Build write access to use the new actions

## v3.0.0-alpha.11 — 2026-12-15
- GitLab, Bitbucket and Azure DevOps look like GitHub: the same glass side menu, floating bottom bar, title bars, search pill, pill tabs, ruled rows and status pills
- Work tab: GitLab and Bitbucket keep issues, merge or pull requests, to-do and reviews in one place with a pill strip
- Settings: the same theme, file icon and code settings as GitHub, opened from the side menu or Accounts
- Files and changes: files open in the GitHub code viewer, and pull request changes use the GitHub diff colours
- Accounts: a matching title bar, a tick for the account in use, and a Settings row

## v3.0.0-alpha.10 — 2026-12-15
- Bitbucket menu: a side menu with Repositories, Projects, My pull requests and To review
- Bitbucket pull requests: create, view changes, approve, request changes, merge and decline
- Bitbucket tools: create and delete branches, edit files and commit, and run or stop pipelines
- Reconnect Bitbucket: remove and add the account again to grant the new write permissions
- Safer actions: merging asks first, and large or changed files are not overwritten

## v3.0.0-alpha.9 — 2026-12-15
- GitLab menu: a side menu with Projects, Starred, Groups, To-Do, My issues and My merge requests
- GitLab actions: star projects, create branches and issues, close, reopen and merge, edit files and commit, and retry or cancel pipelines

## v3.0.0-alpha.8 — 2026-12-15
- Navigation: GitLab, Bitbucket and Azure DevOps accounts have a bottom bar for Repositories and Accounts
- Wording: About and welcome screens now cover all four platforms

## v3.0.0-alpha.7 — 2026-12-15
- Browser sign-in: GitLab, Bitbucket and Azure DevOps now sign in through their own pages, and stay signed in
- Other ways to sign in: GitHub codes and access tokens moved into one place

## v3.0.0-alpha.6 — 2026-12-15
- Azure DevOps: browse your organization's repositories, files, branches and commits, and read and comment on pull requests and work items

## v3.0.0-alpha.5 — 2026-12-15
- Bitbucket repositories: browse repositories, files, branches and commits, and read and comment on pull requests
- Accounts page: a cleaner list with a platform mark on each account, and one row for adding more

## v3.0.0-alpha.4 — 2026-12-15
- Platform logos: GitLab, Bitbucket and Azure DevOps show their own logos on the sign-in screen and in account lists
- GitLab repositories: search your projects, browse files and branches, read READMEs and commit history, and read and comment on issues and merge requests

## v3.0.0-alpha.3 — 2026-12-15
- Sign-in screen: GitHub, GitLab, Bitbucket and Azure DevOps each have their own button, with a slimmer logo and feature card. It scrolls on short screens instead of cutting anything off

## v3.0.0-alpha.2 — 2026-12-15
- Crash on open: fixed GitPlay closing right after the logo on a fresh install or when signed out

## v3.0.0-alpha.1 — 2026-12-15
- More platforms: connect GitLab, Bitbucket and Azure DevOps accounts with an access token, as many as you like. Repository screens for them come next
- Account switching: move between GitHub and other accounts from the sign-in screen and the account menu

## v2.0.0-alpha.7 — 2026-12-14
- Block on GitHub: Block user now blocks the person on your GitHub account too (not just hidden on this device), and people you blocked on github.com are hidden here. It uses the "user" permission, which sign-in now always asks for. If your sign-in lacks it you are told, and Approve opens GitHub; the block still works on this device meanwhile

## v2.0.0-alpha.6 — 2026-12-14
- Files: the menu's Downloads is now Files, with Downloads and Studio as two spaces. Studio holds what you write and edit there and opens straight back in the editor, and Studio has a Files button to jump to it
- Uploads get the download treatment: a progress notification with percentage, size, speed and time left (with Cancel and Try again), and an up arrow on Home beside the down arrow while files upload. Uploads and downloads sit together at the top of Files
- Release and files together: a new release with files is held as a draft and published only after the last file finishes uploading. If a file fails the release stays a draft and publishes once you retry it. Files added to an already published release upload at once
- Flat upload list: upload rows under a release and in Files are plain rows with a thin progress line, with no boxes
- Markdown tables: no outer box or grid, one rule under the titles and a hairline between rows. Tables of up to three columns wrap to fit the screen, wider ones scroll sideways
- Collapsing sections: details and summary blocks in markdown files now open and close, including nested ones

## v2.0.0-alpha.5 — 2026-12-14
- Organization spaces: tap an organization to work inside it. Home, Repositories, Work, Search and a new People tab all show that organization, with its own colour. A pill at the top switches between You and your organizations in one tap, and holding it swaps back to where you just were
- Organization Pulse: a one-screen home for each organization with your reviews, issues and pull requests there, its open totals, and any repository whose latest build failed on the default branch
- Organization menu: each organization's three dots now offer Manage people and teams, Open profile, Open on GitHub, Copy link, Share, Pin and Leave organization, and tapping the row enters its space
- Scoped actions: new repository starts in the organization you are viewing, Projects opens filtered to it, and issue, pull request and branch pickers list only its repositories
- Your own space is unchanged

## v2.0.0-alpha.4 — 2026-12-14
- Approve that can't be skipped: GitPlay now checks that GitHub's earlier consent was really cleared before opening GitHub. If it wasn't (an older server, a different GitHub app, or no connection), it opens GitHub's own page for GitPlay with a note to press Revoke and sign in again, instead of silently coming straight back with nothing granted

## v2.0.0-alpha.3 — 2026-12-14
- Approve now shows GitHub's permission page: GitHub skips that page for anyone who has already signed in to GitPlay, so tapping Approve on the Manage screen, on Repositories or on Organizations just came straight back with nothing granted. Approve now clears GitPlay's earlier consent first, so GitHub asks again with the full list of permissions. You are signed out until you finish on GitHub's page, then signed back in
- Right account every time: Approve opens GitHub with the account you are using already chosen, so a second account such as a bot can no longer take the approval

## v2.0.0-alpha.2 — 2026-12-14
- Organization management: open any organization from Organizations (row menu, Manage) or from its profile (the people button) to run it from one screen with Members, Teams, Invites, Access and Settings tabs. Owners can invite by username or email, make someone an owner or a member, and remove people, one at a time or several at once by holding a row. Members see the same lists and can leave or choose whether their membership is public
- Teams: create a team (see the GitHub address it will get before you save), open it to see who is on it, add people by username, remove them, or delete the team
- Invitations and access: see pending invitations with the role, date and sender and cancel them, remove outside collaborators from every repository, and block or unblock people for the whole organization
- Organization rules and profile: edit the name, description, company, website, location, public email and X username, choose what every member can do on every repository by default, and decide whether members can create repositories. Two-factor, audit log, People and apps link straight to the right GitHub page
- One extra permission: managing an organization needs GitHub's organization administration permission. Sign-ins made before this update show an Approve banner on the Manage screen and on Repositories, and GitHub's own message is shown if it still refuses something

## v2.0.0-alpha.1 — 2026-12-14
- Multi-provider checkpoint: the plan for GitPlay to support GitHub, GitLab, Bitbucket and Azure DevOps with several accounts, including several from the same provider, is now written down in the roadmap. Nothing changes in the app yet and every GitHub feature stays as it is; this release marks where the multi-provider work begins

## v1.2.0-beta.3 — 2026-12-13
- Studio, rebuilt: it opens on a “Continue where you left off” card with a peek at your last file and a note when an unsaved draft is waiting. Group files into projects (start empty or from a web page, Python or notes starter), pin the files you keep coming back to, and create a file straight from your clipboard. Search, filter by Code, Web, Notes, Data or Scripts, and sort your files, and each one has a menu to duplicate, rename, add to a project, open elsewhere or delete. An overview shows how many files you have and what they are written in
- Steadier when things go wrong: a dropped connection or a brief GitHub outage is retried automatically for reads, rate-limit messages now say how long to wait, connection and secure-connection problems get plain explanations, a slow answer can no longer sign out the account you just switched to, and a broken lock-screen key or a bad link no longer crashes the app. If GitPlay ever does close unexpectedly, the next launch offers to share the details (never your sign-in), and if it keeps crashing on start it clears its own saved data (never your accounts or app lock) and tells you. Your sign-in is now sent only to GitHub's own addresses, so a README image from another site can neither receive it nor sign you out
- Fresh commits, releases and repositories: lists no longer show data from days ago. GitHub's answers are now checked for changes every time they open (unchanged lists still cost no rate limit), and the old saved copies are cleared once on update
- Public repositories: a profile's repositories are ordered by latest push, so a repository you just pushed to is listed first instead of sinking below older ones
- Self-cleaning cache: saved GitHub data is emptied every 3 days and whenever it grows past 16 MB, and can never exceed 24 MB

## v1.2.0-beta.2 — 2026-12-13
- Typing help in the editors: a new line keeps the indent (and goes one deeper after { [ ( or a Python or YAML colon), brackets and quotes pair up and typing the closer steps over it, and Backspace removes an empty pair
- Symbol row: Tab, Shift-Tab, arrows and brackets sit right above the keyboard while you edit, so you don't hunt through symbol pages
- Find and replace: search with match case and whole word, see every match highlighted, step through them, and replace one or all, in both the text editor and the repository editor
- Go to line and editor settings: jump to a line from the menu; choose tab width, tabs or spaces, auto-indent, bracket pairing and the current-line highlight
- Erase everything now also removes unsaved editor drafts
- Full-screen changes: open any file of a commit or pull request on its own page, with previous and next buttons, a list of every changed file and the diff at your code font size
- Review before you commit: the repository editor's commit sheet shows how many lines you added and removed and lets you read the exact changes first
- File viewer: a status bar with the line, language, line count and size, plus an Edit button right in the top bar
- Markdown preview in the text editor: preview .md files from the menu while you work
- Templates open the keyboard with the file name selected; Home has search on top and two smaller shortcut pills.
- Studio is redesigned as a workbench, Home adapts to landscape and small screens, and feedback is a labelled pill on the right.
- Home shows Your code and never scrolls, the side menu sits flush and fits every screen, and theme changes now swipe across.
- New Home: your reviews, issues and pull requests drawn as a branch, search and shortcuts within thumb reach, and a calmer flat background in every theme.
- In-app editor, first part: tap a text file in Downloads (notes, code, JSON, Markdown, config, logs, and any file that turns out to be plain text) and it opens in a full-screen editor inside GitPlay instead of another app. It colours the code, shows line numbers that stay true when long lines wrap, and follows your wrap, line-number and font-size settings from Settings. Save writes back to the same file in Downloads/GitPlay and keeps its line endings (LF or CRLF) and byte order mark exactly as they were, so a file you save is not silently rewritten. Undo and Redo are built in (fast typing is one step, a new line starts a new one), and a dot beside the file name shows unsaved changes. Leaving with unsaved changes asks Save, Discard or Cancel, and if a save fails (storage full, or a file from an earlier install that Android won't let GitPlay change) your text stays on screen with a Save a copy button. A strip under the text shows line and column, language, encoding and line endings. The ⋮ menu has Save, Wrap long lines, Line numbers, Open with other apps, Share, File info and Close.
- Safe by design: files that aren't UTF-8 text (Latin-1, UTF-16, anything with binary data) are never opened for editing, because guessing could damage them; they offer Open with other apps instead. Files over 2 MB open with colours off, and files over 10 MB open in other apps. No new permission is needed.
- Repository editor, rebuilt on the same editor: creating or editing a file in a repository (New file, Edit file, upload edits) now uses the full-height editor with colours, line numbers, undo and redo, wrap and font size from Settings, and the line, column and language strip. The commit message, branch and pull request options moved into a Commit sheet, so the text gets the whole screen. Unsaved work is kept as a private draft and offered back with Restore or Discard draft after a crash; it is deleted once the commit goes through. Files with Windows line endings (CRLF) keep them when you commit, so unchanged lines never show up as changed.
- Studio: a new Studio tab in Work, next to Issues and Pull requests, is the editor's home. It has a New file button, quick starts (note, Markdown, web page, JSON, script, Python, config) that ask for a name and open the editor, and your recent text files so you can pick up where you left off. Studio is also in the side menu under Library.
- New file everywhere: the side menu's Create group has New file, the app icon's long-press menu has a New file shortcut, and the Quick actions widget has a New file button (it now has five buttons).
- Open in Studio: a repository file's ⋮ menu has Open in Studio, which copies the file into Downloads/GitPlay (never over a file with the same name) and opens it in the editor. Edit file still commits to GitHub as before.
- Editor files: the Files button (top right of the editor) opens a side panel with New file, a search box and your text files from Downloads/GitPlay, most recently edited first, with the open one highlighted. Tapping another file switches to it (asking first if you have unsaved changes). New file asks for a name with the extension, checks it as you type (empty, slashes, only dots, or a name that already exists, which Android would otherwise quietly turn into "name (1)") and starts HTML, Markdown, JSON, XML, shell, Python and YAML files with a small starter. ⋮ also has Rename (the unsaved text stays, and the name's extension is not selected so typing replaces just the name), Save a copy and New file.
- Never lose typing: a moment after you pause, your unsaved text is copied to a private draft in the app. If the app is closed, crashes or the phone restarts, reopening the file offers Restore or Discard draft. The draft is deleted when you save or choose Discard, and it never leaves the app.
- Changed elsewhere: if another app edited the file after you opened it, Save asks Reload, Save a copy or Overwrite instead of silently replacing that change.
- Downloads: every file's ⋮ menu has Open with other apps, which keeps the old behaviour. Download settings has Open text files in GitPlay editor (on by default); turn it off and every file opens in another app as before. Apps, ZIPs, images and other binary files always open in another app.

## v1.2.0-beta.1 — 2026-12-13
- Downloads shows what is new: the Downloads item in the menu has a number for files saved since you last opened it, and it clears when you open Downloads. Files from before this version don't count. A download that can't reach GitHub now says to check your internet connection instead of showing a technical error.
- Inside a folder, the ⋮ menu no longer repeats Bookmark and Download ZIP. They are about the whole repository and stay on the repository's own menu.
- Download a single file: inside a file, the ⋮ menu has Download file. It saves the file under its own name to Downloads/GitPlay (private repositories and binary files included) with the same progress notification, Cancel button and Downloads screen entry as ZIPs and release files.
- Rename folders: inside a folder, the ⋮ menu has Rename folder. Change the path to rename or move it; every file moves in one commit without being downloaded again, and you can send it to a new branch instead. It stops with a clear message if the name is taken, the path is invalid or the folder is too large (over 3,000 files).
- Shortcuts and widgets: long-press the GitPlay icon for Notifications, Assigned to me and New issue, plus your bookmarked (then recent) repositories. A repository's ⋮ menu has Add to home screen to pin it. Three home-screen widgets: Work summary (assigned issues, pull requests to review and unread workflow results; tap a number to open that list, refreshed every 30 minutes and whenever the app loads them), Bookmarks (your four newest, works offline) and Quick actions (Notifications, Assigned, Reviews and New issue in one row). Widgets use your wallpaper colours on Android 12+. While the app lock is on, or you are signed out, widgets show no account data and the launcher shows no repository names.
- About and menu: reordered About by importance, one outlined icon style in the side menu, and clearer section titles.
- Repository page: a shorter header, a pinned pill strip with sections in order of use, a one-row contributor list, and a clean file view inside folders.
- Sign-in: links to the Terms of Use and Privacy Policy, and no decorative GitHub logo on the welcome and sign-in screens.
- Legal and safety: Terms acceptance before posting feedback, a Block user option that hides their comments, legal links and open-source notices in About.
- Release dates: What's new in About now shows when each release came out.
- New Statistics icon: a rising chart line.
- Statistics rebuilt: four tabs (Overview, Activity, Repos, API) with Today, 7, 30, 90 days and All, compared with the period before once there is enough history (now kept for 400 days). Tap a day on the activity map for its details, read Insights (busiest day, peak hour, what you open most), and see a forecast when your GitHub quota may run out. Repos lists everything you opened, with search, sort and hold to select (Bookmark, Share, Remove with Undo). Settings can show or hide cards, pause counting, export CSV and reset; a button shares a short summary. Peak hour and per-range repository rankings count from this version.
- Gists, Organizations and project boards got real controls. Gists: hold one to select, then Pin, Share links or Delete (always asks first). Each row has a ⋮ menu, and there is search, sort (remembered), All / Pinned / Public / Secret filters, pull to refresh and settings to hide file names or load every gist. Organizations: hold to select, then Pin or Share links; search, sort, a ⋮ on each row, and settings with links to manage access on GitHub. Inside a project: hold a card to select, then Move to any column (with Undo), Share links or Remove from project (asks first). Board settings remember Board or List, order the cards, hide empty columns and hide closed or merged ones.
- Downloads, Projects and Starred got real controls, and nothing is removed by accident. Downloads: hold a file to select it, then Share, Remove from list (the files stay on your phone, with Undo) or Delete files (asks first). Each row has a ⋮ with Open, Share, Select, Remove from list and Delete file, files you deleted in a file manager show as "File missing" until you clear them, and a storage card shows the total and the split between apps, archives and other files. Sort (newest, oldest, largest, smallest, name; remembered), a filter by kind, search, and a settings sheet with "Ask before deleting a file", delete files older than 7, 30 or 90 days, remove missing entries, clear the list, delete everything and open the Downloads folder. Projects: hold a board to select, then Pin, Close or Reopen (with Undo), Share the links or Delete (asks first, and says that closing keeps it). Sort (recently updated, name, most items, newest; remembered), Pinned and Private filters beside Open / Closed / All, a line under the title with open and closed counts, and settings to group by owner or show one flat list. Starred: hold a repository to select, then Bookmark, Share or Unstar (with Undo; five or more asks first). Sort, filters for Private, Forks and Archived plus your most-used languages, and settings with Load every starred repository, Share links and Unstar archived repositories.
- Notifications, Bookmarks and Recent got real controls, and holding a row no longer deletes it. Notifications: every item can be read or unread on its own (opening one marks just that one), an Unread filter chip sits before the types, rows are grouped under Today, Yesterday, This week and Earlier, and the top bar has Mark all as read plus a ⋮ menu with Unread only, Clear read, Clear all and Bring back cleared. Clearing only hides things in GitPlay, an item that gets a new update shows up again, and every bulk action has Undo. Settings → Notifications gained an Inbox group (mark as read when opened, mark all as read when leaving, group by day, mark everything read, bring back cleared). Bookmarks and Recent: hold a repository to start selecting, tap more to add them, then Pin (Bookmarks) or Bookmark (Recent), Share the links, or Remove, all with Undo. The top bar has Sort (newest, name, owner, most stars, recently active; remembered), ⋮ has Select and Settings, a chip row filters by Pinned, Private, Public, Forks or Archived, and pinned repositories show a pin. Recent's settings can pause history. New icons for select all, done all, sort, clear all and unread.
- Every screen size: side navigation on tablets and in landscape, centred pages on wide screens, and nothing hidden under a fold or hinge.
- Material You: wallpaper colors are now on by default (Android 12+).
- Developer: About shows who makes GitPlay, and emails now go straight to them.
- Report and safety: every repository (⋮ menu), issue, pull request and comment, gist and other person's profile now has a Report entry that opens a sheet: Report on GitHub opens GitHub's own report form with the link (and author) already filled in, and Also tell the GitPlay developer sends a short note with just that link. About gained a Report & safety section (Report content, Report a problem) and an Unofficial GitHub app notice under the header saying GitPlay isn't made, endorsed or sponsored by GitHub, Inc. or Microsoft. Menu: New gist is gone from Create because Gists, a few rows up, already has a + that creates one.
- App lock, haptics switch and granular reset: Settings → Security turns on an app lock that asks for your fingerprint, face or phone screen lock (PIN, pattern or password as backup) when you open GitPlay. Choose Immediately, 30 seconds, 1 minute or 5 minutes before it locks again, and hide the preview in the recent-apps switcher (Android 13+ hides only the preview; older versions also block screenshots while the lock is on). Turning the lock on or off, and erasing everything, asks you to confirm first, and if your phone's screen lock is ever removed the app lock turns itself off so you can't be locked out. Settings → General has a new Haptic feedback switch that silences every vibration in the app at once. Settings → Reset replaces all-or-nothing with one reset per area: Appearance, Code & reading, General, Notifications, Security, Bookmarks & history and Statistics, each with a confirmation that says exactly what it touches; Danger zone adds Reset all settings (stays signed in) and Erase everything & sign out (a fresh install, restarts the app). Downloaded files are never deleted.
- Code looks like an editor everywhere: one opaque editor surface instead of the translucent theme surface, with three palettes (Night, true-black for AMOLED, Day) whose colours all meet WCAG AA contrast. Syntax colouring is far richer (functions, properties, types, constants, annotations, JSON and YAML keys, HTML tags and attributes, shell variables, SQL, Markdown, CSS) and the font is now JetBrains Mono. The file viewer got a status strip (language, lines, size), pinned line numbers that stay put while long lines scroll, and a marker bar on the linked line. Diffs show real old and new line numbers, pinned, with syntax colour inside changed lines. README code blocks, gists, search results, the upload diff preview and the settings preview use the same look, with a title bar, a Copy button that confirms with a checkmark, and Show more for long snippets. The file and gist editors have line numbers and live syntax colouring.
- Downloads: every download (repository ZIPs and now release files) shows a progress notification with the percentage, size and a Cancel button, and a small animated arrow appears next to the bell on Home while anything is downloading; tap it to open Downloads, where running downloads show a progress bar. Tapping a file under a release now saves it to Downloads/GitPlay inside the app (private repositories included) instead of opening GitHub, so it also appears in your phone's Downloads app.
- Sign-in: after you add or switch accounts, Add another account no longer starts "signing in" by itself. The sign-in screen waits until you tap it.
- Permissions: when GitHub refuses something, GitPlay now says which it is: the repository isn't shared with GitPlay, a permission is missing (named, with what it has now), or both, and what to do about it. The access banner and the empty Home list say the same, and list missing permissions per account.
- New project: the + on the Projects screen (and the empty state) opens a sheet to create a project. Pick the owner (you or one of your organizations), give it a title and an optional short description, and choose Public or private. It opens on its new board as soon as GitHub creates it.
- Projects permission screen redesigned: one card says what is wrong and offers Sign in again, a card shows this sign-in's permissions with the missing \"project\" marked, and GitHub's own message is folded away until you tap Show. Sign in again drops only the current sign-in so the new token replaces it. The code (device-flow) sign-in now always asks for \"project\", even if GITHUB_SCOPES is a shorter list.
- Feedback: a new Feedback entry in the menu, right after Settings (and the About card's button) opens a form. Pick what it is (Bug, Crash, Error, Idea, Design, Speed, Praise or Other), give it a title and details, and for technical reports add steps, how much it blocks you and where in the app it happened. Posts appear on the website's public Feedback page with a coloured category tag, where anyone can like them. Choose Post anonymously to hide your username, and decide whether device details are included; everything is public, and your email is never shown. Emailing the developer privately is still there.
- Projects: add cards. A + in the project's top bar (and an Add a card button in an empty column) opens a sheet with two modes. Issue or PR searches GitHub (your recent activity first; type words, or use filters like repo:owner/name), with All / Issues / Pull requests chips; tap a result to add it, keep adding, and rows already on the board show a check. Draft card jots a quick title and notes. Pick the column to add into (it starts in the column you are looking at) and the card appears on the board at once. A card's ⋮ sheet gained Remove from project, with a confirmation. The New project sheet and the card sheet now open fully, so the Create button is no longer cut off.
- Draft pull requests: a draft now shows a card with a Ready for review button (author or anyone with write access), so you no longer have to open GitHub to merge it. An open pull request has a Convert to draft button, with a confirmation. The screen switches at once and goes back if GitHub refuses; the Merge button appears as soon as the draft is cleared. New icons for ready and draft.
- Home card redesigned: clean text on the glass card, with a plain status line instead of dots and colour. Tapping your picture opens your profile, where it can be viewed full screen and downloaded.
- Accounts: the X beside another account is now a three-dot menu with Switch to, View profile, Copy username, Open on GitHub and Log out of that account, named after it.
- New Projects in the menu (Library): every GitHub project you can reach, your own first and then one section per organization, with search and Open / Closed / All. Open a project as a board (a tab strip over swipeable columns, one per Status) or as a list, group it by any other single-select field (Priority, Size, …), filter cards, and tap a card to open its issue or pull request. The ⋮ on a card moves it to another column at once (and puts it back if GitHub refuses). Projects need the `project` permission: personal boards only work with an OAuth sign-in, organization boards also with a GitHub App that has Projects access, and the screen says so when GitHub hides something.
- Menu: Create now also has New issue, New pull request, New branch and Upload files. Each opens one sheet where you pick a repository (searchable, most recently pushed first, archived ones hidden) and carry on: a pull request or an upload jumps to its full screen, an issue is written right in the sheet and opens when created, and a branch is made in the sheet and then offers "Open a pull request" or "Add or edit a file here". Activity gained "Assigned to me" and "Review requests" with live counts; they take you straight to the filtered Work tab.
- Menu: Settings and About now scroll with the other items instead of being pinned. Projects has a new icon, flat tiles, and explains exactly why personal projects are blocked (a GitHub App sign-in can never read them) instead of sending you to a page with nothing on it. When GitHub refuses, a Details box shows the sign-in type, the permissions GitHub says the token has, and GitHub's own message.
- Upload picker redesigned: a dashed drop area for files, Folder and Archive tiles with the app's own file icons, an Archives card, and a Pick, Review, One commit strip. New icons for files, archives and the lock.
- About redesigned: header card with the app icon, the version and promises, a beta feedback card with a Send feedback button, What's new as a timeline (long releases fold to three notes with Show all), link tiles for GitHub and repository access, and a privacy card.
- Fixes and polish: the name and @login in the menu header are no longer clipped at the edges. Following someone now moves their follower count at once (and back if it fails), and "1 Follower" is singular. "Your code" (language mix and totals) moved from Home to Statistics. On Home, "Recently active" no longer repeats the repositories already shown in "Continue where you left off". Explore's Trending quietly refreshes every 45 seconds with no spinner and mixes in recently pushed repositories, so it stays fresh. In a repository, tapping the owner's name or picture opens their profile, where the picture opens full screen with Download. Repository numbers (stars, forks, issues, watching) use icons, so nothing is cut off.
- Notifications and the website now use the real logo mark (the play shape with the branch cut-out, no square tile) and the notification icon is larger, so it no longer looks like a music app. The square tile stays only on the app icon.
- Menu (hamburger) redesigned and organized into Library, Create and Activity, with Settings and About pinned at the bottom. Library has Starred, the new Bookmarks and Recent, Gists and Organizations; Create has New repository and New gist; Activity has Notifications (with an unread badge), Downloads and Statistics. The header got a ring around your picture, "1 follower" (no more "1 followers") and a Switch pill.
- Real multi-account: Switch account sits in the menu header and on your profile. Tap an account to switch instantly (tokens stay encrypted on the device), add another account, remove one, or log out of the current one and the next takes over. The sign-in screen offers "Continue as" for accounts already signed in. Bookmarks, pins and recent history are kept per account.
- New Bookmarks: save repositories for later from a repository's menu or the long-press menu on the list; long-press a bookmark to remove it (with Undo). New Recent: the last 20 repositories you opened, with clear and per-row remove. Both load details as you scroll.
- Home redesigned: the greeting now says what needs you ("2 reviews waiting · 1 issue assigned" or "You’re all caught up") and when it last synced, a row of shortcuts (New repo, Bookmarks, Starred, Recent, Gists), "Continue where you left off" and "Bookmarks" carousels with See all, "Recently active" repositories, and "Your code" insights with correct singular labels.
- Upload: tap a New, Changed or Delete row in “What will change” to open it and see the lines in green (added) and red (removed) with line numbers, long unchanged stretches folded; the checkbox on the left still ticks the file. The commit result was redesigned: an animated badge, a summary card with New / Changed / Deleted counts, branch, size and a copyable commit id; a failed commit now has its own screen with Try again and Back to my files.
- Downloads moved from Settings into the menu (hamburger) and was redesigned: totals at the top, a card per ZIP with share and delete (with confirmation).
- Settings → Data & privacy is now three tiles (Recent, Searches, Cache) with their sizes and a Clear button each. The profile followers/following card is a slim bar. Recently viewed cards on Home are all the same size.
- Upload was rebuilt. Add files, whole folders and zips in any mix. A zip is never unpacked on its own, not even when you add several: each zip has its own choice, “Upload as .zip” (default) or “Extract contents”. When extracting, a wrapper folder (like repo-main/) is removed for you, with a switch to keep it. Folders can keep or drop their own name. Before anything is committed a preview compares every file with the branch and marks it New, Changed, Identical, Skipped, Conflict or Delete; identical files are never committed and you can untick any file. Everything goes in ONE commit (not one commit per file), nothing appears until every file is uploaded, and you can cancel safely. Also: junk-file filter (.DS_Store, __MACOSX…), optional “Replace folder contents” with a confirmation, protection against unsafe zip paths and zip bombs, password-protected and damaged zip detection, duplicate-path and capital-letter clash warnings, empty-repository support, executable files stay executable, and a success summary.
- Profile: on your own profile the top-right link button became an accounts menu (add account, coming soon, and log out), and the profile link moved next to Joined. Settings no longer shows the account card. The nav highlight glides slower, and the notification scope buttons no longer wrap.
- Navigation bar: the highlight now glides between tabs like liquid on one spring, stretches while it travels and settles on arrival, and you can press and slide it across the bar (the tab changes when you let go). Shallower, cleaner glass edges so icons stay crisp, and the highlight starts moving a frame before the screen changes.
- Settings, Notifications and About were redesigned: related options sit in titled cards with consistent rows, values show on the right, and destructive actions are marked. Every option works as before.
- Smoother everywhere: screens glide in with a short decelerating slide, tabs switch without a long tail, lists move gently when items change, glass is cheaper to draw while scrolling, and the app asks for your screen's fastest refresh rate (90/120 Hz). Every search bar now matches the one on Home.
- Auto refresh: Home, Work and an open issue or pull request now update by themselves while the app is open. Home shows a pulsing Live dot with the time of the last update, and a counter slides to its new number when it changes. Only what changes is re-checked (issues, pull requests, reviews, the open list and its comments), with no spinner and no flicker. Choose the seconds, or turn it off, in Settings → Auto refresh.
- Colored file and folder icons, like VS Code: hundreds of file types (Kotlin, TypeScript, Gradle, Docker, lock files, licenses, READMEs and more) and smart folder icons (src, docs, tests, .github, assets…). Diffs show the file icon with an A / M / D badge. Pick Vivid, Tonal or Plain in Settings → Appearance.
- The menu (hamburger) now appears only on your start screen. Pick it in Settings → Start screen.
- New About page: what’s new, send feedback, repository access and GitHub links.
- README now opens first on a repository, with Code next to it.
- Long-press a repository in the list for a quick menu: pin to top, star, find in repository, notify me about runs, share, copy clone URL, open on GitHub and (for admins) repository settings. Pinned repositories stay at the top of the list.
- New Statistics screen in the menu (Usage moved out of Settings): time in the app, activity heatmap, streaks, screens opened, most opened repositories, GitHub quota gauges, requests per hour and by area, cache savings. Everything is counted on the device and nothing is uploaded.
- Neutral redesign with one Material blue accent for buttons, switches, selected states and links. Three distinct themes: Light, Dark (graphite) and AMOLED (true black, switch in Settings).
- New black-and-white logo built from the original mark (launcher, splash, favicon, Play Store icon).
- Liquid glass is now neutral, without colour fringing, and more legible over content. Hairlines, selected states and the sign-in screen were refined.

## v1.1.0-beta.1 — 2026-12-12
- Read and write. Files, branches, pull requests, issues, Actions, releases, repository settings, profile and gists.
- Clearer GitHub error messages (permission problems, validation, conflicts). Cached reads are cleared after every write.

## v1.0.0 — 2026-12-11
- Read-only client: browse, search, star, follow, comment, workflow notifications.
