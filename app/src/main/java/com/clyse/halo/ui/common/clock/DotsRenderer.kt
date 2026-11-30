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
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.min

/**
 * Sixty dots lit one after the other. The only style that ignores how the phone is held; a shake
 * still jolts the dots, up to half a cell.
 */
internal class DotsRenderer : SecondsRenderer() {
    // The grid that suits the pill best, worked out again only when its shape changes
    private var columns = 0
    private var shapeWidth = 0f
    private var shapeHeight = 0f

    override fun draw(canvas: Canvas, frame: SecondsFrame) {
        drawPill(canvas, frame)

        // Keeps the dots clear of the rounded corners
        val margin = inset(frame) * MARGIN
        val width = frame.bounds.width() - 2 * margin
        val height = frame.bounds.height() - 2 * margin
        if (width <= 0 || height <= 0) {
            return
        }

        if (width != shapeWidth || height != shapeHeight) {
            columns = GRIDS.minBy { abs(ln(it.toFloat() * it / SECONDS) - ln(width / height)) }
            shapeWidth = width
            shapeHeight = height
        }

        val rows = SECONDS / columns
        val cellWidth = width / columns
        val cellHeight = height / rows
        val radius = min(cellWidth, cellHeight) * DOT_SIZE

        val paint = frame.foreground
        val alpha = paint.alpha
        val elapsed = frame.filled * SECONDS

        val cell = min(cellWidth, cellHeight)
        val shiftX = frame.shakeX * cell * SHAKE_SHIFT
        val shiftY = frame.shakeY * cell * SHAKE_SHIFT

        for (index in 0 until SECONDS) {
            // The dot of the current second fades in
            val lit = (elapsed - index).coerceIn(0f, 1f)

            paint.alpha = (alpha * (UNLIT + (1 - UNLIT) * lit)).toInt()
            canvas.drawCircle(
                frame.bounds.left + margin + cellWidth * (index % columns + HALF) + shiftX,
                frame.bounds.top + margin + cellHeight * (index / columns + HALF) + shiftY,
                radius,
                paint
            )
        }

        paint.alpha = alpha
    }

    private companion object {
        const val SECONDS = 60
        const val HALF = 0.5f

        // Numbers of columns that split sixty dots into full rows
        val GRIDS = listOf(3, 4, 5, 6, 10, 12, 15, 20)
        const val MARGIN = 1.6f
        const val DOT_SIZE = 0.3f
        const val UNLIT = 0.22f

        // Cells a shake of one gravity moves the dots; the shake is capped at two
        const val SHAKE_SHIFT = 0.25f
    }
}
