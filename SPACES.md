# GitPlay Spaces: organization mode

Status: **built in `v2.0.0-alpha.5`** (code written, waiting for an Android build and device test). Written 2026-12-14 against app `v2.0.0-alpha.4`.
Once approved, this file is added to the repository as `SPACES.md` and kept up to date while building.

---

## 0. In one paragraph

GitPlay gets **Spaces**. Your own account is the **Personal** Space. Every organization you belong to is another Space. Tapping an organization (in Organizations, or in the switcher) enters it, and the whole app (Home, Repos, Work, Search, People, create flows, Projects) shows that organization, tinted in its own colour. A pill in the top bar shows where you are and switches Space in one tap. The three-dot menu on each organization keeps the side actions (Profile, Manage, Open on GitHub, Copy link, Share, Pin, Leave).

**The honest GitHub limit:** on GitHub you cannot *be* an organization. Commits, comments and issues are always made by you. The organization is where they land. So the UI says **"Viewing Savah-Labs"**, never "Signed in as Savah-Labs".

---

## 1. Goals and non-goals

### Goals
1. Tapping an organization opens **where organization work happens**, not a profile.
2. One switcher for the whole app. The current Space is always visible and always one tap away.
3. Zero new sign-in, zero new permissions, zero new servers. Switching Space never touches the token.
4. Nothing about a Space leaves the phone (privacy and Play data-safety answers stay unchanged).
5. Personal Space behaves **exactly as today** (no muscle-memory breakage).
6. Works with both sign-in types (OAuth `gho_`, GitHub App `ghu_`) and says plainly when GitHub hides something.

### Non-goals (this release)
- Acting "as" an organization (impossible on GitHub).
- Organization-level notifications inbox (GitHub has no such API).
- Org-wide workflow-run feed (GitHub has no such endpoint; see section 6.3).
- Billing, audit log, SSO management (these keep linking out to github.com, as they do now).
- A web or server part. No change in `web/`.

---

## 2. What the code does today (findings that shape the plan)

Read from the project, not assumed.

| Area | Today | Consequence for Spaces |
|---|---|---|
| Shell | `HomeShell.kt` has an enum `Tab { HOME, REPOS, WORK, EXPLORE }`, a drawer, `TabHost`, `FloatingNavBar` (max width 420dp, equal slots) or a `NavigationRail` on wide screens | Tabs become Space-dependent (5th tab for org). Nav bar width is a risk (section 14). |
| Tab state | `rememberSaveable tabIndex` and `tabState.SaveableStateProvider(index)` | State keys must include the Space or one Space's scroll position shows in another. |
| Accounts | Multi-account already exists (`TokenStore`, `AccountSheet`, `DrawerHeader`, `main.switchAccount`) | Space is **per account**. Account switching stays in the drawer header. Do not merge the two. |
| Account reset | `MainViewModel` resets everything when the token changes | Space changes must **not** reset anything (token is unchanged). Only account changes reset. |
| Repo list | `allRepos()` calls `user/repos` with `affiliation=owner,collaborator,organization_member`, up to 10 pages of 100 | Org repos are already in memory. Org Space can filter client-side instantly, then complete with `orgs/{org}/repos`. |
| Counters | Home counts use `searchIssues` with `assignee:@me`, `author:@me`, `review-requested:@me` | Add ` org:<login>` to those queries in an org Space. |
| Search limit | GitHub search API is limited to about 30 requests/min | Org Pulse must be throttled (section 6.4). |
| Home layout | `DashboardScreen` **never scrolls**: `fitHeight` scales content down to fit | Org Pulse must also fit one screen. Cap its content. |
| Explore | A tab: trending when empty, search otherwise (`ExploreViewModel`) | Becomes "Search" with a scope chip in an org Space. |
| Work | `WorkViewModel` + `Pager`, `WorkRole.qualifier` | Add a `scope` to `WorkFilters`; refresh on Space change. |
| Projects | `ProjectsClient.overview()` groups projects by owner | Open Projects filtered to the org's group. |
| New repo | `NewRepoForm.org: String?` already exists | Pre-fill from the Space. Tiny change. |
| Organizations list | `OrgsScreen`: row tap → `actions.user(login)` (profile); menu has Open profile / Manage | Row tap becomes **Enter Space**. |
| Manage | `OrgManageScreen` is a full screen with its own top bar and back | Needs an embeddable content version for the People tab; route stays for deep links. |
| Org detail | `GhOrgDetail`: name, description, avatar, public_repos, followers, role fields, settings | No member count or private repo count in the model today. Member count comes from the members list or a `per_page=1` Link-header count. |
| Per-account prefs | `UserPrefs.bindAccount(login)` namespaces keys as `key@login` | Space preference uses the same mechanism. |
| Theme | `ThemeWipe` animates light/dark/dynamic `Look` only | Not reusable for Space tint. Need a small custom transition. |
| Colours | No `androidx.palette` dependency | Accent colour is derived from the login with a hash. No new dependency. |
| Widgets | `WorkSummaryWidget.publish(...)` uses the active login and personal counts | Widgets must keep publishing **personal** counts only (a real bug risk, see section 14). |
| Build tools | No Android SDK or Gradle in my working environment | I cannot compile or run Android tests. See section 12.2 for how I reduce that risk. |

