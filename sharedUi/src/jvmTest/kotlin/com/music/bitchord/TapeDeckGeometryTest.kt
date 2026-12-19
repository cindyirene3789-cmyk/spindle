package com.music.bitchord

import com.music.bitchord.data.settings.VinylAppearance
import com.music.bitchord.data.settings.VinylMedium
import com.music.bitchord.ui.player.CassetteFace
import com.music.bitchord.ui.player.ReelDeck
import com.music.bitchord.ui.player.packRadius
import com.music.bitchord.ui.player.tangentPoint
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
    fun tapePathStaysOnTheDeck() {
        for (p in listOf(0f, 0.5f, 1f)) {
            val points = ReelDeck.tapePath(ReelDeck.leftPack(p), ReelDeck.rightPack(p))
            assertEquals(16, points.size)
            for (i in points.indices step 2) {
                assertTrue(points[i] in 0f..1f, "x inside the deck at $p: ${points[i]}")
                assertTrue(points[i + 1] in 0f..ReelDeck.HEIGHT, "y inside the deck at $p: ${points[i + 1]}")
            }
            // Off the left reel on its left side, onto the right reel on its right side.
            assertTrue(points[0] < ReelDeck.LEFT_X)
            assertTrue(points[14] > ReelDeck.RIGHT_X)
        }
    }
}
