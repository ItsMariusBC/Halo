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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sign

/**
 * Balls falling and piling up in a rounded rectangle centred on the origin.
 *
 * Positions are corrected directly (no forces): after each move, balls that overlap are pushed
 * apart and balls that left the container are pushed back in. It is stable with large time
 * steps and cheap for the sixty balls of a minute.
 */
internal class BallSimulation(capacity: Int, private val damping: Float = DAMPING) {
    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    val radius = FloatArray(capacity)
    private val previousX = FloatArray(capacity)
    private val previousY = FloatArray(capacity)

    var count = 0
        private set

    private var halfWidth = 0f
    private var halfHeight = 0f
    private var corner = 0f

    fun setContainer(halfWidth: Float, halfHeight: Float, cornerRadius: Float) {
        this.halfWidth = halfWidth
        this.halfHeight = halfHeight
        this.corner = cornerRadius.coerceIn(0f, minOf(halfWidth, halfHeight))
    }

    fun add(x: Float, y: Float, radius: Float) {
        if (count == this.x.size) {
            return
        }

        this.x[count] = x
        this.y[count] = y
        this.radius[count] = radius
        count++

        contain(count - 1)
        previousX[count - 1] = this.x[count - 1]
        previousY[count - 1] = this.y[count - 1]
    }

    fun clear() {
        count = 0
    }

    /** Advances by [seconds] under an acceleration in pixels per second squared. */
    fun step(seconds: Float, accelerationX: Float, accelerationY: Float) {
        for (i in 0 until count) {
            val velocityX = (x[i] - previousX[i]) * damping
            val velocityY = (y[i] - previousY[i]) * damping

            previousX[i] = x[i]
            previousY[i] = y[i]
            x[i] += velocityX + accelerationX * seconds * seconds
            y[i] += velocityY + accelerationY * seconds * seconds
        }

        repeat(RELAXATIONS) {
            separate()

            for (i in 0 until count) {
                contain(i)
            }
        }

    }

    private fun separate() {
        for (i in 0 until count) {
            for (j in i + 1 until count) {
                val reach = radius[i] + radius[j]

                // Most pairs are far apart: rule them out before the square root
                if (abs(x[j] - x[i]) < reach && abs(y[j] - y[i]) < reach) {
                    pushApart(i, j, reach)
                }
            }
        }
    }

    private fun pushApart(first: Int, second: Int, reach: Float) {
        var deltaX = x[second] - x[first]
        val deltaY = y[second] - y[first]
        var distance = hypot(deltaX, deltaY)

        if (distance >= reach) {
            return
        }

        if (distance == 0f) {
            // Exactly on top of each other: any direction will do
            deltaX = NUDGE
            distance = NUDGE
        }

        val push = (reach - distance) / distance / 2

        x[first] -= deltaX * push
        y[first] -= deltaY * push
        x[second] += deltaX * push
        y[second] += deltaY * push
    }

    private fun contain(index: Int) {
        val innerX = halfWidth - corner
        val innerY = halfHeight - corner
        val overX = abs(x[index]) - innerX
        val overY = abs(y[index]) - innerY
        val room = max(corner - radius[index], 0f)

        if (overX > 0 && overY > 0) {
            // In a corner: stay within the arc
            val distance = hypot(overX, overY)

            if (distance > room) {
                x[index] = sign(x[index]) * (innerX + overX * room / distance)
                y[index] = sign(y[index]) * (innerY + overY * room / distance)
            }
        } else {
            x[index] = x[index].coerceIn(-innerX - room, innerX + room)
            y[index] = y[index].coerceIn(-innerY - room, innerY + room)
        }
    }

    private companion object {
        // Share of its speed a ball keeps from one step to the next, unless told otherwise
        const val DAMPING = 0.985f
        const val RELAXATIONS = 6
        const val NUDGE = 0.01f
    }
}
