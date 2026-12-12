@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gitplay.app.ui.projects

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.CandidateFilter
import com.gitplay.app.data.ProjectCandidate
import com.gitplay.app.data.ProjectDetail
import com.gitplay.app.data.ProjectField
import com.gitplay.app.data.ProjectOption
import com.gitplay.app.data.toUserMessage
import com.gitplay.app.ui.ProjectViewModel
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.components.SearchField
import com.gitplay.app.ui.components.Tag
import com.gitplay.app.ui.edit.DropdownField
import com.gitplay.app.ui.theme.MonoFont
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Put cards on a board: pick an existing issue or pull request (search, filter, tap to add, keep adding),
 * or jot a quick draft card. Everything lands in the column you choose and shows on the board behind the sheet at once.
 */
@Composable
fun AddCardSheet(
    vm: ProjectViewModel,
    detail: ProjectDetail,
    field: ProjectField?,
    startOption: ProjectOption?,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var mode by remember { mutableIntStateOf(0) }
    var option by remember { mutableStateOf(startOption) }

    // Existing issue / pull request
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(CandidateFilter.ALL) }
    var results by remember { mutableStateOf<List<ProjectCandidate>>(emptyList()) }
    var searching by remember { mutableStateOf(true) }
    var searchError by remember { mutableStateOf<String?>(null) }
    val inFlight = remember { mutableStateListOf<String>() }
    var addError by remember { mutableStateOf<String?>(null) }
    val onBoard = remember(detail.items) { detail.items.mapNotNull { it.url?.lowercase() }.toSet() }

    // Draft card
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var savingDraft by remember { mutableStateOf(false) }
    var draftError by remember { mutableStateOf<String?>(null) }
    var justAdded by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(query, filter, mode) {
        if (mode != 0) return@LaunchedEffect
        if (query.isNotBlank()) delay(350)   // wait for a pause in typing; the previous search is cancelled
        searching = true
        searchError = null
        vm.candidates(query, filter).fold(
            onSuccess = { results = it },
            onFailure = { searchError = it.toUserMessage(); results = emptyList() },
        )
        searching = false
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.padding(horizontal = ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Add a card", style = MaterialTheme.typography.titleLarge)
                Text(
                    "To ${detail.title}. Add as many as you like, then tap Done.",
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                )
                Row { PillSwitch(listOf("Issue or PR", "Draft card"), mode) { mode = it } }
                if (field != null && field.options.isNotEmpty()) {
                    DropdownField(
                        label = "Add to ${field.name}",
                        value = option?.id.orEmpty(),
                        options = listOf("") + field.options.map { it.id },
                        onSelect = { id -> option = field.options.firstOrNull { it.id == id } },
                        labelFor = { id -> field.options.firstOrNull { it.id == id }?.name ?: "Default" },
                    )
                }
            }

            if (mode == 0) {
                SearchField(query, { query = it }, "Search issues and pull requests")
                FlowRow(
                    Modifier.padding(horizontal = ScreenPadding),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CandidateFilter.entries.forEach { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                    }
                }
                if (searching) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding))
                addError?.let {
                    Text(it, color = scheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = ScreenPadding))
                }
                Text(
                    if (query.isBlank()) "YOUR RECENT ACTIVITY" else "RESULTS",
                    style = MaterialTheme.typography.labelSmall, color = scheme.outline,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                when {
                    searchError != null -> Text(
                        searchError.orEmpty(), color = scheme.error, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    results.isEmpty() && !searching -> Text(
                        if (query.isBlank()) "Nothing recent. Search by title, number or repo:owner/name."
                        else "Nothing found. Try other words, or narrow it with repo:owner/name.",
                        style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    else -> Column {
                        results.forEach { c ->
                            val already = c.url.lowercase() in onBoard
                            CandidateRow(
                                c = c,
                                already = already,
                                busy = c.contentId in inFlight,
                                onClick = {
                                    if (already || c.contentId in inFlight) return@CandidateRow
                                    inFlight.add(c.contentId)
                                    addError = null
                                    scope.launch {
                                        vm.addExisting(c, field, option).onFailure { addError = it.toUserMessage() }
                                        inFlight.remove(c.contentId)
                                    }
                                },
                            )
                        }
                    }
                }
            } else {
                Column(Modifier.padding(horizontal = ScreenPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = title, onValueChange = { title = it; justAdded = null },
                        label = { Text("Title") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = body, onValueChange = { body = it },
                        label = { Text("Notes (optional)") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                    )
                    Text(
                        "A draft card lives only on this board. You can turn it into an issue on GitHub later.",
                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                    )
                    draftError?.let { Text(it, color = scheme.error, style = MaterialTheme.typography.bodySmall) }
                    justAdded?.let {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = scheme.primary)
                            Text("Added “$it”", style = MaterialTheme.typography.bodyMedium, color = scheme.primary)
                        }
                    }
                    Button(
                        onClick = {
                            val t = title
                            savingDraft = true; draftError = null
                            scope.launch {
                                vm.addDraft(t, body, field, option).fold(
                                    onSuccess = { justAdded = t.trim(); title = ""; body = "" },
                                    onFailure = { draftError = it.toUserMessage() },
                                )
                                savingDraft = false
                            }
                        },
                        enabled = title.isNotBlank() && !savingDraft,
                        modifier = Modifier.fillMaxWidth(),
                    ) { if (savingDraft) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Add draft card") }
                }
            }

            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding)) { Text("Done") }
        }
    }
}

@Composable
private fun CandidateRow(c: ProjectCandidate, already: Boolean, busy: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val look = c.asItem().look()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(16.dp))
            .clickable(enabled = !already && !busy, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(look.icon), null, Modifier.size(18.dp), tint = look.color)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "${c.repo} #${c.number}", style = MaterialTheme.typography.labelMedium, fontFamily = MonoFont,
                    color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                look.tag?.let { Tag(it, accent = look.color) }
            }
            Text(c.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            when {
                busy -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                already -> Icon(Icons.Default.Check, "Already on this board", Modifier.size(20.dp), tint = scheme.primary)
                else -> Icon(Icons.Default.Add, "Add to board", Modifier.size(22.dp), tint = scheme.onSurfaceVariant)
            }
        }
    }
}
