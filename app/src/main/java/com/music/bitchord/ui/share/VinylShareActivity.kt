package com.music.bitchord.ui.share

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.music.bitchord.BuildConfig
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.player.saveVideoToGallery
import com.music.bitchord.ui.player.shareVideoIntent
import com.music.bitchord.ui.screens.vinylColourArgb
import com.music.bitchord.ui.screens.vinylColourChoices
import java.io.File
import kotlinx.coroutines.launch

/**
 * "Share" from a song's menu: the song as a spinning vinyl record, made into a
 * silent 9:16 clip for a Facebook Story or any other app, with the plain link
 * kept as one more choice. Its own screen, so the player's code stays as it is.
 */
class VinylShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (title.isBlank()) {
            finish()
            return
        }
        val song = SharedSong(
            title = title,
            artist = intent.getStringExtra(EXTRA_ARTIST).orEmpty(),
            coverUrl = intent.getStringExtra(EXTRA_COVER),
            videoId = intent.getStringExtra(EXTRA_VIDEO_ID).orEmpty(),
            playlistLink = intent.getStringExtra(EXTRA_PLAYLIST_LINK),
            isPlaylist = intent.getBooleanExtra(EXTRA_IS_PLAYLIST, false),
        )
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                VinylShareScreen(song, onClose = ::finish)
            }
        }
    }

    companion object {
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_ARTIST = "artist"
        private const val EXTRA_COVER = "cover"
        private const val EXTRA_VIDEO_ID = "video_id"
        private const val EXTRA_IS_PLAYLIST = "is_playlist"
        private const val EXTRA_PLAYLIST_LINK = "playlist_link"

        fun start(context: Context, song: Song) {
            context.startActivity(
                Intent(context, VinylShareActivity::class.java)
                    .putExtra(EXTRA_TITLE, song.title)
                    .putExtra(EXTRA_ARTIST, song.artist)
                    .putExtra(EXTRA_COVER, song.thumbnailUrl)
                    .putExtra(EXTRA_VIDEO_ID, song.videoId),
            )
        }

        /**
         * A playlist or album as the same spinning record: its name and cover,
         * [subtitle] where the artist goes, and [browseId]'s YouTube Music link
         * when it has one anyone else can open.
         */
        fun startPlaylist(context: Context, title: String, subtitle: String, coverUrl: String?, browseId: String) {
            context.startActivity(
                Intent(context, VinylShareActivity::class.java)
                    .putExtra(EXTRA_TITLE, title)
                    .putExtra(EXTRA_ARTIST, subtitle)
                    .putExtra(EXTRA_COVER, coverUrl)
                    .putExtra(EXTRA_IS_PLAYLIST, true)
                    .putExtra(EXTRA_PLAYLIST_LINK, playlistLink(browseId)),
            )
        }
    }
}

private class SharedSong(
    val title: String,
    val artist: String,
    val coverUrl: String?,
    val videoId: String,
    val playlistLink: String? = null,
    val isPlaylist: Boolean = false,
) {
    /** Only a YouTube track or list has a link anyone else can open. */
    val link: String?
        get() = if (isPlaylist) playlistLink else songLink(videoId)
}

private enum class Busy { FACEBOOK, SHARE, SAVE }

