package com.gitplay.app.data

import com.gitplay.app.data.model.GhRepo
import com.gitplay.app.data.model.GhRun
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Instant

// Spaces: which "hat" the app shows for the signed-in account. Pure Kotlin (no Android types), so it is unit-tested.
// On GitHub you cannot *be* an organization: commits and comments are always yours. A Space only decides what the
// app shows, and it never touches the token.

/** A login GitHub could have issued. Anything else is rejected before it can reach a query or a path. */
private val ORG_LOGIN = Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$")

fun validOrgLogin(login: String): Boolean = ORG_LOGIN.matches(login)

sealed interface Space {
    data object Personal : Space

    /** [login] is lowercase when built with [Space.org] or [Space.fromKey]; the original case lives in [SpaceOrg]. */
    data class Org(val login: String) : Space

    /** "" for Personal, the lowercase login for an organization. */
    fun key(): String = when (this) {
        Personal -> ""
        is Org -> login.lowercase()
    }

    companion object {
        /** Reads a saved key. Blank or invalid keys mean Personal. */
        fun fromKey(key: String?): Space {
            val k = key?.trim().orEmpty()
            return if (k.isEmpty() || !validOrgLogin(k)) Personal else Org(k.lowercase())
        }

        fun org(login: String): Space = fromKey(login)
    }
}

/** An organization as the switcher shows it. [role] is GitHub's word: "admin" (owner) or "member", null when unknown. */
@Serializable
data class SpaceOrg(
    val login: String,
    val avatarUrl: String = "",
    val role: String? = null,
) {
    val roleLabel: String?
        get() = when (role) {
            "admin" -> "Owner"
            "member" -> "Member"
            else -> null
        }
}

/** Where a request from outside Home (an organization row, a Pulse button) wants the shell to land. */
enum class SpaceTarget { HOME, PEOPLE }

data class SpaceRequest(val target: SpaceTarget, val section: String? = null)

// ---------- Resolution ----------

data class Resolution(val space: Space, /** Set when the saved organization is gone: its login. */ val left: String? = null)

/**
 * Decides which Space to keep once the organization list is known.
 * [orgs] null means "not loaded yet, or the load failed": the saved Space is kept (never flip to Personal while loading).
 */
fun resolveSpace(saved: Space, orgs: List<String>?): Resolution {
    if (saved !is Space.Org || orgs == null) return Resolution(saved)
    val still = orgs.any { it.equals(saved.login, ignoreCase = true) }
    return if (still) Resolution(saved) else Resolution(Space.Personal, left = saved.login)
}

fun leftSpaceNotice(login: String): String = "You’re no longer in $login. Switched back to Personal."

// ---------- Scoping ----------

/** Adds ` org:<login>` for an organization Space and leaves a Personal query alone. Rejects a login that is not safe. */
fun scopeIssueQuery(base: String, space: Space): String = when (space) {
    Space.Personal -> base
    is Space.Org -> {
        require(validOrgLogin(space.login)) { "Not an organization login: ${space.login}" }
        if (base.isBlank()) "org:${space.login}" else "${base.trimEnd()} org:${space.login}"
    }
}

/** Same rule for repository search. */
fun scopeRepoSearch(query: String, space: Space): String = scopeIssueQuery(query.trim(), space)

/** Repositories owned by the organization of [space], case-insensitive and in the same order. Personal keeps everything. */
fun filterRepos(repos: List<GhRepo>, space: Space): List<GhRepo> = when (space) {
    Space.Personal -> repos
    is Space.Org -> repos.filter { it.owner.login.equals(space.login, ignoreCase = true) }
}

/** Joins two lists by repository id (the first list's copy wins) and puts the most recently pushed first. */
fun mergeRepos(a: List<GhRepo>, b: List<GhRepo>): List<GhRepo> {
    val byId = LinkedHashMap<Long, GhRepo>()
    for (r in a) byId.putIfAbsent(r.id, r)
    for (r in b) byId.putIfAbsent(r.id, r)
    return byId.values.sortedByDescending { it.pushedAt ?: "" }
}

