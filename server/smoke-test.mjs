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

function openClient(url) {
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(url);
    ws.once('open', () => resolve(ws));
    ws.once('error', reject);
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

    // Leave cleans up the room when empty.
    hostWs.send(JSON.stringify({ v: 1, type: 'leave', from: hostJoined.body.memberId, ts: Date.now(), body: {} }));
    guestWs.send(JSON.stringify({ v: 1, type: 'leave', from: guestJoined.body.memberId, ts: Date.now(), body: {} }));
    await new Promise((r) => setTimeout(r, 80));
    assert.equal(relay.rooms.size, 0);

    process.stdout.write('Smoke test passed: room formed, message relayed verbatim, empty room dropped.\n');
  } finally {
    hostWs.close();
    guestWs.close();
    await relay.closeAll();
  }
}

main().catch((err) => {
  process.stderr.write(`${err?.stack || err}\n`);
  process.exit(1);
});
