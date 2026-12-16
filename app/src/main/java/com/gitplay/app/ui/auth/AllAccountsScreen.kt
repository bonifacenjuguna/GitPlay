package com.gitplay.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitplay.app.AppContainer
import com.gitplay.app.GitPlayApp
import com.gitplay.app.data.*
import com.gitplay.app.ui.components.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

private class Combined(val items: List<CombinedItem>, val unreachable: List<String>)

/** Reviews and assigned items of GitHub and every connected account. A platform that fails is named, never silently skipped. */
private suspend fun loadCombined(container: AppContainer): Combined = coroutineScope {
    val jobs = ArrayList<kotlinx.coroutines.Deferred<Pair<String, List<CombinedItem>?>>>()
    if (container.tokenStore.get() != null) jobs += async {
        "GitHub" to try {
            fun map(kind: CombinedKind, list: List<com.gitplay.app.data.model.GhIssue>) = list.map {
                CombinedItem("GH", "github", kind, it.repositoryUrl.orEmpty().substringAfter("/repos/", ""), it.number.toString(), it.title, it.htmlUrl)
            }
            val reviews = async { container.gitHub.searchIssues("is:pr is:open review-requested:@me archived:false", 1, 20).first }
            val assigned = async { container.gitHub.searchIssues("is:open assignee:@me archived:false", 1, 20).first }
            map(CombinedKind.REVIEW, reviews.await()) + map(CombinedKind.ASSIGNED, assigned.await())
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    }
    for (account in container.providers.accounts.value) {
        val host = container.providers.host(account) ?: continue
        jobs += async {
            val label = if (account.server.isNotBlank()) "${account.provider.label} (${account.server})" else account.provider.label
            label to try {
                val links = host as? ReviewHost
                fun pulls(list: List<HostThread>, kind: CombinedKind) = list.mapNotNull { t ->
                    val repo = t.repo ?: return@mapNotNull null
                    CombinedItem(account.provider.mark, account.id, kind, repo.path, t.number, t.title, links?.pullLink(repo, t.number).orEmpty())
                }
                val reviews = when (host) {
                    is GitLabHost -> host.toReview(account.handle)
                    is BitbucketHost -> host.toReview()
                    is AzureHost -> host.toReview()
                    else -> emptyList()
                }
                // Bitbucket has no issues of its own, so its assigned list is empty.
                val assigned = if (host is BitbucketHost) emptyList() else (host as? WriteHost)?.mine(false).orEmpty()
                pulls(reviews, CombinedKind.REVIEW) + assigned.map {
                    CombinedItem(account.provider.mark, account.id, CombinedKind.ASSIGNED, it.repo?.path.orEmpty(), it.number, it.title, assignedItemUrl(account, it.repo, it.number))
                }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        }
    }
    val done = jobs.map { it.await() }
    Combined(orderCombined(done.flatMap { it.second.orEmpty() }), done.filter { it.second == null }.map { it.first })
}

/** One Home for every connected account: what waits for your review and what is assigned to you, each row marked GH, GL, BB or AZ. */
@Composable
fun AllAccountsScreen(onBack: () -> Unit) {
    val container = (LocalContext.current.applicationContext as GitPlayApp).container
    val accounts by container.providers.accounts.collectAsState()
    var stamp by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var data by remember { mutableStateOf<Combined?>(null) }
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val alerts by container.pipelines.reviewAlerts.collectAsState()
    var only by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(stamp, accounts.size) {
        loading = true
        val loaded = loadCombined(container)
        data = loaded
        loading = false
        // Keep the badge, the widget and the new-request alerts in step with what was just shown.
        if (loaded.unreachable.isEmpty()) {
            val reviews = loaded.items.filter { it.kind == CombinedKind.REVIEW }.map { PendingReview(it.mark, it.repo, it.number, it.title, it.url) }
            container.pipelines.setReviews(reviews.take(20))
            container.pipelines.markSeen(reviews.filter { it.mark != "GH" }.map { reviewKey(it) })
        }
    }
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        BackTopBar("All accounts", onBack)
        GitPullToRefresh(isRefreshing = loading, onRefresh = { stamp++ }, modifier = Modifier.weight(1f)) {
            val d = data
            val shown = d?.items.orEmpty().filter { only == null || it.mark == only }
            when {
                d == null -> SkeletonList(rows = 4)
                d.items.isEmpty() -> MessageState(
                    androidx.compose.ui.res.painterResource(Ic.CheckCircle),
                    if (d.unreachable.isEmpty()) "All clear" else "Nothing to show",
                    if (d.unreachable.isEmpty()) "Nothing is waiting for your review or assigned to you on any account."
                    else "Couldn't reach ${d.unreachable.joinToString(", ")}. Pull down to try again.",
                    Modifier.padding(top = 48.dp),
                )
                else -> LazyColumn(contentPadding = PaddingValues(start = ScreenPadding, end = ScreenPadding, top = 4.dp, bottom = 24.dp)) {
                    item {
                        val marks = d.items.map { it.mark }.distinct()
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (marks.size > 1) {
                                FilterChip(selected = only == null, onClick = { only = null }, label = { Text("All ${d.items.size}") })
                                marks.forEach { m ->
                                    FilterChip(selected = only == m, onClick = { only = if (only == m) null else m }, label = { Text("$m ${d.items.count { it.mark == m }}") })
                                }
                            }
                            if (accounts.isNotEmpty()) {
                                FilterChip(selected = alerts, onClick = {
                                    container.pipelines.setReviewAlerts(!alerts)
                                    com.gitplay.app.notify.PipelineWatcher.sync(context)
                                }, label = { Text("Review alerts") })
                            }
                        }
                    }
                    if (d.unreachable.isNotEmpty()) item {
                        Text("Couldn't reach ${d.unreachable.joinToString(", ")}", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = scheme.error)
                    }
                    for (kind in CombinedKind.entries) {
                        val rows = shown.filter { it.kind == kind }
                        if (rows.isEmpty()) continue
                        item {
                            Text(
                                if (kind == CombinedKind.REVIEW) "Needs your review" else "Assigned to you",
                                Modifier.padding(top = 14.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = scheme.onSurfaceVariant,
                            )
                        }
                        items(rows, key = { "${it.account}|${it.kind}|${it.repo}|${it.number}" }) { row ->
                            Row(
                                Modifier.fillMaxWidth().rowRule().clickable(enabled = row.url.startsWith("https://")) { uri.openUri(row.url) }.padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                val color = Color(markColor(row.mark))
                                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 7.dp, vertical = 3.dp)) {
                                    Text(row.mark, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = color)
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(row.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        listOf(row.repo, if (row.number.isBlank()) "" else "#${row.number}").filter { it.isNotBlank() }.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
