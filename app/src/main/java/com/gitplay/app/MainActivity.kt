package com.gitplay.app

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.fragment.app.FragmentActivity
import com.gitplay.app.ui.components.GatedHaptics
import com.gitplay.app.ui.lock.LockScreen
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.gitplay.app.data.DeepLink
import com.gitplay.app.data.LaunchTarget
import com.gitplay.app.notify.RunWatcher
import com.gitplay.app.ui.GitPlayRoot
import com.gitplay.app.ui.theme.GitPlayTheme
import com.gitplay.app.ui.theme.isDarkFor

// FragmentActivity (a ComponentActivity underneath) is what BiometricPrompt needs to show its sheet.
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        runCatching { com.gitplay.app.ui.report.BlockList.load(this) }
        val container = (application as GitPlayApp).container
        // Blocks made on github.com hide content here too (needs the "user" permission; silent when missing).
        kotlinx.coroutines.MainScope().launch { runCatching { com.gitplay.app.ui.report.BlockList.syncFromGitHub(this@MainActivity) } }
        handleLink(intent)
        // Pre-Android 12 splash lives in windowBackground; swap it for a plain colour so the logo never ghosts behind the UI.
        window.setBackgroundDrawableResource(R.color.splash_background)
        // Ask for the screen's fastest mode at its current resolution, so scrolling and animations run at 90 or 120 Hz where supported.
        @Suppress("DEPRECATION")
        runCatching { // a display that reports no modes must not stop the app from opening
            windowManager.defaultDisplay?.let { display ->
                val now = display.mode
                val fastest = display.supportedModes
                    .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
                    .maxByOrNull { it.refreshRate }
                if (fastest != null) window.attributes = window.attributes.also { it.preferredDisplayModeId = fastest.modeId }
            }
        }
        setContent {
            val mode by container.prefs.themeMode.collectAsStateWithLifecycle()
            val dynamic by container.prefs.dynamicColor.collectAsStateWithLifecycle()
            val pureBlack by container.prefs.pureBlack.collectAsStateWithLifecycle()
            val fileIcons by container.prefs.fileIconStyle.collectAsStateWithLifecycle()
            val locked by container.lock.locked.collectAsStateWithLifecycle()
            val lockOn by container.prefs.appLockEnabled.collectAsStateWithLifecycle()
            val hideInRecents by container.prefs.hideInRecents.collectAsStateWithLifecycle()
            // One gate for every buzz in the app: the pref is read on each call, so the Settings switch works at once.
            val systemHaptics = LocalHapticFeedback.current
            val haptics = remember(systemHaptics) { GatedHaptics(systemHaptics) { container.prefs.hapticsEnabled.value } }
            // With the lock on, the app switcher shows a blank card. Android 13+ hides only that preview; older versions
            // can only do it with FLAG_SECURE, which also blocks screenshots, so it applies only while the lock is on.
            LaunchedEffect(lockOn, hideInRecents) { applyRecentsPrivacy(lockOn && hideInRecents) }
            // AMOLED black wins over the theme choice: turning it on always means a dark, true-black app.
            val dark = isDarkFor(mode) || pureBlack
            // Keep status / navigation bar icons readable when the in-app theme differs from the system theme.
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
            }
            com.gitplay.app.ui.theme.ThemeWipe(com.gitplay.app.ui.theme.Look(dark, dynamic, pureBlack)) { look ->
            GitPlayTheme(darkTheme = look.dark, dynamicColor = look.dynamic, pureBlack = look.pureBlack) {
                CompositionLocalProvider(
                    com.gitplay.app.ui.components.LocalFileIconStyle provides fileIcons,
                    LocalHapticFeedback provides haptics,
                ) {
                    Box(Modifier.fillMaxSize()) {
                        // While locked the app underneath stays alive but is hidden from touch and from TalkBack.
                        Box(Modifier.fillMaxSize().then(if (locked) Modifier.clearAndSetSemantics {} else Modifier)) {
                            com.gitplay.app.ui.components.HingeSafe(this@MainActivity) { GitPlayRoot(container) }
                        }
                        if (locked) LockScreen(container.prefs, container.lock)
                    }
                }
            }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // The user may have allowed notifications (or signed in) while we were away.
        runCatching { RunWatcher.sync(applicationContext) }
        runCatching { com.gitplay.app.notify.PipelineWatcher.sync(applicationContext) }
        if (!crashChecked) {
            crashChecked = true
            val recovered = com.gitplay.app.data.CrashLog.takeRecoveryNotice(this)
            if (recovered != null) {
                com.gitplay.app.data.CrashLog.take(this) // the details belong to the crashes just cleaned up
                runCatching {
                    android.app.AlertDialog.Builder(this).setTitle("GitPlay repaired itself").setMessage(recovered)
                        .setPositiveButton("OK", null).show()
                }
            } else {
                com.gitplay.app.data.CrashLog.take(this)?.let { showCrashNotice(it) }
            }
        }
        val container = (application as GitPlayApp).container
        container.stats.sessionStart()
        container.lock.onReturned()
    }

    override fun onStop() {
        super.onStop()
        val container = (application as GitPlayApp).container
        container.stats.sessionEnd()
        // A rotation stops and restarts the activity too; that is not "leaving the app".
        if (!isChangingConfigurations) container.lock.onLeft()
    }

    private fun applyRecentsPrivacy(hide: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(!hide)
        } else if (hide) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLink(intent)
    }

    private var crashChecked = false

    /** The last run ended in a crash: say so once and offer the details, which stay on the phone unless shared. */
    private fun showCrashNotice(report: String) {
        runCatching {
            android.app.AlertDialog.Builder(this)
                .setTitle("GitPlay closed unexpectedly")
                .setMessage("Sorry about that. You can send the details so it can be fixed. They contain no sign-in information and are only shared if you choose to.")
                .setPositiveButton("Share details") { _, _ ->
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "GitPlay crash report")
                        putExtra(Intent.EXTRA_TEXT, report)
                    }
                    runCatching { startActivity(Intent.createChooser(send, "Share crash details")) }
                }
                .setNegativeButton("Dismiss", null)
                .show()
        }
    }

    /** A bad or unexpected link must never crash the app: anything that cannot be understood is ignored. */
    private fun handleLink(intent: Intent?) {
        runCatching { routeLink(intent) }
    }

    private fun routeLink(intent: Intent?) {
        val data = intent?.data ?: return
        when {
            data.scheme == "gitplay" && data.host == "installed" -> {
                intent.data = null // back from GitHub's repository-access page; the app reloads when it resumes
            }
            data.scheme == "gitplay" && data.host == "oauth" -> {
                intent.data = null
                (application as GitPlayApp).container.providers.finishOAuth(data.getQueryParameter("d"))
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
            data.scheme == "gitplay" && data.host == "go" -> {
                intent.data = null // from an app shortcut or a widget: gitplay://go/{inbox|assigned|reviews|new-issue|studio|new-file} or gitplay://go/repo/{owner}/{repo}
                val seg = data.pathSegments
                val container = (application as GitPlayApp).container
                if (seg.firstOrNull() == "repo") {
                    if (seg.size >= 3) container.pendingLink.value = DeepLink.Repo(seg[1], seg[2])
                } else {
                    LaunchTarget.fromPath(seg.firstOrNull())?.let { container.pendingLink.value = DeepLink.Go(it) }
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
