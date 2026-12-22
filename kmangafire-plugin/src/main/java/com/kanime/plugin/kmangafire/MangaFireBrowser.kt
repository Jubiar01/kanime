package com.kanime.plugin.kmangafire

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Binder calls are synchronous. Only the provider's worker thread waits for the rendered page. */
internal class MangaFireBrowser(private val context: Context) : MangaFireSite {
    private val main = Handler(Looper.getMainLooper())
    private val script by lazy { context.assets.open("mangafire.js").bufferedReader().use { it.readText() } }

    // Main-thread only. Keep a title open while KAnime asks for successive chapter windows.
    private var browser: WebView? = null
    private var path: String? = null
    private var active: CompletableFuture<String>? = null
    private val close = Runnable {
        browser?.destroy()
        browser = null
        path = null
    }

    @Synchronized
    override fun read(request: Request): JSONObject {
        check(Looper.myLooper() != Looper.getMainLooper())
        val result = CompletableFuture<String>()
        val expression = "($script)('${request.operation}',${request.offset},${request.descending})"
        main.post {
            main.removeCallbacks(close)
            active = result
            try {
                if (request.refresh || path != request.path) close.run()
                val view = browser ?: createBrowser().also {
                    browser = it
                    path = request.path
                    it.loadUrl(SITE + request.path)
                }
                poll(view, expression, result)
            } catch (_: Exception) {
                result.complete("""{"error":"Update Android System WebView and retry."}""")
            }
        }
        var reuse = false
        try {
            val raw = result.get(25, TimeUnit.SECONDS)
            if (raw.length > 240_000) throw MangaFireFailure("MangaFire response is too large.")
            val data = JSONObject(raw)
            if (data.has("error")) throw MangaFireFailure(data.getString("error"))
            reuse = request.operation == "details" ||
                (request.operation == "chapters" && request.offset + data.getInt("limit") < data.getInt("total"))
            return data
        } catch (_: TimeoutException) {
            throw MangaFireFailure("MangaFire timed out. Check your connection and Android System WebView.")
        } finally {
            result.cancel(false)
            main.post {
                active = null
                if (reuse) main.postDelayed(close, 30_000) else close.run()
            }
        }
    }

    private fun poll(view: WebView, expression: String, result: CompletableFuture<String>) {
        if (result.isDone || view !== browser) return
        view.evaluateJavascript(expression) { value ->
            if (value == null || value == "null") {
                main.postDelayed({ poll(view, expression, result) }, 150)
            } else {
                result.complete(value)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createBrowser() = WebView(context).apply {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            // The native reader downloads the images. Leave src attributes in the DOM.
            loadsImagesAutomatically = false
        }
        webViewClient = object : WebViewClient() {
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (view === browser && request.isForMainFrame) {
                    active?.complete("""{"error":"Could not load MangaFire. Check your connection and retry."}""")
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                !request.url.toString().startsWith("$SITE/")

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                if (view === browser) {
                    active?.complete("""{"error":"MangaFire WebView stopped. Please retry."}""")
                    close.run()
                }
                return true
            }
        }
        layout(0, 0, 1080, 1920)
    }
}
