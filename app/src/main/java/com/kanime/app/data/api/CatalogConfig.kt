package com.kanime.app.data.api

import android.content.Context
import android.content.SharedPreferences
import com.kanime.app.BuildConfig
import com.kanime.app.ui.player.CaptionBackground
import com.kanime.app.ui.player.CaptionColor
import com.kanime.app.ui.player.CaptionEdgeStyle
import com.kanime.app.ui.player.CaptionFont
import com.kanime.app.ui.player.CaptionPosition
import com.kanime.app.ui.player.CaptionStyleSettings
import com.kanime.app.ui.player.CaptionTextSize
import com.kanime.app.ui.player.SoundBoostLevel
import com.kanime.app.ui.player.anime.AnimeColorProfile
import com.kanime.app.ui.player.anime.AnimeSharpenStrength
import com.kanime.app.ui.player.anime.AnimeUpscaleQuality
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Cache
import org.json.JSONArray
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Shared HTTP client & runtime catalog / playback configuration.
 */
object CatalogConfig {

    private const val PREFS_NAME = "kanime_catalog_prefs"
    private const val KEY_TMDB_API_KEY = "tmdb_api_key"
    private const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
    private const val KEY_SPOILER_FREE = "spoiler_free"
    private const val KEY_SOUND_BOOST_DB = "sound_boost_db"
    private const val KEY_ANIME4K_UPSCALE = "anime4k_upscale_enabled"
    private const val KEY_LINE_SHARPENING = "anime_line_sharpening"
    private const val KEY_ANIME4K_QUALITY = "anime4k_upscale_quality"
    private const val KEY_SHARPEN_STRENGTH = "anime_sharpen_strength"
    private const val KEY_ANIME_DEBAND = "anime4k_deband_enabled"
    private const val KEY_ANIME_TARGET_4K = "anime4k_target_4k_enabled"
    private const val KEY_ANIME_COLOR_PROFILE = "anime_color_profile"
    private const val KEY_SMOOTH_MOTION_60FPS = "smooth_motion_60fps"
    private const val KEY_MATCH_FRAME_RATE = "match_display_frame_rate"
    private const val KEY_AUDIO_PASSTHROUGH = "audio_passthrough_enabled"
    private const val KEY_DOWNLOAD_WIFI_ONLY = "download_wifi_only"
    private const val KEY_NIGHT_MODE_AUDIO = "night_mode_audio"
    private const val KEY_AUTO_SKIP_SEGMENTS = "auto_skip_intro_outro"
    private const val KEY_REMEMBER_ANIME_PREFS = "remember_anime_prefs"
    private const val KEY_SHADERS_DEFAULT_OFF_MIGRATED = "anime_shaders_default_off_v1"
    private const val KEY_GPU_TIER_GATED_V2 = "kanime_gpu_tier_gated_v2"
    private const val KEY_ENHANCEMENT_SAFE_DEFAULTS_V3 = "kanime_enhancement_safe_defaults_v3"
    private const val KEY_CAPTION_FONT = "caption_font"
    private const val KEY_CAPTION_SIZE = "caption_size"
    private const val KEY_CAPTION_COLOR = "caption_color"
    private const val KEY_CAPTION_EDGE = "caption_edge"
    private const val KEY_CAPTION_BG = "caption_bg"
    private const val KEY_CAPTION_POSITION = "caption_position"
    private const val KEY_CAPTION_BOLD = "caption_bold"
    private const val KEY_CAPTION_PRESERVE_STYLES = "caption_preserve_styles"
    private const val KEY_RECENT_SEARCHES = "recent_search_queries_v1"
    private const val MAX_RECENT_SEARCHES = 8

    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    const val MOBILE_USER_AGENT =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"

    private var prefs: SharedPreferences? = null
    private var appCacheDir: File? = null

    private val _tmdbApiKey = MutableStateFlow(BuildConfig.TMDB_API_KEY.trim())
    val tmdbApiKeyFlow: StateFlow<String> = _tmdbApiKey.asStateFlow()

    val tmdbApiKey: String
        get() = _tmdbApiKey.value

    private val _autoPlayNext = MutableStateFlow(true)
    val autoPlayNextFlow: StateFlow<Boolean> = _autoPlayNext.asStateFlow()

    val autoPlayNext: Boolean
        get() = _autoPlayNext.value

