package com.kanime.app.data.watchtogether

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** Local playback gains. They are never broadcast to the room. */
data class WatchTogetherVolumes(
    val anime: Int = 100,
    val voice: Int = 100,
) {
    fun bounded() = copy(anime = anime.coerceIn(0, 100), voice = voice.coerceIn(0, 100))
}

data class WatchTogetherPrefs(
    val lastNickname: String = "",
    val lastRelayUrl: String = WatchTogetherClient.DEFAULT_RELAY_URL,
    val lastJoinCode: String = "",
    val voicePushToTalk: Boolean = false,
    val volumes: WatchTogetherVolumes = WatchTogetherVolumes(),
)

/**
 * Stores connection details, push-to-talk and local playback volumes via SharedPreferences.
 * No message history or room transcripts are ever stored.
 */
object WatchTogetherPrefsStore {
    private const val PREFS_NAME = "kanime_watch_together_prefs"
    private const val KEY_PREFS_JSON = "watch_together_prefs_v1"

    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow(WatchTogetherPrefs())
    val stateFlow: StateFlow<WatchTogetherPrefs> = _state.asStateFlow()

    private val persistExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "KAnime-WatchTogetherPrefsIO").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val decoded = decodePrefs(sp.getString(KEY_PREFS_JSON, null))
        val current = _state.value
        val merged = WatchTogetherPrefs(
            lastNickname = current.lastNickname.ifBlank { decoded.lastNickname },
            lastRelayUrl = if (current.lastRelayUrl != WatchTogetherClient.DEFAULT_RELAY_URL) {
                current.lastRelayUrl
            } else {
                decoded.lastRelayUrl
            },
            lastJoinCode = current.lastJoinCode.ifBlank { decoded.lastJoinCode },
            voicePushToTalk = current.voicePushToTalk || decoded.voicePushToTalk,
            volumes = if (current.volumes == WatchTogetherVolumes()) decoded.volumes else current.volumes,
        )
        _state.value = merged
        prefs = sp
    }

    fun get(): WatchTogetherPrefs = _state.value

    @Synchronized
    fun update(
        nickname: String? = null,
        relayUrl: String? = null,
        joinCode: String? = null,
        voicePushToTalk: Boolean? = null,
        volumes: WatchTogetherVolumes? = null,
    ) {
        val current = _state.value
        val nextNickname = if (nickname != null) {
            WatchTogetherCodes.sanitizePlainText(nickname, WatchTogetherProtocol.MAX_NICKNAME_LENGTH)
        } else {
            current.lastNickname
        }
        val nextRelayUrl = if (relayUrl != null) {
            relayUrl.trim().take(256).ifBlank { WatchTogetherClient.DEFAULT_RELAY_URL }
        } else {
            current.lastRelayUrl
        }
        val nextJoinCode = if (joinCode != null) {
            WatchTogetherCodes.normalizeAndValidateCode(joinCode) ?: WatchTogetherCodes.filterCodeInput(joinCode)
        } else {
            current.lastJoinCode
        }
        val updated = WatchTogetherPrefs(
            lastNickname = nextNickname,
            lastRelayUrl = nextRelayUrl,
            lastJoinCode = nextJoinCode,
            voicePushToTalk = voicePushToTalk ?: current.voicePushToTalk,
            volumes = volumes?.bounded() ?: current.volumes,
        )
        _state.value = updated
        val targetPrefs = prefs ?: return
        val encoded = encodePrefs(updated)
        persistExecutor.execute {
            targetPrefs.edit().putString(KEY_PREFS_JSON, encoded).apply()
        }
    }

    internal fun resetForTests() {
        synchronized(this) {
            prefs = null
            _state.value = WatchTogetherPrefs()
        }
    }

    internal fun encodePrefs(value: WatchTogetherPrefs): String = JSONObject().apply {
        put("lastNickname", value.lastNickname)
        put("lastRelayUrl", value.lastRelayUrl)
        put("lastJoinCode", value.lastJoinCode)
        put("voicePushToTalk", value.voicePushToTalk)
        put("animeVolume", value.volumes.anime)
        put("voiceVolume", value.volumes.voice)
    }.toString()

    internal fun decodePrefs(raw: String?): WatchTogetherPrefs {
        if (raw.isNullOrBlank()) return WatchTogetherPrefs()
        return runCatching {
            val jo = JSONObject(raw)
            val nick = WatchTogetherCodes.sanitizePlainText(
                jo.optString("lastNickname", ""),
                WatchTogetherProtocol.MAX_NICKNAME_LENGTH,
            )
            val url = jo.optString("lastRelayUrl", WatchTogetherClient.DEFAULT_RELAY_URL)
                .trim()
                .take(256)
                .ifBlank { WatchTogetherClient.DEFAULT_RELAY_URL }
            val code = WatchTogetherCodes.normalizeAndValidateCode(jo.optString("lastJoinCode", ""))
                ?: WatchTogetherCodes.filterCodeInput(jo.optString("lastJoinCode", ""))
            WatchTogetherPrefs(
                lastNickname = nick,
                lastRelayUrl = url,
                lastJoinCode = code,
                voicePushToTalk = jo.optBoolean("voicePushToTalk", false),
                volumes = WatchTogetherVolumes(
                    anime = jo.optInt("animeVolume", 100),
                    voice = jo.optInt("voiceVolume", 100),
                ).bounded(),
            )
        }.getOrDefault(WatchTogetherPrefs())
    }
}
