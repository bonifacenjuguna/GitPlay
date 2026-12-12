package com.gitplay.app.ui.downloads

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadsLogicTest {
    private val day = 24L * 60 * 60 * 1000
    private fun d(name: String, bytes: Long, at: Long) = Download(name, "content://dl/$name", bytes, at)

    private val items = listOf(
        d("GitPlay-1.2.apk", 30, 1000),
        d("repo-main-1765480000.zip", 10, 3000),
        d("notes.txt", 5, 2000),
        d("data.tar.gz", 20, 4000),
    )

    @Test fun kindsComeFromTheExtension() {
        assertEquals(DownloadKind.APPS, kindOf("GitPlay-1.2.APK"))
        assertEquals(DownloadKind.ARCHIVES, kindOf("a.tar.gz"))
        assertEquals(DownloadKind.OTHER, kindOf("notes.txt"))
        assertEquals(DownloadKind.OTHER, kindOf("noextension"))
    }

    @Test fun titleDropsTheTimestamp() {
        assertEquals("repo-main", titleOf("repo-main-1765480000.zip"))
        assertEquals("tool-1.0.zip", titleOf("tool-1.0.zip"))
    }

    @Test fun filterByKindAndQuery() {
        assertEquals(listOf("GitPlay-1.2.apk"), items.filtered(DownloadKind.APPS, "").map { it.name })
        assertEquals(listOf("data.tar.gz"), items.filtered(DownloadKind.ALL, "data").map { it.name })
        assertEquals(4, items.filtered(DownloadKind.ALL, "  ").size)
    }

    @Test fun sorting() {
        assertEquals("data.tar.gz", items.ordered(DownloadSort.NEWEST).first().name)
        assertEquals("GitPlay-1.2.apk", items.ordered(DownloadSort.OLDEST).first().name)
        assertEquals("GitPlay-1.2.apk", items.ordered(DownloadSort.LARGEST).first().name)
        assertEquals("notes.txt", items.ordered(DownloadSort.SMALLEST).first().name)
        assertEquals("data.tar.gz", items.ordered(DownloadSort.NAME).first().name)
    }

    @Test fun storageAddsUpPerKind() {
        val s = storageOf(items)
        assertEquals(4, s.files)
        assertEquals(65L, s.bytes)
        assertEquals(30L, s.apps)
        assertEquals(30L, s.archives)
        assertEquals(5L, s.other)
    }

    @Test fun olderThanUsesWholeDays() {
        val now = 40 * day
        val list = listOf(d("old", 1, now - 31 * day), d("fresh", 1, now - 2 * day))
        assertEquals(listOf("old"), olderThan(list, 30, now).map { it.name })
        assertEquals(emptyList<Download>(), olderThan(list, 60, now))
    }
}
