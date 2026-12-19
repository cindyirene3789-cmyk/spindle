package com.music.bitchord

import com.music.bitchord.data.settings.VinylAppearance
import com.music.bitchord.data.settings.VinylMedium
import com.music.bitchord.ui.player.CassetteFace
import com.music.bitchord.ui.player.ReelDeck
import com.music.bitchord.ui.player.packRadius
import com.music.bitchord.ui.player.tangentPoint
import com.music.bitchord.ui.player.tapeFrame
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The Record / Cassette / Reel-to-Reel choice and the drawing maths both tape looks share. */
class TapeDeckGeometryTest {

    @Test
    fun savedChoiceReadsByNameAndFallsBackToTheOldCassetteSwitch() {
        assertEquals(VinylMedium.REEL, VinylMedium.fromSaved("REEL", legacyCassette = false))
        assertEquals(VinylMedium.RECORD, VinylMedium.fromSaved("RECORD", legacyCassette = true))
        // Settings saved before Reel-to-Reel existed: only the old yes/no.
        assertEquals(VinylMedium.CASSETTE, VinylMedium.fromSaved(null, legacyCassette = true))
        assertEquals(VinylMedium.RECORD, VinylMedium.fromSaved(null, legacyCassette = false))
        assertEquals(VinylMedium.CASSETTE, VinylMedium.fromSaved("SOMETHING_NEWER", legacyCassette = true))
    }

    @Test
    fun onlyTheRecordHasATonearm() {
        assertFalse(VinylAppearance(medium = VinylMedium.RECORD).onTape)
        assertTrue(VinylAppearance(medium = VinylMedium.CASSETTE).onTape)
        assertTrue(VinylAppearance(medium = VinylMedium.REEL).onTape)
        assertTrue(VinylAppearance(medium = VinylMedium.CASSETTE).cassette)
        assertFalse(VinylAppearance(medium = VinylMedium.REEL).cassette)
    }

    @Test
    fun tapeMovesFromLeftToRightAndAllOfItIsKept() {
        for (deck in listOf(
            Triple(CassetteFace::leftPack, CassetteFace::rightPack, CassetteFace.HUB to CassetteFace.FULL_PACK),
            Triple(ReelDeck::leftPack, ReelDeck::rightPack, ReelDeck.EMPTY_PACK to ReelDeck.FULL_PACK),
        )) {
            val (left, right, sizes) = deck
            val (empty, full) = sizes
            assertEquals(full, left(0f), 1e-5f)
            assertEquals(empty, right(0f), 1e-5f)
            assertEquals(empty, left(1f), 1e-5f)
            assertEquals(full, right(1f), 1e-5f)
            // Wound tape: the two packs' areas always add up to the same.
            val total = full * full + empty * empty
            for (p in listOf(0.1f, 0.5f, 0.9f)) {
                assertEquals(total, left(p) * left(p) + right(p) * right(p), 1e-4f)
            }
        }
        assertEquals(0.5f, packRadius(0.5f, 1f, -3f), 1e-6f)
        assertEquals(1f, packRadius(0.5f, 1f, 9f), 1e-6f)
    }

    @Test
    fun tapeLeavesEachPackAlongATangent() {
        val (x, y) = tangentPoint(0f, 5f, 0f, 0f, 3f, towardLeft = true).let { it[0] to it[1] }
        assertEquals(3f, hypot(x, y), 1e-4f)
        assertTrue(x < 0f, "the left-hand tangent")
        // At a tangent the radius is square to the line to the point.
        assertTrue(abs(x * (0f - x) + y * (5f - y)) < 1e-3f)
        val right = tangentPoint(0f, 5f, 0f, 0f, 3f, towardLeft = false)
        assertTrue(right[0] > 0f, "the right-hand tangent")
        // A point inside the circle gets the bottom of it rather than nonsense.
        val inside = tangentPoint(0f, 1f, 0f, 0f, 3f, towardLeft = true)
        assertEquals(0f, inside[0], 1e-6f)
        assertEquals(3f, inside[1], 1e-6f)
    }

