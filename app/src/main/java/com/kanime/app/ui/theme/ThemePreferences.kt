package com.kanime.app.ui.theme

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val id: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromId(id: String?): ThemeMode =
            entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class ThemeStyle(val id: String) {
    CLASSIC("default"),
    FROSTED_GLASS("frosted_glass"),
    LIQUID_GLASS("liquid_glass"),
    CHRISTMAS("christmas");

    companion object {
        fun fromId(id: String?, legacyChristmas: Boolean = false): ThemeStyle =
            if (id == null && legacyChristmas) CHRISTMAS
            else entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

object ThemePreferences {
    const val DEFAULT_DYNAMIC_COLOR = true
    private const val PREFS_NAME = "kanime_ui_theme_prefs"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_DYNAMIC_COLOR = "dynamic_color"
    private const val KEY_CHRISTMAS_THEME = "christmas_theme"
    private const val KEY_THEME_STYLE = "theme_style"

    private var prefs: SharedPreferences? = null

    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeModeFlow: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = MutableStateFlow(DEFAULT_DYNAMIC_COLOR)
    val dynamicColorFlow: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _themeStyle = MutableStateFlow(ThemeStyle.CLASSIC)
    val themeStyleFlow: StateFlow<ThemeStyle> = _themeStyle.asStateFlow()

    fun init(context: Context) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs === sp) return
        prefs = sp
        _themeMode.value = ThemeMode.fromId(sp.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.id))
        _dynamicColor.value = sp.getBoolean(KEY_DYNAMIC_COLOR, DEFAULT_DYNAMIC_COLOR)
        _themeStyle.value = ThemeStyle.fromId(
            sp.getString(KEY_THEME_STYLE, null),
            legacyChristmas = sp.getBoolean(KEY_CHRISTMAS_THEME, false)
        )
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        init(context)
        _themeMode.value = mode
        prefs?.edit()?.putString(KEY_THEME_MODE, mode.id)?.apply()
    }

    fun setDynamicColor(context: Context, enabled: Boolean) {
        init(context)
        _dynamicColor.value = enabled
        prefs?.edit()?.putBoolean(KEY_DYNAMIC_COLOR, enabled)?.apply()
    }

    fun setThemeStyle(context: Context, style: ThemeStyle) {
        init(context)
        _themeStyle.value = style
        prefs?.edit()?.putString(KEY_THEME_STYLE, style.id)?.remove(KEY_CHRISTMAS_THEME)?.apply()
    }

    fun cycleThemeMode(context: Context, isCurrentlyDark: Boolean) {
        val next = when (_themeMode.value) {
            ThemeMode.SYSTEM -> if (isCurrentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.LIGHT
        }
        setThemeMode(context, next)
    }
}
