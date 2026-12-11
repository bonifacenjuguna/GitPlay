package com.gitplay.app.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gitplay.app.data.FileIconStyle

/*
 * Colored file & folder icons, VS Code style.
 *
 * Every icon is drawn in code (no extra drawables): a page or folder shape in the file type's
 * color, carrying either a short label ("KT", "TS", "{ }") or a small glyph (lock, gear, git…).
 * Unknown files still show their extension, so nothing ever falls back to a blank page.
 *
 * Lookup order for files: exact name → name prefix → doc words (README, LICENSE, CHANGES…)
 * → compound extension (.d.ts, .gradle.kts) → test files → extension → generic.
 */

val LocalFileIconStyle = compositionLocalOf { FileIconStyle.VIVID }

enum class Glyph {
    NONE, LOCK, GEAR, GIT, IMAGE, ARCHIVE, KEY, SHIELD, HEART, BOOK, CHECK, TERMINAL,
    DATABASE, PLAY, MUSIC, LAW, SPARK, PEOPLE, CLOCK, CONTAINERS, GLOBE, TRIANGLE, UP,
}

/** [color] 0 means "use the theme's primary color" (default folders follow Material You). */
@Immutable
data class FileIconSpec(val color: Long, val label: String = "", val glyph: Glyph = Glyph.NONE)

private fun t(color: Long, label: String) = FileIconSpec(color, label)
private fun g(color: Long, glyph: Glyph) = FileIconSpec(color, glyph = glyph)

object FileIcons {
    private const val GREY = 0xFF90A4AE
    private const val NPM = 0xFFCB3837
    private const val TS = 0xFF3178C6
    private const val JS = 0xFFF0DB4F
    private const val KOTLIN = 0xFF7F52FF
    private const val GRADLE = 0xFF209BC4
    private const val PYTHON = 0xFF3776AB
    private const val RUST = 0xFFDEA584
    private const val GO = 0xFF00ADD8
    private const val RUBY = 0xFFCC342D
    private const val ANDROID = 0xFF3DDC84
    private const val DOCKER = 0xFF2496ED
    private const val GIT = 0xFFF05032
    private const val AI = 0xFFD97757

