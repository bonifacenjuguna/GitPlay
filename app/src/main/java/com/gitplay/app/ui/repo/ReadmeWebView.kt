package com.gitplay.app.ui.repo

import android.content.Context
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.viewinterop.AndroidView
import com.gitplay.app.GitPlayApp
import com.gitplay.app.ui.components.copyText
import okhttp3.Request

private val preRegex = Regex("""<pre\b[^>]*>(.*?)</pre>""", RegexOption.DOT_MATCHES_ALL)

private fun Color.css() = "#%06X".format(toArgb() and 0xFFFFFF)

private val mermaidBlock = Regex(
    """(<section\b[^>]*data-type="mermaid"[^>]*>.*?</section>)|(<pre\b[^>]*lang="mermaid"[^>]*>.*?</pre>)""",
    RegexOption.DOT_MATCHES_ALL,
)
private val mermaidPre = Regex("""<pre\b[^>]*lang="mermaid"[^>]*>(.*?)</pre>""", RegexOption.DOT_MATCHES_ALL)

private sealed interface ReadmePart {
    data class Html(val html: String) : ReadmePart
    data class Diagram(val source: String) : ReadmePart
}

private fun String.htmlToText() = replace(Regex("<[^>]+>"), "")
    .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&").trim()

/** GitHub marks Mermaid blocks for its own scripts to draw; split them out so the app can draw them. */
private fun splitMermaid(html: String): List<ReadmePart> {
    val parts = mutableListOf<ReadmePart>()
    var last = 0
    for (m in mermaidBlock.findAll(html)) {
        val source = mermaidPre.find(m.value)?.groupValues?.get(1)?.htmlToText()?.takeIf { it.isNotBlank() } ?: continue
        if (m.range.first > last) parts += ReadmePart.Html(html.substring(last, m.range.first))
        parts += ReadmePart.Diagram(source)
        last = m.range.last + 1
    }
    if (last < html.length) parts += ReadmePart.Html(html.substring(last))
    return parts
}

/** Shows the README: GitHub's HTML in a script-free page, with any Mermaid diagrams drawn in their own sandboxed view. */
@Composable
fun ReadmeWebView(html: String, owner: String, repo: String, ref: String) {
    val parts = remember(html) { splitMermaid(html) }
    if (parts.none { it is ReadmePart.Diagram }) {
        ReadmeHtml(html, owner, repo, ref)
        return
    }
    Column(Modifier.fillMaxWidth()) {
        parts.forEach { part ->
            when (part) {
                is ReadmePart.Html -> if (part.html.isNotBlank()) ReadmeHtml(part.html, owner, repo, ref)
                is ReadmePart.Diagram -> MermaidDiagram(part.source)
            }
        }
    }
}

