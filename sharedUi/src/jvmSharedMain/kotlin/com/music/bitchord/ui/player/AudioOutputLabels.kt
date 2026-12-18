package com.music.bitchord.ui.player

import androidx.compose.runtime.Composable
import com.music.bitchord.sharedui.resources.*
import com.music.bitchord.ui.theme.isTabletDevice
import org.jetbrains.compose.resources.stringResource

/**
 * What to call an output on screen.
 *
 * Bluetooth and USB devices carry their own name and keep it. The phone's own
 * speaker and a pair of wired headphones do not — `productName` gives the
 * *phone's* model for both, which is why the caption used to read "SM-S911B"
 * — so those get a label from here instead.
 */
@Composable
internal fun outputLabel(device: AudioOutputDevice, accountName: String?): String {
    val firstName = accountName?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.takeIf { it.isNotBlank() }
    return when {
        device.name.isNotBlank() -> device.name
        device.kind == AudioOutputKind.WIRED -> stringResource(Res.string.wired_headphones)
        device.kind == AudioOutputKind.USB -> stringResource(Res.string.usb_audio)
        device.kind == AudioOutputKind.HDMI -> stringResource(Res.string.hdmi_output)
        else -> ownDeviceLabel(firstName)
    }
}

/** The device's own speaker: "This phone", or "This tablet" on a tablet. */
@Composable
private fun ownDeviceLabel(firstName: String?): String {
    val tablet = isTabletDevice()
    return when {
        firstName != null && tablet -> stringResource(Res.string.personal_tablet, firstName)
        firstName != null -> stringResource(Res.string.personal_phone, firstName)
        tablet -> stringResource(Res.string.this_tablet)
        else -> stringResource(Res.string.this_phone)
    }
}

/**
 * The name of whatever is playing the music, for the line under the transport.
 *
 * Derived from the same list the picker shows, so the two can never disagree —
 * which they did constantly when this read `android.media.MediaRouter`'s
 * selected route and the picker read the audio devices.
 */
@Composable
internal fun rememberAudioOutputName(accountName: String?): String {
    val outputs = rememberAudioOutputs()
    val active = outputs.firstOrNull { it.isActive }
        ?: return ownDeviceLabel(
            accountName?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.takeIf { it.isNotBlank() },
        )
    return outputLabel(active, accountName)
}
