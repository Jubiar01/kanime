# TASK: Watch Together v1.5 — add text chat + P2P voice to AnimeKiri's existing Watch Together

You are a senior Android engineer ENHANCING an existing, working Watch Together
feature. Do not restructure or rewrite v1. All additions are additive and must
not regress the existing realtime sync. If you have repo access, work directly
in it; otherwise output complete file-by-file code. First output the list of
files you will create/modify, then implement.

## VERIFIED CURRENT STATE (v1 works in production testing — build on it)
- App: AnimeKiri, package `com.kanime.app`, Kotlin, Jetpack Compose + Material3,
  minSdk 24, compileSdk 37, JVM 11, R8 release builds.
- Relay: `server/server.js` (Node 20, `ws` package, ES modules). JSON envelope
  { v: 1, type, from, ts, body }. It currently BROADCASTS every message to all
  other room members verbatim, keeps only in-memory membership, enforces
  8 members/room, 64 KB payload, 30 msg/s/connection, no persistence, no logs.
- Client: `app/src/main/java/com/kanime/app/data/watchtogether/` —
  WatchTogetherMessages.kt (org.json encode/decode), WatchTogetherClient.kt
  (OkHttp WebSocket + reconnect), WatchTogetherSession.kt (state machine,
  host migration), WatchTogetherClock.kt (drift correction), WatchTogetherController.kt,
  WatchTogetherPrefsStore.kt (SharedPreferences pattern).
- UI: `app/src/main/java/com/kanime/app/ui/player/WatchTogetherUi.kt` (bottom
  sheet: create/join, relay URL field, presence chips, 6-emoji reactions),
  integrated into PlayerDialog.kt (~line 5099) and the landscape player.
- Sync model (DO NOT CHANGE): host-authoritative. host-state broadcast every 2s;
  intent-play/pause/seek/episode applied by followers; drift <100ms ignore,
  100–400ms speed-nudge, >400ms debounced seek. Episode identity = anime.id +
  episodeNumber. Streams resolved per-device via plugins; never shared.
- Persistence convention: object stores with org.json, no Room, no Gson, no DI.
- Relay is deployed behind pm2 on a VPS; app connects via `wss://`.

## SCOPE v1.5
1. TEXT CHAT inside the watch party.
2. P2P VOICE (WebRTC audio-only mesh) for room members.
3. Directed relay routing + TURN config injection.
4. Speaking indicators, mic controls, episode-change requests, DND mode.

OUT OF SCOPE (do not build): webcam/video sharing, chat history or any server
persistence, E2E-encrypted chat, rooms >8, SFU servers, voice while app is
backgrounded (see Backgrounding rule).

