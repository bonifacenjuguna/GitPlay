package com.gitplay.app.data

import com.gitplay.app.data.model.GhActor
import com.gitplay.app.data.model.GhOrgInvite
import com.gitplay.app.data.model.GhUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OrgLogicTest {
    @Test fun usernamesAndEmailsAreTold() {
        assertEquals(Invitee.Username("octocat"), parseInvitee("  @octocat "))
        assertEquals(Invitee.Email("dev@example.com"), parseInvitee("dev@example.com"))
        assertNull(parseInvitee(""))
        assertNull(parseInvitee("two words"))
        assertNull(parseInvitee("not@email"))
        assertNull(parseInvitee("-leading"))
    }

    private fun member(login: String, owner: Boolean) = OrgMember(GhUser(login = login), owner)

    @Test fun ownersComeFirstThenByName() {
        val all = listOf(member("zed", false), member("amy", false), member("bob", true))
        assertEquals(listOf("bob", "amy", "zed"), arrangeMembers(all, "", MemberFilter.ALL).map { it.user.login })
    }

    @Test fun filtersAndSearch() {
        val all = listOf(member("zed", false), member("amy", false), member("bob", true))
        assertEquals(listOf("bob"), arrangeMembers(all, "", MemberFilter.OWNERS).map { it.user.login })
        assertEquals(listOf("amy", "zed"), arrangeMembers(all, "", MemberFilter.MEMBERS).map { it.user.login })
        assertEquals(listOf("amy"), arrangeMembers(all, "@AM", MemberFilter.ALL).map { it.user.login })
    }

    @Test fun teamSlugsLookLikeGitHubsOwn() {
        assertEquals("front-end-team", teamSlug("  Front End  Team! "))
        assertEquals("", teamSlug("!!!"))
    }

    @Test fun inviteSummaryNamesRoleDateAndSender() {
        val invite = GhOrgInvite(id = 1, login = "amy", role = "admin", createdAt = "2026-12-14T10:00:00Z", inviter = GhActor(login = "bob"))
        assertEquals("Owner · sent 2026-12-14 · by bob", inviteSummary(invite))
        assertEquals("Member", inviteSummary(GhOrgInvite(id = 2, email = "a@b.co")))
    }
}
