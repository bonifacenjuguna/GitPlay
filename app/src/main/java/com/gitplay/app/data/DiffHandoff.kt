package com.gitplay.app.data

import com.gitplay.app.data.model.GhFileChange

/** The changed files a full-screen diff shows, and which one to start on. */
class DiffSession(val title: String, val subtitle: String, val files: List<GhFileChange>, val start: Int)

/**
 * Hands a list of changed files from the screen that has them (a commit, a pull request) to the full-screen diff. Held in
 * memory only: if Android restarts the app, the diff screen shows nothing and goes back.
 */
object DiffHandoff {
    @Volatile
    var session: DiffSession? = null
}
