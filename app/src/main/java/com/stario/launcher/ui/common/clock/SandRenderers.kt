/*
 * Copyright (C) 2026 Yutila
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */

package com.stario.launcher.ui.common.clock

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withSave
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val HEAP_SLOPE = 0.55f
private const val TRIANGLE = 3

private fun Canvas.drawPolygon(points: FloatArray, count: Int, path: Path, paint: Paint) {
    if (count < TRIANGLE) {
        return
    }

    path.rewind()
    path.moveTo(points[0], points[1])
    for (i in 1 until count) {
        path.lineTo(points[2 * i], points[2 * i + 1])
    }
    path.close()

    drawPath(path, paint)
}

private const val MILLIS = 1000f
private const val MAX_FRAME_MILLIS = 100L

// The plastic number's sequence scatters points evenly over a square, without clumps
private const val SCATTER_X = 0.7548777f
private const val SCATTER_Y = 0.5698403f
private const val HALF = 0.5f

private fun fraction(value: Float): Float = value - floor(value)

/**
 * The grains of a heap of sand: fine specks a little darker or lighter than the sand, scattered
 * at random but always the same way, fixed in the heap so they turn with it when it slides.
 */
private class Grains {
    private val spots = FloatArray(2 * COUNT)
    private val placed = FloatArray(COUNT)
    private val dark = grainPaint()
    private val light = grainPaint()

    init {
        val random = Random(SEED)

        for (i in spots.indices) {
            spots[i] = 2 * random.nextFloat() - 1
        }
    }

    /** Draws over the sand already filled in [sand], in a heap settled for [angle] degrees. */
    @Suppress("LongParameterList")
    fun draw(canvas: Canvas, sand: Path, sandColor: Int, reach: Float, grain: Float, angle: Float) {
        dark.color = ColorUtils.blendARGB(sandColor, Color.BLACK, SHADE)
        light.color = ColorUtils.blendARGB(sandColor, Color.WHITE, SHADE)
        dark.strokeWidth = grain
        light.strokeWidth = grain

        canvas.withSave {
            clipPath(sand)
            rotate(angle)

            // The first half of the spots are dark grains, the second half light ones
            for (i in placed.indices) {
                placed[i] = spots[i] * reach
            }
            drawPoints(placed, 0, COUNT, dark)

            for (i in placed.indices) {
                placed[i] = spots[COUNT + i] * reach
            }
            drawPoints(placed, 0, COUNT, light)
        }
    }

    private companion object {
        // Points of each shade, two floats each
        const val COUNT = 2 * 900
        const val SHADE = 0.2f
        const val SEED = 7L
    }
}

private fun grainPaint() = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.ROUND
}

/**
 * Sand running from one point to another: fine grains falling one after the other, scattered
 * across the width of the stream.
 *
 * @param grain the size of a grain.
 * @param width the width of the stream.
 */
@Suppress("LongParameterList")
private fun Canvas.drawFallingGrains(
    fromX: Float, fromY: Float, toX: Float, toY: Float, grain: Float, width: Float, uptime: Long, paint: Paint
) {
    val length = hypot(toX - fromX, toY - fromY)
    if (length <= 0f) {
        return
    }

    val spacing = grain * GRAIN_SPACING
    val travelled = uptime * width * FALL_SPEED
    val alongX = (toX - fromX) / length
    val alongY = (toY - fromY) / length
    var distance = travelled % spacing
    var index = (travelled / spacing).toInt()

    while (distance < length) {
        // Each grain keeps its own place across the stream and its own size as it falls
        val stray = (fraction(index * SCATTER_X) - HALF) * width
        val size = grain * (SMALLEST_FALLING + fraction(index * SCATTER_Y))

        drawCircle(
            fromX + alongX * distance - alongY * stray,
            fromY + alongY * distance + alongX * stray,
            size / 2, paint
        )

        distance += spacing
        index--
    }
}

// Grains fall this many stream widths a millisecond, about a pill in half a second
private const val FALL_SPEED = 0.06f
private const val GRAIN_SPACING = 1.2f
private const val SMALLEST_FALLING = 0.7f

// The size of the grains, as a share of the height of the pill
private const val GRAIN = 0.009f
private const val FALLING_GRAIN = 0.014f

