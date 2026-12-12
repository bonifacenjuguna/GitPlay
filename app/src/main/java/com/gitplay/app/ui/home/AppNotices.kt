package com.gitplay.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.FeedbackClient
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.glass
import okhttp3.OkHttpClient

@Composable
fun AppNotices() {
    val client = remember { FeedbackClient(OkHttpClient()) }
    val notices by produceState(emptyList<String>()) { value = client.announcements() }
    Column {
        notices.forEach {
            Text(
                it, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp).fillMaxWidth()
                    .glass(RoundedCornerShape(18.dp)).padding(14.dp),
            )
        }
    }
}
