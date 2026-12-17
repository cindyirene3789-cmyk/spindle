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
            Text("Equalizer", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(20.dp))
            ToggleRow("Equalizer", "Shapes the sound inside Spindle, before it reaches the system.", on, settings::setEqualizerEnabled)
            Spacer(Modifier.height(16.dp))
            // Off, everything below reads as unavailable rather than idle.
            Column(Modifier.alpha(if (on) 1f else 0.38f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(eq.modeValue == EqualizerMode.DYNAMIC, { settings.setEqualizerMode(EqualizerMode.DYNAMIC) }, { Text("Dynamic") }, enabled = on)
                    FilterChip(eq.modeValue == EqualizerMode.MANUAL, { settings.setEqualizerMode(EqualizerMode.MANUAL) }, { Text("Manual") }, enabled = on)
                }
                Spacer(Modifier.height(24.dp))
                when (eq.modeValue) {
                    EqualizerMode.DYNAMIC -> ToneSection(eq, on, settings)
                    EqualizerMode.MANUAL -> ManualSection(eq, on, settings, onSave = { saving = true }, onRename = { renaming = it }, onDelete = { deleting = it })
                }
                Spacer(Modifier.height(28.dp))
                Section("Balance")
                BalanceSlider(eq.balance, on, settings::setEqualizerBalance)
                Footer("Shifts the sound towards one ear by quietening the other.")
            }
          }
        }
    }

    if (saving) {
        NameDialog("Save equalizer preset", initial = "", onDismiss = { saving = false }) {
            settings.saveCustomEqualizerPreset(it)
            saving = false
        }
    }
    renaming?.let { target ->
        NameDialog("Rename preset", initial = target.name, onDismiss = { renaming = null }) {
            settings.renameCustomEqualizerPreset(target.id, it)
            renaming = null
        }
    }
    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete", maxLines = 1) },
            text = { Text(target.name) },
            confirmButton = { TextButton({ settings.deleteCustomEqualizerPreset(target.id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ToneSection(eq: EqualizerSettings, on: Boolean, settings: DesktopSettings) {
    Section("Tone")
    TonePad(eq.toneX, eq.toneY, on, settings::setEqualizerTone)
    Text(
        "Tilt ${signed(eq.toneX)}     Contour ${signed(eq.toneY)}",
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(PAD_WIDTH).padding(vertical = 12.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!eq.focused, { settings.setEqualizerFocused(false) }, { Text("Broad") }, enabled = on)
        FilterChip(eq.focused, { settings.setEqualizerFocused(true) }, { Text("Focused") }, enabled = on)
    }
    Footer(
        "Drag left for a warmer sound and right for a brighter one; down scoops the middle, up brings it forward. " +
            if (eq.focused) "Focused works on narrower stretches, so it changes less around what it moves."
            else "Broad moves wide stretches of the spectrum at once.",
    )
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
    Section("Preset")
    if (eq.customPresets.isNotEmpty()) {
        Text("Custom presets", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        eq.customPresets.forEach { custom ->
            Row(
                Modifier.fillMaxWidth().clickable(enabled = on) { settings.applyCustomEqualizerPreset(custom.id) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                    if (custom == activeCustom) Icon(Icons.Rounded.Check, "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(custom.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Preamp ${formatGain(custom.preampDb)} dB", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton({ onRename(custom) }, enabled = on) { Icon(Icons.Rounded.Edit, "Rename preset", Modifier.size(18.dp)) }
                IconButton({ onDelete(custom) }, enabled = on) { Icon(Icons.Rounded.Delete, "Delete", Modifier.size(18.dp)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Built-in presets", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    label = { Text(presetLabel(preset)) },
                    enabled = on && preset != EqualizerPreset.CUSTOM,
                )
            }
    }
    Spacer(Modifier.height(24.dp))
    Section("Bands")
    BandSliders(eq, on, settings)
    Footer("Moving a band leaves the preset behind and the curve becomes your own.")
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onSave, enabled = on) { Text("Save as preset") }
        FilledTonalButton({ settings.setEqualizerPreset(EqualizerPreset.RECOMMENDED) }, enabled = on) { Text("Use recommended") }
        TextButton({ settings.setEqualizerPreset(EqualizerPreset.FLAT) }, enabled = on) {
            Text("Reset all bands", color = if (on) Color(0xFFFF6961) else Color.Unspecified)
        }
    }
    Spacer(Modifier.height(16.dp))
    ToggleRow("Auto preamp", "Automatically lower headroom to prevent clipping when boosting bands", eq.autoPreamp, settings::setEqualizerAutoPreamp, enabled = on)
    ToggleRow("Limiter", "Prevent output distortion when boosted frequencies exceed full scale", eq.limiter, settings::setEqualizerLimiter, enabled = on)
}

@Composable
private fun BandSliders(eq: EqualizerSettings, on: Boolean, settings: DesktopSettings) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        FaderColumn("Preamp", eq.preampDb, EqLayout.PREAMP_RANGE_DB, on, "Preamp", settings::setEqualizerPreampDb)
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
    Canvas(
        Modifier
            .size(width = PAD_WIDTH, height = PAD_HEIGHT)
            .testTag("tone-pad")
            .semantics { contentDescription = "Tone pad, tilt ${signed(x)}, contour ${signed(y)}" }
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
        Text("L", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        Text("R", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text("Preset name") }, modifier = Modifier.testTag("preset-name"))
        },
        confirmButton = { TextButton({ onConfirm(name) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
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

internal fun presetLabel(preset: EqualizerPreset): String = when (preset) {
    EqualizerPreset.FLAT -> "Flat"
    EqualizerPreset.RECOMMENDED -> "Recommended"
    EqualizerPreset.ACOUSTIC -> "Acoustic"
    EqualizerPreset.BASS_BOOST -> "Bass boost"
    EqualizerPreset.BASS_CUT -> "Bass cut"
    EqualizerPreset.VOCAL -> "Vocal"
    EqualizerPreset.TREBLE_BOOST -> "Treble boost"
    EqualizerPreset.TREBLE_CUT -> "Treble cut"
    EqualizerPreset.LOUDNESS -> "Loudness"
    EqualizerPreset.SPOKEN_WORD -> "Spoken word"
    EqualizerPreset.ELECTRONIC -> "Electronic"
    EqualizerPreset.ROCK -> "Rock"
    EqualizerPreset.HIP_HOP -> "Hip-hop"
    EqualizerPreset.JAZZ -> "Jazz"
    EqualizerPreset.CLASSICAL -> "Classical"
    EqualizerPreset.SMALL_SPEAKERS -> "Small speakers"
    EqualizerPreset.LATE_NIGHT -> "Late night"
    EqualizerPreset.CUSTOM -> "Custom"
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
