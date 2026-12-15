package com.music.bitchord.data.discord

/**
 * ReChord's Discord application, shared by the phone and desktop presence.
 * Spindle has no application of its own yet: the activity text says Spindle,
 * but the surfaces below show ReChord's registered name and icon until this id
 * is swapped for one from a "Spindle" entry in the Discord developer portal.
 *
 * Discord reads more off this id than the code suggests. The local socket on
 * the desktop titles the activity with the application's registered name, some
 * Discord surfaces do the same for a gateway activity that carries it, and an
 * activity with no `large_image` shows the application's icon. Both come from
 * the developer portal entry.
 */
object DiscordApplication {
    const val ID = "1581905664471732328"
}
