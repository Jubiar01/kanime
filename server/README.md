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

Health endpoint: `GET /health` returns `200 {"ok":true}`.

## Smoke Test

```bash
cd server
npm test
```

`smoke-test.mjs` starts an ephemeral server on `127.0.0.1`, connects two WebSocket clients, forms a room, verifies verbatim message relay, and verifies room cleanup when empty.

## Limits & Privacy
- In-memory only: rooms hold only `hostId` and active member slots, and are dropped immediately when empty.
- No persistence and no request/message logging.
- Enforces max **8 members/room**, **64 KB/message**, **30 messages/sec/connection**, and per-IP room creation throttling.
