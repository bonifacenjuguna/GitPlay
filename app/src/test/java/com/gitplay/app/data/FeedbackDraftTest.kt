package com.gitplay.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackDraftTest {
    private val ready = FeedbackDraft(
        category = FeedbackCategory.BUG,
        title = "Diff view jumps",
        body = "Opening a diff scrolls to the top every time.",
    )

    @Test fun readyDraftHasNoBlocker() {
        assertNull(ready.blocker())
        assertTrue(ready.isReady)
    }

    @Test fun blockersComeInTheOrderAPersonFixesThem() {
        assertEquals("Pick a category.", FeedbackDraft().blocker())
        assertEquals("Add a short title.", ready.copy(title = "hi").blocker())
        assertEquals("Add a few details.", ready.copy(body = "short").blocker())
    }

    @Test fun whitespaceDoesNotCountTowardsLength() {
        assertEquals("Add a short title.", ready.copy(title = "   a   ").blocker())
        assertEquals("Add a few details.", ready.copy(body = "          x          ").blocker())
    }

    @Test fun tooLongTextIsCaught() {
        assertFalse(ready.copy(title = "x".repeat(FeedbackRules.TITLE_MAX + 1)).isReady)
        assertFalse(ready.copy(body = "x".repeat(FeedbackRules.BODY_MAX + 1)).isReady)
        assertTrue(ready.copy(title = "x".repeat(FeedbackRules.TITLE_MAX)).isReady)
    }

    @Test fun stepsOnlyCountForTechnicalCategories() {
        val long = "x".repeat(FeedbackRules.STEPS_MAX + 1)
        assertFalse(ready.copy(steps = long).isReady)
        assertTrue(ready.copy(category = FeedbackCategory.IDEA, steps = long).isReady)
    }

    @Test fun linksAreLimitedLikeOnTheServer() {
        assertTrue(ready.copy(body = "see https://a.example and www.b.example for details").isReady)
        assertFalse(ready.copy(body = "https://a.example https://b.example https://c.example").isReady)
        assertEquals(2, FeedbackRules.links("HTTP://x.com and www.y.com"))
    }

    @Test fun boardUrlOpensAtThePostOnlyForNumericIds() {
        val client = FeedbackClient(okhttp3.OkHttpClient(), "https://example.test")
        assertEquals("https://example.test/feedback?s=new#f-12", client.boardUrl("12"))
        assertEquals("https://example.test/feedback", client.boardUrl("12\"><x"))
        assertEquals("https://example.test/feedback", client.boardUrl(null))
    }
}
