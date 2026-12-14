package com.kanime.app.data.watchtogether

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Locale
import java.util.Random

object WatchTogetherProtocol {
    const val PROTOCOL_VERSION = 1
    const val ROOM_CODE_LENGTH = 6

    // Unambiguous Crockford-like uppercase alphanumeric alphabet (excludes 0, O, 1, I).
    const val ROOM_CODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    const val MAX_MEMBERS = 8
    const val MAX_NICKNAME_LENGTH = 24
    const val MAX_ANIME_ID_LENGTH = 128
    const val MAX_EPISODE_NUMBER = 100_000
    const val MAX_POSITION_MS = 86_400_000L
    const val MIN_SPEED = 0.25f
    const val MAX_SPEED = 4.0f
    const val MAX_MESSAGE_BYTES = 64 * 1024
    const val MAX_CHAT_LENGTH = 500
    const val MAX_SIGNAL_PAYLOAD_BYTES = 32 * 1024

    val ALLOWED_REACTIONS: List<String> = listOf("🔥", "😂", "😭", "😮", "❤️", "👏")
    val ALLOWED_REACTION_SET: Set<String> = ALLOWED_REACTIONS.toSet()

    const val TYPE_JOIN = "join"
    const val TYPE_ROOM_JOINED = "room-joined"
    const val TYPE_ROOM_FULL = "room-full"
    const val TYPE_ROOM_STATE = "room-state"
    const val TYPE_HOST_STATE = "host-state"
    const val TYPE_INTENT_PLAY = "intent-play"
    const val TYPE_INTENT_PAUSE = "intent-pause"
    const val TYPE_INTENT_SEEK = "intent-seek"
    const val TYPE_INTENT_EPISODE = "intent-episode"
    const val TYPE_REACTION = "reaction"
    const val TYPE_BUFFERING = "buffering"
    const val TYPE_LEAVE = "leave"
    const val TYPE_ERROR = "error"

    // v1.5 additions (receivers MUST ignore unknown types, so these stay backward compatible).
    const val TYPE_CHAT = "chat"
    const val TYPE_VOICE_SIGNAL = "voice-signal"
    const val TYPE_VOICE_STATE = "voice-state"
    const val TYPE_EPISODE_REQUEST = "episode-request"
    const val TYPE_EPISODE_REQUEST_RESULT = "episode-request-result"
}

object WatchTogetherCodes {
    private val secureRandom = SecureRandom()
    private val allowedChars = WatchTogetherProtocol.ROOM_CODE_ALPHABET.toSet()
    private val validIdRegex = Regex("""^[a-zA-Z0-9_-]{1,64}$""")

    fun generateCode(random: Random = secureRandom): String {
        val alphabet = WatchTogetherProtocol.ROOM_CODE_ALPHABET
        return buildString(WatchTogetherProtocol.ROOM_CODE_LENGTH) {
            repeat(WatchTogetherProtocol.ROOM_CODE_LENGTH) {
                append(alphabet[random.nextInt(alphabet.length)])
            }
        }
    }

    fun normalizeAndValidateCode(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().uppercase(Locale.ROOT)
        if (cleaned.length != WatchTogetherProtocol.ROOM_CODE_LENGTH) return null
        for (ch in cleaned) {
            if (ch !in allowedChars) return null
        }
        return cleaned
    }

    fun filterCodeInput(raw: String): String {
        return raw.uppercase(Locale.ROOT)
            .filter { it in allowedChars }
            .take(WatchTogetherProtocol.ROOM_CODE_LENGTH)
    }

    fun sanitizeNickname(raw: String?): String {
        val cleaned = sanitizePlainText(raw, WatchTogetherProtocol.MAX_NICKNAME_LENGTH)
        return cleaned.ifBlank { "Guest" }
    }

    fun sanitizePlainText(raw: String?, maxLen: Int): String {
        if (raw == null) return ""
        val sb = StringBuilder(minOf(raw.length, maxLen))
        for (ch in raw) {
            if (ch.code < 0x20 || ch.code == 0x7F) continue
            sb.append(ch)
            if (sb.length >= maxLen + 8) break
        }
        return sb.toString().trim().take(maxLen)
    }

    internal fun sanitizeId(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        return if (validIdRegex.matches(trimmed)) trimmed else null
    }

    internal fun sanitizeAnimeId(raw: String?): String? {
        val cleaned = sanitizePlainText(raw, WatchTogetherProtocol.MAX_ANIME_ID_LENGTH)
        return cleaned.takeIf { it.isNotBlank() }
    }
}

