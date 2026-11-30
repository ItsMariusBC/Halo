/*
 * Copyright (C) 2026 Halo contributors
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

package com.clyse.halo.ui.common.clock

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.ceil
import kotlin.math.sqrt

private const val FULL_TURN = 360f
private const val HALF_TURN = 180f

// Turns that cross upright are taken the short way
private fun shortest(degrees: Float): Float = ((degrees % FULL_TURN) + FULL_TURN + HALF_TURN) % FULL_TURN - HALF_TURN

private fun wrap(degrees: Float): Float = ((degrees % FULL_TURN) + FULL_TURN) % FULL_TURN

/**
 * The surface of water in the pill: it is carried by the pull like a weight on a spring,
 * overshoots a little and sloshes back before it lies still.
 *
 * @param frequency how many times a second the water sways.
 * @param damping share of the critical damping; low values slosh longer.
 */
internal class Slosh(private val frequency: Float = WATER_FREQUENCY, private val damping: Float = WATER_DAMPING) {
    /** The tilt of the surface, as a rotation in degrees; NaN until the first frame. */
    var angle = Float.NaN
        private set

    /** How fast the surface turns, in degrees per second. */
    var velocity = 0f
        private set

    fun follow(target: Float, seconds: Float): Float {
        if (angle.isNaN()) {
            angle = wrap(target)

            return angle
        }

        val stiffness = (2 * PI.toFloat() * frequency).let { it * it }
        val friction = 2 * damping * sqrt(stiffness)
        val steps = ceil(seconds / MAX_STEP).toInt().coerceAtLeast(1)
        val step = seconds / steps

        repeat(steps) {
            velocity += (stiffness * shortest(target - angle) - friction * velocity) * step
            angle = wrap(angle + velocity * step)
        }

        return angle
    }

    private companion object {
        // Water in a small glass sways a couple of times a second and calms down in about one
        const val WATER_FREQUENCY = 2.4f
        const val WATER_DAMPING = 0.2f

        // Short steps keep the spring steady whatever the frame rate
        const val MAX_STEP = 1f / 240
    }
}

/**
 * The surface of water as a row of columns on springs, as in "Make a Splash": each column is
 * pulled back to the level, slowed by the water, and tugs at its neighbours, so a push becomes
 * waves that run along the surface and bounce off the walls before they die out.
 */
internal class WaterSurface(val columns: Int = COLUMNS) {
    /** How far each column stands above the level, in shares of the height of the pill. */
    val heights = FloatArray(columns)
    private val speeds = FloatArray(columns)
    private val pulls = FloatArray(columns)

    /** Gives a column a push, upwards when [speed] is positive. */
    fun push(column: Int, speed: Float) {
        if (column in 0 until columns) {
            speeds[column] += speed
        }
    }

    /** Pushes one side up and the other down, as water thrown to a wall: positive raises the right. */
    fun tilt(speed: Float) {
        for (i in 0 until columns) {
            speeds[i] += speed * (i / (columns - 1f) - HALF)
        }
    }

    /** @return the height at [position], from 0 at the left wall to 1 at the right one. */
    fun heightAt(position: Float): Float {
        val place = position.coerceIn(0f, 1f) * (columns - 1)
        val left = place.toInt().coerceAtMost(columns - 2)
        val share = place - left

        return heights[left] * (1 - share) + heights[left + 1] * share
    }

    fun step(seconds: Float) {
        val steps = ceil(seconds / MAX_STEP).toInt().coerceAtLeast(1)
        val step = seconds / steps

        repeat(steps) {
            // Each column is drawn towards its neighbours, so waves travel; the walls reflect them
            for (i in 0 until columns) {
                val left = heights[(i - 1).coerceAtLeast(0)]
                val right = heights[(i + 1).coerceAtMost(columns - 1)]

                pulls[i] = WAVE * (left + right - 2 * heights[i]) - STIFFNESS * heights[i] - FRICTION * speeds[i]
            }

            for (i in 0 until columns) {
                speeds[i] += pulls[i] * step
                heights[i] += speeds[i] * step
            }
        }
    }

    private companion object {
        const val COLUMNS = 32
        const val HALF = 0.5f

        // Waves run about fifty columns a second: across the pill in two thirds of a second
        const val WAVE = 2500f

        // The surface comes back to the level, and the water calms down within a couple of seconds
        const val STIFFNESS = 40f
        const val FRICTION = 2.2f

        const val MAX_STEP = 1f / 240
    }
}

