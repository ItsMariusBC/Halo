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
import org.junit.Test

class SecondsPhysicsTest {
    private fun heapAfter(target: Float, shake: Float, seconds: Float): Float {
        val heap = GrainHeap()
        heap.follow(0f, 0f, FRAME)

        var angle = 0f
        repeat((seconds / FRAME).toInt()) { angle = heap.follow(target, shake, FRAME) }

        return angle
    }

    @Test
    fun sandHoldsUnderASmallLean() {
        assertEquals(0f, heapAfter(6f, 0f, 2f), 0f)
    }

    @Test
    fun sandSlidesAtThePaceOfGrains() {
        val early = heapAfter(90f, 0f, 0.1f)

        assert(early > 0f && early < 15f) { "slid $early° in a tenth of a second" }
    }

    @Test
    fun sandEndsUpLeaningByItsAngleOfRepose() {
        assertEquals(80f, heapAfter(90f, 0f, 4f), 0.5f)
    }

    @Test
    fun aShakeLetsTheSandFlowForASmallLean() {
        assert(heapAfter(6f, 1f, 1f) > 5f)
    }

    @Test
    fun sandSlidesTheShortWayAcrossUpright() {
        val angle = heapAfter(-60f, 0f, 0.5f)

        assert(angle > 180f) { "went the long way: $angle°" }
    }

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

    private companion object {
        const val FRAME = 1f / 60
    }
}