private fun elapsedSeconds(last: Long, now: Long): Float =
    if (last == 0L) 0f else (now - last).coerceIn(0, MAX_FRAME_MILLIS) / MILLIS

/**
 * An hourglass drawn in place of the pill. The sand of the upper bulb runs into the lower one
 * over the minute, both settle where the phone leans, and the glass turns over when the minute ends.
 */
internal class HourglassRenderer : SecondsRenderer() {
    private val heap = GrainHeap()
    private val grains = Grains()
    private val upperPath = Path()
    private var lastFrame = 0L
    private val upper = FloatArray(2 * POINTS)
    private val lower = FloatArray(2 * POINTS)
    private val upperSand = SandPile(POINTS)
    private val lowerSand = SandPile(POINTS)
    private val path = Path()
    private val lowerPath = Path()
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeJoin = Paint.Join.ROUND
    }

    override fun draw(canvas: Canvas, frame: SecondsFrame) {
        val height = frame.bounds.height()
        val wall = height * WALL
        val halfHeight = height / 2 - wall
        val halfWidth = min(frame.bounds.width() / 2, height * WIDTH) - wall
        val neck = height * NECK
        if (halfHeight <= 0 || halfWidth <= neck) {
            return
        }

        shape(halfWidth, halfHeight, neck)

        // Upside down when the minute starts, then back on its feet
        val turned = 1 - (frame.progress * MINUTE_MILLIS / TURN_MILLIS).coerceIn(0f, 1f)
        val rotation = HALF_TURN * turned * turned * (SMOOTH_STEP - 2 * turned)

        // The sand settles at the pace of grains, and the glass sees it turned with itself
        val settled = heap.follow(frame.feltAngle, hypot(frame.shakeX, frame.shakeY),
            elapsedSeconds(lastFrame, frame.uptimeMillis))
        lastFrame = frame.uptimeMillis
        val angle = Math.toRadians((settled - rotation).toDouble())
        val gravityX = -sin(angle).toFloat()
        val gravityY = cos(angle).toFloat()

        glass.color = frame.background.color
        glass.strokeWidth = 2 * wall
        upperSand.settle(upper, POINTS, 0f, 0f, gravityX, gravityY, 0f, 1 - frame.progress)
        lowerSand.settle(lower, POINTS, 0f, 0f, gravityX, gravityY, HEAP_SLOPE, frame.progress)

        canvas.withSave {
            translate(frame.bounds.centerX(), frame.bounds.centerY())
            rotate(rotation)

            drawPolygon(upper, POINTS, path, glass)
            drawPolygon(lower, POINTS, lowerPath, glass)
            val reach = hypot(halfWidth, halfHeight)
            val grain = height * GRAIN

            drawPolygon(upperSand.points, upperSand.count, upperPath, frame.foreground)
            grains.draw(this, upperPath, frame.foreground.color, reach, grain, settled - rotation)
            drawPolygon(lowerSand.points, lowerSand.count, path, frame.foreground)
            grains.draw(this, path, frame.foreground.color, reach, grain, settled - rotation)

            // Sand only runs while the upper bulb is above the lower one
            if (gravityY > RUNNING_TILT && lowerSand.depth > 0 && frame.progress < 1) {
                clipPath(lowerPath)
                drawFallingGrains(0f, 0f, lowerSand.apexX, lowerSand.apexY, height * FALLING_GRAIN, neck,
                    frame.uptimeMillis, frame.foreground)
            }
        }
    }

    // Each bulb is a convex outline: a flat end, straight sides, then a curve into the neck
    private fun shape(halfWidth: Float, halfHeight: Float, neck: Float) {
        var index = 0
        upper[index++] = -halfWidth
        upper[index++] = -halfHeight
        upper[index++] = halfWidth
        upper[index] = -halfHeight

        for (i in 0 until CURVE_POINTS) {
            val t = i / (CURVE_POINTS - 1f)
            val keep = (1 - t) * (1 - t)
            val bend = 2 * t * (1 - t)

            val x = (keep + bend) * halfWidth + t * t * neck
            val y = -halfHeight * (keep * SHOULDER + bend * BELLY)

            // Down the right side, and mirrored up the left side
            val right = 2 + i
            val left = POINTS - 1 - i

            upper[2 * right] = x
            upper[2 * right + 1] = y
            upper[2 * left] = -x
            upper[2 * left + 1] = y
        }

        for (i in 0 until POINTS) {
            lower[2 * i] = upper[2 * i]
            lower[2 * i + 1] = -upper[2 * i + 1]
        }
    }

    private companion object {
        const val CURVE_POINTS = 9
        const val POINTS = 2 + 2 * CURVE_POINTS

        // Shares of the height of the pill
        const val WALL = 0.045f
        const val WIDTH = 0.34f
        const val NECK = 0.035f

        // Where the straight side ends and how far the curve bellies out, as shares of a bulb
        const val SHOULDER = 0.7f
        const val BELLY = 0.2f

        const val HALF_TURN = 180f
        const val MINUTE_MILLIS = 60_000f
        const val TURN_MILLIS = 700f

        // Eases the turn in and out: 3t² - 2t³
        const val SMOOTH_STEP = 3f
        const val RUNNING_TILT = 0.25f
    }
}

