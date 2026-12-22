# AnimeKiri casting implementation plan

Proposed scope • Android sender, Google Cast TV, PC browser • No app changes yet

Let someone start an episode on their phone, choose a screen, control playback from the phone and return at the same point. Send the episode only. Phone notifications and the rest of the phone UI stay private. Support one receiver at a time on the same trusted home network.

**First milestone** — Play one known-compatible HTTPS MP4 on a Google Cast TV, seek from the phone and transfer back. Prove this with a media file you control before debugging plugin streams. Then use that same clip to bring up a PC browser. Keep each route behind its own development flag until it passes the checks below.

## 1. Start with the existing player

Paths are relative to `app/src/main/java/com/kanime/app/` unless otherwise stated.

| Where | Work |
| --- | --- |
| `ui/screens/PlayerDialog.kt` | In `PlayerSessionHost`, replace the `onCastClick` toast that says “Searching for Google Cast devices...” with a destination sheet. Use `PlayerPlaybackBridge` as the first seam for play, pause and seek. Audit direct ExoPlayer reads and writes outside the bridge. |
| `ui/player/KanimePortraitPlayerScreen.kt` | Reuse the existing Cast icon. Show an active indicator and the connected device name. Add the same action to `KanimeLandscapePlayerScreen.kt` and the overflow menu or controls in `KanimeInlinePlayer.kt`. |
| `data/plugin/PluginBridge.kt` | Use the resolved `PluginStream`, selected server, provider authority and track metadata. Preserve the original local source for return. |
| `MainActivity.kt`, `ui/viewmodel/AnimeViewModel.kt` | Preserve the episode selection and `saveWatchProgress` behavior, including which episode updates recent history. |
| `data/stats/PlaybackTracker.kt` | Keep one tracker per active playthrough. It observes a Media3 `Player`. A browser needs an adapter or a shared tracking input. |
| `ui/player/PlaybackServerRecovery.kt` | Run local buffering recovery only while the phone owns playback. A remote load error should never silently change the local server. |

**Destination sheet** — Offer **TV with Google Cast** and **PC or browser**. Open the platform picker for TV. Show a local address and pairing instructions for PC. While connected, show title, episode, destination, timeline, play/pause, seek, **Play on phone** and **Stop casting**. Make Stop end playback on both devices. Keep the browser option usable without Google Play services.

## 2. Build one playback coordinator

Create `playback/cast/PlaybackCoordinator.kt`, `PlaybackEndpoint.kt` and `CastSourcePlanner.kt`. Keep the coordinator outside the composable lifecycle. Start with a local endpoint and a fake remote endpoint. Expose a single observable snapshot to Compose.

- Include anime ID, episode number, source generation, route, device name, playback state, play intent, position in milliseconds, nullable duration, available controls and error. Use a fresh generation on each load, transfer or retry. Discard callbacks for old generations.
- Route every control through the active endpoint, including double taps, skip actions, notification controls and episode changes. Keep local video surfaces, audio processing and shaders attached to ExoPlayer only.
- Use the same state transitions for both remote types.

| Event | Behavior |
| --- | --- |
| Open or cancel picker | Leave local playback alone. |
| Choose a device | Validate the source, then capture current position and play intent. Pause local playback before remote load. Keep the local media available for rollback. |
| Receiver confirms the correct item is ready | Adopt its timeline and preserve play intent. A paused transfer stays paused. Show a browser Play prompt if required. |
| Load fails or times out | Cancel the remote load, invalidate its generation and restore local playback once the remote is known to be stopped. Otherwise show a paused resume option. |
| Play on phone | Capture the final remote position, stop the receiver, restore the local source, seek and preserve play intent. Refresh an expired source through the existing resolver. |
| Connection lost | Freeze at the last confirmed position, suspend tracking and offer Reconnect or Resume on phone. Avoid unexpected phone audio while the TV might still be playing. |

**Exit check** — Local playback still works with both remote routes disabled. A fake transfer at 10 minutes, a seek to 12 minutes and a return continue at 12 minutes. A stale callback cannot rewind the episode.

## 3. Implement Google Cast first

