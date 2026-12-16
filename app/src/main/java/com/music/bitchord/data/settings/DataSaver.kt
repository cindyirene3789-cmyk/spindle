package com.music.bitchord.data.settings

/** The rules behind [AppSettings.setDataSaver], kept apart so they can be tested without Android. */
object DataSaver {
    /** About 29 MB an hour, against 300+ for Lossless, the default on mobile data. */
    val CELLULAR = AudioQuality.LOW

    fun isOn(cellular: AudioQuality, wifiOnlyDownloads: Boolean): Boolean =
        cellular == CELLULAR && wifiOnlyDownloads

    /**
     * What mobile data goes back to when data saver is switched off: what it was
     * before, unless that was already Low (then the switch would look stuck), or
     * nothing was saved, or the saved name is from a build that no longer has it.
     */
    fun restoredCellular(savedName: String?): AudioQuality =
        savedName
            ?.let { name -> AudioQuality.entries.firstOrNull { it.name == name } }
            ?.takeIf { it != CELLULAR }
            ?: AudioQuality.MEDIUM
}
