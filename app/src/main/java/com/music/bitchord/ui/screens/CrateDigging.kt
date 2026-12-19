package com.music.bitchord.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.music.bitchord.data.model.Song

/** Crate digging as a full-screen dialog: see [CrateDiggingContent], which the computer app shares. */
@Composable
fun CrateDiggingDialog(
    songs: List<Song>,
    /** Plays one song on its own, for the card on top. */
    onPreview: (Song) -> Unit,
    /** Plays the keepers, in the order they were kept. */
    onPlayKept: (List<Song>) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        // Edge to edge, so the page behind doesn't show above the card.
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        CrateDiggingContent(songs, onPreview, onPlayKept, onDismiss)
    }
}
