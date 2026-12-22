package com.kanime.app.data.anilist

import android.content.Context
import android.net.Uri
import com.kanime.app.BuildConfig
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val bundledClient get() = BuildConfig.ANILIST_CLIENT_ID.isNotEmpty()
// Token sign-in is available in every build. Keep account protections active even before login.
internal const val accountsEnabled = true

/** One outstanding authorization per installation, including after process recreation. */
internal class LoginAttempt(private val file: File, private val client: String, private val host: String) {
    val redirect = if (host.isBlank()) "kanime://anilist" else "https://$host/oauth/anilist"

    fun begin(): Uri {
        require(AniListLogin.validId(client))
        val nonce = UUID.randomUUID().toString()
        file.writeText("$client|$redirect|$nonce")
        return Uri.parse("https://anilist.co/api/v2/oauth/authorize").buildUpon()
            .appendQueryParameter("client_id", client)
            .appendQueryParameter("response_type", "token")
            .appendQueryParameter("state", nonce).build()
    }

    enum class Route { ANILIST, CALLBACK, BLOCK }

    private fun fragmentParams(uri: Uri) =
        Uri.parse("https://localhost/?" + uri.encodedFragment.orEmpty())

    fun route(uri: Uri): Route {
        if (!uri.isHierarchical || uri.toString().length > 24_000) return Route.BLOCK
        val destination = uri.buildUpon().clearQuery().fragment(null).build().toString()
        if (destination == redirect || (host.isEmpty() && destination == "$redirect/")) return Route.CALLBACK
        // AniList's Auth Pin client also receives an implicit-grant response in the URL fragment.
        // A plain PIN page (or a response without state) remains available for manual sign-in.
        if (destination == "https://anilist.co/api/v2/oauth/pin" ||
            destination == "https://anilist.co/api/v2/oauth/pin/") {
            val fragment = fragmentParams(uri)
            val hasState = fragment.getQueryParameter("state") != null || uri.getQueryParameter("state") != null
            if (uri.getQueryParameter("access_token") != null || uri.getQueryParameter("error") != null ||
                fragment.getQueryParameter("error") != null ||
                (hasState && fragment.getQueryParameter("access_token") != null)) return Route.CALLBACK
        }
        // Match the entire authority to exclude user info, nonstandard ports and lookalike hosts.
        return if (uri.scheme == "https" && uri.encodedAuthority == "anilist.co") Route.ANILIST else Route.BLOCK
    }

    enum class Outcome { IGNORED, EXPIRED, DENIED, CONNECTING }

    fun consume(uri: Uri, connect: (String) -> Unit): Outcome {
        if (route(uri) != Route.CALLBACK) return Outcome.IGNORED
        val expected = runCatching { file.readText() }.getOrNull() ?: return Outcome.IGNORED
        if (System.currentTimeMillis() - file.lastModified() !in 0..600_000L) {
            file.delete()
            return Outcome.EXPIRED
        }
        // AniList returns the bearer token in the fragment. Never accept a token in the query.
        val fragment = fragmentParams(uri)
        val states = fragment.getQueryParameters("state") + uri.getQueryParameters("state")
        val state = states.singleOrNull() ?: return Outcome.IGNORED
        if (state.isBlank() || expected != "$client|$redirect|$state" || !file.delete()) return Outcome.IGNORED
        val token = fragment.getQueryParameters("access_token").singleOrNull()
        if (uri.getQueryParameter("error") != null || fragment.getQueryParameter("error") != null ||
            uri.getQueryParameter("access_token") != null || token.isNullOrBlank() ||
            token.length > 16_384 || token.any { it.code !in 33..126 }) return Outcome.DENIED
        connect(token)
        return Outcome.CONNECTING
    }
}

internal object AniListLogin {
    private val bearerToken = Regex("[A-Za-z0-9._~+/-]+=*")

    // Only for explicit paste. WebView callbacks must always go through LoginAttempt.consume.
    fun tokenFromInput(input: String): String? {
        val text = input.trim()
        val token = if (text.startsWith("Bearer ", ignoreCase = true)) text.drop(7).trimStart() else text
        return token.takeIf { it.length in 20..16_384 && bearerToken.matches(it) }
    }

    fun validId(id: String) = id.matches(Regex("[1-9][0-9]{0,9}"))
    fun runtimeClient(context: Context) = File(context.noBackupFilesDir, "anilist-client")
    private fun pending(context: Context) = File(context.noBackupFilesDir, "anilist-login")
    private fun attempt(context: Context) = LoginAttempt(pending(context), BuildConfig.ANILIST_CLIENT_ID, BuildConfig.ANILIST_HOST)
    fun cancel(context: Context) { pending(context).delete() }

    fun abandon(context: Context) {
        cancel(context)
        if (!bundledClient && AniListAccount.state.value.viewer == 0) runtimeClient(context).delete()
        if (!AniListAccount.state.value.error.contains("unlock")) AniListAccount.loginMessage("")
    }

    suspend fun prepare(context: Context): Boolean {
        val id = BuildConfig.ANILIST_CLIENT_ID
        // Preserve the extension process check before requesting any account credentials.
        val reserved = try {
            withContext(Dispatchers.IO) {
                runCatching {
                    val uri = Uri.parse("content://${context.packageName}.extensions")
                    context.contentResolver.call(uri, "reserveAniList", id, null)?.getBoolean("ready") == true
                }.getOrDefault(false)
            }
        } catch (e: CancellationException) {
            abandon(context)
            throw e
        }
        if (!reserved) {
            AniListAccount.loginMessage("Could not secure the extension process. Restart KAnime before signing in.")
            return false
        }
        // Choosing another method supersedes any earlier web attempt.
        cancel(context)
        AniListAccount.loginMessage("")
        return true
    }

    suspend fun start(context: Context): LoginAttempt? {
        if (!bundledClient || !prepare(context)) return null
        return attempt(context)
    }
}
