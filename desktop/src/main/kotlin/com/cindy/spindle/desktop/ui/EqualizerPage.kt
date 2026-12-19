package com.cindy.spindle.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cindy.spindle.desktop.settings.DesktopSettings
import com.cindy.spindle.desktop.settings.EqualizerSettings
import com.cindy.spindle.desktop.settings.SavedEqualizerPreset
import com.music.bitchord.data.settings.EqualizerMode
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.EqualizerPreset
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.cancel
import com.music.bitchord.sharedui.resources.desktop_delete
import com.music.bitchord.sharedui.resources.desktop_eq_auto_preamp
import com.music.bitchord.sharedui.resources.desktop_eq_auto_preamp_subtitle
import com.music.bitchord.sharedui.resources.desktop_eq_balance
import com.music.bitchord.sharedui.resources.desktop_eq_balance_footer
import com.music.bitchord.sharedui.resources.desktop_eq_balance_left
import com.music.bitchord.sharedui.resources.desktop_eq_balance_right
import com.music.bitchord.sharedui.resources.desktop_eq_bands
import com.music.bitchord.sharedui.resources.desktop_eq_bands_footer
import com.music.bitchord.sharedui.resources.desktop_eq_broad
import com.music.bitchord.sharedui.resources.desktop_eq_broad_footer
import com.music.bitchord.sharedui.resources.desktop_eq_builtin_presets
import com.music.bitchord.sharedui.resources.desktop_eq_contour
import com.music.bitchord.sharedui.resources.desktop_eq_custom_presets
import com.music.bitchord.sharedui.resources.desktop_eq_dynamic
import com.music.bitchord.sharedui.resources.desktop_eq_focused
import com.music.bitchord.sharedui.resources.desktop_eq_focused_footer
import com.music.bitchord.sharedui.resources.desktop_eq_limiter
import com.music.bitchord.sharedui.resources.desktop_eq_limiter_subtitle
import com.music.bitchord.sharedui.resources.desktop_eq_manual
import com.music.bitchord.sharedui.resources.desktop_eq_preamp
import com.music.bitchord.sharedui.resources.desktop_eq_preamp_value
import com.music.bitchord.sharedui.resources.desktop_eq_preset
import com.music.bitchord.sharedui.resources.desktop_eq_preset_acoustic
import com.music.bitchord.sharedui.resources.desktop_eq_preset_bass_boost
import com.music.bitchord.sharedui.resources.desktop_eq_preset_bass_cut
import com.music.bitchord.sharedui.resources.desktop_eq_preset_classical
import com.music.bitchord.sharedui.resources.desktop_eq_preset_electronic
import com.music.bitchord.sharedui.resources.desktop_eq_preset_flat
import com.music.bitchord.sharedui.resources.desktop_eq_preset_hip_hop
import com.music.bitchord.sharedui.resources.desktop_eq_preset_jazz
import com.music.bitchord.sharedui.resources.desktop_eq_preset_late_night
import com.music.bitchord.sharedui.resources.desktop_eq_preset_loudness
import com.music.bitchord.sharedui.resources.desktop_eq_preset_name
import com.music.bitchord.sharedui.resources.desktop_eq_preset_recommended
import com.music.bitchord.sharedui.resources.desktop_eq_preset_rock
import com.music.bitchord.sharedui.resources.desktop_eq_preset_small_speakers
import com.music.bitchord.sharedui.resources.desktop_eq_preset_spoken_word
import com.music.bitchord.sharedui.resources.desktop_eq_preset_treble_boost
import com.music.bitchord.sharedui.resources.desktop_eq_preset_treble_cut
import com.music.bitchord.sharedui.resources.desktop_eq_preset_vocal
import com.music.bitchord.sharedui.resources.desktop_eq_rename_preset
import com.music.bitchord.sharedui.resources.desktop_eq_reset_bands
import com.music.bitchord.sharedui.resources.desktop_eq_save_as_preset
import com.music.bitchord.sharedui.resources.desktop_eq_save_preset_title
import com.music.bitchord.sharedui.resources.desktop_eq_subtitle
import com.music.bitchord.sharedui.resources.desktop_eq_tilt
import com.music.bitchord.sharedui.resources.desktop_eq_tone
import com.music.bitchord.sharedui.resources.desktop_eq_tone_pad_description
import com.music.bitchord.sharedui.resources.desktop_eq_use_recommended
import com.music.bitchord.sharedui.resources.desktop_equalizer
import com.music.bitchord.sharedui.resources.desktop_save
import com.music.bitchord.sharedui.resources.selected
import com.music.bitchord.sharedui.resources.vinyl_custom
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

