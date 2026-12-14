package com.gitplay.app.data

/**
 * Knows which OAuth permissions ("scopes") this sign-in has and which ones GitPlay wants, so a missing one is
 * found and approved on purpose instead of surfacing later as an empty screen or a failed request.
 * Pure Kotlin, so it can be tested.
 */
object OAuthScopes {
    data class Need(val scope: String, val title: String, val unlocks: String)

    private val INFO = mapOf(
        "repo" to Need("repo", "Repositories (public and private)", "read and change your repositories"),
        "workflow" to Need("workflow", "Workflow files", "edit GitHub Actions workflow files"),
        "gist" to Need("gist", "Gists (read and write)", "create and edit gists"),
        "write:org" to Need("write:org", "Organizations and teams (read and write)", "list your organizations and their teams"),
        "admin:org" to Need("admin:org", "Organization administration", "invite and remove people, manage teams and edit organization settings"),
        "read:org" to Need("read:org", "Organizations and teams (read-only)", "list your organizations"),
        "user" to Need("user", "Personal user data", "edit your profile, follow and block people"),
        "delete_repo" to Need("delete_repo", "Delete repositories", "delete repositories"),
        "project" to Need("project", "Projects", "open and manage project boards"),
    )

    fun need(scope: String): Need = INFO[scope] ?: Need(scope, scope, "use this feature")

    /** A bigger permission includes these smaller ones. */
    private val IMPLIED = mapOf(
        "admin:org" to setOf("write:org", "read:org"),
        "write:org" to setOf("read:org"),
        "repo" to setOf("public_repo", "repo:status", "repo_deployment", "repo:invite", "security_events"),
        "user" to setOf("read:user", "user:email", "user:follow"),
        "project" to setOf("read:project"),
        "admin:repo_hook" to setOf("write:repo_hook", "read:repo_hook"),
        "write:repo_hook" to setOf("read:repo_hook"),
        "admin:public_key" to setOf("write:public_key", "read:public_key"),
        "write:public_key" to setOf("read:public_key"),
        "write:discussion" to setOf("read:discussion"),
    )

    /** The X-OAuth-Scopes header as a set. Null when GitHub sent none (a GitHub App token), empty for an OAuth token with no scopes. */
    fun parse(header: String?): Set<String>? =
        header?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()

    fun covers(granted: Set<String>, scope: String): Boolean =
        scope in granted || granted.any { scope in (IMPLIED[it] ?: emptySet()) }

    /** The wanted permissions that this sign-in doesn't have. */
    fun missing(granted: Set<String>, wanted: Collection<String>): List<Need> =
        wanted.distinct().filterNot { covers(granted, it) }.map(::need)

    /**
     * For a 403 or 404: GitHub says which scopes would have allowed the request (any one is enough). When this
     * sign-in has none of them, say which permission to approve. Null when the scopes aren't the problem.
     */
    fun explain(granted: Set<String>, accepted: Set<String>): String? {
        if (accepted.isEmpty() || accepted.any { covers(granted, it) }) return null
        val pick = accepted.firstOrNull { it in INFO } ?: accepted.first()
        return "This needs the “${need(pick).title}” permission, which this sign-in doesn’t have. " +
            "Approve it from the banner on the Repositories tab, or sign in again."
    }
}
