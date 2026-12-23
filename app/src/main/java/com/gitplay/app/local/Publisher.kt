package com.gitplay.app.local

import com.gitplay.app.data.Entry
import com.gitplay.app.data.GitObjects
import com.gitplay.app.data.TreeMath

/** Sends local commits to GitHub one by one, keeping their messages. */
object Publisher {
    /**
     * Adds commits [from] onwards on top of [parent] (null for a brand-new history) and returns the newest new commit.
     * No branch is moved here: the caller does that last.
     */
    suspend fun upload(
        git: GitObjects, store: LocalRepoStore, repo: LocalRepo, from: Int, parent: String?,
        progress: (done: Int, total: Int) -> Unit,
    ): String {
        var head = parent
        var tree = parent?.let { git.commit(it).tree }
        var previous: Map<String, Entry> =
            if (from == 0) emptyMap() else repo.commits[from - 1].files.mapValues { Entry(it.value) }
        val sent = HashSet<String>()
        for (i in from until repo.commits.size) {
            progress(i - from, repo.commits.size - from)
            val commit = repo.commits[i]
            require(commit.files.isNotEmpty()) { "“${commit.message}” has no files, and GitHub can’t store an empty commit." }
            val next = commit.files.mapValues { Entry(it.value) }
            val changes = TreeMath.changes(previous, next)
            for ((_, entry) in changes) {
                if (entry != null && sent.add(entry.sha)) git.createBlob(store.blob(repo.id, entry.sha))
            }
            // Removing a path the base doesn't have would be refused.
            if (changes.isNotEmpty()) tree = git.createTree(tree, changes.filter { tree != null || it.value != null })
            head = git.createCommit(commit.message, checkNotNull(tree), listOfNotNull(head), null)
            previous = next
        }
        return checkNotNull(head) { "There is nothing to publish. Commit first." }
    }
}
