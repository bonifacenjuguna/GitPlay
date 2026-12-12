# GitPlay roadmap

One feature per step: build, check, then move on.
Rules: keep the existing UI/UX and theme. No new colours or gradients. New icons and ideas are welcome.

1. [ ] Release asset upload (code written, waiting for a build and test)
2. [ ] Code search with jump-to-line (code written, waiting for a build and test)
3. [ ] Offline reading (cache layer; after 1 and 2 are stable)
4. [ ] Home screen widgets (native setup; most likely to break the build)
5. [ ] Merge conflict helper, "mine or theirs" per file. No API call exists for it: fetch both
       versions, create a tree and a merge commit, update the branch. Riskiest; its own careful step.
