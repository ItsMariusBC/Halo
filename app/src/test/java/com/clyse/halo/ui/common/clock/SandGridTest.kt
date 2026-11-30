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

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class SandGridTest {
    private fun grid(width: Int = 20, height: Int = 20) = SandGrid(width, height, Random(1)).apply {
        shape { _, _ -> true }
    }

    private fun SandGrid.at(x: Int, y: Int) = cells[y * width + x]

    @Test
    fun aGrainFallsToTheBottom() {
        val grid = grid()
        grid.add(10, 0)

        repeat(40) { grid.step(0f, 1f) }

        assertEquals(SandGrid.GRAIN, grid.at(10, 19))
    }

    @Test
    fun grainsPourIntoAHeapWiderThanTall() {
        val grid = grid(40, 20)

        repeat(120) {
            grid.add(20, 0)
            repeat(3) { grid.step(0f, 1f) }
        }
        repeat(200) { grid.step(0f, 1f) }

        var top = 20
        var left = 40
        var right = -1
        for (y in 0 until 20) {
            for (x in 0 until 40) {
                if (grid.at(x, y) == SandGrid.GRAIN) {
                    top = minOf(top, y)
                    left = minOf(left, x)
                    right = maxOf(right, x)
                }
            }
        }

        assert(right - left > 2 * (19 - top)) { "heap $left..$right wide, top at $top" }
    }

    @Test
    fun tiltingSendsTheSandToTheLowSide() {
        val grid = grid()
        grid.fill(60, 0f, 1f)

        repeat(80) { grid.step(1f, 0f) }

        var rightHalf = 0
        for (y in 0 until 20) {
            for (x in 10 until 20) {
                if (grid.at(x, y) == SandGrid.GRAIN) rightHalf++
            }
        }

        assertEquals(60, rightHalf)
    }

    @Test
    fun noGrainIsLostOrMadeUp() {
        val grid = grid()
        grid.fill(150, 0f, 1f)

        repeat(100) { grid.step(-0.7f, 0.3f, agitation = 0.2f) }

        assertEquals(150, grid.cells.count { it == SandGrid.GRAIN })
    }

    @Test
    fun wallsHoldTheSand() {
        val grid = SandGrid(20, 20, Random(2)).apply { shape { x, _ -> x < 10 } }
        grid.fill(50, 1f, 0f)

        repeat(50) { grid.step(1f, 0f) }

        for (y in 0 until 20) {
            for (x in 10 until 20) {
                assertEquals(SandGrid.WALL, grid.at(x, y))
            }
        }
    }

    @Test
    fun theGateMetersTheSand() {
        val grid = grid()
        grid.fill(80, 0f, -1f)
        grid.gate(10, 5)

        repeat(100) { grid.step(0f, 1f) }

        assertEquals(5, grid.grainsBelow(10))
    }

    @Test
    fun turningOverMirrorsTheContents() {
        val grid = grid()
        grid.add(2, 3)

        grid.turnOver()

        assertEquals(SandGrid.GRAIN, grid.at(17, 16))
    }

    @Test
    fun pouringSpreadsAlongTheTopOnceTheMiddleIsTaken() {
        val grid = grid(10, 3)

        repeat(30) {
            grid.pour(0f, 1f)
            repeat(10) { grid.step(0f, 1f) }
        }

        assertEquals(30, grid.grains)
    }

    @Test
    fun takingRemovesTheGrainsAtTheTopFirst() {
        val grid = grid(4, 4)
        grid.fill(8, 0f, 1f)

        grid.take(4, 0f, 1f) { _, _ -> true }

        assertEquals(4, grid.grains)
        assertEquals(4, grid.grainsBelow(2))
    }
}
