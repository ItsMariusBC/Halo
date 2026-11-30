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

class MorphMotionTest {
    private val flight = Flight(10f, 200f, 120f, 40f, delay = 0.2f, travel = 0.5f, seed = 0.3f)
    private val out = FloatArray(2)

    @Test
    fun everyMatterLeavesFromItsStart() {
        for (style in SecondsStyle.entries) {
            MorphMotion.place(style, flight, 0.1f, 60f, 100f, out)

            assertEquals("$style x", 10f, out[0], 0.01f)
            assertEquals("$style y", 200f, out[1], 0.01f)
        }
    }

    @Test
    fun everyMatterLandsOnItsTarget() {
        for (style in SecondsStyle.entries) {
            MorphMotion.place(style, flight, 0.7f, 60f, 100f, out)

            assertEquals("$style x", 120f, out[0], 0.01f)
            assertEquals("$style y", 40f, out[1], 0.01f)
        }
    }

    @Test
    fun grainsAreThrownAboveTheStraightLine() {
        MorphMotion.place(SecondsStyle.SAND, flight, 0.45f, 0f, 0f, out)

        assert(out[1] < 120f) { "grain at ${out[1]}, not above the middle of its way" }
    }

    @Test
    fun aPieceLandsOnTime() {
        assert(!flight.landed(0.69f))
        assert(flight.landed(0.7f))
    }

    @Test
    fun easingsGoFromStartToEnd() {
        for (ease in listOf(MorphMotion::smooth, MorphMotion::easeOut, MorphMotion::backOut)) {
            assertEquals(0f, ease(0f), 0.0001f)
            assertEquals(1f, ease(1f), 0.0001f)
        }
    }
}
