package com.gitplay.app.data.upload

/** A source is one plain file, a folder, or an archive (zip, 7z, rar, tar.gz …) that is either uploaded as it is or unpacked. */
enum class SourceKind { FILE, ARCHIVE, FOLDER }

/** One file found inside a source. [path] is relative to the source; [key] tells the reader how to open it again. */
data class ScannedEntry(
    val path: String,
    val size: Long,
    /** Git blob sha of the content, null when the file is too large to read. */
    val sha: String?,
    val tooLarge: Boolean,
    val key: String,
)

data class ScanResult(
    val entries: List<ScannedEntry>,
    val ignored: Int = 0,
    /** Set for archives: what was found inside (decided from the content, not the name). */
    val format: ArchiveFormat? = null,
    /** True when a password was needed to read it. */
    val encrypted: Boolean = false,
)

class ScanFailure(message: String) : Exception(message)

enum class SkipReason(val label: String) {
    JUNK("Junk file"),
    TOO_LARGE("Over 20 MB"),
    OVERRIDDEN("Replaced by a later item with the same path"),
}

/** A file that would be written to [path] in the repository. */
data class PlanItem(
    val path: String,
    val size: Long,
    val sha: String?,
    val sourceId: Long,
    val key: String,
    val skip: SkipReason? = null,
)

/** What the planner needs to know about a staged source (no Android types). */
class PlanSource(
    val id: Long,
    val kind: SourceKind,
    val name: String,
    val extract: Boolean,
    val stripWrapper: Boolean,
    val includeFolderName: Boolean,
    /** Null while the source is not scanned (yet). */
    val entries: List<ScannedEntry>?,
)

class PlanResult(val items: List<PlanItem>, val warnings: List<String>)

/** What the repository holds on the branch we compare with. */
class RemoteBlob(val sha: String, val mode: String)

class RemoteIndex(
    val blobs: Map<String, RemoteBlob>,
    val dirs: Set<String>,
    /** False for huge repositories where GitHub only sent part of the tree. */
    val complete: Boolean,
) {
    val blobShas: Set<String> by lazy { blobs.values.mapTo(HashSet()) { it.sha } }

    companion object {
        val Empty = RemoteIndex(emptyMap(), emptySet(), complete = true)
    }
}

enum class ChangeStatus { NEW, MODIFIED, UNCHANGED, DELETE, SKIPPED, CONFLICT }

class EvaluatedRow(
    val path: String,
    val status: ChangeStatus,
    val size: Long,
    val note: String?,
    val item: PlanItem?,
    /** The file mode to keep when this overwrites an existing file (so an executable stays executable). */
    val mode: String = "100644",
)

object UploadPlanner {

    /** The wrapper folder of an archive's contents, ignoring junk entries such as `__MACOSX/`. */
    fun wrapperOf(entries: List<ScannedEntry>): String? =
        UploadRules.detectWrapper(
            entries.map { it.path.split('/') }.filter { !UploadRules.isJunk(it) },
        )

    /** Turns staged sources into the list of files that would be written, applying wrapper removal, folder names, junk and duplicates. */
    fun buildPlan(sources: List<PlanSource>, targetDir: String, skipJunk: Boolean): PlanResult {
        val items = ArrayList<PlanItem>()
        for (source in sources) {
            val entries = source.entries ?: continue
            val wrapper = if (source.kind == SourceKind.ARCHIVE && source.extract && source.stripWrapper) wrapperOf(entries) else null
            for (entry in entries) {
                val segments = entry.path.split('/')
                val relative: List<String> = when {
                    source.kind == SourceKind.FILE || (source.kind == SourceKind.ARCHIVE && !source.extract) -> segments
                    source.kind == SourceKind.ARCHIVE ->
                        if (wrapper != null && segments.size > 1 && segments[0] == wrapper) segments.drop(1) else segments
                    else -> if (source.includeFolderName) listOf(source.name) + segments else segments
                }
                val skip = when {
                    entry.tooLarge -> SkipReason.TOO_LARGE
                    skipJunk && UploadRules.isJunk(relative) -> SkipReason.JUNK
                    else -> null
                }
                items += PlanItem(
                    path = UploadRules.join(targetDir, relative.joinToString("/")),
                    size = entry.size,
                    sha = entry.sha,
                    sourceId = source.id,
                    key = entry.key,
                    skip = skip,
                )
            }
        }

        // Later items win over earlier ones with the same destination (unless the later one is skipped anyway).
        val winner = HashMap<String, Int>()
        var replaced = 0
        for (index in items.indices) {
            val item = items[index]
            if (item.skip != null) continue
            val previous = winner[item.path]
            if (previous != null) {
                items[previous] = items[previous].copy(skip = SkipReason.OVERRIDDEN)
                replaced++
            }
            winner[item.path] = index
        }

        val warnings = ArrayList<String>()
        if (replaced > 0) warnings += "$replaced ${if (replaced == 1) "file has" else "files have"} the same path as a later item; the later one is used."
        val byLower = winner.keys.groupBy { it.lowercase() }.values.filter { it.size > 1 }
        if (byLower.isNotEmpty()) {
            val example = byLower.first().take(2).joinToString(" and ") { "“${it.substringAfterLast('/')}”" }
            warnings += "$example differ only by capital letters. That breaks on Windows and macOS."
        }
        return PlanResult(items, warnings)
    }

