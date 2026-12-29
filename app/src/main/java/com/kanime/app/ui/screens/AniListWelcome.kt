package com.kanime.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.kanime.app.R
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import com.kanime.app.ui.components.KanimeCard
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.theme.ThemeMode
import com.kanime.app.ui.theme.ThemePreferences
import com.kanime.app.ui.theme.ThemeStyle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanime.app.data.anilist.*
import com.kanime.app.ui.components.KanimeBrandIcon
import com.kanime.app.ui.components.KanimeButton
import com.kanime.app.ui.components.KanimeButtonStyle
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.glassBackdrop
import kotlinx.coroutines.launch

/** The setup pager (and its plugin downloads) only starts after this choice. */
@Composable
internal fun AniListWelcome(onContinue: () -> Unit) {
    val account by AniListAccount.state.collectAsStateWithLifecycle()
    val ready by AniListAccount.ready.collectAsStateWithLifecycle()
    val connected = account.viewer > 0 && !account.expired
    LaunchedEffect(ready, connected) {
        if (ready && connected) onContinue()
    }
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(
        Modifier.fillMaxSize().background(colors.background).glassBackdrop()
            .background(Brush.verticalGradient(listOf(colors.primary.copy(alpha = .09f), Color.Transparent)))
            .safeDrawingPadding().imePadding(),
        contentAlignment = Alignment.Center
    ) {
        if (!ready || connected) {
            CircularProgressIndicator()
        } else {
            val wide = maxWidth >= 720.dp
            Column(
                Modifier.widthIn(max = if (wide) 960.dp else 500.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = KanimeSpacing.lg, vertical = KanimeSpacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.lg)
            ) {
                Box(Modifier.align(Alignment.End)) { WelcomeThemePicker() }
                if (wide) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.xl)) {
                        WelcomeIdentity(Modifier.weight(1f))
                        Box(Modifier.weight(1.15f)) { AniListSignIn(account, onContinue) }
                    }
                } else {
                    WelcomeIdentity(Modifier.fillMaxWidth())
                    AniListSignIn(account, onContinue)
                }
            }
        }
    }
}

@Composable
private fun WelcomeThemePicker() {
    val context = LocalContext.current
    val mode by ThemePreferences.themeModeFlow.collectAsStateWithLifecycle()
    val style by ThemePreferences.themeStyleFlow.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    KanimeTextButton(onClick = { open = true }) {
        Icon(Icons.Rounded.Palette, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.settings_appearance))
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        ThemeMode.entries.forEach { option ->
            DropdownMenuItem(text = { Text(when (option) {
                ThemeMode.SYSTEM -> "Use system theme"
                ThemeMode.DARK -> "Dark"
                ThemeMode.LIGHT -> "Light"
            }) }, trailingIcon = { if (mode == option) Icon(Icons.Rounded.Check, "Selected") },
                onClick = { ThemePreferences.setThemeMode(context, option); open = false })
        }
        HorizontalDivider()
        ThemeStyle.entries.forEach { option ->
            DropdownMenuItem(text = { Text(when (option) {
                ThemeStyle.CLASSIC -> "Classic"
                ThemeStyle.FROSTED_GLASS -> "Frosted glass"
                ThemeStyle.LIQUID_GLASS -> "Liquid glass"
                ThemeStyle.CHRISTMAS -> "Christmas"
            }) }, trailingIcon = { if (style == option) Icon(Icons.Rounded.Check, "Selected") },
                onClick = { ThemePreferences.setThemeStyle(context, option); open = false })
        }
    }
}

