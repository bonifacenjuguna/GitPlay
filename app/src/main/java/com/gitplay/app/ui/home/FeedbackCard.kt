package com.gitplay.app.ui.home

import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.Icons
import androidx.compose.material3.IconButton
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.FeedbackCategory
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.glass

/** Hands the tapped mood to the feedback screen, which picks that category. */
object FeedbackShortcut { var category: FeedbackCategory? = null }

private const val SNOOZE_MS = 7L * 24 * 60 * 60 * 1000

/** One tap from Home to feedback. "Later" hides it for a week. */
@Composable
fun FeedbackCard(open: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("feedback_card", Context.MODE_PRIVATE) }
    var visible by remember { mutableStateOf(System.currentTimeMillis() >= prefs.getLong("until", 0L)) }
    if (!visible) return

    // A small labelled pill on the right: love, bug, idea and snooze.
    Box(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 4.dp), contentAlignment = Alignment.CenterEnd) {
        Row(Modifier.glass(RoundedCornerShape(24.dp)).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Feedback", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 4.dp))
            listOf(
                Triple("Love it", Ic.Heart, FeedbackCategory.PRAISE),
                Triple("Something is broken", Ic.Bug, FeedbackCategory.BUG),
                Triple("I have an idea", Ic.Idea, FeedbackCategory.IDEA),
            ).forEach { (label, icon, category) ->
                IconButton(onClick = { FeedbackShortcut.category = category; open() }, modifier = Modifier.size(40.dp)) {
                    Icon(painterResource(icon), label, Modifier.size(20.dp), tint = androidx.compose.ui.graphics.Color(category.accent))
                }
            }
            IconButton(onClick = {
                prefs.edit().putLong("until", System.currentTimeMillis() + SNOOZE_MS).apply()
                visible = false
            }, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Close, "Ask about feedback later", Modifier.size(18.dp))
            }
        }
    }
}