/**
 * Sand running from the top of the pill, grain after grain, and heaping up where the phone
 * leans. The heap holds under a small tilt and slides at the pace of grains past it.
 */
internal class SandRenderer : SecondsRenderer() {
    private val container = FloatArray(2 * POINTS)
    private val pile = SandPile(POINTS)
    private val path = Path()
    private val heap = GrainHeap()
    private val grains = Grains()
    private var lastFrame = 0L

    override fun draw(canvas: Canvas, frame: SecondsFrame) {
        drawPill(canvas, frame)

        val inset = inset(frame)
        val halfWidth = frame.bounds.width() / 2 - inset
        val halfHeight = frame.bounds.height() / 2 - inset
        if (halfWidth <= 0 || halfHeight <= 0) {
            return
        }

        shape(halfWidth, halfHeight, min(frame.cornerRadius - inset, min(halfWidth, halfHeight)))

        val settled = heap.follow(frame.feltAngle, hypot(frame.shakeX, frame.shakeY),
            elapsedSeconds(lastFrame, frame.uptimeMillis))
        lastFrame = frame.uptimeMillis
        val angle = Math.toRadians(settled.toDouble())

        // The sand comes in through the middle of the top edge
        pile.settle(
            container, POINTS, 0f, -halfHeight, -sin(angle).toFloat(), cos(angle).toFloat(),
            HEAP_SLOPE, frame.progress
        )

        canvas.withSave {
            clipToInside(this, frame)
            translate(frame.bounds.centerX(), frame.bounds.centerY())
            drawPolygon(pile.points, pile.count, path, frame.foreground)
            grains.draw(this, path, frame.foreground.color, hypot(halfWidth, halfHeight),
                frame.bounds.height() * GRAIN, settled)

            if (pile.depth > 0 && frame.progress < 1) {
                drawFallingGrains(0f, -halfHeight, pile.apexX, pile.apexY, frame.bounds.height() * FALLING_GRAIN,
                    frame.bounds.height() * STREAM, frame.uptimeMillis, frame.foreground)
            }
        }
    }

    private fun shape(halfWidth: Float, halfHeight: Float, corner: Float) {
        var index = 0

        // Clockwise from the top right corner; angles are measured from the x axis
        for (quarter in 0 until QUARTERS) {
            val centerX = if (quarter < 2) halfWidth - corner else corner - halfWidth
            val centerY = if (quarter == 0 || quarter == QUARTERS - 1) corner - halfHeight else halfHeight - corner

            for (step in 0..ARC_STEPS) {
                val angle = (quarter - 1 + step / ARC_STEPS.toFloat()) * QUARTER_TURN

                container[index++] = centerX + corner * cos(angle)
                container[index++] = centerY + corner * sin(angle)
            }
        }
    }

    private companion object {
        const val QUARTERS = 4
        const val ARC_STEPS = 5
        const val POINTS = QUARTERS * (ARC_STEPS + 1)
        const val QUARTER_TURN = (Math.PI / 2).toFloat()
        const val STREAM = 0.035f
    }
}
