import http from 'node:http';
import crypto from 'node:crypto';
import { pathToFileURL } from 'node:url';
import { WebSocket, WebSocketServer } from 'ws';

const PROTOCOL_VERSION = 1;
const ROOM_CODE_ALPHABET = '23456789ABCDEFGHJKLMNPQRSTUVWXYZ';
const ROOM_CODE_LENGTH = 6;
const MAX_MEMBERS_PER_ROOM = 8;
const MAX_PAYLOAD_BYTES = 64 * 1024;
const MAX_MESSAGES_PER_SEC = 30;
const RATE_WINDOW_MS = 1000;
const ROOM_CREATE_WINDOW_MS = 60_000;
const MAX_ROOM_CREATES_PER_IP = 10;
const HOST_DISCONNECT_GRACE_MS = 10_000;
const MAX_NICKNAME_LENGTH = 24;

function generateRoomCode(rooms) {
  for (let attempt = 0; attempt < 32; attempt++) {
    let code = '';
    for (let i = 0; i < ROOM_CODE_LENGTH; i++) {
      code += ROOM_CODE_ALPHABET[crypto.randomInt(0, ROOM_CODE_ALPHABET.length)];
    }
    if (!rooms.has(code)) {
      return code;
    }
  }
  throw new Error('Unable to allocate unique room code');
}

function normalizeRoomCode(raw) {
  if (typeof raw !== 'string') return null;
  const normalized = raw.trim().toUpperCase();
  if (normalized.length !== ROOM_CODE_LENGTH) return null;
  for (let i = 0; i < normalized.length; i++) {
    if (!ROOM_CODE_ALPHABET.includes(normalized[i])) return null;
  }
  return normalized;
}

function sanitizeNickname(raw) {
  if (typeof raw !== 'string') return 'Guest';
  const cleaned = raw
    .replace(/[\u0000-\u001F\u007F]/g, '')
    .trim()
    .slice(0, MAX_NICKNAME_LENGTH);
  return cleaned.length > 0 ? cleaned : 'Guest';
}

function sanitizeMemberId(raw) {
  if (typeof raw !== 'string') return null;
  const trimmed = raw.trim();
  if (!/^[a-zA-Z0-9_-]{8,64}$/.test(trimmed)) return null;
  return trimmed;
}

function serializeMembers(room) {
  const list = [];
  for (const member of room.members.values()) {
    list.push({
      id: member.id,
      nickname: member.nickname,
      joinedAtMs: member.joinedAtMs,
      connected: member.connected,
    });
  }
  return list;
}

function sendEnvelope(ws, type, from, ts, body) {
  if (!ws || ws.readyState !== WebSocket.OPEN) return;
  ws.send(
    JSON.stringify({
      v: PROTOCOL_VERSION,
      type,
      from,
      ts,
      body,
    }),
  );
}

/**
 * Creates an in-memory Watch Together WebSocket relay server.
 * Nothing is persisted to disk and no room/message data is logged.
 */
