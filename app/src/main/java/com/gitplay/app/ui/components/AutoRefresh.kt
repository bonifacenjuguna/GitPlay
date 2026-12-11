package com.gitplay.app.ui.components

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

/**
 * Calls [onTick] every [seconds] while this screen is on show and the app is in the foreground.
 * Does nothing when [seconds] is 0 (auto refresh off). Coming back to the screen after being away longer than
 * the interval ticks straight away; otherwise it waits out what is left of the interval.
 * Changing [key] (for example the selected tab) restarts the wait.
 */
@Composable
fun AutoRefresh(seconds: Int, key: Any? = null, onTick: () -> Unit) {
    if (seconds <= 0) return
    val tick by rememberUpdatedState(onTick)
    val owner = LocalLifecycleOwner.current
    var foreground by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { foreground = true }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { foreground = false }
    val lastTick = remember { longArrayOf(SystemClock.elapsedRealtime()) }

    LaunchedEffect(seconds, key, foreground) {
        if (!foreground) return@LaunchedEffect
        val every = seconds * 1000L
        var wait = (every - (SystemClock.elapsedRealtime() - lastTick[0])).coerceIn(0L, every)
        while (true) {
            delay(wait)
            lastTick[0] = SystemClock.elapsedRealtime()
            tick()
            wait = every
        }
    }
}
