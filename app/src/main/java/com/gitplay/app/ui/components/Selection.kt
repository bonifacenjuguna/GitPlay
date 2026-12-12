package com.gitplay.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * "Hold to select": long-press a row to start, tap more rows to add or remove them, and act on all of them from the
 * top bar. Selecting nothing (or pressing back) ends it. Keys are whatever uniquely names a row in that list.
 */
@Stable
class Selection {
    var keys by mutableStateOf(emptySet<String>())
        private set

    /** True while at least one row is selected: taps select instead of opening. */
    val active: Boolean get() = keys.isNotEmpty()
    val count: Int get() = keys.size

    fun has(key: String): Boolean = key in keys
    fun toggle(key: String) { keys = if (key in keys) keys - key else keys + key }
    fun start(key: String) { keys = keys + key }
    fun selectAll(all: Collection<String>) { keys = all.toSet() }
    fun clear() { keys = emptySet() }

    /** Drops anything that is no longer in the list (after a refresh or a delete). */
    fun retain(valid: Collection<String>) {
        val still = keys.filterTo(HashSet()) { it in valid }
        if (still.size != keys.size) keys = still
    }
}

@Composable
fun rememberSelection(): Selection = remember { Selection() }

/** The round tick shown in front of a row while selecting. Filled with the accent colour when the row is selected. */
@Composable
fun SelectMark(selected: Boolean, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val scheme = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (selected) scheme.primary else Color0, label = "select fill")
    Box(
        modifier.size(size)
            .background(fill, CircleShape)
            .border(2.dp, if (selected) scheme.primary else scheme.onSurfaceVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Default.Check, null, Modifier.size(size - 8.dp), tint = scheme.onPrimary)
    }
}

private val Color0 = androidx.compose.ui.graphics.Color.Transparent
