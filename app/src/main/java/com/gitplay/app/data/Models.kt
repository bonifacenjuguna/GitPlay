package com.gitplay.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ---------- People ----------

@Serializable
data class GhUser(
    val login: String,
    val id: Long = 0,
    @SerialName("avatar_url") val avatarUrl: String = "",
    val name: String? = null,
    val bio: String? = null,
    /** Organizations expose "description" instead of "bio". */
    val description: String? = null,
    val company: String? = null,
    val location: String? = null,
    val blog: String? = null,
    val email: String? = null,
    @SerialName("twitter_username") val twitter: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    val type: String = "User",
    @SerialName("public_repos") val publicRepos: Int = 0,
    val followers: Int = 0,
    val following: Int = 0,
    @SerialName("created_at") val createdAt: String? = null,
) {
    val isOrg: Boolean get() = type.equals("Organization", ignoreCase = true)
    val about: String? get() = bio?.takeIf { it.isNotBlank() } ?: description?.takeIf { it.isNotBlank() }
}

@Serializable
data class SocialAccount(val provider: String = "", val url: String = "")

/** The small "actor" object GitHub embeds everywhere (authors, assignees, commit users…). */
@Serializable
data class GhActor(
    val login: String = "",
    @SerialName("avatar_url") val avatarUrl: String = "",
)

@Serializable
data class GhOwner(
    val login: String,
    @SerialName("avatar_url") val avatarUrl: String = "",
    /** "User" or "Organization". */
    val type: String = "User",
)

/** Your membership of one organization. */
@Serializable
data class GhOrgMembership(
    val state: String = "active",
    val role: String = "member",
    val organization: GhUser,
)

// ---------- Repositories ----------

@Serializable
data class GhLicense(val name: String? = null, val key: String? = null)

/** A licence template from GitHub, with [year] / [fullname] placeholders still in its text. */
@Serializable
data class GhLicenseTemplate(val key: String = "", val name: String = "", val body: String = "")

@Serializable
data class GhRepo(
    val id: Long,
    val name: String,
    @SerialName("full_name") val fullName: String,
    val description: String? = null,
    @SerialName("private") val isPrivate: Boolean = false,
    val language: String? = null,
    @SerialName("stargazers_count") val stars: Int = 0,
    @SerialName("forks_count") val forks: Int = 0,
    @SerialName("open_issues_count") val openIssues: Int = 0,
    @SerialName("subscribers_count") val watchers: Int = 0,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("pushed_at") val pushedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("default_branch") val defaultBranch: String = "main",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("clone_url") val cloneUrl: String = "",
    val homepage: String? = null,
    val size: Long = 0,
    val fork: Boolean = false,
    val archived: Boolean = false,
    @SerialName("has_issues") val hasIssues: Boolean = true,
    val topics: List<String> = emptyList(),
    val license: GhLicense? = null,
    val owner: GhOwner,
    @SerialName("has_wiki") val hasWiki: Boolean = true,
    @SerialName("has_projects") val hasProjects: Boolean = true,
    @SerialName("allow_merge_commit") val allowMergeCommit: Boolean = true,
    @SerialName("allow_squash_merge") val allowSquashMerge: Boolean = true,
    @SerialName("allow_rebase_merge") val allowRebaseMerge: Boolean = true,
    @SerialName("delete_branch_on_merge") val deleteBranchOnMerge: Boolean = false,
    val permissions: GhPermissions? = null,
    /** Set on a fork: the repository it was forked from. */
    val parent: GhRepoParent? = null,
) {
    /** Latest of push and metadata change, so lists and detail always agree (ISO-8601 sorts as text). */
    val lastActivity: String? get() = listOfNotNull(pushedAt, updatedAt).maxOrNull()
    /**
     * What the signed-in user may do here. Unknown (null) means NOT allowed, so owner-only controls never show
     * on someone else's repository. [GitHubRepository.repo] fills the permissions in for your own repositories.
     */
    val canWrite: Boolean get() = permissions?.let { it.push || it.admin || it.maintain } ?: false
    val canAdmin: Boolean get() = permissions?.admin ?: false
}

@Serializable
data class GhPermissions(
    val admin: Boolean = false,
    val maintain: Boolean = false,
    val push: Boolean = false,
    val triage: Boolean = false,
    val pull: Boolean = false,
)

@Serializable
data class GhContent(
    val name: String,
    val path: String,
    val type: String,
    val size: Long = 0,
    val sha: String = "",
)

/** Result of opening a file: text, an image, other content in [raw], or nothing when it is [tooLarge] to open. */
class FileResult(
    val text: String?,
    val truncated: Boolean,
    val image: ByteArray? = null,
    val sizeBytes: Long = 0,
    val raw: ByteArray? = null,
    val tooLarge: Boolean = false,
)

