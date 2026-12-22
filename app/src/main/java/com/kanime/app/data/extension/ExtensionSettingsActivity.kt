package com.kanime.app.data.extension

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.lifecycleScope
import androidx.preference.ListPreference
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceScreen
import com.kanime.app.ui.screens.ExtensionSettingsPage
import com.kanime.app.ui.screens.languageLabel
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.ThemeMode
import com.kanime.app.ui.theme.ThemePreferences
import com.kanime.app.ui.theme.ThemeStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Keep the extension's preference callbacks in the same process as its HTTP client.
class ExtensionSettingsActivity : AppCompatActivity() {
    private var options = emptyList<ExtensionSessions.Source>()

    private val mode by lazy { ThemeMode.fromId(intent.getStringExtra("themeMode")) }

    companion object {
        // SharedPreferences caches are process-local. Send the current appearance on each launch.
        internal fun intent(context: Context, row: Row): Intent {
            val installed = requireNotNull(row.installed)
            return Intent(context, ExtensionSettingsActivity::class.java)
                .putExtra("pkg", installed.pkg).putExtra("token", installed.token)
                .putExtra("medium", row.repo.medium.name).putExtra("label", row.release.name)
                .putExtra("themeMode", ThemePreferences.themeModeFlow.value.id)
                .putExtra("dynamicColor", ThemePreferences.dynamicColorFlow.value)
                .putExtra("themeStyle", ThemePreferences.themeStyleFlow.value.id)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Rebuild the preference tree after validating the installed APK. Saved fragments
        // may refer to classes that disappeared in an update.
        delegate.localNightMode = when (mode) {
            ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        super.onCreate(null)
        enableEdgeToEdge()
        lifecycleScope.launch {
            try {
                options = withContext(Dispatchers.IO) {
                    val pkg = requireNotNull(intent.getStringExtra("pkg"))
                    val medium = Medium.valueOf(requireNotNull(intent.getStringExtra("medium")))
                    val item = applicationContext.installed(pkg, medium)
                    require(item.token == intent.getStringExtra("token"))
                    ExtensionSessions.sources(applicationContext, item, medium)
                        .filter { it.setupPreferences != null }
                }
                require(options.isNotEmpty())
                if (!isFinishing && !isDestroyed) {
                    supportFragmentManager.beginTransaction().replace(android.R.id.content, Settings())
                        .commitAllowingStateLoss()
                    if (options.size > 1 && savedInstanceState?.containsKey("source") == true) {
                        val id = savedInstanceState.getLong("source")
                        if (options.any { it.id == id }) showSource(id)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                incompatible(e)
            }
        }
    }

    private fun incompatible(error: Throwable) {
        if (error is VirtualMachineError || error is ThreadDeath) throw error
        android.util.Log.w("KAnimeExtensions", "Settings failed: ${error.javaClass.simpleName}")
        Toast.makeText(this, "This extension’s settings are incompatible.", Toast.LENGTH_LONG).show()
        finish()
    }

    private fun showSource(id: Long) {
        if (supportFragmentManager.isStateSaved) return
        val next = Settings().apply { arguments = Bundle().apply { putLong("source", id) } }
        supportFragmentManager.beginTransaction().replace(android.R.id.content, next)
            .addToBackStack(null).commit()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        supportFragmentManager.findFragmentById(android.R.id.content)?.arguments?.getLong("source")
            ?.let { outState.putLong("source", it) }
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (isFinishing) intent.getStringExtra("pkg")?.let { ExtensionSessions.discard(it) }
        super.onDestroy()
    }

    class Settings : PreferenceFragmentCompat() {
        private var selected: ExtensionSessions.Source? = null
        private var dialog by mutableStateOf<Preference?>(null)
        private val nestedScreens = mutableStateListOf<PreferenceScreen>()

        override fun onNavigateToScreen(preferenceScreen: PreferenceScreen) {
            if (preferenceScreen !in nestedScreens) nestedScreens.add(preferenceScreen)
        }

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            val activity = requireActivity() as ExtensionSettingsActivity
            try {
                val sources = activity.options
                val id = arguments?.getLong("source")
                if (sources.size == 1 || id != null) {
                    val source = sources.single { id == null || it.id == id }
                    preferenceManager.sharedPreferencesName = "source_${source.id}"
                    val screen = preferenceManager.createPreferenceScreen(requireContext())
                    requireNotNull(source.setupPreferences).invoke(screen)
                    preferenceScreen = screen
                    selected = source
                } else {
                    val screen = preferenceManager.createPreferenceScreen(requireContext())
                    sources.forEach { source ->
                        screen.addPreference(Preference(requireContext()).apply {
                            title = source.name
                            summary = languageLabel(source.lang)
                            setOnPreferenceClickListener {
                                activity.showSource(source.id)
                                true
                            }
                        })
                    }
                    preferenceScreen = screen
                }
            } catch (e: Throwable) {
                activity.incompatible(e)
            }
        }

        override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
            // AndroidX manages the preference adapter, visibility and dependencies. Compose
            // presents the same rows, using AndroidX view holders for custom controls.
            super.onCreateView(inflater, container, savedInstanceState)
            return ComposeView(requireContext()).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            }
        }

        @SuppressLint("RestrictedApi")
        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)
            val host = requireActivity() as ExtensionSettingsActivity
            val list = listView
            val adapter = list.adapter as? PreferenceGroupAdapter ?: return
            val label = selected?.name ?: host.intent.getStringExtra("label").orEmpty()
            host.title = label
            (view as ComposeView).setContent {
                val dark = when (host.mode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }
                KAnimeTheme(
                    darkTheme = dark,
                    dynamicColor = host.intent.getBooleanExtra("dynamicColor", true),
                    styleOverride = ThemeStyle.fromId(host.intent.getStringExtra("themeStyle"))
                ) {
                    val nested = nestedScreens.lastOrNull()
                    BackHandler(enabled = nested != null) { nestedScreens.removeAt(nestedScreens.lastIndex) }
                    key(nested) {
                        val current = remember(adapter, nested) {
                            if (nested == null) adapter else PreferenceGroupAdapter(nested)
                        }
                        ExtensionSettingsPage(
                            nested?.title?.toString() ?: label, selected?.lang, current, list, dialog,
                            dismissDialog = { dialog = null },
                            onBack = { host.onBackPressedDispatcher.onBackPressed() },
                            onError = host::incompatible
                        )
                    }
                }
            }
        }

        override fun onDisplayPreferenceDialog(preference: Preference) {
            when (preference) {
                is ListPreference, is MultiSelectListPreference -> dialog = preference
                // Keep input types, password masks and extension-provided text bindings.
                else -> super.onDisplayPreferenceDialog(preference)
            }
        }

        override fun onDestroyView() {
            dialog = null
            super.onDestroyView()
        }
    }
}
