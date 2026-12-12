package com.gitplay.app.data

import com.gitplay.app.data.model.GhGist
import com.gitplay.app.data.model.GhUser

/** Ordering and filtering for Gists, Organizations and a project board. Pure, so it can be tested without a screen. */

enum class GistSort(val label: String) {
    UPDATED("Recently updated"), CREATED("Newest"), NAME("Name A–Z"), FILES("Most files")
}

enum class GistFilter(val label: String) { ALL("All"), PINNED("Pinned"), PUBLIC("Public"), SECRET("Secret") }

/** Pinned gists stay on top, in every order. */
fun arrangeGists(gists: List<GhGist>, query: String, filter: GistFilter, sort: GistSort, pinned: List<String>): List<GhGist> {
    val q = query.trim()
    val kept = gists.filter { g ->
        val wanted = when (filter) {
            GistFilter.ALL -> true
            GistFilter.PINNED -> g.id in pinned
            GistFilter.PUBLIC -> g.isPublic
            GistFilter.SECRET -> !g.isPublic
        }
        wanted && (q.isEmpty() || g.title.contains(q, true) || g.files.keys.any { it.contains(q, true) })
    }
    val sorted = when (sort) {
        GistSort.UPDATED -> kept.sortedByDescending { it.updatedAt.orEmpty() }
        GistSort.CREATED -> kept.sortedByDescending { it.createdAt.orEmpty() }
        GistSort.NAME -> kept.sortedBy { it.title.lowercase() }
        GistSort.FILES -> kept.sortedByDescending { it.files.size }
    }
    return sorted.sortedByDescending { it.id in pinned }
}

enum class OrgSort(val label: String) { GITHUB("GitHub’s order"), NAME("Name A–Z"), NAME_REVERSED("Name Z–A") }

fun arrangeOrgs(orgs: List<GhUser>, query: String, sort: OrgSort, pinned: List<String>): List<GhUser> {
    val q = query.trim()
    val kept = orgs.filter { q.isEmpty() || it.login.contains(q, true) || it.about?.contains(q, true) == true }
    val sorted = when (sort) {
        OrgSort.GITHUB -> kept
        OrgSort.NAME -> kept.sortedBy { it.login.lowercase() }
        OrgSort.NAME_REVERSED -> kept.sortedByDescending { it.login.lowercase() }
    }
    return sorted.sortedByDescending { it.login in pinned }
}

enum class BoardSort(val label: String) { PROJECT("Project order"), TITLE("Title A–Z"), NUMBER("Highest number") }

/** The cards a board shows: optionally without closed and merged ones, in the chosen order. */
fun arrangeCards(items: List<ProjectItem>, sort: BoardSort, hideDone: Boolean): List<ProjectItem> {
    val kept = if (hideDone) items.filterNot { it.state == "CLOSED" || it.state == "MERGED" } else items
    return when (sort) {
        BoardSort.PROJECT -> kept
        BoardSort.TITLE -> kept.sortedBy { it.title.lowercase() }
        BoardSort.NUMBER -> kept.sortedByDescending { it.number ?: -1 }
    }
}
