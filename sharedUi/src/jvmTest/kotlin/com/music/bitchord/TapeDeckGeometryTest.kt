package com.music.bitchord

import com.music.bitchord.data.settings.VinylAppearance
import com.music.bitchord.data.settings.VinylMedium
import com.music.bitchord.ui.player.CassetteFace
import com.music.bitchord.ui.player.CdDeck
import com.music.bitchord.ui.player.OpenReelDeck
import com.music.bitchord.ui.player.openReelAngle
import com.music.bitchord.ui.player.openReelFrame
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
        assertEquals(VinylMedium.CD, VinylMedium.fromSaved("CD", legacyCassette = true))
        assertEquals(VinylMedium.OPEN_REEL, VinylMedium.fromSaved("OPEN_REEL", legacyCassette = false))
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
        assertTrue(VinylAppearance(medium = VinylMedium.CD).onTape)
        assertTrue(VinylAppearance(medium = VinylMedium.OPEN_REEL).onTape)
        assertFalse(VinylAppearance(medium = VinylMedium.CD).cassette)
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

    @Test
    fun cdDiscWellDisplayAndScrewsAllFitWithoutTouching() {
        val d = CdDeck
        // The disc sits inside its well, and the well inside the tray with room for the screws.
        assertTrue(d.DISC_R < d.WELL_R)
        assertTrue(d.DISC_Y - d.WELL_R > 0.03f && d.DISC_X - d.WELL_R > 0.03f && d.DISC_X + d.WELL_R < 0.97f)
        // The display is below the well, inside the tray, and the light and segments inside the display.
        assertTrue(d.DISPLAY_TOP > d.DISC_Y + d.WELL_R + 0.02f)
        assertTrue(d.DISPLAY_BOTTOM < d.HEIGHT - 0.03f)
        assertTrue(d.LIGHT_X - d.LIGHT_R > d.DISPLAY_LEFT && d.LIGHT_X + d.LIGHT_R < d.SEGMENTS_LEFT)
        assertTrue(d.LIGHT_Y - d.LIGHT_R > d.DISPLAY_TOP && d.LIGHT_Y + d.LIGHT_R < d.DISPLAY_BOTTOM)
        assertTrue(d.SEGMENTS_RIGHT < d.DISPLAY_RIGHT)
        // The disc's rings run outward in order, as on a real one.
        assertTrue(d.HOLE < d.SPINDLE && d.SPINDLE < d.STACK_RING && d.STACK_RING < d.CLEAR && d.CLEAR < d.PRINT_EDGE && d.PRINT_EDGE < 1f)
        // No screw touches the well or the display.
        for (i in d.SCREWS.indices step 2) {
            val x = d.SCREWS[i]
            val y = d.SCREWS[i + 1]
            assertTrue(hypot(x - d.DISC_X, y - d.DISC_Y) > d.WELL_R + d.SCREW_R, "screw $i touches the well")
            assertTrue(y + d.SCREW_R < d.DISPLAY_TOP || y - d.SCREW_R > d.DISPLAY_BOTTOM || x + d.SCREW_R < d.DISPLAY_LEFT || x - d.SCREW_R > d.DISPLAY_RIGHT)
            assertTrue(x - d.SCREW_R > 0f && x + d.SCREW_R < 1f && y - d.SCREW_R > 0f && y + d.SCREW_R < d.HEIGHT)
        }
    }

    @Test
    fun cdSegmentsFillWithTheSongAndTheDiscTurnsWithPlayAndScrub() {
        assertEquals(0, CdDeck.segmentsLit(0f))
        assertEquals(CdDeck.SEGMENTS, CdDeck.segmentsLit(1f))
        assertEquals(CdDeck.SEGMENTS / 2, CdDeck.segmentsLit(0.5f))
        assertEquals(0, CdDeck.segmentsLit(-0.2f))
        assertEquals(CdDeck.SEGMENTS, CdDeck.segmentsLit(1.4f))
        var last = 0
        for (k in 0..100) {
            val lit = CdDeck.segmentsLit(k / 100f)
            assertTrue(lit >= last)
            last = lit
        }
        assertEquals(0f, CdDeck.discAngle(0f, 0f))
        assertEquals(CdDeck.SPIN_DEG_PER_SEC, CdDeck.discAngle(1f, 0f), 0.01f)
        // A scrub a quarter of the way through turns the disc half a turn.
        assertEquals(180f, CdDeck.discAngle(0f, 0.25f), 0.01f)
        assertTrue(CdDeck.discAngle(100f, 0.7f) in 0f..360f)
    }

    @Test
    fun cdDeckSitsCentredLikeTheTapeDecks() {
        val f = tapeFrame(400f, 800f, 1f, CdDeck.ASPECT, 0, 420f, landscape = false, wholeDisc = false, fullScreen = false)
        assertTrue(f.left > 0f && f.left + f.width < 400f)
        assertEquals(400f - f.left - f.width, f.left, 0.5f)
        assertTrue(f.top + f.width * CdDeck.HEIGHT <= 420f + 0.5f)
    }

    @Test
    fun openReelRollersHeadAndLightSitBetweenTheReelsWithoutTouchingThem() {
        val d = OpenReelDeck
        val reach = d.REEL_R + d.ROLLER_R
        for (i in d.ROLLERS.indices step 2) {
            val x = d.ROLLERS[i]
            val y = d.ROLLERS[i + 1]
            assertTrue(hypot(x - d.UPPER_X, y - d.UPPER_Y) > reach, "roller $i touches the upper reel")
            assertTrue(hypot(x - d.LOWER_X, y - d.LOWER_Y) > reach, "roller $i touches the lower reel")
            assertTrue(x - d.ROLLER_R > 0f, "roller $i runs off the left edge")
        }
        // Rollers climb from the lower reel towards the upper one.
        assertTrue(d.ROLLERS[1] > d.ROLLERS[3] && d.ROLLERS[3] > d.ROLLERS[5])
        val head = d.head()
        val light = d.light()
        for (p in listOf(head, light)) {
            assertTrue(hypot(p[0] - d.UPPER_X, p[1] - d.UPPER_Y) > d.REEL_R + d.HEAD_W / 2f)
            assertTrue(hypot(p[0] - d.LOWER_X, p[1] - d.LOWER_Y) > d.REEL_R + d.HEAD_W / 2f)
        }
        assertTrue(head[1] < d.ROLLERS[3] && head[1] > d.ROLLERS[5], "head between the middle and top rollers")
        assertTrue(light[0] < head[0], "light on the tape's left")
        assertTrue(hypot(light[0] - head[0], light[1] - head[1]) > d.HEAD_H / 2f, "light clear of the head")
        // The lower reel reaches the foot of the deck; the reels run off the side edges, as designed.
        assertEquals(d.HEIGHT, d.LOWER_Y + d.REEL_R, 0.01f)
        assertTrue(d.UPPER_X + d.REEL_R > 1f && d.LOWER_X - d.REEL_R < 0f)
    }

    @Test
    fun openReelTapeLeavesEachPackAtATangentAndFollowsThePacks() {
        val d = OpenReelDeck
        for (progress in listOf(0f, 0.3f, 0.7f, 1f)) {
            val lower = d.lowerPack(progress) * d.REEL_R
            val upper = d.upperPack(progress) * d.REEL_R
            val path = d.tapePath(d.lowerPack(progress), d.upperPack(progress))
            assertEquals(lower, hypot(path[0] - d.LOWER_X, path[1] - d.LOWER_Y), 0.001f)
            val n = path.size
            assertEquals(upper, hypot(path[n - 2] - d.UPPER_X, path[n - 1] - d.UPPER_Y), 0.001f)
            // Off the left of the lower pack, onto the top of the upper one.
            assertTrue(path[0] < d.LOWER_X && path[n - 1] < d.UPPER_Y)
        }
        // Tape goes from the lower reel to the upper one as the song plays.
        assertTrue(d.lowerPack(0f) > d.lowerPack(1f) && d.upperPack(1f) > d.upperPack(0f))
        assertEquals(d.FULL_PACK, d.lowerPack(0f), 0.001f)
        assertEquals(d.EMPTY_PACK, d.upperPack(0f), 0.001f)
        // At the start the empty upper reel turns faster for the same tape.
        assertTrue(openReelAngle(1f, 0f, upper = true) > openReelAngle(1f, 0f, upper = false))
    }

    @Test
    fun openReelFrameFillsTheWidthUprightAndKeepsRoomForTitleAndButtons() {
        // Phone, upright: full width, deck starts at the top, room left at the foot.
        val phone = openReelFrame(411f, 915f, sideways = false, footer = 96f, sideStrip = 72f)
        assertEquals(411f, phone.unit, 0.01f)
        assertEquals(0f, phone.left, 0.01f)
        assertTrue(phone.unit * OpenReelDeck.HEIGHT <= 915f - 96f)
        // Tablet, upright: limited by height, centred.
        val tablet = openReelFrame(800f, 1280f, sideways = false, footer = 96f, sideStrip = 72f)
        assertEquals((1280f - 96f) / OpenReelDeck.HEIGHT, tablet.unit, 0.01f)
        assertEquals((800f - tablet.unit) / 2f, tablet.left, 0.01f)
        // Sideways (a phone on its side, a computer window): beside the button strip, centred top to bottom.
        for ((w, h) in listOf(915f to 411f, 1280f to 840f)) {
            val f = openReelFrame(w, h, sideways = true, footer = 96f, sideStrip = 72f)
            assertTrue(f.left >= -0.01f && f.left + f.unit * OpenReelDeck.HEIGHT <= w - 72f + 0.01f)
            assertTrue(f.top >= -0.01f && f.top + f.unit <= h + 0.01f)
        }
        // Turned sideways the upper reel lands low on the right and the lower one high on the left.
        val up = OpenReelDeck.sideways(OpenReelDeck.UPPER_X, OpenReelDeck.UPPER_Y)
        val low = OpenReelDeck.sideways(OpenReelDeck.LOWER_X, OpenReelDeck.LOWER_Y)
        assertTrue(up[0] > low[0] && up[1] > low[1])
    }
}