    // ---------- by extension ----------
    private val byExt: Map<String, FileIconSpec> = buildMap {
        // web
        put("js", t(JS, "JS")); put("mjs", t(JS, "JS")); put("cjs", t(JS, "JS"))
        put("ts", t(TS, "TS")); put("mts", t(TS, "TS")); put("cts", t(TS, "TS"))
        put("jsx", t(0xFF61DAFB, "JSX")); put("tsx", t(0xFF2D79C7, "TSX"))
        put("html", t(0xFFE34F26, "</>")); put("htm", t(0xFFE34F26, "</>")); put("xhtml", t(0xFFE34F26, "</>"))
        put("css", t(0xFF1572B6, "#")); put("scss", t(0xFFCC6699, "S")); put("sass", t(0xFFCC6699, "S"))
        put("less", t(0xFF2A4D80, "LS")); put("styl", t(0xFFB3D107, "ST"))
        put("vue", t(0xFF41B883, "VUE")); put("svelte", t(0xFFFF3E00, "SV")); put("astro", t(0xFFFF5D01, "AST"))
        put("wasm", t(0xFF654FF0, "WA")); put("graphql", t(0xFFE10098, "GQL")); put("gql", t(0xFFE10098, "GQL"))
        put("ejs", t(0xFFA91E50, "EJS")); put("hbs", t(0xFFF0772B, "HBS")); put("pug", t(0xFFA86454, "PUG"))
        put("http", t(0xFF00897B, "API")); put("rest", t(0xFF00897B, "API"))
        // jvm & mobile
        put("kt", t(KOTLIN, "KT")); put("kts", t(KOTLIN, "KTS"))
        put("java", t(0xFFE76F00, "J")); put("class", t(0xFFE76F00, "CLS"))
        put("groovy", t(0xFF4298B8, "GVY")); put("gradle", t(GRADLE, "G"))
        put("scala", t(0xFFDC322F, "SC")); put("clj", t(0xFF5881D8, "CLJ")); put("cljs", t(0xFF5881D8, "CLJ"))
        put("swift", t(0xFFF05138, "SW")); put("m", t(0xFF438EFF, "M")); put("mm", t(0xFF438EFF, "MM"))
        put("dart", t(0xFF0175C2, "DA"))
        put("apk", t(ANDROID, "APK")); put("aab", t(ANDROID, "AAB")); put("aar", g(ANDROID, Glyph.ARCHIVE))
        put("jar", g(0xFFE76F00, Glyph.ARCHIVE)); put("war", g(0xFFE76F00, Glyph.ARCHIVE))
        put("pro", g(ANDROID, Glyph.SHIELD)); put("keystore", g(0xFFF9A825, Glyph.KEY)); put("jks", g(0xFFF9A825, Glyph.KEY))
        put("plist", t(0xFF8E8E93, "PL")); put("storyboard", t(0xFFF05138, "SB")); put("xib", t(0xFFF05138, "XIB"))
        // systems
        put("c", t(0xFF659AD2, "C")); put("h", t(0xFF9575CD, "H"))
        put("cpp", t(0xFF00599C, "C++")); put("cc", t(0xFF00599C, "C++")); put("cxx", t(0xFF00599C, "C++"))
        put("hpp", t(0xFF9575CD, "H++")); put("hh", t(0xFF9575CD, "H++"))
        put("cs", t(0xFF512BD4, "C#")); put("fs", t(0xFF378BBA, "F#")); put("vb", t(0xFF945DB7, "VB"))
        put("csproj", t(0xFF512BD4, "PRJ")); put("sln", t(0xFF512BD4, "SLN"))
        put("rs", t(RUST, "RS")); put("go", t(GO, "GO")); put("zig", t(0xFFF7A41D, "ZIG"))
        put("nim", t(0xFFFFC200, "NIM")); put("v", t(0xFF5D87BF, "V")); put("d", t(0xFFB03931, "D"))
        put("asm", t(0xFF6E4C13, "ASM")); put("s", t(0xFF6E4C13, "ASM"))
        put("sol", t(0xFF8A92B2, "SOL")); put("cu", t(0xFF76B900, "CU"))
        // scripting
        put("py", t(PYTHON, "PY")); put("pyi", t(PYTHON, "PYI")); put("pyw", t(PYTHON, "PY"))
        put("ipynb", t(0xFFF37626, "NB")); put("pyc", t(0xFF607D8B, "PYC"))
        put("rb", t(RUBY, "RB")); put("erb", t(RUBY, "ERB")); put("gemspec", t(RUBY, "GEM"))
        put("php", t(0xFF777BB4, "PHP")); put("lua", t(0xFF2C2D72, "LUA")); put("pl", t(0xFF39457E, "PL"))
        put("r", t(0xFF276DC3, "R")); put("jl", t(0xFF9558B2, "JL"))
        put("ex", t(0xFF6E4A7E, "EX")); put("exs", t(0xFF6E4A7E, "EX")); put("erl", t(0xFFA90533, "ERL"))
        put("hs", t(0xFF5E5086, "HS")); put("ml", t(0xFFEC6813, "ML")); put("elm", t(0xFF60B5CC, "ELM"))
        put("sh", g(0xFF4EAA25, Glyph.TERMINAL)); put("bash", g(0xFF4EAA25, Glyph.TERMINAL))
        put("zsh", g(0xFF4EAA25, Glyph.TERMINAL)); put("fish", g(0xFF4EAA25, Glyph.TERMINAL))
        put("ps1", g(0xFF5391FE, Glyph.TERMINAL)); put("psm1", g(0xFF5391FE, Glyph.TERMINAL))
        put("bat", g(0xFFC1F12E, Glyph.TERMINAL)); put("cmd", g(0xFFC1F12E, Glyph.TERMINAL))
        put("vim", t(0xFF019733, "VIM")); put("awk", g(0xFF4EAA25, Glyph.TERMINAL))
        // data & config
        put("json", t(0xFFF5A623, "{ }")); put("jsonc", t(0xFFF5A623, "{ }")); put("json5", t(0xFFF5A623, "{ }"))
        put("jsonl", t(0xFFF5A623, "{ }")); put("ndjson", t(0xFFF5A623, "{ }")); put("geojson", t(0xFF4CAF50, "{ }"))
        put("yaml", t(0xFFCB171E, "YML")); put("yml", t(0xFFCB171E, "YML"))
        put("toml", t(0xFF9C4221, "TML")); put("xml", t(0xFFF1662A, "XML")); put("xsd", t(0xFFF1662A, "XSD"))
        put("ini", g(0xFF6D8086, Glyph.GEAR)); put("cfg", g(0xFF6D8086, Glyph.GEAR)); put("conf", g(0xFF6D8086, Glyph.GEAR))
        put("properties", g(0xFF6D8086, Glyph.GEAR)); put("config", g(0xFF6D8086, Glyph.GEAR))
        put("csv", t(0xFF43A047, "CSV")); put("tsv", t(0xFF43A047, "TSV"))
        put("sql", g(0xFFE38C00, Glyph.DATABASE)); put("db", g(0xFF0F80CC, Glyph.DATABASE))
        put("sqlite", g(0xFF0F80CC, Glyph.DATABASE)); put("sqlite3", g(0xFF0F80CC, Glyph.DATABASE))
        put("prisma", t(0xFF5A67D8, "PRI")); put("proto", t(0xFF4285F4, "PB"))
        put("tf", t(0xFF7B42BC, "TF")); put("tfvars", t(0xFF7B42BC, "TF")); put("hcl", t(0xFF7B42BC, "HCL"))
        put("nix", t(0xFF5277C3, "NIX")); put("env", g(0xFFF9A825, Glyph.KEY))
        put("lock", g(GREY, Glyph.LOCK)); put("lockb", g(0xFFFBF0DF, Glyph.LOCK))
        put("log", t(0xFF8D6E63, "LOG")); put("diff", t(0xFF43A047, "+/-")); put("patch", t(0xFF43A047, "+/-"))
        put("mk", t(0xFF6D8086, "MK")); put("cmake", t(0xFF064F8C, "CM"))
        // docs
        put("md", t(0xFF42A5F5, "MD")); put("markdown", t(0xFF42A5F5, "MD")); put("mdx", t(0xFFF9AC00, "MDX"))
        put("txt", t(0xFF9E9E9E, "TXT")); put("rst", t(0xFF9E9E9E, "RST")); put("adoc", t(0xFFE40046, "AD"))
        put("org", t(0xFF77AA99, "ORG")); put("tex", t(0xFF3D6117, "TEX")); put("bib", t(0xFF3D6117, "BIB"))
        put("pdf", t(0xFFE53935, "PDF")); put("epub", g(0xFF85B533, Glyph.BOOK))
        put("doc", t(0xFF2B579A, "DOC")); put("docx", t(0xFF2B579A, "DOC")); put("odt", t(0xFF2B579A, "ODT"))
        put("xls", t(0xFF217346, "XLS")); put("xlsx", t(0xFF217346, "XLS")); put("ods", t(0xFF217346, "ODS"))
        put("ppt", t(0xFFD24726, "PPT")); put("pptx", t(0xFFD24726, "PPT")); put("key", t(0xFF0070C9, "KEY"))
        // media
        for (e in listOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "heic", "heif", "avif", "tiff", "tif", "psd", "raw"))
            put(e, g(0xFF26A69A, Glyph.IMAGE))
        put("svg", t(0xFFFFB13B, "SVG")); put("ai", t(0xFFFF9A00, "AI")); put("fig", t(0xFFA259FF, "FIG"))
        put("sketch", t(0xFFF7B500, "SK")); put("xcf", g(0xFF26A69A, Glyph.IMAGE))
        for (e in listOf("mp4", "mov", "webm", "mkv", "avi", "m4v", "wmv", "flv")) put(e, g(0xFFE91E63, Glyph.PLAY))
        for (e in listOf("mp3", "wav", "ogg", "flac", "m4a", "aac", "opus", "mid", "midi")) put(e, g(0xFFAB47BC, Glyph.MUSIC))
        for (e in listOf("ttf", "otf", "woff", "woff2", "eot")) put(e, t(0xFF607D8B, "Aa"))
        for (e in listOf("glb", "gltf", "obj", "fbx", "stl", "blend")) put(e, t(0xFFFF7043, "3D"))
        // archives & binaries
        for (e in listOf("zip", "tar", "gz", "tgz", "rar", "7z", "bz2", "xz", "zst", "whl", "deb", "rpm", "dmg", "iso"))
            put(e, g(0xFFAF7D52, Glyph.ARCHIVE))
        for (e in listOf("exe", "dll", "so", "dylib", "bin", "o", "a", "msi")) put(e, t(0xFF607D8B, "BIN"))
        // security
        for (e in listOf("pem", "crt", "cer", "der", "p12", "pfx", "pub")) put(e, g(0xFF43A047, Glyph.SHIELD))
        for (e in listOf("gpg", "asc", "sig", "ppk")) put(e, g(0xFFF9A825, Glyph.KEY))
    }

    // ---------- whole names ----------
    private val exact: Map<String, FileIconSpec> = buildMap {
        // git
        for (n in listOf(".gitignore", ".gitattributes", ".gitmodules", ".gitkeep", ".mailmap", ".git-blame-ignore-revs", ".keep"))
            put(n, g(GIT, Glyph.GIT))
        put(".gitlab-ci.yml", t(0xFFFC6D26, "GL"))
        put("codeowners", g(0xFF8E24AA, Glyph.PEOPLE)); put("authors", g(0xFF66BB6A, Glyph.PEOPLE))
        put("contributors", g(0xFF66BB6A, Glyph.PEOPLE)); put("maintainers", g(0xFF66BB6A, Glyph.PEOPLE))
        put("funding.yml", g(0xFFEA4AAA, Glyph.HEART)); put("dependabot.yml", t(0xFF0366D6, "DB"))
        put("notice", t(0xFF78909C, "i")); put("support.md", t(0xFF26A69A, "?"))
        put("pull_request_template.md", t(0xFF8957E5, "PR")); put("issue_template.md", t(0xFF3FB950, "!"))
        // AI agents
        for (n in listOf("claude.md", "agents.md", "gemini.md", ".cursorrules", ".windsurfrules", "copilot-instructions.md", "llms.txt", ".clinerules"))
            put(n, g(AI, Glyph.SPARK))
        // javascript ecosystem
        put("package.json", t(NPM, "npm")); put("package-lock.json", g(NPM, Glyph.LOCK))
        put(".npmrc", t(NPM, "npm")); put(".npmignore", t(NPM, "npm")); put(".nvmrc", t(0xFF8BC34A, "NVM"))
        put("yarn.lock", g(0xFF2C8EBB, Glyph.LOCK)); put(".yarnrc", t(0xFF2C8EBB, "Y")); put(".yarnrc.yml", t(0xFF2C8EBB, "Y"))
        put("pnpm-lock.yaml", g(0xFFF69220, Glyph.LOCK)); put("pnpm-workspace.yaml", t(0xFFF69220, "PN"))
        put("bun.lockb", g(0xFFFBF0DF, Glyph.LOCK)); put("bun.lock", g(0xFFFBF0DF, Glyph.LOCK))
        put("vercel.json", g(0xFF000000, Glyph.TRIANGLE)); put(".vercelignore", g(0xFF000000, Glyph.TRIANGLE))
        put("netlify.toml", t(0xFF00C7B7, "NF")); put("firebase.json", t(0xFFFFCA28, "FB"))
        put("angular.json", t(0xFFDD0031, "NG")); put("nx.json", t(0xFF143055, "NX")); put("turbo.json", t(0xFFEF4444, "TB"))
        put("biome.json", t(0xFF60A5FA, "BIO")); put("deno.json", t(0xFF70FFAF, "DNO")); put("deno.jsonc", t(0xFF70FFAF, "DNO"))
        put(".browserslistrc", g(0xFFFFD539, Glyph.GLOBE)); put("manifest.json", g(0xFF5A0FC8, Glyph.GLOBE))
        put("robots.txt", t(0xFF78909C, "BOT")); put("favicon.ico", g(0xFFFFB300, Glyph.IMAGE))
        put(".editorconfig", g(0xFF6D8086, Glyph.GEAR)); put(".prettierignore", t(0xFFF7B93E, "P"))
        put(".eslintignore", t(0xFF4B32C3, "ES")); put(".dockerignore", g(DOCKER, Glyph.CONTAINERS))
        // android / gradle / jvm
        put("build.gradle", t(GRADLE, "G")); put("build.gradle.kts", t(GRADLE, "G"))
        put("settings.gradle", g(GRADLE, Glyph.GEAR)); put("settings.gradle.kts", g(GRADLE, Glyph.GEAR))
        put("gradle.properties", g(GRADLE, Glyph.GEAR)); put("gradle-wrapper.properties", g(GRADLE, Glyph.GEAR))
        put("libs.versions.toml", t(GRADLE, "G")); put("gradlew", g(GRADLE, Glyph.TERMINAL)); put("gradlew.bat", g(GRADLE, Glyph.TERMINAL))
        put("gradle-wrapper.jar", g(GRADLE, Glyph.ARCHIVE)); put("local.properties", g(0xFFF9A825, Glyph.KEY))
        put("androidmanifest.xml", t(ANDROID, "A")); put("proguard-rules.pro", g(ANDROID, Glyph.SHIELD))
        put("google-services.json", t(0xFFFFCA28, "FB")); put("pom.xml", t(0xFFC71A36, "M"))
        // python
        put("pyproject.toml", g(PYTHON, Glyph.GEAR)); put("setup.py", g(PYTHON, Glyph.GEAR)); put("setup.cfg", g(PYTHON, Glyph.GEAR))
        put("pipfile", t(PYTHON, "PIP")); put("pipfile.lock", g(PYTHON, Glyph.LOCK)); put("poetry.lock", g(PYTHON, Glyph.LOCK))
        put("uv.lock", g(0xFFDE5FE9, Glyph.LOCK)); put("tox.ini", g(PYTHON, Glyph.CHECK)); put("manage.py", t(0xFF0C4B33, "DJ"))
        put(".python-version", t(PYTHON, "PY")); put("conftest.py", g(PYTHON, Glyph.CHECK))
        put(".pre-commit-config.yaml", g(0xFFFAB040, Glyph.CHECK)); put(".pre-commit-hooks.yaml", g(0xFFFAB040, Glyph.CHECK))
        // other ecosystems
        put("cargo.toml", g(RUST, Glyph.GEAR)); put("cargo.lock", g(RUST, Glyph.LOCK)); put("rust-toolchain.toml", t(RUST, "RS"))
        put("go.mod", t(GO, "MOD")); put("go.sum", g(GO, Glyph.LOCK)); put("go.work", t(GO, "GO"))
        put("gemfile.lock", g(RUBY, Glyph.LOCK)); put("composer.json", t(0xFF885630, "CMP")); put("composer.lock", g(0xFF885630, Glyph.LOCK))
        put("pubspec.yaml", t(0xFF0175C2, "PUB")); put("pubspec.lock", g(0xFF0175C2, Glyph.LOCK))
        put("package.swift", t(0xFFF05138, "SPM")); put("podfile.lock", g(0xFFEE3322, Glyph.LOCK))
        put("flake.nix", t(0xFF5277C3, "NIX")); put("flake.lock", g(0xFF5277C3, Glyph.LOCK))
        put(".travis.yml", t(0xFFCD324A, "CI"))
        put(".htaccess", g(0xFFD22128, Glyph.GEAR)); put("nginx.conf", t(0xFF009639, "NGX"))
        put(".tool-versions", g(0xFF6D8086, Glyph.GEAR)); put(".node-version", t(0xFF8BC34A, "NVM"))
    }

    /** Names that start with these (e.g. "Dockerfile.dev", "next.config.mjs", ".env.local"). */
    private val prefixes: List<Pair<String, FileIconSpec>> = listOf(
        "dockerfile" to g(DOCKER, Glyph.CONTAINERS),
        "containerfile" to g(DOCKER, Glyph.CONTAINERS),
        "docker-compose" to g(DOCKER, Glyph.CONTAINERS),
        "compose.y" to g(DOCKER, Glyph.CONTAINERS),
        ".env" to g(0xFFF9A825, Glyph.KEY),
        ".git" to g(GIT, Glyph.GIT),
        "tsconfig" to g(TS, Glyph.GEAR),
        "jsconfig" to g(JS, Glyph.GEAR),
        ".eslintrc" to t(0xFF4B32C3, "ES"), "eslint.config." to t(0xFF4B32C3, "ES"),
        ".prettierrc" to t(0xFFF7B93E, "P"), "prettier.config." to t(0xFFF7B93E, "P"),
        ".babelrc" to t(0xFFF9DC3E, "B"), "babel.config." to t(0xFFF9DC3E, "B"),
        ".stylelintrc" to t(0xFF263238, "SL"), "stylelint.config." to t(0xFF263238, "SL"),
        "jest.config." to g(0xFFC21325, Glyph.CHECK), "vitest.config." to g(0xFF6E9F18, Glyph.CHECK),
        "playwright.config." to g(0xFF2EAD33, Glyph.CHECK), "cypress.config." to g(0xFF69D3A7, Glyph.CHECK),
        "karma.conf." to g(0xFF56C5A8, Glyph.CHECK),
        "vite.config." to t(0xFF646CFF, "V"), "next.config." to t(0xFF000000, "N"),
        "nuxt.config." to t(0xFF00DC82, "NX"), "svelte.config." to t(0xFFFF3E00, "SV"),
        "astro.config." to t(0xFFFF5D01, "AST"), "remix.config." to t(0xFF121212, "RMX"),
        "tailwind.config." to t(0xFF38BDF8, "TW"), "postcss.config." to t(0xFFDD3A0A, "PC"),
        "webpack.config." to t(0xFF8DD6F9, "WP"), "rollup.config." to t(0xFFEC4A3F, "RU"),
        "esbuild." to t(0xFFFFCF00, "EB"), "metro.config." to t(0xFFEF4242, "MET"),
        "commitlint.config." to g(0xFF11B4AC, Glyph.CHECK), ".commitlintrc" to g(0xFF11B4AC, Glyph.CHECK),
        ".lintstagedrc" to g(0xFF4EAA25, Glyph.CHECK), ".husky" to g(0xFF4EAA25, Glyph.CHECK),
        "requirements" to t(PYTHON, "REQ"),
        "makefile" to t(0xFF6D8086, "MK"), "gnumakefile" to t(0xFF6D8086, "MK"),
        "cmakelists" to t(0xFF064F8C, "CM"), "justfile" to t(0xFF6D8086, "JF"), "taskfile" to t(0xFF29BEB0, "TF"),
        "jenkinsfile" to t(0xFFD24939, "JK"), "vagrantfile" to t(0xFF1868F2, "VG"),
        "procfile" to t(0xFF430098, "PF"), "gemfile" to t(RUBY, "GEM"), "rakefile" to t(RUBY, "RK"),
        "podfile" to t(0xFFEE3322, "POD"), "brewfile" to t(0xFFFBB040, "BRW"),
        "fastfile" to t(0xFF00F200, "FL"), "appfile" to t(0xFF00F200, "FL"),
    )

    /** Repo-meta docs, matched by word so "COVEX_CHANGES.md" and "CONTRIBUTING-COVEX.md" work too. */
    private val docWords: List<Pair<String, FileIconSpec>> = listOf(
        "readme" to g(0xFF42A5F5, Glyph.BOOK),
        "conduct" to g(0xFFE91E63, Glyph.HEART),
        "contributing" to g(0xFF66BB6A, Glyph.PEOPLE),
        "changelog" to g(0xFF7E57C2, Glyph.CLOCK),
        "changes" to g(0xFF7E57C2, Glyph.CLOCK),
        "history" to g(0xFF7E57C2, Glyph.CLOCK),
        "releases" to g(0xFF7E57C2, Glyph.CLOCK),
        "license" to g(0xFFD4A017, Glyph.LAW),
        "licence" to g(0xFFD4A017, Glyph.LAW),
        "copying" to g(0xFFD4A017, Glyph.LAW),
        "unlicense" to g(0xFFD4A017, Glyph.LAW),
        "security" to g(0xFFE53935, Glyph.SHIELD),
        "notice" to t(0xFF78909C, "i"),
        "todo" to g(0xFF43A047, Glyph.CHECK),
        "roadmap" to t(0xFF26A69A, "RM"),
        "notifications" to t(0xFFFFB300, "!"),
    )
    private val docExts = setOf("", "md", "markdown", "txt", "rst", "adoc", "org", "mdx")

    private val compound: List<Pair<String, FileIconSpec>> = listOf(
        ".d.ts" to t(TS, "DTS"), ".d.mts" to t(TS, "DTS"),
        ".gradle.kts" to t(GRADLE, "G"),
        ".min.js" to t(0xFFB0A42E, "MIN"), ".min.css" to t(0xFF0E5A92, "MIN"),
        ".module.css" to t(0xFF1572B6, "#"), ".module.scss" to t(0xFFCC6699, "S"),
        ".tar.gz" to g(0xFFAF7D52, Glyph.ARCHIVE), ".tar.xz" to g(0xFFAF7D52, Glyph.ARCHIVE),
        ".g.dart" to t(0xFF78909C, "GEN"), ".freezed.dart" to t(0xFF78909C, "GEN"),
        ".blade.php" to t(0xFFF05340, "BLD"), ".env.example" to g(0xFFFBC02D, Glyph.KEY),
    )
    private val codeExts = setOf(
        "kt", "java", "ts", "tsx", "js", "jsx", "mjs", "cjs", "py", "go", "rs", "rb", "swift",
        "dart", "cs", "php", "scala", "cpp", "c", "ex", "exs", "vue", "svelte",
    )

    fun forFile(path: String): FileIconSpec {
        val name = path.substringAfterLast('/')
        val lower = name.lowercase()
        exact[lower]?.let { return it }
        prefixes.firstOrNull { lower.startsWith(it.first) }?.let { return it.second }

        val ext = lower.substringAfterLast('.', "")
        val stem = if (ext.isEmpty()) lower else lower.dropLast(ext.length + 1)
        if (ext in docExts) {
            val words = stem.split('-', '_', '.', ' ')
            docWords.firstOrNull { (w, _) -> w in words || stem.startsWith(w) }?.let { return it.second }
        }
        if (lower.contains(".stories.")) return t(0xFFFF4785, "SB")
        compound.firstOrNull { lower.endsWith(it.first) }?.let { return it.second }

        if (ext in codeExts) {
            val origStem = name.dropLast(ext.length + 1)
            val isTest = lower.contains(".test.") || lower.contains(".spec.") || lower.contains("_test.") ||
                lower.startsWith("test_") || origStem.endsWith("Test") || origStem.endsWith("Tests") || origStem.endsWith("Spec")
            if (isTest) byExt[ext]?.let { return it.copy(label = "", glyph = Glyph.CHECK) }
        }
        byExt[ext]?.let { return it }
        return if (ext.length in 1..4 && ext.all { it.isLetterOrDigit() }) t(GREY, ext.uppercase()) else t(GREY, "")
    }

    // ---------- folders ----------
    private val folders: Map<String, FileIconSpec> = buildMap {
        fun all(spec: FileIconSpec, vararg names: String) = names.forEach { put(it, spec) }
        all(t(0xFF4CAF50, "</>"), "src", "source", "sources", "code")
        all(t(0xFFC0CA33, "LIB"), "lib", "libs", "library", "packages", "modules")
        all(g(0xFF26A69A, Glyph.CHECK), "test", "tests", "__tests__", "spec", "specs", "e2e", "androidtest", "testing", "integration")
        all(g(0xFF80CBC4, Glyph.CHECK), "__mocks__", "mocks", "fixtures", "__snapshots__", "testdata")
        all(g(0xFF42A5F5, Glyph.BOOK), "docs", "doc", "documentation", "wiki", "guides", "manual")
        all(g(0xFF607D8B, Glyph.GIT), ".github", ".gitlab", ".git", ".gitea", ".forgejo")
        all(g(0xFF2088FF, Glyph.PLAY), "workflows", ".circleci", "ci", ".buildkite")
        all(t(0xFF3FB950, "!"), "issue_template", "discussion_template")
        all(t(0xFF2196F3, "VS"), ".vscode")
        all(t(0xFFFE315D, "IJ"), ".idea", ".fleet")
        all(g(AI, Glyph.SPARK), ".claude", ".cursor", ".windsurf", ".ai", "prompts", ".agents")
        all(g(0xFF8BC34A, Glyph.ARCHIVE), "node_modules", ".pnpm-store", ".yarn", "bower_components")
        all(g(0xFF8D6E63, Glyph.GEAR), "build", "target", "out", "obj", ".gradle", ".next", ".nuxt", ".svelte-kit", ".output", "generated")
        all(g(0xFFFF7043, Glyph.ARCHIVE), "dist", "release", "releases", "artifacts", "packages-dist")
        all(g(0xFF8D6E63, Glyph.ARCHIVE), "vendor", "third_party", "thirdparty", "external", "deps", ".venv", "venv", "env", "site-packages")
        all(g(0xFFFFCA28, Glyph.IMAGE), "assets", "static", "media")
        all(g(0xFF009688, Glyph.IMAGE), "images", "img", "imgs", "icons", "pictures", "screenshots", "photos", "drawable", "mipmap")
        all(g(0xFFEC407A, Glyph.IMAGE), "branding", "brand", "design", "logo", "logos", "art", "graphics")
        all(t(0xFF8BC34A, "RES"), "res", "resources", "raw")
        all(g(0xFF03A9F4, Glyph.GLOBE), "public", "www", "web", "site", "website", "html", "wwwroot")
        all(g(0xFF4DB6AC, Glyph.GLOBE), "i18n", "l10n", "locales", "locale", "lang", "langs", "translations")
        all(t(0xFF7C4DFF, "UI"), "components", "ui", "views", "screens", "pages", "layouts", "layout", "widgets", "templates")
        all(t(0xFFFFA000, "API"), "api", "routes", "server", "backend", "controllers", "endpoints", "handlers", "services")
        all(g(0xFF78909C, Glyph.GEAR), "config", "configs", "configuration", "settings", ".config", "conf", "etc", "env")
        all(g(0xFF66BB6A, Glyph.TERMINAL), "scripts", "bin", "tools", "tasks", "cli", "commands", ".husky")
        all(g(0xFF0288D1, Glyph.DATABASE), "data", "db", "database", "migrations", "seeds", "sql", "prisma", "storage")
        all(t(0xFFEF6C00, "{ }"), "models", "model", "entities", "schemas", "schema", "dto", "domain")
        all(t(0xFF3178C6, "T"), "types", "typings", "@types", "interfaces")
        all(t(0xFF9575CD, "fn"), "utils", "util", "helpers", "helper", "common", "shared", "core", "support", "extensions")
        all(t(0xFF26C6DA, "use"), "hooks", "composables")
        all(t(0xFFAB47BC, "ST"), "store", "stores", "state", "redux", "viewmodels", "viewmodel")
        all(t(0xFFEC407A, "#"), "styles", "style", "css", "scss", "sass", "theme", "themes")
        all(t(0xFF607D8B, "Aa"), "fonts", "font", "typography")
        all(g(0xFFE53935, Glyph.SHIELD), "auth", "security", "permissions", "guards", "middleware")
        all(g(0xFFF9A825, Glyph.KEY), "secrets", "keys", "certs", "certificates", ".ssh", "credentials")
        all(t(0xFFFFB300, "!"), "notify", "notifications", "alerts")
        all(g(0xFF2496ED, Glyph.CONTAINERS), "docker", ".docker", ".devcontainer", "containers")
        all(g(0xFF326CE5, Glyph.CONTAINERS), "k8s", "kubernetes", "helm", "charts", "deploy", "deployment", "infra", "terraform", "ansible")
        all(t(0xFF8D6E63, "LOG"), "logs", "log")
        all(g(0xFF9E9E9E, Glyph.CLOCK), "tmp", "temp", "cache", ".cache", "backup", "backups", "archive", "old")
        all(g(0xFF7CB342, Glyph.PLAY), "examples", "example", "samples", "sample", "demo", "demos", "playground", "sandbox")
        all(g(0xFFAB47BC, Glyph.MUSIC), "audio", "sounds", "music")
        all(g(0xFFE91E63, Glyph.PLAY), "video", "videos", "animations")
        all(g(0xFF5C6BC0, Glyph.PEOPLE), "user", "users", "people", "profile", "accounts", "team", "members")
        all(t(0xFF26A69A, "%"), "stats", "statistics", "analytics", "metrics", "charts-data")
        all(t(0xFF78909C, "i"), "about", "info")
        all(t(0xFFE76F00, "J"), "java")
        all(t(KOTLIN, "KT"), "kotlin")
        all(t(GRADLE, "G"), "gradle", "wrapper", "buildsrc", "build-logic")
        all(t(ANDROID, "A"), "android", "app")
        all(t(0xFF8E8E93, "iOS"), "ios", "macos")
        all(t(0xFFF37626, "NB"), "notebooks")
        all(t(0xFF26A69A, "{ }"), "gists", "snippets")
        all(g(0xFF4CAF50, Glyph.CHECK), "main")
    }

    fun forFolder(path: String): FileIconSpec {
        val name = path.trimEnd('/').substringAfterLast('/')
        if (name == "..") return g(0xFF90A4AE, Glyph.UP)
        val lower = name.lowercase()
        folders[lower]?.let { return it }
        when {
            lower.startsWith("drawable") || lower.startsWith("mipmap") -> return g(0xFF009688, Glyph.IMAGE)
            lower.startsWith("values") -> return t(0xFF8BC34A, "RES")
            lower.startsWith("layout") -> return t(0xFF7C4DFF, "UI")
            lower.startsWith(".") -> return t(0xFF90A4AE, "")
        }
        return FileIconSpec(0L)
    }
}