    private val _spoilerFree = MutableStateFlow(false)
    val spoilerFreeFlow = _spoilerFree.asStateFlow()

    private val _soundBoostLevel = MutableStateFlow(SoundBoostLevel.OFF)
    internal val soundBoostLevelFlow = _soundBoostLevel.asStateFlow()

    private val _animeUpscaleEnabled = MutableStateFlow(false)
    val animeUpscaleEnabledFlow: StateFlow<Boolean> = _animeUpscaleEnabled.asStateFlow()

    val animeUpscaleEnabled: Boolean
        get() = _animeUpscaleEnabled.value

    private val _animeLineSharpening = MutableStateFlow(false)
    val animeLineSharpeningFlow: StateFlow<Boolean> = _animeLineSharpening.asStateFlow()

    val animeLineSharpening: Boolean
        get() = _animeLineSharpening.value

    private val _animeUpscaleQuality = MutableStateFlow(AnimeUpscaleQuality.AUTO)
    val animeUpscaleQualityFlow: StateFlow<AnimeUpscaleQuality> = _animeUpscaleQuality.asStateFlow()

    val animeUpscaleQuality: AnimeUpscaleQuality
        get() = _animeUpscaleQuality.value

    private val _animeSharpenStrength = MutableStateFlow(AnimeSharpenStrength.BALANCED)
    val animeSharpenStrengthFlow: StateFlow<AnimeSharpenStrength> = _animeSharpenStrength.asStateFlow()

    val animeSharpenStrength: AnimeSharpenStrength
        get() = _animeSharpenStrength.value

    private val _animeDebandEnabled = MutableStateFlow(true)
    val animeDebandEnabledFlow: StateFlow<Boolean> = _animeDebandEnabled.asStateFlow()

    val animeDebandEnabled: Boolean
        get() = _animeDebandEnabled.value

    private val _animeTarget4kEnabled = MutableStateFlow(false)
    val animeTarget4kEnabledFlow: StateFlow<Boolean> = _animeTarget4kEnabled.asStateFlow()

    val animeTarget4kEnabled: Boolean
        get() = _animeTarget4kEnabled.value

    private val _animeColorProfile = MutableStateFlow(AnimeColorProfile.NATURAL)
    val animeColorProfileFlow: StateFlow<AnimeColorProfile> = _animeColorProfile.asStateFlow()

    val animeColorProfile: AnimeColorProfile
        get() = _animeColorProfile.value

    private val _smoothMotion60Fps = MutableStateFlow(false)
    val smoothMotion60FpsFlow: StateFlow<Boolean> = _smoothMotion60Fps.asStateFlow()

    val smoothMotion60Fps: Boolean
        get() = _smoothMotion60Fps.value

    private val _matchDisplayFrameRate = MutableStateFlow(true)
    val matchDisplayFrameRateFlow: StateFlow<Boolean> = _matchDisplayFrameRate.asStateFlow()

    val matchDisplayFrameRate: Boolean
        get() = _matchDisplayFrameRate.value

    // Dolby bitstream (passthrough) output: off decodes Dolby tracks on-device (keeps the PCM
    // session effects working), on prefers the untouched AC-3/E-AC-3/Atmos bitstream for
    // soundbars, TV boxes & AVRs. See DolbyPassthroughOutputProvider.
    private val _audioPassthroughEnabled = MutableStateFlow(false)
    val audioPassthroughFlow: StateFlow<Boolean> = _audioPassthroughEnabled.asStateFlow()

    val audioPassthroughEnabled: Boolean
        get() = _audioPassthroughEnabled.value

    // Offline downloads only fetch over unmetered networks by default so episode downloads
    // never silently burn through a mobile data plan.
    private val _downloadWifiOnly = MutableStateFlow(true)
    val downloadWifiOnlyFlow: StateFlow<Boolean> = _downloadWifiOnly.asStateFlow()

    val downloadWifiOnly: Boolean
        get() = _downloadWifiOnly.value

    private val _nightModeAudio = MutableStateFlow(false)
    val nightModeAudioFlow: StateFlow<Boolean> = _nightModeAudio.asStateFlow()

    val nightModeAudio: Boolean
        get() = _nightModeAudio.value

    private val _autoSkipIntroOutro = MutableStateFlow(false)
    val autoSkipIntroOutroFlow: StateFlow<Boolean> = _autoSkipIntroOutro.asStateFlow()