@Composable
private fun ReadmeHtml(html: String, owner: String, repo: String, ref: String) {
    val context = LocalContext.current
    val openUri = rememberUpdatedState(LocalUriHandler.current)
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val blob = "https://github.com/$owner/$repo/blob/$ref/"
    val raw = "https://raw.githubusercontent.com/$owner/$repo/$ref/"

    val codes = remember(html) {
        preRegex.findAll(html).map { m ->
            m.groupValues[1].replace(Regex("<[^>]+>"), "")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&amp;", "&").trimEnd()
        }.toList()
    }
    val currentCodes = rememberUpdatedState(codes)

    val page = remember(html, colors, blob) {
        var index = 0
        // Images must point at raw files, and in-page anchors open the same section on GitHub.
        val body = html
            // Scripts are off, so each Copy button is a link the app handles itself.
            .replace(preRegex) { m -> """<div class="cb"><a class="copy" href="gitplay-copy:${index++}">Copy</a>${m.value}</div>""" }
            .replace(Regex("""(<(?:img|source)\b[^>]*?\b(?:src|srcset)=")([^"]+)(")""")) { m ->
                val url = m.groupValues[2]
                val fixed = when {
                    url.startsWith("https://github.com/$owner/$repo/") ->
                        url.replace(Regex("""github\.com/([^/]+/[^/]+)/(?:blob|raw)/"""), "raw.githubusercontent.com/$1/")
                    url.startsWith("http") || url.startsWith("data:") || url.startsWith("//") -> url
                    url.startsWith("/$owner/$repo/") ->
                        "https://raw.githubusercontent.com/$owner/$repo/" +
                            url.removePrefix("/$owner/$repo/").removePrefix("blob/").removePrefix("raw/")
                    else -> raw + url.removePrefix("./").removePrefix("/")
                }
                m.groupValues[1] + fixed + m.groupValues[3]
            }
            .replace("href=\"#", "href=\"${blob}README.md#")
        val line = if (dark) "#3d444d" else "#d1d9e0"
        val soft = if (dark) "rgba(255,255,255,.07)" else "rgba(0,0,0,.05)"
        """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><style>
        body{margin:0;padding:12px 16px;background:transparent;color:${colors.onSurface.css()};font:15px/1.6 sans-serif;overflow-wrap:break-word}
        a{color:${colors.primary.css()};text-decoration:none}
        h1,h2,h3,h4{line-height:1.25;margin:24px 0 12px}h1,h2{padding-bottom:.3em;border-bottom:1px solid $line}
        h1{font-size:1.7em}h2{font-size:1.4em}
        img{max-width:100%;height:auto}
        code{background:$soft;border-radius:6px;padding:.15em .35em;font-size:85%}
        pre{background:$soft;border-radius:12px;padding:14px;overflow-x:auto;line-height:1.45}pre code{background:none;padding:0}
        table{display:block;overflow-x:auto;border-collapse:collapse}td,th{border:1px solid $line;padding:6px 12px}
        blockquote{margin:0 0 16px;padding:0 1em;opacity:.75;border-left:4px solid $line}
        hr{border:0;border-top:2px solid $line;margin:24px 0}ul,ol{padding-left:1.6em}
        summary{font-weight:600}.anchor,.zeroclipboard-container,svg.octicon-link{display:none}
        .markdown-alert{border-left:4px solid var(--a);background:color-mix(in srgb,var(--a) 9%,transparent);border-radius:0 12px 12px 0;padding:2px 14px;margin-bottom:16px}
        .markdown-alert-title{font-weight:700;color:var(--a)}.markdown-alert svg{display:none}
        .markdown-alert{--a:#0969da}.markdown-alert-tip{--a:#1a7f37}.markdown-alert-important{--a:#8250df}.markdown-alert-warning{--a:#9a6700}.markdown-alert-caution{--a:#cf222e}
        .cb{position:relative;margin:0 0 16px}.cb pre{margin:0;padding-top:40px}
        .copy{position:absolute;top:8px;right:8px;font-size:12px;font-weight:600;padding:3px 12px;border:1px solid $line;border-radius:20px}
        .pl-c{opacity:.6}.pl-k{color:#cf222e}.pl-s,.pl-pds{color:${if (dark) "#a5d6ff" else "#0a3069"}}.pl-c1{color:${if (dark) "#79c0ff" else "#0550ae"}}.pl-en{color:#8250df}
        .task-list-item{list-style:none}
        </style></head><body>$body</body></html>"""
    }

    AndroidView(
        modifier = Modifier.fillMaxWidth(),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                isVerticalScrollBarEnabled = false
                // README content is untrusted: no scripts, no file access.
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (request.url.scheme == "gitplay-copy") {
                            currentCodes.value.getOrNull(request.url.schemeSpecificPart.toIntOrNull() ?: -1)?.let {
                                copyText(context, "Code", it)
                                android.widget.Toast.makeText(context, "Copied", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            runCatching { openUri.value.openUri(request.url.toString()) }
                        }
                        return true
                    }

                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                        privateImage(context, request, "/$owner/$repo/")
                }
            }
        },
        update = { web ->
            if (web.tag != page) {
                web.tag = page
                web.loadDataWithBaseURL(blob, page, "text/html", "utf-8", null)
            }
        },
        onRelease = { it.destroy() },
    )
}

/** Private repository images need the token. It is only ever sent for this repository's own raw files. */
private fun privateImage(context: Context, request: WebResourceRequest, prefix: String): WebResourceResponse? {
    val url = request.url
    if (url.scheme != "https" || url.host != "raw.githubusercontent.com") return null
    if (url.path?.startsWith(prefix, ignoreCase = true) != true) return null
    return runCatching {
        val client = (context.applicationContext as GitPlayApp).container.apiClient
        client.newCall(Request.Builder().url(url.toString()).build()).execute().use { response ->
            if (!response.isSuccessful) return null
            val mime = when (url.path.orEmpty().substringAfterLast('.').lowercase()) {
                "svg" -> "image/svg+xml"
                "jpg", "jpeg" -> "image/jpeg"
                "gif" -> "image/gif"
                "webp" -> "image/webp"
                else -> "image/png"
            }
            WebResourceResponse(mime, null, checkNotNull(response.body).bytes().inputStream())
        }
    }.getOrNull()
}
