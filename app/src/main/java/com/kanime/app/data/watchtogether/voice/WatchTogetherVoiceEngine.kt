package com.kanime.app.data.watchtogether.voice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RTCStatsReport
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * WebRTC audio-only mesh engine (one RTCPeerConnection per remote member, max 7; N-1 peers).
 *
 * - Signaling rides the existing Watch Together WebSocket as opaque `voice-signal` JSON.
 * - Perfect negotiation pattern; politeness is resolved by memberId comparison upstream
 *   ([WatchTogetherVoiceCoordinator.isPolitePair]) and passed into [createPeer].
 * - Opus mono, ~32 kbps, DTX on (SDP fmtp rewrite); hardware AEC/NS via JavaAudioDeviceModule.
 * - Audio focus: while voice is active the engine holds VOICE_COMMUNICATION focus and the
 *   player must stop handling focus (setAudioAttributes(existing, false) — done in PlayerDialog).
 * - Routing: AudioManager.setCommunicationDevice() (API 31+) with speakerphone fallback;
 *   AUDIO_BECOMING_NOISY + AudioDeviceCallback re-apply the route without dropping peers.
 * - Stats: audioLevel (speaking rings) + RTT (connection bucket) polled every ~500ms.
 * - Never throws across the public surface; ICE failures are reported to the coordinator,
 *   which performs the single retry and then marks the peer UNAVAILABLE.
 */
