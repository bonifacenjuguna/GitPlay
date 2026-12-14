package com.gitplay.app.ui.components

import android.content.Context
import android.widget.Toast
import com.gitplay.app.data.AuthRepository

/**
 * Opens GitHub so the person can approve the permissions GitPlay is missing. Every Approve button goes through here.
 * Call it from the main thread (a composable scope or viewModelScope).
 */
suspend fun AuthRepository.approveInBrowser(context: Context, open: (String) -> Unit) {
    val upgrade = runCatching { beginScopeUpgrade() }.getOrNull() ?: return
    if (!upgrade.cleared) {
        Toast.makeText(
            context,
            "GitHub remembers your earlier approval and skips its page. Press Revoke next to GitPlay, then sign in again and approve.",
            Toast.LENGTH_LONG,
        ).show()
    }
    open(upgrade.url)
}
