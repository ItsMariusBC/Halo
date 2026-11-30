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
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The way one piece of matter travels during a morph: from where it starts to where it lands,
 * leaving at [delay] and taking [travel], both as shares of the whole morph.
 */
@Suppress("LongParameterList")
internal class Flight(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val delay: Float,
    val travel: Float,
    /** A number from 0 to 1 that makes each piece a little different. */
    val seed: Float
) {
    /** How far along its way the piece is when the morph is at [time], from 0 to 1. */
    fun progress(time: Float): Float = ((time - delay) / travel).coerceIn(0f, 1f)

    /** Whether the piece has landed when the morph is at [time]. */
    fun landed(time: Float): Boolean = time >= delay + travel
}

/** How each matter travels: grains are thrown, water jets, marbles hop, bubbles rise, dots swirl. */
internal object MorphMotion {
    private const val TURN = (2 * PI).toFloat()
    private const val HALF = 0.5f

    // 4u(1 - u) rises from 0 to 1 halfway and back to 0
    private const val PARABOLA = 4f

    // The terms of 3u² - 2u³
    private const val SMOOTH_SQUARE = 3f
    private const val SMOOTH_CUBE = 2f

    // Grains thrown up go this share of their way higher than a straight line
    private const val THROW = 0.45f

    // A marble hops this share of its way above the straight line, and lands with a little bounce
    private const val HOP = 0.6f
    private const val BACK = 1.70158f

    // Bubbles wobble up to this far, in shares of their way, three times on the way up, still at
    // both ends
    private const val WOBBLE = 0.08f
    private const val WOBBLES = 3

    // Dots wind around the middle of the scene, up to this many turns halfway, and unwind as
    // they land
    private const val SWIRL = 0.75f

    /**
     * Writes into [out] where the piece is when the morph is at [time].
     *
     * @param centerX the middle of the scene, which dots swirl around, with [centerY].
     */
    @Suppress("LongParameterList")
    fun place(style: SecondsStyle, flight: Flight, time: Float, centerX: Float, centerY: Float, out: FloatArray) {
        val u = flight.progress(time)
        val dx = flight.endX - flight.startX
        val dy = flight.endY - flight.startY
        val way = hypot(dx, dy)

        when (style) {
            SecondsStyle.SAND, SecondsStyle.HOURGLASS -> {
                val e = smooth(u)
                out[0] = flight.startX + dx * e
                out[1] = flight.startY + dy * e - way * THROW * sin(PI.toFloat() * u)
            }

            SecondsStyle.LIQUID, SecondsStyle.WAVE -> {
                // A jet: fast out, slowing as it arrives, along a curve bulging up
                val e = easeOut(u)
                out[0] = flight.startX + dx * e
                out[1] = flight.startY + dy * e - way * THROW * HALF * sin(PI.toFloat() * e)
            }

            SecondsStyle.MARBLES -> {
                val e = backOut(u)
                out[0] = flight.startX + dx * u
                out[1] = flight.startY + dy * e - way * HOP * PARABOLA * u * (1 - u)
            }

            SecondsStyle.BUBBLES -> {
                val e = easeOut(u)
                val wobble = PARABOLA * u * (1 - u) * sin(TURN * (WOBBLES * u + flight.seed))
                out[0] = flight.startX + dx * e + way * WOBBLE * wobble
                out[1] = flight.startY + dy * e
            }

            SecondsStyle.DOTS -> {
                val e = smooth(u)
                val x = flight.startX + dx * e - centerX
                val y = flight.startY + dy * e - centerY
                val angle = PARABOLA * e * (1 - e) * TURN * SWIRL * (if (flight.seed < HALF) 1 else -1)
                out[0] = centerX + x * cos(angle) - y * sin(angle)
                out[1] = centerY + x * sin(angle) + y * cos(angle)
            }
        }
    }

    /** Eases in and out: 3u² - 2u³. */
    fun smooth(u: Float): Float = u * u * (SMOOTH_SQUARE - SMOOTH_CUBE * u)

    /** Fast out, slowing down: 1 - (1 - u)³. */
    fun easeOut(u: Float): Float = 1 - (1 - u) * (1 - u) * (1 - u)

    /** Goes a little past the end and comes back, as a marble landing. */
    fun backOut(u: Float): Float {
        val v = u - 1

        return 1 + (BACK + 1) * v * v * v + BACK * v * v
    }
}
