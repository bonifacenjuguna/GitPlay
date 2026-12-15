@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.gitplay.app.ui.components

import androidx.compose.foundation.clickable
import android.os.SystemClock
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalUriHandler
import com.gitplay.app.ui.AccessStatus
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.gitplay.app.BuildConfig
import com.gitplay.app.ui.PageState

// ---------- Top bars ----------

/** The one top bar used on every pushed screen: back arrow, title (+ optional subtitle) and actions. */
@Composable
fun BackTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onSubtitleClick: (() -> Unit)? = null,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    TopAppBar(
        expandedHeight = 52.dp,
        modifier = modifier,
        title = { if (onSubtitleClick != null) Box(Modifier.clickable(onClick = onSubtitleClick)) { TitleBlock(title, subtitle) } else TitleBlock(title, subtitle) },
        navigationIcon = {
            GlassCapsule { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
        },
        actions = { GlassCapsule { actions() } },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
        ),
    )
}

/**
 * Replaces a screen's top bar while rows are selected: close, "N selected", select all, and the actions that apply
 * to the selection.
 */
@Composable
fun SelectionTopBar(
    count: Int,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    allSelected: Boolean,
    modifier: Modifier = Modifier,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    TopAppBar(
        modifier = modifier,
        title = { Text("$count selected", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            GlassCapsule { IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Cancel selection") } }
        },
        actions = {
            GlassCapsule {
                IconButton(onClick = onSelectAll) {
                    Icon(painterResource(Ic.SelectAll), if (allSelected) "Deselect all" else "Select all")
                }
                actions()
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
        ),
    )
}

/** Top bar for the four main tabs: hamburger on the left opens the navigation drawer. */
@Composable
fun MenuTopBar(
    title: String,
    onMenu: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    // No account or Space switch up here: the side menu does that. Tabs write their own name; Home passes an empty title.
    TopAppBar(
        expandedHeight = 52.dp,
        modifier = modifier,
        title = { if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        // Only the start screen carries the hamburger; the other tabs pass null.
        navigationIcon = {
            if (onMenu != null) GlassCapsule { IconButton(onClick = onMenu) { Icon(Icons.Default.Menu, "Open menu") } }
        },
        actions = { GlassCapsule { actions() } },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
        ),
    )
}

@Composable
private fun TitleBlock(title: String, subtitle: String?) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------- States ----------

/**
 * The wait for a screen's content. Pass a [label] ("Opening notes.txt…") so it's clear the app is working
 * and hasn't frozen; [detail] adds a second, quieter line (for example that big files take longer).
 */
@Composable
fun LoadingState(modifier: Modifier = Modifier, label: String? = null, detail: String? = null) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (label == null) {
            LoadingIndicator()
        } else {
            Column(
                Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                LoadingIndicator()
                Text(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (detail != null) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** The same notice as [BusyOverlay], as a dialog: it sits above everything and blocks Back and taps until [label]'s work is done. */
@Composable
fun BusyDialog(label: String, detail: String? = null) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = {},
        properties = androidx.compose.ui.window.DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), tonalElevation = 6.dp) {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                Column {
                    Text(label, style = MaterialTheme.typography.titleSmall)
                    if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * A notice over the current screen while something takes a moment (copying a file, saving, deleting). It dims the
 * screen and swallows taps so nothing is pressed twice, and says what is happening.
 */
@Composable
fun BusyOverlay(label: String, modifier: Modifier = Modifier, detail: String? = null) {
    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), tonalElevation = 6.dp, shadowElevation = 8.dp) {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                Column {
                    Text(label, style = MaterialTheme.typography.titleSmall)
                    if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun MessageState(
    icon: Painter,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, Modifier.size(28.dp), tint = tint)
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val kind = remember(message) { com.gitplay.app.data.ErrorKind.of(message) }
    // Load again by itself the moment the connection is back, so nobody has to find the button.
    // (A signed-out session can't be fixed by reloading, so that one waits.)
    if (kind != com.gitplay.app.data.ErrorKind.SESSION) {
        val latestRetry by androidx.compose.runtime.rememberUpdatedState(onRetry)
        LaunchedEffect(Unit) { com.gitplay.app.data.NetworkMonitor.reconnected.collect { latestRetry() } }
    }
    MessageState(
        icon = rememberVectorPainter(Icons.Default.Warning),
        title = when (kind) {
            com.gitplay.app.data.ErrorKind.OFFLINE -> "You’re offline"
            com.gitplay.app.data.ErrorKind.SESSION -> "Session expired"
            com.gitplay.app.data.ErrorKind.RATE_LIMIT -> "GitHub needs a pause"
            com.gitplay.app.data.ErrorKind.GENERIC -> "Couldn’t load data"
        },
        message = if (kind == com.gitplay.app.data.ErrorKind.OFFLINE) "$message It will reload when you’re back online." else message,
        modifier = modifier,
        actionLabel = "Try again",
        onAction = onRetry,
        tint = if (kind == com.gitplay.app.data.ErrorKind.GENERIC) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** A slim bar that appears only while the phone has no network. Takes no space when online. */
@Composable
fun OfflineBanner(modifier: Modifier = Modifier) {
    val online by com.gitplay.app.data.NetworkMonitor.online.collectAsStateWithLifecycle()
    androidx.compose.animation.AnimatedVisibility(visible = !online, modifier = modifier) {
        Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
            Row(
                Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(Ic.CloudOff), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
                Spacer(Modifier.width(8.dp))
                Text("You’re offline", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

/**
 * For the content under the offline bar. The bar already covers the status bar, so the pages below it must not add
 * that space a second time. Shared by the GitHub shell and the GitLab, Bitbucket and Azure DevOps screens.
 */
@Composable
fun Modifier.belowOfflineBanner(): Modifier {
    val online by com.gitplay.app.data.NetworkMonitor.online.collectAsStateWithLifecycle()
    return if (online) this else this.consumeWindowInsets(WindowInsets.statusBars)
}

@Composable
fun EmptyRepositories(modifier: Modifier = Modifier, onManageAccess: (() -> Unit)? = null, access: AccessStatus? = null) {
    val uriHandler = LocalUriHandler.current
    // Say why the list is empty when we know: not installed anywhere, only some repositories shared, or a permission missing.
    val message = when {
        access?.none == true ->
            "Repository access: GitPlay isn’t installed on any of your accounts yet. Choose which repositories to share on GitHub, then pull to refresh."
        access?.repoIssue == true && access.permissionIssue ->
            "GitPlay is installed, but it needs both repository access and permissions. Open Manage repository access, check both, then pull to refresh."
        access?.repoIssue == true ->
            "GitPlay is installed, but it can only see the repositories you selected. Add more on GitHub, then pull to refresh."
        access?.permissionIssue == true ->
            "GitPlay can see your account, but it hasn’t been given some permissions, so lists may be empty. Approve them on GitHub, then sign out and back in."
        else ->
            "GitPlay shows repositories that the GitPlay GitHub App can access. Grant access on GitHub, then pull to refresh."
    }
    MessageState(
        icon = painterResource(Ic.Book),
        title = "No repositories yet",
        message = message,
        modifier = modifier,
        actionLabel = "Manage repository access",
        onAction = onManageAccess ?: { uriHandler.openUri(installUrl()) },
    )
}

/** Where the user grants GitPlay access to repositories. */
fun installUrl(): String =
    if (BuildConfig.GITHUB_APP_SLUG.isNotBlank()) "https://github.com/apps/${BuildConfig.GITHUB_APP_SLUG}/installations/new"
    else "https://github.com/settings/installations"

@Composable
fun GitPullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    // Stays up for a minimum time, so a fast or silent refresh never just blinks away.
    var pulledAt by remember { mutableLongStateOf(0L) }
    val shown = isRefreshing || pulledAt != 0L
    LaunchedEffect(pulledAt, isRefreshing) {
        if (pulledAt != 0L && !isRefreshing) {
            delay((800 - (SystemClock.uptimeMillis() - pulledAt)).coerceAtLeast(0))
            pulledAt = 0L
        }
    }
    val haptics = LocalHapticFeedback.current
    val armed by remember { derivedStateOf { state.distanceFraction >= 1f } }
    LaunchedEffect(armed) { if (armed && !shown) haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    PullToRefreshBox(
        isRefreshing = shown,
        onRefresh = { pulledAt = SystemClock.uptimeMillis(); onRefresh() },
        modifier = modifier,
        state = state,
        indicator = {
            // A glass droplet that falls with the finger and stretches past the trigger point.
            Box(
                Modifier.align(Alignment.TopCenter).graphicsLayer {
                    val f = state.distanceFraction
                    translationY = f.coerceAtMost(1.6f) * 68.dp.toPx() - 52.dp.toPx()
                    alpha = (f * 1.6f).coerceIn(0f, 1f)
                    val stretch = (f - 1f).coerceIn(0f, 0.6f)
                    scaleX = (0.6f + 0.4f * f.coerceIn(0f, 1f)) - stretch * 0.12f
                    scaleY = (0.6f + 0.4f * f.coerceIn(0f, 1f)) + stretch * 0.25f
                }
                    .size(44.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
                    .border(1.dp, glassRim(), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (shown) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                } else {
                    CircularProgressIndicator(
                        progress = { state.distanceFraction.coerceIn(0f, 1f) },
                        modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp,
                    )
                }
            }
        },
    ) {
        // Lets empty and error states, which don't scroll themselves, be pulled too.
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
        content()
    }
}

// ---------- Paging ----------

/** Adds a "loading more" footer to a LazyColumn that triggers [onMore] as soon as it scrolls into view. */
fun LazyListScope.pagerFooter(state: PageState<*>, onMore: () -> Unit, onRetry: () -> Unit) {
    if (state.items.isEmpty()) return
    if (state.error != null) {
        item(key = "pager-error") {
            val latestRetry by androidx.compose.runtime.rememberUpdatedState(onRetry)
            LaunchedEffect(Unit) { com.gitplay.app.data.NetworkMonitor.reconnected.collect { latestRetry() } }
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(state.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onRetry) { Text("Try again") }
            }
        }
        return
    }
    if (!state.endReached) {
        item(key = "pager-more-${state.items.size}") {
            LaunchedEffect(Unit) { onMore() }
            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
            }
        }
    }
}

// ---------- Small pieces ----------

@Composable
fun Avatar(
    url: String,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = CircleShape,
    onViewProfile: (() -> Unit)? = null,
    openable: Boolean = true,
) {
    val show = androidx.compose.runtime.remember(url) { androidx.compose.runtime.mutableStateOf(false) }
    // Tiny repository icons stay part of their row; anything bigger opens full screen.
    val canOpen = openable && url.isNotBlank() && size >= 28.dp
    AsyncImage(
        model = url.ifBlank { null },
        contentDescription = "Avatar",
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(if (canOpen) Modifier.clickable { show.value = true } else Modifier),
    )
    if (show.value) AvatarViewer(url, onViewProfile) { show.value = false }
}

@Composable
fun VisibilityBadge(isPrivate: Boolean, modifier: Modifier = Modifier) {
    val container = if (isPrivate) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (isPrivate) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(shape = MaterialTheme.shapes.small, color = container, modifier = modifier) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            if (isPrivate) Icon(Icons.Default.Lock, null, Modifier.size(12.dp), tint = content)
            else Icon(painterResource(Ic.Public), null, Modifier.size(12.dp), tint = content)
            Spacer(Modifier.size(4.dp))
            Text(if (isPrivate) "Private" else "Public", style = MaterialTheme.typography.labelSmall, color = content)
        }
    }
}

@Composable
fun LanguageDot(language: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(languageColor(language)))
        Spacer(Modifier.size(6.dp))
        Text(language, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Floating glass control that holds top bar buttons. */
@Composable
private fun GlassCapsule(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.padding(horizontal = 6.dp).liquidGlass(CircleShape, 28.dp, rememberAmbient()),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
