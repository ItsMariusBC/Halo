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

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

/**
 * Where "down" is on screen for the seconds of the clock, from the gravity sensor.
 *
 * The angle is in degrees, 0 when the phone is upright, and follows the part of gravity
 * that lies in the plane of the screen. When the phone is close to flat, that part is too
 * small to trust, so the angle goes back to 0.
 */
object ClockGravity {
    // Above this much gravity across the screen (m/s²), the phone counts as flat
    private const val FLAT_THRESHOLD = 8.5f

    // Below this much gravity in the plane of the screen, its direction is noise
    private const val TILT_DEADZONE = 1.2f

    // Below this acceleration (m/s²), the phone is only held, not shaken
    private const val SHAKE_DEADZONE = 0.8f

    // A shake counts at most this many times gravity, so a jolt does not throw everything out
    private const val SHAKE_LIMIT = 2f
    private const val GRAVITY = 9.81f

    private const val FULL_TURN = 360f
    private const val HALF_TURN = 180f

    // The rotations of the display, as in android.view.Surface
    private const val ROTATION_0 = 0
    private const val ROTATION_90 = 1
    private const val ROTATION_180 = 2

    /**
     * @param x gravity along the width of the phone, as the sensor gives it, with [y] and [z].
     * @param rotation rotation of the display, one of the `Surface.ROTATION_*` values.
     * @param previous the angle shown so far, kept when the reading says nothing.
     * @return the angle to move towards, from 0 to 360.
     */
    @Suppress("LongParameterList")
    fun target(x: Float, y: Float, z: Float, rotation: Int, previous: Float): Float {
        val (screenX, screenY) = inView(x, y, rotation)

        // Only the part of gravity in the plane of the screen counts: the screen may face up,
        // or down when the phone is held above the face while lying down
        var angle = (Math.toDegrees(atan2(-screenX, screenY).toDouble()).toFloat() + FULL_TURN) % FULL_TURN

        if (hypot(x, y) < TILT_DEADZONE) {
            angle = previous
        }

        // Pulled back to upright as the phone gets flat, whichever side faces up
        val flatness = (abs(z) - FLAT_THRESHOLD).coerceIn(0f, 1f)
        val towardsUpright = (-angle + FULL_TURN + HALF_TURN) % FULL_TURN - HALF_TURN

        return (angle + towardsUpright * flatness + FULL_TURN) % FULL_TURN
    }

    /**
     * What a shake does to the contents of the seconds: they are thrown the other way the
     * phone moves, as by gravity.
     *
     * @param x acceleration of the phone along its width without gravity (m/s²), with [y].
     * @return the push on screen, in view coordinates (y down) and in units of gravity.
     */
    fun shake(x: Float, y: Float, rotation: Int): Pair<Float, Float> {
        val (screenX, screenY) = inView(x, y, rotation)
        val strength = hypot(screenX, screenY)

        if (strength < SHAKE_DEADZONE) {
            return 0f to 0f
        }

        val scale = min(strength, SHAKE_LIMIT * GRAVITY) / strength / GRAVITY

        return screenX * scale to screenY * scale
    }

    // A reading of the sensor as the screen shows it: where it pulls the contents, y down
    private fun inView(x: Float, y: Float, rotation: Int): Pair<Float, Float> = when (rotation) {
        ROTATION_0 -> -x to y
        ROTATION_90 -> y to x
        ROTATION_180 -> x to -y
        else -> -y to -x
    }
}
