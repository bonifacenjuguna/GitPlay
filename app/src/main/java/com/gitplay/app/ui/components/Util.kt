package com.gitplay.app.ui.components

import android.text.format.DateUtils
import android.util.Base64
import androidx.compose.ui.graphics.Color
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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
    else -> Color(0xFF8B8B9A)
}
