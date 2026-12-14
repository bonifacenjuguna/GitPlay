package com.gitplay.app.ui.space

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.OrgsState
import com.gitplay.app.data.OrgsStatus
import com.gitplay.app.data.Space
import com.gitplay.app.data.SpaceOrg
import com.gitplay.app.data.accentFor
import com.gitplay.app.data.orderSpaces
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.Tag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Show the filter box once the list is long enough to need it. */
private const val FILTER_FROM = 8

/** How many organizations get a warning number in the sheet (each costs two searches, kept for two minutes). */
private const val BADGE_COUNT = 3

/**
 * The Space switcher: you, then your organizations (pinned first, then recent, then A to Z), with a ⚠ number on the
 * first few when something there waits for you. Choosing a row changes the Space and nothing else.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpaceSheet(
    current: Space,
    personalLogin: String,
    personalAvatar: String,
    orgs: OrgsState,
    pinned: List<String>,
    recents: List<String>,
    loadBadge: suspend (String) -> Int?,
    onPick: (Space) -> Unit,
    onRetry: () -> Unit,
    onManage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ordered = remember(orgs.orgs, pinned, recents) { orderSpaces(orgs.orgs, pinned, recents) }
    var query by remember { mutableStateOf("") }
    val shown = remember(ordered, query) { if (query.isBlank()) ordered else ordered.filter { it.login.contains(query.trim(), ignoreCase = true) } }
    val badges = remember { mutableStateMapOf<String, Int?>() }
    LaunchedEffect(ordered) {
        // One organization after the other: gentle on the search limit, and the sheet is usable meanwhile.
        for (o in ordered.take(BADGE_COUNT)) {
            if (o.login !in badges) badges[o.login] = loadBadge(o.login)
        }
    }
    val dark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
            Text(
                "Switch space",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            if (ordered.size >= FILTER_FROM) {
                SearchField(query, { query = it }, "Filter organizations", Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                item(key = "personal") {
                    SpaceRow(
                        avatar = personalAvatar,
                        title = "You",
                        subtitle = "@$personalLogin · Personal",
                        role = null,
                        badge = null,
                        selected = current == Space.Personal,
                        accent = MaterialTheme.colorScheme.primary,
                        description = "You, personal space",
                        onClick = { onPick(Space.Personal) },
                    )
                }
                item(key = "divider") { HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) }
                if (orgs.status == OrgsStatus.LOADING && orgs.orgs.isEmpty()) {
                    items(3, key = { "skeleton-$it" }) { SkeletonRow() }
                }
                items(shown, key = { it.login }) { org ->
                    val space = Space.org(org.login)
                    SpaceRow(
                        avatar = org.avatarUrl,
                        title = org.login,
                        subtitle = "Organization",
                        role = org.roleLabel,
                        badge = badges[org.login]?.takeIf { it > 0 },
                        selected = space == current,
                        accent = Color(accentFor(org.login, dark).argb),
                        description = buildString {
                            append(org.login).append(", organization")
                            org.roleLabel?.let { append(", ").append(it.lowercase()) }
                            badges[org.login]?.takeIf { it > 0 }?.let { append(", $it waiting for you") }
                        },
                        onClick = { onPick(space) },
                    )
                }
                if (orgs.status == OrgsStatus.LOADED && orgs.orgs.isEmpty()) {
                    item(key = "none") {
                        Text(
                            "You’re not in any organization yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        )
                    }
                }
                if (orgs.status == OrgsStatus.FAILED) {
                    item(key = "failed") {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "Couldn’t refresh the list",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = onRetry) { Text("Retry") }
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onManage).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Manage organizations", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("→", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun SpaceRow(
    avatar: String,
    title: String,
    subtitle: String,
    role: String?,
    badge: Int?,
    selected: Boolean,
    accent: Color,
    description: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = if (selected) "$description, current space" else description
                this.selected = selected
            }
            .padding(horizontal = 24.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RingAvatar(avatar, 40.dp, accent)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        if (role != null) Tag(role, Modifier.padding(start = 8.dp))
        if (badge != null) Text(
            "⚠ $badge",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(start = 10.dp),
        )
        if (selected) {
            // Not only colour: a check mark and the word say which one you are in.
            Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Check, null, Modifier.size(18.dp), tint = accent)
                Text("Viewing", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 4.dp))
            }
        }
    }
}

@Composable
private fun SkeletonRow() {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(50)).alpha(0.5f).background(MaterialTheme.colorScheme.surfaceContainerHighest))
        Box(Modifier.padding(start = 14.dp).size(width = 120.dp, height = 14.dp).clip(RoundedCornerShape(7.dp)).alpha(0.5f).background(MaterialTheme.colorScheme.surfaceContainerHighest))
    }
}
