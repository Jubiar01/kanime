# Watch Together — Architecture, Protocol & Operations Guide

AnimeKiri Watch Together lets 2–8 viewers watch the same anime episode in tight synchronization without accounts, databases, or sharing short-lived stream URLs. Each device resolves video streams locally via its own source plugin while syncing only lightweight playback metadata through a dumb WebSocket relay.

---

## 1. Protocol Table (`v: 1`)

Envelope structure:

```json
{ "v": 1, "type": "<type>", "from": "<memberId>", "ts": 1700000000000, "body": { ... } }
```

| Type | Direction | Body Fields | Notes & Validation |
|---|---|---|---|
| `join` | Client -> Relay | `{ code, nickname, memberId? }` | `code` is 6 chars from `23456789ABCDEFGHJKLMNPQRSTUVWXYZ` (no `0/O/1/I`) or empty to allocate; `nickname` sanitized & capped to 24 chars. |
| `room-joined` | Relay -> Client | `{ code, memberId, hostId, members[] }` | Sent to joining/reconnecting client with assigned `memberId`, current `hostId`, and ordered `members[]`. |
| `room-full` | Relay -> Client | `{ code, maxMembers }` | Returned if room already has 8 members. |
| `room-state` | Relay -> Room | `{ members[], hostId }` | Broadcast on join, leave, disconnect, or host migration. |
| `host-state` | Host -> Room | `{ animeId, episodeNumber, positionMs, playing, speed }` | Broadcast every 2s and immediately on any host state change. `positionMs` clamped `0..86_400_000`; `speed` clamped `0.25..4.0`. |
| `intent-play` | Member -> Room | `{}` | Hard play event. Host mutates state, applies, and broadcasts `intent-play` + `host-state`. Followers apply only from `hostId`. |
| `intent-pause` | Member -> Room | `{}` | Hard pause event. Same host-authoritative flow as `intent-play`. |
| `intent-seek` | Member -> Room | `{ positionMs }` | Seek request/command (`0..86_400_000`). |
| `intent-episode` | Member -> Room | `{ animeId, episodeNumber }` | Episode switch (`1..100_000`). Each device re-resolves streams locally and enters catch-up window. |
| `reaction` | Member -> Room | `{ emoji }` | Must be in fixed 6-emoji set (`🔥`, `😂`, `😭`, `😮`, `❤️`, `👏`). |
| `buffering` | Follower -> Room | `{ isBuffering }` | Status notification only (no flow-control pause in v1). |
| `leave` | Client -> Relay | `{}` | Clean exit; immediately removes member and triggers host promotion if host left. |
| `chat` | Member -> Room | `{ text }` | **v1.5.** 1–500 chars after control-char strip; relay trims to 500 server-side. Sender nickname is attached locally from room state — never on the wire. Nothing is persisted. |
| `voice-signal` | Member -> Member | `{ to, payload }` | **v1.5.** Always directed (`to` = target memberId). `payload` is opaque WebRTC signaling JSON (offer/answer/ICE), passed through unmodified. Unknown/dead targets are dropped by the relay, never broadcast. |
| `voice-state` | Member -> Room or Member | `{ micMuted, inVoice?, invite? }` | The first caller sets `invite: true`. Other participants announce presence without inviting again. Leaving voice sends `inVoice: false`. Legacy mic-only updates count as presence. |
| `episode-request` | Follower -> Host | `{ animeId, episodeNumber, to }` | **v1.5.** Directed via `body.to` = hostId. `animeId` ≤128 chars, `episodeNumber` 1..100 000. |
| `episode-request-result` | Host -> Requester | `{ approved, animeId, episodeNumber, to }` | **v1.5.** Directed back to the requester. Approval reuses the existing `intent-episode` path — no new sync logic. |

`room-joined` additionally carries `turnConfig: { urls[], username, credential }` when the relay
is deployed with the `TURN_*` env vars (see §5.1); the field is **entirely omitted** otherwise
(clients then fall back to STUN-only).

Unknown `type` values and extra fields are silently ignored for forward compatibility.

---

## 2. Session State Diagram

```
  Idle
   │  createRoom() / joinRoom()
   ▼
  Joining ───────(room-full / error)───────┐
   │  room-joined                          │
   ▼                                       ▼
  Active(roomState) ◀────(room-joined)── Reconnecting
   │  ▲     │                              ▲
   │  │     └─── socket drop (backoff) ────┘
   │  └── host disconnect >10s: promote earliest-joined member
   │
   │  leaveRoom() / fatal error
   ▼
  Closed ──▶ Idle
```

---

## 3. Monotonic Drift Algorithm (`WatchTogetherClock`)

1. **Anchor-on-receive**: Wall clocks are never compared across devices. On receiving `host-state`, the follower records `(anchorPositionMs = positionMs, anchorElapsedMs = elapsedRealtime(), anchorPlaying = playing, anchorSpeed = speed)`.
2. **Local extrapolation** (evaluated every 500ms while active):
   - If playing: `expected = anchorPositionMs + (nowElapsed - anchorElapsedMs) * anchorSpeed`
   - If paused: `expected = anchorPositionMs`
   - `drift = expected - actualPositionMs`
