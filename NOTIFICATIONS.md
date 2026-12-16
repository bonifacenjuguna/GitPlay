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

## Pipeline watch (GitLab, Bitbucket, Azure DevOps)
Pin a repository from its menu (Watch pipelines) and get a notification when its default branch's newest pipeline passes
or fails. Up to 12 pins across all connected accounts.

- `data/PipelineWatch.kt`  pins, last results and the widget review list (`PipelineStore`, own prefs file `gitplay_pipelines`), plus the pure
  decisions: `pipelineHealth` (one meaning for each platform's wording) and `pipelineStep` (announce a finished run once; the first look only sets the baseline).
- `notify/PipelineWatcher.kt`  scheduling (15 min sweep while anything is pinned or a widget is on; a ~1 min chain while a pinned run is going),
  `PipelinePoller` (one round, shared by notifications and widgets) and `PipelineNotifier`. Uses the same channels, filters and quiet hours as GitHub runs.
- `widget/PipelineWidgets.kt`  Failing pipelines and Pending reviews widgets, one shared list layout (`widget_list.xml`). They draw from the
  saved results and work offline.
- `ui/auth/HostBrowser.kt`  the Pipelines pill (`Section.Watch`) and the Watch pipelines menu item.

### Review request alerts and pin options
- `reviews_requested` channel. `PipelinePoller.refreshReviews` compares the fresh list with `PipelineStore.seenReviews()` (last 300 keys) and notifies about new GitLab, Bitbucket and Azure requests; GitHub keeps its inbox alerts. It runs at most every 25 minutes unless a widget refresh button forces it. The first ever check, and any list shown on All accounts, only marks requests as seen.
- A pin can be `failuresOnly` and/or muted (`mutedUntil`); muting only silences the alert, results still update and are not replayed on unmute (`pipelineAlert`).
- Re-run: `rerunPipeline` (data/PipelineWatch.kt) maps to `GitLabHost.pipelineAction(retry)`, `AzureHost.rerunBuild` and `BitbucketHost.runPipeline`. Failed pipeline notifications carry a Re-run button handled by `NotificationActionReceiver` (`goAsync`, result shown as a toast).
