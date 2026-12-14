package com.gitplay.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gitplay.app.ui.AccessStatus

/**
 * Explains why repositories may be missing and sends the user to GitHub to fix it.
 * GitHub App tokens only see repositories where the app is installed, so this is the "permission page" shortcut.
 */
@Composable
fun AccessBanner(access: AccessStatus, onManage: () -> Unit, modifier: Modifier = Modifier, onApprove: () -> Unit = {}) {
    var hidden by rememberSaveable { mutableStateOf(false) }
    if (!access.needsAttention || (hidden && !access.none)) return

    val colors = MaterialTheme.colorScheme
    val onlyScopes = access.scopeIssue && !access.repoIssue && !access.permissionIssue && !access.none
    val title: String
    val body: String
    val action: String
    if (access.none) {
        title = "GitPlay can’t see any repositories yet"
        body = "Repository access: GitPlay isn’t installed on any of your accounts. Choose which repositories to share with it on GitHub. Nothing is shared until you do."
        action = "Choose repositories"
    } else {
        // Say which of the two it is: repositories GitPlay can't see, permissions it hasn't been given, or both.
        title = when {
            onlyScopes -> "GitPlay needs your approval"
            access.repoIssue && access.permissionIssue -> "Repository access and permissions need attention"
            access.permissionIssue -> "GitPlay is missing some permissions"
            else -> "Some repositories may be missing"
        }
        action = when {
            onlyScopes -> "Approve"
            access.permissionIssue && !access.repoIssue -> "Review permissions"
            else -> "Manage access"
        }
        body = buildList {
            if (access.repoIssue) {
                val repoLines = buildList {
                    if (access.personalMissing) add("your personal account isn’t connected")
                    if (access.limitedAccounts.isNotEmpty()) {
                        add("only selected repositories are shared on ${access.limitedAccounts.joinToString(", ") { "@$it" }}")
                    }
                    if (access.missingOrgs.isNotEmpty()) {
                        val names = access.missingOrgs.take(3).joinToString(", ") { "@$it" }
                        val more = access.missingOrgs.size - 3
                        add("not connected: $names${if (more > 0) " +$more more" else ""}")
                    }
                }
                add("Repository access: " + repoLines.joinToString("; ").replaceFirstChar { it.uppercase() } + ".")
            }
            if (access.permissionIssue) {
                val byAccount = access.missingPermissions.groupBy { it.account }
                val lines = byAccount.entries.take(3).joinToString(" ") { (account, list) ->
                    "On @$account: ${list.take(4).joinToString(", ") { it.label }}${if (list.size > 4) " +${list.size - 4} more" else ""}."
                }
                val effects = access.missingPermissions.map { it.unlocks }.distinct().take(3).joinToString(", ")
                add("Permissions missing. $lines Without them GitPlay can’t $effects. Approve them on GitHub, then sign out and back in.")
            }
            if (access.scopeIssue) {
                val names = access.missingScopes.take(3).joinToString(", ") { it.title }
                val effects = access.missingScopes.map { it.unlocks }.distinct().take(3).joinToString(", ")
                add("To approve: $names. Without it GitPlay can’t $effects. Tap Approve and confirm on GitHub; nothing needs revoking.")
            }
        }.joinToString("\n\n")
    }

    Card(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = if (onlyScopes) onApprove else onManage,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.onTertiaryContainer, contentColor = colors.tertiaryContainer),
                ) { Text(action) }
                if (access.scopeIssue && !onlyScopes) {
                    Button(
                        onClick = onApprove,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.onTertiaryContainer, contentColor = colors.tertiaryContainer),
                    ) { Text("Approve") }
                }
                if (!access.none) {
                    TextButton(
                        onClick = { hidden = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.onTertiaryContainer),
                    ) { Text("Hide") }
                }
            }
        }
    }
}
