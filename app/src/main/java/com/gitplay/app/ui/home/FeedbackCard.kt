package com.gitplay.app.ui.home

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

    Column(
        Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp).fillMaxWidth()
            .glass(RoundedCornerShape(24.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("How’s GitPlay treating you?", style = MaterialTheme.typography.titleMedium)
                Text("You’re testing the beta. Your note shapes it.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = {
                prefs.edit().putLong("until", System.currentTimeMillis() + SNOOZE_MS).apply()
                visible = false
            }) { Text("Later") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                Triple("Love it", Ic.Heart, FeedbackCategory.PRAISE),
                Triple("Broken", Ic.Bug, FeedbackCategory.BUG),
                Triple("Idea", Ic.Idea, FeedbackCategory.IDEA),
            ).forEach { (label, icon, category) ->
                FilledTonalButton(
                    onClick = { FeedbackShortcut.category = category; open() },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                ) {
                    Icon(painterResource(icon), null, Modifier.size(18.dp), tint = androidx.compose.ui.graphics.Color(category.accent))
                    Spacer(Modifier.width(6.dp))
                    Text(label, maxLines = 1)
                }
            }
        }
    }
}
