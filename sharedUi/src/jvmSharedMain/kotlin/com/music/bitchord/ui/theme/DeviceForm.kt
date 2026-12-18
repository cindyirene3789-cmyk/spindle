package com.music.bitchord.ui.theme

import androidx.compose.runtime.Composable

/**
 * True on a tablet: a device whose shorter side is at least 600dp, the line
 * Android itself draws between phone and tablet layouts. Judged on the device,
 * not the window, so a phone turned sideways is still a phone.
 */
@Composable
expect fun isTabletDevice(): Boolean