@Immutable
data class WatchTogetherTurnConfig(
    val urls: List<String>,
    val username: String = "",
    val credential: String = "",
)

@Immutable
data class WatchTogetherMember(
    val id: String,
    val nickname: String,
    val joinedAtMs: Long = 0L,
    val connected: Boolean = true,
) {
    val initials: String
        get() {
            val parts = nickname.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
            return when {
                parts.isEmpty() -> "?"
                parts.size == 1 -> parts[0].take(2).uppercase(Locale.ROOT)
                else -> (parts[0].take(1) + parts[1].take(1)).uppercase(Locale.ROOT)
            }
        }
}

@Immutable
sealed interface WatchTogetherPayload {
    val type: String

    @Immutable
    data class Join(
        val code: String,
        val nickname: String,
        val memberId: String? = null,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_JOIN
    }

    @Immutable
    data class RoomJoined(
        val code: String,
        val memberId: String,
        val hostId: String,
        val members: List<WatchTogetherMember>,
        val turnConfig: WatchTogetherTurnConfig? = null,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_ROOM_JOINED
    }

    @Immutable
    data class RoomFull(
        val code: String = "",
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_ROOM_FULL
    }

    @Immutable
    data class RoomState(
        val members: List<WatchTogetherMember>,
        val hostId: String,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_ROOM_STATE
    }

    @Immutable
    data class HostState(
        val animeId: String,
        val episodeNumber: Int,
        val positionMs: Long,
        val playing: Boolean,
        val speed: Float,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_HOST_STATE
    }

    @Immutable
    data object IntentPlay : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_INTENT_PLAY
    }

    @Immutable
    data object IntentPause : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_INTENT_PAUSE
    }

    @Immutable
    data class IntentSeek(
        val positionMs: Long,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_INTENT_SEEK
    }

    @Immutable
    data class IntentEpisode(
        val animeId: String,
        val episodeNumber: Int,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_INTENT_EPISODE
    }

    @Immutable
    data class Reaction(
        val emoji: String,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_REACTION
    }

    @Immutable
    data class Buffering(
        val isBuffering: Boolean,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_BUFFERING
    }

    @Immutable
    data object Leave : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_LEAVE
    }

    @Immutable
    data class ErrorNotice(
        val reason: String,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_ERROR
    }

    /** v1.5: party text chat. Relay trims/strips server-side; sender id is attached locally. */
    @Immutable
    data class Chat(
        val text: String,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_CHAT
    }

    /** v1.5: opaque WebRTC signaling for the audio mesh; always directed via [to]. */
    @Immutable
    data class VoiceSignal(
        val to: String,
        val signal: String,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_VOICE_SIGNAL
    }

    /** v1.5: presence of the sender's mic state, for UI chips. */
    @Immutable
    data class VoiceState(
        val micMuted: Boolean,
        val inVoice: Boolean = true,
        val invite: Boolean = false,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_VOICE_STATE
    }

    /** v1.5: follower -> host request to switch the party to an episode. */
    @Immutable
    data class EpisodeRequest(
        val animeId: String,
        val episodeNumber: Int,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_EPISODE_REQUEST
    }

    /** v1.5: host -> requester outcome; approval reuses the existing intent-episode path. */
    @Immutable
    data class EpisodeRequestResult(
        val approved: Boolean,
        val animeId: String,
        val episodeNumber: Int,
    ) : WatchTogetherPayload {
        override val type: String = WatchTogetherProtocol.TYPE_EPISODE_REQUEST_RESULT
    }
}

@Immutable
data class WatchTogetherEnvelope(
    val version: Int = WatchTogetherProtocol.PROTOCOL_VERSION,
    val type: String,
    val from: String = "",
    val ts: Long = 0L,
    val payload: WatchTogetherPayload,
    /**
     * Directed-routing hint serialized as `body.to` for payloads that do not carry their own
     * `to` (episode requests). Ignored for voice-signal, which owns its `to` field, and for
     * broadcast types. The relay drops directed sends to unknown/absent members.
     */
    val to: String = "",
)

object WatchTogetherMessages {

    fun encode(
        payload: WatchTogetherPayload,
        from: String = "",
        ts: Long = System.currentTimeMillis(),
    ): String = encode(
        WatchTogetherEnvelope(
            version = WatchTogetherProtocol.PROTOCOL_VERSION,
            type = payload.type,
            from = WatchTogetherCodes.sanitizeId(from).orEmpty(),
            ts = ts.coerceAtLeast(0L),
            payload = payload,
        ),
    )