/** The equaliser, with the phone's controls and wording: tone pad or twelve sliders, presets, balance. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerPage(settings: DesktopSettings) {
    val eq by settings.equalizer.collectAsState()
    var saving by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<SavedEqualizerPreset?>(null) }
    var deleting by remember { mutableStateOf<SavedEqualizerPreset?>(null) }
    val on = eq.enabled

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 40.dp, vertical = 32.dp)) {
        item {
          Column(Modifier.widthIn(max = 820.dp)) {
            Text(stringResource(Res.string.desktop_equalizer), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(20.dp))
            ToggleRow(stringResource(Res.string.desktop_equalizer), stringResource(Res.string.desktop_eq_subtitle), on, settings::setEqualizerEnabled)
            Spacer(Modifier.height(16.dp))
            // Off, everything below reads as unavailable rather than idle.
            Column(Modifier.alpha(if (on) 1f else 0.38f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(eq.modeValue == EqualizerMode.DYNAMIC, { settings.setEqualizerMode(EqualizerMode.DYNAMIC) }, { Text(stringResource(Res.string.desktop_eq_dynamic)) }, enabled = on)
                    FilterChip(eq.modeValue == EqualizerMode.MANUAL, { settings.setEqualizerMode(EqualizerMode.MANUAL) }, { Text(stringResource(Res.string.desktop_eq_manual)) }, enabled = on)
                }
                Spacer(Modifier.height(24.dp))
                when (eq.modeValue) {
                    EqualizerMode.DYNAMIC -> ToneSection(eq, on, settings)
                    EqualizerMode.MANUAL -> ManualSection(eq, on, settings, onSave = { saving = true }, onRename = { renaming = it }, onDelete = { deleting = it })
                }
                Spacer(Modifier.height(28.dp))
                Section(stringResource(Res.string.desktop_eq_balance))
                BalanceSlider(eq.balance, on, settings::setEqualizerBalance)
                Footer(stringResource(Res.string.desktop_eq_balance_footer))
            }
          }
        }
    }

    if (saving) {
        NameDialog(stringResource(Res.string.desktop_eq_save_preset_title), initial = "", onDismiss = { saving = false }) {
            settings.saveCustomEqualizerPreset(it)
            saving = false
        }
    }
    renaming?.let { target ->
        NameDialog(stringResource(Res.string.desktop_eq_rename_preset), initial = target.name, onDismiss = { renaming = null }) {
            settings.renameCustomEqualizerPreset(target.id, it)
            renaming = null
        }
    }
    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(Res.string.desktop_delete), maxLines = 1) },
            text = { Text(target.name) },
            confirmButton = { TextButton({ settings.deleteCustomEqualizerPreset(target.id); deleting = null }) { Text(stringResource(Res.string.desktop_delete)) } },
            dismissButton = { TextButton({ deleting = null }) { Text(stringResource(Res.string.cancel)) } },
        )
    }
}

@Composable
private fun ToneSection(eq: EqualizerSettings, on: Boolean, settings: DesktopSettings) {
    Section(stringResource(Res.string.desktop_eq_tone))
    TonePad(eq.toneX, eq.toneY, on, settings::setEqualizerTone)
    Text(
        stringResource(Res.string.desktop_eq_tilt, signed(eq.toneX)) + "     " + stringResource(Res.string.desktop_eq_contour, signed(eq.toneY)),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(PAD_WIDTH).padding(vertical = 12.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!eq.focused, { settings.setEqualizerFocused(false) }, { Text(stringResource(Res.string.desktop_eq_broad)) }, enabled = on)
        FilterChip(eq.focused, { settings.setEqualizerFocused(true) }, { Text(stringResource(Res.string.desktop_eq_focused)) }, enabled = on)
    }
    Footer(stringResource(if (eq.focused) Res.string.desktop_eq_focused_footer else Res.string.desktop_eq_broad_footer))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualSection(
    eq: EqualizerSettings,
    on: Boolean,
    settings: DesktopSettings,
    onSave: () -> Unit,
    onRename: (SavedEqualizerPreset) -> Unit,
    onDelete: (SavedEqualizerPreset) -> Unit,
) {
    val activeCustom = eq.matchingCustomPreset
    Section(stringResource(Res.string.desktop_eq_preset))
    if (eq.customPresets.isNotEmpty()) {
        Text(stringResource(Res.string.desktop_eq_custom_presets), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        eq.customPresets.forEach { custom ->
            Row(
                Modifier.fillMaxWidth().clickable(enabled = on) { settings.applyCustomEqualizerPreset(custom.id) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                    if (custom == activeCustom) Icon(Icons.Rounded.Check, stringResource(Res.string.selected), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(custom.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(Res.string.desktop_eq_preamp_value, formatGain(custom.preampDb)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton({ onRename(custom) }, enabled = on) { Icon(Icons.Rounded.Edit, stringResource(Res.string.desktop_eq_rename_preset), Modifier.size(18.dp)) }
                IconButton({ onDelete(custom) }, enabled = on) { Icon(Icons.Rounded.Delete, stringResource(Res.string.desktop_delete), Modifier.size(18.dp)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(stringResource(Res.string.desktop_eq_builtin_presets), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
    }
    val selected = eq.preset
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        EqualizerPreset.entries
            .filter { it != EqualizerPreset.CUSTOM || (selected == EqualizerPreset.CUSTOM && activeCustom == null) }
            .forEach { preset ->
                FilterChip(
                    selected = activeCustom == null && preset == selected,
                    onClick = { settings.setEqualizerPreset(preset) },
                    label = { Text(stringResource(presetLabel(preset))) },
                    enabled = on && preset != EqualizerPreset.CUSTOM,
                )
            }
    }
    Spacer(Modifier.height(24.dp))
    Section(stringResource(Res.string.desktop_eq_bands))
    BandSliders(eq, on, settings)
    Footer(stringResource(Res.string.desktop_eq_bands_footer))
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onSave, enabled = on) { Text(stringResource(Res.string.desktop_eq_save_as_preset)) }
        FilledTonalButton({ settings.setEqualizerPreset(EqualizerPreset.RECOMMENDED) }, enabled = on) { Text(stringResource(Res.string.desktop_eq_use_recommended)) }
        TextButton({ settings.setEqualizerPreset(EqualizerPreset.FLAT) }, enabled = on) {
            Text(stringResource(Res.string.desktop_eq_reset_bands), color = if (on) Color(0xFFFF6961) else Color.Unspecified)
        }
    }
    Spacer(Modifier.height(16.dp))
    ToggleRow(stringResource(Res.string.desktop_eq_auto_preamp), stringResource(Res.string.desktop_eq_auto_preamp_subtitle), eq.autoPreamp, settings::setEqualizerAutoPreamp, enabled = on)
    ToggleRow(stringResource(Res.string.desktop_eq_limiter), stringResource(Res.string.desktop_eq_limiter_subtitle), eq.limiter, settings::setEqualizerLimiter, enabled = on)
}

@Composable
private fun BandSliders(eq: EqualizerSettings, on: Boolean, settings: DesktopSettings) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        FaderColumn(stringResource(Res.string.desktop_eq_preamp), eq.preampDb, EqLayout.PREAMP_RANGE_DB, on, "Preamp", settings::setEqualizerPreampDb)
        EqLayout.MANUAL_BANDS_HZ.forEachIndexed { index, hz ->
            FaderColumn(formatFrequency(hz), eq.bands.getOrElse(index) { 0f }, EqLayout.MANUAL_RANGE_DB, on, "band-$index") { value ->
                settings.setEqualizerBands(List(EqLayout.MANUAL_COUNT) { i -> if (i == index) value else eq.bands.getOrElse(i) { 0f } })
            }
        }
    }
}

@Composable
private fun FaderColumn(label: String, value: Float, range: Float, enabled: Boolean, tag: String, onChange: (Float) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(52.dp)) {
        Text(
            formatGain(value),
            style = MaterialTheme.typography.labelSmall,
            color = if (abs(value) < 0.05f) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
        Spacer(Modifier.height(8.dp))
        VerticalFader(value, range, enabled, "$label, ${formatGain(value)} dB", tag, onChange)
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** Drag or click to set; double-click puts it back to 0. Half-decibel steps, with a detent at 0. */
@Composable
private fun VerticalFader(value: Float, range: Float, enabled: Boolean, description: String, tag: String, onChange: (Float) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val track = Color(0xFF3A3A3C)
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    fun valueAt(y: Float, height: Float): Float = snapGain((0.5f - y / height) * 2f * range, range)
    Canvas(
        Modifier
            .size(width = 28.dp, height = FADER_HEIGHT)
            .testTag(tag)
            .semantics {
                contentDescription = description
                stateDescription = "${formatGain(current)} dB"
                progressBarRangeInfo = ProgressBarRangeInfo(current, -range..range)
                if (!enabled) disabled()
                setProgress { target -> if (enabled) change(snapGain(target, range)); enabled }
            }
            .pointerInput(enabled, range) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onDoubleTap = { change(0f) },
                    onTap = { change(valueAt(it.y, size.height.toFloat())) },
                )
            }
            .pointerInput(enabled, range) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { change(valueAt(it.y, size.height.toFloat())) },
                    onDrag = { pointer, _ -> change(valueAt(pointer.position.y, size.height.toFloat())) },
                )
            },
    ) {
        val cx = size.width / 2
        val mid = size.height / 2
        val y = mid - (current / range) * mid
        drawLine(track, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        drawLine(Color(0xFF636366), Offset(cx - 7.dp.toPx(), mid), Offset(cx + 7.dp.toPx(), mid), strokeWidth = 1.dp.toPx())
        drawLine(accent, Offset(cx, mid), Offset(cx, y), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(Color.White, radius = 9.dp.toPx(), center = Offset(cx, y))
    }
}

/** Steps of [EqLayout.TONE_STEPS] each way: left warm, right bright, down scooped, up forward. */
@Composable
private fun TonePad(x: Int, y: Int, enabled: Boolean, onChange: (Int, Int) -> Unit) {
    val steps = EqLayout.TONE_STEPS
    val change by rememberUpdatedState(onChange)
    val accent = MaterialTheme.colorScheme.primary
    val density = androidx.compose.ui.platform.LocalDensity.current
    val inset = with(density) { PAD_INSET.toPx() }
    // Through the same inset the dots are drawn with, so a click lands on the dot under it.
    fun stepAt(pos: Offset, w: Float, h: Float): Pair<Int, Int> {
        val fx = ((pos.x - inset) / (w - inset * 2)).coerceIn(0f, 1f)
        val fy = ((pos.y - inset) / (h - inset * 2)).coerceIn(0f, 1f)
        return (fx * 2 * steps - steps).roundToInt() to (steps - fy * 2 * steps).roundToInt()
    }
    val description = stringResource(Res.string.desktop_eq_tone_pad_description, signed(x), signed(y))
    Canvas(
        Modifier
            .size(width = PAD_WIDTH, height = PAD_HEIGHT)
            .testTag("tone-pad")
            .semantics { contentDescription = description }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onDoubleTap = { change(0, 0) },
                    onTap = { val (sx, sy) = stepAt(it, size.width.toFloat(), size.height.toFloat()); change(sx, sy) },
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectDragGestures(
                    onDragStart = { val (sx, sy) = stepAt(it, size.width.toFloat(), size.height.toFloat()); change(sx, sy) },
                    onDrag = { p, _ -> val (sx, sy) = stepAt(p.position, size.width.toFloat(), size.height.toFloat()); change(sx, sy) },
                )
            },
    ) {
        drawRoundRect(Color(0xFF1C1C1E), cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()))
        val pad = PAD_INSET.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        fun at(sx: Int, sy: Int) = Offset(pad + (sx + steps) / (2f * steps) * w, pad + (steps - sy) / (2f * steps) * h)
        for (i in -steps..steps) for (j in -steps..steps) {
            drawCircle(Color(0xFF636366), radius = if (i == 0 || j == 0) 2.5.dp.toPx() else 1.6.dp.toPx(), center = at(i, j))
        }
        drawCircle(accent.copy(alpha = 0.25f), radius = 22.dp.toPx(), center = at(x, y))
        drawCircle(Color.White, radius = 13.dp.toPx(), center = at(x, y))
    }
}

