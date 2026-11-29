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

import kotlin.math.abs
import kotlin.math.hypot

/** Polygons stored as `x0, y0, x1, y1...` in arrays that are reused from frame to frame. */
internal object Polygons {
    fun area(points: FloatArray, count: Int): Float {
        var doubled = 0f

        for (i in 0 until count) {
            val next = (i + 1) % count

            doubled += points[2 * i] * points[2 * next + 1] - points[2 * next] * points[2 * i + 1]
        }

        return abs(doubled) / 2
    }

    /**
     * Keeps the part of a polygon on the side of a line its normal points to.
     *
     * @param target receives the result; needs room for two more points than [source] has.
     * @return the number of points written to [target].
     */
    @Suppress("LongParameterList")
    fun clip(
        source: FloatArray,
        count: Int,
        originX: Float,
        originY: Float,
        normalX: Float,
        normalY: Float,
        target: FloatArray
    ): Int {
        if (count == 0) {
            return 0
        }

        var size = 0
        var fromX = source[2 * count - 2]
        var fromY = source[2 * count - 1]
        var fromSide = (fromX - originX) * normalX + (fromY - originY) * normalY

        for (i in 0 until count) {
            val toX = source[2 * i]
            val toY = source[2 * i + 1]
            val toSide = (toX - originX) * normalX + (toY - originY) * normalY

            if ((fromSide >= 0) != (toSide >= 0)) {
                val crossing = fromSide / (fromSide - toSide)

                target[2 * size] = fromX + (toX - fromX) * crossing
                target[2 * size + 1] = fromY + (toY - fromY) * crossing
                size++
            }

            if (toSide >= 0) {
                target[2 * size] = toX
                target[2 * size + 1] = toY
                size++
            }

            fromX = toX
            fromY = toY
            fromSide = toSide
        }

        return size
    }
}

/**
 * The part of a convex container that sand poured from one point fills.
 *
 * The pile is a wedge under an apex that sits below the source, in the direction of gravity:
 * its two faces lean by the angle of repose, and its depth is searched so the pile takes the
 * wanted share of the container.
 *
 * @param capacity the largest number of points a container will have.
 */
internal class SandPile(capacity: Int) {
    // Each of the two cuts can add one point
    val points = FloatArray(2 * (capacity + 2))
    private val scratch = FloatArray(2 * (capacity + 2))

    var count = 0
        private set

    /** Distance from the source to the top of the pile; negative once the source is buried. */
    var depth = 0f
        private set
    var apexX = 0f
        private set
    var apexY = 0f
        private set

    /**
     * @param gravityX unit vector of gravity, with [gravityY].
     * @param slope tangent of the angle of repose; 0 gives a level surface.
     * @param fraction share of the container to fill, from 0 to 1.
     */
    @Suppress("LongParameterList")
    fun settle(
        container: FloatArray,
        containerCount: Int,
        sourceX: Float,
        sourceY: Float,
        gravityX: Float,
        gravityY: Float,
        slope: Float,
        fraction: Float
    ) {
        val wanted = Polygons.area(container, containerCount) * fraction.coerceIn(0f, 1f)

        var reach = 0f
        for (i in 0 until containerCount) {
            reach = maxOf(reach, hypot(container[2 * i] - sourceX, container[2 * i + 1] - sourceY))
        }
        reach *= 1 + slope

        // The deeper the apex, the smaller the pile
        var shallow = -reach
        var deep = reach

        repeat(SEARCH_STEPS) {
            val middle = (shallow + deep) / 2

            cut(container, containerCount, sourceX, sourceY, gravityX, gravityY, slope, middle)

            if (Polygons.area(points, count) > wanted) {
                shallow = middle
            } else {
                deep = middle
            }
        }

        cut(container, containerCount, sourceX, sourceY, gravityX, gravityY, slope, (shallow + deep) / 2)
    }

    @Suppress("LongParameterList")
    private fun cut(
        container: FloatArray,
        containerCount: Int,
        sourceX: Float,
        sourceY: Float,
        gravityX: Float,
        gravityY: Float,
        slope: Float,
        depth: Float
    ) {
        this.depth = depth
        apexX = sourceX + gravityX * depth
        apexY = sourceY + gravityY * depth

        // Across gravity
        val sideX = -gravityY * slope
        val sideY = gravityX * slope

        val kept = Polygons.clip(
            container, containerCount, apexX, apexY, gravityX + sideX, gravityY + sideY, scratch
        )

        count = Polygons.clip(scratch, kept, apexX, apexY, gravityX - sideX, gravityY - sideY, points)
    }

    private companion object {
        // Halving the range this many times places the surface well within a pixel
        const val SEARCH_STEPS = 16
    }
}