@Composable
private fun WelcomeIdentity(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
        Box(Modifier.size(236.dp, 128.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(128.dp).background(colors.primary.copy(alpha = .08f), CircleShape))
            for (direction in listOf(-1, 1)) {
                val anime = direction < 0
                Surface(Modifier.offset((direction * 66).dp, 6.dp).rotate(direction * 14f).size(62.dp, 78.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = if (anime) colors.tertiaryContainer else colors.secondaryContainer) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(if (anime) Icons.Rounded.PlayCircle else Icons.Rounded.MenuBook, null,
                            Modifier.size(30.dp))
                    }
                }
            }
            KanimeBrandIcon(Modifier.size(88.dp))
            Icon(Icons.Rounded.AutoAwesome, null, Modifier.align(Alignment.TopEnd).size(24.dp), tint = colors.primary)
            Icon(Icons.Rounded.AutoAwesome, null, Modifier.align(Alignment.BottomStart).size(16.dp), tint = colors.tertiary)
        }
        Text(stringResource(R.string.ui_welcome_to_kanime), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            color = colors.onBackground, textAlign = TextAlign.Center)
        Text(stringResource(R.string.ui_keep_your_anime_and_manga_lists_in_sync), style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun AniListSignIn(account: Account, onGuest: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ready by AniListAccount.ready.collectAsStateWithLifecycle()
    var webLogin by remember { mutableStateOf<LoginAttempt?>(null) }
    var launching by remember { mutableStateOf(false) }
    var enteringToken by remember { mutableStateOf(false) }
    val enabled = ready && !launching && !account.busy && !enteringToken && webLogin == null
    val unlockError = account.error.contains("unlock")
    webLogin?.let { attempt ->
        AniListWebLogin(
            attempt = attempt,
            onDismiss = { webLogin = null },
            onUseToken = {
                webLogin = null
                enteringToken = true
            }
        )
    }
    if (enteringToken && !unlockError) {
        AniListTokenDialog(
            onDismiss = { enteringToken = false },
            onConfirm = { token ->
                enteringToken = false
                AniListAccount.connect(token)
            }
        )
    }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
        KanimeCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)) {
                    Icon(Icons.Rounded.Sync, null, Modifier.size(44.dp)
                        .background(colors.primaryContainer, CircleShape).padding(10.dp), tint = colors.onPrimaryContainer)
                    Column(Modifier.weight(1f)) {
                        Text(if (account.expired) "Reconnect to AniList" else "Connect to AniList",
                            style = MaterialTheme.typography.titleLarge)
                        Text(if (bundledClient) "Use your email and password on AniList." else "Use an AniList access token.",
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                }
                if (account.error.isNotBlank() && (onGuest != null || LocalLists.current == null)) {
                    Text(account.error, color = colors.error, style = MaterialTheme.typography.bodyMedium)
                }
                if (launching || (account.busy && onGuest != null)) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!unlockError) {
                    if (bundledClient) {
                        KanimeButton(
                            text = if (account.expired) "Reconnect AniList" else "Sign in with AniList",
                            icon = Icons.Rounded.Login,
                            onClick = {
                                if (!launching) {
                                    launching = true
                                    scope.launch {
                                        try { webLogin = AniListLogin.start(context) }
                                        finally { launching = false }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            style = KanimeButtonStyle.Primary, enabled = enabled
                        )
                    }
                    KanimeButton(
                        text = "Sign in with token", icon = Icons.Rounded.Key,
                        onClick = {
                            if (!launching) {
                                launching = true
                                scope.launch {
                                    try { enteringToken = AniListLogin.prepare(context) }
                                    finally { launching = false }
                                }
                            }
                        },
                        style = if (bundledClient) KanimeButtonStyle.Outlined else KanimeButtonStyle.Primary,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = enabled
                    )
                }
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = .6f))
                Row(horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                    Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                    Text(stringResource(R.string.ui_anilist_grants_broad_account_access_prog),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
        if (onGuest != null) {
            KanimeTextButton(
                onClick = { AniListLogin.abandon(context); onGuest() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = enabled
            ) {
                Text(if (account.viewer == 0) "Continue as guest" else "Continue setup")
            }
        }
    }
}

@Composable
internal fun AniListTokenDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val context = LocalContext.current
    // Keep the credential out of saved instance state and discard it with the dialog.
    var input by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }
    fun updateInput(value: String?) {
        inputError = when {
            value == null -> "Copy the access token from AniList first."
            value.length > 16_400 -> "That text is too long. Copy only the access token."
            else -> null
        }
        input = if (inputError == null) value.orEmpty() else ""
    }
    val token = remember(input) { AniListLogin.tokenFromInput(input) }
    val error = inputError ?: if (input.isNotEmpty() && token == null)
        "Paste the complete access token without the page URL." else null
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        icon = { Icon(Icons.Rounded.Key, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.ui_anilist_access_token)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md)) {
                Text(stringResource(R.string.ui_paste_only_the_access_token_from_your_ow))
                OutlinedTextField(
                    value = input,
                    onValueChange = { updateInput(it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.ui_access_token)) },
                    shape = MaterialTheme.shapes.medium,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation(),
                    isError = error != null,
                    trailingIcon = {
                        TextButton(onClick = {
                            val copied = runCatching {
                                context.getSystemService(ClipboardManager::class.java)?.primaryClip
                                    ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                            }.getOrNull()
                            updateInput(copied?.takeIf { it.isNotBlank() })
                        }) { Text(stringResource(R.string.ui_paste)) }
                    }
                )
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(onClick = { token?.let(onConfirm) }, enabled = token != null) { Text(stringResource(R.string.ui_confirm_token)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}
