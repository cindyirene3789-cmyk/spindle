package com.music.bitchord.ui.player

/**
 * The share-as-vinyl clip's layout and timing, in pixels of the 1080×1920 frame:
 * one set of numbers for the phone's painter and the computer app's, so the
 * two clips match. Each app draws with its own graphics library.
 */
object ShareClip {
    /** A story: 9:16 at 1080p, the size Facebook and Instagram take. */
    const val WIDTH = 1080
    const val HEIGHT = 1920
    const val FRAMES_PER_SECOND = 30

    /** One turn of the record: 33⅓ rpm. */
    const val TURN_MS = 1_800L

    /** Four whole turns, so the story loops without a jump. Under Facebook's 20 s. */
    const val CLIP_MS = TURN_MS * 4

    const val DISC_X = WIDTH / 2f
    const val DISC_Y = 880f
    const val DISC_R = 410f
    const val LABEL_R = 150f
    const val HOLE_R = 13f
    const val CENTRE_R = 62f

    const val CASSETTE_W = DISC_R * 2.2f
    const val CASSETTE_H = CASSETTE_W / CassetteFace.ASPECT
    /** How full the cassette's left pack is; the right holds two thirds as much. */
    const val CASSETTE_LEFT_PACK = 0.45f
    const val REEL_DECK_W = DISC_R * 2f
    /** The CD player, as wide as the reel deck; it is [CdDeck.HEIGHT] times taller than wide. */
    const val CD_DECK_W = DISC_R * 2f
    /** Open Reel's deck width: its reels and tape fill the space between the eyebrow and the title. */
    const val OPEN_REEL_UNIT = 588f
    /** Whole turns a clip for the fuller lower reel and the emptier upper one, so tape runs at one speed and the clip loops. */
    const val OPEN_REEL_LOWER_TURNS = 4
    const val OPEN_REEL_UPPER_TURNS = 6
    /** Whole turns of the disc a clip, so the clip loops without a jump. */
    const val CD_TURNS = 4
    /** How full the deck's left reel is; the right holds two thirds as much. */
    const val REEL_LEFT_PACK = 0.84f

    const val MARGIN = 80f
    const val EYEBROW_BASELINE = 330f
    const val EYEBROW_SIZE = 40f
    const val TITLE_BASELINE = 1470f
    const val TITLE_SIZE = 76f
    const val ARTIST_BASELINE = 1550f
    const val ARTIST_SIZE = 50f
    const val BRAND = "Spindle"
    const val BRAND_SIZE = 42f
    const val LOGO_W = 66f
    const val LOGO_GAP = 20f
    const val FOOT_BASELINE = 1800f

    /** How far round the record is at [ms], in degrees, 0 until just under 360. */
    fun recordAngleAt(ms: Long): Float = (Math.floorMod(ms, TURN_MS) * 360f) / TURN_MS

    /**
     * How far through the clip [ms] is, 0 until just under 1. The tape's left reel
     * turns 4 times a clip and the right 6, so tape runs at one speed between them
     * and the clip still loops without a jump.
     */
    fun tapePhase(ms: Long): Float = Math.floorMod(ms, CLIP_MS).toFloat() / CLIP_MS

    /** Where the CD has turned to at [ms] into the clip, in degrees. */
    fun cdAngleAt(ms: Long): Float = tapePhase(ms) * 360f * CD_TURNS

    /** The record's grooves, as shares of its radius, inside to out. */
    val grooveShares: List<Float> = generateSequence(0.24f) { it + 0.06f }.takeWhile { it < 0.97f }.toList()
}

/**
 * A YouTube Music link for a track id, or null for a song with none: a phone
 * file, or one from a network folder, whose id is its address there.
 */
fun songLink(videoId: String): String? =
    videoId.takeIf { YOUTUBE_VIDEO_ID.matches(it) }?.let { "https://music.youtube.com/watch?v=$it" }

private val YOUTUBE_VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

/**
 * The public YouTube Music address of a playlist or album page, or null for one
 * that lives only on this device (device playlists, folders) or only in the
 * listener's account (Liked Music, auto-playlists), which no one else could open.
 */
fun playlistLink(browseId: String): String? = when {
    browseId.startsWith("VLLM") || browseId.startsWith("VLRDTMAK") -> null
    browseId.startsWith("VL") -> "https://music.youtube.com/playlist?list=${browseId.removePrefix("VL")}"
    browseId.startsWith("MPRE") -> "https://music.youtube.com/browse/$browseId"
    browseId.startsWith("PL") || browseId.startsWith("OLAK") -> "https://music.youtube.com/playlist?list=$browseId"
    else -> null
}
