package com.gitplay.app.data

import com.gitplay.app.data.model.GhInstallation

/**
 * What the signed-in account's GitHub App installations currently allow. Refreshed every time Home loads
 * (null = not checked yet, or the sign-in isn't a GitHub App). Read by [AccessDiagnosis] so that an error far from
 * Home ("404 on a repository") can still say whether the problem is repository access, a missing permission, or both.
 */
object AccessSnapshot {
    @Volatile
    var installs: List<GhInstallation>? = null
}

enum class DenialKind {
    /** The token is no longer valid. */
    SESSION,

    /** The organization requires SAML single sign-on for tokens. */
    SSO,
    RATE_LIMIT,

    /** The GitHub App isn't installed on the owner of the repository at all. */
    NOT_INSTALLED,

    /** Installed, but only on selected repositories and this one isn't among them. */
    REPO_NOT_SHARED,

    /** Installed on the owner, but the app lacks (or hasn't been granted) a permission this action needs. */
    PERMISSION,

    /** Both of the above. */
    BOTH,

    /** GitPlay's side looks fine; the signed-in GitHub account itself probably can't do this. */
    NO_ACCESS,
}

data class Denial(val kind: DenialKind, val message: String)

/**
 * Turns a 401 / 403 / 404 from GitHub into something a person can act on.
 *
 * GitHub tells us two useful things: the URL (which repository), and on 403/404 the header
 * `X-Accepted-GitHub-Permissions` (which permission the endpoint needs). Compared with the installations from
 * `GET /user/installations` (where the app is installed, "all" or "selected" repositories, and the permissions
 * granted there) that separates "repo not shared" from "permission missing".
 */
object AccessDiagnosis {

    private val NAMES = mapOf(
        "contents" to "Contents",
        "metadata" to "Metadata",
        "pull_requests" to "Pull requests",
        "issues" to "Issues",
        "actions" to "Actions",
        "workflows" to "Workflows",
        "administration" to "Administration",
        "organization_projects" to "Organization projects",
        "members" to "Members",
        "gists" to "Gists",
        "statuses" to "Commit statuses",
        "checks" to "Checks",
        "pages" to "Pages",
    )

    fun permissionName(key: String): String =
        NAMES[key] ?: key.replace('_', ' ').replaceFirstChar { it.uppercase() }

    fun levelName(level: String): String = when (level) {
        "read" -> "read-only"
        "write" -> "read and write"
        "admin" -> "admin"
        else -> level
    }

    /** read < write < admin; a missing permission is 0. */
    fun rank(level: String?): Int = when (level) {
        "read" -> 1
        "write" -> 2
        "admin" -> 3
        else -> 0
    }

    /** "contents=read; metadata=read" -> [(contents, read), (metadata, read)]. Any one of them is enough. */
    fun parseNeeded(header: String?): List<Pair<String, String>> =
        header.orEmpty().split(';', ',').mapNotNull { part ->
            val bits = part.trim().split('=', limit = 2)
            if (bits.size == 2 && bits[0].isNotBlank()) bits[0].trim() to bits[1].trim() else null
        }

    /**
     * @param path the request path, e.g. "/repos/octo/hello/contents/README.md"
     * @param detail GitHub's own "message" field, when there was one
     * @param header response header lookup (case-insensitive)
     */
    fun explain(
        code: Int,
        path: String,
        detail: String?,
        installs: List<GhInstallation>? = AccessSnapshot.installs,
        header: (String) -> String?,
    ): Denial? {
        if (code == 401) return Denial(DenialKind.SESSION, "Your session expired. Sign in again.")
        if (code != 403 && code != 404) return null

        if (code == 403 && header("x-github-sso") != null) {
            return Denial(
                DenialKind.SSO,
                "This organization requires SAML single sign-on. Authorize GitPlay for it on GitHub " +
                    "(Settings › Applications), then try again.",
            )
        }
        if (code == 403 && (detail?.contains("rate limit", ignoreCase = true) == true || header("x-ratelimit-remaining") == "0")) {
            return Denial(DenialKind.RATE_LIMIT, "GitHub rate limit reached. Try again in a few minutes.")
        }

        val segs = path.trim('/').split('/')
        val owner = if (segs.size >= 3 && segs[0] == "repos") segs[1] else null
        val repo = if (owner != null) segs[2] else null
        val needed = parseNeeded(header("x-accepted-github-permissions"))
        val inst = if (owner != null) installs?.firstOrNull { it.account?.login.equals(owner, ignoreCase = true) } else null
        val where = if (owner != null) "@$owner" else "this account"
        val what = repo ?: "it"

        val reasons = mutableListOf<String>()
        var repoProblem = false
        var permProblem = false

        if (installs != null && owner != null && inst == null) {
            repoProblem = true
            reasons += "Repository access: GitPlay isn’t installed on $where, so it can’t see $what."
        } else if (inst != null && inst.repositorySelection == "selected" && code == 404) {
            repoProblem = true
            reasons += "Repository access: only selected repositories are shared on $where, and $what may not be one of them."
        }

        val wanted = needed.joinToString(" or ") { (k, l) -> "${permissionName(k)} (${levelName(l)})" }
        if (inst != null && needed.isNotEmpty() && inst.permissions.isNotEmpty()) {
            val satisfied = needed.any { (k, l) -> rank(inst.permissions[k]) >= rank(l) }
            if (!satisfied) {
                permProblem = true
                val has = needed.map { it.first }.distinct().joinToString(", ") { k ->
                    "${permissionName(k)}: ${inst.permissions[k]?.let(::levelName) ?: "none"}"
                }
                reasons += "Permission: GitPlay needs $wanted on $where, and has $has."
            }
        }

        val kind = when {
            repoProblem && permProblem -> DenialKind.BOTH
            repoProblem -> if (inst == null) DenialKind.NOT_INSTALLED else DenialKind.REPO_NOT_SHARED
            permProblem -> DenialKind.PERMISSION
            else -> DenialKind.NO_ACCESS
        }

        val fixRepo = "Choose repositories on GitHub (Manage repository access) and add it."
        val fixPerm = "Approve GitPlay’s permissions on GitHub (Settings › Applications), then sign out and back in."
        val message = when (kind) {
            DenialKind.BOTH -> "Two things are blocking this.\n" + reasons.joinToString("\n") + "\n\n$fixRepo\n$fixPerm"
            DenialKind.NOT_INSTALLED, DenialKind.REPO_NOT_SHARED -> reasons.joinToString("\n") + "\n\n$fixRepo"
            DenialKind.PERMISSION -> reasons.joinToString("\n") + "\n\n$fixPerm"
            else -> buildString {
                append(
                    if (code == 404) "Not found. It may not exist, or your GitHub account can’t see it."
                    else "Access denied. Your GitHub account may not be allowed to do that${if (repo != null) " on $repo" else ""}.",
                )
                // Without the installation list we can still tell which permission the action needs.
                if (installs == null && needed.isNotEmpty()) append(" This action needs the $wanted permission.")
                if (!detail.isNullOrBlank() && !detail.contains("not accessible by integration", ignoreCase = true)) append(" GitHub says: $detail")
            }
        }
        return Denial(kind, message)
    }
}