/** True when enough time has passed to ask again. A clock that went backwards also counts. */
fun throttleElapsed(lastAt: Long, now: Long, gapMs: Long): Boolean = lastAt == 0L || now < lastAt || now - lastAt >= gapMs

/** The switcher's warning number: reviews waiting plus issues assigned. Null while neither is known. */
fun switcherBadge(reviews: Int?, assigned: Int?): Int? =
    if (reviews == null && assigned == null) null else (reviews ?: 0) + (assigned ?: 0)

// ---------- Switcher order ----------

/** Pinned first (in pin order), then recently used (newest first), then A to Z. Ties keep their order. */
fun orderSpaces(orgs: List<SpaceOrg>, pinned: List<String>, recents: List<String>): List<SpaceOrg> {
    val pins = pinned.map { it.lowercase() }
    val used = recents.map { it.lowercase() }
    fun group(o: SpaceOrg): Int {
        val l = o.login.lowercase()
        return if (l in pins) 0 else if (l in used) 1 else 2
    }
    fun index(o: SpaceOrg): Int {
        val l = o.login.lowercase()
        return when (group(o)) {
            0 -> pins.indexOf(l)
            1 -> used.indexOf(l)
            else -> 0
        }
    }
    return orgs.sortedWith(compareBy<SpaceOrg>({ group(it) }, { index(it) }, { it.login.lowercase() }))
}

// ---------- Cache of the organization list ----------

fun encodeOrgCache(orgs: List<SpaceOrg>): String = Json.encodeToString(ListSerializer(SpaceOrg.serializer()), orgs)

fun decodeOrgCache(text: String?): List<SpaceOrg> {
    if (text.isNullOrBlank()) return emptyList()
    return runCatching {
        Json { ignoreUnknownKeys = true }.decodeFromString(ListSerializer(SpaceOrg.serializer()), text)
    }.getOrDefault(emptyList()).filter { validOrgLogin(it.login) }
}

// ---------- Accent colour ----------

/** An organization's colour: hue from its login, fixed saturation and lightness per theme (nudged for contrast). */
data class AccentSpec(val hue: Int, val saturation: Float, val lightness: Float, val argb: Int)

private const val DARK_BACKGROUND = 0xFF121212.toInt()
private const val LIGHT_BACKGROUND = 0xFFFFFFFF.toInt()

/** 32-bit FNV-1a over the UTF-8 bytes of [text]. */
fun fnv1a(text: String): Long {
    var hash = 0x811C9DC5L
    for (b in text.toByteArray(Charsets.UTF_8)) {
        hash = hash xor (b.toLong() and 0xFF)
        hash = (hash * 0x01000193L) and 0xFFFFFFFFL
    }
    return hash
}

fun accentHue(login: String): Int = (fnv1a(login.lowercase()) % 360L).toInt()

fun hslToArgb(hue: Int, saturation: Float, lightness: Float): Int {
    val h = ((hue % 360) + 360) % 360
    val c = (1f - Math.abs(2f * lightness - 1f)) * saturation
    val x = c * (1f - Math.abs((h / 60f) % 2f - 1f))
    val m = lightness - c / 2f
    val (r, g, b) = when (h / 60) {
        0 -> Triple(c, x, 0f)
        1 -> Triple(x, c, 0f)
        2 -> Triple(0f, c, x)
        3 -> Triple(0f, x, c)
        4 -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    fun channel(v: Float): Int = Math.round((v + m).coerceIn(0f, 1f) * 255f)
    return (0xFF shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
}

private fun linear(channel: Int): Double {
    val c = channel / 255.0
    return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
}

fun relativeLuminance(argb: Int): Double {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)
}

/** WCAG contrast ratio between two colours, 1.0 to 21.0. */
fun contrastRatio(a: Int, b: Int): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    val hi = Math.max(la, lb)
    val lo = Math.min(la, lb)
    return (hi + 0.05) / (lo + 0.05)
}