1. Add `media3-cast` and `media3-session` using the existing `media3` version in `gradle/libs.versions.toml` and wire them in `app/build.gradle.kts`. Check compatibility with the app's minimum SDK 24. Configure the default Cast options provider and media transfer receiver in `app/src/main/AndroidManifest.xml` using the [Media3 setup guide](https://developer.android.com/media/media3/cast/create-castplayer).
2. Give a `MediaSessionService` ownership of the existing configured ExoPlayer and its `CastPlayer` wrapper. Extract player construction from `PlayerSessionHost`, retaining its custom renderers, data sources and audio configuration. Bind the UI with a media controller. Remove composable disposal of service-owned players. Declare the media playback service type and permission. Keep ordinary local pause and picture-in-picture behavior.
3. Use the system route picker and output switcher. Configure [CastPlayer transfer handling](https://developer.android.com/reference/androidx/media3/cast/CastPlayer.Builder#setTransferCallback(androidx.media3.cast.CastPlayer.TransferCallback)) to apply the coordinator's source policy on every transfer, including lock-screen transfers. Avoid a second automatic load. Keep the original phone media item separate from the receiver item.
4. Start with the default receiver, a stable opaque media ID, title, episode, correct MIME type and resume position. Test HTTPS MP4, then HLS with accessible variants and segments. Verify [Cast format and CORS requirements](https://developers.google.com/cast/docs/media) on real hardware. Provide a clear reason when the receiver rejects a stream.

**Exit check** — Test playing and paused transfers, TV remote pause, seek, disconnect and phone lock. Both screens agree on position within about two seconds after playback settles with the reference MP4. Only one screen plays audio.

## 4. Add PC playback over home Wi-Fi

Implement `BrowserReceiverServer.kt` and `BrowserEndpoint.kt`. Package a small receiver page in `app/src/main/assets/cast/`. Use an Android-compatible embedded HTTP and WebSocket server. The existing OkHttp client can handle upstream media requests. Keep the Watch Together server independent.

1. The app targets SDK 37. On Android 17 and later, declare and request [local network access](https://developer.android.com/privacy-and-security/local-network-permission) before accepting inbound LAN connections. Handle denial and revocation without breaking phone playback. System-mediated Cast selection can avoid broad access for direct TV playback.
2. Start the listener only on explicit request. Bind to the selected Wi-Fi address on an ephemeral port. Display an address such as `http://192.168.1.20:8421` and a one-use six-digit PIN on the phone. Enter both on the PC. Offer a QR code for the address on devices with a camera.
3. Expire pairing after 90 seconds or five incorrect attempts. Require phone approval. Issue a random session credential to one browser, validate Host and Origin, authenticate the socket and media requests, and revoke access when stopped. Plain HTTP on a LAN is unencrypted. Limit this first version to trusted networks, explain that limitation in the UI and keep credentials out of URLs and logs.
4. Start with Chrome and Edge on PC. Use HTML video for MP4, native HLS when supported or a pinned, locally packaged [hls.js](https://github.com/video-dev/hls.js) with its license. Show a Play button if autoplay is blocked. Treat smart TV browsers as optional until tested by model.
5. Send load, play, pause, seek and stop commands over the socket. Include generation and command ID. Have the browser report ready, playing, paused, buffering, position, ended and error. Send position every second while playing and immediately after seeks. Include a heartbeat while paused. Use receiver events as truth and ignore duplicate commands.

**Exit check** — A PC plays the same reference clip without installing software. A wrong PIN, second browser and expired session cannot control playback. Closing the tab or changing networks leaves a recoverable phone session.

## 5. Make plugin streams work

Classify the resolved source before sending anything. The field `PluginStream.m3u8` alone does not establish the format. Reuse `detectStreamMimeType` and the existing loopback checks. Record compatibility per plugin and server using only redacted diagnostics.

| Source | Delivery |
| --- | --- |
| Receiver-accessible HTTPS MP4 or HLS, no required phone headers | Direct. Confirm the receiver can fetch and decode it. |
| Phone loopback URL or required Referer, Origin or other app-only request state | Relay through the phone if supported. Never give the receiver a phone loopback URL. |
| Iframe-only source, unsupported codec, DRM requiring a separate integration or offline download | Keep local for this release and show the reason. Offer another server when available. |

Build `LocalMediaRelay.kt` behind the same network lifecycle as browser pairing. Prove it with PC playback first.

- Map opaque media IDs to approved resources from the selected episode. Accept no user-supplied upstream URL. Keep plugin listeners on loopback. Allow only the known plugin endpoint for local fetches. Validate playlist children and redirects against the source policy, block unrelated private destinations and keep upstream headers scoped to their intended hosts.
- Acquire a separate `PluginBridge` lease owner for relayed playback before the UI releases its player lease. Preserve the video and subtitle request differences in `buildRoutedMediaDataSourceFactory`. Release the lease on teardown or source replacement.
- Stream MP4 with byte ranges, correct status, length, content type and cancellation. For HLS, resolve relative URLs against the final playlist URL and rewrite child playlists, segments, initialization maps, audio renditions and subtitle references. Reject unsupported playlist features explicitly. Bound memory, concurrency, timeouts and resource-map size.
- Serve browser media on the receiver page's origin. For Google Cast, first verify that the actual receiver accepts the phone's LAN address, transport and CORS responses. A Cast receiver has no browser pairing cookie. Use a separate short-lived, unguessable, media-only capability for each authorized resource, scoped to the current session. Redact these paths. If the receiver blocks the transport, keep direct TV playback available and mark relayed TV playback unsupported on that setup.
- Stop listeners, invalidate tokens and cancel upstream work on explicit stop, permission loss, network change or session expiry. The phone must stay connected during relayed playback. Validate the [foreground service type and prerequisites](https://developer.android.com/develop/background-work/services/fgs/service-types) for continued device communication before promising screen-off relay support. Keep this separate from the download service.

**Exit check** — Seek through a real plugin's loopback HLS stream and a header-dependent MP4. Verify that stale links fail after disconnect. Test with the phone locked for 15 minutes on both routes before advertising background support.

## 6. Finish episode continuity and subtitles

- Move progress saves, completion and autoplay decisions to the active session owner so they also work without a visible activity. Reuse the existing history rules. Save on pause, seek, transfer, end and periodic checkpoints. Ignore unknown durations for completion and never save an idle local player's zero position over remote progress.
- Preserve a single watch-time clock through transfers. Use the combined Media3 player for local and TV tracking. For browser playback, extract the timing logic from `PlaybackTracker` into a shared event consumer or adapt browser state to Media3. Count confirmed playing time only. Keep the completion guard across route changes.
- On a genuine end event, complete the outgoing episode once. Respect autoplay, resolve the next episode through the existing plugin flow, validate it for the same receiver and then load it. Guard against duplicate end events and stale saves. A failed next episode should offer retry or phone playback.
- Start with one selectable WebVTT subtitle track and Off. Check language, sync, switching and CORS. Surface missing subtitle support before transferring a subtitled episode. Keep dual subtitles, shader effects, audio boost, manual quality selection and similar controls hidden remotely unless supported.
- For the first release, make Watch Together and casting mutually exclusive in both directions. Disable phone picture-in-picture during casting. Defer DLNA, simultaneous screens, transcoding and offline casting.

## Release checklist

- [ ] Local mode passes the existing playback, history, Watch Together, PiP and offline flows with no receiver connected.
- [ ] TV and PC each pass a playing transfer, a paused transfer, seek in both directions, user stop, return to phone and failed load.
- [ ] Test a direct MP4, a direct HLS playlist, a loopback plugin, a header-dependent source and a subtitled episode. Record unsupported combinations honestly per route.
- [ ] Rotation, backgrounding, notification controls and returning to the app preserve one session. After process death, reconnect only to a verified live session or restore paused at the last checkpoint.
- [ ] With autoplay on and off, verify one history update for completion, correct next-episode progress and no doubled watch time in Wrapped.
- [ ] Denied LAN permission, guest Wi-Fi isolation, missing Play services, network loss and expired links have helpful recovery actions. No listener remains after stop.
