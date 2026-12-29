package com.kanime.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.kanime.app.R
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.view.View
import android.webkit.*
import android.widget.FrameLayout
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.webkit.Profile
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.kanime.app.data.anilist.AniListAccount
import com.kanime.app.data.anilist.AniListLogin
import com.kanime.app.data.anilist.LoginAttempt
import com.kanime.app.ui.components.KanimeTextButton
import kotlinx.coroutines.Job

@Composable
internal fun AniListWebLogin(attempt: LoginAttempt, onDismiss: () -> Unit, onUseToken: () -> Unit) {
    val context = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var retry by remember { mutableIntStateOf(0) }
    var verification by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(attempt) {
        onDispose { AniListLogin.cancel(context) }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(
        usePlatformDefaultWidth = false, dismissOnClickOutside = false, securePolicy = SecureFlagPolicy.SecureOn
    )) {
        Surface(Modifier.systemBarsPadding().imePadding().widthIn(max = 760.dp).fillMaxSize()) {
            val pending = verification
            if (pending != null) {
                // Release the WebView immediately. Only the account writer handles the credential.
                LaunchedEffect(pending) {
                    pending.join()
                    onDismiss()
                }
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.ui_verifying_your_anilist_account), style = MaterialTheme.typography.titleMedium)
                }
                return@Surface
            }
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close sign-in") }
                    Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.ui_anilist_co), Modifier.weight(1f).padding(start = 6.dp),
                        style = MaterialTheme.typography.titleMedium)
                    KanimeTextButton(onClick = onUseToken) { Text(stringResource(R.string.ui_use_token)) }
                }
                if (loading && error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                val message = error
                if (message != null) {
                    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
                        Text(message, style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = { retry++; loading = true; error = null }) { Text(stringResource(R.string.ui_try_again)) }
                    }
                } else key(retry) {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        factory = { ctx ->
                            LoginWebContainer(ctx).apply {
                                open(attempt, onLoading = { loading = it }, onError = { error = it },
                                    onAuthorized = { verification = AniListAccount.connect(it) })
                            }
                        },
                        onReset = null,
                        onRelease = { it.release() },
                        update = {}
                    )
                }
            }
        }
    }
}

// The wrapper can show the token fallback even if Android System WebView cannot be created.
private class LoginWebContainer(context: Context) : FrameLayout(context) {
    private var browser: WebView? = null
    private var profile: Profile? = null
    private var finished = false

    @SuppressLint("SetJavaScriptEnabled")
    fun open(attempt: LoginAttempt, onLoading: (Boolean) -> Unit, onError: (String) -> Unit,
             onAuthorized: (String) -> Unit) {
        fun fail(message: String) {
            if (finished) return
            finished = true
            AniListLogin.cancel(context)
            onError(message)
        }
        fun intercept(uri: Uri): Boolean {
            if (finished) return true
            when (attempt.route(uri)) {
                LoginAttempt.Route.ANILIST -> return false
                LoginAttempt.Route.BLOCK -> fail("This link is outside AniList. Try signing in again or use a token.")
                LoginAttempt.Route.CALLBACK -> when (attempt.consume(uri, onAuthorized)) {
                    LoginAttempt.Outcome.CONNECTING -> finished = true
                    LoginAttempt.Outcome.EXPIRED -> fail("Sign-in expired. Please try again.")
                    LoginAttempt.Outcome.DENIED -> fail("AniList authorization was cancelled or incomplete.")
                    LoginAttempt.Outcome.IGNORED -> fail("KAnime couldn't verify this sign-in. Please try again.")
                }
            }
            return true
        }

        try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                fail("Update Android System WebView for private sign-in, or use an AniList token.")
                return
            }
            val web = WebView(context)
            browser = web
            WebViewCompat.setProfile(web, "kanime-anilist-login")
            val session = WebViewCompat.getProfile(web)
            profile = session
            web.isSaveEnabled = false
            web.isSaveFromParentEnabled = false
            if (Build.VERSION.SDK_INT >= 26) {
                web.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            }
            web.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = WebSettings.LOAD_NO_CACHE
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                setGeolocationEnabled(false)
            }
            web.webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage) = true
            }
            web.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    if (request.isForMainFrame) intercept(request.url) else request.url.scheme != "https"

                // POST navigations can bypass shouldOverrideUrlLoading. Don't forward those off-site.
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    if (request.isForMainFrame && attempt.route(request.url) != LoginAttempt.Route.ANILIST) {
                        return WebResourceResponse("text/plain", "UTF-8", null)
                    }
                    return null
                }

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    if (intercept(Uri.parse(url))) view.stopLoading() else onLoading(true)
                }

                // Fragment-only redirects may update history without starting a new page load.
                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                    if (finished) return
                    val uri = Uri.parse(url)
                    if (attempt.route(uri) == LoginAttempt.Route.CALLBACK) intercept(uri)
                }

                override fun onPageFinished(view: WebView, url: String) {
                    if (finished || intercept(Uri.parse(url))) return
                    val current = view.url?.let(Uri::parse)
                    if (current != null && attempt.route(current) == LoginAttempt.Route.CALLBACK) intercept(current)
                    else onLoading(false)
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame && !intercept(request.url)) {
                        fail("Couldn't load AniList. Check your connection or use a token.")
                    }
                }

                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                    handler.cancel()
                    fail("KAnime couldn't verify the secure connection to AniList.")
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    fail("The sign-in page stopped responding. Please try again.")
                    return true
                }
            }
            addView(web, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            clearSession(session) {
                if (!finished) {
                    runCatching { web.loadUrl(attempt.begin().toString()) }
                        .onFailure { fail("Couldn't start AniList sign-in. Try again or use a token.") }
                }
            }
        } catch (_: Exception) {
            fail("Couldn't open Android System WebView. Update it or use an AniList token.")
        }
    }

    fun release() {
        finished = true
        browser?.let {
            removeView(it)
            it.destroy()
        }
        browser = null
        profile?.let { runCatching { clearSession(it) {} } }
        profile = null
    }
}

// Only touch the dedicated AniList profile. Also clear before loading in case the app was killed.
private fun clearSession(profile: Profile, ready: () -> Unit) {
    val storage = profile.webStorage
    if (WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
        WebStorageCompat.deleteBrowsingData(storage) { ready() }
    } else {
        storage.deleteAllData()
        profile.cookieManager.removeAllCookies { ready() }
    }
}
