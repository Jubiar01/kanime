// Keiyoushi extensions-source/stub API (Apache-2.0). See assets/keiyoushi-NOTICE.txt.
package eu.kanade.tachiyomi.source

import androidx.preference.PreferenceScreen

// The extension APK implements this interface and expects the host to provide it.
interface ConfigurableSource {
    fun setupPreferenceScreen(screen: PreferenceScreen)
}
