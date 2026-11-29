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

import kotlin.math.PI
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
