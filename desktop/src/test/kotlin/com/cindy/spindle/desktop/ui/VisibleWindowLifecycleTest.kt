package com.cindy.spindle.desktop.ui

import androidx.lifecycle.Lifecycle.State
import kotlin.test.Test
import kotlin.test.assertEquals

class VisibleWindowLifecycleTest {
    private fun shown(state: State) = VisibleLifecycleOwner.shownAs(state)

    @Test fun focusedWindowIsForeground() = assertEquals(State.RESUMED, shown(State.RESUMED))
    @Test fun windowBehindAnotherAppIsStillForeground() = assertEquals(State.RESUMED, shown(State.STARTED))
    @Test fun minimisedWindowIsNotForeground() = assertEquals(State.CREATED, shown(State.CREATED))
    @Test fun closedWindowStaysClosed() = assertEquals(State.DESTROYED, shown(State.DESTROYED))

    @Test fun ownerFollowsTheWindowAndStopsWhenClosed() {
        val owner = VisibleLifecycleOwner()
        owner.follow(State.STARTED); assertEquals(State.RESUMED, owner.lifecycle.currentState)
        owner.follow(State.CREATED); assertEquals(State.CREATED, owner.lifecycle.currentState)
        owner.follow(State.RESUMED); assertEquals(State.RESUMED, owner.lifecycle.currentState)
        owner.follow(State.DESTROYED); assertEquals(State.DESTROYED, owner.lifecycle.currentState)
        owner.follow(State.RESUMED); assertEquals(State.DESTROYED, owner.lifecycle.currentState)
    }
}
