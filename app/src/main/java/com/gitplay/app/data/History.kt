package com.gitplay.app.data

/** One entry of a Git tree. */
data class Entry(val sha: String, val mode: String = "100644", val type: String = "blob")

/** A commit as Git stores it. */
data class RawCommit(
    val sha: String,
    val message: String,
    val tree: String,
    val parents: List<String>,
    val author: Person? = null,
)

data class Person(val name: String, val email: String, val date: String)

/** The few Git operations that history editing and publishing need, for one repository. */
interface GitObjects {
    suspend fun head(branch: String): String?
    suspend fun commit(sha: String): RawCommit
    /** Every file (and submodule) of a tree, by path. */
    suspend fun tree(treeSha: String): Map<String, Entry>
    /** A null entry removes that path from [baseTree]. */
    suspend fun createTree(baseTree: String?, changes: Map<String, Entry?>): String
    suspend fun createCommit(message: String, tree: String, parents: List<String>, author: Person?): String
    suspend fun createBlob(bytes: ByteArray): String
    suspend fun createBranch(name: String, sha: String)
    suspend fun moveBranch(name: String, sha: String, force: Boolean)
    suspend fun merge(base: String, head: String, message: String)
}

class HistoryException(message: String) : Exception(message)

/** Tree arithmetic, with nothing to do with the network so it can be unit-tested. */
object TreeMath {
    fun changes(from: Map<String, Entry>, to: Map<String, Entry>): Map<String, Entry?> {
        val out = LinkedHashMap<String, Entry?>()
        for ((path, entry) in to) if (from[path] != entry) out[path] = entry
        for (path in from.keys) if (path !in to) out[path] = null
        return out
    }

    /**
     * What to change in [target] to apply the step from [before] to [after]. A path that [target] holds differently from
     * both sides is a conflict, and nothing is guessed.
     */
    fun apply(target: Map<String, Entry>, before: Map<String, Entry>, after: Map<String, Entry>): Map<String, Entry?> {
        val out = LinkedHashMap<String, Entry?>()
        val conflicts = ArrayList<String>()
        for ((path, next) in changes(before, after)) {
            when (target[path]) {
                next -> Unit
                before[path] -> out[path] = next
                else -> conflicts += path
            }
        }
        if (conflicts.isNotEmpty()) {
            val names = conflicts.take(3).joinToString() + if (conflicts.size > 3) " and ${conflicts.size - 3} more" else ""
            throw HistoryException("Conflict in $names. Nothing was changed.")
        }
        return out
    }
}

/**
 * Edits commits that are already on GitHub. Git can't change a commit, so new ones are built and the branch is moved
 * to them in one last step: if anything fails before that, the repository is exactly as it was.
 */
class HistoryEditor(private val git: GitObjects, private val now: () -> Long = { System.currentTimeMillis() / 1000 }) {

    /** The commits from [sha] up to the branch head, oldest first, following a straight line only. */
    private suspend fun chain(branch: String, sha: String): List<RawCommit> {
        val head = git.head(branch) ?: throw HistoryException("Couldn’t find the branch “$branch”.")
        val out = ArrayList<RawCommit>()
        var at = head
        while (out.size < LIMIT) {
            val c = git.commit(at)
            if (c.parents.size > 1) throw HistoryException("There is a merge commit in the way. Rewriting across merges isn’t supported.")
            out += c
            if (c.sha == sha) return out.asReversed()
            at = c.parents.firstOrNull() ?: break
        }
        throw HistoryException("That commit isn’t within the last $LIMIT commits of “$branch”.")
    }

    private suspend fun publish(branch: String, expectedHead: String, newHead: String, backup: Boolean) {
        if (git.head(branch) != expectedHead) throw HistoryException("“$branch” changed while this was being prepared. Nothing was rewritten.")
        if (backup) git.createBranch("backup/${branch.replace('/', '-')}-${now()}", expectedHead)
        git.moveBranch(branch, newHead, force = true)
    }

