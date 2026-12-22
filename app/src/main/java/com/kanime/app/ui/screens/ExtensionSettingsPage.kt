@file:Suppress("RestrictedApi")

package com.kanime.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.preference.*
import androidx.recyclerview.widget.RecyclerView
import com.kanime.app.R
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeIconButton
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.LocalGlassTheme
import com.kanime.app.ui.theme.glassBackdrop

// Use the same visible items as PreferenceFragmentCompat, including changes made
// by an extension's listeners. Never replace a source's preference listeners.
@Composable
private fun observePreferences(adapter: PreferenceGroupAdapter): Int {
    var revision by remember(adapter) { mutableIntStateOf(0) }
    DisposableEffect(adapter) {
        val observer = object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() { revision++ }
            override fun onItemRangeChanged(positionStart: Int, itemCount: Int) = onChanged()
            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = onChanged()
            override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = onChanged()
            override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) = onChanged()
        }
        adapter.registerAdapterDataObserver(observer)
        onDispose { adapter.unregisterAdapterDataObserver(observer) }
    }
    return revision
}

private class Section(val label: String?) {
    val rows = mutableListOf<IndexedValue<Preference>>()
}

private fun sections(adapter: PreferenceGroupAdapter, filtersLabel: String): List<Section> {
    val groups = mutableListOf(Section(null))
    for (index in 0 until adapter.itemCount) {
        val item = adapter.getItem(index) ?: continue
        if (item is PreferenceCategory) {
            groups.add(Section(item.title?.toString()))
        } else {
            groups.last().rows.add(IndexedValue(index, item))
        }
    }
    // Keep the publisher's categories and ordering. Some sources append a block of
    // exclusions without a heading, which can be separated without moving any rows.
    val flat = groups.singleOrNull()?.rows
    if (flat != null) {
        val split = flat.indexOfLast { (_, item) ->
            item !is MultiSelectListPreference || !item.isFilter()
        } + 1
        if (split in 1 until flat.size) {
            val filters = Section(filtersLabel)
            filters.rows.addAll(flat.subList(split, flat.size))
            flat.subList(split, flat.size).clear()
            groups.add(filters)
        }
    }
    // A single multilingual APK can expose hundreds of sources. Bound the number
    // of rows composed by each lazy item while keeping the header on the first card.
    return groups.flatMap { group ->
        group.rows.chunked(12).mapIndexed { index, rows ->
            Section(group.label.takeIf { index == 0 }).apply { this.rows.addAll(rows) }
        }
    }
}

