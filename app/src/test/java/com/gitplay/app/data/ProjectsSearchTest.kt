package com.gitplay.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectsSearchTest {
    @Test fun blankTextListsYourActivity() {
        assertEquals("involves:ada is:open sort:updated-desc", candidateQuery("", "ada", CandidateFilter.ALL))
    }

    @Test fun typedTextIsPassedThroughAndOnlyOpenByDefault() {
        assertEquals("login bug repo:a/b is:open sort:updated-desc", candidateQuery("  login bug repo:a/b ", "ada", CandidateFilter.ALL))
    }

    @Test fun anExplicitStateIsRespected() {
        val q = candidateQuery("is:closed crash", "ada", CandidateFilter.ALL)
        assertFalse(q.contains("is:open"))
        assertTrue(q.startsWith("is:closed crash"))
        assertFalse(candidateQuery("IS:MERGED x", null, CandidateFilter.ALL).contains("is:open"))
    }

    @Test fun filtersAddTheirQualifier() {
        assertTrue(candidateQuery("x", null, CandidateFilter.ISSUES).contains(" is:issue "))
        assertTrue(candidateQuery("x", null, CandidateFilter.PULLS).contains(" is:pr "))
    }

    @Test fun unknownLoginWithBlankTextStillBuildsAValidQuery() {
        assertEquals("is:open sort:updated-desc", candidateQuery("", null, CandidateFilter.ALL))
    }

    @Test fun candidateBecomesACardWithItsColumn() {
        val c = ProjectCandidate("C1", ItemKind.PULL, 7, "Fix it", "a/b", "https://github.com/a/b/pull/7", "OPEN", true, emptyList(), emptyList())
        val item = c.asItem("I1", mapOf("f" to "o"))
        assertEquals("I1", item.id)
        assertEquals(mapOf("f" to "o"), item.values)
        assertTrue(item.isDraftPull)
    }
}
