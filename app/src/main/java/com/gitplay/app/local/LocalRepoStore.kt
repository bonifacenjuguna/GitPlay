package com.gitplay.app.local

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class LocalCommit(val id: String, val message: String, val time: Long, val files: Map<String, String>)

@Serializable
data class LocalRepo(
    val id: String,
    val name: String,
    val commits: List<LocalCommit> = emptyList(),
    /** "owner/name" once published (or while a first publish is unfinished). */
    val remote: String? = null,
    val remoteBranch: String? = null,
    /** The commit on GitHub that matches [pushed] local commits. */
    val remoteHead: String? = null,
    val pushed: Int = 0,
)

data class LocalStatus(val added: List<String>, val modified: List<String>, val deleted: List<String>) {
    val clean: Boolean get() = added.isEmpty() && modified.isEmpty() && deleted.isEmpty()
}

/**
 * Repositories that live only on this phone: a work folder, and commits kept as snapshots of it. Nothing leaves the
 * phone until you publish. Plain java.io, so it can be unit-tested.
 */
class LocalRepoStore(private val root: File, private val now: () -> Long = { System.currentTimeMillis() }) {
    private val json = Json { ignoreUnknownKeys = true }

    private fun dir(id: String): File {
        require(id.matches(Regex("[A-Za-z0-9_-]+"))) { "Bad repository id" }
        return File(root, id)
    }

    private fun work(id: String) = File(dir(id), "work")
    private fun objects(id: String) = File(dir(id), "objects")

    fun list(): List<LocalRepo> = root.listFiles().orEmpty().mapNotNull { get(it.name) }.sortedBy { it.name.lowercase() }

    fun get(id: String): LocalRepo? = runCatching { json.decodeFromString<LocalRepo>(File(dir(id), "repo.json").readText()) }.getOrNull()

    fun save(repo: LocalRepo) {
        val target = File(dir(repo.id), "repo.json")
        val tmp = File(target.path + ".tmp")
        tmp.writeText(json.encodeToString(repo))
        if (!tmp.renameTo(target)) {
            target.delete()
            check(tmp.renameTo(target)) { "Couldn’t save the repository." }
        }
    }

    /** Null when the name is usable. */
    fun nameProblem(name: String, ignoreId: String? = null): String? = when {
        !name.matches(Regex("[A-Za-z0-9._-]{1,100}")) || name == "." || name == ".." -> "Use letters, numbers, dots, dashes and underscores."
        list().any { it.id != ignoreId && it.name.equals(name, ignoreCase = true) } -> "You already have a local repository with that name."
        else -> null
    }

    fun create(name: String): LocalRepo {
        nameProblem(name)?.let { throw IllegalArgumentException(it) }
        var id = "r${now()}"
        while (dir(id).exists()) id += "x"
        check(work(id).mkdirs()) { "Couldn’t create the folder." }
        objects(id).mkdirs()
        return LocalRepo(id, name).also { save(it) }
    }

    fun delete(id: String) {
        dir(id).deleteRecursively()
    }

    /** A file inside the work folder. Refuses anything that would step outside it or touch ".git". */
    fun file(id: String, path: String): File {
        val parts = path.replace('\\', '/').split('/').filter { it.isNotEmpty() }
        require(parts.isNotEmpty() && parts.none { it == "." || it == ".." || it.equals(".git", ignoreCase = true) }) { "Not a usable path: $path" }
        return File(work(id), parts.joinToString("/"))
    }

    fun files(id: String): List<String> {
        val base = work(id)
        return base.walkTopDown().filter { it.isFile }.map { it.relativeTo(base).invariantSeparatorsPath }.sorted().toList()
    }

    fun import(id: String, path: String, input: InputStream) {
        val target = file(id, path)
        target.parentFile?.mkdirs()
        val tmp = File(dir(id), "import.tmp")
        var total = 0L
        tmp.outputStream().use { out ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                if (total > MAX_FILE) {
                    out.close()
                    tmp.delete()
                    throw IllegalArgumentException("$path is over 40 MB, too large to publish from the phone.")
                }
                out.write(buffer, 0, n)
            }
        }
        if (target.exists()) target.delete()
        check(tmp.renameTo(target)) { "Couldn’t write $path." }
    }

    fun remove(id: String, path: String) {
        var f: File? = file(id, path)
        f?.delete()
        // Git has no empty folders, so neither do these.
        f = f?.parentFile
        while (f != null && f != work(id) && f.list()?.isEmpty() == true) {
            f.delete()
            f = f.parentFile
        }
    }

    private fun snapshot(id: String): Map<String, String> = files(id).associateWith { blobSha(file(id, it).readBytes()) }

    fun status(id: String): LocalStatus {
        val last = get(id)?.commits?.lastOrNull()?.files.orEmpty()
        val current = snapshot(id)
        return LocalStatus(
            added = current.keys.filter { it !in last },
            modified = current.keys.filter { it in last && last[it] != current[it] },
            deleted = last.keys.filter { it !in current },
        )
    }

    fun commit(id: String, message: String): LocalRepo {
        val repo = get(id) ?: throw IllegalStateException("The repository is gone.")
        require(message.isNotBlank()) { "Enter a commit message." }
        require(!status(id).clean) { "There’s nothing to commit." }
        val files = LinkedHashMap<String, String>()
        for (path in files(id)) {
            val bytes = file(id, path).readBytes()
            val sha = blobSha(bytes)
            val stored = File(objects(id), sha)
            if (!stored.exists()) stored.writeBytes(bytes)
            files[path] = sha
        }
        val commit = LocalCommit("c${now()}-${repo.commits.size}", message.trim(), now(), files)
        return repo.copy(commits = repo.commits + commit).also { save(it) }
    }

    /** Rewords a commit that hasn't been published yet. */
    fun reword(id: String, commitId: String, message: String) {
        val repo = get(id) ?: return
        val at = repo.commits.indexOfFirst { it.id == commitId }
        if (at < repo.pushed || message.isBlank()) return
        save(repo.copy(commits = repo.commits.toMutableList().also { it[at] = it[at].copy(message = message.trim()) }))
    }

    fun blob(id: String, sha: String): ByteArray = File(objects(id), sha).readBytes()

    fun export(id: String, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            for (path in files(id)) {
                zip.putNextEntry(ZipEntry(path))
                file(id, path).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Moves a whole repository folder in or out (the trash). */
    fun moveOut(id: String, to: File) {
        to.parentFile?.mkdirs()
        check(dir(id).renameTo(to)) { "Couldn’t move the repository." }
    }

    fun moveIn(from: File, id: String) {
        root.mkdirs()
        check(!dir(id).exists() && from.renameTo(dir(id))) { "Couldn’t restore the repository." }
    }

    companion object {
        const val MAX_FILE = 40L * 1024 * 1024

        /** The id Git itself gives these bytes, so unchanged files are recognised on GitHub too. */
        fun blobSha(bytes: ByteArray): String {
            val md = MessageDigest.getInstance("SHA-1")
            md.update("blob ${bytes.size}\u0000".toByteArray())
            md.update(bytes)
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
