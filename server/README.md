# AnimeKiri Watch Together Relay

Minimal, stateless-body in-memory WebSocket relay for AnimeKiri Watch Together rooms.

## Requirements
- Node.js 20+

## Quick Start

```bash
cd server
npm install
npm start
```

Environment variables:
- `PORT` (default `8080`)
- `HOST` (default `0.0.0.0`)
- `TRUST_PROXY` (optional) — set to `1`/`true` when the relay runs behind a reverse proxy that overwrites `X-Forwarded-For` (Render, nginx, Caddy). Keys the per-IP room-creation throttle on the first forwarded hop instead of the proxy's socket IP. **Never enable it on a directly exposed relay** — clients could spoof the header to bypass the throttle.
- `TURN_URLS` (optional, comma-separated) — when set, every `room-joined` response includes `turnConfig: { urls, username, credential }` for the v1.5 P2P voice mesh; when unset the field is omitted entirely and clients use STUN-only.
- `TURN_USERNAME` (optional) — TURN credential username.
- `TURN_CREDENTIAL` (optional) — TURN credential password.

## Deploy to Render

The relay runs on Render as a **Web Service** with no further code changes: it already binds
`0.0.0.0:$PORT`, serves the `GET /health` probe Render expects, accepts WebSocket upgrades on any
path, and exits cleanly on Render's `SIGTERM` during deploys. TLS terminates at Render's edge, so
clients connect via `wss://<service-name>.onrender.com`.

**Blueprint (recommended):** the repo ships `render.yaml` — Render dashboard → *New + → Blueprint*
→ pick the repo → review env vars → *Apply*. **Dashboard:** *New + → Web Service* → connect the
repo → Root Directory `server`, Build Command `npm ci --omit=dev`, Start Command `npm start`,
Health Check Path `/health`, Instance Type **Starter**.

Set these env vars in Render:

| Env var | Value | Why |
|---|---|---|
| `NODE_VERSION` | `20` | Matches `engines` and local testing. |
| `TRUST_PROXY` | `1` | Without it, every client appears as Render's proxy IP and the 10-rooms/min per-IP throttle collapses into one global cap that throttles real users. |
| `TURN_URLS` / `TURN_USERNAME` / `TURN_CREDENTIAL` | optional | Injected into `room-joined` as `turnConfig`. **Render web services expose no UDP and no raw TCP**, so coturn cannot run beside the relay — point these at an external TURN server (your VPS, or a managed TURN provider). Omit for STUN-only voice. |

Operational caveats:

- **Single instance only.** Rooms are in-memory per process; autoscaling would place members of
  the same room on different instances. Do not enable it.
- **Deploys and restarts drop all rooms** (no persistence, by design).
- **Free plan**: spins down after ~15 minutes without inbound requests, cold starts take tens of
  seconds, and bandwidth is capped — poor fit for a relay that should be instantly joinable. Use
  **Starter** for production.
- The Android client pings the socket every 20 s (`WatchTogetherClient`), which keeps connections
  alive through Render's idle-timeout proxies.
- Point the Android app at the service: update `WatchTogetherClient.DEFAULT_RELAY_URL` (or the
  in-app *Relay server* field) to `wss://<your-service>.onrender.com`.

Example:

```bash
TURN_URLS="turn:your-domain.example:3478?transport=udp,turns:your-domain.example:5349?transport=tcp" \
TURN_USERNAME=watchparty \
TURN_CREDENTIAL=CHANGE_ME \
PORT=8080 pm2 start server.js --name animekiri-relay
```

See the coturn install snippet in the root `README-WATCH-TOGETHER.md` (§5.1).

Health endpoint: `GET /health` returns `200 {"ok":true}`.

## Routing (v1.5)

- Broadcast (v1 behavior): any message whose body has no `to` field is relayed verbatim to all other room members.
- Directed routing: if the body has a string `to` matching another member id in the room, the message is delivered ONLY to that member (`from` rewritten to the sender's memberId as always). Missing or disconnected targets are dropped silently — directed traffic is never broadcast. Backward compatible: `voice-signal` and `episode-request` rely on this.

## Chat guard (v1.5)

- `chat` bodies: control characters are stripped and `text` is trimmed to 500 chars before relay.
- Text that is empty after stripping is dropped (no relay, no error).

## Smoke Test

```bash
cd server
npm test
```

`smoke-test.mjs` starts an ephemeral server on `127.0.0.1` and verifies: room formation, verbatim
broadcast relay, directed routing (A -> B with C seeing nothing; unknown target dropped), the chat
guard (control chars stripped, 600-char input trimmed to 500, control-only input dropped),
`turnConfig` injection when TURN options are configured (and its absence otherwise), the
room-creation throttle keyed on `X-Forwarded-For` when `TRUST_PROXY` is set and on the socket IP
when it is not, and room cleanup when empty.

## Limits & Privacy
- In-memory only: rooms hold only `hostId` and active member slots, and are dropped immediately when empty.
- No persistence and no request/message logging.
- Enforces max **8 members/room**, **64 KB/message**, **30 messages/sec/connection**, and per-IP room creation throttling.