    /** Changes the message (and description) of any commit; with the newest commit this is "amend message". */
    suspend fun reword(branch: String, sha: String, message: String, backup: Boolean) {
        if (message.isBlank()) throw HistoryException("Enter a commit message.")
        val commits = chain(branch, sha)
        var parent = commits.first().parents
        var last = ""
        commits.forEachIndexed { i, c ->
            last = git.createCommit(if (i == 0) message.trim() else c.message, c.tree, parent, c.author)
            parent = listOf(last)
        }
        publish(branch, commits.last().sha, last, backup)
    }

    /** Folds [sha] and everything after it into one commit. */
    suspend fun squash(branch: String, sha: String, message: String, backup: Boolean) {
        if (message.isBlank()) throw HistoryException("Enter a commit message.")
        val commits = chain(branch, sha)
        if (commits.size < 2) throw HistoryException("This is the newest commit, so there is nothing to squash into it. Pick an older one.")
        val made = git.createCommit(message.trim(), commits.last().tree, commits.first().parents, commits.first().author)
        publish(branch, commits.last().sha, made, backup)
    }

    /** Removes one commit and replays the later ones. Stops if a later commit depends on it. */
    suspend fun drop(branch: String, sha: String, backup: Boolean) {
        val commits = chain(branch, sha)
        val target = commits.first()
        val base = target.parents.firstOrNull() ?: throw HistoryException("The first commit of a repository can’t be dropped.")
        var parent = base
        var tree = git.commit(base).tree
        var current = git.tree(tree)
        var previous = git.tree(target.tree)
        for (c in commits.drop(1)) {
            val mine = git.tree(c.tree)
            val changes = TreeMath.apply(current, previous, mine)
            if (changes.isNotEmpty()) tree = git.createTree(tree, changes)
            parent = git.createCommit(c.message, tree, listOf(parent), c.author)
            current = current.toMutableMap().apply { for ((p, e) in changes) if (e == null) remove(p) else put(p, e) }
            previous = mine
        }
        publish(branch, commits.last().sha, parent, backup)
    }

    /** Moves the branch back so [sha] is the newest commit. */
    suspend fun reset(branch: String, sha: String, backup: Boolean) {
        val commits = chain(branch, sha)
        if (commits.size < 2) throw HistoryException("That is already the newest commit.")
        publish(branch, commits.last().sha, sha, backup)
    }

    /** A new commit that undoes [sha]. History is kept. */
    suspend fun revert(branch: String, sha: String) {
        val c = git.commit(sha)
        val parent = single(c)
        replayOnto(branch, before = c.tree, after = git.commit(parent).tree, message = "Revert \"${c.message.lineSequence().first()}\"\n\nThis reverts commit $sha.", author = null)
    }

    /** Copies the change made by [sha] onto [branch]. */
    suspend fun cherryPick(branch: String, sha: String) {
        val c = git.commit(sha)
        replayOnto(branch, before = git.commit(single(c)).tree, after = c.tree, message = c.message, author = c.author)
    }

    private fun single(c: RawCommit): String {
        if (c.parents.size != 1) throw HistoryException("This works on ordinary commits, not on merges or the first commit.")
        return c.parents.first()
    }

    private suspend fun replayOnto(branch: String, before: String, after: String, message: String, author: Person?) {
        val head = git.head(branch) ?: throw HistoryException("Couldn’t find the branch “$branch”.")
        val headTree = git.commit(head).tree
        val changes = TreeMath.apply(git.tree(headTree), git.tree(before), git.tree(after))
        if (changes.isEmpty()) throw HistoryException("“$branch” already has this change.")
        val made = git.createCommit(message, git.createTree(headTree, changes), listOf(head), author)
        git.moveBranch(branch, made, force = false)
    }

    private companion object {
        const val LIMIT = 100
    }
}
