package com.kanime.app.ui.player.anime

/**
 * Lightweight anime picture color grading presets executed in a single GLSL pass
 * alongside (or independent of) Anime4K shaders.
 */
enum class AnimeColorProfile(
    val id: String,
    val label: String,
    val description: String,
    val saturation: Float,
    val contrast: Float,
    val brightness: Float,
    val shadowLift: Float,
    val warmth: Float,
) {
    NATURAL(
        id = "natural",
        label = "Natural",
        description = "Original studio color grading",
        saturation = 1.0f,
        contrast = 1.0f,
        brightness = 0.0f,
        shadowLift = 0.0f,
        warmth = 0.0f,
    ),
    VIVID(
        id = "vivid",
        label = "Vivid Anime",
        description = "Richer cel colors & crisp ink contrast",
        saturation = 1.20f,
        contrast = 1.08f,
        brightness = 0.01f,
        shadowLift = 0.02f,
        warmth = 0.0f,
    ),
    CINEMA(
        id = "cinema",
        label = "Cinema",
        description = "Deeper contrast & balanced theatrical tone",
        saturation = 1.06f,
        contrast = 1.12f,
        brightness = -0.015f,
        shadowLift = 0.0f,
        warmth = 0.04f,
    ),
    DARK_LIFT(
        id = "dark_lift",
        label = "Dark-Scene Lift",
        description = "Raises crushed shadow detail in dark episodes",
        saturation = 1.05f,
        contrast = 0.96f,
        brightness = 0.025f,
        shadowLift = 0.22f,
        warmth = 0.0f,
    ),
    NIGHT_WARM(
        id = "night_warm",
        label = "Night Warm",
        description = "Warmer white point & softer glare for dark rooms",
        saturation = 0.94f,
        contrast = 0.96f,
        brightness = -0.02f,
        shadowLift = 0.05f,
        warmth = 0.24f,
    );

    companion object {
        fun fromId(id: String?): AnimeColorProfile =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NATURAL
    }
}

/**
 * Lock-free live render parameters read each frame on the OpenGL render thread so switching
 * color profiles or dragging the Before/After split slider updates instantly without rebuilding ExoPlayer.
 */
internal class AnimeLiveRenderState(
    colorProfile: AnimeColorProfile = AnimeColorProfile.NATURAL,
    splitCompareRatio: Float = -1f,
) {
    @Volatile
    var colorProfile: AnimeColorProfile = colorProfile

    /** `-1f` disables split preview; `0f..1f` sets divider X position (Left = Original, Right = Enhanced). */
    @Volatile
    var splitCompareRatio: Float = splitCompareRatio

    /**
     * Frame rate of the stream currently playing, published by the player as soon as the video
     * format is known. The Anime4K quality governor uses it to detect a pipeline that renders
     * slower than the episode and would otherwise freeze the picture while audio keeps playing.
     */
    @Volatile
    var targetFrameRate: Float = 0f

    /** Active ExoPlayer playback speed so 60fps interpolation matches real-time pace. */
    @Volatile
    var playbackSpeed: Float = 1.0f

    /** True if the GPU could not sustain 60fps motion synthesis and bypassed gracefully. */
    @Volatile
    var smoothMotionDegraded: Boolean = false
}
