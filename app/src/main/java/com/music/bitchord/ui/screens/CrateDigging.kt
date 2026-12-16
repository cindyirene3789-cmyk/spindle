package com.music.bitchord.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.icons.BitChordIcons
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Crate digging: a list's songs one card at a time, each playing as it comes
 * up. Swipe right (or the heart) to keep it, left (or the cross) to skip. At the
 * end the keepers play as a queue. Kept songs live only in this screen: a
 * guest has nowhere on YouTube to save a streamed song, and this asks for no
 * sign-in.
 */
@Composable
fun CrateDiggingDialog(
    songs: List<Song>,
    /** Plays one song on its own, for the card on top. */
    onPreview: (Song) -> Unit,
    /** Plays the keepers, in the order they were kept. */
    onPlayKept: (List<Song>) -> Unit,
    onDismiss: () -> Unit,
) {
    var index by remember(songs) { mutableIntStateOf(0) }
    val kept = remember(songs) { mutableStateListOf<Song>() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val throwPx = with(LocalDensity.current) { 120.dp.toPx() }
    val flyPx = with(LocalDensity.current) { 600.dp.toPx() }

    LaunchedEffect(index) {
        songs.getOrNull(index)?.let(onPreview)
    }

    fun decide(keep: Boolean) {
        // A second tap while the card is still flying would keep or skip the same card twice.
        if (offset.isRunning) return
        val song = songs.getOrNull(index) ?: return
        scope.launch {
            offset.animateTo(if (keep) flyPx else -flyPx, tween(180))
            if (keep) kept += song
            index++
            offset.snapTo(0f)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        // Edge to edge, so the page behind doesn't show above the card.
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF0E0E10))
                .safeDrawingPadding(),
        ) {
            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close), tint = Color.White)
            }
            Column(
                Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 56.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(R.string.crate_digging),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    stringResource(R.string.crate_kept_count, kept.size, songs.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.6f),
                )
                Spacer(Modifier.height(24.dp))
                val song = songs.getOrNull(index)
                if (song != null) {
                    Box(
                        Modifier
                            .widthIn(max = 360.dp)
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .graphicsLayer {
                                translationX = offset.value
                                rotationZ = offset.value / 40f
                            }
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF26262B))
                            .pointerInput(index) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        when {
                                            offset.value > throwPx -> decide(keep = true)
                                            offset.value < -throwPx -> decide(keep = false)
                                            else -> scope.launch { offset.animateTo(0f, tween(160)) }
                                        }
                                    },
                                    onDragCancel = { scope.launch { offset.animateTo(0f, tween(160)) } },
                                ) { change, dragAmount ->
                                    change.consume()
                                    scope.launch { offset.snapTo(offset.value + dragAmount) }
                                }
                            },
                    ) {
                        AsyncImage(
                            model = song.thumbnailUrl.artworkAt(720),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        // Which way the card is leaning, said in words as well as by angle.
                        val lean = offset.value / throwPx
                        if (abs(lean) > 0.25f) {
                            Text(
                                stringResource(if (lean > 0) R.string.crate_keep else R.string.crate_skip),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .align(if (lean > 0) Alignment.TopStart else Alignment.TopEnd)
                                    .padding(16.dp)
                                    .background(
                                        if (lean > 0) Color(0xCC1DB954) else Color(0xCCE5484D),
                                        RoundedCornerShape(8.dp),
                                    )
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        song.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        song.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                        FilledIconButton(
                            onClick = { decide(keep = false) },
                            modifier = Modifier.size(64.dp),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF2E2E33)),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.crate_skip), tint = Color.White)
                        }
                        FilledIconButton(
                            onClick = { decide(keep = true) },
                            modifier = Modifier.size(64.dp),
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White),
                        ) {
                            Icon(BitChordIcons.Heart, contentDescription = stringResource(R.string.crate_keep), tint = Color.Black)
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                    Text(
                        stringResource(if (kept.isEmpty()) R.string.crate_none_kept else R.string.crate_finished),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(24.dp))
                    if (kept.isNotEmpty()) {
                        Button(
                            onClick = {
                                onPlayKept(kept.toList())
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        ) {
                            Text(stringResource(R.string.crate_play_kept, kept.size))
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.done), color = Color.White)
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
