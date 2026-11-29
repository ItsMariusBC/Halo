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
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sqrt

private const val FULL_TURN = 360f
private const val HALF_TURN = 180f

// Turns that cross upright are taken the short way
private fun shortest(degrees: Float): Float = ((degrees % FULL_TURN) + FULL_TURN + HALF_TURN) % FULL_TURN - HALF_TURN

private fun wrap(degrees: Float): Float = ((degrees % FULL_TURN) + FULL_TURN) % FULL_TURN

/**
 * Where a heap of sand settles, as a rotation in degrees like [SecondsFrame.feltAngle].
 *
 * Grains rub against each other: the heap holds while the pull leans less than its angle of
 * repose away from it, then slides at the pace of grains, not at once. A shake loosens them,
 * and they flow even for a small lean.
 */
internal class GrainHeap {
    /** The pull the heap has settled for; NaN until the first frame. */
    var angle = Float.NaN
        private set

    /**
     * @param shake strength of the shake, in units of gravity.
     * @return the angle the heap settles for after [seconds].
     */
    fun follow(target: Float, shake: Float, seconds: Float): Float {
        if (angle.isNaN()) {
            angle = wrap(target)

            return angle
        }

        val lean = shortest(target - angle)
        val hold = REPOSE_DEGREES * (1f - (shake / LOOSENING_SHAKE).coerceIn(0f, 1f))
        val excess = abs(lean) - hold

        if (excess > 0f) {
            val speed = min(MAX_SLIDE, excess * SLIDE_RATE)

            angle = wrap(angle + sign(lean) * min(excess, speed * seconds))
        }

        return angle
    }

    private companion object {
        // How far the pull can lean before the grains let go
        const val REPOSE_DEGREES = 10f

        // A shake of this many gravities loosens the grains fully
        const val LOOSENING_SHAKE = 0.6f

        // The heap slides faster the further it leans, up to a pace grains can keep
        const val SLIDE_RATE = 3f
        const val MAX_SLIDE = 70f
    }
}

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
