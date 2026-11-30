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

class SecondsPhysicsTest {
    @Test
    fun waterOvershootsThenLiesLevel() {
        val water = Slosh()
        water.follow(0f, FRAME)

        var highest = 0f
        var angle = 0f
        repeat((2.5f / FRAME).toInt()) {
            angle = water.follow(30f, FRAME)
            highest = maxOf(highest, angle)
        }

        assert(highest > 31f) { "no slosh: at most $highest°" }
        assertEquals(30f, angle, 0.5f)
    }

    @Test
    fun waterDoesNotDependOnTheFrameRate() {
        val slow = Slosh().apply { follow(0f, 0f) }
        val fast = Slosh().apply { follow(0f, 0f) }

        repeat(30) { slow.follow(40f, 1f / 60) }
        repeat(60) { fast.follow(40f, 1f / 120) }

        assertEquals(slow.angle, fast.angle, 0.5f)
    }

    @Test
    fun stillWaterStaysFlat() {
        val surface = WaterSurface()

        repeat(60) { surface.step(FRAME) }

        assertEquals(0f, surface.heights.maxOf { kotlin.math.abs(it) }, 0f)
    }

    @Test
    fun aPushRunsAlongTheSurface() {
        val surface = WaterSurface()
        surface.push(0, 1f)

        repeat(12) { surface.step(FRAME) }

        assert(kotlin.math.abs(surface.heights[6]) > 0.0005f) { "the wave did not travel" }
    }

    @Test
    fun wavesDieOut() {
        val surface = WaterSurface()
        surface.tilt(2f)

        repeat((4f / FRAME).toInt()) { surface.step(FRAME) }

        assert(surface.heights.maxOf { kotlin.math.abs(it) } < 0.002f)
    }

    @Test
    fun tiltingRaisesOneSide() {
        val surface = WaterSurface()
        surface.tilt(1f)

        repeat(3) { surface.step(FRAME) }

        assert(surface.heightAt(1f) > 0f && surface.heightAt(0f) < 0f)
    }

    private companion object {
        const val FRAME = 1f / 60
    }
}
