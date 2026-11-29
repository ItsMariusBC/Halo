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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SandGeometryTest {
    // A 10 by 10 square whose corner is the origin, y pointing down as on screen
    private val square = floatArrayOf(0f, 0f, 10f, 0f, 10f, 10f, 0f, 10f)

    @Test
    fun areaOfASquare() {
        assertEquals(100f, Polygons.area(square, 4), TOLERANCE)
    }

    @Test
    fun clipKeepsTheSideTheNormalPointsTo() {
        val kept = FloatArray(12)
        val count = Polygons.clip(square, 4, 0f, 7f, 0f, 1f, kept)

        assertEquals(30f, Polygons.area(kept, count), TOLERANCE)
        for (i in 0 until count) {
            assertTrue(kept[2 * i + 1] >= 7f - TOLERANCE)
        }
    }

    @Test
    fun clipOutsideThePolygonKeepsNothing() {
        assertEquals(0, Polygons.clip(square, 4, 0f, 20f, 0f, 1f, FloatArray(12)))
    }

    @Test
    fun levelSandFillsTheWantedShare() {
        val pile = SandPile(4)

        pile.settle(square, 4, 5f, 0f, 0f, 1f, slope = 0f, fraction = 0.25f)

        assertEquals(25f, Polygons.area(pile.points, pile.count), TOLERANCE)
        assertEquals(7.5f, pile.apexY, TOLERANCE)
    }

    @Test
    fun aHeapFillsTheWantedShareAtEveryStage() {
        val pile = SandPile(4)

        for (percent in 0..100 step 5) {
            pile.settle(square, 4, 5f, 0f, 0f, 1f, slope = 0.5f, fraction = percent / 100f)

            assertEquals(percent.toFloat(), Polygons.area(pile.points, pile.count), TOLERANCE)
        }
    }

    @Test
    fun aHeapPeaksUnderTheSource() {
        val pile = SandPile(4)

        pile.settle(square, 4, 5f, 0f, 0f, 1f, slope = 0.5f, fraction = 0.3f)

        var top = Float.MAX_VALUE
        for (i in 0 until pile.count) {
            top = minOf(top, pile.points[2 * i + 1])
        }

        assertEquals(5f, pile.apexX, TOLERANCE)
        assertEquals(pile.apexY, top, TOLERANCE)
        assertTrue(pile.depth > 0)
    }

    @Test
    fun sandFollowsGravity() {
        val pile = SandPile(4)

        // Gravity towards the left edge, as when the phone lies on its side
        pile.settle(square, 4, 5f, 5f, -1f, 0f, slope = 0f, fraction = 0.4f)

        assertEquals(40f, Polygons.area(pile.points, pile.count), TOLERANCE)
        for (i in 0 until pile.count) {
            assertTrue(pile.points[2 * i] <= 4f + TOLERANCE)
        }
    }

    private companion object {
        const val TOLERANCE = 0.05f
    }
}
