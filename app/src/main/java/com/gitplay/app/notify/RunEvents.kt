package com.gitplay.app.notify

import com.gitplay.app.data.model.GhRun
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** A run the watcher just fetched. Open screens use it to refresh their rows without asking GitHub again. */
data class RunUpdate(val owner: String, val name: String, val run: GhRun)

object RunEvents {
    private val _updates = MutableSharedFlow<RunUpdate>(extraBufferCapacity = 32)
    val updates: SharedFlow<RunUpdate> = _updates.asSharedFlow()

    fun publish(update: RunUpdate) {
        _updates.tryEmit(update)
    }
}
