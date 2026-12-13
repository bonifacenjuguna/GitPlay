# GitPlay roadmap

One feature per step: build, check, then move on.
Rules: keep the existing UI/UX and theme. No new colours or gradients. New icons and ideas are welcome.

1. [ ] Release asset upload (code written, waiting for a build and test)
2. [ ] Code search with jump-to-line (code written, waiting for a build and test)
3. [ ] Offline reading (cache layer; after 1 and 2 are stable)
4. [ ] Home screen widgets and app shortcuts (code written, waiting for a build and test: Work summary, Bookmarks, Quick actions; long-press shortcuts; Add to home screen)
5. [ ] Merge conflict helper, "mine or theirs" per file. No API call exists for it: fetch both
       versions, create a tree and a merge commit, update the branch. Riskiest; its own careful step.

## Thin pages pass (three pages at a time, then a build)

Hold-to-select instead of delete-on-hold, real settings and bulk controls on each page.

- [x] Batch 1: Notifications, Bookmarks, Recent (code written, waiting for a build and test)
- [x] Batch 2: Downloads, Projects, Starred (code written, waiting for a build and test)
- [x] Batch 3: Gists, Organizations, and the board inside one Project (code written, waiting for a build and test)
- [x] Statistics: tabs, ranges, day details, insights, repository controls (code written, waiting for a build and test)
- [ ] Later batches: whatever else the audit finds
