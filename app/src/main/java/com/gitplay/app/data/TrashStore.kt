package com.gitplay.app.data

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class TrashKind(val label: String) { REPO("Repository"), BRANCH("Branch"), FILE("File"), GIST("Gist"), DEVICE_FILE("Phone file"), LOCAL_REPO("Local repository") }

@Serializable
data class TrashItem(
    val id: String = "",
    val kind: TrashKind,
    val title: String,
    val deletedAt: Long = 0,
    /** The GitHub account it belongs to; null for things that only ever lived on the phone. */
    val account: String? = null,
    val owner: String = "",
    val repo: String = "",
    val branch: String = "",
    val path: String = "",
    val sha: String = "",
    val repoId: Long = 0,
    /** For a repository: its name while it sits in the trash, and whether it was already archived. */
    val trashName: String = "",
    val wasArchived: Boolean = false,
    val description: String = "",
    val isPublic: Boolean = false,
    /** Gist file names, in the order of the payloads. */
    val names: List<String> = emptyList(),
)

/** What was deleted, kept on the phone until you restore it or it ages out. Never cleared unless you choose a period. */
class TrashStore(private val root: File, private val now: () -> Long = { System.currentTimeMillis() }) {
    private val json = Json { ignoreUnknownKeys = true }
    private var counter = 0

    private fun dir(id: String) = File(root, id)

    /** Stores [item] and its [payloads]. Throws if it can't, so the caller doesn't go on to delete. */
    @Synchronized
    fun add(item: TrashItem, payloads: List<ByteArray> = emptyList()): TrashItem {
        val stored = item.copy(id = "t${now()}-${counter++}", deletedAt = now())
        val d = dir(stored.id)
        check(d.mkdirs()) { "Couldn’t write to the trash, so nothing was deleted." }
        payloads.forEachIndexed { i, bytes -> File(d, "p$i").writeBytes(bytes) }
        File(d, "item.json").writeText(json.encodeToString(stored))
        return stored
    }

    fun list(account: String?): List<TrashItem> = root.listFiles().orEmpty()
        .mapNotNull { runCatching { json.decodeFromString<TrashItem>(File(it, "item.json").readText()) }.getOrNull() }
        .filter { it.account == null || it.account.equals(account, ignoreCase = true) }
        .sortedByDescending { it.deletedAt }

    fun payload(id: String, index: Int = 0): ByteArray = File(dir(id), "p$index").readBytes()
    fun folder(id: String): File = File(dir(id), "folder")
    fun remove(id: String) { dir(id).deleteRecursively() }

    /** Items older than [days]. Zero or less means keep for ever. */
    fun expired(account: String?, days: Int): List<TrashItem> =
        if (days <= 0) emptyList() else list(account).filter { now() - it.deletedAt > days * 86_400_000L }
}

/** Restoring would collide with something that exists now: the person chooses another name or overwrites. */
class TrashConflict(message: String) : Exception(message)
