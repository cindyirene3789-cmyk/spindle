package com.music.bitchord

import com.music.bitchord.ui.player.Steel
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class SteelTest {
    @Test
    fun tonesRunBrightToDeepWithOneCoolCast() {
        for (i in 1 until Steel.TONES.size) {
            assertTrue(Steel.lightness(Steel.TONES[i]) < Steel.lightness(Steel.TONES[i - 1]), "tone $i is not darker than ${i - 1}")
        }
        for (t in Steel.TONES) {
            val r = (t shr 16) and 0xFF
            val b = t and 0xFF
            assertTrue(b - r in 2..5, "tone ${Integer.toHexString(t)} loses the cool cast")
            assertTrue(Steel.isMetalGrey(t))
        }
    }

    /** Every skin's metal comes from [Steel], on screen and in both share painters, so no skin drifts from the others. */
    @Test
    fun noSkinDrawsMetalInItsOwnGrey() {
        val root = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").exists() }
        val player = "sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/player"
        val files = listOf(
            "$player/ReelToReel.kt", "$player/OpenReel.kt", "$player/CdPlayer.kt", "$player/CassetteTape.kt",
            "app/src/main/java/com/music/bitchord/ui/share/TapeDeckPainter.kt",
            "desktop/src/main/kotlin/com/cindy/spindle/desktop/share/TapeDeckSkia.kt",
        )
        val hex = Regex("0xFF([0-9A-Fa-f]{6})")
        val stray = mutableListOf<String>()
        for (path in files) {
            hex.findAll(File(root, path).readText()).forEach {
                if (Steel.isMetalGrey(0xFF000000.toInt() or it.groupValues[1].toInt(16))) stray += "$path: ${it.value}"
            }
        }
        // The turntable's file also draws the record, so only its arm is held to the steel.
        val arm = File(root, "$player/VinylRecord.kt").readText().substringAfter("internal fun VinylTonearm(")
        hex.findAll(arm).forEach {
            if (Steel.isMetalGrey(0xFF000000.toInt() or it.groupValues[1].toInt(16))) stray += "VinylRecord.kt arm: ${it.value}"
        }
        assertTrue(stray.isEmpty(), "metal greys outside Steel: $stray")
    }
}