---

## 3. Vocabulary

| Term | Meaning |
|---|---|
| **Account** | A signed-in GitHub login on this device (already exists, switched from the drawer header). |
| **Space** | Which "hat" the app is showing for the active account: `Personal` or `Org(login)`. |
| **Pulse** | The Home tab of an organization Space. |
| **Accent** | The colour of a Space. Personal uses the app theme colour; an org gets a stable colour from its login. |

---

## 4. User experience (the script)

### 4.1 The Organizations list (entry point)

- **Tap a row:** enter that Space. The list closes, the app lands on the Space's Home (Pulse) with the transition in 4.6.
- **Three-dot menu per row** (replaces today's two items):
  1. Switch to this space *(or "Current space" when already in it, disabled)*
  2. Manage people and teams *(opens the People tab inside the Space)*
  3. Open profile
  4. Open on GitHub
  5. Copy link
  6. Share
  7. Pin to top / Unpin
  8. Leave organization *(red, confirmation dialog)*
- **Long-press** keeps today's multi-select (pin, share).
- The row subtitle shows your role: `Owner`, `Member`. The current Space row shows a small "Viewing" chip with the accent colour.
- Empty list explanations stay as they are (Approve permission, Grant organization access, Install).

### 4.2 The switcher pill

Lives in the top bar of every tab, replacing the "GitPlay" title text.

```
 ☰  ( ◉ Savah-Labs ⌄ )                     🔔
```

- 36dp high, avatar 22dp inside an accent ring, name (ellipsis at about 14 characters), chevron.
- **Tap:** opens the switcher sheet.
- **Long-press:** instantly swaps back to the previous Space (like double-tapping app switcher), with a haptic tick.
- On the side rail (tablet/landscape): the avatar button sits at the top of the rail and opens the same sheet.
- TalkBack: "Space: Savah-Labs, organization. Double tap to switch."

### 4.3 The switcher sheet (bottom sheet)

```
╭─ Switch space ──────────────────────╮
│ ◉ You · @bonifacenjuguna   Personal │  ✓
│ ─────────────────────────────────── │
│ ◉ Savah-Labs         Owner  ⚠ 2    │
│ ◉ Another-Org        Member         │
│ ─────────────────────────────────── │
│ Manage organizations →              │
╰─────────────────────────────────────╯
```

- Order: Personal first, then pinned orgs, then most recently used, then A to Z.
- A search field appears only when there are more than 7 organizations.
- Badge `⚠ N` = reviews waiting + issues assigned to you in that org. Loaded **lazily for at most 3 organizations** (pinned first) when the sheet opens, cached 2 minutes. Others show no badge (rate-limit friendly).
- Selected row has a check and the accent ring.
- Footer: "Manage organizations" opens the Organizations list. (Adding another **account** stays in the drawer header, not here.)
- While organizations are still loading: skeleton rows. If loading fails: the cached list from last time plus a quiet "Couldn't refresh" line and a Retry.

### 4.4 Inside an organization Space

**Tabs** (5 in an org Space, 4 in Personal):

| Tab | Personal (unchanged) | Organization Space |
|---|---|---|
| Home | Your dashboard | **Pulse** (4.5) |
| Repos | Everything you can reach | Only this organization's repositories |
| Work | Assigned/Created/Mentioned/Review across GitHub | Same roles, **only inside this organization** (`org:` qualifier) |
| Explore | Trending and search | **Search**, scoped to the organization with a removable scope chip "In Savah-Labs ✕" (✕ searches all of GitHub). People kind is hidden (GitHub's user search cannot scope to an org); people search lives in the People tab. Trending is hidden in a scoped search. |
| People *(org only)* | not shown | Members, Teams, Invites, Access, Settings (today's Manage content, embedded) |

**Accent tint:** a soft 10% accent wash at the top of the screen, the pill ring, the selected-state chips and the Pulse header. The Material theme itself is **not** recoloured (avoids contrast and dynamic-colour problems).

**Repos tab in an org Space:**
- Instant list from the already-loaded repos filtered by owner, then completed in the background from `orgs/{org}/repos` and merged by repository id.
- Existing filters (All, Public, Private, Sources, Forks, Archived), sort and language filter work unchanged.
- A "Teams" filter is **not** included in v1 (needs an extra API per team; listed under later ideas).
- Header line: `Savah-Labs · 24 repositories` (and `Showing the first 1,000` when truncated).
- Empty states in section 10.

**Work tab:** same chips, with a small subtitle "in Savah-Labs".

**People tab:** identical to Manage today, minus its own back/top bar. Owners get everything; members get the read-only version; the **Approve** banner appears only here (and only for owners missing `admin:org`).

### 4.5 Pulse (the organization's Home)

Must fit one screen without scrolling (same rule as today's Home: it scales to fit).

```
┌───────────────────────────────────────┐
│ ◉ Savah-Labs              ✓ verified │
│ Owner · 12 members · 24 repositories │
├───────────────────────────────────────┤
│  Reviews waiting   Assigned   My PRs  │  ← the existing 3-tile WorkGraph,
│        2              5         1     │    scoped to this org
├───────────────────────────────────────┤
│  Open PRs 18   Open issues 41  ⚠ 3 CI │  ← pulse row (throttled, see 6.4)
├───────────────────────────────────────┤
│  Needs attention                      │
│  ✕ api-server · deploy failed 2h ago  │
│  ✕ web · tests failed 5h ago          │
├───────────────────────────────────────┤
│ [ + New repo ] [ Invite ] [ Teams ]   │
└───────────────────────────────────────┘
```

- Header card: avatar, name, verified tick, role, counts, description (one line).
- "Needs attention" shows at most **3** rows (failed latest run on a recently pushed repo). If none: "All clear" with a calm check.
- Quick actions: **New repo** (org pre-selected), **Invite** (owners only, opens the invite sheet in People), **Teams** (opens People › Teams).
- Every number tolerates failure: shows `–`, never an error screen. A single quiet "Couldn't refresh" line at most.

### 4.6 Switching animation

- 260 ms: content cross-fades and slides 8dp vertically; the accent tint animates over 300 ms; one light haptic tick.
- **Reduce motion:** if the system animator scale is 0, switch instantly.
- The current tab is kept when it exists in the new Space; otherwise Home.

### 4.7 The drawer inside an organization Space

| Drawer item | In org Space | Why |
|---|---|---|
| Header | Shows the **organization** (avatar, name) with "Viewing as @you · Owner" and a "Switch space" button. The account switcher chevron stays. | Makes the Space obvious. |
| Starred | Hidden | Personal. |
| Bookmarks | Kept | Per account list, still useful. |
| Recent | Kept | Per account. |
| Studio | Kept | Local files. |
| Gists | Hidden | Personal. |
| Projects | Kept, **opens filtered to this org** | Scoped. |
| Organizations | Kept | Lets you switch or manage. |
| New repository | Kept, org pre-filled | |
| New file / issue / PR / branch / Upload | Kept; the repository picker lists **only this org's repos** | Scoped. |
| Notifications | Kept (global) | GitHub has no per-org inbox. |
| Assigned to me / Review requests | Kept, scoped to org | |
| Downloads | Kept | |
| Statistics | Hidden | It describes your account. |
| Settings / Feedback / About | Kept | |

### 4.8 Copy (microcopy, so wording is consistent)

| Where | Text |
|---|---|
| Pill (a11y) | "Space: {name}, organization. Double tap to switch." |
| Sheet title | "Switch space" |
| Personal row | "You" with subtitle "Personal" |
| Org role chips | "Owner", "Member" |
| Drawer header in org | "Viewing as @{you} · {Role}" |
| Pulse empty | "All clear. Nothing needs you in {org}." |
| Left the org | "You're no longer in {org}. Switched back to Personal." |
| Missing access (OAuth) | "GitHub hides {org} from GitPlay until you grant it access." (existing copy) |
| Missing install (GitHub App) | "GitHub only shares {org} once the GitPlay app is installed on it." (existing copy) |
| Leave dialog | "Leave {org}? You'll lose access to its private repositories. An owner would have to invite you back." Buttons: "Leave" / "Keep" |
| Last owner | GitHub's own message is shown if it refuses (last owner cannot leave). |

---

## 5. Architecture

### 5.1 Data model

```kotlin
sealed interface Space {
    data object Personal : Space
    data class Org(val login: String) : Space   // login stored lowercase for comparison, original case kept for display
}
```

New file `data/Spaces.kt` (pure Kotlin, no Android types, so it is unit-testable):

- `Space` and helpers: `key(): String` (`""` for personal, lowercase login for org), `fromKey(String)`.
- `resolveSpace(saved: Space, orgs: List<String>?, ): Resolution`
  - `orgs == null` (not loaded yet, or load failed) → keep `saved` (**never flip to Personal while loading**).
  - saved is Org and orgs loaded and does not contain it → `Resolution(Personal, notice = Left(login))`.
- `scopeIssueQuery(base: String, space: Space): String` → appends ` org:<login>` for Org, unchanged for Personal. Rejects logins that are not `[A-Za-z0-9-]{1,39}` (safe query building).
- `scopeRepoSearch(query, space)` → adds `org:<login>`.
- `filterRepos(repos, space)` → by owner login, case-insensitive.
- `mergeRepos(a, b)` → dedupe by id, newest push first.
- `accentFor(login: String, dark: Boolean): AccentSpec` → hue from a stable hash (FNV-1a, not `String.hashCode`, which is fine but I want a documented algorithm), fixed saturation/lightness per theme.
- `contrastRatio(a, b)` helper for the accent test.
- `orderSpaces(orgs, pinned, recents)` → switcher order.
- `Pulse` helpers: `attentionRows(...)` picks at most 3 failed runs.

### 5.2 State holder

`SpaceStore` (new, in `data/`, owned by `AppContainer` like `TokenStore`):

```
current: StateFlow<Space>
previous: StateFlow<Space?>         // for the long-press swap
orgs: StateFlow<OrgsState>          // Loading | Loaded(list) | Failed(cached)
notice: SharedFlow<String>          // "You're no longer in X..."
fun enter(space: Space)
fun swapBack()
fun onOrgsLoaded(list)              // runs resolveSpace
fun onAccountChanged(login: String?)// loads that account's saved Space
```

Persistence through `UserPrefs` (same namespacing as pins):

| Key | Value |
|---|---|
| `space@<account>` | `""` (Personal) or org login |
| `space_prev@<account>` | previous Space key |
| `space_orgs@<account>` | small JSON cache of `[ {login, avatarUrl, role} ]` so the pill and sheet work offline and on cold start |
| `space_recents@<account>` | up to 5 org logins, newest first (for ordering) |

- **Sign out / remove account:** delete that account's four keys (add to `clearPersonal()` and the account-removal path).
- **Erase everything:** also clears them (it already clears per-account prefs; verify the list).

### 5.3 Wiring (who reads the Space)

```
               ┌──────────────┐
 token ───────►│ MainViewModel│── reset() only on account change
               └──────┬───────┘
                      │ repos (personal union, unchanged)
 SpaceStore.current ──┼──────────────► derived views (no refetch on switch)
        │             │
        ├──► Repos tab: filterRepos(repos, space) + orgRepos(space) background merge
        ├──► counts: recompute with scopeIssueQuery (3 searches), personal counts cached to restore instantly
        ├──► WorkViewModel.filters.scope → items.refresh()
        ├──► ExploreViewModel.scope (chip) → search query gets org:
        ├──► Pulse (new): PulseViewModel(space) → totals + attention rows
        ├──► drawer, create flows, Projects, NewRepo (org pre-fill)
        └──► People tab: OrgManageContent(org)
```

Key rules:
1. **A Space change never calls `reset()`** and never clears the HTTP cache.
2. `MainViewModel.counts` stays personal for widgets and shortcuts. Add a separate `spaceCounts` flow for what the screen shows. Widgets always publish personal counts.
3. `SpaceStore.onAccountChanged` runs when the token changes; the previous account's Space and org list must disappear immediately (same discipline as `reset()`).

### 5.4 Navigation changes (`GitPlayNav.kt`)

| Change | Detail |
|---|---|
| `Actions.enterSpace: (login: String?) -> Unit` | Sets the Space, pops back to `HOME`, selects Home tab. `null` = Personal. |
| `Actions.orgManage(login)` | Keeps working (deep link and menu), but now = enter the Space and select **People**. The old route `org-manage/{login}` stays registered so nothing breaks. |
| `projects` | Route becomes `projects?owner={owner}` (optional, default none). Existing callers unchanged. |
| `new-repo` | Reads the Space to pre-fill `NewRepoForm.org` (via `SpaceStore`, no route argument needed). |
| Org row tap | `actions.enterSpace(org.login)` instead of `actions.user(...)`. |

### 5.5 New and changed files

**New**
| File | Purpose |
|---|---|
| `data/Spaces.kt` | Pure model and logic (5.1). |
| `data/SpaceStore.kt` | State holder and persistence (5.2). |
| `ui/space/SpacePill.kt` | The top-bar pill and the rail avatar button. |
| `ui/space/SpaceSheet.kt` | The switcher bottom sheet (lazy badges, search, ordering). |
| `ui/space/SpaceAccent.kt` | `Modifier`/composables for the tint wash and ring, and `rememberAccent(space)`. |
| `ui/space/PulseScreen.kt` | The organization Home. |
| `ui/space/PulseViewModel.kt` | Totals, attention rows, throttling. |
| `ui/user/OrgManageContent.kt` | The embeddable part split out of `OrgManageScreen`. |
| `src/test/.../data/SpacesTest.kt` | Unit tests (section 12). |
| `src/test/.../data/SpaceStoreLogicTest.kt` | Persistence and resolution tests. |
| `SPACES.md` | This document, kept current. |

**Changed**
| File | Change |
|---|---|
| `ui/home/HomeShell.kt` | Tabs depend on Space; state-holder keys include Space; pill in tab top bars; drawer adapts (4.7); `AutoRefresh` keyed by Space; rail avatar; accent wash; transition. |
| `ui/home/DashboardScreen.kt` | Personal unchanged. Org Space swaps in `PulseScreen`. |
| `ui/home/ReposScreen.kt` | Reads scoped repos; header line; empty states. |
| `ui/home/WorkScreen.kt` | Subtitle "in {org}". |
| `ui/home/ExploreScreen.kt` | Scope chip, hide People kind in scope, hide Trending in scope. |
| `ui/ViewModels.kt` | `WorkFilters.scope`; `ExploreState.scope`; `MainViewModel.spaceCounts`; org repo completion; quick create uses scoped repos. |
| `ui/user/OrgsScreen.kt` | Row tap enters Space; new menu; Leave dialog. |
| `ui/user/OrgManageScreen.kt` | Becomes a thin wrapper around `OrgManageContent`. |
| `ui/projects/ProjectsScreen.kt`, `ui/ProjectViewModels.kt` | Optional `owner` filter. |
| `ui/WriteViewModels.kt` and the New repo screen | Pre-fill org from Space. |
| `data/GitHubApi.kt` | `@GET("orgs/{org}/repos")` (paged), optional `@GET` for a members count (`per_page=1`, read Link header). |
| `data/Repositories.kt` | `orgRepos(org)`, `orgMemberCount(org)`, `leaveOrg(org, me)`, `failedRunsFor(repos)`. |
| `data/Prefs.kt` | Space keys; clean-up on sign-out/erase. |
| `GitPlayApp.kt` (container) | Creates `SpaceStore`. |
| `PERMISSIONS.md` | Add the endpoints Spaces use and what each needs. |
| `GITHUB_ROADMAP.md`, `README.md` | Mark Spaces as shipped; mention in features. |
| `web/releases/app.md` | New release note (section 13). |

No change to `web/`, no new Gradle dependency, no new Android permission.

---

## 6. Data and API details

### 6.1 Endpoints used

| Need | Endpoint | Token needs | Notes |
|---|---|---|---|
| My organizations | existing `orgs()` | existing | Already merges user/orgs, memberships and installations. |
| Org repositories (complete) | `GET /orgs/{org}/repos?type=all&sort=pushed&per_page=100&page=n` | OAuth `repo`/`read:org`; GitHub App: installed on org with Metadata | New. Up to 10 pages. 403/404 → keep the client-filtered list silently. |
| Org detail | existing `orgDetail` | existing | Header card. |
| Member count | `GET /orgs/{org}/members?per_page=1` | `read:org` | Read the `Link: rel="last"` page number. Falls back to counting the loaded list; shows `–` if unknown. |
| My org role | existing `GET /orgs/{org}/memberships/{login}` | existing | Role chip. |
| Counters and totals | `GET /search/issues` with `org:<login>` | existing | Search rate limit (6.4). |
| Latest failed run per repo | `GET /repos/{o}/{r}/actions/runs?status=failure&per_page=1` | Actions: read | Max 6 repos per refresh (6.3). |
| Leave organization | `DELETE /orgs/{org}/members/{me}` | `write:org` | Already declared in the API interface. |

### 6.2 Repository listing rules

1. Paint immediately: `filterRepos(main.repos, space)`.
2. Background: `orgRepos(org)` (up to 10 pages). Merge by id; sort by `pushed_at` descending; keep pins on top.
3. If step 2 returns more than 1,000 items: stop at 1,000 and show "Showing the first 1,000".
4. A GitHub App sign-in can only see repositories where the app is installed. When the list is empty or short for that reason, the empty state says so (section 10).
5. Org repos list is held in memory per login (map) and cleared on account change.

### 6.3 "Needs attention" (failed CI) without an org-wide endpoint

GitHub has no organization-wide workflow runs list. So Pulse does this, and only while Pulse is visible:
1. Take the **6 most recently pushed** non-archived org repos from the list.
2. In parallel, ask each for its latest run with `status=failure&per_page=1`, and keep it only if it is less than 24 hours old **and** on the default branch (`head_branch == default_branch`).
3. Show up to 3 rows sorted newest first.
4. Uses the existing OkHttp cache with `Cache-Control: no-cache` (ETag revalidation, so unchanged answers cost no rate limit).
5. 403 (no Actions permission) or 404 (Actions disabled) on a repo: skip that repo silently.

Budget: 6 core calls per refresh, at most once per 90 s → about 240/hour of the 5,000/hour limit.

### 6.4 Search rate limit (the quiet wall)

Search is limited to roughly 30 requests/minute for the whole token. Home already does 3 searches per auto-refresh. Rules:
- In an org Space the 3 counters are the **same 3 queries** with `org:` added (no extra calls).
- Pulse adds exactly **2** (open PRs total, open issues total), refreshed at most **once per 60 s**, regardless of the user's auto-refresh seconds.
- Switcher badges: at most 3 orgs × 2 searches, cached 2 minutes, only when the sheet is open.
- On HTTP 403/429 with a retry hint: back off using the existing `Resilience` logic and keep showing the last numbers.
- Before building, check which values `autoRefreshSeconds` allows; if it can be below 15 s, clamp the Space-related searches independently.

### 6.5 Query safety

Logins are validated against `^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$` before being put in a query or path. Anything else is rejected, not escaped.

---

## 7. Accent colour

- Hue = `FNV1a(login.lowercase()) mod 360`. Fixed saturation/lightness per theme:
  - Dark: S 0.55, L 0.70
  - Light: S 0.60, L 0.38
- Used only for: the pill ring, selected chips, the Pulse header gradient, the top wash (alpha 0.10) and a 2dp indicator line. Text keeps theme colours.
- Personal uses the existing theme primary (so Personal looks exactly as today).
- Unit test: ring vs background contrast must be at least **3:1** (non-text UI) in both themes for a sample of 500 logins; otherwise lightness is nudged until it is.

---

## 8. Behaviour rules (the invisible parts)

1. **Cold start:** open in the last Space of the active account; the pill renders from the cached org list (no flash of Personal).
2. **Never flicker to Personal while organizations are loading.** Only switch back when the list *did* load and the org is not in it.
3. **Account switch:** load that account's saved Space (default Personal). Previous account's org list is dropped instantly.
4. **Sign out / remove account:** delete that account's Space keys.
5. **Process death:** the Space comes from prefs (not from `rememberSaveable` alone). Tab index stays `rememberSaveable`.
6. **Back button:** back from a non-start tab goes to the start tab (as today). Back never changes Space.
7. **Deep links and notifications** (`gitplay://run/...`, repo links) open their own screens and **do not change Space**.
8. **Shortcuts and widgets** (`gitplay://go/inbox|assigned|reviews|new-issue|studio|new-file`) switch to **Personal** first, because their labels and widget counts are personal. New issue/new file keep working in any Space from the drawer.
9. **Run watching, notifications, widgets** are account-level, not Space-level. Unchanged.
10. **App lock:** unchanged; a locked app resumes in the same Space.
11. **Start screen setting** (`StartTab`) still decides the first tab; it applies in every Space. The hamburger follows it as today.
12. **Offline:** pill and sheet use the cached org list; Repos use the in-memory list; Pulse shows last numbers with a muted "Offline".
13. **Org renamed on GitHub:** the saved login stops matching. Result is the "no longer in" notice; the renamed org appears in the sheet under its new name. (We key on login because GitHub's org list does not expose a stable id in the model we use today; adding `id` to the cache is a possible follow-up.)
14. **Pinned org order** and selection pinning in the Organizations list are reused for the switcher order.

---

## 9. Permissions and sign-in variants

| Situation | What the person sees |
|---|---|
| OAuth, owner, has `admin:org` | Everything. |
| OAuth, member | People tab read-only; Invite hidden; Approve banner not shown. |
| OAuth, owner, missing `admin:org` | Approve banner on the People tab only (uses the new fixed flow). |
| OAuth, org not granted to the app (third-party restriction) | Empty state "Grant organization access" with the existing GitHub link. |
| GitHub App, installed on org | Repos from installed set; Pulse works; People limited by the app's org permissions. |
| GitHub App, not installed on org | Empty state "Install on this organization". |
| No Actions permission | "Needs attention" hidden, not an error. |

---

## 10. Empty, loading and error states

| Where | State | Display |
|---|---|---|
| Pill | Orgs loading, nothing cached | Avatar placeholder + "Space" (no spinner). |
| Sheet | Loading | 3 skeleton rows. |
| Sheet | Failed | Cached list + quiet "Couldn't refresh · Retry". |
| Repos (org) | Loading | Existing skeleton. |
| Repos (org) | 0 visible, OAuth | Grant access card (existing copy). |
| Repos (org) | 0 visible, GitHub App | Install card (existing copy). |
| Repos (org) | 0 and access is fine | "No repositories yet" + New repo button. |
| Pulse | Counts loading | Dashes in tiles, no skeleton blocks. |
| Pulse | Everything failed | Header card + "Couldn't reach GitHub" line + Retry. Never a full error page. |
| Work (org) | 0 items | "Nothing {role} in {org}". |
| Search (org) | 0 results | "No matches in {org}" with a "Search all of GitHub" button. |
| Leave | GitHub refuses | GitHub's message in a snackbar. |

---

## 11. Accessibility, layout and sizing

- Pill min touch target 48dp high (visual 36dp, padded hit area).
- Large font scale (200%): name truncates, avatar and chevron stay; sheet rows grow.
- Colour is never the only signal: the current Space also has a check mark and "Viewing" text.
- TalkBack order in sheet: title, rows, footer. Rows are announced "Savah-Labs, organization, owner, selected".
- Landscape and tablets: `NavigationRail` shows 5 items with the avatar button on top. Pulse uses the same two-column rule as today's wide Home.
- RTL: pill mirrors; chevron stays at the end.

---

## 12. Testing

### 12.1 Unit tests (pure logic, JUnit like `OrgLogicTest`)

`SpacesTest`:
- `scopeIssueQuery` adds ` org:x` only for Org; leaves Personal unchanged; rejects an invalid login.
- `filterRepos` is case-insensitive and keeps order.
- `mergeRepos` dedupes by id and sorts by push time.
- `resolveSpace`: org present → keep; org missing and list loaded → Personal + notice; list null → keep (no flip).
- `orderSpaces`: Personal first, then pinned, then recents, then A to Z; stable for ties.
- `accentFor`: deterministic; contrast at least 3:1 in both themes across 500 sample logins.
- `attentionRows`: caps at 3, drops runs older than 24 h and non-default-branch runs, sorts newest first.
- Link-header member count parser (`rel="last"` page, missing header, malformed header).

`SpaceStoreLogicTest` (using an in-memory fake of the prefs map):
- Saved per account; switching account loads the other account's Space.
- Sign-out deletes that account's keys only.
- Swap-back returns to the previous Space and updates the pair.

I will also keep every existing test passing (`StudioLogicTest`, `ResilienceTest` and the rest).

### 12.2 What I cannot run, and how I compensate

My working environment has no Android SDK or Gradle, so I **cannot compile the app or run Android tests** here. (The web tests I can run, and did for earlier changes.) To keep compile risk low:
1. Pure logic lives in plain Kotlin files with no Android imports.
2. I only use APIs and patterns already present in the project (same Compose imports, same `StateFlow`/`Pager` styles, same `safeCall`).
3. After every signature change I grep all call sites (as I did for `beginApproval`).
4. Final pass: read every changed file top to bottom for imports, nullability and missing `import kotlinx.coroutines.launch`.
5. You run `./gradlew testDebugUnitTest assembleDebug` and tell me any compile error; I fix it immediately.

### 12.3 Manual QA checklist (on device)

1. Fresh install, sign in, 0 organizations: no pill chevron badge; sheet shows only You.
2. 1 organization (Savah-Labs): tap row → enters Space, accent appears, tabs = 5.
3. Pill tap opens sheet; long-press swaps back.
4. Repos tab shows only org repos; filters and sort work; pull-to-refresh works.
5. Work tab shows org-only items; roles switch correctly.
6. Search chip scopes; ✕ widens; People kind hidden while scoped.
7. People tab = old Manage content; Approve banner appears once, only for owners lacking `admin:org`.
8. New repo from drawer: org pre-filled; created repo appears in Repos.
9. New issue/branch/PR pickers list only org repos.
10. Projects opens filtered to the org.
11. Kill the app in an org Space, relaunch: same Space, no flash of Personal.
12. Airplane mode: pill, sheet and repos still render; Pulse shows muted "Offline".
13. Switch account in the drawer: Space follows the new account; old org list gone.
14. Sign out: Space keys gone; sign back in: Personal.
15. Leave an organization (use a spare org): confirmation, then falls back to Personal with the notice.
16. Remove yourself from an org on github.com, reopen app: notice and Personal.
17. Notification tap for a repo in another org while in Personal: opens the run, Space unchanged after Back.
18. Widget counts equal Personal counts while an org Space is active.
19. Dark/light, dynamic colour on/off: ring and wash readable.
20. Font scale 200%, landscape, tablet rail.
21. Reduce motion on: switching is instant.
22. TalkBack: pill, sheet and chips announce correctly.
23. Rapid switching (10 taps back and forth): no crash, no stale lists, no duplicate requests piling up.
24. Rate-limit simulation (rapid pull-to-refresh in Pulse): numbers stay, no error page.
25. GitHub App sign-in (if you have one): empty and install states read correctly.

---

## 13. Release, commits and documentation (per `CLAUDE.md`)

### 13.1 Release note draft (`web/releases/app.md`, new heading on top)

```
## v2.0.0-alpha.5 — <date of release>
- Organization spaces: tap an organization to work inside it. Home, Repositories, Work, Search and a new People tab all show that organization, with its own colour. A pill at the top switches between You and your organizations in one tap, and holding it swaps back to where you just were
- Organization Pulse: a one-screen home for each organization with your reviews, issues and pull requests there, its open totals, and any repository whose latest build failed on the default branch
- Organization menu: each organization's three dots now offer Switch to this space, Manage people and teams, Open profile, Open on GitHub, Copy link, Share, Pin and Leave organization
- Scoped actions: new repository starts in the organization you are viewing, and issue, pull request and branch pickers list only its repositories
- Your own space is unchanged
```
(Version: next `alpha` increment. If you prefer a minor bump for a headline feature, change to `v2.1.0-alpha.1`; decide before release.)

### 13.2 Commit messages (`COMMITS.md` format)

Single commit (default):
```
feat: add organization spaces with a switcher and organization home

- Add a Space model saved per account with a top bar switcher and sheet
- Scope Repos, Work, Search and create flows to the viewed organization
- Add the Pulse home and a People tab built from the Manage screen
- Make an organization row enter its space and extend its menu
- Add tests for scoping, ordering and accent contrast
```
Optional split into three commits if you prefer small history: `feat: add space model and switcher`, `feat: scope tabs and create flows to the organization`, `feat: add organization pulse and people tab`.

### 13.3 Documents to update in the same change
`SPACES.md` (this file), `PERMISSIONS.md` (endpoints in 6.1), `GITHUB_ROADMAP.md`, `README.md` (features). `PLAY_COMPLIANCE.md` and the web privacy pages need **no** change: a Space choice is stored only on the phone, nothing new is collected or sent.

### 13.4 Final steps every time (from `CLAUDE.md`)
1. Release notes in `web/releases/app.md`.
2. Commit message in the `COMMITS.md` format (also saved as `COMMIT_MESSAGE.txt`).
3. **Full repackage** of the whole project zip (no `node_modules`, no `.git`), presented for download.
4. Reply says what changed, what was not tested (Android build and device behaviour), and gives the commit message.

---

## 14. Risks and the wall list (each with its answer)

| # | What could go wrong | Answer in the plan |
|---|---|---|
| 1 | Org flips to Personal during a slow load | Rule 8.2: only flip when the list *loaded* and lacks the org. |
| 2 | Wrong Space's scroll position or filters show after switching | State-holder keys include the Space; Work/Explore filters reset on switch. |
| 3 | Widget shows org counts and confuses the user | Widgets publish personal counts only; org counts use a separate flow. Test 18. |
| 4 | Search rate limit (30/min) hit by Pulse + Home + badges | 6.4 budget, 60 s clamp, back-off, lazy badges. |
| 5 | Org with more than 1,000 repos | Cap at 1,000 and say so. |
| 6 | GitHub App sees only installed repos | Empty and short-list states say why (section 9, 10). |
| 7 | No org-wide Actions feed | Pulse samples 6 recent repos (6.3), hides on 403/404. |
| 8 | Five tabs too wide for the floating pill (max 420dp) | Check on a 360dp screen; fallback: show labels only on the selected tab. I cannot render it here, so this is the first thing I ask you to look at. |
| 9 | Manage screen has its own scaffold/back, breaks when embedded | Split into `OrgManageContent`; keep the old route as a wrapper. |
| 10 | Existing deep links to `org-manage/{login}` break | Route kept. |
| 11 | Org renamed or left while in its Space | Rule 8.13 and 8.2 notice. |
| 12 | Rapid switching creates racing requests | Each load is keyed by Space and cancelled on switch (same pattern as `job?.cancel()`); results for an old Space are dropped. |
| 13 | Switching Space accidentally clears HTTP cache or reloads everything | Rule 5.3(1): no `reset()` on Space change. |
| 14 | Account switch leaves previous org list visible | `onAccountChanged` clears instantly. |
| 15 | Accent colour unreadable | Tint only used for non-text UI; contrast test. |
| 16 | Shortcuts/notifications land in the wrong Space | Rules 8.7 and 8.8. |
| 17 | Hidden drawer items surprise people | Table in 4.7; they are personal by nature. |
| 18 | `Home never scrolls` layout overflows with Pulse | Pulse content capped (3 attention rows) and uses the same `fitHeight` scaling. |
| 19 | New nav arguments break existing callers | `projects?owner=` is optional; all callers grepped after the change. |
| 20 | Compile errors I cannot see | Section 12.2. |
| 21 | Leaving an org by mistake | Confirmation dialog; GitHub refuses if you are the last owner and the message is shown. |
| 22 | Logins used in queries could inject qualifiers | 6.5 validation. |
| 23 | Space prefs linger after sign-out | Deleted with the account (5.2). |
| 24 | Rail (tablet) has no top bar for the pill | Avatar button at the top of the rail. |

---

## 15. Decisions with my default (so nothing blocks the build)

| Decision | Default I will use unless you say otherwise |
|---|---|
| Personal Space shows org repos too (as today) | Yes, unchanged. |
| Org Space has 5 tabs | Yes (Home, Repos, Work, Search, People). |
| Hide Starred, Gists, Statistics in an org Space | Yes. |
| Shortcuts and widgets go to Personal | Yes. |
| Accent from login hash | Yes. |
| Space remembered per account | Yes. |
| Version number for release | `v2.0.0-alpha.5` |
| Team filter in Repos | Later, not in this release. |
| Per-organization notification badges | Not possible with GitHub's API; not planned. |

---

## 16. Build order (one delivery, built in this order)

1. **Foundation:** `Spaces.kt`, `SpaceStore.kt`, prefs keys, container wiring, tests for both.
2. **Data:** `orgs/{org}/repos`, member count, leave, failed-run lookup; `Link` header parser.
3. **Switcher:** pill, sheet, accent, rail button, transition, drawer header.
4. **Scoping:** Repos, Work, Search, counters, create flows, Projects filter, NewRepo pre-fill.
5. **Pulse:** view model, screen, throttling, empty states.
6. **People:** split `OrgManageContent`, embed, keep route.
7. **Organizations list:** enter on tap, new menu, Leave.
8. **Docs and release:** `SPACES.md`, `PERMISSIONS.md`, roadmap, README, release note, commit message.
9. **Verify:** grep all changed signatures, full read-through, run the web tests (unchanged), full repackage.

### Definition of done
- Every item in 12.3 can be ticked on a device.
- `./gradlew testDebugUnitTest` passes including the new tests.
- Personal Space looks and behaves as before.
- No new permission, dependency or server code.
- Release note, commit message, docs and the full project zip delivered.

---

## 17. Later ideas (not in this release)

- Team filter in Repos and Work (needs per-team calls).
- Stable org id in the cache so renames keep the Space.
- Home-screen shortcut "Open {org}" (pinned shortcut per organization).
- Per-Space start tab.
- Organization README card on Pulse.
