package com.kanime.plugin.kkeiyoushi

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ExtensionsActivity : ComponentActivity() {
    private var generation by mutableIntStateOf(0)
    private val registry by lazy { Registry(applicationContext) }

    override fun onResume() {
        super.onResume()
        generation++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val options = if (callingPackage == HOST &&
            packageManager.checkSignatures(HOST, packageName) == PackageManager.SIGNATURE_MATCH) intent else Intent()
        enableEdgeToEdge()
        setContent {
            val dark = options.getBooleanExtra("dark", isSystemInDarkTheme())
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            ManagerTheme(options) { Manager(options.getBooleanExtra("suggestMangaPill", false)) }
        }
    }

    private fun install(file: java.io.File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.installer", file)
        startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }

    @Composable
    private fun Manager(suggestPill: Boolean) {
        val scope = rememberCoroutineScope()
        var tab by rememberSaveable { mutableStateOf(ExtensionTab.BROWSE) }
        var query by rememberSaveable { mutableStateOf("") }
        var showMixed by rememberSaveable { mutableStateOf(false) }
        var releases by remember { mutableStateOf<List<Release>>(emptyList()) }
        var installed by remember { mutableStateOf<Map<Pilot, Installation>>(emptyMap()) }
        var trust by remember { mutableStateOf<Installation?>(null) }
        var removal by remember { mutableStateOf<Pilot?>(null) }
        var busy by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(generation) {
            installed = withContext(Dispatchers.IO) {
                Pilot.entries.mapNotNull { registry.find(it) }.associateBy { it.pilot }
            }
        }

        fun perform(block: suspend () -> Unit) {
            if (busy) return
            busy = true
            message = null
            scope.launch {
                try {
                    block()
                } catch (e: LinkageError) {
                    Log.w("KKeiyoushi", "Extension API mismatch", e)
                    message = "Incompatible extension. Check for updates to KKeiyoushi."
                } catch (e: CancellationException) {
                    throw e
                } catch (e: PilotFailure) {
                    message = e.message
                } catch (_: Exception) {
                    message = "Could not complete the request. Check the connection and Android permissions, then retry."
                } finally {
                    busy = false
                }
            }
        }
        fun refresh(force: Boolean) = perform { releases = withContext(Dispatchers.IO) { Store.load(force) } }
        LaunchedEffect(Unit) { refresh(false) }

        ManagerScreen(
            installed, releases, tab, query, showMixed, suggestPill, busy, message,
            onTab = { tab = it; query = "" }, onQuery = { query = it }, onMixed = { showMixed = it },
            onRefresh = { refresh(true) }, onBack = { finish() }, clearMessage = { message = null }
        ) { pilot, action ->
            when (action) {
                ExtensionAction.INSTALL -> perform {
                    val release = releases.first { it.pilot == pilot }
                    if (!packageManager.canRequestPackageInstalls()) {
                        message = "Allow installation from KKeiyoushi, then tap Install or Update again."
                        startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                    } else {
                        val file = withContext(Dispatchers.IO) { Store.download(applicationContext, release) }
                        install(file)
                    }
                }
                ExtensionAction.ENABLE -> trust = installed[pilot]
                ExtensionAction.DISABLE -> {
                    registry.disable(pilot)
                    generation++
                }
                ExtensionAction.CHECK -> perform {
                    withContext(Dispatchers.IO) {
                        ExtensionSessions.get(applicationContext, pilot).checkConnection()
                    }
                    message = "${pilot.title} connected."
                }
                ExtensionAction.REMOVE -> removal = pilot
            }
        }
        removal?.let { pilot ->
            AlertDialog(onDismissRequest = { removal = null },
                title = { Text("Uninstall ${pilot.title}?") },
                text = { Text("This removes the extension for other readers on this device too. Your KAnime reading history stays on this device.") },
                confirmButton = {
                    TextButton(onClick = {
                        removal = null
                        perform { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${pilot.pkg}"))) }
                    }) { Text("Uninstall", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { removal = null }) { Text("Cancel") } })
        }
        trust?.let { item ->
            AlertDialog(onDismissRequest = { trust = null },
                title = { Text("Trust ${item.pilot.title} ${item.version}?") },
                text = { Text("The Keiyoushi signing certificate matches. Extension code will run inside KKeiyoushi with its network and storage access. Only continue if you trust this publisher.\n\n${item.pilot.pkg}") },
                confirmButton = {
                    TextButton(onClick = {
                        trust = null
                        perform {
                            try {
                                withContext(Dispatchers.IO) {
                                    registry.approve(item)
                                    try {
                                        ExtensionSessions.get(applicationContext, item.pilot)
                                    } catch (e: LinkageError) {
                                        registry.disable(item.pilot)
                                        throw e
                                    } catch (e: Exception) {
                                        registry.disable(item.pilot)
                                        Log.w("KKeiyoushi", "Cannot initialize ${item.pilot.pkg}", e)
                                        throw PilotFailure("Cannot start this extension. Check for updates.")
                                    }
                                }
                                message = "${item.pilot.title} enabled. Return to KAnime to select the source."
                            } finally {
                                generation++
                            }
                        }
                    }) { Text("Trust and enable") }
                },
                dismissButton = { TextButton(onClick = { trust = null }) { Text("Cancel") } })
        }
    }
}
