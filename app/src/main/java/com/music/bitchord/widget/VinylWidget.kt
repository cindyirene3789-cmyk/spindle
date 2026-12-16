package com.music.bitchord.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.widget.RemoteViews
import com.music.bitchord.MainActivity
import com.music.bitchord.R
import com.music.bitchord.playback.PlayerDeepLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The 2×2 vinyl widget: a black record with the song's cover as its label,
 * the track under it, and play / pause. It does not spin: a home screen
 * widget is a picture the launcher redraws when told to, and it cannot run an
 * animation. Reads the same [MediaWidgetSnapshot] and actions as the others.
 */
open class VinylWidget : AppWidgetProvider() {
    /** The cassette widget draws a tape instead; everything else is shared. */
    internal open val cassette: Boolean get() = false

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        val app = context.applicationContext
        val tape = cassette
        scope.launch {
            try {
                render(app, ids, tape)
            } finally {
                runCatching { pending.finish() }
            }
        }
    }

    companion object {
        /** Redraws every placed vinyl and cassette widget. Called from [MediaWidget.refresh]. */
        internal fun refresh(context: Context) {
            val app = context.applicationContext
            scope.launch {
                val manager = runCatching { AppWidgetManager.getInstance(app) }.getOrNull() ?: return@launch
                for ((provider, tape) in listOf(VinylWidget::class.java to false, CassetteWidget::class.java to true)) {
                    val ids = runCatching { manager.getAppWidgetIds(ComponentName(app, provider)) }.getOrNull()
                    if (ids == null || ids.isEmpty()) continue
                    render(app, ids, tape)
                }
            }
        }

        private suspend fun render(context: Context, ids: IntArray, tape: Boolean) {
            val manager = runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return
            val snapshot = MediaWidgetSnapshot.load(context)
            if (tape) {
                // Controls first, so a tap is answered before the cover arrives.
                for (id in ids) push(manager, id, views(context, snapshot, cassette(lastCover)))
                val cover = withTimeoutOrNull(RENDER_TIMEOUT_MS) {
                    MediaWidgetArt.loadArtwork(context, snapshot.artworkUrl, RECORD_PX)
                }
                lastCover = cover
                val picture = cassette(cover)
                for (id in ids) push(manager, id, views(context, snapshot, picture))
                return
            }
            val key = snapshot.artworkUrl
            val labelPx = (RECORD_PX * LABEL_SHARE).toInt()
            val cachedLabel = key?.let { MediaWidgetArt.peekCircle(it, labelPx) }
            if (cachedLabel == null) {
                for (id in ids) push(manager, id, views(context, snapshot, record(lastLabel)))
            }
            val label = cachedLabel ?: withTimeoutOrNull(RENDER_TIMEOUT_MS) {
                key?.let { MediaWidgetArt.circle(context, snapshot.artworkUrl, labelPx, it) }
            }
            lastLabel = label
            val picture = record(label)
            for (id in ids) push(manager, id, views(context, snapshot, picture))
        }

        /** A cassette with [cover] as its label, drawn square so it sits like the record does. */
        internal fun cassette(cover: Bitmap?): Bitmap {
            val size = RECORD_PX
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val w = size * 0.96f
            val h = w / (100f / 63.8f)
            val l = (size - w) / 2f
            val t = (size - h) / 2f
            val r = w * 0.04f
            paint.color = 0xFF151517.toInt()
            canvas.drawRoundRect(l, t + 4f, l + w, t + h + 4f, r, r, paint)
            paint.color = 0xFF2A2A2E.toInt()
            canvas.drawRoundRect(l, t, l + w, t + h, r, r, paint)
            val label = RectF(l + w * 0.07f, t + h * 0.08f, l + w * 0.93f, t + h * 0.64f)
            if (cover != null) {
                val side = minOf(cover.width, cover.height)
                val srcH = (side * label.height() / label.width()).toInt().coerceAtLeast(1)
                val src = android.graphics.Rect(
                    (cover.width - side) / 2, (cover.height - srcH) / 2,
                    (cover.width + side) / 2, (cover.height + srcH) / 2,
                )
                canvas.drawBitmap(cover, src, label, paint)
            } else {
                paint.color = 0xFF8E2DE2.toInt()
                canvas.drawRect(label, paint)
            }
            paint.color = 0xE6141416.toInt()
            val win = RectF(l + w * 0.24f, t + h * 0.30f, l + w * 0.76f, t + h * 0.54f)
            canvas.drawRoundRect(win, win.height() / 2f, win.height() / 2f, paint)
            val hub = win.height() * 0.2f
            for ((x, tape) in listOf(0.355f to 0.46f, 0.645f to 0.31f)) {
                val cx = l + w * x
                val cy = win.centerY()
                paint.color = 0xFF4A2E1E.toInt()
                canvas.drawCircle(cx, cy, win.height() * tape, paint)
                paint.color = 0xFFF2F2F2.toInt()
                canvas.drawCircle(cx, cy, hub, paint)
                paint.color = 0xFF1C1C1E.toInt()
                canvas.drawCircle(cx, cy, hub * 0.3f, paint)
            }
            val strip = android.graphics.Path().apply {
                moveTo(l + w * 0.20f, t + h)
                lineTo(l + w * 0.25f, t + h * 0.77f)
                lineTo(l + w * 0.75f, t + h * 0.77f)
                lineTo(l + w * 0.80f, t + h)
                close()
            }
            paint.color = 0xFF222226.toInt()
            canvas.drawPath(strip, paint)
            return bitmap
        }

        /** The record, drawn once per cover: grooves, the cover as its label, the spindle hole. */
        internal fun record(label: Bitmap?): Bitmap {
            val size = RECORD_PX
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val c = size / 2f
            val r = size / 2f - 2f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            paint.shader = RadialGradient(c, c, r, 0xFF1E1E1E.toInt(), 0xFF0A0A0A.toInt(), Shader.TileMode.CLAMP)
            canvas.drawCircle(c, c, r, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            paint.color = 0x22FFFFFF
            var groove = r * 0.94f
            while (groove > r * (LABEL_SHARE + 0.06f)) {
                canvas.drawCircle(c, c, groove, paint)
                groove -= r * 0.045f
            }
            // Light catching the grooves, as on the player's record.
            paint.strokeWidth = 5f
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = 0x40FFFFFF
            val arc = RectF(c - r * 0.78f, c - r * 0.78f, c + r * 0.78f, c + r * 0.78f)
            canvas.drawArc(arc, 200f, 34f, false, paint)
            canvas.drawArc(arc, 20f, 34f, false, paint)
            paint.style = Paint.Style.FILL
            val labelR = size * LABEL_SHARE / 2f
            if (label != null) {
                canvas.drawBitmap(label, null, RectF(c - labelR, c - labelR, c + labelR, c + labelR), paint)
            } else {
                paint.color = 0xFF8E2DE2.toInt()
                canvas.drawCircle(c, c, labelR, paint)
            }
            paint.color = 0xFF0B0B0B.toInt()
            canvas.drawCircle(c, c, size * 0.025f, paint)
            return bitmap
        }

        private fun views(context: Context, snapshot: MediaWidgetSnapshot, record: Bitmap): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_vinyl)
            views.setImageViewBitmap(R.id.widget_vinyl_record, record)
            views.setTextViewText(
                R.id.widget_title,
                if (snapshot.hasTrack) snapshot.title else context.getString(R.string.widget_nothing_played),
            )
            views.setImageViewResource(
                R.id.widget_toggle,
                if (snapshot.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            )
            views.setContentDescription(
                R.id.widget_toggle,
                context.getString(if (snapshot.isPlaying) R.string.widget_pause else R.string.widget_play),
            )
            val open = openPlayer(context)
            views.setOnClickPendingIntent(R.id.widget_vinyl_root, open)
            views.setOnClickPendingIntent(
                R.id.widget_toggle,
                if (snapshot.hasTrack) MediaWidgetActions.pendingIntent(context, MediaWidgetActions.ACTION_TOGGLE) else open,
            )
            return views
        }

        private fun openPlayer(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_OPEN_PLAYER,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(PlayerDeepLink.EXTRA_OPEN_PLAYER, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun push(manager: AppWidgetManager, id: Int, views: RemoteViews) {
            runCatching { manager.updateAppWidget(id, views) }
        }

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        @Volatile
        private var lastLabel: Bitmap? = null

        @Volatile
        private var lastCover: Bitmap? = null

        internal fun trimMemory() {
            lastLabel = null
            lastCover = null
        }

        /** Big enough to stay sharp at 2×2 on a dense screen, small enough to parcel. */
        private const val RECORD_PX = 480
        private const val LABEL_SHARE = 0.42f
        private const val RENDER_TIMEOUT_MS = 8_000L
        private const val REQUEST_OPEN_PLAYER = 7
    }
}

/** The 2x2 cassette widget: the vinyl widget's twin, with a tape. Still, like it. */
class CassetteWidget : VinylWidget() {
    override val cassette: Boolean get() = true
}
