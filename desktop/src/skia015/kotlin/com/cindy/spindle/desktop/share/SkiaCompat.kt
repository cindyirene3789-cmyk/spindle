package com.cindy.spindle.desktop.share

import org.jetbrains.skia.Color4f
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Gradient
import org.jetbrains.skia.Path
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.PathDirection
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Shader

/*
 * Skia 0.15 and later (Compose 1.12, the Mac build). Its twin in src/skia09 says the
 * same things in Skia 0.9's words for the Windows build; desktop/build.gradle.kts picks one.
 */

/** Skia gradients, called the way Android's are: colours spread evenly, edges held. */
internal fun linear(x0: Float, y0: Float, x1: Float, y1: Float, colours: IntArray): Shader =
    Shader.makeLinearGradient(x0, y0, x1, y1, gradientOf(colours))

internal fun radial(x: Float, y: Float, r: Float, colours: IntArray): Shader =
    Shader.makeRadialGradient(x, y, r, gradientOf(colours))

internal fun sweep(x: Float, y: Float, colours: IntArray): Shader =
    Shader.makeSweepGradient(x, y, gradientOf(colours))

private fun gradientOf(colours: IntArray) =
    Gradient(Gradient.Colors(Array(colours.size) { Color4f(colours[it]) }, null, FilterTileMode.CLAMP, null))

/** Draws a path step by step, then [done] hands over the finished Skia path. */
internal class PathMaker {
    private val builder = PathBuilder()
    fun moveTo(x: Float, y: Float) = apply { builder.moveTo(x, y) }
    fun lineTo(x: Float, y: Float) = apply { builder.lineTo(x, y) }
    fun arcTo(oval: Rect, startAngle: Float, sweepAngle: Float, forceMoveTo: Boolean) =
        apply { builder.arcTo(oval, startAngle, sweepAngle, forceMoveTo) }
    fun closePath() = apply { builder.closePath() }
    fun addRRect(rrect: RRect) = apply { builder.addRRect(rrect, PathDirection.CLOCKWISE, 0) }
    fun done(): Path = builder.detach()
}
