package com.gitplay.app.ui.editor

import com.gitplay.app.ui.downloads.Download
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// Everything in this file is plain Kotlin with no Android types, so Studio's rules can be tested on their own.

/** What a file in Studio is for, judged by its name. [ALL] is only a filter choice. */
enum class StudioKind(val label: String) { ALL("All"), CODE("Code"), WEB("Web"), NOTES("Notes"), DATA("Data"), SCRIPTS("Scripts") }

enum class StudioSort(val label: String) { RECENT("Recently edited"), NAME("Name A–Z"), SIZE("Largest first"), TYPE("Type") }

/** A text file with the moment it was last changed (not the moment it was downloaded). */
class StudioFile(val file: Download, val edited: Long) {
    val name: String get() = file.name
    val uri: String get() = file.uri
}

private val WebExt = setOf("html", "htm", "xhtml", "css", "scss", "sass", "less", "svg", "vue", "svelte")
private val ScriptExt = setOf("sh", "bash", "zsh", "fish", "bat", "cmd", "ps1", "mk", "cmake")
private val DataExt = setOf(
    "json", "jsonc", "json5", "geojson", "xml", "yml", "yaml", "toml", "ini", "cfg", "conf", "properties", "env", "csv", "tsv",
    "proto", "tf", "plist", "manifest", "lock",
)
private val CodeExt = setOf(
    "js", "jsx", "mjs", "cjs", "ts", "tsx", "kt", "kts", "java", "py", "pyi", "rb", "php", "go", "rs", "swift", "dart", "c", "h",
    "cpp", "hpp", "cc", "cxx", "cs", "scala", "groovy", "gradle", "lua", "r", "pl", "sql",
)

fun studioKindOf(name: String): StudioKind {
    val lower = name.lowercase()
    val ext = lower.substringAfterLast('.', "")
    return when {
        ext in WebExt -> StudioKind.WEB
        ext in ScriptExt || lower == "makefile" -> StudioKind.SCRIPTS
        ext in DataExt -> StudioKind.DATA
        ext in CodeExt -> StudioKind.CODE
        else -> StudioKind.NOTES
    }
}

/** A readable language name. The ones GitHub colours are spelled the way [com.gitplay.app.ui.components.languageColor] expects. */
fun languageOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "html", "htm", "xhtml" -> "HTML"
    "css", "scss", "sass", "less" -> "CSS"
    "js", "jsx", "mjs", "cjs" -> "JavaScript"
    "ts", "tsx" -> "TypeScript"
    "py", "pyi" -> "Python"
    "kt", "kts" -> "Kotlin"
    "java" -> "Java"
    "sh", "bash", "zsh", "fish" -> "Shell"
    "go" -> "Go"
    "rs" -> "Rust"
    "swift" -> "Swift"
    "rb" -> "Ruby"
    "php" -> "PHP"
    "c", "h" -> "C"
    "cpp", "hpp", "cc", "cxx" -> "C++"
    "cs" -> "C#"
    "dart" -> "Dart"
    "lua" -> "Lua"
    "vue" -> "Vue"
    "md", "markdown", "mdx" -> "Markdown"
    "json", "jsonc", "json5", "geojson" -> "JSON"
    "yml", "yaml" -> "YAML"
    "xml", "svg", "plist" -> "XML"
    "toml", "ini", "cfg", "conf", "properties", "env" -> "Config"
    "csv", "tsv" -> "Table"
    "sql" -> "SQL"
    "bat", "cmd", "ps1" -> "Script"
    else -> "Text"
}

/** Bytes per language, biggest first, for the bar on the overview. */
fun languageMix(files: List<StudioFile>): List<Pair<String, Long>> =
    files.groupBy { languageOf(it.name) }
        .map { (language, list) -> language to list.sumOf { it.file.bytes.coerceAtLeast(1L) } }
        .sortedByDescending { it.second }

fun List<StudioFile>.matching(kind: StudioKind, query: String): List<StudioFile> {
    val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
    return filter { f ->
        (kind == StudioKind.ALL || studioKindOf(f.name) == kind) && words.all { f.name.lowercase().contains(it) }
    }
}

fun List<StudioFile>.ordered(sort: StudioSort): List<StudioFile> = when (sort) {
    StudioSort.RECENT -> sortedByDescending { it.edited }
    StudioSort.NAME -> sortedBy { it.name.lowercase() }
    StudioSort.SIZE -> sortedByDescending { it.file.bytes }
    StudioSort.TYPE -> sortedWith(compareBy<StudioFile>({ languageOf(it.name) }, { it.name.lowercase() }))
}

