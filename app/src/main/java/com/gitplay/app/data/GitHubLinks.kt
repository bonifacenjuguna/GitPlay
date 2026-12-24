package com.gitplay.app.data

/** Turns a pasted GitHub address into the place it points at. Pure, so it can be unit-tested. */
object GitHubLinks {
    private val ADDRESS = Regex("^(?:(?:https?|ssh)://)?(?:git@)?(?:www\\.)?github\\.com(?::(?!\\d)|/)(.+)$", RegexOption.IGNORE_CASE)
    private val NAME = Regex("[A-Za-z0-9._-]+")
    private val RESERVED = setOf(
        "about", "apps", "collections", "explore", "features", "login", "marketplace", "new", "notifications",
        "orgs", "pricing", "search", "settings", "sponsors", "topics", "trending",
    )

    fun parse(text: String): DeepLink? {
        val path = ADDRESS.find(text.trim())?.groupValues?.get(1) ?: return null
        val seg = path.substringBefore('?').substringBefore('#').split('/').filter { it.isNotEmpty() }
        val owner = seg.getOrNull(0)?.takeIf { it.matches(NAME) && it.lowercase() !in RESERVED } ?: return null
        val repo = seg.getOrNull(1)?.removeSuffix(".git") ?: return DeepLink.User(owner)
        if (!repo.matches(NAME)) return null
        val number = seg.getOrNull(3)?.toIntOrNull()
        val run = if (seg.getOrNull(2) == "actions" && seg.getOrNull(3) == "runs") seg.getOrNull(4)?.toLongOrNull() else null
        return when {
            run != null -> DeepLink.Run(owner, repo, run)
            seg.getOrNull(2) in setOf("issues", "pull") && number != null -> DeepLink.Thread(owner, repo, number)
            seg.getOrNull(2) == "commit" && seg.getOrNull(3) != null -> DeepLink.Commit(owner, repo, seg[3])
            else -> DeepLink.Repo(owner, repo)
        }
    }

    fun describe(link: DeepLink): String = when (link) {
        is DeepLink.Repo -> "${link.owner}/${link.name}"
        is DeepLink.User -> link.login
        is DeepLink.Thread -> "${link.owner}/${link.name} #${link.number}"
        is DeepLink.Commit -> "commit ${link.sha.take(7)} in ${link.owner}/${link.name}"
        is DeepLink.Run -> "a workflow run in ${link.owner}/${link.name}"
        is DeepLink.Go -> ""
    }
}
