@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package com.gitplay.app.data

import com.gitplay.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Public feedback. Posts go to the website's /feedback board, so everything here mirrors the server's
 * rules (web/src/lib/feedback.ts): same categories, same limits. The server checks again; this only
 * lets the form say what is wrong before anything is sent.
 */
enum class FeedbackCategory(
    val id: String,
    val label: String,
    /** One line under the picker once chosen. */
    val hint: String,
    /** Heading of the main text box. */
    val detailsLabel: String,
    val detailsHint: String,
    val titleExample: String,
    /** ARGB. Same colours as the tags on the website. */
    val accent: Long,
    /** Technical reports also ask for steps, impact and (optionally) device details. */
    val technical: Boolean,
) {
    BUG(
        "bug", "Bug", "Something doesn’t work the way it should.",
        "What went wrong?", "What did you do, what did you expect, and what happened instead?",
        "Diff view jumps to the top", 0xFFEF4444, true,
    ),
    CRASH(
        "crash", "Crash", "The app closed or froze on its own.",
        "What were you doing?", "Which screen were you on, and what did you tap just before it closed?",
        "Closes when I open a large file", 0xFFF97316, true,
    ),
    ERROR(
        "error", "Error", "You saw an error message or a failed action.",
        "What did it say?", "Type the message if you can, and where you saw it.",
        "“Not found” when opening my gist", 0xFFF59E0B, true,
    ),
    IDEA(
        "idea", "Idea", "A feature or change you’d like to see.",
        "What would you like?", "Describe it, and the problem it would solve for you.",
        "Pin repositories to Home", 0xFF8B5CF6, false,
    ),
    DESIGN(
        "design", "Design", "Something looks, feels or reads wrong.",
        "What feels off?", "Which screen, and what would feel better?",
        "Tab labels are hard to read in light mode", 0xFFEC4899, false,
    ),
    SPEED(
        "speed", "Speed", "Slow, laggy or heavy on the battery.",
        "What feels slow?", "Where does it happen, and how long does it take?",
        "Explore takes long to load", 0xFF14B8A6, true,
    ),
    PRAISE(
        "praise", "Praise", "Something you love and want kept.",
        "What do you like?", "Tell us what works so we don’t break it.",
        "The upload preview is great", 0xFF22C55E, false,
    ),
    OTHER(
        "other", "Other", "Anything that doesn’t fit above.",
        "What’s on your mind?", "Say it in your own words.",
        "A short summary", 0xFF8A8F9C, false,
    ),
}

enum class FeedbackImpact(val id: String, val label: String) {
    MINOR("minor", "Minor"),
    ANNOYING("annoying", "Annoying"),
    BLOCKING("blocking", "Blocks me"),
}

object FeedbackRules {
    const val TITLE_MIN = 4
    const val TITLE_MAX = 80
    const val BODY_MIN = 10
    const val BODY_MAX = 2000
    const val STEPS_MAX = 1000
    const val MAX_LINKS = 2

    /** Same list, same spelling as the server. */
    val AREAS = listOf(
        "Home", "Repositories", "Work", "Explore", "Repository page", "Files & editor", "Issues & PRs",
        "Profile", "Settings", "Notifications", "Sign-in", "Menu", "Other",
    )

    fun links(text: String): Int = Regex("https?://|www\\.", RegexOption.IGNORE_CASE).findAll(text).count()
}

data class FeedbackDraft(
    val category: FeedbackCategory? = null,
    val title: String = "",
    val body: String = "",
    val steps: String = "",
    val area: String? = null,
    val impact: FeedbackImpact? = null,
    val anonymous: Boolean = false,
    val attachDevice: Boolean = true,
) {
    /** Nothing typed yet: leaving needs no confirmation. */
    val isEmpty: Boolean get() = title.isBlank() && body.isBlank() && steps.isBlank()

    private val technical get() = category?.technical == true

    fun titleProblem(): String? = when {
        title.trim().length > FeedbackRules.TITLE_MAX -> "Keep the title under ${FeedbackRules.TITLE_MAX} characters."
        else -> null
    }

    fun bodyProblem(): String? = when {
        body.trim().length > FeedbackRules.BODY_MAX -> "Keep the details under ${FeedbackRules.BODY_MAX} characters."
        else -> null
    }

    fun stepsProblem(): String? =
        if (technical && steps.trim().length > FeedbackRules.STEPS_MAX) "Keep the steps under ${FeedbackRules.STEPS_MAX} characters." else null

    fun linksProblem(): String? {
        val all = title + "\n" + body + "\n" + (if (technical) steps else "")
        return if (FeedbackRules.links(all) > FeedbackRules.MAX_LINKS) "Please include at most ${FeedbackRules.MAX_LINKS} links." else null
    }

    /** What still blocks the Post button, in the order a person would fix it. Null when ready. */
    fun blocker(): String? = when {
        category == null -> "Pick a category."
        title.trim().length < FeedbackRules.TITLE_MIN -> "Add a short title."
        body.trim().length < FeedbackRules.BODY_MIN -> "Add a few details."
        else -> titleProblem() ?: bodyProblem() ?: stepsProblem() ?: linksProblem()
    }

    val isReady: Boolean get() = blocker() == null
}

