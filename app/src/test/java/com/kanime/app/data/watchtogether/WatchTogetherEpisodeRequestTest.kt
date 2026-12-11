package com.kanime.app.data.watchtogether

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeEpisodeTransport : WatchTogetherTransport {
    private val _connectionState = MutableStateFlow(WatchTogetherConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<WatchTogetherConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<WatchTogetherTransportEvent>(extraBufferCapacity = 64)
    override val events: SharedFlow<WatchTogetherTransportEvent> = _events.asSharedFlow()

    val sentEnvelopes = mutableListOf<WatchTogetherEnvelope>()

    override fun connect(url: String) {
        _connectionState.value = WatchTogetherConnectionState.CONNECTING
    }

    override fun send(envelope: WatchTogetherEnvelope): Boolean {
        if (_connectionState.value != WatchTogetherConnectionState.CONNECTED) return false
        sentEnvelopes += envelope
        return true
    }

    override fun disconnect(reason: String) {
        _connectionState.value = WatchTogetherConnectionState.DISCONNECTED
    }

    fun simulateOpen() {
        _connectionState.value = WatchTogetherConnectionState.CONNECTED
        _events.tryEmit(WatchTogetherTransportEvent.Opened)
    }

    fun simulateMessage(payload: WatchTogetherPayload, from: String = "server", ts: Long = 1000L) {
        _events.tryEmit(
            WatchTogetherTransportEvent.Message(
                WatchTogetherEnvelope(version = 1, type = payload.type, from = from, ts = ts, payload = payload),
            ),
        )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WatchTogetherEpisodeRequestTest {

    /** Session with faked clocks â€” the SystemClock defaults are not mocked in plain JUnit. */
    private fun newSession(
        transport: FakeEpisodeTransport,
        scope: CoroutineScope,
    ): WatchTogetherSession {
        return WatchTogetherSession(
            transport = transport,
            scope = scope,
            clock = WatchTogetherClock(elapsedRealtimeMs = { 1_000L }),
            elapsedRealtimeMs = { 1_000L },
            epochMs = { 1_700_000_000_000L },
            startLoops = false,
        )
    }

    private fun joinHost(transport: FakeEpisodeTransport, session: WatchTogetherSession) {
        session.createRoom(
            nickname = "Host",
            relayUrl = "wss://relay.example/ws",
            animeId = "mal_1",
            episodeNumber = 1,
            positionMs = 10_000L,
            playing = true,
            speed = 1.0f,
            code = "KR2478",
        )
        transport.simulateOpen()
        transport.simulateMessage(
            WatchTogetherPayload.RoomJoined(
                code = "KR2478",
                memberId = "m_host",
                hostId = "m_host",
                members = listOf(
                    WatchTogetherMember("m_host", "Host", 100L),
                    WatchTogetherMember("m_follow", "Rin", 200L),
                ),
            ),
        )
    }

    private fun joinFollower(transport: FakeEpisodeTransport, session: WatchTogetherSession) {
        session.joinRoom(
            code = "KR2478",
            nickname = "Rin",
            relayUrl = "wss://relay.example/ws",
            currentAnimeId = "mal_1",
            currentEpisodeNumber = 2,
        )
        transport.simulateOpen()
        transport.simulateMessage(
            WatchTogetherPayload.RoomJoined(
                code = "KR2478",
                memberId = "m_follow",
                hostId = "m_host",
                members = listOf(
                    WatchTogetherMember("m_host", "Host", 100L),
                    WatchTogetherMember("m_follow", "Rin", 200L),
                ),
            ),
        )
        // Anchor the follower to the host's episode 1 state.
        transport.simulateMessage(
            WatchTogetherPayload.HostState("mal_1", 1, 10_000L, playing = true, speed = 1.0f),
            from = "m_host",
        )
    }

    @Test
    fun followerRequestIsDirectedToHost() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val transport = FakeEpisodeTransport()
            val session = newSession(transport, scope)
            joinFollower(transport, session)

            assertTrue(session.requestEpisodeChange("mal_1", 5))
            val sent = transport.sentEnvelopes.last()
            val payload = sent.payload as WatchTogetherPayload.EpisodeRequest
            assertEquals("mal_1", payload.animeId)
            assertEquals(5, payload.episodeNumber)
            // Directed routing: body.to must target the host.
            assertEquals("m_host", sent.to)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun hostCannotRequestAndFollowerApprovalIsRejected() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val hostTransport = FakeEpisodeTransport()
            val hostSession = newSession(hostTransport, scope)
            joinHost(hostTransport, hostSession)
            assertFalse(hostSession.requestEpisodeChange("mal_1", 5))

            // A follower "result" sent to the host must be ignored entirely.
            hostTransport.simulateMessage(
                WatchTogetherPayload.EpisodeRequestResult(approved = true, animeId = "mal_1", episodeNumber = 2),
                from = "m_follow",
            )
            assertNull(hostSession.pendingEpisodeRequest.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun hostSeesPendingRequestAndApprovalReusesIntentEpisodePath() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val transport = FakeEpisodeTransport()
            val session = newSession(transport, scope)
            joinHost(transport, session)
            assertNull(session.pendingEpisodeRequest.value)

            transport.simulateMessage(
                WatchTogetherPayload.EpisodeRequest(animeId = "mal_9", episodeNumber = 3),
                from = "m_follow",
            )
            val pending = session.pendingEpisodeRequest.value
            assertEquals("m_follow", pending!!.requesterId)
            assertEquals("Rin", pending.requesterNickname)
            assertEquals("mal_9", pending.animeId)
            assertEquals(3, pending.episodeNumber)

            val beforeCount = transport.sentEnvelopes.size
            assertTrue(session.approveEpisodeRequest())
            assertNull(session.pendingEpisodeRequest.value)

            val sent = transport.sentEnvelopes.drop(beforeCount)
            // Approval reuses the EXISTING intent-episode path (no new sync logic).
            val intent = sent.first { it.payload is WatchTogetherPayload.IntentEpisode }
            val intentPayload = intent.payload as WatchTogetherPayload.IntentEpisode
            assertEquals("mal_9", intentPayload.animeId)
            assertEquals(3, intentPayload.episodeNumber)
            // Result flows back to the requester only.
            val result = sent.first { it.payload is WatchTogetherPayload.EpisodeRequestResult }
            val resultPayload = result.payload as WatchTogetherPayload.EpisodeRequestResult
            assertTrue(resultPayload.approved)
            assertEquals("m_follow", result.to)
            assertEquals("mal_9", resultPayload.animeId)
            assertEquals(3, resultPayload.episodeNumber)

            // Nothing pending afterwards: second approval is a no-op.
            assertFalse(session.approveEpisodeRequest())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun hostDismissSendsNegativeResult() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val transport = FakeEpisodeTransport()
            val session = newSession(transport, scope)
            joinHost(transport, session)

            transport.simulateMessage(
                WatchTogetherPayload.EpisodeRequest(animeId = "mal_9", episodeNumber = 3),
                from = "m_follow",
            )
            val beforeCount = transport.sentEnvelopes.size
            session.dismissEpisodeRequest()
            assertNull(session.pendingEpisodeRequest.value)

            val result = transport.sentEnvelopes.drop(beforeCount)
                .first { it.payload is WatchTogetherPayload.EpisodeRequestResult }
                .payload as WatchTogetherPayload.EpisodeRequestResult
            assertFalse(result.approved)
            assertEquals("mal_9", result.animeId)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun followerReceivesResultNoticeAndToastFlow() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val transport = FakeEpisodeTransport()
            val session = newSession(transport, scope)
            joinFollower(transport, session)

            val notices = mutableListOf<String>()
            val results = mutableListOf<Boolean>()
            scope.launch { session.notices.collect { notices += it } }
            scope.launch { session.episodeRequestResults.collect { results += it } }

            transport.simulateMessage(
                WatchTogetherPayload.EpisodeRequestResult(approved = true, animeId = "mal_1", episodeNumber = 5),
                from = "m_host",
            )
            assertEquals(listOf(true), results)
            assertTrue(notices.any { it.contains("EP 5") && it.contains("approved") })

            transport.simulateMessage(
                WatchTogetherPayload.EpisodeRequestResult(approved = false, animeId = "mal_1", episodeNumber = 5),
                from = "m_host",
            )
            assertEquals(listOf(true, false), results)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun newRequestFromAnotherMemberReplacesPendingOne() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val transport = FakeEpisodeTransport()
            val session = newSession(transport, scope)
            joinHost(transport, session)

            transport.simulateMessage(
                WatchTogetherPayload.EpisodeRequest(animeId = "mal_2", episodeNumber = 2),
                from = "m_follow",
            )
            transport.simulateMessage(
                WatchTogetherPayload.EpisodeRequest(animeId = "mal_3", episodeNumber = 4),
                from = "m_follow",
            )
            val pending = session.pendingEpisodeRequest.value
            assertEquals("mal_3", pending!!.animeId)
            assertEquals(4, pending.episodeNumber)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun chatMessagesFlowThroughSessionWithNicknamesAttached() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val transport = FakeEpisodeTransport()
            val session = newSession(transport, scope)
            joinFollower(transport, session)

            assertTrue(session.sendChat("hi from follower"))
            // Local echo stored; wire payload carries only the text.
            val sent = transport.sentEnvelopes.last()
            assertEquals("hi from follower", (sent.payload as WatchTogetherPayload.Chat).text)
            assertEquals(1, session.chat.messages.value.size)
            assertTrue(session.chat.messages.value.first().isLocal)

            // Incoming chat resolves sender nickname from room state.
            transport.simulateMessage(
                WatchTogetherPayload.Chat(text = "hello!"),
                from = "m_host",
            )
            val messages = session.chat.messages.value
            assertEquals(2, messages.size)
            assertEquals("Host", messages.last().senderNickname)
            assertFalse(messages.last().isLocal)

            // Invalid drafts never reach the wire.
            assertFalse(session.sendChat("   "))
        } finally {
            scope.cancel()
        }
    }
}
