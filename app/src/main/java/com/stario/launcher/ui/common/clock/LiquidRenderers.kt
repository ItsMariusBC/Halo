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
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.withSave
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Water that rises as the minute goes by. Its surface is carried by the pull like a weight on a
 * spring: it follows a tilt with a little lag, sloshes past level and settles.
 */
internal open class LiquidRenderer : SecondsRenderer() {
    private val fill = RectF()
    private val water = Slosh()
    private var lastFrame = 0L

    /** The tilt of the surface this frame, as a rotation in degrees. */
    protected var surfaceAngle = 0f
        private set

    override fun draw(canvas: Canvas, frame: SecondsFrame) {
        val diagonal = hypot(frame.bounds.width(), frame.bounds.height())
        val radius = diagonal / 2

        drawPill(canvas, frame)

        val elapsed = (frame.uptimeMillis - lastFrame).coerceIn(0, MAX_FRAME_MILLIS)
        val seconds = if (lastFrame == 0L) 0f else elapsed / MILLIS
        lastFrame = frame.uptimeMillis
        surfaceAngle = water.follow(frame.feltAngle, seconds)

        canvas.withSave {
            clipToInside(this, frame)
            translate(frame.bounds.centerX(), frame.bounds.centerY())
            rotate(surfaceAngle)
            drawLiquid(this, frame, radius, radius - diagonal * frame.progress)
        }
    }

    /**
     * Draws in a frame where gravity points down and the centre of the pill is the origin.
     *
     * @param radius distance from the centre beyond which nothing is visible.
     * @param level height of the surface.
     */
    protected open fun drawLiquid(canvas: Canvas, frame: SecondsFrame, radius: Float, level: Float) {
        fill.set(-radius, level, radius, radius + OVERDRAW)
        canvas.drawRect(fill, frame.foreground)
    }

    protected companion object {
        const val OVERDRAW = 100f
        const val MILLIS = 1000f
        const val MAX_FRAME_MILLIS = 100L
    }
}

/** The liquid with a rippling surface, which gets rougher when the phone moves. */
internal class WaveRenderer : LiquidRenderer() {
    private val surface = Path()
    private var lastAngle = Float.NaN
    private var lastUptime = 0L
    private var slosh = 0f

    override fun drawLiquid(canvas: Canvas, frame: SecondsFrame, radius: Float, level: Float) {
        updateSlosh(frame)

        val amplitude = frame.bounds.height() * (REST_AMPLITUDE + SLOSH_AMPLITUDE * slosh) *
                min(1f, frame.progress * FADE_IN)
        val wavelength = frame.bounds.width() * WAVELENGTH
        val step = wavelength / STEPS_PER_WAVE
        val phase = (frame.uptimeMillis % PERIOD_MILLIS) / PERIOD_MILLIS.toFloat() * TURN

        surface.rewind()

        var x = -radius
        surface.moveTo(x, level + amplitude * sin(x / wavelength * TURN + phase))
        while (x < radius) {
            x += step
            surface.lineTo(x, level + amplitude * sin(x / wavelength * TURN + phase))
        }

        surface.lineTo(x, radius + OVERDRAW)
        surface.lineTo(-radius, radius + OVERDRAW)
        surface.close()

        canvas.drawPath(surface, frame.foreground)
    }

    private fun updateSlosh(frame: SecondsFrame) {
        val seconds = (frame.uptimeMillis - lastUptime).coerceIn(0, MAX_FRAME_MILLIS) / MILLIS

        if (!lastAngle.isNaN()) {
            // Shortest way round from the last angle to this one
            val turned = abs((surfaceAngle - lastAngle + WRAP_OFFSET) % FULL_TURN_DEGREES - FULL_TURN_DEGREES / 2)

            slosh = min(1f, slosh + turned * SLOSH_PER_DEGREE)
        }

        slosh *= exp(-seconds * SLOSH_DECAY)
        lastAngle = surfaceAngle
        lastUptime = frame.uptimeMillis
    }

    private companion object {
        const val TURN = (2 * Math.PI).toFloat()
        const val FULL_TURN_DEGREES = 360f
        const val WRAP_OFFSET = 540f

        // Heights are shares of the height of the pill, lengths shares of its width
        const val REST_AMPLITUDE = 0.025f
        const val SLOSH_AMPLITUDE = 0.09f
        const val WAVELENGTH = 0.8f
        const val STEPS_PER_WAVE = 16
        const val PERIOD_MILLIS = 2400L

        // The waves grow from nothing over the first twentieth of the minute
        const val FADE_IN = 20f
        const val SLOSH_PER_DEGREE = 0.06f
        const val SLOSH_DECAY = 1.6f
    }
}