/**
 * How high water stands in the pill to fill a given share of it, once the surface is turned
 * with the pull. Sizes are those of the inside of the pill, centred on 0; the level is measured
 * in the frame of the water, where it lies flat and fills everything below.
 */
internal object PillArea {
    private const val ARC_STEPS = 6
    private const val SEARCH_STEPS = 24
    private const val CORNERS = 4

    /** @return the level, from half the diagonal (empty) to minus half of it (full). */
    @Suppress("LongParameterList")
    fun levelFor(share: Float, width: Float, height: Float, corner: Float, angle: Float): Float {
        val outline = outline(width, height, corner, angle)
        var high = Float.MAX_VALUE
        var low = -Float.MAX_VALUE
        for (i in 0 until outline.size / 2) {
            high = min(high, outline[2 * i + 1])
            low = maxOf(low, outline[2 * i + 1])
        }

        val wanted = share.coerceIn(0f, 1f)
        // The higher the level, the less water: it fills more as the level goes down
        var empty = low
        var full = high
        repeat(SEARCH_STEPS) {
            val middle = (empty + full) / 2

            if (filled(outline, middle) < wanted) empty = middle else full = middle
        }

        return (empty + full) / 2
    }

    /** @return the share of the pill under a surface at [level]. */
    @Suppress("LongParameterList")
    fun shareBelow(level: Float, width: Float, height: Float, corner: Float, angle: Float): Float =
        filled(outline(width, height, corner, angle), level)

    private fun filled(outline: FloatArray, level: Float): Float {
        val total = area(outline, outline.size / 2)

        return if (total == 0f) 0f else (area(clipBelow(outline, level), clippedCount) / total).coerceIn(0f, 1f)
    }

    // The outline cut along the surface, keeping what lies under it (y down); drawing only
    // happens on the main thread, so one buffer is enough
    // Each corner point can bring a crossing with it, plus the two closing points
    private val clipped = FloatArray(2 * (2 * CORNERS * (ARC_STEPS + 1) + 2))
    private var clippedCount = 0

    private fun clipBelow(outline: FloatArray, level: Float): FloatArray {
        val count = outline.size / 2
        var kept = 0

        for (i in 0 until count) {
            val j = (i + 1) % count
            val x1 = outline[2 * i]
            val y1 = outline[2 * i + 1]
            val x2 = outline[2 * j]
            val y2 = outline[2 * j + 1]
            val in1 = y1 >= level
            val in2 = y2 >= level

            if (in1) {
                clipped[2 * kept] = x1
                clipped[2 * kept + 1] = y1
                kept++
            }

            if (in1 != in2) {
                clipped[2 * kept] = x1 + (x2 - x1) * (level - y1) / (y2 - y1)
                clipped[2 * kept + 1] = level
                kept++
            }
        }

        clippedCount = kept

        return clipped
    }

    private fun area(points: FloatArray, count: Int): Float {
        var sum = 0f

        for (i in 0 until count) {
            val j = (i + 1) % count
            sum += points[2 * i] * points[2 * j + 1] - points[2 * j] * points[2 * i + 1]
        }

        return kotlin.math.abs(sum) / 2
    }

    // Reused from frame to frame, as the clipped outline
    private val outlineBuffer = FloatArray(2 * CORNERS * (ARC_STEPS + 1))

    // The rounded rectangle, turned into the frame of the water
    private fun outline(width: Float, height: Float, corner: Float, angle: Float): FloatArray {
        val radius = min(corner, min(width, height) / 2)
        val points = outlineBuffer
        val turn = Math.toRadians(-angle.toDouble())
        val c = cos(turn).toFloat()
        val s = sin(turn).toFloat()
        var index = 0

        for (quarter in 0 until CORNERS) {
            val centerX = if (quarter == 0 || quarter == CORNERS - 1) width / 2 - radius else radius - width / 2
            val centerY = if (quarter < 2) height / 2 - radius else radius - height / 2

            for (step in 0..ARC_STEPS) {
                val a = (quarter + step / ARC_STEPS.toFloat()) * PI.toFloat() / 2
                val x = centerX + radius * cos(a)
                val y = centerY + radius * sin(a)

                points[index++] = x * c - y * s
                points[index++] = x * s + y * c
            }
        }

        return points
    }
}
