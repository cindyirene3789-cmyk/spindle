package com.music.bitchord.ui.player

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Artwork-derived now-playing tint. Defaults to white outside the player
 * (dialogs, queue sheets, and any other hosts).
 */
internal val LocalPlayerAccent = compositionLocalOf { Color.White }

/** The layout picker's cards: draw this vinyl look instead of the saved one (Record, Cassette or Reel-to-Reel). */
internal val LocalVinylAppearanceOverride =
    compositionLocalOf<com.music.bitchord.data.settings.VinylAppearance?> { null }

/**
 * The vinyl look to draw: the picker card's override, else the saved one. A helper
 * rather than inline, so the player's large composables keep their DEX register budget.
 */
@androidx.compose.runtime.Composable
internal fun rememberVinylStyle(): androidx.compose.runtime.State<com.music.bitchord.data.settings.VinylAppearance> {
    val saved = PlayerSettings.vinylAppearance.collectAsStateWithLifecycle()
    val override = LocalVinylAppearanceOverride.current ?: return saved
    return androidx.compose.runtime.rememberUpdatedState(override)
}

/**
 * Last resolved album ink survives expanded-player disposal during collapse.
 * It is only replaced by actual artwork color, never a loading placeholder.
 */
internal object PlayerAccentMemory {
    var lastResolved by mutableStateOf(Color.White)
}
