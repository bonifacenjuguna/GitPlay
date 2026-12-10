# Workflow notifications

Watch a GitHub Actions run (bell on a running row) or a whole repository (switch at the top of the Actions tab)
and get a notification when it finishes. Tapping a failure opens the run with the failing job and step.

- `notify/RunWatcher.kt`  scheduling (WorkManager): a ~1 min self-renewing chain while something is unfinished,
  plus a 15 min sweep while any repository switch is on. Unique work names, so never duplicated.
- `notify/RunPoller.kt`   one round of checking through the normal `GitHubRepository` (ETag cache, same token and quota).
- `notify/RunNotifier.kt` channels, notifications, grouping, live progress, quiet hours.
- `notify/RunLogic.kt`    pure decisions (titles, filters, backoff). No Android imports.
- `ui/notify/`            permission gate and the controller behind the bell and the switch.
- `ui/repo/RunScreen.kt`  run detail: jobs and steps, failed first.
- `ui/settings/NotificationSettingsScreen.kt`  watching now, filters, quiet hours, frequency, channels, test.

Preferences live in `UserPrefs` (`watchedRuns`, `notifyRepos`, `notifyFilter`, `quietHours`, ...).

## Inbox, scope, search
- `ui/InboxViewModel.kt`, `ui/notify/InboxScreen.kt`: Home bell. Workflow results + review/assigned/mention search.
- `RepoScope` (Off / Mine / All) in notification settings: runs in many repos without switching each on. Checked by the
  15-minute sweep only (40 most recently updated, no forks or archived); "Mute repo" excludes one.
- Home's search bar opens Explore with the field focused and the keyboard up.
