package com.gitplay.app.data

import com.gitplay.app.data.model.GhGist
import com.gitplay.app.data.model.GhUser
import org.junit.Assert.assertEquals
import org.junit.Test

class ThinPagesViewTest {
    private val gists = listOf(
        GhGist(id = "a", description = "Zeta", isPublic = true, updatedAt = "2026-01-02"),
        GhGist(id = "b", description = "alpha", isPublic = false, updatedAt = "2026-01-03"),
        GhGist(id = "c", description = "Mid", isPublic = true, updatedAt = "2026-01-01"),
    )

    @Test fun pinnedGistsStayOnTop() {
        val shown = arrangeGists(gists, "", GistFilter.ALL, GistSort.NAME, listOf("c"))
        assertEquals(listOf("c", "b", "a"), shown.map { it.id })
    }

    @Test fun secretFilterAndSearch() {
        assertEquals(listOf("b"), arrangeGists(gists, "", GistFilter.SECRET, GistSort.UPDATED, emptyList()).map { it.id })
        assertEquals(listOf("a"), arrangeGists(gists, "zet", GistFilter.ALL, GistSort.UPDATED, emptyList()).map { it.id })
    }

    @Test fun organizationsSortByName() {
        val orgs = listOf(GhUser(login = "zed"), GhUser(login = "Acme"))
        assertEquals(listOf("Acme", "zed"), arrangeOrgs(orgs, "", OrgSort.NAME, emptyList()).map { it.login })
    }

    @Test fun boardCanHideFinishedCards() {
        fun card(id: String, state: String?) =
            ProjectItem(id, ItemKind.ISSUE, id, 1, null, null, state, false, null, emptyList(), emptyList(), emptyMap())
        val cards = listOf(card("open", "OPEN"), card("done", "CLOSED"), card("merged", "MERGED"), card("draft", null))
        assertEquals(listOf("open", "draft"), arrangeCards(cards, BoardSort.PROJECT, true).map { it.id })
    }
}