class WatchTogetherVoiceEngine(
    private val appContext: Context,
    private val localMemberId: String,
    private val sendSignal: (toMemberId: String, signalJson: String) -> Boolean,
    private val listener: WatchTogetherVoiceBridgeListener,
) : WatchTogetherVoiceBridge {

    private class PeerHolder(
        val peerConnection: PeerConnection,
        val polite: Boolean,
        var audioTrack: AudioTrack?,
        var pendingLocalOffer: Boolean = false,
        /** Remote description applied -> queued ICE candidates can be flushed. */
        var remoteDescriptionSet: Boolean = false,
        /** Set on first CONNECTED; stops the negotiation watchdog. */
        var everConnected: Boolean = false,
        var negotiationKicks: Int = 0,
        /** ICE candidates that arrived before the remote description; drained on SRD success. */
        val pendingIce: MutableList<IceCandidate> = mutableListOf(),
    )

    private val thread = HandlerThread("wt-voice").apply { start() }
    private val handler = Handler(thread.looper)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val peers = ConcurrentHashMap<String, PeerHolder>()
    private val released = AtomicBoolean(false)
    private var micEnabled: Boolean = false
    private var speakerOn: Boolean = true
    private var audioFocusRequest: AudioFocusRequest? = null
    private var factory: PeerConnectionFactory? = null
    private var audioSource: AudioSource? = null
    private var trackCounter: Int = 0

    private val audioManager: AudioManager? =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                // Wired/BT output vanished: drop to earpiece immediately, keep peers alive.
                applyRouting(speakerOn = false)
            }
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = applyCurrentRouting()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = applyCurrentRouting()
    }

    // ------------------------------------------------------------------ WatchTogetherVoiceBridge

    override fun createPeer(memberId: String, polite: Boolean) {
        runOnVoiceThread {
            if (released.get()) return@runOnVoiceThread
            if (peers.containsKey(memberId)) return@runOnVoiceThread
            val activeFactory = ensureFactory() ?: run {
                listener.onEngineFailed("WebRTC factory unavailable")
                return@runOnVoiceThread
            }

            val iceServers = mutableListOf<PeerConnection.IceServer>()
            // TURN/STUN servers are injected via room-joined turnConfig by the coordinator-side
            // caller (see WatchTogetherSession); STUN fallback keeps direct paths working.
            turnUrls.forEach { url ->
                iceServers += PeerConnection.IceServer.builder(url)
                    .setUsername(turnUsername)
                    .setPassword(turnCredential)
                    .createIceServer()
            }
            iceServers += PeerConnection.IceServer.builder(DEFAULT_STUN_URL).createIceServer()

            val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
                continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            }

            var track: AudioTrack? = null
            try {
                val activeSource: AudioSource? = ensureAudioSource(activeFactory)
                if (activeSource != null) {
                    track = activeFactory.createAudioTrack(nextTrackId(), activeSource)
                }
            } catch (t: Throwable) {
                // No mic permission or capture failure: continue as listen-only for this peer.
                track = null
            }

            val observer = PeerObserver(memberId)
            val pc = try {
                activeFactory.createPeerConnection(rtcConfig, observer)
            } catch (t: Throwable) {
                null
            }
            if (pc == null) {
                listener.onPeerLinkChanged(memberId, WatchTogetherVoicePeerLink.FAILED)
                return@runOnVoiceThread
            }
            // Insert the holder BEFORE addTrack: onRenegotiationNeeded can fire synchronously
            // during track insertion and must find its peer, or the initial offer never goes
            // out and both mesh sides wait in CONNECTING forever.
            val holder = PeerHolder(peerConnection = pc, polite = polite, audioTrack = track)
            peers[memberId] = holder
            track?.let { pc.addTrack(it, listOf("wt-audio-$localMemberId")) }
            track?.setEnabled(micEnabled)
            acquireAudioFocusOnce()
            startStatsPolling()
            scheduleNegotiationKick(memberId)
        }
    }

    override fun closePeer(memberId: String) {
        runOnVoiceThread {
            val holder = peers.remove(memberId) ?: return@runOnVoiceThread
            runCatching { holder.peerConnection.close() }
            if (peers.isEmpty()) {
                stopStatsPolling()
                releaseAudioFocusIfLast()
            }
        }
    }

    override fun handleRemoteSignal(memberId: String, signalJson: String) {
        runOnVoiceThread {
            val holder = peers[memberId] ?: return@runOnVoiceThread
            val signal = runCatching { JSONObject(signalJson) }.getOrNull() ?: return@runOnVoiceThread
            when (signal.optString(KEY_KIND)) {
                KIND_OFFER -> {
                    val sdp = signal.optString(KEY_SDP)
                    if (sdp.isEmpty()) return@runOnVoiceThread
                    if (holder.pendingLocalOffer && !holder.polite) {
                        // Perfect-negotiation collision: the impolite side ignores the remote
                        // offer; its own offer (or watchdog re-offer) wins.
                        return@runOnVoiceThread
                    }
                    val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, sdp)
                    val needsRollback = holder.pendingLocalOffer && holder.polite
                    applyRemoteDescription(memberId, holder, remoteDesc, isOffer = true, rollbackFirst = needsRollback)
                }
                KIND_ANSWER -> {
                    val sdp = signal.optString(KEY_SDP)
                    if (sdp.isEmpty()) return@runOnVoiceThread
                    applyRemoteDescription(
                        memberId,
                        holder,
                        SessionDescription(SessionDescription.Type.ANSWER, sdp),
                        isOffer = false,
                        rollbackFirst = false,
                    )
                }
                KIND_ICE -> {
                    val candidate = signal.optJSONObject(KEY_CANDIDATE) ?: return@runOnVoiceThread
                    val ice = IceCandidate(
                        candidate.optString("sdpMid", "0"),
                        candidate.optInt("sdpMLineIndex", 0),
                        candidate.optString("candidate"),
                    )
                    if (!holder.remoteDescriptionSet) {
                        // Candidates may beat the offer/answer across the relay; queue them
                        // instead of failing addIceCandidate (which would stall ICE forever).
                        holder.pendingIce += ice
                    } else {
                        runCatching { holder.peerConnection.addIceCandidate(ice) }
                    }
                }
            }
        }
    }

    override fun setMicEnabled(enabled: Boolean) {
        runOnVoiceThread {
            micEnabled = enabled
            peers.values.forEach { holder ->
                runCatching { holder.audioTrack?.setEnabled(enabled) }
            }
        }
    }

    override fun setSpeakerphoneEnabled(enabled: Boolean) {
        runOnVoiceThread {
            speakerOn = enabled
            applyRouting(speakerOn = enabled)
        }
    }

    override fun release() {
        if (!released.compareAndSet(false, true)) return
        runOnVoiceThread {
            stopStatsPolling()
            peers.values.forEach { holder ->
                runCatching { holder.peerConnection.close() }
            }
            peers.clear()
            runCatching { audioSource?.dispose() }
            audioSource = null
            runCatching { factory?.dispose() }
            factory = null
            releaseAudioFocusIfLast()
            unregisterSystemCallbacks()
        }
    }

    // ------------------------------------------------------------------ TURN configuration

    /** Injected from the room-joined turnConfig; empty list -> STUN-only. */
    @Volatile
    var turnUrls: List<String> = emptyList()
        private set

    @Volatile
    var turnUsername: String = ""
        private set

    @Volatile
    var turnCredential: String = ""
        private set

    fun configureTurn(urls: List<String>, username: String, credential: String) {
        turnUrls = urls.filter { it.startsWith("turn:", ignoreCase = true) || it.startsWith("turns:", ignoreCase = true) }
        turnUsername = username
        turnCredential = credential
    }

    // ------------------------------------------------------------------ internals

    private fun runOnVoiceThread(block: () -> Unit) {
        if (Looper.myLooper() == thread.looper) {
            block()
        } else {
            handler.post { runCatching { block() } }
        }
    }

    private fun nextTrackId(): String = "wt-audio-${trackCounter++}"

    private fun ensureFactory(): PeerConnectionFactory? {
        factory?.let { return it }
        return try {
            synchronized(WatchTogetherVoiceEngine::class.java) {
                // Process-wide one-shot: a second initialize() call is illegal in the WebRTC
                // SDK and would fail every voice session after the first.
                if (!globalFactoryInitialized) {
                    PeerConnectionFactory.initialize(
                        PeerConnectionFactory.InitializationOptions.builder(appContext)
                            .setEnableInternalTracer(false)
                            .createInitializationOptions(),
                    )
                    globalFactoryInitialized = true
                }
            }
            val audioModule: JavaAudioDeviceModule =
                JavaAudioDeviceModule.builder(appContext)
                    .setUseHardwareAcousticEchoCanceler(true)
                    .setUseHardwareNoiseSuppressor(true)
                    .createAudioDeviceModule()
            PeerConnectionFactory.builder()
                .setAudioDeviceModule(audioModule)
                .createPeerConnectionFactory()
                .also {
                    factory = it
                    registerSystemCallbacks()
                }
        } catch (t: Throwable) {
            null
        }
    }

    private fun ensureAudioSource(activeFactory: PeerConnectionFactory): AudioSource? {
        audioSource?.let { return it }
        return try {
            activeFactory.createAudioSource(MediaConstraints()).also { audioSource = it }
        } catch (t: Throwable) {
            null
        }
    }

    private fun applyRemoteDescription(
        memberId: String,
        holder: PeerHolder,
        remoteDesc: SessionDescription,
        isOffer: Boolean,
        rollbackFirst: Boolean,
    ) {
        val pc = holder.peerConnection
        fun drainPendingIce() {
            holder.remoteDescriptionSet = true
            holder.pendingIce.toList().forEach { ice ->
                runCatching { pc.addIceCandidate(ice) }
            }
            holder.pendingIce.clear()
        }
        fun proceed() {
            pc.setRemoteDescription(object : SdpObserverAdapter() {
                override fun onSetSuccess() {
                    if (isOffer) {
                        drainPendingIce()
                        createAndSendAnswer(memberId, holder)
                    } else {
                        // Answer applied: our outstanding offer is settled.
                        holder.pendingLocalOffer = false
                        drainPendingIce()
                    }
                }

                override fun onSetFailure(error: String?) {
                    listener.onPeerLinkChanged(memberId, WatchTogetherVoicePeerLink.FAILED)
                }
            }, remoteDesc)
        }
        if (rollbackFirst) {
            pc.setLocalDescription(
                object : SdpObserverAdapter() {
                    override fun onSetSuccess() {
                        holder.pendingLocalOffer = false
                        proceed()
                    }

                    override fun onSetFailure(error: String?) {
                        listener.onPeerLinkChanged(memberId, WatchTogetherVoicePeerLink.FAILED)
                    }
                },
                SessionDescription(SessionDescription.Type.ROLLBACK, ""),
            )
        } else {
            proceed()
        }
    }

    private fun createAndSendAnswer(memberId: String, holder: PeerHolder) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        holder.peerConnection.createAnswer(object : SdpObserverAdapter() {
            override fun onCreateSuccess(desc: SessionDescription) {
                val munged = SessionDescription(desc.type, applyOpusPreferences(desc.description))
                holder.peerConnection.setLocalDescription(object : SdpObserverAdapter() {
                    override fun onSetSuccess() {
                        holder.pendingLocalOffer = false
                        sendSignal(memberId, signalJson(KIND_ANSWER, munged.description))
                    }

                    override fun onSetFailure(error: String?) {
                        listener.onPeerLinkChanged(memberId, WatchTogetherVoicePeerLink.FAILED)
                    }
                }, munged)
            }

            override fun onCreateFailure(error: String?) {
                listener.onPeerLinkChanged(memberId, WatchTogetherVoicePeerLink.FAILED)
            }
        }, constraints)
    }

    private fun createAndSendOffer(memberId: String, holder: PeerHolder) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        holder.peerConnection.createOffer(object : SdpObserverAdapter() {
            override fun onCreateSuccess(desc: SessionDescription) {
                val munged = SessionDescription(desc.type, applyOpusPreferences(desc.description))
                holder.peerConnection.setLocalDescription(object : SdpObserverAdapter() {
                    override fun onSetSuccess() {
                        holder.pendingLocalOffer = true
                        sendSignal(memberId, signalJson(KIND_OFFER, munged.description))
                    }

                    override fun onSetFailure(error: String?) {
                        holder.pendingLocalOffer = false
                        listener.onPeerLinkChanged(memberId, WatchTogetherVoicePeerLink.FAILED)
                    }
                }, munged)
            }

            override fun onCreateFailure(error: String?) {
                listener.onPeerLinkChanged(memberId, WatchTogetherVoicePeerLink.FAILED)
            }
        }, constraints)
    }

    private fun signalJson(kind: String, sdp: String? = null, candidate: IceCandidate? = null): String {
        return JSONObject().apply {
            put(KEY_KIND, kind)
            sdp?.let { put(KEY_SDP, it) }
            candidate?.let {
                put(
                    KEY_CANDIDATE,
                    JSONObject()
                        .put("sdpMid", it.sdpMid ?: "0")
                        .put("sdpMLineIndex", it.sdpMLineIndex)
                        .put("candidate", it.sdp),
                )
            }
        }.toString()
    }

    /**
     * Opus tuning: locate the opus rtpmap payload type and force mono/32kbps/DTX fmtp params
     * (adds an fmtp line when the offer had none for that payload).
     */
    private fun applyOpusPreferences(sdp: String): String {
        return try {
            val rtpMapRegex = Regex("a=rtpmap:(\\d+) opus/48000/2")
            val payloadType = rtpMapRegex.find(sdp)?.groupValues?.get(1) ?: return sdp
            val params = OPUS_FMTP_PARAMS
            val fmtpLine = "a=fmtp:$payloadType $params"
            val fmtpRegex = Regex("a=fmtp:$payloadType [^\r\n]*")
            when {
                fmtpRegex.containsMatchIn(sdp) -> sdp.replace(fmtpRegex) { match ->
                    val existing = match.value.substringAfter(' ').trim()
                    if (existing.contains("usedtx")) {
                        match.value
                    } else {
                        "a=fmtp:$payloadType $existing;$params"
                    }
                }
                else -> {
                    val rtpLine = "a=rtpmap:$payloadType opus/48000/2"
                    sdp.replace(rtpLine, "$rtpLine\r\n$fmtpLine")
                }
            }
        } catch (t: Throwable) {
            sdp
        }
    }

    private fun acquireAudioFocusOnce() {
        val am = audioManager ?: return
        if (audioFocusRequest != null || audioFocusHeld) return
        runCatching {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    .build()
                audioFocusRequest = request
                audioFocusHeld = am.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                audioFocusHeld = am.requestAudioFocus(
                    audioFocusListener,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN,
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
            applyRouting(speakerOn)
        }
    }

    private fun releaseAudioFocusIfLast() {
        if (peers.isNotEmpty()) return
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(audioFocusListener)
            }
            audioFocusHeld = false
            am.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun applyRouting(speakerOn: Boolean) {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = am.availableCommunicationDevices
                val target = if (speakerOn) {
                    devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                } else {
                    devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                }
                if (target != null) {
                    am.setCommunicationDevice(target)
                }
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = speakerOn
            }
        }
    }

    private fun applyCurrentRouting() {
        applyRouting(speakerOn)
    }

    private fun registerSystemCallbacks() {
        val am = audioManager ?: return
        runCatching {
            appContext.registerReceiver(
                becomingNoisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            )
        }
        runCatching { am.registerAudioDeviceCallback(deviceCallback, mainHandler) }
    }

    private fun unregisterSystemCallbacks() {
        val am = audioManager ?: return
        runCatching { appContext.unregisterReceiver(becomingNoisyReceiver) }
        runCatching { am.unregisterAudioDeviceCallback(deviceCallback) }
    }

    // ------------------------------------------------------------------ stats polling

    private val statsRunnable = object : Runnable {
        override fun run() {
            if (released.get() || peers.isEmpty()) return
            var worst: WatchTogetherRttBucket = WatchTogetherRttBucket.UNKNOWN
            peers.entries.forEach { (memberId, holder) ->
                runCatching {
                    holder.peerConnection.getStats { report: RTCStatsReport ->
                        var speaking = false
                        var rttMs: Double? = null
                        report.statsMap.values.forEach { stats ->
                            when (stats.type) {
                                "inbound-rtp", "media-source" -> {
                                    val level = stats.members["audioLevel"] as? Double
                                    if (level != null && level >= SPEAKING_AUDIO_LEVEL) speaking = true
                                }
                                "candidate-pair" -> {
                                    val state = stats.members["state"] as? String
                                    val rtt = stats.members["currentRoundTripTime"] as? Double
                                    if (state == "succeeded" && rtt != null) {
                                        rttMs = (rttMs ?: 0.0).coerceAtLeast(rtt)
                                    }
                                }
                            }
                        }
                        listener.onSpeakingChanged(memberId, speaking)
                        rttMs?.let { ms ->
                            val bucket = when {
                                ms < RTT_GOOD_MS -> WatchTogetherRttBucket.GOOD
                                ms < RTT_OK_MS -> WatchTogetherRttBucket.OK
                                else -> WatchTogetherRttBucket.POOR
                            }
                            if (bucket.ordinal > worst.ordinal || worst == WatchTogetherRttBucket.UNKNOWN) {
                                worst = bucket
                            }
                        }
                    }
                }
            }
            if (worst != WatchTogetherRttBucket.UNKNOWN) {
                listener.onRttChanged(worst)
            }
            handler.postDelayed(this, STATS_INTERVAL_MS)
        }
    }

    private fun startStatsPolling() {
        if (statsPollingStarted) return
        statsPollingStarted = true
        handler.postDelayed(statsRunnable, STATS_INTERVAL_MS)
    }

    private fun stopStatsPolling() {
        if (!statsPollingStarted) return
        statsPollingStarted = false
        handler.removeCallbacks(statsRunnable)
    }

    // ------------------------------------------------------------------ negotiation watchdog

    /**
     * Self-healing for the mesh: the impolite side re-offers while its peer never reached
     * CONNECTED. This covers the "other member joined voice after our offer was sent" case —
     * without it, a lost first offer leaves BOTH sides stuck in CONNECTING forever.
     * The polite side stays silent (avoids glare); candidates/answers flow as usual.
     */
    private fun scheduleNegotiationKick(memberId: String) {
        handler.postDelayed({ kickNegotiation(memberId) }, NEGOTIATION_KICK_DELAY_MS)
    }

    private fun kickNegotiation(memberId: String) {
        if (released.get()) return
        val holder = peers[memberId] ?: return
        if (holder.everConnected || holder.remoteDescriptionSet) return
        if (holder.polite) return
        if (holder.negotiationKicks >= MAX_NEGOTIATION_KICKS) return
        holder.negotiationKicks += 1
        if (holder.pendingLocalOffer) {
            // A previous offer was never answered: roll it back, then offer fresh.
            holder.peerConnection.setLocalDescription(
                object : SdpObserverAdapter() {
                    override fun onSetSuccess() {
                        holder.pendingLocalOffer = false
                        runOnVoiceThread { createAndSendOffer(memberId, holder) }
                    }
                },
                SessionDescription(SessionDescription.Type.ROLLBACK, ""),
            )
        } else {
            createAndSendOffer(memberId, holder)
        }
        scheduleNegotiationKick(memberId)
    }

    // ------------------------------------------------------------------ PeerConnection observer

    private inner class PeerObserver(
        private val memberId: String,
    ) : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit

        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
            when (state) {
                PeerConnection.IceConnectionState.CONNECTED,
                PeerConnection.IceConnectionState.COMPLETED,
                -> {
                    peers[memberId]?.everConnected = true
                    listener.onPeerLinkChanged(memberId, WatchTogetherVoicePeerLink.CONNECTED)
                }
                PeerConnection.IceConnectionState.FAILED,
                PeerConnection.IceConnectionState.CLOSED,
                -> listener.onPeerLinkChanged(memberId, WatchTogetherVoicePeerLink.FAILED)
                PeerConnection.IceConnectionState.DISCONNECTED ->
                    listener.onPeerLinkChanged(memberId, WatchTogetherVoicePeerLink.CONNECTING)
                else -> Unit
            }
        }

        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit

        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit

        override fun onIceCandidate(candidate: IceCandidate) {
            sendSignal(memberId, signalJson(KIND_ICE, candidate = candidate))
        }

        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit

        override fun onAddStream(stream: MediaStream) = Unit

        override fun onRemoveStream(stream: MediaStream) = Unit

        override fun onDataChannel(channel: DataChannel) = Unit

        override fun onRenegotiationNeeded() {
            // Always defer: this can be invoked synchronously while createPeer is still on the
            // stack, before the holder is visible to peers[memberId] lookups.
            handler.post {
                runCatching {
                    val holder = peers[memberId] ?: return@runCatching
                    // Deterministic glare handling: only the impolite side initiates offers.
                    if (!holder.polite && !holder.pendingLocalOffer) {
                        createAndSendOffer(memberId, holder)
                    }
                }
            }
        }

        override fun onTrack(transceiver: org.webrtc.RtpTransceiver) = Unit
    }

    private open class SdpObserverAdapter : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }

    private var audioFocusHeld: Boolean = false
    private var statsPollingStarted: Boolean = false

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { }

    companion object {
        const val DEFAULT_STUN_URL = "stun:stun.l.google.com:19302"
        const val OPUS_FMTP_PARAMS =
            "stereo=0;usedtx=1;maxaveragebitrate=32000;maxplaybackrate=48000"
        const val SPEAKING_AUDIO_LEVEL = 0.05
        const val RTT_GOOD_MS = 150.0
        const val RTT_OK_MS = 400.0
        const val STATS_INTERVAL_MS = 500L
        const val NEGOTIATION_KICK_DELAY_MS = 8_000L
        const val MAX_NEGOTIATION_KICKS = 5
        const val KEY_KIND = "kind"
        const val KEY_SDP = "sdp"
        const val KEY_CANDIDATE = "candidate"
        const val KIND_OFFER = "offer"
        const val KIND_ANSWER = "answer"
        const val KIND_ICE = "ice"

        @Volatile
        private var globalFactoryInitialized: Boolean = false
    }
}