@Composable
internal fun ExtensionSettingsPage(
    name: String,
    language: String?,
    adapter: PreferenceGroupAdapter,
    parent: RecyclerView,
    dialog: Preference?,
    dismissDialog: () -> Unit,
    onBack: () -> Unit,
    onError: (Throwable) -> Unit
) {
    val revision = observePreferences(adapter)
    val filtersLabel = stringResource(R.string.extension_filters)
    val groups = remember(adapter, revision, filtersLabel) { sections(adapter, filtersLabel) }
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxSize().glassBackdrop(),
        color = if (LocalGlassTheme.current) Color.Transparent else colors.background,
        contentColor = colors.onBackground
    ) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = KanimeSpacing.maxReadingWidth).fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(KanimeSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically) {
                    KanimeIconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.settings_back),
                            tint = IconTint.GREEN.color)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(if (language == null) stringResource(R.string.extension_choose_source)
                            else stringResource(R.string.extension_settings_language, languageLabel(language)),
                            style = MaterialTheme.typography.labelLarge, color = colors.primary)
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(KanimeSpacing.lg)
                ) {
                    if (groups.isEmpty()) item { Text(stringResource(R.string.extension_no_settings)) }
                    items(groups) { section ->
                        Column(verticalArrangement = Arrangement.spacedBy(KanimeSpacing.sm)) {
                            section.label?.takeIf { it.isNotBlank() }?.let { SettingsSectionTitle(it) }
                            SettingsCard {
                                section.rows.forEachIndexed { i, (position, pref) ->
                                    if (i != 0) SettingsDivider()
                                    key(pref) {
                                        ExtensionSetting(pref, language == null, adapter, parent, position, revision, onError)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (dialog is DialogPreference) {
        key(dialog) { ChoiceDialog(dialog, dismissDialog, onError) }
    }
}

private fun Preference.isFilter(): Boolean {
    val hint = "$key $title".lowercase()
    return "exclu" in hint || "filter" in hint
}

private fun Preference.symbol(sourcePicker: Boolean): Pair<ImageVector, IconTint> {
    val hint = "$key $title".lowercase()
    return when {
        sourcePicker || "lang" in hint || "translation" in hint -> Icons.Default.Translate to IconTint.TEAL
        isFilter() -> Icons.Default.FilterAlt to IconTint.CORAL
        "mirror" in hint || "domain" in hint || "base_url" in hint -> Icons.Default.Public to IconTint.BLUE
        "quality" in hint || "resolution" in hint -> Icons.Default.HighQuality to IconTint.VIOLET
        "server" in hint || "hoster" in hint -> Icons.Default.Storage to IconTint.INDIGO
        "score" in hint || "rating" in hint -> Icons.Default.Star to IconTint.AMBER
        "sub" in hint || "audio" in hint || "type" in hint -> Icons.Default.Subtitles to IconTint.TEAL
        this is EditTextPreference -> Icons.Default.Edit to IconTint.BLUE
        this is MultiSelectListPreference -> Icons.Default.Checklist to IconTint.CORAL
        this is TwoStatePreference -> Icons.Default.ToggleOn to IconTint.GREEN
        else -> Icons.Default.Tune to IconTint.VIOLET
    }
}

@Composable
private fun ExtensionSetting(
    pref: Preference,
    sourcePicker: Boolean,
    adapter: PreferenceGroupAdapter,
    parent: RecyclerView,
    position: Int,
    revision: Int,
    onError: (Throwable) -> Unit
) {
    // Sliders, drop-down spinners and custom widgets rely on AndroidX view binding.
    if (pref is SeekBarPreference || pref is DropDownPreference ||
        (pref.widgetLayoutResource != 0 && pref !is TwoStatePreference)) {
        val type = adapter.getItemViewType(position)
        key(type) {
            val holder = remember(adapter, pref, type) { adapter.onCreateViewHolder(parent, type) }
            AndroidView(factory = { holder.itemView }, modifier = Modifier.fillMaxWidth(),
                update = {
                    if (adapter.getItem(position) === pref) adapter.onBindViewHolder(holder, position)
                })
        }
        return
    }

    val (icon, tint) = pref.symbol(sourcePicker)
    val enabled = pref.isEnabled
    val clickable = enabled && pref.isSelectable
    val checked = (pref as? TwoStatePreference)?.isChecked
    val subtitle = remember(pref, revision) {
        // Some extensions update their labels and values separately after discovering servers.
        try {
            pref.summary?.toString()?.takeIf { it.isNotBlank() }
                ?: (pref as? ListPreference)?.entry?.toString()
        } catch (_: IndexOutOfBoundsException) {
            null
        }
    }
    val role = when (pref) {
        is CheckBoxPreference -> Role.Checkbox
        is TwoStatePreference -> Role.Switch
        else -> Role.Button
    }
    SettingsRow(
        icon = icon, iconTint = tint, title = pref.title?.toString().orEmpty(),
        modifier = Modifier.alpha(if (enabled) 1f else 0.48f).semantics {
            if (!enabled) disabled()
            if (checked != null) toggleableState = ToggleableState(checked)
        },
        role = role,
        subtitle = subtitle,
        subtitleColor = if (pref is ListPreference) MaterialTheme.colorScheme.primary else Color.Unspecified,
        onClick = if (!clickable) null else ({
            try {
                pref.performClick()
            } catch (error: Throwable) {
                onError(error)
            }
        }),
        trailing = {
            when {
                pref is CheckBoxPreference -> Checkbox(pref.isChecked, null, enabled = clickable)
                checked != null -> Switch(checked, null, enabled = clickable)
                clickable -> SettingsChevron()
            }
        }
    )
}

@Composable
private fun ChoiceDialog(pref: DialogPreference, dismiss: () -> Unit, onError: (Throwable) -> Unit) {
    val single = pref as? ListPreference
    val multi = pref as? MultiSelectListPreference
    val labels = single?.entries ?: multi?.entries ?: emptyArray<CharSequence>()
    val values = single?.entryValues ?: multi?.entryValues ?: emptyArray<CharSequence>()
    val count = minOf(labels.size, values.size)
    var selection by remember { mutableStateOf(multi?.values?.toSet().orEmpty()) }

    fun <T : Any> commit(value: T, apply: (T) -> Unit) {
        dismiss()
        try {
            if (pref.isEnabled && pref.callChangeListener(value)) apply(value)
        } catch (error: Throwable) {
            onError(error)
        }
    }

    AlertDialog(
        onDismissRequest = dismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text((pref.dialogTitle ?: pref.title)?.toString().orEmpty()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                pref.dialogMessage?.takeIf { it.isNotBlank() }?.let { Text(it.toString()) }
                if (count == 0) Text(stringResource(R.string.extension_no_choices))
                LazyColumn(Modifier.heightIn(max = 400.dp)
                    .then(if (single != null) Modifier.selectableGroup() else Modifier)) {
                    items(count) { i ->
                        val value = values[i].toString()
                        val checked = if (single != null) single.value == value else value in selection
                        val action = if (single != null) {
                            Modifier.selectable(checked, role = Role.RadioButton) {
                                commit(value) { single.value = it }
                            }
                        } else {
                            Modifier.toggleable(checked, role = Role.Checkbox) {
                                selection = if (it) selection + value else selection - value
                            }
                        }
                        Row(Modifier.fillMaxWidth().then(action).heightIn(min = 52.dp).padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            if (single != null) RadioButton(checked, null) else Checkbox(checked, null)
                            Text(labels[i].toString(), style = MaterialTheme.typography.bodyLarge,
                                color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (multi != null && count > 0) {
                KanimeFilledButton(onClick = {
                    if (selection == multi.values) dismiss()
                    else commit(selection.toMutableSet()) { multi.values = it }
                }) { Text(pref.positiveButtonText?.toString() ?: stringResource(android.R.string.ok)) }
            }
        },
        dismissButton = {
            KanimeTextButton(onClick = dismiss) {
                Text(pref.negativeButtonText?.toString() ?: stringResource(android.R.string.cancel))
            }
        }
    )
}
