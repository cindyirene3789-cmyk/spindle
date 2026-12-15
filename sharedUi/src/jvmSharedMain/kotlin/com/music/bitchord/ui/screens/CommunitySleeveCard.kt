package com.music.bitchord.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.SHELF_CARD_WIDTH
import com.music.bitchord.ui.components.SearchPlayingBars
import com.music.bitchord.ui.components.contextClick
import com.music.bitchord.ui.components.longPressMenuClickable
import com.music.bitchord.ui.components.thumbnailBorder
import com.music.bitchord.ui.graphics.rememberBrowseArtworkRequest

/**
 * The titles and straplines YouTube Music gives its community playlist shelf,
 * lowercased, in the languages [localizeShelfTitle] knows. One list, read by
 * both, so the sleeve cards and the translated heading always agree.
 */
internal val COMMUNITY_SHELF_TITLES = setOf(
    "trending community playlists",
    "danh sách phát cộng đồng thịnh hành",
    "danh sách phát thịnh hành trong cộng đồng người dùng",
    "急上昇のコミュニティ再生リスト",
)
internal val COMMUNITY_SHELF_SUBTITLES = setOf("from the community", "từ cộng đồng", "コミュニティより")

/** Whether this is YouTube Music's community playlist shelf, which Spindle draws as record sleeves. */
internal fun HomeShelf.isCommunityShelf(): Boolean =
    title.trim().lowercase() in COMMUNITY_SHELF_TITLES ||
        subtitle.trim().lowercase() in COMMUNITY_SHELF_SUBTITLES

/**
 * Whether every card on this shelf is a playlist (YouTube's "VL" browse ids), such as
 * the seasonal and curated playlist shelves, whose titles and straplines change
 * with the season. These are drawn as record sleeves too.
 */
internal fun HomeShelf.isPlaylistShelf(): Boolean =
    items.size >= 2 && items.all { it.videoId == null && it.browseId?.startsWith("VL") == true }

/** Whether Spindle draws this shelf's cards as record sleeves. */
internal fun HomeShelf.drawsSleeves(): Boolean = isCommunityShelf() || isPlaylistShelf()

/** Coloured vinyl, from the same Ember set as the mood cards. */
private val VINYL_COLOURS = listOf(
    Color(0xFFE2472E), Color(0xFFE89A2C), Color(0xFF2F6E63), Color(0xFFD9566B),
    Color(0xFF5B4A8A), Color(0xFFC9733A), Color(0xFF3E7A6E), Color(0xFF9E2B3A),
)
/**
 * The vinyl colour for [key] (a playlist's or song's title), as ARGB: the same
 * key always gets the same colour, here and in the shared vinyl clip.
 */
fun vinylColourArgb(key: String): Int =
    VINYL_COLOURS[Math.floorMod(key.hashCode(), VINYL_COLOURS.size)].toArgb()

/** Every vinyl colour, as ARGB, in order: the choices the vinyl clip offers. */
val vinylColourChoices: List<Int> = VINYL_COLOURS.map { it.toArgb() }

private val GROOVE = Color.Black.copy(alpha = 0.16f)
private val SHEEN = Color.White.copy(alpha = 0.45f)
private val LABEL = Color(0xFF1A1A1A)

/**
 * A community playlist as a coloured record half out of its sleeve: the cover
 * as a square sleeve on the left, the vinyl showing at the right in a colour
 * picked from the playlist's name, so the same playlist keeps its colour. A
 * sheen on the disc turns while the playlist is the one playing. Same width,
 * title and credit as a [ShelfCard], so the shelf keeps the feed's rhythm.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CommunitySleeveCard(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
) {
    val vinyl = Color(vinylColourArgb(item.title))
    val spinning = isCurrent && isPlaying
    Column(
        modifier = Modifier
            .width(SHELF_CARD_WIDTH)
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val turn = if (spinning) {
                val transition = rememberInfiniteTransition(label = "sleeve-disc")
                val angle by transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(tween(4_000, easing = LinearEasing), RepeatMode.Restart),
                    label = "sleeve-disc-angle",
                )
                angle
            } else {
                0f
            }
            Canvas(Modifier.fillMaxSize()) {
                val sleeve = size.height * SLEEVE_SHARE
                val r = sleeve * 0.48f
                val center = Offset(size.width - r, size.height / 2f)
                drawCircle(vinyl, radius = r, center = center)
                val groove = Stroke(width = 0.8.dp.toPx())
                for (share in floatArrayOf(0.50f, 0.64f, 0.78f, 0.92f)) {
                    drawCircle(GROOVE, radius = r * share, center = center, style = groove)
                }
                drawCircle(LABEL, radius = r * 0.30f, center = center)
                // A light catch across the grooves, on the side that shows, so
                // a turning disc can be seen to turn.
                rotate(turn, center) {
                    drawArc(
                        SHEEN,
                        startAngle = -18f,
                        sweepAngle = 36f,
                        useCenter = false,
                        topLeft = Offset(center.x - r * 0.71f, center.y - r * 0.71f),
                        size = androidx.compose.ui.geometry.Size(r * 1.42f, r * 1.42f),
                        style = Stroke(width = 1.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight(SLEEVE_SHARE)
                    .aspectRatio(1f)
                    .align(Alignment.CenterStart)
                    .clip(SLEEVE_SHAPE)
                    .thumbnailBorder(SLEEVE_SHAPE)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                AsyncImage(
                    model = rememberBrowseArtworkRequest(item.thumbnailUrl.artworkAt(CARD_ART_PX), CARD_ART_PX),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (spinning) SearchPlayingBars(Modifier.align(Alignment.Center))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = localizeCardSubtitle(item.subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** How much of the card's height the sleeve takes; the disc shows in the rest. */
private const val SLEEVE_SHARE = 0.76f
private val SLEEVE_SHAPE = RoundedCornerShape(4.dp)
