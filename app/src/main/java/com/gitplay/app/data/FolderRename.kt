package com.gitplay.app.data

import com.gitplay.app.data.model.GhTreeEntry

/** The outcome of checking a folder rename against the repository's file list, before anything is sent to GitHub. */
sealed interface FolderRenameCheck {
    /** [moves] are every file (and submodule) under the old folder, with their old paths. */
    data class Ready(val moves: List<GhTreeEntry>) : FolderRenameCheck

    data class Blocked(val reason: String) : FolderRenameCheck
}

/** Git has no "rename folder": each file moves, in one commit. A repository can't hold more than this in one go from a phone. */
const val MAX_FOLDER_RENAME_FILES = 3000

/**
 * Checks renaming (or moving) the folder [from] to [to] against [tree], the full recursive file list of a branch.
 * Both are repository paths without a leading or trailing slash.
 */
fun planFolderRename(tree: List<GhTreeEntry>, from: String, to: String): FolderRenameCheck {
    val oldPath = from.trim().trim('/')
    val newPath = to.trim().trim('/')
    val segments = newPath.split('/')
    return when {
        newPath.isEmpty() -> FolderRenameCheck.Blocked("Enter a folder name.")
        newPath == oldPath -> FolderRenameCheck.Blocked("That is already the folder’s name.")
        newPath.startsWith("$oldPath/") -> FolderRenameCheck.Blocked("A folder can’t be moved inside itself.")
        segments.any { it.isBlank() || it == "." || it == ".." || it.equals(".git", ignoreCase = true) || '\\' in it } ->
            FolderRenameCheck.Blocked("That isn’t a valid folder path.")
        else -> {
            val taken = tree.firstOrNull { it.path == newPath || it.path.startsWith("$newPath/") }
            val fileInTheWay = (1 until segments.size).map { segments.take(it).joinToString("/") }
                .firstOrNull { parent -> tree.any { it.path == parent && it.type != "tree" } }
            val moves = tree.filter { it.type != "tree" && it.path.startsWith("$oldPath/") }
            when {
                taken != null -> FolderRenameCheck.Blocked("“$newPath” already exists in this branch.")
                fileInTheWay != null -> FolderRenameCheck.Blocked("“$fileInTheWay” is a file, so a folder can’t go inside it.")
                moves.isEmpty() -> FolderRenameCheck.Blocked("Couldn’t find any files in “$oldPath” on this branch.")
                moves.size > MAX_FOLDER_RENAME_FILES ->
                    FolderRenameCheck.Blocked("This folder has ${moves.size} files, more than GitPlay can move in one commit. Use GitHub on the web for this one.")
                else -> FolderRenameCheck.Ready(moves)
            }
        }
    }
}
