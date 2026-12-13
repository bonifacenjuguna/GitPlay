package com.gitplay.app.shortcuts

import com.gitplay.app.data.LaunchTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShortcutsTest {
    @Test
    fun bookmarksComeBeforeRecents() {
        val out = shortcutRepos(listOf("a/one", "a/two"), listOf("b/three", "b/four"), room = 3)
        assertEquals(listOf("a/one", "a/two", "b/three"), out)
    }

    @Test
    fun repeatsAreDroppedIgnoringCase() {
        val out = shortcutRepos(listOf("Owner/Repo"), listOf("owner/repo", "x/y"), room = 5)
        assertEquals(listOf("Owner/Repo", "x/y"), out)
    }

    @Test
    fun malformedNamesAreSkipped() {
        val out = shortcutRepos(listOf("", "noslash", "/lead", "trail/", "a/b/c", "ok/name"), emptyList(), room = 5)
        assertEquals(listOf("ok/name"), out)
    }

    @Test
    fun noRoomMeansNoShortcuts() {
        assertEquals(emptyList<String>(), shortcutRepos(listOf("a/b"), listOf("c/d"), room = 0))
        assertEquals(emptyList<String>(), shortcutRepos(listOf("a/b"), listOf("c/d"), room = -2))
    }

    @Test
    fun launchPathsAreStable() {
        // These strings live in shortcuts already pinned to people's home screens. Changing one breaks them.
        assertEquals(LaunchTarget.INBOX, LaunchTarget.fromPath("inbox"))
        assertEquals(LaunchTarget.ASSIGNED, LaunchTarget.fromPath("assigned"))
        assertEquals(LaunchTarget.REVIEWS, LaunchTarget.fromPath("reviews"))
        assertEquals(LaunchTarget.NEW_ISSUE, LaunchTarget.fromPath("new-issue"))
        assertNull(LaunchTarget.fromPath("nope"))
        assertNull(LaunchTarget.fromPath(null))
    }
}