fun List<StudioFile>.countOf(kind: StudioKind): Int = if (kind == StudioKind.ALL) size else count { studioKindOf(it.name) == kind }

// ---------- Words ----------

/** "just now", "5 min ago", "yesterday", "3 d ago", or a date for anything older than a few weeks. */
fun agoText(now: Long, then: Long): String {
    if (then <= 0) return ""
    val s = (now - then) / 1000
    return when {
        s < 45 -> "just now"
        s < 90 -> "1 min ago"
        s < 45 * 60 -> "${(s + 30) / 60} min ago"
        s < 90 * 60 -> "1 h ago"
        s < 22 * 3600 -> "${(s + 1800) / 3600} h ago"
        s < 36 * 3600 -> "yesterday"
        s < 25L * 86_400 -> "${(s + 43_200) / 86_400} d ago"
        else -> DateTimeFormatter.ofPattern("d MMM yyyy").format(Instant.ofEpochMilli(then).atZone(ZoneId.systemDefault()))
    }
}

/** The first few non-blank lines of a file, shortened, for the card that says where you left off. */
fun previewOf(text: String, lines: Int = 3, width: Int = 64): String =
    text.lineSequence()
        .map { it.replace("\t", "  ").trimEnd() }
        .filter { it.isNotBlank() }
        .take(lines)
        .joinToString("\n") { if (it.length > width) it.take(width - 1) + "…" else it }

// ---------- Names ----------

/** "notes.txt" when free, otherwise "notes-2.txt", "notes-3.txt"... */
fun uniqueName(name: String, taken: Collection<String>): String {
    if (taken.none { it.equals(name, ignoreCase = true) }) return name
    val dot = name.lastIndexOf('.')
    val stem = if (dot > 0) name.substring(0, dot) else name
    val ext = if (dot > 0) name.substring(dot) else ""
    var n = 2
    while (taken.any { it.equals("$stem-$n$ext", ignoreCase = true) }) n++
    return "$stem-$n$ext"
}

fun slug(text: String): String =
    text.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(24).trim('-').ifEmpty { "project" }

/** A file name for pasted text, from what it looks like. The person can change it before saving. */
fun guessClipName(text: String): String {
    val t = text.trim()
    val head = t.take(200).lowercase()
    return when {
        head.startsWith("<!doctype html") || head.startsWith("<html") -> "clip.html"
        head.startsWith("<?xml") -> "clip.xml"
        (t.startsWith("{") && t.endsWith("}")) || (t.startsWith("[") && t.endsWith("]")) -> "clip.json"
        t.startsWith("#!") && head.take(80).contains("python") -> "clip.py"
        t.startsWith("#!") -> "clip.sh"
        Regex("(?m)^(def \\w+\\(.*\\):|from \\w+ import \\w+|import \\w+$)").containsMatchIn(t.take(3000)) -> "clip.py"
        Regex("(?m)^((const|let|var) \\w+\\s*=|function \\w+\\s*\\()").containsMatchIn(t.take(3000)) ||
            Regex("\\w\\s*=>\\s*[\\w({]").containsMatchIn(t.take(3000)) -> "clip.js"
        t.startsWith("# ") || t.startsWith("## ") || t.contains("\n```") || Regex("\\[[^\\]]+]\\(https?://").containsMatchIn(t) -> "clip.md"
        else -> "clip.txt"
    }
}

/** Why a project name can't be used, or null when it can. */
fun projectNameProblem(name: String, existing: List<String>, ignore: String? = null): String? {
    val n = name.trim()
    return when {
        n.isEmpty() -> "Give the project a name"
        n.length > 40 -> "Keep it under 40 characters"
        existing.any { it.equals(n, ignoreCase = true) && !it.equals(ignore, ignoreCase = true) } -> "You already have a project with that name"
        else -> null
    }
}

// ---------- Projects and pins ----------

/** A Studio project is a named group of files. The files stay where they are in Downloads/GitPlay; only the grouping is stored. */
@Serializable
data class StudioProject(val id: String, val name: String, val files: List<String> = emptyList(), val created: Long = 0L)

@Serializable
data class StudioState(val pinned: List<String> = emptyList(), val projects: List<StudioProject> = emptyList())

fun StudioState.isPinned(uri: String) = uri in pinned

fun StudioState.togglePin(uri: String): StudioState =
    copy(pinned = if (uri in pinned) pinned - uri else listOf(uri) + pinned)

