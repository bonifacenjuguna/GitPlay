package com.gitplay.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.formatSize

/*
 * Shared building blocks for Settings, Notifications and About.
 *
 * Every screen is a stack of titled groups. A group is one rounded surface holding related rows,
 * separated by inset hairlines, with an optional explanatory footer underneath. Rows come in a few
 * fixed shapes (switch, navigation, choice, note) so the three screens read the same way.
 */

private val GroupShape = RoundedCornerShape(20.dp)

/** Collects the rows of one [SettingsGroup] so the group can place dividers between them. */
internal class GroupScope {
    val rows = mutableListOf<@Composable () -> Unit>()
    fun row(content: @Composable () -> Unit) {
        rows += content
    }
}

@Composable
internal fun SettingsGroup(
    title: String? = null,
    footer: String? = null,
    modifier: Modifier = Modifier,
    content: GroupScope.() -> Unit,
) {
    val scope = GroupScope().apply(content)
    if (scope.rows.isEmpty()) return
    Column(modifier.fillMaxWidth()) {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = ScreenPadding + 4.dp, end = ScreenPadding, top = 22.dp, bottom = 8.dp),
            )
        } else {
            Spacer(Modifier.height(14.dp))
        }
        Surface(
            modifier = Modifier.padding(horizontal = ScreenPadding).fillMaxWidth(),
            shape = GroupShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column {
                scope.rows.forEachIndexed { index, row ->
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = ScreenPadding),
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        )
                    }
                    row()
                }
            }
        }
        if (footer != null) {
            Text(
                footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = ScreenPadding + 4.dp, end = ScreenPadding + 4.dp, top = 8.dp),
            )
        }
    }
}

/** The base row: title, optional supporting text, optional leading and trailing content. */
@Composable
internal fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    prominent: Boolean = false,
    titleColor: Color = Color.Unspecified,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.6f)
            .let { if (onClick != null) it.clickable(enabled = enabled, onClick = onClick) else it },
        headlineContent = {
            Text(
                title,
                color = titleColor,
                style = if (prominent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            )
        },
        supportingContent = subtitle?.let { { Text(it) } },
        leadingContent = leading,
        trailingContent = trailing,
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
internal fun SwitchSetting(
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    SettingRow(
        title = title,
        subtitle = subtitle,
        enabled = enabled,
        onClick = { onChange(!checked) },
        trailing = {
            val scheme = MaterialTheme.colorScheme
            // Off must still look available: a clear outline and a solid thumb, not the faded look of a disabled switch.
            Switch(
                checked = checked,
                onCheckedChange = onChange,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    uncheckedThumbColor = scheme.onSurfaceVariant,
                    uncheckedTrackColor = scheme.onSurface.copy(alpha = 0.08f),
                    uncheckedBorderColor = scheme.onSurfaceVariant,
                ),
            )
        },
    )
}

/** A row that opens something: a dialog or screen inside the app (chevron) or outside it (arrow). */
@Composable
internal fun NavSetting(
    title: String,
    subtitle: String? = null,
    value: String? = null,
    external: Boolean = false,
    titleColor: Color = Color.Unspecified,
    onClick: () -> Unit,
) {
    SettingRow(
        title = title,
        subtitle = subtitle,
        titleColor = titleColor,
        onClick = onClick,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (value != null) {
                    Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (external) {
                    Icon(painterResource(Ic.OpenNew), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
    )
}

/** A row that holds its own control (segmented buttons, chips, a slider) under a title. */
@Composable
internal fun ChoiceBlock(
    title: String? = null,
    description: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (title != null) Text(title, style = MaterialTheme.typography.bodyLarge)
        if (description != null) {
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        content()
    }
}

/** Quiet explanatory text inside a group, used for empty states. */
@Composable
internal fun NoteRow(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 14.dp),
    )
}

/**
 * Data & privacy as three tiles side by side: how much is stored, and one clear button each.
 * A tile with nothing in it dims its button, so it is obvious what a tap would do before you tap.
 */
@Composable
internal fun DataPrivacyGroup(
    recents: Int,
    searches: Int,
    cacheBytes: Long,
    onClearRecents: () -> Unit,
    onClearSearches: () -> Unit,
    onClearCache: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            "Data & privacy",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = ScreenPadding + 4.dp, end = ScreenPadding, top = 22.dp, bottom = 8.dp),
        )
        Row(Modifier.padding(horizontal = ScreenPadding).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val size = formatSize(cacheBytes)
            DataTile(recents.toString(), null, "Recent", empty = recents == 0, onClear = onClearRecents, modifier = Modifier.weight(1f))
            DataTile(searches.toString(), null, "Searches", empty = searches == 0, onClear = onClearSearches, modifier = Modifier.weight(1f))
            DataTile(size.substringBefore(' '), size.substringAfter(' ', ""), "Cache", empty = cacheBytes <= 0, onClear = onClearCache, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun DataTile(value: String, unit: String?, label: String, empty: Boolean, onClear: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = GroupShape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(value) }
                    if (!unit.isNullOrEmpty()) withStyle(SpanStyle(fontSize = MaterialTheme.typography.labelMedium.fontSize)) { append(" $unit") }
                },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
            )
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onClear,
                enabled = !empty,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(34.dp),
            ) { Text("Clear", maxLines = 1) }
        }
    }
}