@Composable
private fun BalanceSlider(balance: Float, enabled: Boolean, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.widthIn(max = 520.dp)) {
        Text(stringResource(Res.string.desktop_eq_balance_left), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = balance,
            // A little detent at the centre, which is where it is wanted back most.
            onValueChange = { onChange(if (abs(it) < 0.04f) 0f else it) },
            valueRange = -1f..1f,
            enabled = enabled,
            colors = androidx.compose.material3.SliderDefaults.colors(
                activeTrackColor = Color(0xFF3A3A3C),
                inactiveTrackColor = Color(0xFF3A3A3C),
                disabledActiveTrackColor = Color(0xFF3A3A3C),
                disabledInactiveTrackColor = Color(0xFF3A3A3C),
            ),
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp).testTag("balance"),
        )
        Text(stringResource(Res.string.desktop_eq_balance_right), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text(stringResource(Res.string.desktop_eq_preset_name)) }, modifier = Modifier.testTag("preset-name"))
        },
        confirmButton = { TextButton({ onConfirm(name) }, enabled = name.isNotBlank()) { Text(stringResource(Res.string.desktop_save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

@Composable
private fun Footer(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

internal fun presetLabel(preset: EqualizerPreset): StringResource = when (preset) {
    EqualizerPreset.FLAT -> Res.string.desktop_eq_preset_flat
    EqualizerPreset.RECOMMENDED -> Res.string.desktop_eq_preset_recommended
    EqualizerPreset.ACOUSTIC -> Res.string.desktop_eq_preset_acoustic
    EqualizerPreset.BASS_BOOST -> Res.string.desktop_eq_preset_bass_boost
    EqualizerPreset.BASS_CUT -> Res.string.desktop_eq_preset_bass_cut
    EqualizerPreset.VOCAL -> Res.string.desktop_eq_preset_vocal
    EqualizerPreset.TREBLE_BOOST -> Res.string.desktop_eq_preset_treble_boost
    EqualizerPreset.TREBLE_CUT -> Res.string.desktop_eq_preset_treble_cut
    EqualizerPreset.LOUDNESS -> Res.string.desktop_eq_preset_loudness
    EqualizerPreset.SPOKEN_WORD -> Res.string.desktop_eq_preset_spoken_word
    EqualizerPreset.ELECTRONIC -> Res.string.desktop_eq_preset_electronic
    EqualizerPreset.ROCK -> Res.string.desktop_eq_preset_rock
    EqualizerPreset.HIP_HOP -> Res.string.desktop_eq_preset_hip_hop
    EqualizerPreset.JAZZ -> Res.string.desktop_eq_preset_jazz
    EqualizerPreset.CLASSICAL -> Res.string.desktop_eq_preset_classical
    EqualizerPreset.SMALL_SPEAKERS -> Res.string.desktop_eq_preset_small_speakers
    EqualizerPreset.LATE_NIGHT -> Res.string.desktop_eq_preset_late_night
    EqualizerPreset.CUSTOM -> Res.string.vinyl_custom
}

/** Half-decibel steps, with a wider one at zero so flat is easy to land on (as on the phone). */
internal fun snapGain(raw: Float, range: Float): Float {
    if (abs(raw) < ZERO_DETENT_DB) return 0f
    return ((raw * 2f).roundToInt() / 2f).coerceIn(-range, range)
}

internal fun formatGain(value: Float): String {
    val trimmed = if (abs(value - value.roundToInt()) < 0.05f) value.roundToInt().toString() else "%.1f".format(value)
    return when {
        abs(value) < 0.05f -> "0"
        value > 0 -> "+$trimmed"
        else -> trimmed
    }
}

/** "60", "2.5k", "14k": the labels a hardware equaliser prints. */
internal fun formatFrequency(hz: Float): String = when {
    hz < 1_000f -> hz.roundToInt().toString()
    hz % 1_000f == 0f -> "${(hz / 1_000f).roundToInt()}k"
    else -> "%.1fk".format(hz / 1_000f)
}

private fun signed(value: Int): String = if (value > 0) "+$value" else value.toString()

private val FADER_HEIGHT = 170.dp
private val PAD_WIDTH = 380.dp
private val PAD_HEIGHT = 240.dp
private val PAD_INSET = 22.dp
private const val ZERO_DETENT_DB = 0.6f
