package com.gitplay.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.gitplay.app.R
import com.gitplay.app.data.model.GhOwner
import com.gitplay.app.data.model.GhRepo
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Drawable ids for the icons that aren't in material-icons-core. */
object Ic {
    val Copy = R.drawable.ic_copy
    val CloudOff = R.drawable.ic_cloud_off
    val Undo = R.drawable.ic_undo
    val Fullscreen = R.drawable.ic_fullscreen
    val Redo = R.drawable.ic_redo
    val Save = R.drawable.ic_save
    val OpenNew = R.drawable.ic_open_new
    val History = R.drawable.ic_history
    val Explore = R.drawable.ic_explore
    val Code = R.drawable.ic_code
    val Wrap = R.drawable.ic_wrap
    val Fork = R.drawable.ic_fork
    val Issue = R.drawable.ic_issue
    val IssueClosed = R.drawable.ic_issue_closed
    val Pull = R.drawable.ic_pr
    val PullReady = R.drawable.ic_pr_ready
    val PullDraft = R.drawable.ic_pr_draft
    val StarOutline = R.drawable.ic_star_outline
    val Send = R.drawable.ic_send
    val Org = R.drawable.ic_org
    val Tag = R.drawable.ic_tag
    val Link = R.drawable.ic_link
    val People = R.drawable.ic_people
    val Eye = R.drawable.ic_eye
    val Work = R.drawable.ic_work
    val Play = R.drawable.ic_play
    val Filter = R.drawable.ic_filter
    val Commit = R.drawable.ic_commit
    val Folder = R.drawable.ic_folder
    val File = R.drawable.ic_file
    val Book = R.drawable.ic_book
    val Public = R.drawable.ic_public
    val Logo = R.drawable.ic_logo
    val GitHub = R.drawable.ic_github
    val Add = R.drawable.ic_file_add
    val Download = R.drawable.ic_download
    val ArrowDown = R.drawable.ic_arrow_down
    val HomeOutline = R.drawable.ic_home_outline
    val BellOutline = R.drawable.ic_bell_outline
    val BellFilled = R.drawable.ic_bell_filled
    val Pin = R.drawable.ic_pin
    val Stats = R.drawable.ic_stats
    val SwitchAccount = R.drawable.ic_switch_account
    val Share = R.drawable.ic_share
    val Bookmark = R.drawable.ic_bookmark
    val BookmarkOutline = R.drawable.ic_bookmark_outline
    val Logout = R.drawable.ic_logout
    val Branch = R.drawable.ic_branch
    val Upload = R.drawable.ic_upload
    val Project = R.drawable.ic_project
    val MoreHoriz = R.drawable.ic_more_horiz
    val FilePlus = R.drawable.ic_file_plus
    val Archive = R.drawable.ic_archive
    val Lock = R.drawable.ic_lock
    val Shield = R.drawable.ic_shield_check
    val Sparkles = R.drawable.ic_sparkles
    val Chat = R.drawable.ic_chat
    val Bug = R.drawable.ic_bug
    val Crash = R.drawable.ic_crash
    val ErrorCircle = R.drawable.ic_error
    val Idea = R.drawable.ic_idea
    val Design = R.drawable.ic_design
    val Speed = R.drawable.ic_speed
    val Heart = R.drawable.ic_heart
    val EyeOff = R.drawable.ic_eye_off
    val Megaphone = R.drawable.ic_megaphone
    val Feedback = R.drawable.ic_feedback
    val Mail = R.drawable.ic_mail
    val CheckCircle = R.drawable.ic_check_circle
    val DoneAll = R.drawable.ic_done_all
    val SelectAll = R.drawable.ic_select_all
    val Sort = R.drawable.ic_sort
    val ClearAll = R.drawable.ic_clear_all
    val Unread = R.drawable.ic_unread
    val Clipboard = R.drawable.ic_clipboard
    val PinFilled = R.drawable.ic_pin_filled
    val PinOutline = R.drawable.ic_pin_outline
    val Trash = R.drawable.ic_trash
}