fun StudioState.project(id: String?): StudioProject? = projects.firstOrNull { it.id == id }

fun StudioState.projectsOf(uri: String): List<StudioProject> = projects.filter { uri in it.files }

fun StudioState.addProject(name: String, files: List<String>, now: Long): Pair<StudioState, StudioProject> {
    var id = "p" + now.toString(36)
    var n = 2
    while (projects.any { it.id == id }) id = "p" + now.toString(36) + n++
    val made = StudioProject(id, name.trim(), files.distinct(), now)
    return copy(projects = listOf(made) + projects) to made
}

private fun StudioState.edit(id: String, change: (StudioProject) -> StudioProject) =
    copy(projects = projects.map { if (it.id == id) change(it) else it })

fun StudioState.renameProject(id: String, name: String) = edit(id) { it.copy(name = name.trim()) }
fun StudioState.deleteProject(id: String) = copy(projects = projects.filterNot { it.id == id })
fun StudioState.addFiles(id: String, uris: Collection<String>) = edit(id) { it.copy(files = (it.files + uris).distinct()) }
fun StudioState.removeFile(id: String, uri: String) = edit(id) { it.copy(files = it.files - uri) }

/** A file was deleted: forget it everywhere. */
fun StudioState.forget(uri: String) = copy(pinned = pinned - uri, projects = projects.map { it.copy(files = it.files - uri) })

/** A file got a new Uri (some Android versions change it on rename): keep its pin and projects. */
fun StudioState.move(from: String, to: String): StudioState {
    if (from == to) return this
    fun swap(list: List<String>) = list.map { if (it == from) to else it }.distinct()
    return copy(pinned = swap(pinned), projects = projects.map { it.copy(files = swap(it.files)) })
}

object StudioCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    fun encode(state: StudioState): String = json.encodeToString(state)

    /** Anything unreadable becomes an empty Studio rather than a crash. */
    fun decode(text: String?): StudioState =
        if (text.isNullOrBlank()) StudioState() else runCatching { json.decodeFromString<StudioState>(text) }.getOrDefault(StudioState())
}

// ---------- Project starters ----------

enum class ProjectKit(val label: String, val hint: String) {
    EMPTY("Empty", "Start with nothing"),
    WEB("Web page", "HTML, CSS and JavaScript"),
    PYTHON("Python", "main.py and a README"),
    NOTES("Notes", "A README and a to-do list"),
}

class KitFile(val name: String, val text: String)

/**
 * The files a starter creates. Names that are already taken in Downloads/GitPlay get the project's name in front
 * ("shop-index.html"), and the files that point at each other use the names they ended up with.
 */
fun kitFiles(kit: ProjectKit, project: String, taken: Collection<String>): List<KitFile> {
    val base = when (kit) {
        ProjectKit.EMPTY -> return emptyList()
        ProjectKit.WEB -> listOf("index.html", "style.css", "script.js")
        ProjectKit.PYTHON -> listOf("main.py", "README.md")
        ProjectKit.NOTES -> listOf("README.md", "todo.md")
    }
    val clash = base.any { b -> taken.any { it.equals(b, ignoreCase = true) } }
    val prefix = if (clash) slug(project) + "-" else ""
    val used = taken.toMutableList()
    val names = base.map { b -> uniqueName(prefix + b, used).also { used += it } }
    val title = project.trim()
    return when (kit) {
        ProjectKit.WEB -> listOf(
            KitFile(
                names[0],
                "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"utf-8\">\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n  <title>$title</title>\n  <link rel=\"stylesheet\" href=\"${names[1]}\">\n</head>\n<body>\n  <h1>$title</h1>\n  <script src=\"${names[2]}\"></script>\n</body>\n</html>\n",
            ),
            KitFile(names[1], "body {\n  font-family: system-ui, sans-serif;\n  margin: 2rem;\n}\n"),
            KitFile(names[2], "console.log(\"Hello from $title\");\n"),
        )
        ProjectKit.PYTHON -> listOf(
            KitFile(names[0], "def main():\n    print(\"Hello from $title\")\n\n\nif __name__ == \"__main__\":\n    main()\n"),
            KitFile(names[1], "# $title\n\nRun it with `python ${names[0]}`.\n"),
        )
        ProjectKit.NOTES -> listOf(
            KitFile(names[0], "# $title\n\n"),
            KitFile(names[1], "# To do\n\n- [ ] \n"),
        )
        ProjectKit.EMPTY -> emptyList()
    }
}
