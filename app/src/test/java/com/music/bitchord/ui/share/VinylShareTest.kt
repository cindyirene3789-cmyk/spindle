package com.music.bitchord.ui.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VinylShareTest {

    @Test
    fun clipLoopsOnWholeTurnsSoTheStoryHasNoJump() {
        assertEquals(0f, vinylAngleAt(0L), 0f)
        assertEquals(vinylAngleAt(0L), vinylAngleAt(VINYL_CLIP_MS), 0f)
        assertEquals(0L, VINYL_CLIP_MS % VINYL_TURN_MS)
    }

    @Test
    fun clipFitsFacebooksTwentySecondStoryLimit() {
        assertTrue(VINYL_CLIP_MS <= 20_000L)
    }

    @Test
    fun recordTurnsForwardAndStaysUnderAFullTurn() {
        assertEquals(180f, vinylAngleAt(VINYL_TURN_MS / 2), 0.01f)
        for (ms in 0L..VINYL_CLIP_MS step 33L) {
            val angle = vinylAngleAt(ms)
            assertTrue(angle >= 0f && angle < 360f)
        }
    }

    @Test
    fun storyNeedsBothAnAppIdAndFacebooksStoryScreen() {
        assertEquals(FacebookRoute.STORY, facebookRoute("1234567890", storyHandled = true, facebookInstalled = true))
        assertEquals(FacebookRoute.FACEBOOK_APP, facebookRoute("", storyHandled = true, facebookInstalled = true))
        assertEquals(FacebookRoute.FACEBOOK_APP, facebookRoute("1234567890", storyHandled = false, facebookInstalled = true))
    }

    @Test
    fun withoutFacebookTheButtonSaysSo() {
        assertEquals(FacebookRoute.NOT_INSTALLED, facebookRoute("", storyHandled = false, facebookInstalled = false))
        assertEquals(FacebookRoute.NOT_INSTALLED, facebookRoute("1234567890", storyHandled = false, facebookInstalled = false))
    }
}
