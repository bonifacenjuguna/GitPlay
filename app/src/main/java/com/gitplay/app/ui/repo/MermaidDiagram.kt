package com.gitplay.app.ui.repo

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream

/** The only script the diagram page may load. Pinned, so a README can never pull in anything else. */
private const val MERMAID_URL = "https://cdn.jsdelivr.net/npm/mermaid@11.4.1/dist/mermaid.min.js"

private fun Color.hex() = "#%06X".format(toArgb() and 0xFFFFFF)
private fun String.escapeHtml() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

/**
 * Draws one Mermaid diagram.
 *
 * GitHub's own page draws these with scripts, and the README view has scripts switched off, so
 * the diagram stayed on "Loading". This view is separate: it holds only the diagram text (never the
 * README), runs Mermaid in strict mode, and blocks every request except the pinned Mermaid script.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MermaidDiagram(source: String) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    var heightPx by remember(source) { mutableIntStateOf(220) }

    val page = remember(source, dark, colors) {
        """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><style>
        body{margin:0;padding:8px 0;background:transparent;color:${colors.onSurface.hex()};font:14px sans-serif}
        #out{overflow-x:auto}#out svg{max-width:none!important;height:auto}
        #err{display:none;font-size:13px;opacity:.8}pre{overflow-x:auto;background:rgba(127,127,127,.12);border-radius:12px;padding:12px;font-size:12px}
        </style></head><body>
        <div id="out"></div><div id="err"></div>
        <pre id="src" style="display:none">${source.escapeHtml()}</pre>
        <script>
        function report(){ if (window.Host) Host.height(Math.ceil(document.documentElement.scrollHeight)); }
        function fail(msg){
          var e=document.getElementById('err'); e.style.display='block';
          e.innerHTML='<b></b><pre></pre>'; e.firstChild.textContent=msg;
          e.lastChild.textContent=document.getElementById('src').textContent; report();
        }
        </script>
        <script src="$MERMAID_URL" onerror="fail('Diagram could not load. Check your connection.')"></script>
        <script>
        (function(){
          if(!window.mermaid){ return; }
          var src=document.getElementById('src').textContent;
          mermaid.initialize({startOnLoad:false,securityLevel:'strict',theme:'${if (dark) "dark" else "neutral"}'});
          mermaid.render('gitplay-diagram',src).then(function(r){
            var out=document.getElementById('out'); out.innerHTML=r.svg;
            var s=out.querySelector('svg'), vb=s.viewBox&&s.viewBox.baseVal;
            if(vb&&vb.width){ s.style.width=Math.max(window.innerWidth,Math.min(vb.width,900))+'px'; }
            report();
          }).catch(function(){ fail('This diagram has a syntax error.'); });
        })();
        </script></body></html>"""
    }

    AndroidView(
        modifier = Modifier.fillMaxWidth().height(heightPx.dp),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                isVerticalScrollBarEnabled = false
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.domStorageEnabled = false
                addJavascriptInterface(object {
                    // The page reports its height in CSS pixels, which are dp on Android.
                    @JavascriptInterface
                    fun height(px: Int) {
                        Handler(Looper.getMainLooper()).post { heightPx = px.coerceIn(80, 4000) + 8 }
                    }
                }, "Host")
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                        if (request.url.toString() == MERMAID_URL) null
                        else WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
            }
        },
        update = { web ->
            if (web.tag != page) {
                web.tag = page
                web.loadDataWithBaseURL("https://gitplay.invalid/", page, "text/html", "utf-8", null)
            }
        },
        onRelease = { it.destroy() },
    )
}