@Serializable
data class GhBranch(
    val name: String,
    @SerialName("protected") val isProtected: Boolean = false,
)

@Serializable
data class GhContributor(
    val login: String = "",
    @SerialName("avatar_url") val avatarUrl: String = "",
    val contributions: Int = 0,
)

@Serializable
data class GhTreeEntry(
    val path: String,
    val type: String = "blob",
    val size: Long = 0,
    val sha: String = "",
    val mode: String = "100644",
)

@Serializable
data class GhTree(val tree: List<GhTreeEntry> = emptyList(), val truncated: Boolean = false, val sha: String = "")

// ---------- Commits ----------

@Serializable
data class GhCommitAuthor(
    val name: String? = null,
    val date: String? = null,
)

@Serializable
data class GhCommitDetail(
    val message: String = "",
    val author: GhCommitAuthor? = null,
)

@Serializable
data class GhCommit(
    val sha: String,
    val commit: GhCommitDetail,
    val author: GhActor? = null,
    @SerialName("html_url") val htmlUrl: String = "",
)

@Serializable
data class GhStats(val total: Int = 0, val additions: Int = 0, val deletions: Int = 0)

@Serializable
data class GhFileChange(
    val filename: String,
    val status: String = "modified",
    val additions: Int = 0,
    val deletions: Int = 0,
    val changes: Int = 0,
    val patch: String? = null,
    @SerialName("previous_filename") val previousFilename: String? = null,
)

@Serializable
data class GhCommitFull(
    val sha: String,
    val commit: GhCommitDetail,
    val author: GhActor? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    val stats: GhStats? = null,
    val files: List<GhFileChange> = emptyList(),
)

// ---------- Issues & pull requests ----------

@Serializable
data class GhLabel(val name: String = "", val color: String = "8B8B9A", val description: String? = null)

@Serializable
data class GhPullMarker(@SerialName("merged_at") val mergedAt: String? = null)

@Serializable
data class GhIssue(
    val id: Long = 0,
    val number: Int,
    val title: String = "",
    val state: String = "open",
    val body: String? = null,
    val user: GhActor? = null,
    val labels: List<GhLabel> = emptyList(),
    val comments: Int = 0,
    val locked: Boolean = false,
    val draft: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("closed_at") val closedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("repository_url") val repositoryUrl: String? = null,
    @SerialName("pull_request") val pullRequest: GhPullMarker? = null,
    val assignees: List<GhActor> = emptyList(),
    val reactions: GhReactions? = null,
    @SerialName("state_reason") val stateReason: String? = null,
) {
    val isPull: Boolean get() = pullRequest != null
    val isMerged: Boolean get() = pullRequest?.mergedAt != null
    val isOpen: Boolean get() = state == "open"

    /** "owner/name", taken from the repository URL that search results carry. */
    val repoFullName: String?
        get() = repositoryUrl?.substringAfter("/repos/", "")?.takeIf { it.contains('/') }
}

@Serializable
data class GhComment(
    val id: Long = 0,
    val body: String = "",
    val user: GhActor? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("author_association") val authorAssociation: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("updated_at") val updatedAt: String? = null,
    val reactions: GhReactions? = null,
)

@Serializable
data class GhRepoParent(
    val name: String,
    val owner: GhOwner,
    @SerialName("default_branch") val defaultBranch: String = "main",
)

@Serializable
data class GhRefRepo(@SerialName("full_name") val fullName: String = "")

@Serializable
data class GhRef(
    val ref: String = "",
    val label: String? = null,
    val sha: String? = null,
    val repo: GhRefRepo? = null,
)

@Serializable
data class GhPull(
    /** The GraphQL id. Draft state can only be changed through GraphQL. */
    @SerialName("node_id") val nodeId: String? = null,
    val number: Int = 0,
    val title: String = "",
    val state: String = "open",
    val draft: Boolean = false,
    val merged: Boolean = false,
    @SerialName("merged_at") val mergedAt: String? = null,
    val head: GhRef? = null,
    val base: GhRef? = null,
    val additions: Int = 0,
    val deletions: Int = 0,
    @SerialName("changed_files") val changedFiles: Int = 0,
    val commits: Int = 0,
    @SerialName("review_comments") val reviewComments: Int = 0,
    @SerialName("mergeable_state") val mergeableState: String? = null,
    val mergeable: Boolean? = null,
    val body: String? = null,
) {
    val isMerged: Boolean get() = merged || mergedAt != null
}