3. **Correction bands**:
   - `|drift| < 100ms`: no action (if already nudging, holds nudge until `|drift| < 50ms`, then restores exact `anchorSpeed`).
   - `100ms <= |drift| <= 400ms` (while playing): smooth playback rate nudge (`anchorSpeed * 1.03` if behind, `anchorSpeed * 0.97` if ahead), restoring exact `anchorSpeed` once `|drift| < 50ms`.
   - `|drift| > 400ms`: corrective `seekTo(expected)` debounced to at most once every 2s.
4. **Safety suppressions**:
   - Never nudges or seeks while `Player.STATE_BUFFERING` or while the user is actively scrubbing the seek bar.
   - **Catch-up window**: On `intent-episode`, drift correction is suspended for up to 10s until the follower begins playing (`buffering { isBuffering: false }`).

---

## 4. Security, Privacy & Limits

- **Max members per room**: 8
- **Max message size**: 64 KB
- **Connection rate limit**: 30 messages/sec per socket
- **Room creation throttle**: 10 rooms/minute per IP
- **Alphabet**: `23456789ABCDEFGHJKLMNPQRSTUVWXYZ` (excludes `0`, `O`, `1`, `I`)
- **Local preferences** include nickname, relay URL, join code, push-to-talk mode and the two volume levels. The relay keeps room membership in memory and logs no message content.
- **No stream URLs**: Short-lived plugin stream URLs stay strictly local to each device.

---

## 5. Relay Deployment (Any VPS via systemd or pm2)

Prerequisites: Node.js 20+ and a TLS reverse proxy (Caddy/Nginx) terminating `wss://`.

```bash
cd server
npm install --omit=dev
```

### Option A: `systemd`
Create `/etc/systemd/system/animekiri-relay.service`:

```ini
[Unit]
Description=AnimeKiri Watch Together WebSocket Relay
After=network.target

[Service]
Type=simple
WorkingDirectory=/opt/animekiri/server
Environment=PORT=8080
Environment=HOST=127.0.0.1
ExecStart=/usr/bin/node /opt/animekiri/server/server.js
Restart=always
RestartSec=3

[Install]
WantedBy=multi-user.target
```

Enable & start: `sudo systemctl enable --now animekiri-relay`

### Option B: `pm2`
```bash
PORT=8080 HOST=127.0.0.1 pm2 start server.js --name animekiri-relay
pm2 save
```

### Option C: Render (managed, zero-config code changes)

Deploy as a Render **Web Service** — the repo ships a `render.yaml` Blueprint. See
`server/README.md` ("Deploy to Render") for the dashboard steps, the required
`TRUST_PROXY=1` / `NODE_VERSION=20` env vars, and the caveats (single instance, TURN must be
external because Render exposes no UDP, free plan spin-down). Clients then connect to
`wss://<your-service>.onrender.com`.

Then configure your Android client (or tap **Relay server** in the Watch Together sheet) to point to `wss://your-domain.example/ws` (or update `WatchTogetherClient.DEFAULT_RELAY_URL` before release builds).

### 5.1 TURN (v1.5 voice, optional but recommended)

Voice is a P2P WebRTC audio mesh. On symmetric-NAT/cellular networks, STUN alone cannot punch a
path — deploy coturn on the same VPS and hand the credentials to the relay via env vars. The relay
injects them into every `room-joined` response as `turnConfig`; clients use them for ICE and fall
back to STUN-only when absent.

Install coturn:

```bash
sudo apt install coturn
# /etc/turnserver.conf
listening-port=3478
tls-listening-port=5349
fingerprint
lt-cred-mech
user=watchparty:CHANGE_ME_STRONG_PASSWORD
realm=your-domain.example
# Behind a NAT'd VPS, advertise the public IP:
external-ip=203.0.113.10
```

```bash
sudo systemctl enable --now coturn
```

Then export the three variables for the relay (systemd: add `Environment=` lines; pm2: prefix the
start command):

| Env var | Meaning |
|---|---|
| `TURN_URLS` | Comma-separated turn/turns URLs, e.g. `turn:your-domain.example:3478?transport=udp,turns:your-domain.example:5349?transport=tcp` |
| `TURN_USERNAME` | TURN credential username (e.g. `watchparty`) |
| `TURN_CREDENTIAL` | TURN password |

Privacy: TURN credentials are shared room-scoped, ephemeral in memory only, and the relay logs
nothing. For production hardening, rotate `TURN_CREDENTIAL` or switch coturn to `use-auth-secret`
with HMAC time-limited credentials and put the derived user/credential in the same env vars.

Directed routing (v1.5): any envelope whose body contains a string `to` matching another member id
in the room is delivered ONLY to that member (used by `voice-signal` and `episode-request`);
targets that are missing or disconnected are dropped silently — directed traffic is never
broadcast. Bodies without `to` broadcast room-wide exactly as in v1.

Chat guard (v1.5): `chat` bodies are control-char-stripped and trimmed to 500 chars server-side;
texts that are empty after stripping are dropped.

