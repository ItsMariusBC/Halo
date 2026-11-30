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

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val TRIANGLE = 3
private const val MILLIS = 1000f
private const val MAX_FRAME_MILLIS = 100L

// The grains fall this many cells a second, and never more than a few steps a frame
private const val STEPS_PER_SECOND = 110f
private const val MAX_STEPS = 6

// Below this shake (in gravities) the sand only feels its weight; above, grains get knocked about
private const val CALM_SHAKE = 0.15f
private const val AGITATION = 0.35f

private fun Canvas.drawPolygon(points: FloatArray, count: Int, path: Path, paint: Paint) {
    if (count < TRIANGLE) {
        return
    }

    path.rewind()
    path.moveTo(points[0], points[1])
    for (i in 1 until count) {
        path.lineTo(points[2 * i], points[2 * i + 1])
    }
    path.close()

    drawPath(path, paint)
}

private fun elapsedSeconds(last: Long, now: Long): Float =
    if (last == 0L) 0f else (now - last).coerceIn(0, MAX_FRAME_MILLIS) / MILLIS

private fun agitationOf(frame: SecondsFrame): Float =
    ((hypot(frame.shakeX, frame.shakeY) - CALM_SHAKE) * AGITATION).coerceIn(0f, 1f)

// Ray casting: a point is inside a polygon when a ray from it crosses the outline an odd number of times
@Suppress("ReturnCount")
private fun inside(points: FloatArray, count: Int, x: Float, y: Float): Boolean {
    var inside = false
    var j = count - 1

    for (i in 0 until count) {
        val xi = points[2 * i]
        val yi = points[2 * i + 1]
        val xj = points[2 * j]
        val yj = points[2 * j + 1]

        if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) {
            inside = !inside
        }
        j = i
    }

    return inside
}

/**
 * Paints a [SandGrid] grain by grain: each grain keeps its own shade between a darker and a
 * lighter tone of the sand, grains at the surface catch the light, the ones under them a
 * little less, and a few grains glint now and then.
 */
private class SandPainter {
    private var bitmap: Bitmap? = null
    private var pixels = IntArray(0)
    private val palette = IntArray(TONES * LAYERS)
    private var paletteColor = 0
    private val destination = RectF()

    // Grains stay crisp: each cell is drawn as a sharp square
    private val paint = Paint().apply { isFilterBitmap = false }

    @Suppress("LongParameterList")
    fun draw(
        canvas: Canvas, grid: SandGrid, left: Float, top: Float, right: Float, bottom: Float,
        sandColor: Int, gravityX: Float, gravityY: Float, uptime: Long
    ) {
        val image = bitmapFor(grid)
        if (sandColor != paletteColor) {
            buildPalette(sandColor)
        }

        // The cell a grain would be lit from: the one it hangs below, against the pull
        val upX = -gravityX.roundToInt()
        val upY = -gravityY.roundToInt()
        val glintPhase = uptime / GLINT_PERIOD

        for (index in pixels.indices) {
            pixels[index] = if (grid.cells[index] == SandGrid.GRAIN) {
                grainColor(grid, index, upX, upY, glintPhase)
            } else {
                Color.TRANSPARENT
            }
        }

        image.setPixels(pixels, 0, grid.width, 0, 0, grid.width, grid.height)
        destination.set(left, top, right, bottom)
        canvas.drawBitmap(image, null, destination, paint)
    }

    private fun grainColor(grid: SandGrid, index: Int, upX: Int, upY: Int, glintPhase: Float): Int {
        val x = index % grid.width
        val y = index / grid.width
        val shade = grid.shades[index].toInt() and BYTE
        val layer = when {
            isOpen(grid, x + upX, y + upY) -> SURFACE
            isOpen(grid, x + 2 * upX, y + 2 * upY) -> UNDER_SURFACE
            else -> DEEP
        }
        val color = palette[layer * TONES + shade * TONES / SandGrid.SHADES]

        // The brightest grains glint in turn, each at its own moment
        return if (shade >= GLINTING && sin(glintPhase + index) > GLINT_THRESHOLD) {
            ColorUtils.blendARGB(color, Color.WHITE, GLINT)
        } else {
            color
        }
    }

