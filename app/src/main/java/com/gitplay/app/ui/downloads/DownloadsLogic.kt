package com.gitplay.app.ui.downloads

import com.gitplay.app.ui.components.matchesQuery

/** What a download is, judged by its file name. [ALL] is only a filter choice, never the kind of a file. */
enum class DownloadKind(val label: String) { ALL("All"), APPS("Apps"), ARCHIVES("Archives"), OTHER("Other") }

/** Where on the phone a file came from. [ALL] is only a filter choice. */
enum class FileSpace(val label: String) { ALL("All"), DOWNLOADS("Downloads"), STUDIO("Studio") }

/** Which space the Files page opens on. Studio sets it before opening the page. */
object FilesLaunch {
    @Volatile var space: FileSpace = FileSpace.ALL
}

/** [studio] holds the Uris of files made in Studio; every other file was downloaded. */
fun List<Download>.inSpace(space: FileSpace, studio: Set<String>): List<Download> = when (space) {
    FileSpace.ALL -> this
    FileSpace.STUDIO -> filter { it.uri in studio }
    FileSpace.DOWNLOADS -> filter { it.uri !in studio }
}

enum class DownloadSort(val label: String) {
    NEWEST("Newest first"), OLDEST("Oldest first"), LARGEST("Largest first"), SMALLEST("Smallest first"), NAME("Name A–Z")
}

private val AppExtensions = setOf("apk", "aab", "apks", "xapk")
private val ArchiveExtensions = setOf("zip", "tar", "gz", "tgz", "bz2", "xz", "7z", "rar")

fun kindOf(name: String): DownloadKind {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when (ext) {
        in AppExtensions -> DownloadKind.APPS
        in ArchiveExtensions -> DownloadKind.ARCHIVES
        else -> DownloadKind.OTHER
    }
}

/** "repo-main-1765480000.zip" -> "repo-main": the file name without the timestamp the app adds. */
internal fun titleOf(name: String): String =
    if (name.endsWith(".zip") && Regex("-\\d{9,}\\.zip$").containsMatchIn(name)) name.removeSuffix(".zip").replace(Regex("-\\d{9,}$"), "") else name

fun List<Download>.filtered(kind: DownloadKind, query: String): List<Download> =
    filter { (kind == DownloadKind.ALL || kindOf(it.name) == kind) && matchesQuery(titleOf(it.name), query) }

fun List<Download>.ordered(sort: DownloadSort): List<Download> = when (sort) {
    DownloadSort.NEWEST -> sortedByDescending { it.at }
    DownloadSort.OLDEST -> sortedBy { it.at }
    DownloadSort.LARGEST -> sortedByDescending { it.bytes }
    DownloadSort.SMALLEST -> sortedBy { it.bytes }
    DownloadSort.NAME -> sortedBy { titleOf(it.name).lowercase() }
}

/** How much room the downloads take, in total and per kind. */
data class StorageSummary(val files: Int, val bytes: Long, val apps: Long, val archives: Long, val other: Long) {
    fun of(kind: DownloadKind): Long = when (kind) {
        DownloadKind.ALL -> bytes
        DownloadKind.APPS -> apps
        DownloadKind.ARCHIVES -> archives
        DownloadKind.OTHER -> other
    }
}

fun storageOf(items: List<Download>): StorageSummary {
    fun sum(kind: DownloadKind) = items.filter { kindOf(it.name) == kind }.sumOf { it.bytes }
    return StorageSummary(items.size, items.sumOf { it.bytes }, sum(DownloadKind.APPS), sum(DownloadKind.ARCHIVES), sum(DownloadKind.OTHER))
}

/** Downloads saved more than [days] days before [now]. */
fun olderThan(items: List<Download>, days: Int, now: Long): List<Download> {
    val limit = now - days * 24L * 60L * 60L * 1000L
    return items.filter { it.at < limit }
}
