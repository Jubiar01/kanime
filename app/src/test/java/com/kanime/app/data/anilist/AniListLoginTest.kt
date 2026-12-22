package com.kanime.app.data.anilist

import android.net.Uri
import com.kanime.app.data.anilist.LoginAttempt.Route
import com.kanime.app.BuildConfig
import com.kanime.app.data.anilist.LoginAttempt.Outcome
import com.kanime.app.data.extension.ExtensionSessions
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AniListLoginTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun manualEntryAcceptsCopiedTokenOrBearerValue() {
        val token = "example-header.example_payload.signature=="
        assertEquals(token, AniListLogin.tokenFromInput("  $token\n"))
        assertEquals(token, AniListLogin.tokenFromInput("Bearer $token"))
    }

    @Test fun manualEntryRejectsUrlsMultipleValuesAndInvalidInput() {
        val token = "a".repeat(40)
        listOf("", "12345", "Bearer ", "$token\n$token", "$token $token", "a".repeat(16_385),
            "https://anilist.co/api/v2/oauth/pin#access_token=$token",
            "kanime://anilist#access_token=$token", "access_token=$token"
        ).forEach { assertNull(AniListLogin.tokenFromInput(it)) }
    }

    @Test fun missingClientCannotStartOAuthButStillAllowsManualToken() {
        val file = temp.newFile()
        assertThrows(IllegalArgumentException::class.java) { LoginAttempt(file, "", "").begin() }
        assertEquals(0L, file.length())
        val token = "example-header.example_payload.signature"
        assertEquals(token, AniListLogin.tokenFromInput(token))
    }

    @Test fun tokenEntryReservesExtensionProcessWithOrWithoutAnAppId() {
        val app = RuntimeEnvironment.getApplication()
        val id = BuildConfig.ANILIST_CLIENT_ID
        val marker = AniListLogin.runtimeClient(app)
        try {
            assertFalse(ExtensionSessions.reserveAniList(app, "unconfigured"))
            assertTrue(ExtensionSessions.reserveAniList(app, id))
            assertEquals(id.ifEmpty { "token" }, marker.readText())
        } finally {
            marker.delete()
        }
    }

    @Test fun webViewAllowsOnlyAniListAndInterceptsTheConfiguredCallback() {
        val attempt = LoginAttempt(temp.newFile(), "12345", "")
        assertEquals(Route.ANILIST, attempt.route(attempt.begin()))
        assertEquals(Route.ANILIST, attempt.route(Uri.parse("https://anilist.co/login")))
        assertEquals(Route.ANILIST, attempt.route(Uri.parse("https://anilist.co/api/v2/oauth/pin")))
        assertEquals(Route.CALLBACK, attempt.route(Uri.parse("kanime://anilist/#state=example")))
        listOf(
            "http://anilist.co/login", "https://anilist.co.example.org/",
            "https://anilist.co@other.example/", "https://other.example@anilist.co/",
            "https://anilist.co:9999/", "https://other.example/?next=https://anilist.co",
            "file:///login", "content://anilist.co/login", "intent://anilist", "javascript:void(0)",
            "kanime://anilist/other", "kanime://anilist.evil"
        ).forEach { assertEquals(Route.BLOCK, attempt.route(Uri.parse(it))) }
    }

    @Test fun authPinFragmentConnectsAutomaticallyOnceAcrossWebViewEvents() {
        val attempt = LoginAttempt(temp.newFile(), "12345", "")
        val state = requireNotNull(attempt.begin().getQueryParameter("state"))
        val pin = "https://anilist.co/api/v2/oauth/pin"
        assertEquals(Route.ANILIST, attempt.route(Uri.parse(pin)))
        val authorized = Uri.parse("$pin#access_token=example%2Dvalue&token_type=Bearer&expires_in=3600&state=$state")
        val received = mutableListOf<String>()
        assertEquals(Route.CALLBACK, attempt.route(authorized))
        assertEquals(Outcome.CONNECTING, attempt.consume(authorized) { received.add(it) })
        assertEquals(Outcome.IGNORED, attempt.consume(authorized) { fail() })
        assertEquals(Outcome.IGNORED, attempt.consume(
            Uri.parse("kanime://anilist#state=$state&access_token=example")) { fail() })
        assertEquals(listOf("example-value"), received)
    }

    @Test fun authPinRequiresExactDestinationAndOneMatchingState() {
        val attempt = LoginAttempt(temp.newFile(), "12345", "")
        val state = requireNotNull(attempt.begin().getQueryParameter("state"))
        val pin = "https://anilist.co/api/v2/oauth/pin"
        listOf(
            "$pin#access_token=example",
            "$pin#access_token=example&state=wrong",
            "$pin?state=$state#state=$state&access_token=example",
            "$pin/other#state=$state&access_token=example",
            "https://anilist.co/login#state=$state&access_token=example",
            "https://anilist.co.example.org/api/v2/oauth/pin#state=$state&access_token=example",
            "http://anilist.co/api/v2/oauth/pin#state=$state&access_token=example"
        ).forEach { assertEquals(Outcome.IGNORED, attempt.consume(Uri.parse(it)) { fail() }) }
        assertEquals(Outcome.CONNECTING, attempt.consume(
            Uri.parse("$pin/?state=$state#access_token=example")) { assertEquals("example", it) })
    }

    @Test fun authPinRejectsQueryTokensErrorsDuplicatesAndExpiredAttempts() {
        val file = temp.newFile()
        val attempt = LoginAttempt(file, "12345", "")
        val pin = "https://anilist.co/api/v2/oauth/pin"
        for (params in listOf("?access_token=example#state=", "#error=access_denied&state=",
            "#access_token=one&access_token=two&state=")) {
            val state = attempt.begin().getQueryParameter("state")
            assertEquals(Outcome.DENIED, attempt.consume(Uri.parse("$pin$params$state")) { fail() })
        }
        val state = attempt.begin().getQueryParameter("state")
        assertTrue(file.setLastModified(System.currentTimeMillis() - 700_000L))
        assertEquals(Outcome.EXPIRED, attempt.consume(
            Uri.parse("$pin#state=$state&access_token=example")) { fail() })
    }

    @Test fun switchingToTokenInvalidatesTheWebViewAttempt() {
        val context = RuntimeEnvironment.getApplication()
        val file = java.io.File(context.noBackupFilesDir, "anilist-login")
        val login = LoginAttempt(file, "12345", "")
        val state = login.begin().getQueryParameter("state")
        AniListLogin.cancel(context)
        assertEquals(Outcome.IGNORED, login.consume(
            Uri.parse("https://anilist.co/api/v2/oauth/pin#state=$state&access_token=example")) { fail() })
        assertEquals(Outcome.IGNORED, login.consume(
            Uri.parse("kanime://anilist#state=$state&access_token=example")) { fail() })
    }

    @Test fun webViewReturnMatchesTheSavedAttemptAndCanOnlyBeUsedOnce() {
        val file = temp.newFile()
        val request = LoginAttempt(file, "12345", "").begin()
        assertEquals("https://anilist.co/api/v2/oauth/authorize", request.buildUpon().clearQuery().build().toString())
        assertEquals("12345", request.getQueryParameter("client_id"))
        assertEquals("token", request.getQueryParameter("response_type"))
        assertNull(request.getQueryParameter("client_secret"))
        val state = requireNotNull(request.getQueryParameter("state"))
        val redirected = Uri.parse("kanime://anilist#access_token=example%2Dvalue&token_type=Bearer&state=$state")
        val resumed = LoginAttempt(file, "12345", "")
        val credentials = mutableListOf<String>()
        assertEquals(Outcome.CONNECTING, resumed.consume(redirected) { credentials.add(it) })
        assertEquals(Outcome.IGNORED, resumed.consume(redirected) { fail() })
        assertEquals(listOf("example-value"), credentials)
        assertFalse(file.exists())
    }

    @Test fun rejectWrongDestinationMissingOrRepeatedStateAndReplacedAttempts() {
        val pending = LoginAttempt(temp.newFile(), "12345", "")
        val old = pending.begin().getQueryParameter("state")
        val state = pending.begin().getQueryParameter("state")
        listOf(
            "kanime://anilist.evil#state=$state",
            "kanime://anilist/other#state=$state",
            "kanime://other@anilist#state=$state",
            "https://anilist#state=$state",
            "kanime://anilist#state=$old",
            "kanime://anilist#token_type=Bearer",
            "kanime://anilist?state=$state#state=$state"
        ).forEach { prefix ->
            assertEquals(Outcome.IGNORED, pending.consume(Uri.parse("$prefix&access_token=example")) { fail() })
        }
        assertEquals(Outcome.CONNECTING, pending.consume(
            Uri.parse("kanime://anilist/?state=$state#access_token=example")) { assertEquals("example", it) })
    }

    @Test fun expiredDeniedAndQueryTokenResponsesNeverConnect() {
        val file = temp.newFile()
        val attempt = LoginAttempt(file, "12345", "")
        val state = attempt.begin().getQueryParameter("state")
        assertTrue(file.setLastModified(System.currentTimeMillis() - 700_000L))
        assertEquals(Outcome.EXPIRED, attempt.consume(
            Uri.parse("kanime://anilist#state=$state&access_token=example")) { fail() })
        for (params in listOf("error=access_denied", "access_token=example")) {
            val fresh = attempt.begin().getQueryParameter("state")
            assertEquals(Outcome.DENIED, attempt.consume(Uri.parse("kanime://anilist?state=$fresh&$params")) { fail() })
            assertFalse(file.exists())
        }
    }

    @Test fun httpsBuildOnlyAcceptsItsOwnConfiguredHostAndPath() {
        val pending = LoginAttempt(temp.newFile(), "123", "login.example.org")
        assertEquals(Route.BLOCK, pending.route(Uri.parse("https://login.example.org/other")))
        assertEquals(Route.CALLBACK, pending.route(Uri.parse("https://login.example.org/oauth/anilist")))
        val state = pending.begin().getQueryParameter("state")
        val response = "#state=$state&access_token=example"
        assertEquals(Outcome.IGNORED, pending.consume(Uri.parse("kanime://anilist$response")) { fail() })
        assertEquals(Outcome.CONNECTING, pending.consume(
            Uri.parse("https://login.example.org/oauth/anilist$response")) { assertEquals("example", it) })
    }
}
