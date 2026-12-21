package com.kanime.app.data.watchtogether

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.kanime.app.data.api.CatalogConfig
import com.kanime.app.data.api.WatchHistoryStore
import com.kanime.app.ui.player.WatchTogetherSheetContent
import com.kanime.app.ui.player.VoiceInviteBanner
import com.kanime.app.ui.player.WatchTogetherVideoOverlay
import com.kanime.app.ui.player.WatchTogetherVolumeControls
import com.kanime.app.ui.player.videoOverlayState
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.viewmodel.AnimeViewModel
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private class FakeWatchTogetherTransport : WatchTogetherTransport {
    private val _connectionState = MutableStateFlow(WatchTogetherConnectionState.DISCONNECTED)
    override val connectionState: StateFlow<WatchTogetherConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<WatchTogetherTransportEvent>(extraBufferCapacity = 64)
    override val events: SharedFlow<WatchTogetherTransportEvent> = _events.asSharedFlow()

    val sentEnvelopes = mutableListOf<WatchTogetherEnvelope>()
    var connectedUrl: String? = null
    var disconnectCount = 0

    override fun connect(url: String) {
        connectedUrl = url
        _connectionState.value = WatchTogetherConnectionState.CONNECTING
    }

    override fun send(envelope: WatchTogetherEnvelope): Boolean {
        if (_connectionState.value != WatchTogetherConnectionState.CONNECTED) return false
        sentEnvelopes += envelope
        return true
    }

    override fun disconnect(reason: String) {
        disconnectCount += 1
        _connectionState.value = WatchTogetherConnectionState.DISCONNECTED
    }

    fun simulateOpen() {
        _connectionState.value = WatchTogetherConnectionState.CONNECTED
        _events.tryEmit(WatchTogetherTransportEvent.Opened)
    }

    fun simulateMessage(payload: WatchTogetherPayload, from: String = "server", ts: Long = 1000L) {
        _events.tryEmit(
            WatchTogetherTransportEvent.Message(
                WatchTogetherEnvelope(
                    version = 1,
                    type = payload.type,
                    from = from,
                    ts = ts,
                    payload = payload,
                ),
            ),
        )
    }

    fun simulateDisconnect(willReconnect: Boolean, attempt: Int = 1, reason: String = "drop") {
        _connectionState.value = if (willReconnect) {
            WatchTogetherConnectionState.RECONNECTING
        } else {
            WatchTogetherConnectionState.DISCONNECTED
        }
        _events.tryEmit(WatchTogetherTransportEvent.Disconnected(willReconnect, attempt, reason))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en")
class WatchTogetherSessionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setup() {
        WatchTogetherPrefsStore.resetForTests()
    }

    @Test
    fun joinAsHostBroadcastsHostStateAndLeaveCleansUp() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val transport = FakeWatchTogetherTransport()
            var nowElapsed = 1_000L
            val session = WatchTogetherSession(
                transport = transport,
                scope = scope,
                clock = WatchTogetherClock(elapsedRealtimeMs = { nowElapsed }),
                elapsedRealtimeMs = { nowElapsed },
                epochMs = { 1_700_000_000_000L },
                startLoops = false,
            )

            assertEquals(WatchTogetherSessionState.Idle, session.sessionState.value)

            session.createRoom(
                nickname = "Host",
                relayUrl = "wss://relay.example/ws",
                animeId = "mal_52299",
                episodeNumber = 2,
                positionMs = 15_000L,
                playing = true,
                speed = 1.0f,
                code = "KR2478",
            )
            assertEquals(WatchTogetherSessionState.Joining("KR2478", "Host"), session.sessionState.value)

            transport.simulateOpen()
            assertTrue(transport.sentEnvelopes.any { it.payload is WatchTogetherPayload.Join })

            transport.simulateMessage(
                WatchTogetherPayload.RoomJoined(
                    code = "KR2478",
                    memberId = "m_host",
                    hostId = "m_host",
                    members = listOf(WatchTogetherMember("m_host", "Host", joinedAtMs = 100L)),
                ),
            )

            val active = session.sessionState.value as WatchTogetherSessionState.Active
            assertTrue(active.room.isHost)
            assertEquals("KR2478", active.room.code)

            val hostStateSent = transport.sentEnvelopes.last().payload as WatchTogetherPayload.HostState
            assertEquals("mal_52299", hostStateSent.animeId)
            assertEquals(2, hostStateSent.episodeNumber)
            assertEquals(15_000L, hostStateSent.positionMs)

            session.leaveRoom()
            assertTrue(session.sessionState.value is WatchTogetherSessionState.Closed)
            assertTrue(transport.sentEnvelopes.last().payload is WatchTogetherPayload.Leave)
            assertEquals(1, transport.disconnectCount)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun hostMigrationPromotesEarliestJoinedMemberAfter10SecondsAndBroadcastsHostState() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val transport = FakeWatchTogetherTransport()
            var nowElapsed = 5_000L
            val notices = mutableListOf<String>()
            val session = WatchTogetherSession(
                transport = transport,
                scope = scope,
                clock = WatchTogetherClock(elapsedRealtimeMs = { nowElapsed }),
                elapsedRealtimeMs = { nowElapsed },
                epochMs = { 1_700_000_000_000L },
                startLoops = false,
            )
            scope.launch { session.notices.collect { notices += it } }

            session.joinRoom(
                code = "KR2478",
                nickname = "Alice",
                relayUrl = "wss://relay.example/ws",
                currentAnimeId = "mal_52299",
                currentEpisodeNumber = 3,
                currentPositionMs = 40_000L,
                currentPlaying = true,
                currentSpeed = 1.0f,
            )
            transport.simulateOpen()
            val members = listOf(
                WatchTogetherMember("m_host", "OrigHost", joinedAtMs = 100L, connected = true),
                WatchTogetherMember("m_alice", "Alice", joinedAtMs = 200L, connected = true),
                WatchTogetherMember("m_bob", "Bob", joinedAtMs = 300L, connected = true),
            )
            transport.simulateMessage(
                WatchTogetherPayload.RoomJoined(
                    code = "KR2478",
                    memberId = "m_alice",
                    hostId = "m_host",
                    members = members,
                ),
            )
            transport.simulateMessage(
                WatchTogetherPayload.HostState("mal_52299", 3, 40_000L, playing = true, speed = 1.0f),
                from = "m_host",
            )

            assertFalse((session.sessionState.value as WatchTogetherSessionState.Active).room.isHost)

            // Host socket dies (or stops sending heartbeats / room-state marks host offline).
            nowElapsed += 500L
            transport.simulateMessage(
                WatchTogetherPayload.RoomState(
                    hostId = "m_host",
                    members = listOf(
                        WatchTogetherMember("m_host", "OrigHost", joinedAtMs = 100L, connected = false),
                        WatchTogetherMember("m_alice", "Alice", joinedAtMs = 200L, connected = true),
                        WatchTogetherMember("m_bob", "Bob", joinedAtMs = 300L, connected = true),
                    ),
                ),
            )

            // At 9.5s after host disconnect, migration must NOT have happened yet.
            nowElapsed += 9_500L
            session.tick(nowElapsed)
            assertFalse((session.sessionState.value as WatchTogetherSessionState.Active).room.isHost)

            // Cross >10s: earliest-joined connected follower (Alice) is promoted and broadcasts host-state.
            val beforeCount = transport.sentEnvelopes.size
            nowElapsed += 600L
            session.tick(nowElapsed)

            val migratedState = session.sessionState.value as WatchTogetherSessionState.Active
            assertTrue(migratedState.room.isHost)
            assertEquals("m_alice", migratedState.room.hostId)
            assertTrue(notices.contains("You are now the host"))
            val newlySent = transport.sentEnvelopes.drop(beforeCount).map { it.payload }
            assertTrue(newlySent.any { it is WatchTogetherPayload.HostState })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun reconnectResumesSessionAndReAnchorsClock() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val transport = FakeWatchTogetherTransport()
            var nowElapsed = 1_000L
            val emittedCommands = mutableListOf<WatchTogetherCommand>()
            val session = WatchTogetherSession(
                transport = transport,
                scope = scope,
                clock = WatchTogetherClock(elapsedRealtimeMs = { nowElapsed }),
                elapsedRealtimeMs = { nowElapsed },
                epochMs = { 1_700_000_000_000L },
                startLoops = false,
            )
            scope.launch { session.commands.collect { emittedCommands += it } }

            session.joinRoom(
                code = "KR2478",
                nickname = "Follower",
                relayUrl = "wss://relay.example/ws",
                currentAnimeId = "mal_52299",
                currentEpisodeNumber = 1,
                currentPositionMs = 10_000L,
                currentPlaying = true,
                currentSpeed = 1.0f,
            )
            transport.simulateOpen()
            transport.simulateMessage(
                WatchTogetherPayload.RoomJoined(
                    code = "KR2478",
                    memberId = "m_follow",
                    hostId = "m_host",
                    members = listOf(
                        WatchTogetherMember("m_host", "Host", joinedAtMs = 100L),
                        WatchTogetherMember("m_follow", "Follower", joinedAtMs = 200L),
                    ),
                ),
            )
            transport.simulateMessage(
                WatchTogetherPayload.HostState("mal_52299", 1, 10_000L, playing = true, speed = 1.0f),
                from = "m_host",
            )
            assertEquals(10_000L, session.clock.expectedPositionMs(nowElapsed))

            // Network drops -> Reconnecting state.
            transport.simulateDisconnect(willReconnect = true, attempt = 1)
            assertTrue(session.sessionState.value is WatchTogetherSessionState.Reconnecting)

            // 15 seconds pass offline; socket comes back and rejoins.
            nowElapsed += 15_000L
            emittedCommands.clear()
            transport.simulateOpen()
            val rejoinPayload = transport.sentEnvelopes.last().payload as WatchTogetherPayload.Join
            assertEquals("KR2478", rejoinPayload.code)
            assertEquals("m_follow", rejoinPayload.memberId)

            transport.simulateMessage(
                WatchTogetherPayload.RoomJoined(
                    code = "KR2478",
                    memberId = "m_follow",
                    hostId = "m_host",
                    members = listOf(
                        WatchTogetherMember("m_host", "Host", joinedAtMs = 100L),
                        WatchTogetherMember("m_follow", "Follower", joinedAtMs = 200L),
                    ),
                ),
            )
            assertTrue(session.sessionState.value is WatchTogetherSessionState.Active)
            // Anchor cleared until host-state arrives.
            assertFalse(session.clock.hasValidAnchor)

            // Host sends fresh state at 25_000ms -> clock re-anchors and emits SeekTo(25_000).
            transport.simulateMessage(
                WatchTogetherPayload.HostState("mal_52299", 1, 25_000L, playing = true, speed = 1.0f),
                from = "m_host",
            )
            assertTrue(session.clock.hasValidAnchor)
            assertEquals(25_000L, session.clock.expectedPositionMs(nowElapsed))
            assertTrue(emittedCommands.any { it == WatchTogetherCommand.SeekTo(25_000L) })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun followerRejectsNonHostIntentsAndHostAppliesFollowerIntents() {
        val dispatcher = UnconfinedTestDispatcher()
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        try {
            val transport = FakeWatchTogetherTransport()
            val commands = mutableListOf<WatchTogetherCommand>()
            val session = WatchTogetherSession(
                transport = transport,
                scope = scope,
                startLoops = false,
            )
            scope.launch { session.commands.collect { commands += it } }

            session.joinRoom(
                code = "KR2478",
                nickname = "Follower",
                relayUrl = "wss://relay.example/ws",
                currentAnimeId = "mal_1",
                currentEpisodeNumber = 1,
            )
            transport.simulateOpen()
            transport.simulateMessage(
                WatchTogetherPayload.RoomJoined(
                    code = "KR2478",
                    memberId = "m_follow",
                    hostId = "m_host",
                    members = listOf(
                        WatchTogetherMember("m_host", "Host", 100L),
                        WatchTogetherMember("m_follow", "Follower", 200L),
                        WatchTogetherMember("m_other", "Other", 300L),
                    ),
                ),
            )
            transport.simulateMessage(
                WatchTogetherPayload.HostState("mal_1", 1, 10_000L, playing = true, speed = 1.0f),
                from = "m_host",
            )
            commands.clear()

            // Non-host intent-pause must be ignored by follower.
            transport.simulateMessage(WatchTogetherPayload.IntentPause, from = "m_other")
            assertTrue(commands.isEmpty())

            // Host intent-pause applies immediately.
            transport.simulateMessage(WatchTogetherPayload.IntentPause, from = "m_host")
            assertEquals(listOf(WatchTogetherCommand.Pause), commands)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun reconnectBackoffRespectsOneToThirtySecondBoundsAndPrefsPersist() {
        for (attempt in 0..10) {
            val minDelay = WatchTogetherClient.computeReconnectDelayMs(attempt, 0.0)
            val maxDelay = WatchTogetherClient.computeReconnectDelayMs(attempt, 1.0)
            assertTrue("Attempt $attempt min=$minDelay", minDelay in 1_000L..30_000L)
            assertTrue("Attempt $attempt max=$maxDelay", maxDelay in 1_000L..30_000L)
        }

        val context = ApplicationProvider.getApplicationContext<Context>()
        WatchTogetherPrefsStore.init(context)
        WatchTogetherPrefsStore.update(
            nickname = "KiriViewer",
            relayUrl = "wss://party.example/ws",
            joinCode = "KR2478",
        )
        val stored = WatchTogetherPrefsStore.get()
        assertEquals("KiriViewer", stored.lastNickname)
        assertEquals("wss://party.example/ws", stored.lastRelayUrl)
        assertEquals("KR2478", stored.lastJoinCode)

        val decoded = WatchTogetherPrefsStore.decodePrefs(WatchTogetherPrefsStore.encodePrefs(stored))
        assertEquals(stored, decoded)
    }

    @Test
    fun controllerTracksReactionsRoomFullAndLeaveCleanup() {
        val dispatcher = UnconfinedTestDispatcher()
        val transport = FakeWatchTogetherTransport()
        val controller = WatchTogetherController(
            transport = transport,
            mainDispatcher = dispatcher,
            startSessionLoops = false,
        )
        try {
            controller.createRoom(
                nickname = "Host",
                relayUrl = "wss://relay.example/ws",
                animeId = "mal_52299",
                episodeNumber = 1,
                positionMs = 1_000L,
                isPlaying = true,
                playbackSpeed = 1.0f,
            )
            assertTrue(controller.state.value.phase is WatchTogetherPhase.Joining)

            transport.simulateOpen()
            val joinMsg = transport.sentEnvelopes.last().payload as WatchTogetherPayload.Join
            transport.simulateMessage(
                WatchTogetherPayload.RoomJoined(
                    code = joinMsg.code,
                    memberId = "m1",
                    hostId = "m1",
                    members = listOf(WatchTogetherMember("m1", "Host", 100L)),
                ),
            )
            assertTrue(controller.state.value.isSessionActive)
            assertTrue(controller.state.value.isHost)

            assertTrue(controller.sendReaction("🔥"))
            assertEquals(1, controller.state.value.activeReactions.size)
            assertFalse(controller.sendReaction("💀"))

            controller.leaveRoom()
            assertEquals(WatchTogetherPhase.Idle, controller.state.value.phase)
            assertTrue(controller.state.value.activeReactions.isEmpty())

            // Room full surfaces friendly error and returns to Idle.
            assertTrue(controller.joinRoom("KR2478", "Guest", "wss://relay.example/ws"))
            transport.simulateOpen()
            transport.simulateMessage(WatchTogetherPayload.RoomFull("KR2478"))
            assertEquals(WatchTogetherPhase.Idle, controller.state.value.phase)
            assertNotNull(controller.state.value.errorMessage)
        } finally {
            controller.dispose()
        }
    }

    @Test
    fun viewModelSwitchEpisodeFromWatchTogetherUpdatesPlayingEpisode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        CatalogConfig.init(context)
        WatchHistoryStore.init(context)
        WatchHistoryStore.clearHistory()
        val vm = AnimeViewModel()

        vm.applyWatchTogetherEpisodeSwitch(
            animeId = "solo_leveling",
            episodeNumber = 2,
            startPositionMs = 55_000L,
        )
        val playing = vm.uiState.value.playingEpisode
        assertNotNull(playing)
        assertEquals("solo_leveling", playing!!.first.id)
        assertEquals(2, playing.second.episodeNumber)
        assertEquals(55_000L, vm.uiState.value.playingInitialPositionMs)

        vm.closePlayer()
        assertNull(vm.uiState.value.playingEpisode)
    }

    @Test
    fun roomVolumesAreLocalIndependentAndSavedWhenAdjustmentFinishes() {
        val transport = FakeWatchTogetherTransport()
        val controller = WatchTogetherController(transport, UnconfinedTestDispatcher(), startSessionLoops = false)
        val bridge = FakeVoiceBridge()
        try {
            controller.attachVoiceEngineFactory { bridge }
            controller.joinRoom("KR2478", "Me", "wss://relay.example/ws")
            transport.simulateOpen()
            transport.simulateMessage(
                WatchTogetherPayload.RoomJoined(
                    "KR2478", "me", "peer", listOf(WatchTogetherMember("me", "Me"), WatchTogetherMember("peer", "Rin")),
                ),
            )
            transport.simulateMessage(WatchTogetherPayload.VoiceState(false), from = "peer")
            controller.setVolumes(anime = 72, voice = 24)
            controller.connectAudio()
            controller.onMicPermissionResult(false)
            assertTrue(bridge.opLog().contains("playback:24"))
            val before = transport.sentEnvelopes.size
            bridge.ops.clear()
            controller.setVolumes(anime = 0)
            assertEquals(WatchTogetherVolumes(0, 24), controller.volumes.value)
            assertTrue(bridge.opLog().isEmpty())
            controller.setVolumes(voice = 0)
            assertEquals(listOf("playback:0"), bridge.opLog())
            assertEquals(false, bridge.micEnabled)
            assertEquals(before, transport.sentEnvelopes.size)
            assertEquals(WatchTogetherVolumes(), WatchTogetherPrefsStore.get().volumes)
            controller.setVolumes(anime = 64, voice = 88)
            controller.saveVolumes()
            val saved = WatchTogetherPrefsStore.encodePrefs(WatchTogetherPrefsStore.get())
            assertEquals(WatchTogetherVolumes(64, 88), WatchTogetherPrefsStore.decodePrefs(saved).volumes)
        } finally {
            controller.dispose()
        }
    }

    @Test
    fun volumePreferencesDefaultToFullAndClampOutOfRangeValues() {
        assertEquals(WatchTogetherVolumes(100, 100), WatchTogetherPrefsStore.decodePrefs("{}").volumes)
        val invalid = """{"animeVolume":-10,"voiceVolume":150}"""
        assertEquals(WatchTogetherVolumes(0, 100), WatchTogetherPrefsStore.decodePrefs(invalid).volumes)
    }

    @Test
    fun slidersAdjustOnlyTheirOwnChannelAndResetRestoresBoth() {
        val levels = mutableStateOf(WatchTogetherVolumes())
        composeRule.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                WatchTogetherVolumeControls(
                    levels = levels.value,
                    showVoice = true,
                    onAnimeChange = { levels.value = levels.value.copy(anime = it) },
                    onVoiceChange = { levels.value = levels.value.copy(voice = it) },
                    onFinished = {},
                )
            }
        }
        composeRule.onNodeWithContentDescription("Anime volume")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(62f) }
        composeRule.runOnIdle { assertEquals(WatchTogetherVolumes(62, 100), levels.value) }
        composeRule.onNodeWithContentDescription("Voice chat volume")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        composeRule.runOnIdle { assertEquals(WatchTogetherVolumes(62, 0), levels.value) }
        composeRule.onNodeWithText("Reset").performClick()
        composeRule.runOnIdle { assertEquals(WatchTogetherVolumes(), levels.value) }
    }

    @Test
    fun startingVoiceInvitesOnceAndOnlyParticipantsCreatePeers() {
        val dispatcher = UnconfinedTestDispatcher()
        val transport = FakeWatchTogetherTransport()
        val controller = WatchTogetherController(transport, dispatcher, startSessionLoops = false)
        val bridge = FakeVoiceBridge()
        val members = listOf(
            WatchTogetherMember("me", "Me"),
            WatchTogetherMember("peer", "Rin"),
            WatchTogetherMember("viewer", "Viewer"),
        )
        fun announcements() = transport.sentEnvelopes.mapNotNull { it.payload as? WatchTogetherPayload.VoiceState }
        try {
            controller.attachVoiceEngineFactory { bridge }
            controller.joinRoom("KR2478", "Me", "wss://relay.example/ws")
            transport.simulateOpen()
            transport.simulateMessage(WatchTogetherPayload.RoomJoined("KR2478", "me", "me", members))
            controller.connectAudio()
            assertTrue(announcements().isEmpty())
            controller.onMicPermissionResult(true)
            assertTrue(announcements().single().invite)
            assertTrue(controller.state.value.voice.peers.isEmpty())
            val late = WatchTogetherMember("late", "Late viewer")
            transport.simulateMessage(WatchTogetherPayload.RoomState(members + late, "me"))
            val direct = transport.sentEnvelopes.last { it.payload is WatchTogetherPayload.VoiceState }
            assertEquals("late", direct.to)
            assertFalse((direct.payload as WatchTogetherPayload.VoiceState).invite)
            transport.simulateMessage(
                WatchTogetherPayload.VoiceSignal("me", """{"kind":"offer","sdp":"v=0"}"""),
                from = "viewer",
            )
            assertTrue(bridge.remoteSignals.isEmpty())
            controller.toggleMicMuted()
            transport.simulateMessage(WatchTogetherPayload.VoiceState(false), from = "peer")
            assertEquals(setOf("peer"), controller.state.value.voice.peers.keys)
            assertFalse(controller.state.value.voice.peers.getValue("peer").micMuted)
            transport.simulateMessage(WatchTogetherPayload.VoiceState(true), from = "peer")
            assertEquals(1, bridge.opLog().count { it.startsWith("create:") })
            assertNull(controller.state.value.voiceInvite)
            transport.simulateMessage(WatchTogetherPayload.VoiceState(true, inVoice = false), from = "peer")
            assertTrue(bridge.opLog().contains("close:peer"))
            transport.simulateDisconnect(willReconnect = true)
            transport.simulateOpen()
            transport.simulateMessage(WatchTogetherPayload.RoomJoined("KR2478", "me", "me", members))
            assertFalse(announcements().last().invite)
            controller.disconnectAudio()
            assertFalse(announcements().last().inVoice)
            assertEquals(1, announcements().count { it.invite })
        } finally {
            controller.dispose()
        }
    }

    @Test
    fun inviteIsOptInExpiresAndAcceptingDoesNotInviteAgain() {
        val dispatcher = UnconfinedTestDispatcher()
        val transport = FakeWatchTogetherTransport()
        val controller = WatchTogetherController(
            transport, dispatcher, elapsedRealtimeMs = { dispatcher.scheduler.currentTime }, startSessionLoops = false,
        )
        val bridge = FakeVoiceBridge()
        val members = listOf(WatchTogetherMember("me", "Me"), WatchTogetherMember("peer", "Rin"))
        val invitation = WatchTogetherPayload.VoiceState(false, invite = true)
        val left = WatchTogetherPayload.VoiceState(true, inVoice = false)
        try {
            controller.attachVoiceEngineFactory { bridge }
            controller.joinRoom("KR2478", "Me", "wss://relay.example/ws")
            transport.simulateOpen()
            transport.simulateMessage(WatchTogetherPayload.RoomJoined("KR2478", "me", "peer", members))
            transport.simulateMessage(invitation, from = "unknown")
            assertNull(controller.state.value.voiceInvite)
            controller.setDndMode(true)
            transport.simulateMessage(invitation, from = "peer")
            assertNull(controller.state.value.voiceInvite)
            controller.setDndMode(false)
            transport.simulateMessage(left, from = "peer")
            transport.simulateMessage(invitation, from = "peer")
            assertEquals("Rin", controller.state.value.voiceInvite?.nickname)
            assertTrue(bridge.opLog().isEmpty())
            dispatcher.scheduler.advanceTimeBy(30_001L)
            assertNull(controller.state.value.voiceInvite)
            assertEquals(1, controller.state.value.voiceParticipantCount)
            transport.simulateMessage(left, from = "peer")
            transport.simulateMessage(invitation, from = "peer")
            controller.dismissVoiceInvite()
            transport.simulateMessage(invitation, from = "peer")
            assertNull(controller.state.value.voiceInvite)
            controller.connectAudio()
            controller.onMicPermissionResult(true)
            assertEquals(setOf("peer"), controller.state.value.voice.peers.keys)
            val presence = transport.sentEnvelopes.mapNotNull { it.payload as? WatchTogetherPayload.VoiceState }
            assertFalse(presence.single().invite)
        } finally {
            controller.dispose()
        }
    }

    @Test
    fun inviteBannerOffersExplicitJoinAndDismissActions() {
        var joined = false
        var dismissed = false
        composeRule.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                VoiceInviteBanner(
                    sender = WatchTogetherMember("peer", "Rin"),
                    onJoin = { joined = true },
                    onDismiss = { dismissed = true },
                )
            }
        }
        composeRule.onNodeWithText("Rin").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Dismiss voice invitation").performClick()
        assertTrue(dismissed)
        assertFalse(joined)
        composeRule.onNodeWithText("Join voice").performClick()
        assertTrue(joined)
    }

    @Test
    fun idleSessionParksMaintenanceAndActiveHostStillSendsHeartbeats() {
        val dispatcher = UnconfinedTestDispatcher()
        val scheduler = dispatcher.scheduler
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val transport = FakeWatchTogetherTransport()
        var clockReads = 0
        val session = WatchTogetherSession(
            transport = transport,
            scope = scope,
            elapsedRealtimeMs = { clockReads++; scheduler.currentTime },
        )
        try {
            val initialReads = clockReads
            scheduler.advanceTimeBy(10_000L)
            assertEquals(initialReads, clockReads)
            session.createRoom("Host", "wss://relay.example/ws", "series", 1, 0L, true, 1f, "KR2478")
            transport.simulateOpen()
            transport.simulateMessage(
                WatchTogetherPayload.RoomJoined("KR2478", "me", "me", listOf(WatchTogetherMember("me", "Host"))),
            )
            transport.sentEnvelopes.clear()
            scheduler.advanceTimeBy(2_001L)
            assertTrue(transport.sentEnvelopes.any { it.payload is WatchTogetherPayload.HostState })
            session.leaveRoom()
            scheduler.advanceTimeBy(1_000L)
            val afterLeave = clockReads
            scheduler.advanceTimeBy(10_000L)
            assertEquals(afterLeave, clockReads)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun reactionBurstIsBoundedAndExpiresWithoutDroppingChatHistory() {
        val dispatcher = UnconfinedTestDispatcher()
        val transport = FakeWatchTogetherTransport()
        val controller = WatchTogetherController(
            transport = transport,
            mainDispatcher = dispatcher,
            elapsedRealtimeMs = { dispatcher.scheduler.currentTime },
            startSessionLoops = false,
        )
        try {
            controller.joinRoom("KR2478", "Guest", "wss://relay.example/ws")
            transport.simulateOpen()
            transport.simulateMessage(
                WatchTogetherPayload.RoomJoined(
                    code = "KR2478",
                    memberId = "me",
                    hostId = "me",
                    members = listOf(WatchTogetherMember("me", "Guest")),
                ),
            )
            repeat(40) { assertTrue(controller.sendReaction("🔥")) }
            assertEquals(12, controller.state.value.activeReactions.size)
            dispatcher.scheduler.advanceTimeBy(WatchTogetherController.REACTION_DURATION_MS)
            dispatcher.scheduler.runCurrent()
            assertTrue(controller.state.value.activeReactions.isEmpty())
            assertEquals(40, controller.state.value.chatMessages.size)
        } finally {
            controller.dispose()
        }
    }

    @Test
    fun chatKeepsRejectedDraftAndClosesWhenSheetIsDismissed() {
        val room = WatchTogetherRoomState(
            code = "KR2478", localMemberId = "me", hostId = "me",
            members = listOf(WatchTogetherMember("me", "Guest")),
        )
        val state = mutableStateOf(
            WatchTogetherUiState(
                phase = WatchTogetherPhase.Active(room),
                connectionState = WatchTogetherConnectionState.CONNECTED,
            ),
        )
        val visible = mutableStateOf(true)
        var open = false
        composeRule.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                if (visible.value) {
                    Box(Modifier.size(340.dp, 440.dp)) {
                        WatchTogetherSheetContent(
                            isWide = false,
                            uiState = state.value,
                            onCreateRoom = { _, _ -> },
                            onJoinRoom = { _, _, _ -> },
                            onLeaveRoom = {},
                            onCopyCode = {},
                            onShareCode = {},
                            onClearError = {},
                            onSetChatPanelOpen = { open = it },
                            onSendChat = { false },
                        )
                    }
                }
            }
        }
        composeRule.onNodeWithText("Chat").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("Still here")
        composeRule.onNodeWithContentDescription("Send message").performClick()
        composeRule.onNodeWithText("Still here").assertIsDisplayed()
        composeRule.runOnIdle {
            assertTrue(open)
            state.value = state.value.copy(phase = WatchTogetherPhase.Reconnecting(room, 1))
        }
        composeRule.onNodeWithContentDescription("Send message").assertIsNotEnabled()
        composeRule.onNodeWithText("Still here").assertIsDisplayed()
        composeRule.runOnIdle { visible.value = false }
        composeRule.runOnIdle { assertFalse(open) }
    }

    @Test
    fun watchTogetherSheetAndOverlayRenderPresenceOverflowAndActions() {
        val members = (1..6).map { idx ->
            WatchTogetherMember(id = "m$idx", nickname = "Member $idx", joinedAtMs = idx * 100L)
        }
        val activeState = WatchTogetherUiState(
            phase = WatchTogetherPhase.Active(
                WatchTogetherRoomState(
                    code = "KR2478",
                    localMemberId = "m1",
                    hostId = "m1",
                    members = members,
                    animeId = "mal_52299",
                    episodeNumber = 4,
                    hostPositionMs = 12_000L,
                    isPlaying = true,
                    playbackSpeed = 1.0f,
                ),
            ),
            connectionState = WatchTogetherConnectionState.CONNECTED,
            nickname = "Member 1",
        )
        var sharedCode: String? = null
        var sentEmoji: String? = null

        composeRule.setContent {
            KAnimeTheme(darkTheme = true, updateSystemBars = false, animateTransition = false) {
                Box(modifier = Modifier.size(420.dp)) {
                    WatchTogetherSheetContent(
                        isWide = false,
                        uiState = activeState,
                        onCreateRoom = { _, _ -> },
                        onJoinRoom = { _, _, _ -> },
                        onLeaveRoom = {},
                        onCopyCode = {},
                        onShareCode = { sharedCode = it },
                        onClearError = {},
                    )
                    WatchTogetherVideoOverlay(
                        room = activeState.videoOverlayState(),
                        controlsVisible = true,
                        controlsLocked = false,
                        compact = true,
                        onOpenSheet = {},
                        onSendReaction = { sentEmoji = it },
                    )
                }
            }
        }

        composeRule.onNodeWithText("K R 2 4 7 8").assertIsDisplayed()
        composeRule.onNodeWithText("Members (6/8)").assertIsDisplayed()
        composeRule.onNodeWithText("+2").assertIsDisplayed()
        composeRule.onNodeWithText("Share").performClick()
        assertEquals("KR2478", sharedCode)

        composeRule.onNodeWithContentDescription("Send reaction").performClick()
        composeRule.onNodeWithText("🔥").performClick()
        assertEquals("🔥", sentEmoji)
    }
}
