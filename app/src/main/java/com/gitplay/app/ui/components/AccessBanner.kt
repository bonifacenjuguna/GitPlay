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
fun AccessBanner(access: AccessStatus, onManage: () -> Unit, modifier: Modifier = Modifier) {
    var hidden by rememberSaveable { mutableStateOf(false) }
    if (!access.needsAttention || (hidden && !access.none)) return

    val colors = MaterialTheme.colorScheme
    val title: String
    val body: String
    val action: String
    if (access.none) {
        title = "GitPlay can’t see any repositories yet"
        body = "Choose which repositories to share with GitPlay on GitHub. Nothing is shared until you do."
        action = "Choose repositories"
    } else {
        title = "Some repositories may be missing"
        action = "Manage access"
        body = buildList {
            if (access.personalMissing) add("Your personal account isn’t connected.")
            if (access.limitedAccounts.isNotEmpty()) {
                add("Only selected repositories are shared on ${access.limitedAccounts.joinToString(", ")}.")
            }
            if (access.missingOrgs.isNotEmpty()) {
                val names = access.missingOrgs.take(3).joinToString(", ")
                val more = access.missingOrgs.size - 3
                add("Not connected: $names${if (more > 0) " +$more more" else ""}.")
            }
        }.joinToString(" ")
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
                    onClick = onManage,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.onTertiaryContainer, contentColor = colors.tertiaryContainer),
                ) { Text(action) }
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
