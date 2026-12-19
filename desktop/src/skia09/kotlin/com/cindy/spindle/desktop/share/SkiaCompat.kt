package com.cindy.spindle.desktop.share

import org.jetbrains.skia.Path
import org.jetbrains.skia.PathDirection
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Shader

/*
 * Skia 0.9 (Compose 1.10.3, the Windows build). Its twin in src/skia015 says the same
 * things in Skia 0.15's words for the Mac build; desktop/build.gradle.kts picks one.
 */

/** Skia gradients, called the way Android's are: colours spread evenly, edges held. */
internal fun linear(x0: Float, y0: Float, x1: Float, y1: Float, colours: IntArray): Shader =
    Shader.makeLinearGradient(x0, y0, x1, y1, colours)

internal fun radial(x: Float, y: Float, r: Float, colours: IntArray): Shader =
    Shader.makeRadialGradient(x, y, r, colours)

internal fun sweep(x: Float, y: Float, colours: IntArray): Shader =
    Shader.makeSweepGradient(x, y, colours)

/** Draws a path step by step, then [done] hands over the finished Skia path. */
internal class PathMaker {
    private val path = Path()
    fun moveTo(x: Float, y: Float) = apply { path.moveTo(x, y) }
    fun lineTo(x: Float, y: Float) = apply { path.lineTo(x, y) }
    fun arcTo(oval: Rect, startAngle: Float, sweepAngle: Float, forceMoveTo: Boolean) =
        apply { path.arcTo(oval, startAngle, sweepAngle, forceMoveTo) }
    fun closePath() = apply { path.closePath() }
    fun addRRect(rrect: RRect) = apply { path.addRRect(rrect, PathDirection.CLOCKWISE, 0) }
    fun done(): Path = path
}