fun relativeTime(iso: String?): String {
    if (iso == null) return ""
    return runCatching {
        DateUtils.getRelativeTimeSpanString(
            Instant.parse(iso).toEpochMilli(),
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
        ).toString()
    }.getOrDefault("")
}

fun monthYear(iso: String?): String? {
    if (iso == null) return null
    return runCatching {
        DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault())
            .withZone(ZoneId.systemDefault())
            .format(Instant.parse(iso))
    }.getOrNull()
}

fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
}

fun encodePathArg(path: String): String =
    Base64.encodeToString(path.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

fun decodePathArg(arg: String): String =
    if (arg.isEmpty()) "" else String(Base64.decode(arg, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))

fun languageColor(language: String): Color = when (language) {
    "Kotlin" -> Color(0xFFA97BFF)
    "Java" -> Color(0xFFB07219)
    "JavaScript" -> Color(0xFFF1E05A)
    "TypeScript" -> Color(0xFF3178C6)
    "Python" -> Color(0xFF3572A5)
    "C" -> Color(0xFF555555)
    "C++" -> Color(0xFFF34B7D)
    "C#" -> Color(0xFF178600)
    "Go" -> Color(0xFF00ADD8)
    "Rust" -> Color(0xFFDEA584)
    "Swift" -> Color(0xFFF05138)
    "Ruby" -> Color(0xFF701516)
    "PHP" -> Color(0xFF4F5D95)
    "HTML" -> Color(0xFFE34C26)
    "CSS" -> Color(0xFF563D7C)
    "Shell" -> Color(0xFF89E051)
    "Dart" -> Color(0xFF00B4AB)
    "Vue" -> Color(0xFF41B883)
    "Lua" -> Color(0xFF000080)
    "Jupyter Notebook" -> Color(0xFFDA5B0B)
    "Dockerfile" -> Color(0xFF384D54)
    else -> Color(0xFF8B8B9A)
}

/** "1 follower", "3 followers". */
fun plural(n: Int, one: String, many: String = one + "s"): String = if (n == 1) "$n $one" else "$n $many"

fun compactCount(n: Int): String {
    if (n < 1000) return n.toString()
    if (n >= 1_000_000) return String.format(Locale.US, "%.1f", n / 1_000_000.0).removeSuffix(".0") + "M"
    val k = n / 1000.0
    val s = if (k < 10) String.format(Locale.US, "%.1f", k) else k.toInt().toString()
    return s.removeSuffix(".0") + "k"
}

/** A minimal repository placeholder for entries (recents) that aren't in the loaded list. */
fun stubRepo(fullName: String): GhRepo {
    val owner = fullName.substringBefore('/')
    val name = fullName.substringAfter('/', fullName)
    return GhRepo(
        id = fullName.lowercase().hashCode().toLong(),
        name = name,
        fullName = fullName,
        owner = GhOwner(login = owner, avatarUrl = "https://github.com/$owner.png?size=96"),
    )
}

/** Parses a GitHub label colour ("d73a4a") and picks a readable text colour for it. */
fun labelColors(hex: String): Pair<Color, Color> {
    val value = runCatching { hex.trim().trimStart('#').toLong(16) }.getOrDefault(0x8B8B9AL)
    val bg = Color(0xFF000000 or value)
    return bg to if (bg.luminance() > 0.5f) Color(0xFF111111) else Color.White
}

/** True when every whitespace separated token of [query] appears (in order or not) inside [path]. */
fun matchesQuery(path: String, query: String): Boolean {
    val tokens = query.trim().lowercase().split(' ', '/').filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return true
    val lower = path.lowercase()
    return tokens.all { lower.contains(it) }
}

/**
 * Android 13+ shows its own "Copied" panel whenever something goes on the clipboard, and apps can't turn it off.
 * So the app's own message is only shown on older Android, where nothing else would confirm the copy.
 */
fun confirmCopied(context: Context, message: String = "Copied") {
    if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

fun copyText(context: Context, label: String, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
    confirmCopied(context)
}

fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(send, null).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    context.startActivity(chooser)
}

/** Click handler without the ripple, for inline text links. */
fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.clickable(interactionSource = null, indication = null, onClick = onClick)
