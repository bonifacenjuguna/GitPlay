@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.gitplay.app.ui.feedback

import androidx.compose.material3.AlertDialog
import com.gitplay.app.data.WEB_BASE_URL
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.BuildConfig
import com.gitplay.app.data.FeedbackCategory
import com.gitplay.app.data.FeedbackDraft
import com.gitplay.app.data.FeedbackImpact
import com.gitplay.app.data.FeedbackRules
import com.gitplay.app.ui.components.BackTopBar
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.ScreenPadding
import com.gitplay.app.ui.edit.DiscardDialog
import com.gitplay.app.ui.edit.ErrorNote
import com.gitplay.app.ui.settings.SettingsGroup
import com.gitplay.app.ui.settings.SwitchSetting
import kotlinx.coroutines.launch

private fun FeedbackCategory.icon(): Int = when (this) {
    FeedbackCategory.BUG -> Ic.Bug
    FeedbackCategory.CRASH -> Ic.Crash
    FeedbackCategory.ERROR -> Ic.ErrorCircle
    FeedbackCategory.IDEA -> Ic.Idea
    FeedbackCategory.DESIGN -> Ic.Design
    FeedbackCategory.SPEED -> Ic.Speed
    FeedbackCategory.PRAISE -> Ic.Heart
    FeedbackCategory.OTHER -> Ic.MoreHoriz
}

private fun FeedbackCategory.color() = Color(accent)

@Composable
fun FeedbackScreen(
    vm: FeedbackViewModel,
    onBack: () -> Unit,
    onEmail: () -> Unit,
) {
    val draft by vm.draft.collectAsStateWithLifecycle()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    var confirmLeave by remember { mutableStateOf(false) }

    val needsConfirm = !draft.isEmpty && !ui.posted
    val leave: () -> Unit = {
        if (needsConfirm) {
            confirmLeave = true
        } else {
            onBack()
        }
    }
    BackHandler(enabled = needsConfirm) { confirmLeave = true }
    if (confirmLeave) {
        DiscardDialog(onDiscard = { confirmLeave = false; onBack() }, onStay = { confirmLeave = false }, what = "feedback")
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { BackTopBar("Send feedback", leave, subtitle = if (ui.posted) null else "Posted publicly") },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = ScreenPadding).imePadding().navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (ui.posted) {
                ThankYou(
                    pending = ui.pending,
                    onView = { uriHandler.openUri(vm.boardUrl(ui.postedId)) },
                    onAnother = vm::startOver,
                    onDone = onBack,
                )
            } else {
                Form(vm, draft, ui, onEmail, onBoard = { uriHandler.openUri(vm.boardUrl(null)) })
            }
            Spacer(Modifier.size(24.dp))
        }
    }
}