---

## 6. Manual Two-Device QA Script

1. **Setup**: Start `server/server.js` on a reachable host (or `ws://10.0.2.2:8080/ws` for emulator + LAN IP for phone). Start playing Episode 1 on both devices.
2. **Join mid-episode**:
   - Device A seeks to `05:00`, opens **Player Settings -> Watch Together** (or inline pill) -> **Create Watch Party**. Note the 6-char code.
   - Device B opens **Watch Together -> Join Room**, enters the code -> **Join Watch Party**.
   - **Expect**: Device B appears in presence chips, snackbar confirms join, Device B automatically seeks to `~05:00` and syncs within ~1s.
3. **Host pause / resume**:
   - Device A pauses video -> **Expect**: Device B pauses immediately; resumes on Device A -> Device B resumes in sync.
4. **Follower seek**:
   - Device B drags seek bar to `08:30` -> **Expect**: `intent-seek` routes through Device A (host), both devices jump to `08:30`, and no feedback loop or jitter occurs.
5. **Reactions**:
   - Tap the reaction button on Device B and send `🔥` -> **Expect**: Emoji floats up and fades over 2s on both devices without blocking video controls.
6. **10s network drop & reconnect**:
   - Toggle Airplane Mode ON on Device B for 10s, then OFF.
   - **Expect**: Device B shows `Reconnecting` status without crashing ExoPlayer, automatically rejoins on network return, and seeks/re-anchors to Device A's live position.
7. **Host leaves / host migration**:
   - Force-close Device A (or drop Device A's network for >10s) while Device B and Device C are watching.
   - **Expect**: After 10s, earliest-joined follower (Device B) receives `"You are now the host"` snackbar, gets the host crown, and immediately broadcasts `host-state` to keep Device C synced.
8. **Episode switch**:
   - Host taps **Next** (or lets episode end trigger Auto-Play Next).
   - **Expect**: Both devices switch to Episode 2, resolve streams locally on their own plugins, wait through the catch-up window while loading, and play together from `00:00`.

### v1.5 additions (repeat steps 1–8 setup)

9. **Chat both ways**: Open the room panel, toggle the chat bubble, send "hello" from Device B -> **Expect**: bubble appears on both devices with nickname + relative time; reactions land as compact inline rows.
10. **Unread badge**: Collapse the chat on Device A, send 3 messages from Device B -> **Expect**: red badge with `3` on the presence pill (video HUD) and the chat toggle; opening the panel clears it.
11. **Voice invitation** — Tap **Connect audio** on Device B. After the microphone permission decision, Device A should see the caller name and **Join voice**. Dismiss the invitation or wait 30 seconds. Check that no microphone permission prompt appears on A until A chooses to join. A can still join through the room panel. Check that mute changes and reconnects do not invite again.
12. **Voice and playback** — Open **Watch Together → Room → Volume on this device**. Set **Anime volume** to 60% and **Voice chat volume** to 25%. Mute each by sliding it to 0% and verify the other remains audible. Mic mute, push-to-talk, and reconnecting should preserve both levels. Verify listen-only playback with mic permission denied. Leaving the room restores normal anime playback volume. Rejoin to check the saved levels, then tap **Reset** to restore both to 100%.
13. **Echo and routing** — Use two devices in separate rooms. Try headphones, earpiece and speaker, then unplug headphones while talking. Check for an audible repeat of your own voice and for episode audio leaking through the other microphone. Close the room panel and confirm the call continues.
14. **One side on cellular + TURN**: Put Device B on cellular with the relay deployed behind `TURN_*` env vars -> **Expect**: `room-joined` carries `turnConfig`, voice connects through the relayed candidate; the room-panel dot reflects the RTT bucket (no numbers shown).
15. **Host migration while voice active**: Force-close Device A's app during a call -> **Expect**: earliest-joined member becomes host; voice peers are untouched (topology is membership-based, not host-based), chat/reactions continue.
16. **Network drop 10s during voice**: Toggle Airplane Mode on Device B for 10s -> **Expect**: on reconnect, peers are rebuilt from the fresh room-state and `voice-state` is re-sent; mic chips recover on both sides.
17. **Episode-request approve flow**: Device B (follower) taps **Request this episode** -> **Expect**: Device A shows a non-blocking chip "Rin wants EP n" with Approve/Dismiss; Approve switches the party via the normal episode path; Device B gets an "approved" toast. Dismiss shows a "dismissed" toast.
18. **Just watching** — Enabling this mode leaves voice and hides chat, incoming reactions and invitations. Restoring the controls requires another explicit tap to rejoin voice.
19. **Background grace**: With voice active, background the app on Device B >30s -> **Expect**: peer connections close and focus is released (no foreground service in v1.5); sync/chat continue; returning within 30s keeps the call alive.
20. **Sync regression**: While voice is active on both devices, run steps 3–4 (pause/resume + follower seek) -> **Expect**: drift behavior identical to voice-off (host pause/pause, ≤400ms nudge band, >400ms debounced seek).
