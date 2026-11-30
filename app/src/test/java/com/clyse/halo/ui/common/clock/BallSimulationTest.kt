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
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class BallSimulationTest {
    private fun filled(balls: Int): BallSimulation {
        val simulation = BallSimulation(SECONDS)
        simulation.setContainer(HALF_WIDTH, HALF_HEIGHT, CORNER)

        repeat(balls) { index ->
            // Never exactly above the previous one, or the balls stack into a single column
            simulation.add((index % SPREAD - SPREAD / 2) * RADIUS / 2, -HALF_HEIGHT, RADIUS)
            repeat(STEPS_PER_SECOND / 2) { simulation.step(STEP, 0f, GRAVITY) }
        }

        return simulation
    }

    @Test
    fun aBallFallsToTheFloor() {
        val simulation = filled(1)

        repeat(2 * STEPS_PER_SECOND) { simulation.step(STEP, 0f, GRAVITY) }

        assertEquals(HALF_HEIGHT - RADIUS, simulation.y[0], TOLERANCE)
    }

    @Test
    fun aFullMinuteStaysInsideTheContainer() {
        val simulation = filled(SECONDS)

        assertEquals(SECONDS, simulation.count)
        for (i in 0 until simulation.count) {
            assertTrue(abs(simulation.x[i]) <= HALF_WIDTH - RADIUS + TOLERANCE)
            assertTrue(abs(simulation.y[i]) <= HALF_HEIGHT - RADIUS + TOLERANCE)
        }
    }

    @Test
    fun ballsDoNotSinkIntoEachOther() {
        val simulation = filled(SECONDS)

        repeat(2 * STEPS_PER_SECOND) { simulation.step(STEP, 0f, GRAVITY) }

        for (i in 0 until simulation.count) {
            for (j in i + 1 until simulation.count) {
                val distance = hypot(simulation.x[i] - simulation.x[j], simulation.y[i] - simulation.y[j])

                assertTrue("balls $i and $j overlap: $distance", distance > 2 * RADIUS * (1 - MAX_OVERLAP))
            }
        }
    }

    @Test
    fun aPileComesToRest() {
        val simulation = filled(SECONDS)

        repeat(3 * STEPS_PER_SECOND) { simulation.step(STEP, 0f, GRAVITY) }

        val x = simulation.x.copyOf()
        val y = simulation.y.copyOf()
        repeat(STEPS_PER_SECOND) { simulation.step(STEP, 0f, GRAVITY) }

        for (i in 0 until simulation.count) {
            assertTrue(hypot(simulation.x[i] - x[i], simulation.y[i] - y[i]) < RADIUS * MAX_DRIFT)
        }
    }

    @Test
    fun thePileMovesWhenGravityTurns() {
        val simulation = filled(SECONDS / 2)

        repeat(3 * STEPS_PER_SECOND) { simulation.step(STEP, -GRAVITY, 0f) }

        val average = simulation.x.take(simulation.count).average()
        assertTrue("average x is $average", average < -HALF_WIDTH / 4)
    }

    private companion object {
        const val SECONDS = 60
        const val SPREAD = 7
        const val HALF_WIDTH = 110f
        const val HALF_HEIGHT = 95f
        const val CORNER = 37f
        const val RADIUS = 11.5f
        const val GRAVITY = 1300f
        const val STEPS_PER_SECOND = 120
        const val STEP = 1f / STEPS_PER_SECOND
        const val TOLERANCE = 0.5f
        const val MAX_OVERLAP = 0.15f
        const val MAX_DRIFT = 0.25f
    }
}
