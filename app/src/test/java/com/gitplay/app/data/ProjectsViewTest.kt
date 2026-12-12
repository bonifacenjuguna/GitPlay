package com.gitplay.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectsViewTest {
    private fun p(id: String, title: String, number: Int, items: Int, closed: Boolean = false, isPublic: Boolean = true, at: String? = null, desc: String? = null) =
        ProjectSummary(id, number, title, desc, closed, isPublic, "https://github.com/users/a/projects/$number", at, items, "a")

    private val list = listOf(
        p("1", "Roadmap", 1, 12, at = "2026-12-01T10:00:00Z"),
        p("2", "bugs", 2, 40, closed = true, at = "2026-12-05T10:00:00Z", desc = "Triage board"),
        p("3", "Ideas", 3, 3, isPublic = false, at = "2026-11-20T10:00:00Z"),
    )

    @Test fun stateFilter() {
        assertEquals(listOf("1", "3"), filterProjects(list, ProjectState.OPEN, "").map { it.id })
        assertEquals(listOf("2"), filterProjects(list, ProjectState.CLOSED, "").map { it.id })
        assertEquals(3, filterProjects(list, ProjectState.ALL, "").size)
    }

    @Test fun searchLooksAtTitleAndDescription() {
        assertEquals(listOf("2"), filterProjects(list, ProjectState.ALL, "triage").map { it.id })
        assertEquals(listOf("3"), filterProjects(list, ProjectState.ALL, " IDEAS ").map { it.id })
    }

    @Test fun privateAndPinnedFilters() {
        assertEquals(listOf("3"), filterProjects(list, ProjectState.ALL, "", privateOnly = true).map { it.id })
        assertEquals(listOf("2"), filterProjects(list, ProjectState.ALL, "", pinnedOnly = true, pinned = setOf("2")).map { it.id })
    }

    @Test fun sorting() {
        assertEquals(listOf("2", "1", "3"), orderProjects(list, ProjectSort.UPDATED, emptySet()).map { it.id })
        assertEquals(listOf("2", "3", "1"), orderProjects(list, ProjectSort.NAME, emptySet()).map { it.id })
        assertEquals(listOf("2", "1", "3"), orderProjects(list, ProjectSort.ITEMS, emptySet()).map { it.id })
        assertEquals(listOf("3", "2", "1"), orderProjects(list, ProjectSort.NEWEST, emptySet()).map { it.id })
    }

    @Test fun pinnedGoFirstAndKeepTheChosenOrder() {
        assertEquals(listOf("3", "2", "1"), orderProjects(list, ProjectSort.UPDATED, setOf("3")).map { it.id })
        assertEquals(listOf("3", "1", "2"), orderProjects(list, ProjectSort.NAME, setOf("1", "3")).map { it.id })
    }

    @Test fun counts() {
        val overview = ProjectsOverview(listOf(ProjectOwnerGroup("a", "", false, list)), needsAccess = false, login = "a")
        assertEquals(ProjectCounts(open = 2, closed = 1, items = 55), countProjects(overview))
    }
}