    private fun isOpen(grid: SandGrid, x: Int, y: Int): Boolean =
        x !in 0 until grid.width || y !in 0 until grid.height || grid.cells[y * grid.width + x] == SandGrid.EMPTY

    private fun bitmapFor(grid: SandGrid): Bitmap {
        val current = bitmap
        if (current != null && current.width == grid.width && current.height == grid.height) {
            return current
        }

        pixels = IntArray(grid.width * grid.height)

        return createBitmap(grid.width, grid.height).also { bitmap = it }
    }

    private fun buildPalette(sandColor: Int) {
        val dark = ColorUtils.blendARGB(sandColor, Color.BLACK, DARKEST)
        val light = ColorUtils.blendARGB(sandColor, Color.WHITE, LIGHTEST)

        for (tone in 0 until TONES) {
            val base = ColorUtils.blendARGB(dark, light, tone / (TONES - 1f))

            palette[DEEP * TONES + tone] = base
            palette[UNDER_SURFACE * TONES + tone] = ColorUtils.blendARGB(base, Color.WHITE, LIT / 2)
            palette[SURFACE * TONES + tone] = ColorUtils.blendARGB(base, Color.WHITE, LIT)
        }

        paletteColor = sandColor
    }

    private companion object {
        const val TONES = 32
        const val LAYERS = 3
        const val DEEP = 0
        const val UNDER_SURFACE = 1
        const val SURFACE = 2
        const val BYTE = 0xFF

        // How far the grains stray from the color of the sand, darker and lighter
        const val DARKEST = 0.3f
        const val LIGHTEST = 0.18f
        const val LIT = 0.16f

        // One grain in fifty can glint, for a moment every few seconds
        const val GLINTING = 250
        const val GLINT_PERIOD = 700f
        const val GLINT_THRESHOLD = 0.97f
        const val GLINT = 0.55f
    }
}

/**
 * An hourglass drawn in place of the pill. Its grains run through the neck, metered so that the
 * upper bulb empties in a minute, heap up in the lower bulb, slide where the phone leans and get
 * knocked about by a shake. The glass turns over when the minute ends.
 */
