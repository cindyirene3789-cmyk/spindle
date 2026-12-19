package com.cindy.spindle.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import java.io.File

/**
 * The few things that differ between the Mac and Windows builds of the same app.
 * Anything that is not a Mac is treated as Windows: those are the only two
 * systems Spindle is packaged for.
 */
object Platform {
    val isMac: Boolean = System.getProperty("os.name").orEmpty().lowercase().startsWith("mac")

    /** "Mac" or "PC", for "This Mac" / "Recently played on this PC". */
    val deviceName: String = if (isMac) "Mac" else "PC"

    /** "Mac" or "Windows", for "Spindle for Mac". */
    val systemName: String = if (isMac) "Mac" else "Windows"

    /** Where settings and history are saved: Application Support on a Mac, AppData\Roaming on Windows. */
    fun appDataDir(): File =
        if (isMac) {
            File(System.getProperty("user.home"), "Library/Application Support/Spindle")
        } else {
            val roaming = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                ?: File(System.getProperty("user.home"), "AppData/Roaming").path
            File(roaming, "Spindle")
        }

    /**
     * Where downloaded songs are kept. On Windows that is the local AppData folder, not the
     * roaming one the settings use: a few gigabytes of songs must not follow a roaming profile around.
     */
    fun downloadsDir(): File =
        if (isMac) {
            File(appDataDir(), "Downloads")
        } else {
            val local = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                ?: File(System.getProperty("user.home"), "AppData/Local").path
            File(File(local, "Spindle"), "Downloads")
        }

    /** A menu shortcut on the system's own command key: Cmd on a Mac, Ctrl on Windows. */
    fun shortcut(key: Key): KeyShortcut = if (isMac) KeyShortcut(key, meta = true) else KeyShortcut(key, ctrl = true)
}