    val autoSkipIntroOutro: Boolean
        get() = _autoSkipIntroOutro.value

    private val _rememberAnimePrefs = MutableStateFlow(true)
    val rememberAnimePrefsFlow: StateFlow<Boolean> = _rememberAnimePrefs.asStateFlow()

    val rememberAnimePrefs: Boolean
        get() = _rememberAnimePrefs.value

    private val _captionStyle = MutableStateFlow(CaptionStyleSettings())
    val captionStyleFlow: StateFlow<CaptionStyleSettings> = _captionStyle.asStateFlow()

    val captionStyle: CaptionStyleSettings
        get() = _captionStyle.value

    private val _recentSearches = MutableStateFlow<List<String>>(emptyList())
    val recentSearchesFlow: StateFlow<List<String>> = _recentSearches.asStateFlow()

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder().apply {
            appCacheDir?.let { dir ->
                cache(Cache(File(dir, "http_cache"), 50L * 1024L * 1024L))
            }
        }
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    internal fun resetForTests() {
        prefs = null
    }

    fun init(context: Context) {
        if (prefs != null) return
        appCacheDir = context.applicationContext.cacheDir
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        val saved = sp.getString(KEY_TMDB_API_KEY, null)?.trim()
        if (!saved.isNullOrBlank()) {
            _tmdbApiKey.value = saved
        } else if (BuildConfig.TMDB_API_KEY.isNotBlank()) {
            _tmdbApiKey.value = BuildConfig.TMDB_API_KEY.trim()
        }
        // The Anime4K pipeline is a heavy multi-pass GL effect running on the video render thread.
        // Defaulting it on made playback freeze on devices that cannot sustain it, so it stays an
        // explicit opt-in from the player's Enhance sheet until it is proven smooth everywhere.
        if (!sp.getBoolean(KEY_GPU_TIER_GATED_V2, false)) {
            sp.edit()
                .putBoolean(KEY_ANIME4K_UPSCALE, false)
                .putBoolean(KEY_LINE_SHARPENING, false)
                .putBoolean(KEY_ANIME_DEBAND, false)
                .putString(KEY_ANIME4K_QUALITY, AnimeUpscaleQuality.FAST.id)
                .putBoolean(KEY_SHADERS_DEFAULT_OFF_MIGRATED, true)
                .putBoolean(KEY_GPU_TIER_GATED_V2, true)
                .apply()
        }
        // v2 auto-enabled the heaviest preset (KAnime CNN) on every non-low-tier device. Roll that
        // auto-enablement back exactly once, leaving users who picked their own preset untouched.
        if (!sp.getBoolean(KEY_ENHANCEMENT_SAFE_DEFAULTS_V3, false)) {
            val autoEnabledHeavyPipeline = sp.getBoolean(KEY_ANIME4K_UPSCALE, false) &&
                sp.getBoolean(KEY_LINE_SHARPENING, false) &&
                sp.getString(KEY_ANIME4K_QUALITY, null) == AnimeUpscaleQuality.KANIME_CNN.id
            if (autoEnabledHeavyPipeline) {
                sp.edit()
                    .putBoolean(KEY_ANIME4K_UPSCALE, false)
                    .putBoolean(KEY_LINE_SHARPENING, false)
                    .putBoolean(KEY_ANIME_DEBAND, false)
                    .putString(KEY_ANIME4K_QUALITY, AnimeUpscaleQuality.FAST.id)
                    .apply()
            }
            sp.edit().putBoolean(KEY_ENHANCEMENT_SAFE_DEFAULTS_V3, true).apply()
        }
        _autoPlayNext.value = sp.getBoolean(KEY_AUTO_PLAY_NEXT, true)
        _spoilerFree.value = sp.getBoolean(KEY_SPOILER_FREE, false)
        val boostDb = sp.getInt(KEY_SOUND_BOOST_DB, 0)
        _soundBoostLevel.value = SoundBoostLevel.entries.firstOrNull { it.decibels == boostDb } ?: SoundBoostLevel.OFF
        _animeUpscaleEnabled.value = sp.getBoolean(KEY_ANIME4K_UPSCALE, false)
        _animeLineSharpening.value = sp.getBoolean(KEY_LINE_SHARPENING, false)
        _animeUpscaleQuality.value = AnimeUpscaleQuality.fromId(sp.getString(KEY_ANIME4K_QUALITY, null))
        _animeSharpenStrength.value = AnimeSharpenStrength.fromId(sp.getString(KEY_SHARPEN_STRENGTH, null))
        _animeDebandEnabled.value = sp.getBoolean(KEY_ANIME_DEBAND, true)
        _animeTarget4kEnabled.value = sp.getBoolean(KEY_ANIME_TARGET_4K, false)
        _animeColorProfile.value = AnimeColorProfile.fromId(sp.getString(KEY_ANIME_COLOR_PROFILE, null))
        _smoothMotion60Fps.value = sp.getBoolean(KEY_SMOOTH_MOTION_60FPS, false)
        _matchDisplayFrameRate.value = sp.getBoolean(KEY_MATCH_FRAME_RATE, true)
        _audioPassthroughEnabled.value = sp.getBoolean(KEY_AUDIO_PASSTHROUGH, false)
        _downloadWifiOnly.value = sp.getBoolean(KEY_DOWNLOAD_WIFI_ONLY, true)
        _nightModeAudio.value = sp.getBoolean(KEY_NIGHT_MODE_AUDIO, false)
        _autoSkipIntroOutro.value = sp.getBoolean(KEY_AUTO_SKIP_SEGMENTS, false)
        _rememberAnimePrefs.value = sp.getBoolean(KEY_REMEMBER_ANIME_PREFS, true)
        _captionStyle.value = CaptionStyleSettings(
            font = CaptionFont.fromId(sp.getString(KEY_CAPTION_FONT, null)),
            textSize = CaptionTextSize.fromId(sp.getString(KEY_CAPTION_SIZE, null)),
            textColor = CaptionColor.fromId(sp.getString(KEY_CAPTION_COLOR, null)),
            edgeStyle = CaptionEdgeStyle.fromId(sp.getString(KEY_CAPTION_EDGE, null)),
            background = CaptionBackground.fromId(sp.getString(KEY_CAPTION_BG, null)),
            position = CaptionPosition.fromId(sp.getString(KEY_CAPTION_POSITION, null)),
            isBold = sp.getBoolean(KEY_CAPTION_BOLD, true),
            preserveEmbeddedStyles = sp.getBoolean(KEY_CAPTION_PRESERVE_STYLES, false)
        )
        _recentSearches.value = decodeRecentSearches(sp.getString(KEY_RECENT_SEARCHES, null))
    }

    fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        val updated = buildList {
            add(clean)
            for (item in _recentSearches.value) {
                if (!item.equals(clean, ignoreCase = true) && size < MAX_RECENT_SEARCHES) {
                    add(item)
                }
            }
        }
        persistRecentSearches(updated)
    }

    fun removeRecentSearch(query: String) {
        val updated = _recentSearches.value.filterNot { it.equals(query, ignoreCase = true) }
        persistRecentSearches(updated)
    }

    fun clearRecentSearches() {
        persistRecentSearches(emptyList())
    }

    private fun persistRecentSearches(queries: List<String>) {
        _recentSearches.value = queries
        val json = JSONArray().apply { queries.forEach { put(it) } }.toString()
        prefs?.edit()?.putString(KEY_RECENT_SEARCHES, json)?.apply()
    }

    private fun decodeRecentSearches(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList<String> {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i).trim()
                    if (value.isNotBlank() && none { it.equals(value, ignoreCase = true) }) {
                        add(value)
                    }
                    if (size >= MAX_RECENT_SEARCHES) break
                }
            }
        }.getOrDefault(emptyList())
    }

    fun updateCaptionStyle(transform: (CaptionStyleSettings) -> CaptionStyleSettings) {
        val updated = transform(_captionStyle.value)
        _captionStyle.value = updated
        prefs?.edit()
            ?.putString(KEY_CAPTION_FONT, updated.font.id)
            ?.putString(KEY_CAPTION_SIZE, updated.textSize.id)
            ?.putString(KEY_CAPTION_COLOR, updated.textColor.id)
            ?.putString(KEY_CAPTION_EDGE, updated.edgeStyle.id)
            ?.putString(KEY_CAPTION_BG, updated.background.id)
            ?.putString(KEY_CAPTION_POSITION, updated.position.id)
            ?.putBoolean(KEY_CAPTION_BOLD, updated.isBold)
            ?.putBoolean(KEY_CAPTION_PRESERVE_STYLES, updated.preserveEmbeddedStyles)
            ?.apply()
    }

    fun resetCaptionStyle() {
        updateCaptionStyle { CaptionStyleSettings() }
    }

    fun setAutoPlayNext(enabled: Boolean) {
        _autoPlayNext.value = enabled
        prefs?.edit()?.putBoolean(KEY_AUTO_PLAY_NEXT, enabled)?.apply()
    }

    fun setSpoilerFree(enabled: Boolean) {
        _spoilerFree.value = enabled
        prefs?.edit()?.putBoolean(KEY_SPOILER_FREE, enabled)?.apply()
    }

    internal fun setSoundBoostLevel(level: SoundBoostLevel) {
        _soundBoostLevel.value = level
        prefs?.edit()?.putInt(KEY_SOUND_BOOST_DB, level.decibels)?.apply()
    }

    fun setAnimeUpscaleEnabled(enabled: Boolean) {
        _animeUpscaleEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_ANIME4K_UPSCALE, enabled)?.apply()
    }

    fun setAnimeLineSharpening(enabled: Boolean) {
        _animeLineSharpening.value = enabled
        prefs?.edit()?.putBoolean(KEY_LINE_SHARPENING, enabled)?.apply()
    }

    fun setAnimeUpscaleQuality(quality: AnimeUpscaleQuality) {
        _animeUpscaleQuality.value = quality
        prefs?.edit()?.putString(KEY_ANIME4K_QUALITY, quality.id)?.apply()
    }

    fun setAnimeSharpenStrength(strength: AnimeSharpenStrength) {
        _animeSharpenStrength.value = strength
        prefs?.edit()?.putString(KEY_SHARPEN_STRENGTH, strength.id)?.apply()
    }

    fun setAnimeDebandEnabled(enabled: Boolean) {
        _animeDebandEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_ANIME_DEBAND, enabled)?.apply()
    }

    fun setAnimeTarget4kEnabled(enabled: Boolean) {
        _animeTarget4kEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_ANIME_TARGET_4K, enabled)?.apply()
    }

    fun setAnimeColorProfile(profile: AnimeColorProfile) {
        _animeColorProfile.value = profile
        prefs?.edit()?.putString(KEY_ANIME_COLOR_PROFILE, profile.id)?.apply()
    }

    fun setSmoothMotion60Fps(enabled: Boolean) {
        _smoothMotion60Fps.value = enabled
        prefs?.edit()?.putBoolean(KEY_SMOOTH_MOTION_60FPS, enabled)?.apply()
    }

    fun setMatchDisplayFrameRate(enabled: Boolean) {
        _matchDisplayFrameRate.value = enabled
        prefs?.edit()?.putBoolean(KEY_MATCH_FRAME_RATE, enabled)?.apply()
    }

    fun setAudioPassthroughEnabled(enabled: Boolean) {
        _audioPassthroughEnabled.value = enabled
        prefs?.edit()?.putBoolean(KEY_AUDIO_PASSTHROUGH, enabled)?.apply()
    }

    fun setDownloadWifiOnly(enabled: Boolean) {
        _downloadWifiOnly.value = enabled
        prefs?.edit()?.putBoolean(KEY_DOWNLOAD_WIFI_ONLY, enabled)?.apply()
    }

    fun setNightModeAudio(enabled: Boolean) {
        _nightModeAudio.value = enabled
        prefs?.edit()?.putBoolean(KEY_NIGHT_MODE_AUDIO, enabled)?.apply()
    }

    fun setAutoSkipIntroOutro(enabled: Boolean) {
        _autoSkipIntroOutro.value = enabled
        prefs?.edit()?.putBoolean(KEY_AUTO_SKIP_SEGMENTS, enabled)?.apply()
    }

    fun setRememberAnimePrefs(enabled: Boolean) {
        _rememberAnimePrefs.value = enabled
        prefs?.edit()?.putBoolean(KEY_REMEMBER_ANIME_PREFS, enabled)?.apply()
    }

    fun setTmdbApiKey(key: String) {
        val trimmed = key.trim()
        _tmdbApiKey.value = trimmed
        prefs?.edit()?.putString(KEY_TMDB_API_KEY, trimmed)?.apply()
        CatalogCache.clear()
    }
}