internal class HourglassRenderer : SecondsRenderer() {
    private val upper = FloatArray(2 * POINTS)
    private val lower = FloatArray(2 * POINTS)
    private val path = Path()
    private val painter = SandPainter()
    private val random = Random(SEED)
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL_AND_STROKE
        strokeJoin = Paint.Join.ROUND
    }

    private var grid: SandGrid? = null
    private var total = 0
    private var lastFrame = 0L
    private var lastProgress = 0f
    private var backlog = 0f

    override fun draw(canvas: Canvas, frame: SecondsFrame) {
        val height = frame.bounds.height()
        val wall = height * WALL
        val halfHeight = height / 2 - wall
        val halfWidth = min(frame.bounds.width() / 2, height * WIDTH) - wall
        val neck = height * NECK
        if (halfHeight <= 0 || halfWidth <= neck) {
            return
        }

        shape(halfWidth, halfHeight, neck)

        // Upside down when the minute starts, then back on its feet
        val turned = 1 - (frame.progress * MINUTE_MILLIS / TURN_MILLIS).coerceIn(0f, 1f)
        val rotation = HALF_TURN * turned * turned * (SMOOTH_STEP - 2 * turned)

        // Gravity as the glass sees it
        val angle = Math.toRadians((frame.feltAngle - rotation).toDouble())
        val gravityX = -sin(angle).toFloat()
        val gravityY = cos(angle).toFloat()

        val sand = sandFor(halfWidth, halfHeight, gravityX, gravityY, frame.filled)
        settle(sand, frame, gravityX, gravityY)

        glass.color = frame.background.color
        glass.strokeWidth = 2 * wall

        canvas.withSave {
            translate(frame.bounds.centerX(), frame.bounds.centerY())
            rotate(rotation)

            drawPolygon(upper, POINTS, path, glass)
            drawPolygon(lower, POINTS, path, glass)
            painter.draw(this, sand, -halfWidth, -halfHeight, halfWidth, halfHeight,
                frame.foreground.color, gravityX, gravityY, frame.uptimeMillis)
        }
    }

    // A grid over the glass, filled as the minute so far would have left it
    private fun sandFor(
        halfWidth: Float, halfHeight: Float, gravityX: Float, gravityY: Float, filled: Float
    ): SandGrid {
        val rows = ROWS
        val cell = 2 * halfHeight / rows
        val columns = (2 * halfWidth / cell).roundToInt().coerceAtLeast(1)
        val current = grid
        if (current != null && current.width == columns && current.height == rows) {
            return current
        }

        val sand = SandGrid(columns, rows, random)
        sand.shape { x, y ->
            val centerX = (x + HALF) * cell - halfWidth
            val centerY = (y + HALF) * cell - halfHeight

            inside(upper, POINTS, centerX, centerY) || inside(lower, POINTS, centerX, centerY)
        }

        total = (sand.cells.count { it == SandGrid.EMPTY } / 2 * FULL).toInt()
        val below = (total * filled).toInt()
        sand.fill(total - below, gravityX, gravityY) { _, y -> y < rows / 2 }
        sand.fill(below, gravityX, gravityY) { _, y -> y >= rows / 2 }

        grid = sand

        return sand
    }

    private fun settle(sand: SandGrid, frame: SecondsFrame, gravityX: Float, gravityY: Float) {
        // The glass turned over: what lay in the lower bulb is now in the upper one
        if (frame.progress < lastProgress) {
            sand.turnOver()
        }
        lastProgress = frame.progress

        // The neck lets through as many grains as the minute calls for so far
        val neckRow = sand.height / 2
        val owed = (total * frame.filled).toInt() - sand.grainsBelow(neckRow)

        // Far behind, as after the screen was off: the grains that should have run are moved at once
        if (owed > CATCH_UP) {
            sand.take(owed, gravityX, gravityY) { _, y -> y < neckRow }
            sand.fill(owed, gravityX, gravityY) { _, y -> y >= neckRow }
        }

        sand.gate(neckRow, ((total * frame.filled).toInt() - sand.grainsBelow(neckRow)).coerceAtLeast(0))

        backlog = min(backlog + elapsedSeconds(lastFrame, frame.uptimeMillis) * STEPS_PER_SECOND, MAX_STEPS.toFloat())
        lastFrame = frame.uptimeMillis

        val agitation = agitationOf(frame)
        while (backlog >= 1f) {
            sand.step(gravityX, gravityY, agitation)
            backlog--
        }
    }

    // Each bulb is a convex outline: a flat end, straight sides, then a curve into the neck
    private fun shape(halfWidth: Float, halfHeight: Float, neck: Float) {
        var index = 0
        upper[index++] = -halfWidth
        upper[index++] = -halfHeight
        upper[index++] = halfWidth
        upper[index] = -halfHeight

        for (i in 0 until CURVE_POINTS) {
            val t = i / (CURVE_POINTS - 1f)
            val keep = (1 - t) * (1 - t)
            val bend = 2 * t * (1 - t)

            val x = (keep + bend) * halfWidth + t * t * neck
            val y = -halfHeight * (keep * SHOULDER + bend * BELLY)

            // Down the right side, and mirrored up the left side
            val right = 2 + i
            val left = POINTS - 1 - i

            upper[2 * right] = x
            upper[2 * right + 1] = y
            upper[2 * left] = -x
            upper[2 * left + 1] = y
        }

        for (i in 0 until POINTS) {
            lower[2 * i] = upper[2 * i]
            lower[2 * i + 1] = -upper[2 * i + 1]
        }
    }

    private companion object {
        const val CURVE_POINTS = 9
        const val POINTS = 2 + 2 * CURVE_POINTS
        const val ROWS = 72
        const val HALF = 0.5f
        const val SEED = 11L

        // Share of a bulb the sand fills: all but a little air, so it still shifts when tilted
        const val FULL = 0.95f

        // Grains owed beyond this are moved at once instead of through the neck
        const val CATCH_UP = 40

        // Shares of the height of the pill
        const val WALL = 0.045f
        const val WIDTH = 0.34f
        const val NECK = 0.04f

        // Where the straight side ends and how far the curve bellies out, as shares of a bulb
        const val SHOULDER = 0.7f
        const val BELLY = 0.2f

        const val HALF_TURN = 180f
        const val MINUTE_MILLIS = 60_000f
        const val TURN_MILLIS = 700f

        // Eases the turn in and out: 3t² - 2t³
        const val SMOOTH_STEP = 3f
    }
}

