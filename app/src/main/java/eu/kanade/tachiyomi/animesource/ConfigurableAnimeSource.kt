package eu.kanade.tachiyomi.animesource

import android.app.Application
import android.content.SharedPreferences
import androidx.preference.PreferenceScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

interface ConfigurableAnimeSource : AnimeSource {
    fun getSourcePreferences(): SharedPreferences = sourcePreferences(preferenceKey())
    fun setupPreferenceScreen(screen: PreferenceScreen)
}

fun ConfigurableAnimeSource.preferenceKey() = "source_$id"
fun ConfigurableAnimeSource.sourcePreferences() = getSourcePreferences()
fun sourcePreferences(key: String): SharedPreferences = Injekt.get<Application>().getSharedPreferences(key, 0)