export function createRelayServer(options = {}) {
  const maxMembersPerRoom = options.maxMembersPerRoom ?? MAX_MEMBERS_PER_ROOM;
  const maxPayloadBytes = options.maxPayloadBytes ?? MAX_PAYLOAD_BYTES;
  const maxMessagesPerSec = options.maxMessagesPerSec ?? MAX_MESSAGES_PER_SEC;
  const roomCreateWindowMs = options.roomCreateWindowMs ?? ROOM_CREATE_WINDOW_MS;
  const maxRoomCreatesPerIp = options.maxRoomCreatesPerIp ?? MAX_ROOM_CREATES_PER_IP;
  const hostDisconnectGraceMs = options.hostDisconnectGraceMs ?? HOST_DISCONNECT_GRACE_MS;
  const nowMs = options.nowMs ?? (() => Date.now());

  /** @type {Map<string, { code: string, hostId: string, members: Map<string, { id: string, nickname: string, joinedAtMs: number, connected: boolean, ws: WebSocket | null }>, hostGraceTimer: NodeJS.Timeout | null }>} */
  const rooms = new Map();
  /** @type {Map<string, number[]>} */
  const roomCreationsByIp = new Map();

  const httpServer = http.createServer((req, res) => {
    if (req.method === 'GET' && req.url === '/health') {
      res.writeHead(200, { 'content-type': 'application/json' });
      res.end('{"ok":true}');
      return;
    }
    res.writeHead(426, { 'content-type': 'text/plain' });
    res.end('WebSocket endpoint');
  });

  const wss = new WebSocketServer({
    server: httpServer,
    maxPayload: maxPayloadBytes,
  });

  function dropRoomIfEmpty(room) {
    let anyConnected = false;
    for (const m of room.members.values()) {
      if (m.connected) {
        anyConnected = true;
        break;
      }
    }
    if (room.members.size === 0 || !anyConnected) {
      if (room.hostGraceTimer) {
        clearTimeout(room.hostGraceTimer);
        room.hostGraceTimer = null;
      }
      rooms.delete(room.code);
      return true;
    }
    return false;
  }

  function broadcastRoomState(room, excludeMemberId = null) {
    const ts = nowMs();
    const body = {
      members: serializeMembers(room),
      hostId: room.hostId,
    };
    for (const member of room.members.values()) {
      if (member.id === excludeMemberId) continue;
      if (member.connected && member.ws) {
        sendEnvelope(member.ws, 'room-state', 'server', ts, body);
      }
    }
  }

  function promoteEarliestConnectedMember(room) {
    for (const member of room.members.values()) {
      if (member.connected) {
        room.hostId = member.id;
        return member.id;
      }
    }
    return null;
  }

  function removeMemberImmediate(session) {
    const { room, memberId } = session;
    if (!room || !memberId) return;
    session.room = null;
    session.memberId = null;

    const existing = room.members.get(memberId);
    if (!existing) return;

    const wasHost = room.hostId === memberId;
    if (wasHost && room.hostGraceTimer) {
      clearTimeout(room.hostGraceTimer);
      room.hostGraceTimer = null;
    }

    room.members.delete(memberId);
    if (dropRoomIfEmpty(room)) return;

    if (wasHost) {
      promoteEarliestConnectedMember(room);
    }
    broadcastRoomState(room);
  }

  function handleSocketDisconnect(session) {
    const { room, memberId } = session;
    if (!room || !memberId) return;
    session.room = null;
    session.memberId = null;

    const member = room.members.get(memberId);
    if (!member) return;

    const isHost = room.hostId === memberId;
    if (!isHost) {
      room.members.delete(memberId);
      if (!dropRoomIfEmpty(room)) {
        broadcastRoomState(room);
      }
      return;
    }

    member.connected = false;
    member.ws = null;

    if (dropRoomIfEmpty(room)) {
      return;
    }

    // Host disconnected unexpectedly: allow a 10s grace window to reconnect before migrating host.
    broadcastRoomState(room);
    if (room.hostGraceTimer) {
      clearTimeout(room.hostGraceTimer);
    }
    room.hostGraceTimer = setTimeout(() => {
      room.hostGraceTimer = null;
      const hostMember = room.members.get(memberId);
      if (!hostMember || hostMember.connected) return;
      room.members.delete(memberId);
      if (dropRoomIfEmpty(room)) return;
      promoteEarliestConnectedMember(room);
      broadcastRoomState(room);
    }, hostDisconnectGraceMs);
  }

  function checkRoomCreationAllowed(clientIp) {
    const now = nowMs();
    const cutoff = now - roomCreateWindowMs;
    const history = (roomCreationsByIp.get(clientIp) ?? []).filter((ts) => ts > cutoff);
    if (history.length >= maxRoomCreatesPerIp) {
      roomCreationsByIp.set(clientIp, history);
      return false;
    }
    history.push(now);
    roomCreationsByIp.set(clientIp, history);
    // Periodically prune stale IP keys to keep memory bounded.
    if (roomCreationsByIp.size > 1024) {
      for (const [ip, timestamps] of roomCreationsByIp.entries()) {
        if (timestamps.every((ts) => ts <= cutoff)) {
          roomCreationsByIp.delete(ip);
        }
      }
    }
    return true;
  }

  function isWithinRateLimit(session) {
    const now = nowMs();
    const cutoff = now - RATE_WINDOW_MS;
    while (session.msgTimestamps.length > 0 && session.msgTimestamps[0] <= cutoff) {
      session.msgTimestamps.shift();
    }
    if (session.msgTimestamps.length >= maxMessagesPerSec) {
      session.rateViolations += 1;
      return false;
    }
    session.msgTimestamps.push(now);
    session.rateViolations = 0;
    return true;
  }

  wss.on('connection', (ws, req) => {
    const clientIp = req.socket?.remoteAddress || 'unknown';
    const session = {
      ws,
      clientIp, 
      room: null,
      memberId: null,
      msgTimestamps: [],
      rateViolations: 0,
    };

    ws.on('message', (data, isBinary) => {
      if (isBinary) return;
      const byteLength = Buffer.isBuffer(data) ? data.byteLength : Buffer.byteLength(String(data), 'utf8');
      if (byteLength > maxPayloadBytes) {
        ws.close(1009, 'Payload too large');
        return;
      }

      if (!isWithinRateLimit(session)) {
        if (session.rateViolations > maxMessagesPerSec) {
          ws.close(1008, 'Rate limit exceeded');
        }
        return;
      }

      let envelope;
      try {
        envelope = JSON.parse(typeof data === 'string' ? data : data.toString('utf8'));
      } catch {
        return;
      }

      if (!envelope || typeof envelope !== 'object' || Array.isArray(envelope)) return;
      if (envelope.v !== PROTOCOL_VERSION) return;
      if (typeof envelope.type !== 'string' || envelope.type.length === 0 || envelope.type.length > 48) return;
      const body = envelope.body == null ? {} : envelope.body;
      if (typeof body !== 'object' || Array.isArray(body)) return;

      if (envelope.type === 'join') {
        const requestedCodeRaw = typeof body.code === 'string' ? body.code.trim() : '';
        const code = requestedCodeRaw.length === 0 ? generateRoomCode(rooms) : normalizeRoomCode(requestedCodeRaw);
        if (!code) {
          sendEnvelope(ws, 'error', 'server', nowMs(), { reason: 'invalid-code' });
          return;
        }

        if (session.room && session.room.code !== code) {
          removeMemberImmediate(session);
        }

        const nickname = sanitizeNickname(body.nickname);
        const requestedId = sanitizeMemberId(body.memberId) ?? sanitizeMemberId(envelope.from);
        let room = rooms.get(code);

        if (!room) {
          if (!checkRoomCreationAllowed(clientIp)) {
            sendEnvelope(ws, 'error', 'server', nowMs(), { reason: 'rate-limited' });
            ws.close(1008, 'Room creation throttled');
            return;
          }
          const memberId = requestedId ?? crypto.randomBytes(8).toString('hex');
          room = {
            code,
            hostId: memberId,
            members: new Map(),
            hostGraceTimer: null,
          };
          room.members.set(memberId, {
            id: memberId,
            nickname,
            joinedAtMs: nowMs(),
            connected: true,
            ws,
          });
          rooms.set(code, room);
          session.room = room;
          session.memberId = memberId;

          sendEnvelope(ws, 'room-joined', 'server', nowMs(), {
            code,
            memberId,
            hostId: room.hostId,
            members: serializeMembers(room),
          });
          return;
        }

        // Reclaim a disconnected slot (e.g., host reconnect during 10s grace window) if applicable.
        const reclaimable = requestedId ? room.members.get(requestedId) : null;
        if (reclaimable && (!reclaimable.connected || reclaimable.ws === ws)) {
          reclaimable.connected = true;
          reclaimable.ws = ws;
          reclaimable.nickname = nickname;
          if (room.hostId === reclaimable.id && room.hostGraceTimer) {
            clearTimeout(room.hostGraceTimer);
            room.hostGraceTimer = null;
          }
          session.room = room;
          session.memberId = reclaimable.id;
          sendEnvelope(ws, 'room-joined', 'server', nowMs(), {
            code,
            memberId: reclaimable.id,
            hostId: room.hostId,
            members: serializeMembers(room),
          });
          broadcastRoomState(room, reclaimable.id);
          return;
        }

        if (room.members.size >= maxMembersPerRoom) {
          sendEnvelope(ws, 'room-full', 'server', nowMs(), {
            code,
            maxMembers: maxMembersPerRoom,
          });
          return;
        }

        const memberId = requestedId && !room.members.has(requestedId)
          ? requestedId
          : crypto.randomBytes(8).toString('hex');
        room.members.set(memberId, {
          id: memberId,
          nickname,
          joinedAtMs: nowMs(),
          connected: true,
          ws,
        });
        session.room = room;
        session.memberId = memberId;

        sendEnvelope(ws, 'room-joined', 'server', nowMs(), {
          code,
          memberId,
          hostId: room.hostId,
          members: serializeMembers(room),
        });
        broadcastRoomState(room, memberId);
        return;
      }

      if (!session.room || !session.memberId) {
        return;
      }

      if (envelope.type === 'leave') {
        removeMemberImmediate(session);
        return;
      }

      // Relay verbatim body to all other connected members in the room.
      const relayed = JSON.stringify({
        v: PROTOCOL_VERSION,
        type: envelope.type,
        from: session.memberId,
        ts: typeof envelope.ts === 'number' && Number.isFinite(envelope.ts) ? envelope.ts : nowMs(),
        body,
      });

      for (const member of session.room.members.values()) {
        if (member.id === session.memberId) continue;
        if (member.connected && member.ws && member.ws.readyState === WebSocket.OPEN) {
          member.ws.send(relayed);
        }
      }
    });

    ws.on('close', () => {
      handleSocketDisconnect(session);
    });

    ws.on('error', () => {
      handleSocketDisconnect(session);
    });
  });

  function closeAll() {
    for (const room of rooms.values()) {
      if (room.hostGraceTimer) {
        clearTimeout(room.hostGraceTimer);
        room.hostGraceTimer = null;
      }
      for (const member of room.members.values()) {
        try {
          member.ws?.terminate();
        } catch {
          // ignore
        }
      }
    }
    rooms.clear();
    roomCreationsByIp.clear();
    return new Promise((resolve) => {
      wss.close(() => httpServer.close(() => resolve()));
    });
  }

  return { httpServer, wss, rooms, closeAll };
}

const isMain = process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;
if (isMain) {
  const port = Number.parseInt(process.env.PORT ?? '8080', 10);
  const host = process.env.HOST ?? '0.0.0.0';
  const relay = createRelayServer();
  relay.httpServer.listen(port, host, () => {
    process.stdout.write(`AnimeKiri Watch Together relay listening on ${host}:${port}\n`);
  });

  const shutdown = () => {
    relay.closeAll().finally(() => process.exit(0));
  };
  process.on('SIGINT', shutdown);
  process.on('SIGTERM', shutdown);
}