@Composable
private fun Form(
    vm: FeedbackViewModel,
    draft: FeedbackDraft,
    ui: FeedbackUi,
    onEmail: () -> Unit,
    onBoard: () -> Unit,
) {
    val category = draft.category
    val scheme = MaterialTheme.colorScheme
    // Set once Post is tapped too early; from then on whatever is missing turns red.
    var tried by remember { mutableStateOf(false) }
    val categoryView = remember { BringIntoViewRequester() }
    val titleFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val titleLeft = FeedbackRules.TITLE_MIN - draft.title.trim().length
    val bodyLeft = FeedbackRules.BODY_MIN - draft.body.trim().length
    fun need(left: Int, typed: String) = when {
        left <= 0 || (typed.isEmpty() && !tried) -> null
        else -> "$left more character${if (left == 1) "" else "s"} needed"
    }
    val titleNeed = need(titleLeft, draft.title)
    val bodyNeed = need(bodyLeft, draft.body)
    val goToMissing: () -> Unit = {
        when {
            category == null -> scope.launch { categoryView.bringIntoView() }
            titleLeft > 0 -> titleFocus.requestFocus()
            bodyLeft > 0 -> bodyFocus.requestFocus()
        }
    }

    Text(
        "Tell us what works and what doesn’t. Your post appears on our public feedback page, where others can like it.",
        style = MaterialTheme.typography.bodyMedium,
        color = scheme.onSurfaceVariant,
    )

    Block("What kind of feedback?") {
        FlowRow(modifier = Modifier.bringIntoViewRequester(categoryView), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FeedbackCategory.entries.forEach { c ->
                CategoryChip(c, selected = c == category) { vm.setCategory(c) }
            }
        }
        Text(
            category?.hint ?: "Choose the one that fits best. You can change it any time.",
            style = MaterialTheme.typography.bodySmall,
            color = if (category != null) category.color() else scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 10.dp, start = 2.dp).animateContentSize(),
        )
    }

    OutlinedTextField(
        value = draft.title,
        onValueChange = vm::setTitle,
        label = { Text("Title") },
        placeholder = { Text(category?.titleExample ?: "A short summary") },
        supportingText = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(draft.titleProblem() ?: draft.linksProblem() ?: titleNeed ?: " ")
                Text("${draft.title.trim().length}/${FeedbackRules.TITLE_MAX}")
            }
        },
        isError = draft.titleProblem() != null || (tried && titleLeft > 0),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().focusRequester(titleFocus),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )

    OutlinedTextField(
        value = draft.body,
        onValueChange = vm::setBody,
        label = { Text(category?.detailsLabel ?: "Details") },
        placeholder = { Text(category?.detailsHint ?: "What happened, or what would you like?") },
        supportingText = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(draft.bodyProblem() ?: bodyNeed ?: " ")
                Text("${draft.body.trim().length}/${FeedbackRules.BODY_MAX}")
            }
        },
        isError = draft.bodyProblem() != null || (tried && bodyLeft > 0),
        modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp).focusRequester(bodyFocus),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )

    if (category?.technical == true) {
        OutlinedTextField(
            value = draft.steps,
            onValueChange = vm::setSteps,
            label = { Text("Steps to reproduce (optional)") },
            placeholder = { Text("1. Open a pull request\n2. Tap Files changed\n3. Scroll down") },
            supportingText = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(draft.stepsProblem() ?: " ")
                    Text("${draft.steps.trim().length}/${FeedbackRules.STEPS_MAX}")
                }
            },
            isError = draft.stepsProblem() != null,
            modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Block("How much does it get in your way?") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FeedbackImpact.entries.forEach { impact ->
                    FilterChip(
                        selected = draft.impact == impact,
                        onClick = { vm.setImpact(if (draft.impact == impact) null else impact) },
                        label = { Text(impact.label) },
                    )
                }
            }
        }
    }

    category?.let { ScreenshotPicker(vm, it) }

    Block("Where in the app? (optional)") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FeedbackRules.AREAS.forEach { area ->
                FilterChip(
                    selected = draft.area == area,
                    onClick = { vm.setArea(if (draft.area == area) null else area) },
                    label = { Text(area) },
                )
            }
        }
    }

    val login = vm.login
    val canName = !login.isNullOrBlank()
    SettingsGroup(
        footer = "Everything on this page becomes public. We never show your email address or account details.",
    ) {
        row {
            SwitchSetting(
                title = "Post anonymously",
                subtitle = when {
                    !canName -> "Shown as Anonymous"
                    draft.anonymous -> "Shown as Anonymous"
                    else -> "Shown as @$login"
                },
                checked = draft.anonymous || !canName,
                enabled = canName,
                onChange = vm::setAnonymous,
            )
        }
        if (category?.technical == true) {
            row {
                SwitchSetting(
                    title = "Include device details",
                    subtitle = "${vm.device.model} · ${vm.device.android}. GitPlay ${BuildConfig.VERSION_NAME} is always included.",
                    checked = draft.attachDevice,
                    onChange = vm::setAttachDevice,
                )
            }
        }
    }

    ui.error?.let { message ->
        ErrorNote(message)
    }

    val blocker = draft.blocker()
    // A live checklist above the button: what is done, what is left, tap to jump there.
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        listOf("Category" to (category != null), "Title" to (titleLeft <= 0), "Details" to (bodyLeft <= 0)).forEach { (label, done) ->
            FilterChip(
                selected = done,
                onClick = { if (!done) { tried = true; goToMissing() } },
                label = { Text(if (done) "✓ $label" else "○ $label", color = if (tried && !done) scheme.error else scheme.onSurface) },
            )
        }
    }
    if (blocker != null && (tried || !draft.isEmpty)) {
        Text(
            "Before posting: $blocker",
            style = MaterialTheme.typography.bodyMedium,
            color = if (tried) scheme.error else scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    var askTerms by remember { mutableStateOf(false) }
    val terms = LocalUriHandler.current
    if (askTerms) AlertDialog(
        onDismissRequest = { askTerms = false },
        title = { Text("Terms of Use") },
        text = {
            Column {
                Text("Posts are public. Abusive, sexual, illegal or private content is not allowed and will be removed.")
                TextButton(onClick = { terms.openUri("$WEB_BASE_URL/terms") }) { Text("Read the Terms") }
            }
        },
        confirmButton = { TextButton(onClick = { askTerms = false; vm.submit() }) { Text("Accept and post") } },
        dismissButton = { TextButton(onClick = { askTerms = false }) { Text("Cancel") } },
    )

    Button(
        onClick = {
            if (blocker == null) askTerms = true else {
                tried = true
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                goToMissing()
            }
        },
        enabled = !ui.sending,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        if (ui.sending) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = androidx.compose.material3.LocalContentColor.current)
            Spacer(Modifier.width(10.dp))
            Text("Posting…")
        } else {
            Icon(painterResource(Ic.Send), null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Post feedback")
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onEmail) {
            Icon(painterResource(Ic.Mail), null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (ui.offerEmail) "Email it instead" else "Email privately")
        }
        TextButton(onClick = onBoard) {
            Icon(painterResource(Ic.Public), null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("See the board")
        }
    }
}

@Composable
private fun Block(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 2.dp, bottom = 8.dp),
        )
        content()
    }
}

/** A category tile: the colour of its tag on the website, so a post looks the same in both places. */
@Composable
private fun CategoryChip(category: FeedbackCategory, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val accent = category.color()
    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = Modifier
            .clip(shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        shape = shape,
        color = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else scheme.outlineVariant),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(painterResource(category.icon()), null, Modifier.size(18.dp), tint = accent)
            Text(
                category.label,
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurface,
            )
        }
    }
}

@Composable
private fun ThankYou(pending: Boolean, onView: () -> Unit, onAnother: () -> Unit, onDone: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(Unit) { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    val pop by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "thanks-pop",
    )
    Column(
        Modifier.fillMaxWidth().padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(84.dp).scale(0.6f + 0.4f * pop).clip(CircleShape).background(scheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(Ic.CheckCircle), null, Modifier.size(42.dp), tint = scheme.onPrimaryContainer)
        }
        Text(if (pending) "Thanks, it’s in review" else "Thanks, it’s live", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            if (pending) "A moderator will check it before it appears on the public page." else "Your feedback is on the public page now. Others can like it, and every post gets read.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(6.dp))
        if (!pending) Button(onClick = onView, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Icon(painterResource(Ic.OpenNew), null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("View it on the website")
        }
        OutlinedButton(onClick = onAnother, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text("Send another")
        }
        TextButton(onClick = onDone) { Text("Done") }
    }
}