    fun encode(envelope: WatchTogetherEnvelope): String {
        val body = JSONObject()
        when (val p = envelope.payload) {
            is WatchTogetherPayload.Join -> {
                val safeCode = if (p.code.isBlank()) {
                    ""
                } else {
                    WatchTogetherCodes.normalizeAndValidateCode(p.code) ?: WatchTogetherCodes.filterCodeInput(p.code)
                }
                body.put("code", safeCode)
                body.put("nickname", WatchTogetherCodes.sanitizeNickname(p.nickname))
                p.memberId?.let { WatchTogetherCodes.sanitizeId(it) }?.let { body.put("memberId", it) }
            }

            is WatchTogetherPayload.RoomJoined -> {
                body.put("code", WatchTogetherCodes.normalizeAndValidateCode(p.code) ?: p.code)
                body.put("memberId", p.memberId)
                body.put("hostId", p.hostId)
                body.put("members", encodeMembers(p.members))
                p.turnConfig?.let { body.put("turnConfig", encodeTurnConfig(it)) }
            }

            is WatchTogetherPayload.RoomFull -> {
                if (p.code.isNotBlank()) {
                    body.put("code", WatchTogetherCodes.normalizeAndValidateCode(p.code) ?: p.code)
                }
            }

            is WatchTogetherPayload.RoomState -> {
                body.put("members", encodeMembers(p.members))
                body.put("hostId", p.hostId)
            }

            is WatchTogetherPayload.HostState -> {
                body.put("animeId", WatchTogetherCodes.sanitizeAnimeId(p.animeId).orEmpty())
                body.put("episodeNumber", p.episodeNumber.coerceIn(1, WatchTogetherProtocol.MAX_EPISODE_NUMBER))
                body.put("positionMs", p.positionMs.coerceIn(0L, WatchTogetherProtocol.MAX_POSITION_MS))
                body.put("playing", p.playing)
                val safeSpeed = if (p.speed.isNaN() || p.speed.isInfinite()) {
                    1.0f
                } else {
                    p.speed.coerceIn(WatchTogetherProtocol.MIN_SPEED, WatchTogetherProtocol.MAX_SPEED)
                }
                body.put("speed", safeSpeed.toDouble())
            }

            WatchTogetherPayload.IntentPlay -> Unit

            WatchTogetherPayload.IntentPause -> Unit

            is WatchTogetherPayload.IntentSeek -> {
                body.put("positionMs", p.positionMs.coerceIn(0L, WatchTogetherProtocol.MAX_POSITION_MS))
            }

            is WatchTogetherPayload.IntentEpisode -> {
                body.put("animeId", WatchTogetherCodes.sanitizeAnimeId(p.animeId).orEmpty())
                body.put("episodeNumber", p.episodeNumber.coerceIn(1, WatchTogetherProtocol.MAX_EPISODE_NUMBER))
            }

            is WatchTogetherPayload.Reaction -> {
                val safeEmoji = if (p.emoji in WatchTogetherProtocol.ALLOWED_REACTION_SET) {
                    p.emoji
                } else {
                    WatchTogetherProtocol.ALLOWED_REACTIONS.first()
                }
                body.put("emoji", safeEmoji)
            }

            is WatchTogetherPayload.Buffering -> {
                body.put("isBuffering", p.isBuffering)
            }

            WatchTogetherPayload.Leave -> Unit

            is WatchTogetherPayload.ErrorNotice -> {
                body.put("reason", WatchTogetherCodes.sanitizePlainText(p.reason, 48))
            }

            is WatchTogetherPayload.Chat -> {
                body.put("text", WatchTogetherCodes.sanitizePlainText(p.text, WatchTogetherProtocol.MAX_CHAT_LENGTH))
            }

            is WatchTogetherPayload.VoiceSignal -> {
                body.put("to", WatchTogetherCodes.sanitizeId(p.to).orEmpty())
                runCatching { JSONObject(p.signal) }.getOrNull()?.let { body.put("payload", it) }
            }

            is WatchTogetherPayload.VoiceState -> {
                body.put("micMuted", p.micMuted)
                body.put("inVoice", p.inVoice)
                if (p.invite && p.inVoice) body.put("invite", true)
            }

            is WatchTogetherPayload.EpisodeRequest -> {
                body.put("animeId", WatchTogetherCodes.sanitizeAnimeId(p.animeId).orEmpty())
                body.put("episodeNumber", p.episodeNumber.coerceIn(1, WatchTogetherProtocol.MAX_EPISODE_NUMBER))
            }

            is WatchTogetherPayload.EpisodeRequestResult -> {
                body.put("approved", p.approved)
                body.put("animeId", WatchTogetherCodes.sanitizeAnimeId(p.animeId).orEmpty())
                body.put("episodeNumber", p.episodeNumber.coerceIn(1, WatchTogetherProtocol.MAX_EPISODE_NUMBER))
            }
        }

        // Envelope-level directed routing (never overwrites a payload-owned `to`).
        if (!body.has("to") && envelope.to.isNotBlank()) {
            body.put("to", WatchTogetherCodes.sanitizeId(envelope.to).orEmpty())
        }

        return JSONObject().apply {
            put("v", envelope.version)
            put("type", envelope.payload.type)
            put("from", WatchTogetherCodes.sanitizeId(envelope.from).orEmpty())
            put("ts", envelope.ts.coerceAtLeast(0L))
            put("body", body)
        }.toString()
    }

