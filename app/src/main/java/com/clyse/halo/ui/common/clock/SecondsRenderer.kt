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
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** What a [SecondsRenderer] needs to draw one frame. One instance is reused for every frame. */
class SecondsFrame {
    /** The pill next to the minutes. */
    val bounds = RectF()
    var cornerRadius = 0f

    /** Share of the current minute that has passed, from 0 to 1. */
    var progress = 0f

    /**
     * How full the seconds should be: 0 when the minute starts, rising evenly to 1 a second
     * before it ends, so the last second shows them full and what moves has time to settle.
     */
    val filled: Float
        get() = (progress * SECONDS_IN_MINUTE / (SECONDS_IN_MINUTE - 1)).coerceIn(0f, 1f)

    /** Where "down" is on screen, as a rotation in degrees: 0 when the phone is upright. */
    var gravityAngle = 0f
    var uptimeMillis = 0L

    lateinit var background: Paint
    lateinit var foreground: Paint

    /**
     * The push of a shake, in view coordinates and units of gravity: the contents are thrown
     * the other way the phone moves. Zero while the phone is held still.
     */
    var shakeX = 0f
    var shakeY = 0f

    /** Unit vector of gravity, in view coordinates. */
    val gravityX: Float
        get() = -sin(Math.toRadians(gravityAngle.toDouble())).toFloat()
    val gravityY: Float
        get() = cos(Math.toRadians(gravityAngle.toDouble())).toFloat()

    /** Where the contents are pulled, gravity and shake together, as a rotation in degrees. */
    val feltAngle: Float
        get() = Math.toDegrees(atan2(-(gravityX + shakeX), gravityY + shakeY).toDouble()).toFloat()

    /** Unit vector of the pull the contents feel, in view coordinates. */
    val feltX: Float
        get() = -sin(Math.toRadians(feltAngle.toDouble())).toFloat()
    val feltY: Float
        get() = cos(Math.toRadians(feltAngle.toDouble())).toFloat()
}

/**
 * Draws the seconds of the home screen clock. A renderer keeps the state of its animation,
 * so each view needs its own.
 */
abstract class SecondsRenderer {
    private val inside = Path()

    abstract fun draw(canvas: Canvas, frame: SecondsFrame)

    protected fun drawPill(canvas: Canvas, frame: SecondsFrame) {
        canvas.drawRoundRect(frame.bounds, frame.cornerRadius, frame.cornerRadius, frame.background)
    }

    /** Margin between the edge of the pill and what moves inside it. */
    protected fun inset(frame: SecondsFrame): Float = frame.cornerRadius / INSET_DIVISOR

    protected fun clipToInside(canvas: Canvas, frame: SecondsFrame) {
        val inset = inset(frame)
        val radius = frame.cornerRadius - inset

        inside.rewind()
        inside.addRoundRect(
            frame.bounds.left + inset,
            frame.bounds.top + inset,
            frame.bounds.right - inset,
            frame.bounds.bottom - inset,
            radius,
            radius,
            Path.Direction.CW
        )

        canvas.clipPath(inside)
    }

    private companion object {
        const val INSET_DIVISOR = 3f
    }
}

private const val SECONDS_IN_MINUTE = 60f
