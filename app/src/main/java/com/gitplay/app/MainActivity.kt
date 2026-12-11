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
import com.gitplay.app.data.DeepLink
import com.gitplay.app.notify.RunWatcher
import com.gitplay.app.ui.GitPlayRoot
import com.gitplay.app.ui.theme.GitPlayTheme
import com.gitplay.app.ui.theme.isDarkFor

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as GitPlayApp).container
        handleLink(intent)
        // Pre-Android 12 splash lives in windowBackground; swap it for a plain colour so the logo never ghosts behind the UI.
        window.setBackgroundDrawableResource(R.color.splash_background)
        // Ask for the screen's fastest mode at its current resolution, so scrolling and animations run at 90 or 120 Hz where supported.
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay?.let { display ->
            val now = display.mode
            val fastest = display.supportedModes
                .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
                .maxByOrNull { it.refreshRate }
            if (fastest != null) window.attributes = window.attributes.also { it.preferredDisplayModeId = fastest.modeId }
        }
        setContent {
            val mode by container.prefs.themeMode.collectAsStateWithLifecycle()
            val dynamic by container.prefs.dynamicColor.collectAsStateWithLifecycle()
            val pureBlack by container.prefs.pureBlack.collectAsStateWithLifecycle()
            val fileIcons by container.prefs.fileIconStyle.collectAsStateWithLifecycle()
            // AMOLED black wins over the theme choice: turning it on always means a dark, true-black app.
            val dark = isDarkFor(mode) || pureBlack
            // Keep status / navigation bar icons readable when the in-app theme differs from the system theme.
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
            }
            GitPlayTheme(darkTheme = dark, dynamicColor = dynamic, pureBlack = pureBlack) {
                androidx.compose.runtime.CompositionLocalProvider(com.gitplay.app.ui.components.LocalFileIconStyle provides fileIcons) {
                    GitPlayRoot(container)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // The user may have allowed notifications (or signed in) while we were away.
        RunWatcher.sync(applicationContext)
        (application as GitPlayApp).container.stats.sessionStart()
    }

    override fun onStop() {
        super.onStop()
        (application as GitPlayApp).container.stats.sessionEnd()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLink(intent)
    }

    private fun handleLink(intent: Intent?) {
        val data = intent?.data ?: return
        when {
            data.scheme == "gitplay" && data.host == "installed" -> {
                intent.data = null // back from GitHub's repository-access page; the app reloads when it resumes
            }
            data.scheme == "gitplay" && data.host == "auth" -> {
                intent.data = null // consume it so a rotation doesn't process it twice
                (application as GitPlayApp).container.auth.finishWebLogin(data.getQueryParameter("d"))
            }
            data.scheme == "gitplay" && data.host == "run" -> {
                intent.data = null // opened from a workflow notification: gitplay://run/{owner}/{repo}/{runId}
                val seg = data.pathSegments
                val id = seg.getOrNull(2)?.toLongOrNull()
                if (seg.size >= 3 && id != null) {
                    (application as GitPlayApp).container.pendingLink.value = DeepLink.Run(seg[0], seg[1], id)
                }
            }
            data.scheme == "https" && data.host in GITHUB_HOSTS -> {
                intent.data = null
                handleGitHubLink(data)
            }
        }
    }

    /** github.com links open inside GitPlay when they point at a user, repository, issue, pull request or commit. */
    private fun handleGitHubLink(uri: Uri) {
        val seg = uri.pathSegments
        val owner = seg.getOrNull(0)
        val repo = seg.getOrNull(1)?.removeSuffix(".git")
        val link: DeepLink? = when {
            owner == null || owner.lowercase() in RESERVED_ROOTS -> null
            repo.isNullOrBlank() -> DeepLink.User(owner)
            seg.getOrNull(2) in setOf("issues", "pull") && seg.getOrNull(3)?.toIntOrNull() != null ->
                DeepLink.Thread(owner, repo, seg[3].toInt())
            seg.getOrNull(2) == "commit" && seg.getOrNull(3) != null -> DeepLink.Commit(owner, repo, seg[3])
            else -> DeepLink.Repo(owner, repo)
        }
        if (link != null) (application as GitPlayApp).container.pendingLink.value = link else openInBrowser(uri)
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