    fun decode(rawJson: String?): WatchTogetherEnvelope? {
        if (rawJson.isNullOrBlank()) return null
        if (rawJson.toByteArray(Charsets.UTF_8).size > WatchTogetherProtocol.MAX_MESSAGE_BYTES) return null

        return runCatching {
            val jo = JSONObject(rawJson)
            if (jo.optInt("v", -1) != WatchTogetherProtocol.PROTOCOL_VERSION) return null
            val type = jo.optString("type").trim()
            if (type.isBlank() || type.length > 48) return null
            val ts = if (jo.has("ts") && !jo.isNull("ts")) {
                val rawTs = jo.optLong("ts", Long.MIN_VALUE)
                if (rawTs < 0L) return null
                rawTs
            } else {
                0L
            }
            val fromRaw = jo.optString("from", "").trim()
            val from = if (fromRaw.isEmpty()) "" else (WatchTogetherCodes.sanitizeId(fromRaw) ?: return null)
            val body = jo.optJSONObject("body") ?: JSONObject()

            val payload: WatchTogetherPayload = when (type) {
                WatchTogetherProtocol.TYPE_JOIN -> {
                    val codeRaw = body.optString("code", "").trim()
                    val code = if (codeRaw.isEmpty()) {
                        ""
                    } else {
                        WatchTogetherCodes.normalizeAndValidateCode(codeRaw) ?: return null
                    }
                    val nickname = WatchTogetherCodes.sanitizeNickname(body.optString("nickname"))
                    val memberId = body.optString("memberId").trim()
                        .takeIf { it.isNotEmpty() }
                        ?.let { WatchTogetherCodes.sanitizeId(it) ?: return null }
                    WatchTogetherPayload.Join(code = code, nickname = nickname, memberId = memberId)
                }

                WatchTogetherProtocol.TYPE_ROOM_JOINED -> {
                    val code = WatchTogetherCodes.normalizeAndValidateCode(body.optString("code")) ?: return null
                    val memberId = WatchTogetherCodes.sanitizeId(body.optString("memberId")) ?: return null
                    val hostId = WatchTogetherCodes.sanitizeId(body.optString("hostId")) ?: return null
                    val members = decodeMembers(body.optJSONArray("members"))
                    WatchTogetherPayload.RoomJoined(
                        code = code,
                        memberId = memberId,
                        hostId = hostId,
                        members = members,
                        turnConfig = decodeTurnConfig(body.optJSONObject("turnConfig")),
                    )
                }

                WatchTogetherProtocol.TYPE_ROOM_FULL -> {
                    val rawCode = body.optString("code", "").trim()
                    val code = if (rawCode.isEmpty()) "" else WatchTogetherCodes.normalizeAndValidateCode(rawCode).orEmpty()
                    WatchTogetherPayload.RoomFull(code = code)
                }

                WatchTogetherProtocol.TYPE_ROOM_STATE -> {
                    val hostId = WatchTogetherCodes.sanitizeId(body.optString("hostId")) ?: return null
                    val members = decodeMembers(body.optJSONArray("members"))
                    WatchTogetherPayload.RoomState(members = members, hostId = hostId)
                }

                WatchTogetherProtocol.TYPE_HOST_STATE -> {
                    val animeId = WatchTogetherCodes.sanitizeAnimeId(body.optString("animeId")) ?: return null
                    val epNum = readStrictInt(body, "episodeNumber") ?: return null
                    if (epNum !in 1..WatchTogetherProtocol.MAX_EPISODE_NUMBER) return null
                    val rawPos = readStrictLong(body, "positionMs") ?: return null
                    val posMs = rawPos.coerceIn(0L, WatchTogetherProtocol.MAX_POSITION_MS)
                    val playing = body.opt("playing") as? Boolean ?: return null
                    val rawSpeed = readStrictDouble(body, "speed") ?: return null
                    if (rawSpeed.isNaN() || rawSpeed.isInfinite()) return null
                    val speed = rawSpeed.toFloat().coerceIn(WatchTogetherProtocol.MIN_SPEED, WatchTogetherProtocol.MAX_SPEED)
                    WatchTogetherPayload.HostState(
                        animeId = animeId,
                        episodeNumber = epNum,
                        positionMs = posMs,
                        playing = playing,
                        speed = speed,
                    )
                }

                WatchTogetherProtocol.TYPE_INTENT_PLAY -> WatchTogetherPayload.IntentPlay

                WatchTogetherProtocol.TYPE_INTENT_PAUSE -> WatchTogetherPayload.IntentPause

                WatchTogetherProtocol.TYPE_INTENT_SEEK -> {
                    val rawPos = readStrictLong(body, "positionMs") ?: return null
                    WatchTogetherPayload.IntentSeek(
                        positionMs = rawPos.coerceIn(0L, WatchTogetherProtocol.MAX_POSITION_MS),
                    )
                }

                WatchTogetherProtocol.TYPE_INTENT_EPISODE -> {
                    val animeId = WatchTogetherCodes.sanitizeAnimeId(body.optString("animeId")) ?: return null
                    val epNum = readStrictInt(body, "episodeNumber") ?: return null
                    if (epNum !in 1..WatchTogetherProtocol.MAX_EPISODE_NUMBER) return null
                    WatchTogetherPayload.IntentEpisode(animeId = animeId, episodeNumber = epNum)
                }

                WatchTogetherProtocol.TYPE_REACTION -> {
                    val emoji = body.optString("emoji").trim()
                    if (emoji !in WatchTogetherProtocol.ALLOWED_REACTION_SET) return null
                    WatchTogetherPayload.Reaction(emoji = emoji)
                }

                WatchTogetherProtocol.TYPE_BUFFERING -> {
                    val isBuffering = body.opt("isBuffering") as? Boolean ?: return null
                    WatchTogetherPayload.Buffering(isBuffering = isBuffering)
                }

                WatchTogetherProtocol.TYPE_LEAVE -> WatchTogetherPayload.Leave

                WatchTogetherProtocol.TYPE_ERROR -> {
                    val reason = WatchTogetherCodes.sanitizePlainText(body.optString("reason"), 48)
                    if (reason.isBlank()) return null
                    WatchTogetherPayload.ErrorNotice(reason = reason)
                }

                WatchTogetherProtocol.TYPE_CHAT -> {
                    val text = WatchTogetherCodes.sanitizePlainText(
                        body.optString("text"),
                        WatchTogetherProtocol.MAX_CHAT_LENGTH,
                    )
                    if (text.isEmpty()) return null
                    WatchTogetherPayload.Chat(text = text)
                }

                WatchTogetherProtocol.TYPE_VOICE_SIGNAL -> {
                    val to = WatchTogetherCodes.sanitizeId(body.optString("to")) ?: return null
                    val signal = body.optJSONObject("payload") ?: return null
                    if (signal.toString().toByteArray(Charsets.UTF_8).size > WatchTogetherProtocol.MAX_SIGNAL_PAYLOAD_BYTES) {
                        return null
                    }
                    WatchTogetherPayload.VoiceSignal(to = to, signal = signal.toString())
                }

                WatchTogetherProtocol.TYPE_VOICE_STATE -> {
                    val micMuted = body.opt("micMuted") as? Boolean ?: return null
                    // Legacy clients announce only micMuted. A mute change is never an invitation.
                    val inVoice = if (body.has("inVoice")) (body.opt("inVoice") as? Boolean ?: return null) else true
                    val invite = if (body.has("invite")) (body.opt("invite") as? Boolean ?: return null) else false
                    if (invite && !inVoice) return null
                    WatchTogetherPayload.VoiceState(micMuted, inVoice, invite)
                }

                WatchTogetherProtocol.TYPE_EPISODE_REQUEST -> {
                    val animeId = WatchTogetherCodes.sanitizeAnimeId(body.optString("animeId")) ?: return null
                    val epNum = readStrictInt(body, "episodeNumber") ?: return null
                    if (epNum !in 1..WatchTogetherProtocol.MAX_EPISODE_NUMBER) return null
                    WatchTogetherPayload.EpisodeRequest(animeId = animeId, episodeNumber = epNum)
                }

                WatchTogetherProtocol.TYPE_EPISODE_REQUEST_RESULT -> {
                    val approved = body.opt("approved") as? Boolean ?: return null
                    val animeId = WatchTogetherCodes.sanitizeAnimeId(body.optString("animeId")) ?: return null
                    val epNum = readStrictInt(body, "episodeNumber") ?: return null
                    if (epNum !in 1..WatchTogetherProtocol.MAX_EPISODE_NUMBER) return null
                    WatchTogetherPayload.EpisodeRequestResult(approved = approved, animeId = animeId, episodeNumber = epNum)
                }

                else -> return null
            }

            WatchTogetherEnvelope(
                version = WatchTogetherProtocol.PROTOCOL_VERSION,
                type = type,
                from = from,
                ts = ts,
                payload = payload,
            )
        }.getOrNull()
    }

