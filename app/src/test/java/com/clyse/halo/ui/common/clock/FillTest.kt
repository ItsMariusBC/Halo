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

class FillTest {
    private fun frameAt(seconds: Float) = SecondsFrame().apply { progress = seconds / 60f }

    @Test
    fun emptyWhenTheMinuteStarts() {
        assertEquals(0f, frameAt(0f).filled, 0f)
    }

    @Test
    fun fullForTheLastSecond() {
        assertEquals(1f, frameAt(59f).filled, 0.0001f)
        assertEquals(1f, frameAt(59.9f).filled, 0f)
    }

    @Test
    fun fillsEvenlyInBetween() {
        assertEquals(0.5f, frameAt(29.5f).filled, 0.0001f)
    }

    @Test
    fun anEmptyShareLeavesTheWaterBelowThePill() {
        assertEquals(50f, PillArea.levelFor(0f, 100f, 100f, 10f, 0f), 0.5f)
    }

    @Test
    fun aFullShareTakesTheWaterAboveThePill() {
        assertEquals(-50f, PillArea.levelFor(1f, 100f, 100f, 10f, 0f), 0.5f)
    }

    @Test
    fun halfFullIsHalfwayUprightWhateverTheShape() {
        assertEquals(0f, PillArea.levelFor(0.5f, 160f, 100f, 20f, 0f), 0.5f)
    }

    @Test
    fun aQuarterFullIsAQuarterOfTheAreaWhenTilted() {
        val level = PillArea.levelFor(0.25f, 160f, 100f, 20f, 30f)

        assertEquals(0.25f, PillArea.shareBelow(level, 160f, 100f, 20f, 30f), 0.01f)
    }
}
