# GitPlay roadmap: GitHub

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
- [x] Organization management: Manage screen from Organizations and organization profiles (code written, waiting for a build and test)
- [x] Spaces: Personal and organization spaces with a switcher, Pulse home and People tab (code written, waiting for a build and test)
- [ ] Later batches: whatever else the audit finds

## Permissions we haven't used yet (most important first)

1. **Checks** (read): CI results on pull requests and commits
2. **Commit statuses** (read): pass or fail marks on branches and commits
3. [x] **Members** (organization, read and write): organization Manage screen with members, teams, invitations, access and settings (code written, waiting for a build and test)
4. **Pages** (read, write to rebuild): site detection and preview
5. **Dependabot alerts** (read)
6. **Code scanning alerts** (read)
7. **Secret scanning alerts** (read)
8. **Deployments** (read): what's live
9. **Environments** (read, write to approve): approve waiting deployments
10. **Discussions** (read, write)
11. **Actions artifacts and cache**: download and clear (uses the Actions permission you already have)
12. **Actions secrets** (write only, since GitHub never shows them)
13. **Actions variables** (read, write)
14. **Repository traffic**: views and clones
15. **Rulesets and branch protection** (administration, already requested)
16. **Collaborators and invitations**: add, remove and accept (administration)
17. **Organization teams**: view teams and members
18. **Organization invitations**: invite and cancel
19. **Email addresses** (account, read)
20. **SSH keys** (account): list, add, remove
21. **GPG and signing keys** (account)
22. **Codespaces** (account): list, start, stop
23. **Webhooks** (read, write): delivery status and redeliver
24. **Packages** (read): packages and versions
25. **Repository security advisories**
26. **Self-hosted runners** (organization): runner status
27. **Copilot seat management** (organization owners only)
28. **Dependency graph and SBOM** (read): dependency list and export
29. **User blocking** (account): block and unblock
30. **Interaction limits**: limit who can comment on a repo
31. **GitHub Models**: AI features that don't need Copilot
32. **Organization audit log** (organization): owners and Enterprise
33. **Custom properties** (organization): repo labels and metadata

34. **Merge queues** (repository): join or leave the queue; your PERMISSIONS.md says this isn't implemented yet
35. **Private repository invitations** (account): accept or decline repo invites
36. **Issue types** (organization, read/write): bug, task, feature labels
37. **Events** (account and organization): activity feed
38. **Plan** (account and organization, read): see your plan and limits
39. **Secret scanning push protection bypass requests** (repository)
40. **Dependabot secrets** (repository, write)
41. **Codespaces secrets** (repository, write)
42. **Codespaces** (repository): create and manage a repo's codespaces (the account-level one is #22)
43. **Attestations** (repository, read): build provenance
44. **Single file** (repository): read specific paths only
45. **Organization secrets and variables**
46. **Organization webhooks**
47. **Organization codespaces**
48. **Organization Dependabot secrets**
49. **Personal access tokens and their requests** (organization): approve or deny
50. **Custom organization roles and custom repository roles**
51. **Team discussions** (organization)
52. **Organization announcement banners**
53. **Organization private registries**
54. **Copilot Chat and Copilot Editor Context** (account): GitHub keeps these for its own tools, so I'd treat them as unavailable to us

**Not possible with the GitHub App sign-in:**
- **Notifications inbox:** needs an OAuth or classic token with the `notifications` scope.
- **Personal Projects:** need an OAuth token with the `project` scope.