## 1. RELAY CHANGES (server/server.js — keep it dumb and stateless)
- Directed routing: if envelope.body has a string `to` matching another member
  id in the room, send ONLY to that member (same envelope, `from` rewritten to
  sender's memberId as today). No `to` -> broadcast as today. Backward compatible.
- TURN injection: relay reads optional env vars TURN_URLS (comma-separated),
  TURN_USERNAME, TURN_CREDENTIAL. On room-joined responses, include
  `turnConfig: { urls: [...], username, credential }` in the body when set;
  omit the field entirely when unset (client then uses STUN-only). Still no
  logging, no persistence, no interpretation of other message bodies.
- Add chat-specific guard: reject `chat` bodies where text length > 500 after
  stripping control chars (server-side trim to 500 is fine).
- Update server/smoke-test.mjs: verify directed routing (A sends to B, C must
  NOT receive) and turnConfig injection when env vars are set.

## 2. PROTOCOL ADDITIONS (same v:1 envelope; receivers MUST ignore unknown types)
- chat { text }                       — relayed to all; client attaches sender
                                        nickname locally from room-state
- voice-signal { to, payload }        — WebRTC signaling (offer/answer/ICE),
                                        always directed; payload is opaque JSON
                                        passed through unmodified
- voice-state { micMuted }            — presence of mic state for UI chips
- episode-request { animeId, episodeNumber } — follower -> host (directed to host)
- episode-request-result { approved, animeId, episodeNumber } — host -> requester
- turnConfig arrives inside room-joined body (see relay).
Validate on receive: chat text 1..500 chars, control chars stripped; ignore
malformed/unknown silently. Never execute string content.

## 3. CHAT (client)
- `data/watchtogether/WatchTogetherChat.kt`: in-memory StateFlow list (cap 200,
  FIFO trim), send() with validation, per-message local id (UUID) + received
  timestamp. NOTHING persisted to disk (match privacy posture).
- UI in WatchTogetherUi.kt: collapsible chat panel over/under the player
  (landscape: side panel; portrait: bottom sheet section). Input with 500-char
  counter, send button, message bubbles with nickname + relative time. Reactions
  (existing) also appear inline in the chat stream as compact rows.
- Collapsed state shows an unread-count badge on the existing presence row chip.
- Optional "just watching" (DND) toggle: hides chat panel + voice UI, mutes
  incoming reactions; one tap to restore.

## 4. VOICE (client — WebRTC audio mesh)
- Dependency: `io.getstream:stream-webrtc-android` (maintained WebRTC
  binding; pin the latest stable). This is the ONLY new dependency allowed.
- `data/watchtogether/voice/WatchTogetherVoiceEngine.kt`: for each other room
  member, one audio-only RTCPeerConnection (mesh; N-1 peers max 7).
  - Signaling over the existing WatchTogetherClient WebSocket using voice-signal
    (perfect negotiation pattern; politeness resolved by memberId comparison,
    deterministic and collision-free).
  - ICE: from turnConfig when present, else STUN only
    (stun:stun.l.google.com:19302). Handle ICE failure -> retry once -> mark
    peer "unavailable" in UI, never crash.
  - Audio: Opus, mono, ~32 kbps, DTX on; hardware AEC/NS via
    JavaAudioDeviceModule defaults when available.
  - Directed mesh changes: member joined -> create peer; member left -> close
    its peer; host migration does NOT affect voice topology.
- ANDROID AUDIO TRAPS (must be handled explicitly, this is the hard part):
  - Audio focus war: while voice is active, the ExoPlayer instance must stop
    handling audio focus: setAudioAttributes(existing, /*handleAudioFocus=*/ false)
    and restore the previous setting when voice ends. Voice track uses
    USAGE_VOICE_COMMUNICATION attributes. Never let the video pause/duck the call.
  - Routing: use AudioManager.setCommunicationDevice() for speaker/earpiece, plus
    a speaker toggle button; handle wired/BT headset changes
    (AUDIO_BECOMING_NOISY, registerAudioDeviceCallback) without dropping peers.
  - RECORD_AUDIO runtime permission: request ONLY when the user enables their
    mic first time; denied -> join as listen-only with a clear hint, room still works.
  - Backgrounding rule: when the player UI leaves the foreground, close all peer
    connections and release audio focus after a 30s grace timer (no foreground
    service in this version). Sync/chat continue independently.
- Mic UX: open-mic toggle (default) or push-to-talk (setting, persisted in
  WatchTogetherPrefsStore); self-mute chip; per-member mic state from voice-state;
  SPEAKING indicator via WebRTC audioLevel stats polled ~500ms -> animated ring
  on presence chips; "connect audio" button per room join (voice is opt-in per
  session, never auto-join).

## 5. EPISODE-CHANGE REQUESTS
- Follower tap on "request episode" -> episode-request directed to host.
- Host gets a non-blocking chip "X wants EP n" with Approve/Dismiss; Approve
  reuses the EXISTING intent-episode path (no new sync logic).
- Result toast via existing KanimeSnackbar.

## 6. QUALITY & MISC
- Small connection indicator in room panel: WebSocket state + worst peer
  RTT bucket (good/ok/poor) from WebRTC getStats; no numbers in UI, icon only.
- Voice + chat + reactions all survive host migration and reconnects: on
  reconnect, re-send voice-state, rebuild peers via new room-state.

## CONSTRAINTS
- Kotlin + Compose + Material3, match existing conventions exactly (org.json,
  StateFlow, object stores, coroutines; no Hilt, no Room, no Gson).
- ONLY new dependency: stream-webrtc-android. No Firebase, no SFU SDKs.
- Player files: surgical diffs only. Do not touch WatchTogetherClock.kt sync
  math, WatchHistoryStore, or the plugin system.
- Privacy: no chat/voice data persisted anywhere (client or server), no logs.
- Proguard: keep rules needed for WebRTC SDK; verify release build passes.
- Strings via resources consistent with existing watch_together_* strings.

## TESTING
- Unit (JUnit4/Robolectric): chat validation/trims/FIFO cap; protocol
  encode/decode roundtrip + malformed rejection for every new type; voice
  state machine (permission states, PTT vs open-mic, background grace timer,
  peer add/remove on room-state changes, reconnect rebuild) with faked engine.
- Relay smoke test: directed routing + turnConfig injection + chat guard.
- Manual QA script in README-WATCH-TOGETHER.md (two devices): chat both ways,
  unread badge, voice join/leave, PTT, speaker toggle, one side on cellular +
  TURN, host migration while voice active, headphone unplug, network drop 10s,
  episode-request approve flow, DND mode, sync regression (pause/seek drift
  unchanged while voice active).

## DELIVERABLES
1. Updated server/server.js + smoke-test + README section (incl. coturn install
   snippet for the VPS and the three TURN_* env vars).
2. Client: new voice package + chat store; updated messages/client/session;
   WatchTogetherUi chat panel, voice controls, indicators; PlayerDialog hooks.
3. Unit tests + updated README-WATCH-TOGETHER.md (new protocol table rows).
4. Build passes: :app:assembleRelease and :kanikoto-plugin (no regressions).

Start with the file list, then implement, then run the unit tests.