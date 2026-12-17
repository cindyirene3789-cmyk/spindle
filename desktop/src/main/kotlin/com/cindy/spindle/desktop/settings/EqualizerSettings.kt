package com.cindy.spindle.desktop.settings

import com.cindy.spindle.desktop.playback.AudioEngine
import com.music.bitchord.data.settings.EqualizerMode
import com.music.bitchord.playback.CustomEqualizerPreset
import com.music.bitchord.playback.EqCurve
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.EqualizerPreset
import com.music.bitchord.playback.equalizerCurve
import com.music.bitchord.playback.migrateEqualizerBands
import kotlinx.serialization.Serializable

/** One of the listener's own saved curves. */
@Serializable
data class SavedEqualizerPreset(
    val id: String,
    val name: String,
    val bandsDb: List<Float>,
    val preampDb: Float = 0f,
) {
    fun toPreset() = CustomEqualizerPreset(id, name, bandsDb, preampDb)
}

/**
 * The Mac's equaliser settings: the same controls, ranges and defaults as the phone's
 * (off, tone pad, Flat sliders, Auto preamp and limiter on). Every field has a default,
 * so a settings file from before the equaliser still loads.
 */
@Serializable
data class EqualizerSettings(
    val enabled: Boolean = false,
    val mode: String = EqualizerMode.DYNAMIC.name,
    val toneX: Int = 0,
    val toneY: Int = 0,
    val focused: Boolean = false,
    val balance: Float = 0f,
    val bands: List<Float> = EqualizerPreset.FLAT.bands,
    val preampDb: Float = 0f,
    val autoPreamp: Boolean = true,
    val limiter: Boolean = true,
    val customPresets: List<SavedEqualizerPreset> = emptyList(),
) {
    val modeValue: EqualizerMode
        get() = EqualizerMode.entries.firstOrNull { it.name == mode } ?: EqualizerMode.DYNAMIC

    /** The built-in preset these sliders are, or Custom. */
    val preset: EqualizerPreset get() = EqualizerPreset.matching(bands)

    /** The saved curve these sliders and preamp are, if any. */
    val matchingCustomPreset: SavedEqualizerPreset?
        get() = customPresets.firstOrNull { it.toPreset().matches(bands, preampDb) }

    val curve: EqCurve
        get() = equalizerCurve(modeValue, toneX, toneY, focused, bands, preampDb, autoPreamp)

    fun tuning() = AudioEngine.EqualizerTuning(enabled, curve, balance, limiter)

    /** Values from a file someone edited by hand, or an older version, pulled back into range. */
    fun normalized(): EqualizerSettings = copy(
        mode = modeValue.name,
        toneX = toneX.coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS),
        toneY = toneY.coerceIn(-EqLayout.TONE_STEPS, EqLayout.TONE_STEPS),
        balance = balance.takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f,
        bands = clampBands(if (bands.size == EqLayout.MANUAL_COUNT) bands else migrateEqualizerBands(bands)),
        preampDb = clampPreamp(preampDb),
        customPresets = customPresets.filter { it.name.isNotBlank() }.map {
            it.copy(bandsDb = clampBands(migrateEqualizerBands(it.bandsDb)), preampDb = clampPreamp(it.preampDb))
        },
    )

    companion object {
        fun clampBands(bands: List<Float>): List<Float> = List(EqLayout.MANUAL_COUNT) { i ->
            bands.getOrNull(i)?.takeIf { it.isFinite() }
                ?.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB) ?: 0f
        }

        fun clampPreamp(db: Float): Float =
            db.takeIf { it.isFinite() }?.coerceIn(-EqLayout.PREAMP_RANGE_DB, EqLayout.PREAMP_RANGE_DB) ?: 0f
    }
}