@Serializable
data class GhIssueSearch(
    @SerialName("total_count") val totalCount: Int = 0,
    val items: List<GhIssue> = emptyList(),
)

@Serializable
data class GhSearchResult(
    @SerialName("total_count") val totalCount: Int = 0,
    val items: List<GhRepo> = emptyList(),
)

@Serializable
data class GhUserSearch(
    @SerialName("total_count") val totalCount: Int = 0,
    val items: List<GhUser> = emptyList(),
)

@Serializable
data class GhTextMatch(val fragment: String = "")

@Serializable
data class GhCodeItem(
    val name: String = "",
    val path: String,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("text_matches") val textMatches: List<GhTextMatch> = emptyList(),
)

@Serializable
data class GhCodeSearch(
    @SerialName("total_count") val totalCount: Int = 0,
    val items: List<GhCodeItem> = emptyList(),
)

// ---------- Releases & Actions ----------

@Serializable
data class GhAsset(
    val id: Long = 0,
    val name: String = "",
    val size: Long = 0,
    @SerialName("download_count") val downloadCount: Int = 0,
    @SerialName("browser_download_url") val url: String = "",
    /** "uploaded", or "starter" for the empty leftover of an upload that broke off. */
    val state: String = "uploaded",
)

@Serializable
data class GhRelease(
    val id: Long = 0,
    @SerialName("tag_name") val tagName: String = "",
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("target_commitish") val target: String = "",
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    val author: GhActor? = null,
    val assets: List<GhAsset> = emptyList(),
)

@Serializable
data class GhRun(
    val id: Long = 0,
    val name: String? = null,
    @SerialName("display_title") val displayTitle: String? = null,
    val status: String? = null,
    val conclusion: String? = null,
    @SerialName("head_branch") val headBranch: String? = null,
    val event: String = "",
    @SerialName("run_number") val runNumber: Int = 0,
    @SerialName("run_attempt") val runAttempt: Int = 1,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("run_started_at") val runStartedAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    val actor: GhActor? = null,
)

@Serializable
data class GhStep(
    val name: String = "",
    val status: String? = null,
    val conclusion: String? = null,
    val number: Int = 0,
    @SerialName("started_at") val startedAt: String? = null,
    @SerialName("completed_at") val completedAt: String? = null,
)

@Serializable
data class GhJob(
    val id: Long = 0,
    val name: String = "",
    val status: String? = null,
    val conclusion: String? = null,
    @SerialName("started_at") val startedAt: String? = null,
    @SerialName("completed_at") val completedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    val steps: List<GhStep> = emptyList(),
)

@Serializable
data class GhJobs(
    @SerialName("total_count") val totalCount: Int = 0,
    val jobs: List<GhJob> = emptyList(),
)

@Serializable
data class GhRuns(
    @SerialName("total_count") val totalCount: Int = 0,
    @SerialName("workflow_runs") val runs: List<GhRun> = emptyList(),
)

// ---------- Rate limit ----------

@Serializable
data class GhRate(val limit: Int = 0, val remaining: Int = 0, val reset: Long = 0)

@Serializable
data class GhRateResources(val core: GhRate = GhRate(), val search: GhRate = GhRate())

@Serializable
data class GhRateLimit(val resources: GhRateResources = GhRateResources())

// ---------- Auth ----------

@Serializable
data class DeviceCodeResponse(
    @SerialName("device_code") val deviceCode: String,
    @SerialName("user_code") val userCode: String,
    @SerialName("verification_uri") val verificationUri: String,
    @SerialName("expires_in") val expiresIn: Int,
    val interval: Int = 5,
)

@Serializable
data class AccessTokenResponse(
    @SerialName("access_token") val accessToken: String? = null,
    val error: String? = null,
    @SerialName("error_description") val errorDescription: String? = null,
    val interval: Int? = null,
)

// ---------- Request bodies ----------

@Serializable data class NewComment(val body: String)
@Serializable data class NewIssue(val title: String, val body: String? = null)
@Serializable data class IssueState(val state: String)

// ---------- GitHub App access ----------

/** One place (a user or organization) where the GitHub App is installed. */
@Serializable
data class GhInstallation(
    val id: Long,
    val account: GhOwner? = null,
    /** "all" or "selected": whether the app can see every repository of the account or only chosen ones. */
    @SerialName("repository_selection") val repositorySelection: String = "all",
    /** What the app may do on this account, e.g. {"contents": "write", "metadata": "read"}. Empty when GitHub didn't say. */
    val permissions: Map<String, String> = emptyMap(),
)

@Serializable
data class GhInstallations(
    @SerialName("total_count") val totalCount: Int = 0,
    val installations: List<GhInstallation> = emptyList(),
)


