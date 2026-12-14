package com.gitplay.app.data

import com.gitplay.app.data.model.GhOwner
import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhRun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SpacesTest {
    private fun repo(id: Long, owner: String, name: String = "r$id", pushed: String? = null, branch: String = "main") =
        GhRepo(id = id, name = name, fullName = "$owner/$name", pushedAt = pushed, defaultBranch = branch, owner = GhOwner(login = owner))

    // ----- scoping -----

    @Test fun issueQueryGetsTheOrganizationOnlyInAnOrgSpace() {
        assertEquals("is:pr assignee:@me", scopeIssueQuery("is:pr assignee:@me", Space.Personal))
        assertEquals("is:pr assignee:@me org:acme", scopeIssueQuery("is:pr assignee:@me", Space.Org("acme")))
        assertEquals("org:acme", scopeIssueQuery("", Space.Org("acme")))
        assertEquals("kotlin org:acme", scopeRepoSearch("  kotlin ", Space.Org("acme")))
    }

    @Test fun anUnsafeLoginIsRejectedNotEscaped() {
        assertThrows(IllegalArgumentException::class.java) { scopeIssueQuery("is:pr", Space.Org("acme is:private")) }
        assertThrows(IllegalArgumentException::class.java) { scopeIssueQuery("is:pr", Space.Org("")) }
        assertFalse(validOrgLogin("-lead"))
        assertFalse(validOrgLogin("a".repeat(40)))
        assertTrue(validOrgLogin("Savah-Labs"))
        assertEquals(Space.Personal, Space.fromKey("bad login"))
    }

    @Test fun keysRoundTrip() {
        assertEquals("", Space.Personal.key())
        assertEquals("savah-labs", Space.Org("Savah-Labs").key())
        assertEquals(Space.Org("savah-labs"), Space.fromKey("Savah-Labs"))
        assertEquals(Space.Personal, Space.fromKey(""))
        assertEquals(Space.Personal, Space.fromKey(null))
    }

    @Test fun filterReposIsCaseInsensitiveAndKeepsOrder() {
        val all = listOf(repo(1, "Acme"), repo(2, "me"), repo(3, "acme"), repo(4, "other"))
        assertEquals(listOf(1L, 3L), filterRepos(all, Space.Org("ACME")).map { it.id })
        assertEquals(all, filterRepos(all, Space.Personal))
    }

    @Test fun mergeDedupesByIdAndSortsByPush() {
        val a = listOf(repo(1, "acme", pushed = "2026-12-01T00:00:00Z"), repo(2, "acme", pushed = "2026-12-03T00:00:00Z"))
        val b = listOf(repo(2, "acme", name = "renamed", pushed = "2026-12-09T00:00:00Z"), repo(3, "acme", pushed = "2026-12-05T00:00:00Z"))
        val merged = mergeRepos(a, b)
        assertEquals(listOf(3L, 2L, 1L), merged.map { it.id })
        assertEquals("r2", merged.first { it.id == 2L }.name) // the first list's copy wins
    }

    // ----- resolution -----

    @Test fun resolveKeepsAnOrgThatIsStillThere() {
        assertEquals(Resolution(Space.Org("acme")), resolveSpace(Space.Org("acme"), listOf("Acme", "other")))
    }

    @Test fun resolveFallsBackOnlyWhenTheListLoadedWithoutTheOrg() {
        val r = resolveSpace(Space.Org("acme"), listOf("other"))
        assertEquals(Space.Personal, r.space)
        assertEquals("acme", r.left)
        assertEquals(Resolution(Space.Org("acme")), resolveSpace(Space.Org("acme"), null)) // still loading: never flip
        assertEquals(Resolution(Space.Personal), resolveSpace(Space.Personal, listOf("x")))
    }

    // ----- switcher order -----

    @Test fun switcherOrderIsPinnedThenRecentThenAlphabetical() {
        fun o(l: String) = SpaceOrg(l)
        val orgs = listOf(o("zeta"), o("alpha"), o("Mike"), o("beta"), o("omega"))
        val ordered = orderSpaces(orgs, pinned = listOf("omega", "zeta"), recents = listOf("beta", "mike", "zeta")).map { it.login }
        assertEquals(listOf("omega", "zeta", "beta", "Mike", "alpha"), ordered)
        assertEquals(listOf("alpha", "beta"), orderSpaces(listOf(o("beta"), o("alpha")), emptyList(), emptyList()).map { it.login })
    }

    // ----- accent colour -----

    @Test fun accentIsDeterministic() {
        assertEquals(accentFor("savah-labs", true), accentFor("Savah-Labs", true))
        assertEquals(accentHue("x"), accentHue("X"))
        assertTrue(accentHue("anything") in 0..359)
    }

    @Test fun accentRingHasAtLeastThreeToOneContrastInBothThemes() {
        val white = 0xFFFFFFFF.toInt()
        val nearBlack = 0xFF121212.toInt()
        for (i in 0 until 500) {
            val login = "org-$i-${i * 7919 % 1000}"
            val dark = accentFor(login, dark = true)
            val light = accentFor(login, dark = false)
            assertTrue("dark $login", contrastRatio(dark.argb, nearBlack) >= ACCENT_MIN_CONTRAST)
            assertTrue("light $login", contrastRatio(light.argb, white) >= ACCENT_MIN_CONTRAST)
        }
    }

    @Test fun contrastOfBlackOnWhiteIsTwentyOne() {
        assertEquals(21.0, contrastRatio(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        assertEquals(1.0, contrastRatio(0xFF777777.toInt(), 0xFF777777.toInt()), 0.001)
    }

    // ----- Pulse: needs attention -----

    private fun failed(id: Long, repoName: String, at: String, branch: String = "main", default: String = "main") =
        FailedRun(repo(id, "acme", repoName, branch = default), GhRun(id = id, headBranch = branch, updatedAt = at, displayTitle = "CI $repoName"))

    @Test fun attentionKeepsThreeNewestRecentDefaultBranchFailures() {
        val now = java.time.Instant.parse("2026-12-14T12:00:00Z").toEpochMilli()
        val runs = listOf(
            failed(1, "a", "2026-12-14T10:00:00Z"),
            failed(2, "b", "2026-12-14T11:00:00Z"),
            failed(3, "c", "2026-12-14T09:00:00Z"),
            failed(4, "d", "2026-12-14T11:30:00Z"),
            failed(5, "old", "2026-12-12T11:00:00Z"),
            failed(6, "feature", "2026-12-14T11:45:00Z", branch = "wip"),
        )
        val rows = attentionRows(runs, now)
        assertEquals(listOf("d", "b", "a"), rows.map { it.name })
        assertEquals("CI d", rows.first().title)
    }

    @Test fun attentionIgnoresRunsWithoutADate() {
        val now = java.time.Instant.parse("2026-12-14T12:00:00Z").toEpochMilli()
        val run = FailedRun(repo(1, "acme"), GhRun(id = 1, headBranch = "main"))
        assertTrue(attentionRows(listOf(run), now).isEmpty())
    }

    @Test fun agoTextIsShort() {
        assertEquals("just now", agoText(1_000, 1_000))
        assertEquals("5m ago", agoText(0, 5 * 60_000L))
        assertEquals("2h ago", agoText(0, 2 * 3_600_000L))
        assertEquals("3d ago", agoText(0, 3 * 86_400_000L))
    }

    // ----- Link header -----

    @Test fun lastPageIsReadFromTheLinkHeader() {
        val link = "<https://api.github.com/orgs/acme/members?per_page=1&page=2>; rel=\"next\", " +
            "<https://api.github.com/orgs/acme/members?per_page=1&page=12>; rel=\"last\""
        assertEquals(12, lastPageFromLink(link))
        assertNull(lastPageFromLink(null))
        assertNull(lastPageFromLink(""))
        assertNull(lastPageFromLink("garbage"))
        assertNull(lastPageFromLink("<https://x/y?page=abc>; rel=\"last\""))
        assertNull(lastPageFromLink("<https://x/y?page=2>; rel=\"next\""))
    }

    // ----- small helpers -----

    @Test fun throttleAllowsTheFirstCallAndWaitsAfterwards() {
        assertTrue(throttleElapsed(0, 1_000, 60_000))
        assertFalse(throttleElapsed(1_000, 30_000, 60_000))
        assertTrue(throttleElapsed(1_000, 61_000, 60_000))
        assertTrue(throttleElapsed(90_000, 1_000, 60_000)) // clock went backwards
    }

    @Test fun badgeIsReviewsPlusAssigned() {
        assertNull(switcherBadge(null, null))
        assertEquals(5, switcherBadge(2, 3))
        assertEquals(3, switcherBadge(null, 3))
    }

    @Test fun orgCacheRoundTripsAndSurvivesGarbage() {
        val list = listOf(SpaceOrg("acme", "https://a/1", "admin"), SpaceOrg("beta"))
        val back = decodeOrgCache(encodeOrgCache(list))
        assertEquals(list, back)
        assertEquals("Owner", back.first().roleLabel)
        assertNull(back.last().roleLabel)
        assertTrue(decodeOrgCache("not json").isEmpty())
        assertTrue(decodeOrgCache(null).isEmpty())
        assertNotNull(leftSpaceNotice("acme"))
        assertEquals("You’re no longer in acme. Switched back to Personal.", leftSpaceNotice("acme"))
    }
}
