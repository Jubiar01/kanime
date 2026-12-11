import assert from 'node:assert/strict';
import { WebSocket } from 'ws';
import { createRelayServer } from './server.js';

function waitForMessage(ws, predicate = () => true, timeoutMs = 4000) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      ws.off('message', onMessage);
      reject(new Error('Timed out waiting for WebSocket message'));
    }, timeoutMs);

    function onMessage(raw) {
      const msg = JSON.parse(raw.toString('utf8'));
      if (predicate(msg)) {
        clearTimeout(timer);
        ws.off('message', onMessage);
        resolve(msg);
      }
    }

    ws.on('message', onMessage);
  });
}

function openClient(url, headers = {}) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(url, { headers });
    ws.once('open', () => resolve(ws));
    ws.once('error', reject);
  });
}

function send(ws, type, from, body, ts = Date.now()) {
  ws.send(JSON.stringify({ v: 1, type, from, ts, body }));
}

/** Resolves when no matching message arrives within `timeoutMs` (used for negative assertions). */
function assertNoMessage(ws, predicate = () => true, timeoutMs = 400) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      ws.off('message', onMessage);
      resolve();
    }, timeoutMs);
    function onMessage(raw) {
      const msg = JSON.parse(raw.toString('utf8'));
      if (predicate(msg)) {
        clearTimeout(timer);
        ws.off('message', onMessage);
        reject(new Error('Expected no message but received one'));
      }
    }
    ws.on('message', onMessage);
  });
}

