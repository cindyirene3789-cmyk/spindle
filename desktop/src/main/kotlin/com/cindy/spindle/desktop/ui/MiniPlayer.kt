package com.cindy.spindle.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.desktop_open_player
import com.music.bitchord.sharedui.resources.pause
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.sharedui.resources.repeat_all
import com.music.bitchord.sharedui.resources.repeat_one
import com.music.bitchord.sharedui.resources.repeat_off
import com.music.bitchord.sharedui.resources.shuffle_off
import com.music.bitchord.sharedui.resources.shuffle_on
import com.music.bitchord.sharedui.resources.widget_next
import com.music.bitchord.sharedui.resources.widget_previous
import org.jetbrains.compose.resources.stringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.cindy.spindle.desktop.playback.PlayerController
import com.cindy.spindle.desktop.playback.PlayerState
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.player.RepeatModes

internal fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

private val Dim = Color(0xFF8E8E93)

/** The bar along the bottom of the window. Clicking the song opens the full player. */
@Composable
fun MiniPlayer(state: PlayerState, player: PlayerController, onOpen: () -> Unit) {
    val song = state.song ?: return
    val volume by PlayerPlatform.host.volume.level.collectAsState()
    Row(
        Modifier.fillMaxWidth().height(84.dp).background(Color(0xFF141416)).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpen).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = song.thumbnailUrl, contentDescription = stringResource(Res.string.desktop_open_player), contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF1C1C1E)),
            )
            Column {
                Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = Dim)
            }
        }
        Column(Modifier.weight(1.4f), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = player::toggleShuffle) {
                    Icon(
                        Icons.Rounded.Shuffle, contentDescription = stringResource(if (state.queue.shuffle) Res.string.shuffle_on else Res.string.shuffle_off),
                        tint = if (state.queue.shuffle) Color.White else Dim,
                    )
                }
                IconButton(onClick = player::previous) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(Res.string.widget_previous))
                }
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).background(Color.White).clickable(onClick = player::togglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(Modifier.size(20.dp), color = Color.Black, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(if (state.isPlaying) Res.string.pause else Res.string.play), tint = Color.Black,
                        )
                    }
                }
                IconButton(onClick = player::next, enabled = state.queue.hasNext) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(Res.string.widget_next))
                }
                IconButton(onClick = player::cycleRepeat) {
                    val mode = state.queue.repeatMode
                    Icon(
                        if (mode == RepeatModes.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = stringResource(
                            when (mode) {
                                RepeatModes.ONE -> Res.string.repeat_one
                                RepeatModes.ALL -> Res.string.repeat_all
                                else -> Res.string.repeat_off
                            },
                        ),
                        tint = if (mode == RepeatModes.OFF) Dim else Color.White,
                    )
                }
            }
            Scrubber(player, state.durationMs)
        }
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
            Slider(
                value = volume,
                onValueChange = PlayerPlatform.host.volume::set,
                modifier = Modifier.width(120.dp).padding(start = 8.dp),
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
            )
        }
    }
}

@Composable
private fun Scrubber(player: PlayerController, durationMs: Long) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val positionMs = player.position.positionMs
    val fraction = dragging ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(formatTime(if (dragging != null) (fraction * durationMs).toLong() else positionMs), style = MaterialTheme.typography.labelSmall, color = Dim)
        Slider(
            value = fraction,
            onValueChange = { dragging = it },
            onValueChangeFinished = { dragging?.let(player::seekFraction); dragging = null },
            enabled = durationMs > 0,
            modifier = Modifier.width(420.dp).height(20.dp),
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
        )
        Text(formatTime(durationMs), style = MaterialTheme.typography.labelSmall, color = Dim)
    }
}
