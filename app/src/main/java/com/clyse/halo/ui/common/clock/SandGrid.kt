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

import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Grains of sand on a grid, as in falling-sand games: each grain falls one cell at a time where
 * gravity pulls, and slides down a diagonal when the cell below is taken, so heaps, slopes and
 * avalanches come out on their own.
 *
 * Gravity can pull any way: a grain falls towards one of its eight neighbours, picked at random
 * between the two closest to the pull so that, on average, it follows the pull exactly.
 */
internal class SandGrid(val width: Int, val height: Int, private val random: Random = Random.Default) {
    /** What each cell holds: [EMPTY], [WALL] or [GRAIN], row after row. */
    val cells = ByteArray(width * height)

    /** The shade each grain was given, from 0 to 255; it travels with the grain. */
    val shades = ByteArray(width * height)

    var grains = 0
        private set

    // Cells a grain may not cross into the lower part while it has no permit; see [gate]
    private var gateRow = -1
    private var permits = Int.MAX_VALUE

    private var order = IntArray(0)
    private var orderAngle = Float.NaN

    // Keys and cells packed together, sorted as one primitive array: no boxing, no garbage
    private var sortBuffer = LongArray(0)

    /** Walls every cell for which [inside] is false, and empties the others. */
    fun shape(inside: (x: Int, y: Int) -> Boolean) {
        for (y in 0 until height) {
            for (x in 0 until width) {
                cells[y * width + x] = if (inside(x, y)) EMPTY else WALL
            }
        }

        grains = 0
        orderAngle = Float.NaN
    }

    /** Empties every cell that is not a wall. */
    fun clear() {
        for (i in cells.indices) {
            if (cells[i] == GRAIN) {
                cells[i] = EMPTY
            }
        }

        grains = 0
    }

    /**
     * Lets only [count] more grains move down from above [row] to it or below, as the neck of an
     * hourglass meters the sand. A negative row lifts the limit.
     */
    fun gate(row: Int, count: Int) {
        gateRow = row
        permits = count
    }

    /** @return whether the grain fit: the cell has to be empty. */
    fun add(x: Int, y: Int, shade: Int = random.nextInt(SHADES)): Boolean {
        val index = y * width + x
        val fits = x in 0 until width && y in 0 until height && cells[index] == EMPTY

        if (fits) {
            cells[index] = GRAIN
            shades[index] = shade.toByte()
            grains++
        }

        return fits
    }

    /**
     * Pours [count] grains at once where [where] allows, as if they had long settled under a
     * pull of ([gravityX], [gravityY]): the cells furthest along the pull fill first.
     */
    fun fill(count: Int, gravityX: Float, gravityY: Float, where: (x: Int, y: Int) -> Boolean = { _, _ -> true }) {
        sortFor(gravityX, gravityY)

        var left = count
        for (index in order) {
            if (left <= 0) {
                break
            }

            if (cells[index] == EMPTY && where(index % width, index / width)) {
                add(index % width, index / width)
                left--
            }
        }
    }

    /**
     * Lets one grain in through the top edge, as close to its middle as there is room, or into
     * the deepest free cell when the top is taken.
     */
    fun pour(gravityX: Float, gravityY: Float) {
        val middle = width / 2
        var column = -1

        for (offset in 0 until width) {
            val left = middle - (offset + 1) / 2 * (if (offset % 2 == 0) 1 else -1)

            if (left in 0 until width && cells[left] == EMPTY) {
                column = left
                break
            }
        }

        if (column < 0 || !add(column, 0)) {
            fill(1, gravityX, gravityY)
        }
    }

    /** Removes [count] grains where [where] allows, the ones furthest against the pull first. */
    fun take(count: Int, gravityX: Float, gravityY: Float, where: (x: Int, y: Int) -> Boolean) {
        sortFor(gravityX, gravityY)

        var left = count
        for (i in order.indices.reversed()) {
            val index = order[i]

            if (left > 0 && cells[index] == GRAIN && where(index % width, index / width)) {
                cells[index] = EMPTY
                grains--
                left--
            }
        }
    }

    /** Turns the contents over, as the glass of an hourglass is turned. */
    fun turnOver() {
        cells.reverse()
        shades.reverse()
    }

