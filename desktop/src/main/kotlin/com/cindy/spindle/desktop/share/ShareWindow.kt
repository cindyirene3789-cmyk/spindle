package com.cindy.spindle.desktop.share

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindow
import androidx.compose.ui.window.rememberDialogState
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.VinylMedium
import com.music.bitchord.ui.player.ShareClip
import com.music.bitchord.ui.player.playlistLink
import com.music.bitchord.ui.player.songLink
import com.music.bitchord.ui.screens.vinylColourArgb
import com.music.bitchord.ui.screens.vinylColourChoices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.desktop_layout_cassette
import com.music.bitchord.sharedui.resources.desktop_layout_reel
import com.music.bitchord.sharedui.resources.vinyl_medium_cd
import com.music.bitchord.sharedui.resources.vinyl_medium_open_reel
import com.music.bitchord.sharedui.resources.desktop_share_colour
import com.music.bitchord.sharedui.resources.desktop_share_copy_link
import com.music.bitchord.sharedui.resources.desktop_share_failed
import com.music.bitchord.sharedui.resources.desktop_share_link_copied
import com.music.bitchord.sharedui.resources.desktop_share_making
import com.music.bitchord.sharedui.resources.desktop_share_my_shelf
import com.music.bitchord.sharedui.resources.desktop_share_now_spinning
import com.music.bitchord.sharedui.resources.desktop_share_record
import com.music.bitchord.sharedui.resources.desktop_share_save_video
import com.music.bitchord.sharedui.resources.desktop_share_saved_to
import com.music.bitchord.sharedui.resources.desktop_share_title
import org.jetbrains.compose.resources.stringResource
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

/** What the share window shows: a song, or a whole album or playlist. */
data class ShareItem(
    val title: String,
    val artist: String,
    val coverUrl: String?,
    /** A YouTube Music link anyone can open, or null for a song or list with none. */
    val link: String?,
    val isPlaylist: Boolean,
) {
    companion object {
        fun song(song: Song) = ShareItem(song.title, song.artist, song.thumbnailUrl, songLink(song.videoId), isPlaylist = false)
        fun collection(browseId: String, title: String, subtitle: String, coverUrl: String?) =
            ShareItem(title, subtitle, coverUrl, playlistLink(browseId), isPlaylist = true)
    }
}

/** The share window's one request at a time, opened from a menu anywhere in the app. */
object DesktopShare {
    val request = MutableStateFlow<ShareItem?>(null)
    fun open(item: ShareItem) { request.value = item }
}

private enum class Status { IDLE, MAKING, SAVED, FAILED, COPIED }

/** Share as vinyl: the spinning clip, its record, cassette or reel and colour, then Save video or Copy link. */
@Composable
fun ShareWindow(item: ShareItem, onClose: () -> Unit) {
    DialogWindow(
        onCloseRequest = onClose,
        state = rememberDialogState(size = DpSize(480.dp, 900.dp)),
        title = stringResource(Res.string.desktop_share_title),
        resizable = false,
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0E0E10))) {
            ShareContent(item)
        }
    }
}

@Composable
private fun ShareContent(item: ShareItem) {
    val scope = rememberCoroutineScope()
    var colour by remember(item) { mutableIntStateOf(vinylColourArgb(item.title)) }
    var medium by remember(item) { mutableStateOf(VinylMedium.RECORD) }
    var status by remember(item) { mutableStateOf(Status.IDLE) }
    val eyebrow = stringResource(if (item.isPlaylist) Res.string.desktop_share_my_shelf else Res.string.desktop_share_now_spinning)
    // The cover is loaded once; only the drawing is redone for a new colour or look.
    val cover by produceState<org.jetbrains.skia.Image?>(null, item.coverUrl) {
        value = withContext(Dispatchers.IO) { ShareVideo.loadCover(item.coverUrl) }
    }
    val painter by produceState<ShareClipPainter?>(null, cover, colour, medium, eyebrow) {
        value = withContext(Dispatchers.Default) { ShareClipPainter(ShareCard(item.title, item.artist, eyebrow, cover, colour, medium)) }
    }
    var ms by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (true) withFrameMillis { ms = it - start }
    }
    val busy = status == Status.MAKING

    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.weight(1f).aspectRatio(ShareClip.WIDTH / ShareClip.HEIGHT.toFloat()).clip(RoundedCornerShape(16.dp)).background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            val drawn = painter
            if (drawn == null) {
                CircularProgressIndicator(color = Color.White)
            } else {
                Canvas(Modifier.fillMaxSize()) {
                    val frame = ms
                    drawIntoCanvas { canvas ->
                        val native = canvas.nativeCanvas
                        native.save()
                        native.scale(size.width / ShareClip.WIDTH, size.height / ShareClip.HEIGHT)
                        drawn.draw(native, frame)
                        native.restore()
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((choice, label) in listOf(VinylMedium.RECORD to Res.string.desktop_share_record, VinylMedium.CASSETTE to Res.string.desktop_layout_cassette, VinylMedium.REEL to Res.string.desktop_layout_reel, VinylMedium.CD to Res.string.vinyl_medium_cd, VinylMedium.OPEN_REEL to Res.string.vinyl_medium_open_reel)) {
                FilterChip(
                    selected = medium == choice,
                    enabled = !busy,
                    onClick = { if (medium != choice) { medium = choice; status = Status.IDLE } },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            vinylColourChoices.forEachIndexed { index, choice ->
                val chosen = choice == colour
                val description = stringResource(Res.string.desktop_share_colour, index + 1, vinylColourChoices.size)
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(choice).copy(alpha = if (busy) 0.5f else 1f))
                        .border(if (chosen) 3.dp else 0.dp, if (chosen) Color.White else Color.Transparent, CircleShape)
                        .selectable(selected = chosen, enabled = !busy, role = Role.RadioButton) { colour = choice; status = Status.IDLE }
                        .semantics { contentDescription = description },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            when (status) {
                Status.MAKING -> stringResource(Res.string.desktop_share_making)
                // The folder on disk, which keeps its English name.
                Status.SAVED -> stringResource(Res.string.desktop_share_saved_to, if (com.cindy.spindle.desktop.Platform.isMac) "Movies" else "Videos")
                Status.FAILED -> stringResource(Res.string.desktop_share_failed)
                Status.COPIED -> stringResource(Res.string.desktop_share_link_copied)
                Status.IDLE -> ""
            },
            color = Color.White.copy(alpha = 0.75f),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.height(22.dp),
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                val card = painter?.card ?: return@Button
                status = Status.MAKING
                scope.launch {
                    val file = ShareVideo.fileFor(ShareVideo.saveFolder(), item.title)
                    val ok = withContext(Dispatchers.Default) { ShareVideo.export(card, file) }
                    status = if (ok) Status.SAVED else Status.FAILED
                    if (ok) ShareVideo.reveal(file)
                }
            },
            enabled = painter != null && !busy,
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            if (busy) CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            else Text(stringResource(Res.string.desktop_share_save_video))
        }
        item.link?.let { link ->
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = {
                    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(link), null)
                    status = Status.COPIED
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text(stringResource(Res.string.desktop_share_copy_link), color = Color.White) }
        }
    }
}
