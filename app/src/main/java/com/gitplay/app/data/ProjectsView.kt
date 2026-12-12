package com.gitplay.app.data

/** Which projects the list shows by state. */
enum class ProjectState(val label: String) { OPEN("Open"), CLOSED("Closed"), ALL("All") }

/** How the Projects list is ordered. Pinned projects always come first. */
enum class ProjectSort(val label: String) {
    UPDATED("Recently updated"), NAME("Name A–Z"), ITEMS("Most items"), NEWEST("Newest created")
}

/** Narrow the list: state, private only, pinned only, and the search text (title or description). */
fun filterProjects(
    projects: List<ProjectSummary>,
    state: ProjectState,
    query: String,
    privateOnly: Boolean = false,
    pinnedOnly: Boolean = false,
    pinned: Set<String> = emptySet(),
): List<ProjectSummary> {
    val q = query.trim()
    return projects.filter { p ->
        (state == ProjectState.ALL || (state == ProjectState.OPEN) == !p.closed) &&
            (!privateOnly || !p.isPublic) &&
            (!pinnedOnly || p.id in pinned) &&
            (q.isEmpty() || p.title.contains(q, true) || (p.description?.contains(q, true) == true))
    }
}

fun orderProjects(projects: List<ProjectSummary>, sort: ProjectSort, pinned: Set<String>): List<ProjectSummary> {
    val sorted = when (sort) {
        ProjectSort.UPDATED -> projects.sortedByDescending { it.updatedAt ?: "" }
        ProjectSort.NAME -> projects.sortedBy { it.title.lowercase() }
        ProjectSort.ITEMS -> projects.sortedByDescending { it.itemCount }
        ProjectSort.NEWEST -> projects.sortedByDescending { it.number }
    }
    // A stable split keeps the chosen order inside each half.
    return sorted.filter { it.id in pinned } + sorted.filter { it.id !in pinned }
}

/** Open and closed counts and the number of cards, for the line under the title. */
data class ProjectCounts(val open: Int, val closed: Int, val items: Int)

fun countProjects(overview: ProjectsOverview): ProjectCounts {
    val all = overview.groups.flatMap { it.projects }
    return ProjectCounts(all.count { !it.closed }, all.count { it.closed }, all.sumOf { it.itemCount })
}
