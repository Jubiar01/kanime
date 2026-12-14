package com.kanime.app.data.watchtogether

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Protocol tests for the v1.5 additions: chat, voice-signal, voice-state,
 * episode-request(-result), and turnConfig on room-joined.
 */
class WatchTogetherV15ProtocolTest {

    private fun normalize(json: String): String = JSONObject(json).toString()

    @Test
    fun roundtripsEveryNewPayloadType() {
        val turnConfig = WatchTogetherTurnConfig(
            urls = listOf("turn:turn.example:3478?transport=udp", "turns:turn.example:5349"),
            username = "watchuser",
            credential = "s3cret",
        )
        val payloads = listOf(
            WatchTogetherPayload.Chat(text = "hello party!  \uD83D\uDE0A"),
            WatchTogetherPayload.Chat(text = "emoji \uD83D\uDD25 and unicode"),
            WatchTogetherPayload.VoiceSignal(
                to = "peer_2",
                // Normalized through JSONObject so key order is implementation-stable.
                signal = normalize("""{"kind":"offer","sdp":"v=0 fake"}"""),
            ),
            WatchTogetherPayload.VoiceSignal(
                to = "peer_3",
                signal = normalize("""{"kind":"ice","candidate":{"sdpMid":"0","sdpMLineIndex":0,"candidate":"candidate:1"}}"""),
            ),
            WatchTogetherPayload.VoiceState(micMuted = true),
            WatchTogetherPayload.VoiceState(micMuted = false),
            WatchTogetherPayload.VoiceState(micMuted = true, invite = true),
            WatchTogetherPayload.VoiceState(micMuted = true, inVoice = false),
            WatchTogetherPayload.EpisodeRequest(animeId = "mal_52299", episodeNumber = 7),
            WatchTogetherPayload.EpisodeRequestResult(approved = true, animeId = "mal_52299", episodeNumber = 7),
            WatchTogetherPayload.EpisodeRequestResult(approved = false, animeId = "mal_52299", episodeNumber = 7),
            WatchTogetherPayload.RoomJoined(
                code = "AB23CD",
                memberId = "peer_2",
                hostId = "host_1",
                members = listOf(WatchTogetherMember("host_1", "Host", 1L)),
                turnConfig = turnConfig,
            ),
        )

        payloads.forEach { payload ->
            val raw = WatchTogetherMessages.encode(payload, from = "host_1", ts = 1_700_000_000_000L)
            val decoded = WatchTogetherMessages.decode(raw)
            assertNotNull("Expected decode success for ${payload.type}", decoded)
            assertEquals(WatchTogetherProtocol.PROTOCOL_VERSION, decoded!!.version)
            assertEquals(payload.type, decoded.type)
            assertEquals("host_1", decoded.from)
            assertEquals(payload, decoded.payload)
        }
    }

    @Test
    fun legacyVoicePresenceNeverImpliesAnInvitation() {
        val decoded = WatchTogetherMessages.decode(
            """{"v":1,"type":"voice-state","from":"peer","body":{"micMuted":false}}""",
        )
        assertEquals(WatchTogetherPayload.VoiceState(false, inVoice = true, invite = false), decoded?.payload)
    }

    @Test
    fun chatSurvivesControlCharsAndLongInputThroughEncode() {
        val noisy = "hi\u0000\u0007${"x".repeat(600)}"
        val encoded = WatchTogetherMessages.encode(WatchTogetherPayload.Chat(noisy), from = "a", ts = 1L)
        val decoded = WatchTogetherMessages.decode(encoded)
        assertNotNull(decoded)
        val chat = decoded!!.payload as WatchTogetherPayload.Chat
        assertEquals(500, chat.text.length)
        assertFalse(chat.text.contains('\u0000'))
        assertTrue(chat.text.startsWith("hix"))
    }

    @Test
    fun directedRoutingHintLandsInBodyTo() {
        val envelope = WatchTogetherEnvelope(
            type = WatchTogetherPayload.EpisodeRequest("mal_1", 2).type,
            from = "m_follow",
            ts = 42L,
            payload = WatchTogetherPayload.EpisodeRequest(animeId = "mal_1", episodeNumber = 2),
            to = "m_host",
        )
        val raw = WatchTogetherMessages.encode(envelope)
        val body = JSONObject(raw).getJSONObject("body")
        assertEquals("m_host", body.optString("to"))
    }

    @Test
    fun voiceSignalAlwaysCarriesItsOwnTo() {
        val raw = WatchTogetherMessages.encode(
            WatchTogetherPayload.VoiceSignal(to = "peer_9", signal = normalize("""{"kind":"offer","sdp":"x"}""")),
            from = "m_1",
            ts = 1L,
        )
        val body = JSONObject(raw).getJSONObject("body")
        assertEquals("peer_9", body.optString("to"))
        assertEquals("offer", body.getJSONObject("payload").optString("kind"))
    }

