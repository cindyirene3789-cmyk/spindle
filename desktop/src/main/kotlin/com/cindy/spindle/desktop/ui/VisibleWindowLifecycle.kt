package com.cindy.spindle.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Compose for Desktop reports a window as RESUMED only while it has focus, and the
 * shared player pauses its motion (the record, lyrics, progress) below RESUMED, as a
 * phone does when the app is in the background. A Mac window behind another app is
 * still on screen, so this reports RESUMED whenever the window is at least STARTED
 * (shown, not minimised) and passes every lower state through unchanged.
 */
@Composable
fun VisibleWindowLifecycle(content: @Composable () -> Unit) {
    val window = LocalLifecycleOwner.current
    val visible = remember(window) { VisibleLifecycleOwner() }
    DisposableEffect(window) {
        val observer = LifecycleEventObserver { owner, _ -> visible.follow(owner.lifecycle.currentState) }
        window.lifecycle.addObserver(observer)
        onDispose {
            window.lifecycle.removeObserver(observer)
            visible.follow(Lifecycle.State.DESTROYED)
        }
    }
    CompositionLocalProvider(LocalLifecycleOwner provides visible, content = content)
}

internal class VisibleLifecycleOwner : LifecycleOwner {
    // Only ever driven from the window's thread; the "unsafe" registry skips a main-thread
    // check that does not apply on desktop.
    private val registry = LifecycleRegistry.createUnsafe(this)
    override val lifecycle: Lifecycle get() = registry

    fun follow(window: Lifecycle.State) {
        if (registry.currentState == Lifecycle.State.DESTROYED) return
        registry.currentState = shownAs(window)
    }

    companion object {
        fun shownAs(window: Lifecycle.State): Lifecycle.State =
            if (window.isAtLeast(Lifecycle.State.STARTED)) Lifecycle.State.RESUMED else window
    }
}
