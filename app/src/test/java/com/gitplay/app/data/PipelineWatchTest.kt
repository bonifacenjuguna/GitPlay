package com.gitplay.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PipelineWatchTest {
    @Test
    fun platformsWordTheirResultsDifferently() {
        assertEquals(PipelineHealth.PASSED, pipelineHealth("success"))
        assertEquals(PipelineHealth.PASSED, pipelineHealth("successful"))
        assertEquals(PipelineHealth.PASSED, pipelineHealth("succeeded"))
        assertEquals(PipelineHealth.FAILED, pipelineHealth("failed"))
        assertEquals(PipelineHealth.FAILED, pipelineHealth("partially succeeded"))
        assertEquals(PipelineHealth.RUNNING, pipelineHealth("in progress"))
        assertEquals(PipelineHealth.RUNNING, pipelineHealth("waiting_for_resource"))
        assertEquals(PipelineHealth.STOPPED, pipelineHealth("canceled"))
        assertEquals(PipelineHealth.UNKNOWN, pipelineHealth(""))
    }

    @Test
    fun firstLookNeverAnnounces() {
        val step = pipelineStep(null, false, "7", "failed")
        assertNull(step.finished)
        assertEquals("7", step.handled)
    }

    @Test
    fun aRunningPipelineIsAnnouncedOnceWhenItFinishes() {
        val running = pipelineStep("6", true, "7", "running")
        assertNull(running.finished)
        assertEquals("6", running.handled)
        val done = pipelineStep(running.handled, true, "7", "failed")
        assertEquals(PipelineHealth.FAILED, done.finished)
        val again = pipelineStep(done.handled, true, "7", "failed")
        assertNull(again.finished)
    }

    @Test
    fun aRunThatStartedAndFinishedBetweenChecksIsStillAnnounced() {
        assertEquals(PipelineHealth.PASSED, pipelineStep("6", true, "8", "success").finished)
    }

    @Test
    fun pinsKeepAccountsApart() {
        val a = PinnedPipeline("GitLab:1", "42", "g/p", "p", "main")
        val b = a.copy(accountId = "GitLab:2")
        assertEquals(false, a.key == b.key)
    }

    private val pin = PinnedPipeline("a", "1", "g/p", "p", "main")

    @Test
    fun mutedPinsStaySilentUntilTheTimeIsUp() {
        val muted = pin.copy(mutedUntil = 1_000L)
        assertEquals(false, pipelineAlert(muted, PipelineHealth.FAILED, 999L))
        assertEquals(true, pipelineAlert(muted, PipelineHealth.FAILED, 1_000L))
    }

    @Test
    fun failuresOnlyHidesGreen() {
        val only = pin.copy(failuresOnly = true)
        assertEquals(false, pipelineAlert(only, PipelineHealth.PASSED, 0L))
        assertEquals(true, pipelineAlert(only, PipelineHealth.FAILED, 0L))
        assertEquals(true, pipelineAlert(pin, PipelineHealth.PASSED, 0L))
    }

    @Test
    fun onlyUnseenReviewsAreNew() {
        val a = PendingReview("GL", "g/p", "1", "one", "")
        val b = PendingReview("GL", "g/p", "2", "two", "")
        assertEquals(listOf(b), newReviews(setOf(reviewKey(a)), listOf(a, b)))
    }
}
