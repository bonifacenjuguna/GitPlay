package com.gitplay.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxMarksTest {
    private val key = "run-42"

    @Test fun newerThanSeenIsUnread() {
        val m = InboxMarks(seenAt = 100L)
        assertTrue(m.isUnread(key, 150L))
        assertFalse(m.isUnread(key, 100L))
    }

    @Test fun markedReadStaysReadEvenIfNewerThanSeen() {
        val m = InboxMarks(seenAt = 100L, read = setOf(inboxStamp(key, 150L)))
        assertFalse(m.isUnread(key, 150L))
    }

    @Test fun markedUnreadStaysUnreadEvenIfOlderThanSeen() {
        val m = InboxMarks(seenAt = 100L, unread = setOf(inboxStamp(key, 50L)))
        assertTrue(m.isUnread(key, 50L))
    }

    @Test fun anUpdateToAReadItemIsUnreadAgain() {
        val m = InboxMarks(seenAt = 100L, read = setOf(inboxStamp(key, 150L)))
        assertTrue(m.isUnread(key, 200L))
    }

    @Test fun clearedItemsComeBackWhenTheyChange() {
        val m = InboxMarks(cleared = setOf(inboxStamp(key, 150L)))
        assertTrue(m.isCleared(key, 150L))
        assertFalse(m.isCleared(key, 160L))
    }
}