@Serializable
private class FeedbackPayload(
    val category: String,
    val title: String,
    val body: String,
    val steps: String? = null,
    val area: String? = null,
    val impact: String? = null,
    val anonymous: Boolean,
    val author: String? = null,
    val version: String,
    val android: String? = null,
    val device: String? = null,
)

sealed interface FeedbackResult {
    /** Live on the website. [id] lets the app open the board at that post. */
    data class Posted(val id: String?) : FeedbackResult

    /** The server turned the content down (too short, too many links…). The draft is kept. */
    data class Rejected(val message: String) : FeedbackResult

    /** Nothing was posted. [offerEmail] when waiting will not help (board down, not set up). */
    data class Failed(val message: String, val offerEmail: Boolean) : FeedbackResult
}

/** Which device details are sent, and whether the person said they may be. */
class DeviceInfo(val android: String, val model: String)

class FeedbackClient(private val http: OkHttpClient, private val baseUrl: String = WEB_BASE_URL) {
    private val json = Json { explicitNulls = false; encodeDefaults = true }

    /** The page people read. */
    fun boardUrl(postId: String? = null): String =
        "$baseUrl/feedback" + if (postId != null && postId.all { it.isDigit() }) "?s=new#f-$postId" else ""

    /** Admin announcements aimed at the app. Empty when offline. */
    suspend fun announcements(): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(okhttp3.Request.Builder().url("$baseUrl/api/announcements?place=app").build()).execute().use { res ->
                val items = org.json.JSONObject(res.body!!.string()).getJSONArray("items")
                List(items.length()) { items.getJSONObject(it).getString("message") }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun submit(draft: FeedbackDraft, login: String?, device: DeviceInfo): FeedbackResult = withContext(Dispatchers.IO) {
        val category = draft.category ?: return@withContext FeedbackResult.Rejected("Pick a category.")
        val named = !draft.anonymous && !login.isNullOrBlank()
        val sendDevice = category.technical && draft.attachDevice
        val payload = FeedbackPayload(
            category = category.id,
            title = draft.title.trim(),
            body = draft.body.trim(),
            steps = draft.steps.trim().takeIf { category.technical && it.isNotEmpty() },
            area = draft.area,
            impact = draft.impact?.id?.takeIf { category.technical },
            anonymous = !named,
            author = login.takeIf { named },
            version = BuildConfig.VERSION_NAME,
            android = device.android.takeIf { sendDevice },
            device = device.model.takeIf { sendDevice },
        )
        val request = Request.Builder()
            .url("$baseUrl/api/feedback")
            .header("Accept", "application/json")
            .header("User-Agent", "GitPlay/${BuildConfig.VERSION_NAME}")
            .post(json.encodeToString(payload).toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        try {
            http.newCall(request).execute().use { response ->
                val obj = runCatching { json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject }.getOrNull()
                when {
                    response.code == 201 -> FeedbackResult.Posted(obj?.get("item")?.asObject()?.string("id"))
                    response.code == 400 -> FeedbackResult.Rejected(obj?.string("message") ?: "That couldn’t be posted. Check the fields and try again.")
                    response.code == 429 -> FeedbackResult.Failed(
                        obj?.string("message") ?: "You’ve posted a lot in a short time. Please try again later.", offerEmail = false,
                    )
                    response.code == 503 -> FeedbackResult.Failed(
                        "The feedback board isn’t available right now. Your text is still here, so you can try again or email it instead.",
                        offerEmail = true,
                    )
                    else -> FeedbackResult.Failed("Something went wrong on our side (${response.code}). Please try again in a moment.", offerEmail = true)
                }
            }
        } catch (e: IOException) {
            FeedbackResult.Failed("Couldn’t reach the server. Check your connection and try again.", offerEmail = false)
        }
    }
}

private fun kotlinx.serialization.json.JsonElement.asObject(): JsonObject? = this as? JsonObject
private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