async function main() {
  const relay = createRelayServer({ hostDisconnectGraceMs: 250 });
  await new Promise((resolve) => relay.httpServer.listen(0, '127.0.0.1', resolve));
  const address = relay.httpServer.address();
  const wsUrl = `ws://127.0.0.1:${address.port}/ws`;

  const hostWs = await openClient(wsUrl);
  const guestWs = await openClient(wsUrl);

  try {
    const hostJoinedPromise = waitForMessage(hostWs, (m) => m.type === 'room-joined');
    hostWs.send(
      JSON.stringify({
        v: 1,
        type: 'join',
        from: '',
        ts: Date.now(),
        body: { code: 'KR2478', nickname: 'HostUser' },
      }),
    );
    const hostJoined = await hostJoinedPromise;
    assert.equal(hostJoined.body.code, 'KR2478');
    assert.equal(hostJoined.body.hostId, hostJoined.body.memberId);
    // STUN-only default: turnConfig must be entirely absent when TURN is not configured.
    assert.equal('turnConfig' in hostJoined.body, false);

    const guestJoinedPromise = waitForMessage(guestWs, (m) => m.type === 'room-joined');
    const hostSawGuestPromise = waitForMessage(hostWs, (m) => m.type === 'room-state');
    guestWs.send(
      JSON.stringify({
        v: 1,
        type: 'join',
        from: '',
        ts: Date.now(),
        body: { code: 'KR2478', nickname: 'GuestUser' },
      }),
    );

    const guestJoined = await guestJoinedPromise;
    const hostSawGuest = await hostSawGuestPromise;
    assert.equal(guestJoined.body.members.length, 2);
    assert.equal(hostSawGuest.body.members.length, 2);

    const relayedStatePromise = waitForMessage(guestWs, (m) => m.type === 'host-state');
    const hostPayload = {
      animeId: 'mal_52299',
      episodeNumber: 3,
      positionMs: 125_400,
      playing: true,
      speed: 1.0,
    };
    hostWs.send(
      JSON.stringify({
        v: 1,
        type: 'host-state',
        from: hostJoined.body.memberId,
        ts: Date.now(),
        body: hostPayload,
      }),
    );
    const relayed = await relayedStatePromise;
    assert.equal(relayed.from, hostJoined.body.memberId);
    assert.deepEqual(relayed.body, hostPayload);

    // Directed routing: 3-member room; A sends to B only -> C must NOT receive it.
    const thirdWs = await openClient(wsUrl);
    const thirdJoinedPromise = waitForMessage(thirdWs, (m) => m.type === 'room-joined');
    send(thirdWs, 'join', '', { code: 'KR2478', nickname: 'ThirdUser', memberId: 'm_third' });
    const thirdJoined = await thirdJoinedPromise;
    assert.equal(thirdJoined.body.members.length, 3);
    const mHost = hostJoined.body.memberId;
    const mGuest = guestJoined.body.memberId;
    const mThird = thirdJoined.body.memberId;

    const directedAtGuest = waitForMessage(guestWs, (m) => m.type === 'voice-signal');
    const directedAtThird = assertNoMessage(thirdWs, (m) => m.type === 'voice-signal');
    const hostSawNothing = assertNoMessage(hostWs, (m) => m.type === 'voice-signal');
    send(hostWs, 'voice-signal', mHost, {
      to: mGuest,
      payload: { type: 'offer', sdp: 'v=0 fake' },
    });
    const directed = await directedAtGuest;
    assert.equal(directed.from, mHost);
    assert.equal(directed.body.to, mGuest);
    assert.deepEqual(directed.body.payload, { type: 'offer', sdp: 'v=0 fake' });
    await directedAtThird;
    await hostSawNothing;

    // Directed send to an unknown member id is dropped silently (never broadcast).
    send(hostWs, 'voice-signal', mHost, { to: 'm_does_not_exist', payload: { type: 'ice' } });
    await assertNoMessage(guestWs, (m) => m.type === 'voice-signal', 300);
    await assertNoMessage(thirdWs, (m) => m.type === 'voice-signal', 300);

    // Chat guard: control chars stripped and text trimmed to 500 before relay.
    const chatAtGuest = waitForMessage(guestWs, (m) => m.type === 'chat');
    const chatAtThird = waitForMessage(thirdWs, (m) => m.type === 'chat');
    const noisyChat = `hi\u0000${'x'.repeat(600)}\u0007`;
    send(hostWs, 'chat', mHost, { text: noisyChat });
    const chatGuest = await chatAtGuest;
    const chatThird = await chatAtThird;
    assert.equal(chatGuest.body.text.length, 500);
    assert.equal(chatThird.body.text.length, 500);
    assert.ok(!/[\u0000-\u001F\u007F]/.test(chatGuest.body.text));
    assert.equal(chatGuest.body.text, chatThird.body.text);

    // Chat text that is empty after stripping control chars is rejected outright.
    send(hostWs, 'chat', mHost, { text: '\u0001\u0002\u0007' });
    await assertNoMessage(guestWs, (m) => m.type === 'chat', 300);
    await assertNoMessage(thirdWs, (m) => m.type === 'chat', 300);

    // Leave cleans up the room when empty.
    thirdWs.send(JSON.stringify({ v: 1, type: 'leave', from: mThird, ts: Date.now(), body: {} }));
    hostWs.send(JSON.stringify({ v: 1, type: 'leave', from: mHost, ts: Date.now(), body: {} }));
    guestWs.send(JSON.stringify({ v: 1, type: 'leave', from: mGuest, ts: Date.now(), body: {} }));
    await new Promise((r) => setTimeout(r, 80));
    assert.equal(relay.rooms.size, 0);

    thirdWs.close();
    hostWs.close();
    guestWs.close();
    await relay.closeAll();

    // TURN injection: a relay configured with TURN_* exposes turnConfig in room-joined.
    const turnRelay = createRelayServer({
      turnUrls: ['turn:turn.example:3478?transport=udp', 'turns:turn.example:5349?transport=tcp'],
      turnUsername: 'watchuser',
      turnCredential: 's3cret',
    });
    await new Promise((resolve) => turnRelay.httpServer.listen(0, '127.0.0.1', resolve));
    const turnPort = turnRelay.httpServer.address().port;
    const turnWs = await openClient(`ws://127.0.0.1:${turnPort}/ws`);
    try {
      const turnJoinedPromise = waitForMessage(turnWs, (m) => m.type === 'room-joined');
      send(turnWs, 'join', '', { code: 'KR2478', nickname: 'TurnUser', memberId: 'm_turn' });
      const turnJoined = await turnJoinedPromise;
      assert.deepEqual(turnJoined.body.turnConfig, {
        urls: ['turn:turn.example:3478?transport=udp', 'turns:turn.example:5349?transport=tcp'],
        username: 'watchuser',
        credential: 's3cret',
      });
      process.stdout.write(
        'Smoke test passed: room formed, verbatim + directed relay, chat guard, TURN injection, empty room dropped.\n',
      );
    } finally {
      turnWs.close();
      await turnRelay.closeAll();
    }

    // Throttle keying: with TRUST_PROXY on, the per-IP room-creation throttle follows the
    // first X-Forwarded-For hop (Render/nginx deployment); without it, the socket IP is used.
    async function expectRateLimited(ws) {
      const throttled = waitForMessage(ws, (m) => m.type === 'error' && m.body?.reason === 'rate-limited');
      send(ws, 'join', '', { code: '', nickname: 'Throttled' });
      await throttled;
    }

    const proxyRelay = createRelayServer({ trustProxy: true, maxRoomCreatesPerIp: 1, hostDisconnectGraceMs: 250 });
    await new Promise((resolve) => proxyRelay.httpServer.listen(0, '127.0.0.1', resolve));
    const proxyUrl = `ws://127.0.0.1:${proxyRelay.httpServer.address().port}/ws`;
    const wsA = await openClient(proxyUrl, { 'x-forwarded-for': '203.0.113.1' });
    const wsB = await openClient(proxyUrl, { 'x-forwarded-for': '203.0.113.2' });
    const wsC = await openClient(proxyUrl, { 'x-forwarded-for': '203.0.113.1' });
    try {
      const aJoined = waitForMessage(wsA, (m) => m.type === 'room-joined');
      send(wsA, 'join', '', { code: '', nickname: 'A' });
      await aJoined;

      const bJoined = waitForMessage(wsB, (m) => m.type === 'room-joined');
      send(wsB, 'join', '', { code: '', nickname: 'B' });
      await bJoined; // different forwarded IP -> separate bucket

      await expectRateLimited(wsC); // same forwarded IP as A -> throttled
      process.stdout.write('Smoke test passed: TRUST_PROXY keys the room throttle on X-Forwarded-For.\n');
    } finally {
      wsA.close();
      wsB.close();
      wsC.close();
      await proxyRelay.closeAll();
    }

    const noTrustRelay = createRelayServer({ maxRoomCreatesPerIp: 1, hostDisconnectGraceMs: 250 });
    await new Promise((resolve) => noTrustRelay.httpServer.listen(0, '127.0.0.1', resolve));
    const noTrustUrl = `ws://127.0.0.1:${noTrustRelay.httpServer.address().port}/ws`;
    const wsD = await openClient(noTrustUrl, { 'x-forwarded-for': '198.51.100.9' });
    const wsE = await openClient(noTrustUrl, { 'x-forwarded-for': '198.51.100.8' });
    try {
      const dJoined = waitForMessage(wsD, (m) => m.type === 'room-joined');
      send(wsD, 'join', '', { code: '', nickname: 'D' });
      await dJoined;

      // Without TRUST_PROXY the spoofed headers are ignored; both count as the socket IP.
      await expectRateLimited(wsE);
      process.stdout.write('Smoke test passed: without TRUST_PROXY the throttle uses the socket IP.\n');
    } finally {
      wsD.close();
      wsE.close();
      await noTrustRelay.closeAll();
    }
  } finally {
    hostWs.close();
    guestWs.close();
  }
}

main().catch((err) => {
  process.stderr.write(`${err?.stack || err}\n`);
  process.exit(1);
});
