# Commit message

```
fix: hide owner-only actions on others' repos, show opening feedback, fix Continue card, de-duplicate copy/download notices
```

# Description

## Permissions (owner-only UI shown to everyone)
- `GhRepo.canWrite` treated "permissions unknown" as allowed. It now defaults to read-only.
- `GitHubRepository.repo()` fills in full permissions for your own repos when GitHub omits them
  (GitHub App tokens), caches the result, and exposes `myLogin()` and `canWrite(owner, name)`.
- File viewer: Edit (toolbar and menu) and Delete only appear with write access.
- Workflow run screen: Cancel / Re-run menu only appears with write access.
- Gist page: Edit / Delete only on your own gists; others get Report only.
- Repo page: "Report repository" shows on every repo you can't write to; Fork hidden on your own repo.

## Opening feedback
- `LoadingState` accepts a label and detail; `BusyOverlay` and `BusyDialog` added for slow actions.
- Studio editor, repo file viewer (was a silent skeleton), file editor, repo, commit, run, thread and gist
  screens now say what they are opening.
- "Open in Studio" shows a blocking "Copying to Studio…" dialog.

## Studio "Continue where you left off"
- Previously always showed the most recently edited file.
- Now shown only for a file left open or with an unsaved draft; saving, closing or discarding clears it
  (`StudioStore.resume`, `EditorViewModel.closed()`).

## Duplicate notifications
- Android 13+ shows its own clipboard confirmation, which apps cannot disable, so the in-app "Copied"
  message is now shown only below Android 13 (`confirmCopied`). Removed a second toast in the README code copy.
- Downloads: the "Downloading…" and "Download failed" toasts now appear only when notifications are off,
  since the progress and failure notifications already report them (the "Saved" toast already followed this rule).