    @Test
    fun tapePathStaysOnTheDeckAndTouchesBothPacks() {
        for (p in listOf(0f, 0.5f, 1f)) {
            val left = ReelDeck.leftPack(p)
            val right = ReelDeck.rightPack(p)
            val points = ReelDeck.tapePath(left, right)
            assertEquals(16, points.size)
            for (i in points.indices step 2) {
                assertTrue(points[i] in 0f..1f, "x inside the deck at $p: ${points[i]}")
                assertTrue(points[i + 1] in 0f..ReelDeck.HEIGHT, "y inside the deck at $p: ${points[i + 1]}")
            }
            // It starts on the lower pack's left side and ends on top of the upper pack.
            val start = hypot(points[0] - ReelDeck.LEFT_X, points[1] - ReelDeck.LEFT_Y)
            assertEquals(left * ReelDeck.REEL_R, start, 1e-4f, "start on the lower pack at $p")
            assertTrue(points[0] < ReelDeck.LEFT_X, "left side of the lower pack at $p")
            val end = hypot(points[14] - ReelDeck.RIGHT_X, points[15] - ReelDeck.RIGHT_Y)
            assertEquals(right * ReelDeck.REEL_R, end, 1e-4f, "end on the upper pack at $p")
            assertTrue(points[15] < ReelDeck.RIGHT_Y, "top of the upper pack at $p")
            // In between it runs round the rollers, clear of both reels.
            for (i in 2 until 14 step 2) {
                for ((cx, cy) in listOf(ReelDeck.LEFT_X to ReelDeck.LEFT_Y, ReelDeck.RIGHT_X to ReelDeck.RIGHT_Y)) {
                    assertTrue(hypot(points[i] - cx, points[i + 1] - cy) > ReelDeck.REEL_R, "point ${i / 2} on a reel at $p")
                }
            }
        }
    }

    @Test
    fun reelsRollersAndHeadAllFitOnTheDeckWithoutTouching() {
        val r = ReelDeck.REEL_R
        for ((cx, cy) in listOf(ReelDeck.LEFT_X to ReelDeck.LEFT_Y, ReelDeck.RIGHT_X to ReelDeck.RIGHT_Y)) {
            assertTrue(cx - r >= 0f && cx + r <= 1f && cy - r >= 0f && cy + r <= ReelDeck.HEIGHT, "reel off the deck")
        }
        assertTrue(hypot(ReelDeck.LEFT_X - ReelDeck.RIGHT_X, ReelDeck.LEFT_Y - ReelDeck.RIGHT_Y) > 2f * r, "reels overlap")
        val parts = ReelDeck.ROLLERS.toList().chunked(2).map { it[0] to it[1] } +
            listOf(ReelDeck.HEAD_X to ReelDeck.HEAD_Y, ReelDeck.LIGHT_X to ReelDeck.LIGHT_Y)
        for ((x, y) in parts) {
            for ((cx, cy) in listOf(ReelDeck.LEFT_X to ReelDeck.LEFT_Y, ReelDeck.RIGHT_X to ReelDeck.RIGHT_Y)) {
                assertTrue(hypot(x - cx, y - cy) > r + ReelDeck.HEAD_H / 2f, "part at $x,$y sits on a reel")
            }
        }
    }

    @Test
    fun deckSitsCentredWithEvenMarginsAndNeverTouchesAnEdge() {
        // Mac player's left pane (640 x 840 dp) and a phone held sideways (400 x 411 dp).
        for ((w, h) in listOf(640f to 840f, 400f to 411f)) {
            for (aspect in listOf(CassetteFace.ASPECT, ReelDeck.ASPECT)) {
                val f = tapeFrame(w, h, 2f, aspect, 0, null, landscape = true, wholeDisc = false, fullScreen = false)
                val right = w - (f.left + f.width)
                assertTrue(f.left >= 24f, "left margin ${f.left} at $w x $h")
                assertEquals(f.left, right, 0.01f, "margins differ at $w x $h")
                val bottom = h - (f.top + f.width / aspect)
                assertEquals(f.top, bottom, 0.01f, "not centred top to bottom at $w x $h")
            }
        }
    }

    @Test
    fun portraitDeckFillsTheSpaceAboveTheTitleWithNoDeadBand() {
        // Phone 432 x 960 dp, status bar 24 dp at density 2.5, title starting at 640 dp.
        val density = 2.5f
        val f = tapeFrame(432f, 960f, density, CassetteFace.ASPECT, (24 * density).toInt(), 640f * density,
            landscape = false, wholeDisc = false, fullScreen = false)
        val stageTop = 24f + 44f
        val gapAbove = f.top - stageTop
        val gapBelow = 640f - (f.top + f.width / CassetteFace.ASPECT)
        assertEquals(gapAbove, gapBelow, 0.01f)
        assertEquals(432f - 2f * f.left, f.width, 0.01f)
        assertTrue(f.left >= 24f)
    }
}
