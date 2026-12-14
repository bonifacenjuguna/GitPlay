@file:OptIn(ExperimentalFoundationApi::class)

package com.gitplay.app.ui.space

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.Space

/**
 * Which Space is on screen. Tap opens the switcher, long-press swaps to the previous Space. The touch target is 48 dp
 * high even though the pill is drawn 36 dp.
 */
@Composable
fun SpacePill(
    space: Space,
    label: String,
    avatarUrl: String,
    accent: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val description = if (space is Space.Org) "Space: $label, organization. Switch space." else "Space: Personal. Switch space."
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .combinedClickable(
                onClickLabel = "Switch space",
                onLongClickLabel = "Go back to the previous space",
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .semantics(mergeDescendants = true) {
                contentDescription = description
                role = Role.Button
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier
                .height(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                .padding(start = 5.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RingAvatar(avatarUrl, 28.dp, accent)
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).widthIn(max = 116.dp),
            )
            Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(20.dp))
        }
    }
}