/**
 * Sand poured grain by grain through the middle of the top of the pill. It heaps up where the
 * phone leans, slides down its slopes, gets knocked about by a shake, and runs out when the
 * minute ends.
 */
internal class SandRenderer : SecondsRenderer() {
    private val painter = SandPainter()
    private val random = Random(SEED)
    private var grid: SandGrid? = null
    private var capacity = 0
    private var lastFrame = 0L
    private var lastProgress = 0f
    private var backlog = 0f

    override fun draw(canvas: Canvas, frame: SecondsFrame) {
        drawPill(canvas, frame)

        val inset = inset(frame)
        val halfWidth = frame.bounds.width() / 2 - inset
        val halfHeight = frame.bounds.height() / 2 - inset
        if (halfWidth <= 0 || halfHeight <= 0) {
            return
        }

        val corner = min(frame.cornerRadius - inset, min(halfWidth, halfHeight))
        val sand = sandFor(halfWidth, halfHeight, corner, frame)

        if (frame.progress < lastProgress) {
            sand.clear()
        }
        lastProgress = frame.progress

        backlog = min(backlog + elapsedSeconds(lastFrame, frame.uptimeMillis) * STEPS_PER_SECOND, MAX_STEPS.toFloat())
        lastFrame = frame.uptimeMillis

        val wanted = (capacity * frame.filled).toInt()

        // Far behind, as after the screen was off: the grains that should have fallen land at once
        if (wanted - sand.grains > CATCH_UP) {
            sand.fill(wanted - sand.grains, frame.feltX, frame.feltY)
        }

        val agitation = agitationOf(frame)
        while (backlog >= 1f) {
            // Grains fall in through the top edge, as close to its middle as there is room
            repeat(GRAINS_PER_STEP) {
                if (sand.grains < wanted) {
                    sand.pour(frame.feltX, frame.feltY)
                }
            }

            sand.step(frame.feltX, frame.feltY, agitation)
            backlog--
        }

        canvas.withSave {
            clipToInside(this, frame)
            painter.draw(this, sand, frame.bounds.centerX() - halfWidth, frame.bounds.centerY() - halfHeight,
                frame.bounds.centerX() + halfWidth, frame.bounds.centerY() + halfHeight,
                frame.foreground.color, frame.feltX, frame.feltY, frame.uptimeMillis)
        }
    }

    // A grid over the inside of the pill, filled as the minute so far would have left it
    private fun sandFor(halfWidth: Float, halfHeight: Float, corner: Float, frame: SecondsFrame): SandGrid {
        val cell = 2 * halfHeight / ROWS
        val columns = (2 * halfWidth / cell).roundToInt().coerceAtLeast(1)
        val current = grid
        if (current != null && current.width == columns && current.height == ROWS) {
            return current
        }

        val sand = SandGrid(columns, ROWS, random)
        val innerX = halfWidth - corner
        val innerY = halfHeight - corner
        sand.shape { x, y ->
            val overX = kotlin.math.abs((x + HALF) * cell - halfWidth) - innerX
            val overY = kotlin.math.abs((y + HALF) * cell - halfHeight) - innerY

            overX <= 0 || overY <= 0 || hypot(overX, overY) <= corner
        }

        capacity = sand.cells.count { it == SandGrid.EMPTY }
        sand.fill((capacity * frame.filled).toInt(), frame.feltX, frame.feltY)

        grid = sand
        lastProgress = frame.progress

        return sand
    }

    private companion object {
        const val ROWS = 64
        const val HALF = 0.5f
        const val SEED = 5L

        // Grains owed beyond this land at once instead of falling one by one
        const val CATCH_UP = 120

        // Up to this many grains enter each step, enough to fill the pill within the minute
        const val GRAINS_PER_STEP = 2
    }
}
