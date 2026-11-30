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

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.min
import kotlin.math.sqrt

/**
 * One ball per second gone by. Marbles are glass: heavy, they fall fast, roll and knock into
 * each other. Bubbles ([rising]) are air in water: light, they rise slowly against the drag
 * and drift. The pill empties when the minute ends.
 */
internal class BallsRenderer(private val rising: Boolean) : SecondsRenderer() {
    private val simulation = BallSimulation(SECONDS, if (rising) BUBBLE_DRAG else MARBLE_DRAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    // Marbles are all the same size: one round point each, drawn in a single call
    private val marbles = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val centers = FloatArray(2 * SECONDS)
    private var lastUptime = 0L
    private var backlog = 0f

    override fun draw(canvas: Canvas, frame: SecondsFrame) {
        drawPill(canvas, frame)

        val inset = inset(frame)
        val halfWidth = frame.bounds.width() / 2 - inset
        val halfHeight = frame.bounds.height() / 2 - inset
        if (halfWidth <= 0 || halfHeight <= 0) {
            return
        }

        simulation.setContainer(halfWidth, halfHeight, frame.cornerRadius - inset)

        val heading = if (rising) -1 else 1
        val pull = (if (rising) BUBBLE_PULL else MARBLE_PULL) * 2 * halfHeight * heading

        populate(frame, halfWidth, halfHeight, heading)
        // A shake throws the balls about, a little harder than it would for real
        advance(
            frame,
            (frame.gravityX + frame.shakeX * SHAKE_GAIN) * pull,
            (frame.gravityY + frame.shakeY * SHAKE_GAIN) * pull
        )

        val centerX = frame.bounds.centerX()
        val centerY = frame.bounds.centerY()

        if (!rising) {
            drawMarbles(canvas, frame, centerX, centerY)
            return
        }

        for (i in 0 until simulation.count) {
            val radius = simulation.radius[i]

            outline.color = frame.foreground.color
            outline.strokeWidth = radius * BUBBLE_WALL
            canvas.drawCircle(
                centerX + simulation.x[i],
                centerY + simulation.y[i],
                radius - outline.strokeWidth / 2,
                outline
            )
        }
    }

    private fun drawMarbles(canvas: Canvas, frame: SecondsFrame, centerX: Float, centerY: Float) {
        val count = simulation.count
        if (count == 0) {
            return
        }

        for (i in 0 until count) {
            centers[2 * i] = centerX + simulation.x[i]
            centers[2 * i + 1] = centerY + simulation.y[i]
        }

        marbles.color = frame.foreground.color
        marbles.strokeWidth = 2 * simulation.radius[0] * MARBLE_SIZE
        canvas.drawPoints(centers, 0, 2 * count, marbles)
    }

    private fun populate(frame: SecondsFrame, halfWidth: Float, halfHeight: Float, heading: Int) {
        val wanted = (frame.filled * SECONDS).toInt().coerceIn(0, SECONDS)
        if (wanted < simulation.count) {
            // A new minute
            simulation.clear()
        }

        // Radius that lets sixty balls fill the wanted share of the pill
        val size = sqrt(
            (if (rising) BUBBLE_FILL else MARBLE_FILL) * (2 * halfWidth) * (2 * halfHeight) /
                    (SECONDS * Math.PI.toFloat())
        )
        val reach = min(halfWidth, halfHeight)
        val settled = lastUptime == 0L

        while (simulation.count < wanted) {
            val index = simulation.count
            val spread = fraction(index * GOLDEN_RATIO)
            val radius = if (rising) size * (BUBBLE_SMALLEST + BUBBLE_RANGE * spread) else size

            if (settled) {
                // The seconds that went by before the clock was shown: anywhere will do
                simulation.add(
                    (spread * 2 - 1) * halfWidth,
                    (fraction(index * SILVER_RATIO) * 2 - 1) * halfHeight,
                    radius
                )
            } else {
                // Enters from where it is coming, a little off centre so balls do not stack
                val side = (spread - HALF) * reach
                val fromX = -frame.gravityX * heading * reach
                val fromY = -frame.gravityY * heading * reach

                simulation.add(fromX - frame.gravityY * side, fromY + frame.gravityX * side, radius)
            }
        }

        if (settled) {
            val pull = (if (rising) BUBBLE_PULL else MARBLE_PULL) * 2 * halfHeight * heading

            repeat(SETTLING_STEPS) {
                simulation.step(STEP, frame.gravityX * pull, frame.gravityY * pull)
            }
        }
    }

    private fun advance(frame: SecondsFrame, accelerationX: Float, accelerationY: Float) {
        if (lastUptime != 0L) {
            backlog += (frame.uptimeMillis - lastUptime).coerceIn(0, MAX_FRAME_MILLIS) / MILLIS
        }
        lastUptime = frame.uptimeMillis

        while (backlog >= STEP) {
            simulation.step(STEP, accelerationX, accelerationY)
            backlog -= STEP
        }
    }

    private fun fraction(value: Float): Float = value - value.toInt()

    private companion object {
        const val SECONDS = 60
        const val HALF = 0.5f
        const val MILLIS = 1000f
        const val MAX_FRAME_MILLIS = 100L
        const val STEP = 1f / 120
        const val SETTLING_STEPS = 120

        // Multiplying an index by these gives values that look scattered between 0 and 1
        const val GOLDEN_RATIO = 0.618034f
        const val SILVER_RATIO = 0.414214f

        // Share of the pill that sixty balls cover: piled up, they reach its top
        const val MARBLE_FILL = 0.74f
        const val BUBBLE_FILL = 0.68f

        // Acceleration, in heights of the pill per second squared
        const val MARBLE_PULL = 6f
        const val BUBBLE_PULL = 2.2f

        const val SHAKE_GAIN = 1.5f

        // Share of its speed a ball keeps each step: glass barely slows, air in water does
        const val MARBLE_DRAG = 0.993f
        const val BUBBLE_DRAG = 0.96f

        const val MARBLE_SIZE = 0.94f
        const val BUBBLE_SMALLEST = 0.7f
        const val BUBBLE_RANGE = 0.6f
        const val BUBBLE_WALL = 0.3f
    }
}