    private fun encodeMembers(members: List<WatchTogetherMember>): JSONArray {
        val arr = JSONArray()
        members.take(WatchTogetherProtocol.MAX_MEMBERS).forEach { member ->
            arr.put(
                JSONObject().apply {
                    put("id", member.id)
                    put("nickname", WatchTogetherCodes.sanitizeNickname(member.nickname))
                    put("joinedAtMs", member.joinedAtMs.coerceAtLeast(0L))
                    put("connected", member.connected)
                },
            )
        }
        return arr
    }

    private fun decodeMembers(arr: JSONArray?): List<WatchTogetherMember> {
        if (arr == null) return emptyList()
        val seenIds = HashSet<String>(WatchTogetherProtocol.MAX_MEMBERS)
        return buildList {
            for (i in 0 until arr.length()) {
                if (size >= WatchTogetherProtocol.MAX_MEMBERS) break
                val item = arr.optJSONObject(i) ?: continue
                val id = WatchTogetherCodes.sanitizeId(item.optString("id")) ?: continue
                if (!seenIds.add(id)) continue
                val nickname = WatchTogetherCodes.sanitizeNickname(item.optString("nickname"))
                val joinedAtMs = item.optLong("joinedAtMs", 0L).coerceAtLeast(0L)
                val connected = item.optBoolean("connected", true)
                add(
                    WatchTogetherMember(
                        id = id,
                        nickname = nickname,
                        joinedAtMs = joinedAtMs,
                        connected = connected,
                    ),
                )
            }
        }
    }

