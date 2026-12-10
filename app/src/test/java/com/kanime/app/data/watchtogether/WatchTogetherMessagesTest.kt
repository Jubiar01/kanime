package com.kanime.app.data.watchtogether

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class WatchTogetherMessagesTest {

    @Test
    fun roundtripsEveryProtocolPayload() {
        val members = listOf(
            WatchTogetherMember(id = "host_1", nickname = "HostUser", joinedAtMs = 1000L, connected = true),
            WatchTogetherMember(id = "peer_2", nickname = "Viewer Two", joinedAtMs = 2000L, connected = true),
        )
        val payloads = listOf(
            WatchTogetherPayload.Join(code = "AB23CD", nickname = "Akira", memberId = "peer_9"),
            WatchTogetherPayload.RoomJoined(code = "AB23CD", memberId = "peer_2", hostId = "host_1", members = members),
            WatchTogetherPayload.RoomFull(code = "AB23CD"),
            WatchTogetherPayload.RoomState(members = members, hostId = "host_1"),
            WatchTogetherPayload.HostState(
                animeId = "mal_52299",
                episodeNumber = 7,
                positionMs = 456_789L,
                playing = true,
                speed = 1.25f,
            ),
            WatchTogetherPayload.IntentPlay,
            WatchTogetherPayload.IntentPause,
            WatchTogetherPayload.IntentSeek(positionMs = 123_456L),
            WatchTogetherPayload.IntentEpisode(animeId = "mal_52991", episodeNumber = 12),
            WatchTogetherPayload.Reaction(emoji = "🔥"),
            WatchTogetherPayload.Buffering(isBuffering = true),
            WatchTogetherPayload.Leave,
            WatchTogetherPayload.ErrorNotice(reason = "rate-limited"),
        )

        payloads.forEach { payload ->
            val raw = WatchTogetherMessages.encode(payload, from = "host_1", ts = 1_700_000_000_000L)
            val decoded = WatchTogetherMessages.decode(raw)
            assertNotNull("Expected decode success for ${payload.type}", decoded)
            assertEquals(WatchTogetherProtocol.PROTOCOL_VERSION, decoded!!.version)
            assertEquals(payload.type, decoded.type)
            assertEquals("host_1", decoded.from)
            assertEquals(1_700_000_000_000L, decoded.ts)
            assertEquals(payload, decoded.payload)
        }
    }

    @Test
    fun rejectsMalformedJsonUnknownTypesAndWrongVersions() {
        val invalidInputs = listOf(
            null,
            "",
            "   ",
            "{not valid json",
            "[1,2,3]",
            """{"v":2,"type":"intent-play","from":"a","ts":1,"body":{}}""",
            """{"v":1,"type":"future-unknown-type","from":"a","ts":1,"body":{"x":1}}""",
            """{"v":1,"type":"host-state","from":"a","ts":1,"body":{"animeId":"","episodeNumber":1,"positionMs":0,"playing":true,"speed":1.0}}""",
            """{"v":1,"type":"host-state","from":"a","ts":1,"body":{"animeId":"mal_1","episodeNumber":0,"positionMs":0,"playing":true,"speed":1.0}}""",
            """{"v":1,"type":"host-state","from":"a","ts":1,"body":{"animeId":"mal_1","episodeNumber":1,"positionMs":"bad","playing":true,"speed":1.0}}""",
            """{"v":1,"type":"host-state","from":"a","ts":1,"body":{"animeId":"mal_1","episodeNumber":1,"positionMs":0,"playing":"yes","speed":1.0}}""",
            """{"v":1,"type":"intent-seek","from":"a","ts":1,"body":{}}""",
            """{"v":1,"type":"intent-episode","from":"a","ts":1,"body":{"animeId":"mal_1","episodeNumber":999999}}""",
            """{"v":1,"type":"reaction","from":"a","ts":1,"body":{"emoji":"💀"}}""",
            """{"v":1,"type":"buffering","from":"a","ts":1,"body":{"isBuffering":"true"}}""",
            """{"v":1,"type":"join","from":"","ts":1,"body":{"code":"BAD0OI","nickname":"Test"}}""",
            "x".repeat(WatchTogetherProtocol.MAX_MESSAGE_BYTES + 128),
        )

        invalidInputs.forEach { raw ->
            assertNull("Expected null for input: ${raw?.take(60)}", WatchTogetherMessages.decode(raw))
        }
    }

    @Test
    fun clampsOutOfRangeValuesAndIgnoresUnknownBodyFields() {
        val json = JSONObject().apply {
            put("v", 1)
            put("type", "host-state")
            put("from", "host_1")
            put("ts", 100L)
            put("extraOuterField", "ignored")
            put(
                "body",
                JSONObject().apply {
                    put("animeId", "mal_123")
                    put("episodeNumber", 4)
                    put("positionMs", 999_999_999L)
                    put("playing", true)
                    put("speed", 12.0)
                    put("futureFlag", true)
                },
            )
        }.toString()

        val decoded = WatchTogetherMessages.decode(json)
        assertNotNull(decoded)
        val state = decoded!!.payload as WatchTogetherPayload.HostState
        assertEquals(WatchTogetherProtocol.MAX_POSITION_MS, state.positionMs)
        assertEquals(WatchTogetherProtocol.MAX_SPEED, state.speed, 0.0001f)

        val negativeSeek = """
            {"v":1,"type":"intent-seek","from":"u1","ts":5,"body":{"positionMs":-500}}
        """.trimIndent()
        val seekDecoded = WatchTogetherMessages.decode(negativeSeek)!!.payload as WatchTogetherPayload.IntentSeek
        assertEquals(0L, seekDecoded.positionMs)

        val slowSpeedJson = """
            {"v":1,"type":"host-state","from":"h1","ts":5,"body":{"animeId":"mal_1","episodeNumber":1,"positionMs":10,"playing":false,"speed":0.05}}
        """.trimIndent()
        val slowState = WatchTogetherMessages.decode(slowSpeedJson)!!.payload as WatchTogetherPayload.HostState
        assertEquals(WatchTogetherProtocol.MIN_SPEED, slowState.speed, 0.0001f)
    }

    @Test
    fun capsNicknameLengthStripsControlCharsAndEnforcesUnambiguousRoomCodes() {
        val rawNick = "  \u0000SuperLongNicknameThatExceedsTwentyFourChars\n\t  "
        val sanitized = WatchTogetherCodes.sanitizeNickname(rawNick)
        assertTrue(sanitized.length <= WatchTogetherProtocol.MAX_NICKNAME_LENGTH)
        assertFalse(sanitized.contains('\u0000'))
        assertFalse(sanitized.contains('\n'))
        assertEquals("Guest", WatchTogetherCodes.sanitizeNickname("  \u0007\n  "))

        val rng = Random(42L)
        repeat(100) {
            val code = WatchTogetherCodes.generateCode(rng)
            assertEquals(6, code.length)
            assertFalse(code.contains('0'))
            assertFalse(code.contains('O'))
            assertFalse(code.contains('1'))
            assertFalse(code.contains('I'))
            assertEquals(code, WatchTogetherCodes.normalizeAndValidateCode(" ${code.lowercase()} "))
        }

        assertNull(WatchTogetherCodes.normalizeAndValidateCode("ABC01I"))
        assertNull(WatchTogetherCodes.normalizeAndValidateCode("AB23"))
        assertEquals("KR2478", WatchTogetherCodes.filterCodeInput("kr0o1i247899"))
    }
}
