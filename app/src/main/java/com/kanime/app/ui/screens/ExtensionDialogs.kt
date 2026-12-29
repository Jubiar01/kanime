package com.kanime.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kanime.app.R
import com.kanime.app.data.extension.Medium
import com.kanime.app.data.extension.Row as ExtensionRow
import com.kanime.app.data.extension.repositoryUrl
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.theme.KanimeSpacing

@Composable
private fun ExtensionDialog(
    title: String,
    medium: Medium,
    icon: ImageVector,
    action: String,
    busy: Boolean,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = colors.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)) {
                Surface(shape = MaterialTheme.shapes.medium, color = colors.primaryContainer) {
                    Icon(icon, null, Modifier.padding(12.dp).size(24.dp), tint = colors.onPrimaryContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(if (medium == Medium.ANIME) R.string.extension_anime_catalog
                        else R.string.extension_manga_catalog),
                        style = MaterialTheme.typography.labelMedium, color = colors.primary)
                    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                }
            }
        },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.md), content = content)
        },
        confirmButton = {
            val focus = LocalFocusManager.current
            KanimeFilledButton(onClick = { focus.clearFocus(); onConfirm() }, enabled = enabled && !busy) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                    Spacer(Modifier.width(KanimeSpacing.sm))
                }
                Text(action)
            }
        },
        dismissButton = {
            KanimeTextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
private fun DialogNotice(message: String, warning: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val background = if (warning) scheme.tertiaryContainer else scheme.surfaceContainerHigh
    Surface(shape = MaterialTheme.shapes.medium, color = background) {
        Row(Modifier.fillMaxWidth().padding(if (warning) KanimeSpacing.md else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
            Icon(if (warning) Icons.Default.WarningAmber else Icons.Default.Info, null,
                Modifier.size(20.dp), tint = if (warning) scheme.onTertiaryContainer else scheme.primary)
            Text(message, style = MaterialTheme.typography.bodySmall,
                color = if (warning) scheme.onTertiaryContainer else scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DialogError(message: String) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(message) { requester.bringIntoView() }
    Text(message, modifier = Modifier.bringIntoViewRequester(requester).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun AddRepositoryDialog(
    medium: Medium,
    address: String,
    busy: Boolean,
    error: String?,
    onAddressChange: (String) -> Unit,
    onDismiss: () -> Unit,
    suggestions: List<RepositoryTemplate>,
    onSubmit: (String) -> Unit
) {
    val context = LocalContext.current
    var inputError by remember { mutableStateOf<String?>(null) }
    val currentAddress by rememberUpdatedState(address)
    val currentBusy by rememberUpdatedState(busy)
    val currentOnSubmit by rememberUpdatedState(onSubmit)
    LaunchedEffect(address) { inputError = null }
    val issue = inputError ?: error
    fun submit() {
        if (currentBusy || currentAddress.isBlank()) return
        val normalized = try {
            repositoryUrl(currentAddress)
        } catch (invalid: IllegalArgumentException) {
            inputError = invalid.message ?: context.getString(R.string.extension_repository_help)
            return
        }
        currentOnSubmit(normalized)
    }
    ExtensionDialog(
        title = stringResource(R.string.extension_add_repository), medium = medium,
        icon = Icons.Default.LibraryAdd, busy = busy, enabled = address.isNotBlank(),
        action = stringResource(if (busy) R.string.extension_repository_busy else R.string.extension_add_repository),
        onDismiss = onDismiss, onConfirm = { submit() }
    ) {
        val focus = LocalFocusManager.current
        OutlinedTextField(
            value = address, onValueChange = onAddressChange,
            modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy,
            shape = MaterialTheme.shapes.medium, isError = issue != null,
            label = { Text(stringResource(R.string.extension_repository_url)) },
            placeholder = { Text(stringResource(R.string.ui_https_index_json)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus(); submit() }),
            trailingIcon = {
                if (address.isNotEmpty()) {
                    KanimeIconButton(onClick = { onAddressChange("") }, enabled = !busy) {
                        Icon(Icons.Default.Close, stringResource(R.string.action_clear))
                    }
                } else {
                    KanimeIconButton(enabled = !busy, onClick = {
                        // Read the clipboard only in response to the explicit paste action.
                        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                        val item = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
                        val pasted = (item?.text ?: item?.uri)?.toString()?.trim()
                        if (pasted.isNullOrEmpty()) inputError = context.getString(R.string.extension_clipboard_empty)
                        else onAddressChange(pasted)
                    }) { Icon(Icons.Default.ContentPaste, stringResource(R.string.extension_paste_url)) }
                }
            }
        )
        if (issue != null) DialogError(issue)
        Text(stringResource(R.string.extension_repository_help), style = MaterialTheme.typography.bodySmall)
        SuggestedRepositories(suggestions, busy, null, "Use") { onAddressChange(it.url) }
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
            Column(Modifier.fillMaxWidth().padding(KanimeSpacing.md),
                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.xs)) {
                Text(stringResource(R.string.extension_repository_shortcut),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.ui_owner_repository), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.extension_repository_branch), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        DialogNotice(stringResource(R.string.extension_repository_warning))
    }
}

@Composable
internal fun TrustExtensionDialog(
    row: ExtensionRow,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val installed = requireNotNull(row.installed)
    val declared = row.repo.signer
    val mismatch = declared.isNotEmpty() && declared != installed.signer
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    ExtensionDialog(
        title = stringResource(R.string.extension_trust_title), medium = row.repo.medium,
        icon = Icons.Default.Shield, busy = busy, enabled = row.problem == null && !mismatch,
        action = stringResource(if (busy) R.string.extension_trust_busy else R.string.extension_trust_action),
        onDismiss = onDismiss, onConfirm = onConfirm
    ) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.md)) {
            ExtensionIcon(row)
            Column(Modifier.weight(1f)) {
                Text(row.release.name, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                Text("${languageLabel(row.release.language)} · v${installed.version}",
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (error != null) DialogError(error)
        DialogNotice(stringResource(R.string.extension_trust_warning), warning = true)
        Surface(shape = MaterialTheme.shapes.medium, color = colors.surfaceContainerLowest) {
            Column(Modifier.fillMaxWidth().padding(KanimeSpacing.md),
                verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                IdentityField(stringResource(R.string.extension_trust_package), installed.pkg)
                IdentityField(stringResource(R.string.extension_trust_repository), row.repo.url)
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.45f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.extension_trust_signer), Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium, color = colors.primary)
                    KanimeIconButton(onClick = {
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        clipboard?.setPrimaryClip(ClipData.newPlainText("SHA-256", installed.signer))
                        if (clipboard != null && Build.VERSION.SDK_INT < 33) {
                            Toast.makeText(context, R.string.extension_copied_fingerprint, Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Icon(Icons.Default.ContentCopy, stringResource(R.string.extension_copy_fingerprint),
                            Modifier.size(19.dp), tint = colors.primary)
                    }
                }
                SelectionContainer {
                    Text(installed.signer, fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                }
                val status = when {
                    mismatch -> R.string.extension_trust_key_mismatch
                    declared.isEmpty() -> R.string.extension_trust_no_key
                    else -> R.string.extension_trust_key_match
                }
                Text(stringResource(status), style = MaterialTheme.typography.bodySmall,
                    color = if (mismatch) colors.error else colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun IdentityField(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(KanimeSpacing.xs)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        SelectionContainer {
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