    @Test
    fun turnConfigOmittedWhenAbsentAndDegradesGracefullyWhenMalformed() {
        // Absent: room-joined has no turnConfig at all.
        val plain = WatchTogetherMessages.decode(
            """{"v":1,"type":"room-joined","from":"server","ts":1,"body":{""" +
                """"code":"AB23CD","memberId":"m1","hostId":"m1","members":[]}""" +
                """}""",
        )
        assertNotNull(plain)
        val roomJoined = plain!!.payload as WatchTogetherPayload.RoomJoined
        assertNull(roomJoined.turnConfig)

        // Malformed: missing urls array -> turnConfig dropped, message still decodes.
        val malformed = WatchTogetherMessages.decode(
            """{"v":1,"type":"room-joined","from":"server","ts":1,"body":{""" +
                """"code":"AB23CD","memberId":"m1","hostId":"m1","members":[],"turnConfig":{"username":"u"}}""" +
                """}""",
        )
        assertNotNull(malformed)
        assertNull((malformed!!.payload as WatchTogetherPayload.RoomJoined).turnConfig)

        // Empty urls -> dropped.
        val emptyUrls = WatchTogetherMessages.decode(
            """{"v":1,"type":"room-joined","from":"server","ts":1,"body":{""" +
                """"code":"AB23CD","memberId":"m1","hostId":"m1","members":[],"turnConfig":{"urls":[]}}""" +
                """}""",
        )
        assertNotNull(emptyUrls)
        assertNull((emptyUrls!!.payload as WatchTogetherPayload.RoomJoined).turnConfig)
    }

    @Test
    fun rejectsMalformedNewTypes() {
        val invalidInputs = listOf(
            // chat: blank / control-char-only text.
            """{"v":1,"type":"chat","from":"a","ts":1,"body":{"text":""}}""",
            """{"v":1,"type":"chat","from":"a","ts":1,"body":{"text":"\u0001\u0002"}}""",
            """{"v":1,"type":"chat","from":"a","ts":1,"body":{}}""",
            // voice-signal: missing/invalid `to`, missing payload, oversized payload.
            """{"v":1,"type":"voice-signal","from":"a","ts":1,"body":{"payload":{}}}""",
            """{"v":1,"type":"voice-signal","from":"a","ts":1,"body":{"to":"BAD ID!","payload":{}}}""",
            """{"v":1,"type":"voice-signal","from":"a","ts":1,"body":{"to":"peer_2"}}""",
            """{"v":1,"type":"voice-signal","from":"a","ts":1,"body":{"to":"peer_2","payload":"not-an-object"}}""",
            // voice-state: missing/typed-wrong micMuted.
            """{"v":1,"type":"voice-state","from":"a","ts":1,"body":{}}""",
            """{"v":1,"type":"voice-state","from":"a","ts":1,"body":{"micMuted":"yes"}}""",
            """{"v":1,"type":"voice-state","from":"a","body":{"micMuted":true,"invite":1}}""",
            """{"v":1,"type":"voice-state","from":"a","body":{"micMuted":true,"inVoice":false,"invite":true}}""",
            // episode-request: bad episode bounds / animeId.
            """{"v":1,"type":"episode-request","from":"a","ts":1,"body":{"animeId":"mal_1","episodeNumber":0}}""",
            """{"v":1,"type":"episode-request","from":"a","ts":1,"body":{"animeId":"mal_1","episodeNumber":100001}}""",
            """{"v":1,"type":"episode-request","from":"a","ts":1,"body":{"animeId":"","episodeNumber":2}}""",
            // episode-request-result: missing approved / bad episode.
            """{"v":1,"type":"episode-request-result","from":"a","ts":1,"body":{"animeId":"mal_1","episodeNumber":2}}""",
            """{"v":1,"type":"episode-request-result","from":"a","ts":1,"body":{"approved":"yes","animeId":"mal_1","episodeNumber":2}}""",
            // unknown types still rejected.
            """{"v":1,"type":"voice-video","from":"a","ts":1,"body":{}}""",
        )

        invalidInputs.forEach { raw ->
            assertNull("Expected null for input: ${raw.take(80)}", WatchTogetherMessages.decode(raw))
        }
    }

    @Test
    fun chatDecodeAcceptsExactlyMaxLengthText() {
        val raw = WatchTogetherMessages.encode(
            WatchTogetherPayload.Chat(text = "y".repeat(500)),
            from = "a",
            ts = 1L,
        )
        val decoded = WatchTogetherMessages.decode(raw)
        assertNotNull(decoded)
        assertEquals(500, (decoded!!.payload as WatchTogetherPayload.Chat).text.length)
    }
}
