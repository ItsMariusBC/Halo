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

package com.clyse.halo.blocks.music

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The expected colours come from running `lib/palette.ts` of iLoveMusic on the same images,
 * so the port gives what the site gives.
 */
class CoverPaletteTest {
    private fun image(pixel: (Int, Int) -> IntArray): IntArray = IntArray(N * N) { i ->
        val channels = pixel(i % N, i / N)

        (channels[3] shl 24) or (channels[0] shl 16) or (channels[1] shl 8) or channels[2]
    }

    private fun assertColours(expected: String, pixels: IntArray) {
        val actual = CoverPalette.fromPixels(pixels).joinToString(",") { "#%06x".format(it) }

        assertEquals(expected, actual)
    }

    @Test
    fun solidRed() = assertColours("#b85c00,#cc0000,#220b0b", image { _, _ -> intArrayOf(255, 0, 0, 255) })

    @Test
    fun twoHalves() = assertColours(
        "#c8283c,#1e5ac8,#0b1422",
        image { x, _ -> if (x < 24) intArrayOf(200, 40, 60, 255) else intArrayOf(30, 90, 200, 255) }
    )

    @Test
    fun verticalGradient() = assertColours(
        "#63552c,#796424,#221d0b",
        image { _, y -> intArrayOf(20 + 220 * y / 47, 20 + 180 * y / 47, 20 + 60 * y / 47, 255) }
    )

    @Test
    fun grey() = assertColours("#7a7a7a,#666666,#171717", image { _, _ -> intArrayOf(128, 128, 128, 255) })

    @Test
    fun transparentGivesTheDefault() =
        assertColours("#606080,#8d7dca,#212121", image { _, _ -> intArrayOf(10, 200, 30, 0) })

    @Test
    fun darkWithABrightPatch() = assertColours(
        "#7e7e44,#875e03,#221b0b",
        image { x, y ->
            when {
                x > 30 && y > 30 -> intArrayOf(250, 180, 20, 255)
                (x + y) % 2 == 0 -> intArrayOf(8, 8, 10, 255)
                else -> intArrayOf(245, 245, 240, 255)
            }
        }
    )

    @Test
    fun noise() {
        var seed = 12345L
        fun next(): Int {
            seed = seed * 16807 % 2147483647

            return (seed % 256).toInt()
        }
        val pixels = List(N * N) { intArrayOf(next(), next(), next(), 255) }

        assertColours("#ef1b06,#026e72,#0b2222", image { x, y -> pixels[y * N + x] })
    }

    private companion object {
        const val N = 48
    }
}
