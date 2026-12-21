package com.kanime.app.ui.screens

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kanime.app.data.manga.*
import com.kanime.app.data.plugin.AnimeSourcePlugin
import kotlinx.coroutines.CancellationException

internal data class MangaSources(
    val choices: List<AnimeSourcePlugin>, val hasHost: Boolean, val loading: Boolean, val error: String?
)

@Composable
internal fun rememberMangaSources(plugins: List<AnimeSourcePlugin>): MangaSources {
    val context = LocalContext.current.applicationContext
    val standalone = remember(plugins) {
        plugins.filter { it.isMangaPlugin && it.id != KEI_HOST && !it.id.startsWith("$KEI_HOST:") }
    }
    val host = plugins.firstOrNull { it.isKeiHost && it.isInstalled && it.isEnabled }
        ?: return MangaSources(standalone, false, false, null)
    var generation by remember { mutableIntStateOf(0) }
    var extensions by remember(host) { mutableStateOf<List<AnimeSourcePlugin>?>(null) }
    var problem by remember(host) { mutableStateOf<String?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { generation++ }
    LaunchedEffect(host, generation) {
        try {
            extensions = loadExtensions(context, host)
            problem = null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            extensions = emptyList()
            problem = "KKeiyoushi unavailable. Install the companion signed with this KAnime build."
        }
    }
    return MangaSources(standalone + extensions.orEmpty(), true, extensions == null, problem)
}
