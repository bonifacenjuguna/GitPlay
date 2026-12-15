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
}
