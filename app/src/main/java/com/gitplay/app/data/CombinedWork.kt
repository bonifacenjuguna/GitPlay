package com.gitplay.app.data

/** Why an item is on the combined Home: somebody asked for your review, or it was assigned to you. */
enum class CombinedKind { REVIEW, ASSIGNED }

/**
 * One row of the combined Home. [mark] says where it came from: GH, GL, BB or AZ. [account] is the sign-in it came
 * from ("github" for GitHub), so rows of two accounts on the same platform stay apart.
 */
data class CombinedItem(
    val mark: String, val account: String, val kind: CombinedKind,
    val repo: String, val number: String, val title: String, val url: String,
)

/** The color of a platform's mark; GitHub has no entry in [Provider], so it is set here. */
fun markColor(mark: String): Long = Provider.entries.firstOrNull { it.mark == mark }?.color ?: 0xFF57606A

/** Reviews first (somebody is waiting on you), then assigned items; each group keeps the order its platform gave. */
fun orderCombined(items: List<CombinedItem>): List<CombinedItem> =
    items.distinctBy { listOf(it.account, it.kind, it.repo, it.number, it.title) }
        .sortedBy { if (it.kind == CombinedKind.REVIEW) 0 else 1 }

/** The web page of an issue or work item (pull and merge requests use the host's own link). */
fun assignedItemUrl(account: ProviderAccount, repo: HostRepo?, number: String): String = when (account.provider) {
    Provider.GitLab -> if (repo != null && repo.path.isNotBlank()) "${account.webBase}/${repo.path}/-/issues/$number" else account.webBase
    Provider.Azure -> repo?.id?.substringBefore('/')?.takeIf { it.isNotBlank() }?.let { "${account.webBase}/$it/_workitems/edit/$number" } ?: account.webBase
    Provider.Bitbucket -> account.webBase
}
