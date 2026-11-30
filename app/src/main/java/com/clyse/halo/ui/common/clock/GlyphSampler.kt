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

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

/** Picks points inside a shape, such as the outline of digits, to aim the matter of a morph at. */
internal object GlyphSampler {
    // The shape is drawn this many pixels across at most to find out where it is filled
    private const val RESOLUTION = 160f
    private const val OPAQUE = 128
    private const val HALF = 0.5f

    // Points at least this share of the even spacing apart, where the shape allows
    private const val SPREAD = 0.8f

    /**
     * @return [count] points as x, y pairs in the coordinates of [path], spread over its inside
     * when [spread] is true, or scattered at random; empty when the shape is empty.
     */
    fun inside(path: Path, count: Int, random: Random, spread: Boolean): FloatArray {
        val bounds = RectF()
        path.computeBounds(bounds, true)

        return if (bounds.isEmpty || count <= 0) FloatArray(0) else sample(path, bounds, count, random, spread)
    }

    private fun sample(path: Path, bounds: RectF, count: Int, random: Random, spread: Boolean): FloatArray {
        val scale = RESOLUTION / max(bounds.width(), bounds.height())
        val width = (bounds.width() * scale).toInt().coerceAtLeast(1)
        val height = (bounds.height() * scale).toInt().coerceAtLeast(1)
        val mask = createBitmap(width, height)
        val matrix = Matrix().apply {
            setTranslate(-bounds.left, -bounds.top)
            postScale(scale, scale)
        }
        val drawn = Path(path).apply { transform(matrix) }
        Canvas(mask).drawPath(drawn, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK })

        val pixels = IntArray(width * height)
        mask.getPixels(pixels, 0, width, 0, 0, width, height)
        mask.recycle()

        // The filled pixels, in a random order: kept in a primitive array, shuffled in place
        var filledCount = 0
        for (i in pixels.indices) {
            if (Color.alpha(pixels[i]) >= OPAQUE) {
                pixels[filledCount++] = i
            }
        }
        for (i in filledCount - 1 downTo 1) {
            val j = random.nextInt(i + 1)
            val swap = pixels[i]
            pixels[i] = pixels[j]
            pixels[j] = swap
        }

        val picked = if (spread) spreadOut(pixels, filledCount, width, count) else pixels
        val pickedCount = if (spread) picked.size else minOf(count, filledCount)
        val points = FloatArray(if (pickedCount == 0) 0 else 2 * count)

        for (i in 0 until points.size / 2) {
            // Short of room, points repeat
            val pixel = picked[i % pickedCount]
            points[2 * i] = bounds.left + (pixel % width + HALF) / scale
            points[2 * i + 1] = bounds.top + (pixel / width + HALF) / scale
        }

        return points
    }

    // Keeps points apart, so a few of them still draw the whole shape
    private fun spreadOut(filled: IntArray, filledCount: Int, width: Int, count: Int): IntArray {
        val gap = sqrt(filledCount / count.toFloat()) * SPREAD
        val picked = IntArray(minOf(count, filledCount))
        var size = 0

        for (f in 0 until filledCount) {
            if (size >= picked.size) {
                break
            }

            val x = filled[f] % width
            val y = filled[f] / width
            var clear = true
            for (p in 0 until size) {
                val dx = picked[p] % width - x
                val dy = picked[p] / width - y
                if (dx * dx + dy * dy < gap * gap) {
                    clear = false
                    break
                }
            }

            if (clear) {
                picked[size++] = filled[f]
            }
        }

        // The rest anywhere, so there are always enough
        var f = 0
        while (size < picked.size) {
            picked[size++] = filled[f++]
        }

        return picked
    }
}