@Composable
private fun VinylShareScreen(song: SharedSong, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val eyebrow = stringResource(if (song.isPlaylist) R.string.vinyl_share_my_playlist else R.string.vinyl_share_now_spinning)
    // The song's own colour to start with; the listener can pick another below the preview.
    var accent by remember(song.title) { mutableIntStateOf(vinylColourArgb(song.title)) }
    var medium by remember { mutableStateOf(com.music.bitchord.data.settings.VinylMedium.RECORD) }
    var video by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf<Busy?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    // The cover is loaded once; only the drawing is redone for a new colour, and
    // the old one stays on screen until the new one is ready.
    val cover by produceState<CoverState>(CoverState.Loading, song) {
        value = CoverState.Ready(loadVinylCover(context, song.coverUrl))
    }
    val painter by produceState<VinylFramePainter?>(null, cover, accent, medium) {
        val loaded = cover as? CoverState.Ready ?: return@produceState
        value = vinylPainter(context, VinylCard(song.title, song.artist, eyebrow, loaded.bitmap, accent, medium))
    }
    // The buttons wait for the drawing in the chosen colour, so the clip is never the old one.
    val ready = painter?.card?.colour == accent && busy == null
    val onAccent = if (ColorUtils.calculateLuminance(accent) > 0.45) Color.Black else Color.White
    val storyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    val failedText = stringResource(R.string.vinyl_share_failed)
    val noFacebookText = stringResource(R.string.vinyl_share_no_facebook)
    val savedText = stringResource(R.string.vinyl_share_saved)
    val chooserTitle = stringResource(R.string.vinyl_share_title)

    // Made once, on the first button that needs it, and reused after.
    fun withVideo(action: Busy, use: suspend (File) -> Unit) {
        val drawn = painter ?: return
        if (busy != null || drawn.card.colour != accent) return
        busy = action
        message = null
        scope.launch {
            try {
                val file = video ?: exportVinylVideo(context, drawn)?.also { video = it }
                if (file == null) message = failedText else use(file)
            } finally {
                busy = null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0B0B))
            .systemBarsPadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.vinyl_share_close), tint = Color.White)
            }
            Text(
                text = chooserTitle,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .aspectRatio(VINYL_W / VINYL_H.toFloat())
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF1A1A1A)),
            contentAlignment = Alignment.Center,
        ) {
            val current = painter
            if (current == null) {
                CircularProgressIndicator(color = Color.White)
            } else {
                VinylPreview(current)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((choice, label) in listOf(
                com.music.bitchord.data.settings.VinylMedium.RECORD to R.string.share_on_record,
                com.music.bitchord.data.settings.VinylMedium.CASSETTE to R.string.share_on_cassette,
                com.music.bitchord.data.settings.VinylMedium.REEL to R.string.share_on_reel,
            )) {
                val picked = medium == choice
                androidx.compose.material3.FilterChip(
                    selected = picked,
                    enabled = busy == null,
                    onClick = {
                        if (!picked) {
                            medium = choice
                            // The clip already made shows the other one.
                            video = null
                            message = null
                        }
                    },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        ColourChoices(
            selected = accent,
            enabled = busy == null,
            onPick = { picked ->
                if (picked != accent) {
                    accent = picked
                    // The clip already made is in the old colour.
                    video = null
                    message = null
                }
            },
        )
        Spacer(Modifier.height(6.dp))
        // A fixed slot, so a message coming or going never moves the buttons below.
        Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
            Text(
                text = message ?: if (busy != null) stringResource(R.string.vinyl_share_making) else "",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(6.dp))
        ShareButton(
            label = stringResource(R.string.vinyl_share_facebook_story),
            icon = Icons.Rounded.AddCircle,
            container = Color(accent),
            content = onAccent,
            working = busy == Busy.FACEBOOK,
            enabled = ready,
            modifier = Modifier.fillMaxWidth(),
        ) {
            withVideo(Busy.FACEBOOK) { file ->
                val uri = shareUri(context, file)
                val route = facebookRoute(
                    appId = BuildConfig.FACEBOOK_APP_ID,
                    storyHandled = storyHandled(context),
                    facebookInstalled = facebookInstalled(context),
                )
                val opened = when (route) {
                    FacebookRoute.STORY -> {
                        context.grantUriPermission(FACEBOOK_PACKAGE, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        runCatching { storyLauncher.launch(facebookStoryIntent(uri, BuildConfig.FACEBOOK_APP_ID)) }.isSuccess ||
                            open(context, facebookAppIntent(uri))
                    }
                    FacebookRoute.FACEBOOK_APP -> open(context, facebookAppIntent(uri))
                    FacebookRoute.NOT_INSTALLED -> false
                }
                if (!opened) message = noFacebookText
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ShareButton(
                label = stringResource(R.string.vinyl_share_video),
                icon = Icons.Rounded.IosShare,
                container = Color.White.copy(alpha = 0.12f),
                content = Color.White,
                working = busy == Busy.SHARE,
                enabled = ready,
                modifier = Modifier.weight(1f),
            ) {
                withVideo(Busy.SHARE) { file ->
                    val send = shareVideoIntent(context, file)
                    if (send == null || !open(context, Intent.createChooser(send, chooserTitle))) message = failedText
                }
            }
            ShareButton(
                label = stringResource(R.string.vinyl_share_save),
                icon = Icons.Rounded.Download,
                container = Color.White.copy(alpha = 0.12f),
                content = Color.White,
                working = busy == Busy.SAVE,
                enabled = ready,
                modifier = Modifier.weight(1f),
            ) {
                withVideo(Busy.SAVE) { file ->
                    message = if (saveVideoToGallery(context, file, song.title, prefix = "spindle-vinyl")) savedText else failedText
                }
            }
        }
        song.link?.let { link ->
            TextButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
                open(context, Intent.createChooser(send, song.title))
            }) {
                Icon(Icons.Rounded.Link, contentDescription = null, tint = Color.White.copy(alpha = 0.8f))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.vinyl_share_link), color = Color.White.copy(alpha = 0.8f))
            }
        } ?: Spacer(Modifier.height(16.dp))
    }
}