// ---------- Write support ----------

@Serializable
data class GhReactions(
    @SerialName("total_count") val total: Int = 0,
    @SerialName("+1") val plusOne: Int = 0,
    @SerialName("-1") val minusOne: Int = 0,
    val laugh: Int = 0,
    val hooray: Int = 0,
    val confused: Int = 0,
    val heart: Int = 0,
    val rocket: Int = 0,
    val eyes: Int = 0,
) {
    fun count(content: String): Int = when (content) {
        "+1" -> plusOne
        "-1" -> minusOne
        "laugh" -> laugh
        "hooray" -> hooray
        "confused" -> confused
        "heart" -> heart
        "rocket" -> rocket
        "eyes" -> eyes
        else -> 0
    }

    fun adjusted(content: String, delta: Int): GhReactions = when (content) {
        "+1" -> copy(plusOne = (plusOne + delta).coerceAtLeast(0), total = (total + delta).coerceAtLeast(0))
        "-1" -> copy(minusOne = (minusOne + delta).coerceAtLeast(0), total = (total + delta).coerceAtLeast(0))
        "laugh" -> copy(laugh = (laugh + delta).coerceAtLeast(0), total = (total + delta).coerceAtLeast(0))
        "hooray" -> copy(hooray = (hooray + delta).coerceAtLeast(0), total = (total + delta).coerceAtLeast(0))
        "confused" -> copy(confused = (confused + delta).coerceAtLeast(0), total = (total + delta).coerceAtLeast(0))
        "heart" -> copy(heart = (heart + delta).coerceAtLeast(0), total = (total + delta).coerceAtLeast(0))
        "rocket" -> copy(rocket = (rocket + delta).coerceAtLeast(0), total = (total + delta).coerceAtLeast(0))
        "eyes" -> copy(eyes = (eyes + delta).coerceAtLeast(0), total = (total + delta).coerceAtLeast(0))
        else -> this
    }
}

@Serializable
data class GhReaction(
    val id: Long = 0,
    val content: String = "",
    val user: GhActor? = null,
)

@Serializable
data class GhCommitRef(
    val sha: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
)

/** What GitHub returns after creating, updating or deleting a file. */
@Serializable
data class GhFileWrite(
    val content: GhContent? = null,
    val commit: GhCommitRef? = null,
)

@Serializable
data class GhGitObject(val sha: String = "")

@Serializable
data class GhGitRef(
    val ref: String = "",
    @SerialName("object") val obj: GhGitObject? = null,
)

@Serializable
data class GhCompare(
    val status: String = "",
    @SerialName("ahead_by") val aheadBy: Int = 0,
    @SerialName("behind_by") val behindBy: Int = 0,
    @SerialName("total_commits") val totalCommits: Int = 0,
    val files: List<GhFileChange> = emptyList(),
)

@Serializable
data class GhReview(
    val id: Long = 0,
    val user: GhActor? = null,
    val body: String? = null,
    /** APPROVED, CHANGES_REQUESTED, COMMENTED, DISMISSED or PENDING. */
    val state: String = "",
    @SerialName("submitted_at") val submittedAt: String? = null,
)

@Serializable
data class GhMergeResult(
    val merged: Boolean = false,
    val message: String? = null,
    val sha: String? = null,
)

@Serializable
data class GhWorkflow(
    val id: Long = 0,
    val name: String = "",
    val path: String = "",
    val state: String = "active",
)

@Serializable
data class GhWorkflows(
    @SerialName("total_count") val totalCount: Int = 0,
    val workflows: List<GhWorkflow> = emptyList(),
)

@Serializable
data class GhGistFile(
    val filename: String = "",
    val language: String? = null,
    val size: Long = 0,
    val content: String? = null,
    val truncated: Boolean = false,
    @SerialName("raw_url") val rawUrl: String = "",
)

@Serializable
data class GhGist(
    val id: String = "",
    val description: String? = null,
    @SerialName("public") val isPublic: Boolean = true,
    @SerialName("html_url") val htmlUrl: String = "",
    val files: Map<String, GhGistFile> = emptyMap(),
    val owner: GhActor? = null,
    val comments: Int = 0,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
) {
    val title: String
        get() = description?.takeIf { it.isNotBlank() } ?: files.keys.firstOrNull() ?: "Untitled gist"
}

// ---------- Actions artifacts ----------

@Serializable
data class GhArtifact(
    val id: Long = 0,
    val name: String = "",
    @SerialName("size_in_bytes") val size: Long = 0,
    val expired: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class GhArtifacts(val artifacts: List<GhArtifact> = emptyList())
