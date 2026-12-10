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
- **Zero PII / zero history**: Client persists only last nickname (<=24 chars), relay URL, and join code in `SharedPreferences`. Relay holds only in-memory `hostId` and member map, drops empty rooms immediately, and logs no message content.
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

Then configure your Android client (or tap **Relay server** in the Watch Together sheet) to point to `wss://your-domain.example/ws` (or update `WatchTogetherClient.DEFAULT_RELAY_URL` before release builds).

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