/** Needed for the ring and the indicator, which are non-text parts of the interface. */
const val ACCENT_MIN_CONTRAST = 3.0

fun accentFor(login: String, dark: Boolean): AccentSpec {
    val hue = accentHue(login)
    val saturation = if (dark) 0.55f else 0.60f
    var lightness = if (dark) 0.70f else 0.38f
    val background = if (dark) DARK_BACKGROUND else LIGHT_BACKGROUND
    var argb = hslToArgb(hue, saturation, lightness)
    var guard = 0
    while (contrastRatio(argb, background) < ACCENT_MIN_CONTRAST && guard < 60) {
        lightness = (lightness + if (dark) 0.01f else -0.01f).coerceIn(0f, 1f)
        argb = hslToArgb(hue, saturation, lightness)
        guard++
    }
    return AccentSpec(hue, saturation, lightness, argb)
}

// ---------- Pulse ----------

/** The most recent failed run of a repository. */
data class FailedRun(val repo: GhRepo, val run: GhRun)

/**
 * What asking [asked] repositories for their latest failed run came to. [refused] answered 403 or 404 (no Actions
 * permission, or Actions is off there); [failed] could not be asked at all (offline, rate limit).
 */
data class FailedRunsScan(val runs: List<FailedRun>, val asked: Int, val refused: Int, val failed: Int) {
    /** Every repository refused: Pulse hides "Needs attention" instead of calling it an error. */
    val hidden: Boolean get() = asked > 0 && refused == asked

    /** Nothing could be learned this time: keep what was on screen. */
    val unknown: Boolean get() = asked > 0 && failed == asked
}

data class AttentionRow(
    val owner: String,
    val name: String,
    val runId: Long,
    val title: String,
    val atMs: Long,
)

private const val DAY_MS = 24L * 60 * 60 * 1000

/**
 * "Needs attention": at most [max] failed runs, only those less than 24 hours old and on the repository's default
 * branch, newest first, one per repository.
 */
fun attentionRows(runs: List<FailedRun>, nowMs: Long, max: Int = 3): List<AttentionRow> =
    runs.mapNotNull { f ->
        val stamp = f.run.updatedAt ?: f.run.createdAt ?: return@mapNotNull null
        val at = runCatching { Instant.parse(stamp).toEpochMilli() }.getOrNull() ?: return@mapNotNull null
        if (nowMs - at > DAY_MS) return@mapNotNull null
        if (f.run.headBranch != f.repo.defaultBranch) return@mapNotNull null
        AttentionRow(
            owner = f.repo.owner.login,
            name = f.repo.name,
            runId = f.run.id,
            title = f.run.displayTitle ?: f.run.name ?: "Workflow run",
            atMs = at,
        )
    }.distinctBy { it.owner.lowercase() + "/" + it.name.lowercase() }
        .sortedByDescending { it.atMs }
        .take(max)

/** "2h ago" style text for the attention rows. */
fun agoText(atMs: Long, nowMs: Long): String {
    val minutes = ((nowMs - atMs) / 60_000L).coerceAtLeast(0L)
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 24 * 60 -> "${minutes / 60}h ago"
        else -> "${minutes / (24 * 60)}d ago"
    }
}

// ---------- Member count from GitHub's Link header ----------

/**
 * GitHub pages a list and names the last page in the `Link` header. Asking for one item per page makes the last
 * page number equal the count. Null when the header is missing or cannot be read.
 */
fun lastPageFromLink(link: String?): Int? {
    if (link.isNullOrBlank()) return null
    for (part in link.split(',')) {
        if (!part.contains("rel=\"last\"")) continue
        val match = Regex("[?&]page=(\\d+)").find(part) ?: continue
        val page = match.groupValues[1].toIntOrNull() ?: continue
        if (page > 0) return page
    }
    return null
}