private sealed interface CoverState {
    data object Loading : CoverState
    class Ready(val bitmap: android.graphics.Bitmap?) : CoverState
}

/** The record colours, one tap each; the chosen one is ringed. */
@Composable
private fun ColourChoices(selected: Int, enabled: Boolean, onPick: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        vinylColourChoices.forEachIndexed { index, colour ->
            val chosen = colour == selected
            val label = stringResource(R.string.vinyl_share_colour, index + 1, vinylColourChoices.size)
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .border(2.dp, if (chosen) Color.White else Color.Transparent, CircleShape)
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(Color(colour).copy(alpha = if (enabled) 1f else 0.5f))
                    .selectable(selected = chosen, enabled = enabled, role = Role.RadioButton) { onPick(colour) }
                    .semantics { contentDescription = label },
            )
        }
    }
}

/** The clip, playing on the screen: the same frames the video is made of. */
@Composable
private fun VinylPreview(painter: VinylFramePainter) {
    val ms by produceState(0L, painter) {
        val start = withFrameMillis { it }
        while (true) value = withFrameMillis { it } - start
    }
    Canvas(Modifier.fillMaxSize()) {
        val at = ms
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.scale(size.width / VINYL_W, size.height / VINYL_H)
            painter.draw(native, at)
            native.restore()
        }
    }
}

@Composable
private fun ShareButton(
    label: String,
    icon: ImageVector,
    container: Color,
    content: Color,
    working: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(54.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = container.copy(alpha = container.alpha * 0.5f),
            disabledContentColor = content.copy(alpha = 0.5f),
        ),
    ) {
        if (working) {
            CircularProgressIndicator(color = content, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        } else {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun open(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}

/** Whether something on the phone takes Facebook's story intent for a video. */
private fun storyHandled(context: Context): Boolean {
    val probe = Intent(FACEBOOK_STORY_ACTION).setDataAndType(Uri.parse("content://probe/vinyl.mp4"), VIDEO_MIME)
    return context.packageManager.resolveActivity(probe, 0) != null
}

private fun facebookInstalled(context: Context): Boolean =
    runCatching { context.packageManager.getPackageInfo(FACEBOOK_PACKAGE, 0) }.isSuccess

/**
 * A YouTube Music link for a track id, or null for a song with none: a phone
 * file, or one from a network folder, whose id is its address there.
 */
internal fun songLink(videoId: String): String? =
    videoId.takeIf { YOUTUBE_VIDEO_ID.matches(it) }?.let { "https://music.youtube.com/watch?v=$it" }

private val YOUTUBE_VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

/**
 * The public YouTube Music address of a playlist or album page, or null for one
 * that lives only on this phone (device playlists, folders) or only in the
 * listener's account (Liked Music, auto-playlists), which no one else could open.
 */
internal fun playlistLink(browseId: String): String? = when {
    browseId.startsWith("VLLM") || browseId.startsWith("VLRDTMAK") -> null
    browseId.startsWith("VL") -> "https://music.youtube.com/playlist?list=${browseId.removePrefix("VL")}"
    browseId.startsWith("MPRE") -> "https://music.youtube.com/browse/$browseId"
    browseId.startsWith("PL") || browseId.startsWith("OLAK") -> "https://music.youtube.com/playlist?list=$browseId"
    else -> null
}
