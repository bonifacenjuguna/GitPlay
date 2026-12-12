package com.gitplay.app.ui.feedback

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.gitplay.app.BuildConfig

/**
 * The private way to reach the developer, kept for people who would rather not post in public.
 * Opens their mail app addressed to the developer. Keep in step with web/src/lib/config.ts.
 */
const val DEVELOPER_NAME = "Boniface Njuguna"
const val FEEDBACK_EMAIL = "njugunaboniface211@gmail.com"

fun emailDeveloper(context: Context) {
    val subject = "GitPlay feedback (${BuildConfig.VERSION_NAME})"
    val body = "\n\n—\nGitPlay ${BuildConfig.VERSION_NAME}\nAndroid ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n${Build.MANUFACTURER} ${Build.MODEL}"
    val intent = if (FEEDBACK_EMAIL.isNotBlank()) {
        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
    } else {
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
            },
            "Email the developer",
        )
    }
    runCatching { context.startActivity(intent) }
}

/** "Also tell the developer" after a content report. Sends only what the person is looking at: the kind of content and its link. */
fun reportToDeveloper(context: Context, label: String, url: String?) {
    val subject = "GitPlay report: $label (${BuildConfig.VERSION_NAME})"
    val body = "I reported this $label on GitHub.\n\n${url ?: "(general report)"}\n\nWhat’s wrong with it (optional):\n"
    val intent = if (FEEDBACK_EMAIL.isNotBlank()) {
        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
    } else {
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, body)
            },
            "Tell the developer",
        )
    }
    runCatching { context.startActivity(intent) }
}
