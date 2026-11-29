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

class ClockGravityTest {
    private fun target(x: Float, y: Float, z: Float, previous: Float = 0f) =
        ClockGravity.target(x, y, z, ROTATION_0, previous)

    // The distance between two angles, the short way round
    private fun assertAngle(expected: Float, actual: Float) {
        val off = ((actual - expected) % 360f + 540f) % 360f - 180f

        assertEquals("angle $actual instead of $expected", 0f, off, TOLERANCE)
    }

    @Test
    fun uprightIsZero() {
        assertAngle(0f, target(0f, G, 0f))
    }

    @Test
    fun lyingInBedWithThePhoneAboveTheFaceStaysUpright() {
        // Screen facing down towards the face, top of the phone a little higher than its bottom
        assertAngle(0f, target(0f, 5f, -8.4f))
    }

    @Test
    fun whichSideFacesUpDoesNotTurnTheSeconds() {
        assertAngle(target(3f, 5f, 7.6f), target(3f, 5f, -7.6f))
    }

    @Test
    fun aTiltTurnsTheSecondsAsBefore() {
        // Upright, rolled to one side: down is a quarter turn away
        assertAngle(90f, target(G, 0f, 0f))
    }

    @Test
    fun flatOnATableGoesBackToUpright() {
        assertAngle(0f, target(0f, 0f, G, previous = 120f))
    }

    @Test
    fun flatFaceDownGoesBackToUpright() {
        assertAngle(0f, target(0f, 0f, -G, previous = 120f))
    }

    private companion object {
        const val G = 9.81f
        const val ROTATION_0 = 0
        const val TOLERANCE = 0.5f
    }

    // Follows the angle frame after frame for the given time
    private fun followFor(from: Float, to: Float, millis: Int, frameMillis: Int): Float {
        var angle = from

        repeat(millis / frameMillis) {
            angle = ClockGravity.follow(angle, to, frameMillis.toLong())
        }

        return angle
    }

    @Test
    fun followingIsSmoothNotInstant() {
        val oneFrame = ClockGravity.follow(0f, 90f, 16)

        assert(oneFrame > 0f && oneFrame < 18f) { "moved $oneFrame° in one frame" }
    }

    @Test
    fun followingCatchesUpInAThirdOfASecond() {
        assert(followFor(0f, 90f, 360, 16) > 85f)
    }

    @Test
    fun followingDoesNotDependOnTheFrameRate() {
        assertEquals(followFor(0f, 90f, 240, 16), followFor(0f, 90f, 240, 8), 1f)
    }

    @Test
    fun followingTakesTheShortWayAcrossUpright() {
        val angle = ClockGravity.follow(350f, 10f, 16)

        assert(angle > 350f) { "went the long way: $angle°" }
    }

    @Test
    fun noTimeMeansNoMove() {
        assertEquals(42f, ClockGravity.follow(42f, 90f, 0), 0f)
    }
}