    /**
     * Compares the plan with the repository: new, modified or unchanged, and which files in the way would conflict.
     * With [deleteMissing] (only possible when the remote tree is complete) it also lists repository files under
     * [targetDir] that are not part of the upload.
     */
    fun evaluate(items: List<PlanItem>, remote: RemoteIndex, targetDir: String, deleteMissing: Boolean): List<EvaluatedRow> {
        val live = items.filter { it.skip == null }
        val livePaths = live.mapTo(HashSet()) { it.path }
        val rows = ArrayList<EvaluatedRow>(items.size)

        for (item in items) {
            if (item.skip != null) {
                rows += EvaluatedRow(item.path, ChangeStatus.SKIPPED, item.size, item.skip.label, item)
                continue
            }
            val prefixes = parentPaths(item.path)
            val blockingFile = prefixes.firstOrNull { it in remote.blobs }
            val usedAsFolder = livePaths.any { it.startsWith(item.path + "/") }
            when {
                item.path in remote.dirs ->
                    rows += EvaluatedRow(item.path, ChangeStatus.CONFLICT, item.size, "A folder with this name already exists", item)
                blockingFile != null ->
                    rows += EvaluatedRow(item.path, ChangeStatus.CONFLICT, item.size, "“$blockingFile” is a file in the repository, so it can’t also be a folder", item)
                usedAsFolder ->
                    rows += EvaluatedRow(item.path, ChangeStatus.CONFLICT, item.size, "Another item needs this name to be a folder", item)
                else -> {
                    val existing = remote.blobs[item.path]
                    val status = when {
                        existing == null -> ChangeStatus.NEW
                        existing.sha == item.sha -> ChangeStatus.UNCHANGED
                        else -> ChangeStatus.MODIFIED
                    }
                    val mode = existing?.mode?.takeIf { it == "100755" } ?: "100644"
                    rows += EvaluatedRow(item.path, status, item.size, null, item, mode)
                }
            }
        }

        if (deleteMissing && remote.complete && live.isNotEmpty()) {
            // Everything planned stays, except junk that would not be uploaded anyway.
            val keep = items.filter { it.skip != SkipReason.JUNK }.mapTo(HashSet()) { it.path }
            val prefix = if (targetDir.isEmpty()) "" else "$targetDir/"
            for ((path, blob) in remote.blobs) {
                if (!path.startsWith(prefix) || path in keep) continue
                rows += EvaluatedRow(path, ChangeStatus.DELETE, 0, "Not in this upload", null, blob.mode)
            }
        }
        return rows.sortedBy { it.path.lowercase() }
    }

    private fun parentPaths(path: String): List<String> {
        val parts = path.split('/')
        return (1 until parts.size).map { parts.take(it).joinToString("/") }
    }

    /** A sensible default commit message for what is about to be committed. */
    fun suggestMessage(
        added: Int,
        modified: Int,
        deleted: Int,
        singlePath: String?,
        singleSourceName: String?,
        singleSourceKind: SourceKind?,
    ): String {
        if (added + modified + deleted == 1 && singlePath != null) {
            val file = singlePath.substringAfterLast('/')
            return when {
                added == 1 -> "Add $file"
                modified == 1 -> "Update $file"
                else -> "Delete $file"
            }
        }
        if (modified == 0 && deleted == 0 && added > 0 && singleSourceName != null) {
            return when (singleSourceKind) {
                SourceKind.ARCHIVE -> "Add contents of $singleSourceName"
                SourceKind.FOLDER -> "Add $singleSourceName"
                else -> "Add $added files"
            }
        }
        val parts = ArrayList<String>()
        if (added > 0) parts += "add $added"
        if (modified > 0) parts += "update $modified"
        if (deleted > 0) parts += "delete $deleted"
        if (parts.isEmpty()) return "Update files"
        val text = parts.joinToString(", ").replaceFirstChar { it.uppercase() }
        return "$text ${if (added + modified + deleted == 1) "file" else "files"}"
    }
}