    private fun encodeTurnConfig(config: WatchTogetherTurnConfig): JSONObject {
        return JSONObject().apply {
            put("urls", JSONArray().apply { config.urls.take(8).forEach { put(it) } })
            put("username", WatchTogetherCodes.sanitizePlainText(config.username, 128))
            put("credential", WatchTogetherCodes.sanitizePlainText(config.credential, 256))
        }
    }

    /** Lenient: a malformed turnConfig degrades to STUN-only instead of failing the whole message. */
    private fun decodeTurnConfig(obj: JSONObject?): WatchTogetherTurnConfig? {
        if (obj == null) return null
        val arr = obj.optJSONArray("urls") ?: return null
        val urls = buildList {
            for (i in 0 until arr.length()) {
                val url = arr.optString(i).trim()
                if (url.isNotEmpty()) add(url.take(256))
            }
        }
        if (urls.isEmpty()) return null
        return WatchTogetherTurnConfig(
            urls = urls.take(8),
            username = WatchTogetherCodes.sanitizePlainText(obj.optString("username"), 128),
            credential = WatchTogetherCodes.sanitizePlainText(obj.optString("credential"), 256),
        )
    }

    private fun readStrictInt(obj: JSONObject, key: String): Int? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val num = obj.opt(key) as? Number ?: return null
        val d = num.toDouble()
        if (d.isNaN() || d.isInfinite() || d < Int.MIN_VALUE || d > Int.MAX_VALUE) return null
        return num.toInt()
    }

    private fun readStrictLong(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val num = obj.opt(key) as? Number ?: return null
        val d = num.toDouble()
        if (d.isNaN() || d.isInfinite()) return null
        return num.toLong()
    }

    private fun readStrictDouble(obj: JSONObject, key: String): Double? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val num = obj.opt(key) as? Number ?: return null
        return num.toDouble()
    }
}
