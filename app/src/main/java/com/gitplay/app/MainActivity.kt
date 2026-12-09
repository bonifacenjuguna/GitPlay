package com.gitplay.app

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.data.RepoRef
import com.gitplay.app.ui.GitPlayRoot
import com.gitplay.app.ui.theme.GitPlayTheme
import com.gitplay.app.ui.theme.isDarkFor

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as GitPlayApp).container
        handleLink(intent)
        setContent {
            val mode by container.prefs.themeMode.collectAsStateWithLifecycle()
            val dark = isDarkFor(mode)
            // Keep status / navigation bar icons readable when the in-app theme differs from the system theme.
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
            }
            GitPlayTheme(darkTheme = dark) {
                GitPlayRoot(container)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLink(intent)
    }

    private fun handleLink(intent: Intent?) {
        val data = intent?.data ?: return
        when {
            data.scheme == "gitplay" && data.host == "auth" -> {
                intent.data = null // consume it so a rotation doesn't process it twice
                (application as GitPlayApp).container.auth.finishWebLogin(data.getQueryParameter("d"))
            }
            data.scheme == "https" && data.host in GITHUB_HOSTS -> {
                intent.data = null
                handleGitHubLink(data)
            }
        }
    }

    /** github.com/{owner}/{repo}, and its issue / pull request links, open inside GitPlay; anything else goes to the browser. */
    private fun handleGitHubLink(uri: Uri) {
        val segments = uri.pathSegments
        val owner = segments.getOrNull(0)
        val repo = segments.getOrNull(1)?.removeSuffix(".git")
        if (owner != null && !repo.isNullOrBlank() && owner.lowercase() !in RESERVED_ROOTS) {
            val number = segments.getOrNull(3)?.toIntOrNull()
            val kind = when (segments.getOrNull(2)) {
                "issues" -> "issue"
                "pull" -> "pull"
                else -> null
            }
            val ref = if (kind != null && number != null) RepoRef(owner, repo, kind, number) else RepoRef(owner, repo)
            (application as GitPlayApp).container.pendingRepo.value = ref
        } else {
            openInBrowser(uri)
        }
    }

    private fun openInBrowser(uri: Uri) {
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
        val browser = packageManager.queryIntentActivities(probe, PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }
            .firstOrNull { it != packageName }
        val open = Intent(Intent.ACTION_VIEW, uri).apply {
            if (browser != null) setPackage(browser)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(open) }
    }

    private companion object {
        val GITHUB_HOSTS = setOf("github.com", "www.github.com")
        val RESERVED_ROOTS = setOf(
            "settings", "login", "logout", "orgs", "apps", "marketplace", "topics", "search", "notifications",
            "pulls", "issues", "explore", "features", "sponsors", "about", "new", "trending", "collections",
            "users", "signup", "join", "account", "codespaces", "enterprise", "pricing", "security", "site",
            "contact", "readme", "organizations", "dashboard", "stars", "watching", "login", "sessions",
        )
    }
}