    /** @return how many grains lie in rows from [fromRow] down. */
    fun grainsBelow(fromRow: Int): Int {
        var count = 0

        for (i in fromRow.coerceAtLeast(0) * width until cells.size) {
            if (cells[i] == GRAIN) {
                count++
            }
        }

        return count
    }

    /**
     * Moves every grain by at most one cell.
     *
     * @param gravityX pull along the rows, with [gravityY] down the columns; any length.
     * @param agitation chance for a grain to be knocked to a free neighbour, as by a shake.
     */
    fun step(gravityX: Float, gravityY: Float, agitation: Float = 0f) {
        sortFor(gravityX, gravityY)

        // Eighths of a turn from the x axis, y down
        val heading = (atan2(gravityY, gravityX) / EIGHTH + DIRECTIONS) % DIRECTIONS
        val lower = floor(heading).toInt()
        val towardsUpper = heading - lower

        for (index in order) {
            if (cells[index] == GRAIN) {
                moveGrain(index, lower, towardsUpper, agitation)
            }
        }
    }

    private fun moveGrain(index: Int, lower: Int, towardsUpper: Float, agitation: Float) {
        val knocked = agitation > 0f && random.nextFloat() < agitation && move(index, random.nextInt(DIRECTIONS))
        val fall = if (random.nextFloat() < towardsUpper) (lower + 1) % DIRECTIONS else lower

        if (!knocked && !move(index, fall) && random.nextFloat() < SLIDE) {
            // Blocked: the grain slides down one side or the other of what holds it
            val side = if (random.nextBoolean()) 1 else DIRECTIONS - 1

            if (!move(index, (fall + side) % DIRECTIONS)) {
                move(index, (fall + DIRECTIONS - side) % DIRECTIONS)
            }
        }
    }

    private fun move(from: Int, direction: Int): Boolean {
        val x = from % width + STEP_X[direction]
        val y = from / width + STEP_Y[direction]
        val to = y * width + x
        val crossing = gateRow >= 0 && from / width < gateRow && y >= gateRow
        val free = x in 0 until width && y in 0 until height && cells[to] == EMPTY &&
            (!crossing || permits > 0)

        if (free) {
            if (crossing) {
                permits--
            }

            cells[to] = GRAIN
            shades[to] = shades[from]
            cells[from] = EMPTY
        }

        return free
    }

    // Grains furthest along the pull move first, so the ones behind find room
    private fun sortFor(gravityX: Float, gravityY: Float) {
        val angle = (atan2(gravityY, gravityX) / ORDER_STEP).roundToInt() * ORDER_STEP
        if (angle == orderAngle && order.size == cells.size) {
            return
        }

        val pullX = kotlin.math.cos(angle)
        val pullY = kotlin.math.sin(angle)

        if (sortBuffer.size != cells.size) {
            sortBuffer = LongArray(cells.size)
            order = IntArray(cells.size)
        }

        // The key is negated so the ascending sort puts the furthest along the pull first; the
        // cell index rides in the low bits and keeps equal keys in index order
        for (index in cells.indices) {
            val key = -((index % width) * pullX + (index / width) * pullY)
            sortBuffer[index] = (sortableBits(key).toLong() shl Int.SIZE_BITS) or index.toLong()
        }
        sortBuffer.sort()

        for (i in order.indices) {
            order[i] = sortBuffer[i].toInt()
        }
        orderAngle = angle
    }

    // A float as an int whose signed order is the order of the floats
    private fun sortableBits(value: Float): Int {
        val bits = value.toRawBits()

        return if (bits < 0) bits xor Int.MAX_VALUE else bits
    }

    companion object {
        const val EMPTY: Byte = 0
        const val WALL: Byte = 1
        const val GRAIN: Byte = 2
        const val SHADES = 256

        private const val DIRECTIONS = 8
        private const val EIGHTH = (Math.PI / 4).toFloat()

        // The order is worked out again when the pull turns by more than this (radians)
        private const val ORDER_STEP = 0.05f

        // Chance for a blocked grain to slide; below 1, slopes hold a little steeper than 45°
        private const val SLIDE = 0.85f

        // The eight neighbours, an eighth of a turn apart from the x axis, y down
        private val STEP_X = intArrayOf(1, 1, 0, -1, -1, -1, 0, 1)
        private val STEP_Y = intArrayOf(0, 1, 1, 1, 0, -1, -1, -1)
    }
}