// ---------------------------------------------------------------------------------------------
// Drawing
// ---------------------------------------------------------------------------------------------

/** One icon for a file or folder name. Respects the user's File icons setting. */
@Composable
fun FileTypeIcon(name: String, isDir: Boolean, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val style = LocalFileIconStyle.current
    if (style == FileIconStyle.PLAIN) {
        Icon(
            painterResource(if (isDir) Ic.Folder else Ic.File), null, modifier.size(size),
            tint = if (isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val spec = remember(name, isDir) { if (isDir) FileIcons.forFolder(name) else FileIcons.forFile(name) }
    val dark = LocalBase.current.luminance() < 0.5f
    val primary = MaterialTheme.colorScheme.primary
    val measurer = rememberTextMeasurer()
    val vivid = style == FileIconStyle.VIVID

    Box(
        modifier.size(size).drawWithCache {
            val u = this.size.minDimension / 24f
            val base = if (spec.color == 0L) primary else adjustForTheme(Color(spec.color), dark)
            val ink = if (vivid) contrastOn(base) else tonalInk(base, dark)
            val cx = 12f * u
            val cy = if (isDir) 14.8f * u else 15f * u

            var layout: TextLayoutResult? = null
            if (spec.glyph == Glyph.NONE && spec.label.isNotEmpty()) {
                val n = spec.label.length
                val px = (if (n <= 2) 8.4f else if (n == 3) 6.6f else 5.4f) * u * (if (isDir) 0.92f else 1f)
                val maxW = (if (isDir) 15f else 12.5f) * u
                fun measure(p: Float) = measurer.measure(
                    spec.label,
                    TextStyle(color = ink, fontSize = p.toSp(), fontWeight = FontWeight.Black, letterSpacing = (-0.02f).sp),
                )
                var l = measure(px)
                if (l.size.width > maxW) l = measure(px * maxW / l.size.width)
                layout = l
            }

            onDrawBehind {
                if (isDir) {
                    val back = folderBack(u)
                    val front = folderFront(u)
                    if (vivid) {
                        drawPath(back, lerp(base, Color.Black, 0.22f))
                        drawPath(front, base)
                    } else {
                        drawPath(back, base.copy(alpha = if (dark) 0.26f else 0.20f))
                        drawPath(front, base.copy(alpha = if (dark) 0.20f else 0.16f))
                    }
                } else {
                    val page = filePage(u)
                    if (vivid) {
                        drawPath(page, base)
                        drawPath(fileFold(u), Color.White.copy(alpha = 0.45f))
                    } else {
                        drawPath(page, base.copy(alpha = if (dark) 0.24f else 0.17f))
                        drawPath(fileFold(u), base.copy(alpha = 0.45f))
                    }
                }
                val l = layout
                if (l != null) {
                    drawText(l, topLeft = Offset(cx - l.size.width / 2f, cy - l.size.height / 2f))
                } else if (spec.glyph != Glyph.NONE) {
                    drawGlyph(spec.glyph, cx, cy, u * (if (isDir) 0.86f else 0.92f), ink)
                }
            }
        },
    )
}

/** A little row of sample icons, used as a live preview in Settings. */
@Composable
fun FileIconPreviewStrip(modifier: Modifier = Modifier) {
    val samples = listOf(
        "src" to true, "docs" to true, ".github" to true, "tests" to true, "assets" to true,
        "README.md" to false, "build.gradle.kts" to false, "MainActivity.kt" to false, "page.tsx" to false,
        "package.json" to false, ".gitignore" to false, "LICENSE" to false, "Dockerfile" to false,
        "logo.png" to false, ".env" to false, "main.py" to false, "styles.css" to false, "yarn.lock" to false,
    )
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        samples.forEach { (n, dir) -> FileTypeIcon(n, dir, size = 26.dp) }
    }
}

private fun adjustForTheme(c: Color, dark: Boolean): Color {
    val l = c.luminance()
    return when {
        dark && l < 0.06f -> lerp(c, Color.White, 0.72f)
        dark && l < 0.14f -> lerp(c, Color.White, 0.35f)
        !dark && l > 0.85f -> lerp(c, Color.Black, 0.3f)
        else -> c
    }
}

private fun contrastOn(c: Color): Color = if (c.luminance() > 0.5f) Color(0xFF1B1B1F) else Color.White

private fun tonalInk(c: Color, dark: Boolean): Color = when {
    dark -> lerp(c, Color.White, 0.18f)
    c.luminance() > 0.45f -> lerp(c, Color.Black, 0.42f)
    else -> c
}

private fun filePage(u: Float) = Path().apply {
    moveTo(6.5f * u, 2f * u); lineTo(14f * u, 2f * u); lineTo(19.5f * u, 7.5f * u); lineTo(19.5f * u, 20f * u)
    quadraticTo(19.5f * u, 22f * u, 17.5f * u, 22f * u); lineTo(6.5f * u, 22f * u)
    quadraticTo(4.5f * u, 22f * u, 4.5f * u, 20f * u); lineTo(4.5f * u, 4f * u)
    quadraticTo(4.5f * u, 2f * u, 6.5f * u, 2f * u); close()
}

private fun fileFold(u: Float) = Path().apply {
    moveTo(14f * u, 2f * u); lineTo(14f * u, 6f * u); quadraticTo(14f * u, 7.5f * u, 15.5f * u, 7.5f * u)
    lineTo(19.5f * u, 7.5f * u); close()
}

private fun folderBack(u: Float) = Path().apply {
    moveTo(2f * u, 6f * u); quadraticTo(2f * u, 4f * u, 4f * u, 4f * u); lineTo(9f * u, 4f * u)
    lineTo(11f * u, 6f * u); lineTo(20f * u, 6f * u); quadraticTo(22f * u, 6f * u, 22f * u, 8f * u)
    lineTo(22f * u, 18f * u); quadraticTo(22f * u, 20f * u, 20f * u, 20f * u); lineTo(4f * u, 20f * u)
    quadraticTo(2f * u, 20f * u, 2f * u, 18f * u); close()
}

private fun folderFront(u: Float) = Path().apply {
    moveTo(2f * u, 9.5f * u); lineTo(22f * u, 9.5f * u); lineTo(22f * u, 18f * u)
    quadraticTo(22f * u, 20f * u, 20f * u, 20f * u); lineTo(4f * u, 20f * u)
    quadraticTo(2f * u, 20f * u, 2f * u, 18f * u); close()
}

/** Glyphs live in a ±5 unit box around (cx, cy); [s] is the size of one unit in px. */
private fun DrawScope.drawGlyph(glyph: Glyph, cx: Float, cy: Float, s: Float, c: Color) {
    fun p(x: Float, y: Float) = Offset(cx + x * s, cy + y * s)
    val line = Stroke(width = 1.7f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun seg(x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 1.7f) =
        drawLine(c, p(x1, y1), p(x2, y2), strokeWidth = w * s, cap = StrokeCap.Round)
    fun path(block: Path.() -> Unit) = Path().apply(block)
    fun Path.m(x: Float, y: Float) = moveTo(cx + x * s, cy + y * s)
    fun Path.l(x: Float, y: Float) = lineTo(cx + x * s, cy + y * s)
    fun Path.q(x1: Float, y1: Float, x2: Float, y2: Float) = quadraticTo(cx + x1 * s, cy + y1 * s, cx + x2 * s, cy + y2 * s)
    fun Path.cu(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) =
        cubicTo(cx + x1 * s, cy + y1 * s, cx + x2 * s, cy + y2 * s, cx + x3 * s, cy + y3 * s)

    when (glyph) {
        Glyph.NONE -> Unit
        Glyph.LOCK -> {
            drawArc(c, 180f, 180f, false, p(-2.4f, -4.6f), Size(4.8f * s, 6f * s), style = line)
            seg(-2.4f, -1.6f, -2.4f, -0.8f); seg(2.4f, -1.6f, 2.4f, -0.8f)
            drawRoundRect(c, p(-3.8f, -1f), Size(7.6f * s, 5.6f * s), CornerRadius(1.2f * s))
        }
        Glyph.GEAR -> {
            for (i in 0 until 8) rotate(45f * i, p(0f, 0f)) {
                drawRoundRect(c, p(-1f, -4.9f), Size(2f * s, 2.4f * s), CornerRadius(0.4f * s))
            }
            drawCircle(c, 2.9f * s, p(0f, 0f), style = Stroke(2.1f * s))
        }
        Glyph.GIT -> {
            seg(-2.4f, -3.6f, -2.4f, 3.6f)
            drawPath(path { m(-2.4f, 2f); q(-2.4f, -0.4f, 2.6f, -1.4f) }, c, style = line)
            drawCircle(c, 1.45f * s, p(-2.4f, -3.6f)); drawCircle(c, 1.45f * s, p(-2.4f, 3.7f))
            drawCircle(c, 1.45f * s, p(2.8f, -1.6f))
        }
        Glyph.IMAGE -> {
            drawCircle(c, 1.3f * s, p(2.2f, -2.6f))
            drawPath(path { m(-4.5f, 3.8f); l(-1.2f, -1.2f); l(1.2f, 1.8f); l(2.4f, 0.6f); l(4.5f, 3.8f); close() }, c)
        }
        Glyph.ARCHIVE -> {
            for (i in 0 until 4) {
                val y = -5f + i * 1.5f
                drawRect(c, p(if (i % 2 == 0) -1.5f else 0f, y), Size(1.5f * s, 1.2f * s))
            }
            drawRoundRect(c, p(-1.9f, 1.1f), Size(3.8f * s, 3.6f * s), CornerRadius(0.8f * s), style = Stroke(1.4f * s))
        }
        Glyph.KEY -> {
            drawCircle(c, 2.1f * s, p(-2.6f, 0f), style = Stroke(1.7f * s))
            seg(-0.5f, 0f, 4.6f, 0f); seg(3f, 0f, 3f, 2.2f); seg(4.6f, 0f, 4.6f, 1.8f)
        }
        Glyph.SHIELD -> drawPath(
            path { m(0f, -5f); l(4.2f, -3.4f); l(4.2f, 0f); q(4.2f, 3.6f, 0f, 5.2f); q(-4.2f, 3.6f, -4.2f, 0f); l(-4.2f, -3.4f); close() }, c,
        )
        Glyph.HEART -> drawPath(
            path { m(0f, 4.4f); cu(-6f, 0.6f, -4.4f, -5.6f, 0f, -2.4f); cu(4.4f, -5.6f, 6f, 0.6f, 0f, 4.4f); close() }, c,
        )
        Glyph.BOOK -> {
            drawPath(path { m(-0.5f, -2.8f); q(-2.6f, -4.2f, -4.8f, -3.6f); l(-4.8f, 3.6f); q(-2.6f, 3.1f, -0.5f, 4.2f); close() }, c)
            drawPath(path { m(0.5f, -2.8f); q(2.6f, -4.2f, 4.8f, -3.6f); l(4.8f, 3.6f); q(2.6f, 3.1f, 0.5f, 4.2f); close() }, c)
        }
        Glyph.CHECK -> drawPath(path { m(-3.8f, 0.2f); l(-1.1f, 2.9f); l(4f, -2.8f) }, c, style = Stroke(2.2f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        Glyph.TERMINAL -> {
            drawPath(path { m(-4f, -3f); l(-0.8f, 0f); l(-4f, 3f) }, c, style = line)
            seg(0.6f, 3.2f, 4.4f, 3.2f)
        }
        Glyph.DATABASE -> {
            drawOval(c, p(-3.8f, -5f), Size(7.6f * s, 3f * s))
            seg(-3.8f, -3.5f, -3.8f, 3.4f, 1.5f); seg(3.8f, -3.5f, 3.8f, 3.4f, 1.5f)
            drawArc(c, 0f, 180f, false, p(-3.8f, -1.6f), Size(7.6f * s, 3f * s), style = Stroke(1.5f * s))
            drawArc(c, 0f, 180f, false, p(-3.8f, 1.9f), Size(7.6f * s, 3f * s), style = Stroke(1.5f * s))
        }
        Glyph.PLAY -> drawPath(path { m(-2.6f, -4f); l(4f, 0f); l(-2.6f, 4f); close() }, c)
        Glyph.MUSIC -> {
            drawCircle(c, 1.9f * s, p(-1.6f, 3f))
            seg(0.2f, 3f, 0.2f, -4.4f, 1.6f); seg(0.2f, -4.4f, 3.6f, -2.8f, 1.8f)
        }
        Glyph.LAW -> {
            seg(0f, -4.6f, 0f, 3.6f); seg(-2.6f, 4f, 2.6f, 4f); seg(-4.2f, -3f, 4.2f, -3f, 1.4f)
            drawArc(c, 0f, 180f, true, p(-5f, -0.6f), Size(3.6f * s, 3f * s))
            drawArc(c, 0f, 180f, true, p(1.4f, -0.6f), Size(3.6f * s, 3f * s))
            seg(-3.2f, -3f, -3.2f, 0.8f, 0.8f); seg(3.2f, -3f, 3.2f, 0.8f, 0.8f)
        }
        Glyph.SPARK -> drawPath(
            path { m(0f, -5f); q(0.4f, -0.4f, 5f, 0f); q(0.4f, 0.4f, 0f, 5f); q(-0.4f, 0.4f, -5f, 0f); q(-0.4f, -0.4f, 0f, -5f); close() }, c,
        )
        Glyph.PEOPLE -> {
            drawCircle(c, 2f * s, p(0f, -2.4f))
            drawArc(c, 180f, 180f, true, p(-4f, 0.8f), Size(8f * s, 7f * s))
        }
        Glyph.CLOCK -> {
            drawCircle(c, 4.2f * s, p(0f, 0f), style = Stroke(1.6f * s))
            seg(0f, 0f, 0f, -2.6f, 1.5f); seg(0f, 0f, 2f, 1.2f, 1.5f)
        }
        Glyph.CONTAINERS -> {
            for ((x, y) in listOf(-3.6f to -0.6f, -1.2f to -0.6f, 1.2f to -0.6f, -1.2f to -3f, 1.2f to -3f)) {
                drawRect(c, p(x, y), Size(2f * s, 2f * s))
            }
            drawPath(path { m(-4.8f, 1.8f); l(4.8f, 1.8f); q(3.6f, 5f, 0f, 5f); q(-3.6f, 5f, -4.8f, 1.8f); close() }, c)
        }
        Glyph.GLOBE -> {
            drawCircle(c, 4.2f * s, p(0f, 0f), style = Stroke(1.4f * s))
            drawOval(c, p(-1.8f, -4.2f), Size(3.6f * s, 8.4f * s), style = Stroke(1.2f * s))
            seg(-4.2f, 0f, 4.2f, 0f, 1.2f)
        }
        Glyph.TRIANGLE -> drawPath(path { m(0f, -4f); l(4.6f, 3.8f); l(-4.6f, 3.8f); close() }, c)
        Glyph.UP -> {
            seg(0f, 4f, 0f, -3.6f, 1.9f)
            drawPath(path { m(-3.4f, -0.4f); l(0f, -3.8f); l(3.4f, -0.4f) }, c, style = Stroke(1.9f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
