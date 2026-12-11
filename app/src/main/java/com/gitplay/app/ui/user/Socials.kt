package com.gitplay.app.ui.user

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.liquidGlass
import com.gitplay.app.ui.components.rememberAmbient

private fun full(url: String) = if (url.startsWith("http")) url else "https://$url"

/** The site's own icon, fetched through Google's favicon service. */
@Composable
fun SiteIcon(url: String) {
    val host = android.net.Uri.parse(full(url.trim())).host.orEmpty()
    AsyncImage("https://www.google.com/s2/favicons?sz=128&domain=$host", host, Modifier.size(24.dp).clip(CircleShape))
}

@Composable
fun SocialRow(twitter: String?, links: List<String>) {
    val uriHandler = LocalUriHandler.current
    val x = twitter?.takeIf { it.isNotBlank() }?.let { "https://x.com/$it" }
    val all = (listOfNotNull(x) + links).distinctBy { it.lowercase().replace("twitter.com", "x.com").trimEnd('/') }
    if (all.isEmpty()) return
    Row(Modifier.padding(horizontal = ScreenPadding), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        all.forEach { url ->
            Box(
                Modifier.size(48.dp).liquidGlass(CircleShape, 24.dp, rememberAmbient()).clip(CircleShape)
                    .clickable { runCatching { uriHandler.openUri(full(url)) } },
                contentAlignment = Alignment.Center,
            ) { SiteIcon(url) }
        }
    }
}
