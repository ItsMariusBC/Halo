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

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** What a morph needs to know about the clock; the clock view fills it in. */
class MorphScene {
    /** Where the matter leaves from: the seconds pill, or the digits a morph takes apart. */
    @JvmField val source = RectF()

    /** The digits the matter leaves from, for a morph of the minutes into the hours. */
    @JvmField val sourceDigits = Path()

    /** The digits being replaced, and the ones being built in their place. */
    @JvmField val oldDigits = Path()
    @JvmField val newDigits = Path()

    @JvmField var digitColor = Color.WHITE
    @JvmField var matterColor = Color.WHITE
}

/**
 * The matter of the seconds becoming the next minute, or the minutes becoming the next hour,
 * each style in its own way:
 * - sand is thrown grain by grain into the digits, which set solid;
 * - the hourglass pours its sand into the digits, which fill from the bottom;
 * - water jets into the digits and fills them like glasses;
 * - a wave washes over the old digits and leaves the new ones behind;
 * - marbles hop into place, drawing the digits, and melt together;
 * - bubbles rise to the digits and burst, each one uncovering a piece of them;
 * - dots swirl into the shape of the digits and merge.
 */
class ClockMorph private constructor(
    private val style: SecondsStyle,
    private val scene: MorphScene,
    private val startMillis: Long,
    private val durationMillis: Long,
    /** Whether the old digits show until the matter replaces them. */
    private val keepOld: Boolean,
    /** Whether the matter comes out of digits, which fade as it leaves them. */
    private val fromDigits: Boolean
) {
    private val random = Random(startMillis)
    private val flights: Array<Flight>
    private val bounds = RectF()
    private val size: Float
    private val place = FloatArray(2)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val clip = Path()
    private val water = Path()
    private val centerX: Float
    private val centerY: Float

    init {
        scene.newDigits.computeBounds(bounds, true)
        size = bounds.height()
        centerX = (bounds.centerX() + scene.source.centerX()) / 2
        centerY = (bounds.centerY() + scene.source.centerY()) / 2
        flights = plan()
    }

    /** When the morph started, in uptime milliseconds. */
    fun startMillis(): Long = startMillis

    /** @return how far along the morph is at [now], from below 0 (not started) to 1 and past. */
    fun time(now: Long): Float = (now - startMillis) / durationMillis.toFloat()

    /**
     * Draws the digits being morphed at [now], in place of the clock's own.
     *
     * @return false once the morph is over and the clock can draw its digits again.
     */
    fun draw(canvas: Canvas, now: Long): Boolean {
        val time = time(now)

        when {
            time >= 1f -> Unit
            // Waiting its turn: the old digits stay, or the place stays empty
            time < 0f -> if (keepOld) fill(canvas, scene.oldDigits, scene.digitColor, 1f)
            else -> play(canvas, time)
        }

        return time < 1f
    }

    private fun play(canvas: Canvas, time: Float) {
        if (fromDigits) {
            val left = 1f - MorphMotion.smooth((time / SOURCE_FADE).coerceAtMost(1f))
            fill(canvas, scene.sourceDigits, scene.digitColor, left)
        }

        when (style) {
            SecondsStyle.WAVE -> drawWave(canvas, time)
            else -> {
                if (keepOld) {
                    dissolveOld(canvas, time)
                }

                reveal(canvas, time)
                drawPieces(canvas, time)
            }
        }
    }

    // Where each piece leaves from, where it lands, and when
    private fun plan(): Array<Flight> {
        val count = when (style) {
            SecondsStyle.SAND -> GRAINS
            SecondsStyle.HOURGLASS -> HOURGLASS_GRAINS
            SecondsStyle.LIQUID, SecondsStyle.WAVE -> DROPS
            SecondsStyle.MARBLES, SecondsStyle.DOTS -> SECONDS
            SecondsStyle.BUBBLES -> BUBBLES
        }
        val spread = style == SecondsStyle.MARBLES || style == SecondsStyle.DOTS || style == SecondsStyle.BUBBLES
        val targets = GlyphSampler.inside(scene.newDigits, count, random, spread)
        val starts = if (fromDigits) GlyphSampler.inside(scene.sourceDigits, count, random, false) else null
        if (targets.isEmpty()) {
            return emptyArray()
        }

        // Pieces that fill the digits from the bottom land bottom first
        val order = (0 until count).toMutableList()
        if (style == SecondsStyle.HOURGLASS || style == SecondsStyle.LIQUID) {
            order.sortByDescending { targets[2 * it + 1] }
        }

        return Array(count) { rank ->
            val i = order[rank]
            val share = rank / (count - 1f).coerceAtLeast(1f)
            val (delay, travel) = timing(share, targets[2 * i])
            val startX = starts?.get(2 * i) ?: sourceX()
            val startY = starts?.get(2 * i + 1) ?: sourceY()

            Flight(startX, startY, targets[2 * i], targets[2 * i + 1], delay, travel, random.nextFloat())
        }
    }

    private fun sourceX(): Float {
        val pill = scene.source

        return if (style == SecondsStyle.HOURGLASS) {
            pill.centerX() + (random.nextFloat() - HALF) * pill.width() * SPOUT
        } else {
            pill.left + random.nextFloat() * pill.width()
        }
    }

    private fun sourceY(): Float {
        val pill = scene.source

        return when (style) {
            // Out of the top of the glass, turned over
            SecondsStyle.HOURGLASS -> pill.top + random.nextFloat() * pill.height() * SPOUT
            // Water and marbles leave from where they lie, low in the pill
            SecondsStyle.LIQUID, SecondsStyle.WAVE, SecondsStyle.MARBLES ->
                pill.top + pill.height() * (HALF + HALF * random.nextFloat())
            else -> pill.top + random.nextFloat() * pill.height()
        }
    }

    // The departure and length of the trip of a piece, as shares of the morph
    private fun timing(share: Float, targetX: Float): Pair<Float, Float> = when (style) {
        SecondsStyle.SAND -> random.nextFloat() * SAND_SPREAD to SAND_TRAVEL
        SecondsStyle.HOURGLASS -> HOURGLASS_WAIT + share * HOURGLASS_SPREAD to HOURGLASS_TRAVEL
        SecondsStyle.LIQUID -> share * LIQUID_SPREAD to LIQUID_TRAVEL
        SecondsStyle.WAVE -> {
            // Each drop meets the crest as it passes over its place
            val arrival = crestTime((targetX - bounds.left) / bounds.width().coerceAtLeast(1f))
            (arrival - WAVE_TRAVEL).coerceAtLeast(0f) to WAVE_TRAVEL
        }
        SecondsStyle.MARBLES -> random.nextFloat() * MARBLE_SPREAD to MARBLE_TRAVEL
        SecondsStyle.BUBBLES -> random.nextFloat() * BUBBLE_SPREAD to BUBBLE_TRAVEL
        SecondsStyle.DOTS -> share * DOT_SPREAD to DOT_TRAVEL
    }

    private fun crestTime(position: Float): Float = WAVE_START + (WAVE_END - WAVE_START) * position.coerceIn(0f, 1f)

    private fun dissolveOld(canvas: Canvas, time: Float) {
        val gone = MorphMotion.smooth((time / OLD_FADE).coerceAtMost(1f))
        if (gone >= 1f) {
            return
        }

        canvas.withSave {
            val scale = 1 - OLD_SHRINK * gone
            scale(scale, scale, bounds.centerX(), bounds.centerY())
            fill(this, scene.oldDigits, scene.digitColor, 1 - gone)
        }
    }

    // How the new digits come out of the matter
    private fun reveal(canvas: Canvas, time: Float) {
        when (style) {
            SecondsStyle.HOURGLASS, SecondsStyle.LIQUID -> fillUp(canvas, time)
            SecondsStyle.BUBBLES -> burst(canvas, time)
            else -> Unit
        }

        // At the end the matter sets into solid digits
        val solid = ((time - SOLID_FROM) / (1 - SOLID_FROM)).coerceIn(0f, 1f)
        if (solid > 0f) {
            fill(canvas, scene.newDigits, scene.digitColor, MorphMotion.smooth(solid))
        }
    }

    // The digits fill from the bottom as the pieces arrive, with a ripple on top
    private fun fillUp(canvas: Canvas, time: Float) {
        val landed = flights.count { it.landed(time) } / flights.size.coerceAtLeast(1).toFloat()
        if (landed <= 0f) {
            return
        }

        val level = bounds.bottom - bounds.height() * MorphMotion.smooth(landed) * OVERFILL
        val ripple = size * RIPPLE
        val wavelength = bounds.width() / RIPPLES

        clip.rewind()
        clip.moveTo(bounds.left, bounds.bottom)
        var x = bounds.left
        while (x <= bounds.right) {
            clip.lineTo(x, level + ripple * sin(x / wavelength * TURN + time * TURN * RIPPLE_SPEED))
            x += wavelength / RIPPLE_STEPS
        }
        clip.lineTo(bounds.right, bounds.bottom)
        clip.close()

        canvas.withClip(clip) {
            fill(this, scene.newDigits, scene.matterColor, 1f)
        }
    }

    // Each burst bubble uncovers a disc of the digits around it
    private fun burst(canvas: Canvas, time: Float) {
        clip.rewind()

        for (flight in flights) {
            if (flight.landed(time)) {
                val since = ((time - flight.delay - flight.travel) / POP).coerceIn(0f, 1f)
                clip.addCircle(flight.endX, flight.endY, size * UNCOVER * MorphMotion.easeOut(since), Path.Direction.CW)
            }
        }

        canvas.withClip(clip) {
            fill(this, scene.newDigits, scene.digitColor, 1f)
        }
    }

    private fun drawPieces(canvas: Canvas, time: Float) {
        val solid = ((time - SOLID_FROM) / (1 - SOLID_FROM)).coerceIn(0f, 1f)
        val fade = 1 - MorphMotion.smooth(solid)

        for (flight in flights) {
            if (time < flight.delay) {
                continue
            }

            MorphMotion.place(style, flight, time, centerX, centerY, place)
            drawPiece(canvas, flight, time, fade)
        }
    }

    private fun drawPiece(canvas: Canvas, flight: Flight, time: Float, fade: Float) {
        val x = place[0]
        val y = place[1]
        val landed = flight.landed(time)

        when (style) {
            SecondsStyle.SAND, SecondsStyle.HOURGLASS -> {
                // Grains in the shades of the sand
                paint.color = shade(flight.seed)
                paint.alpha = (OPAQUE * fade).toInt()
                val half = size * GRAIN / 2
                canvas.drawRect(x - half, y - half, x + half, y + half, paint)
            }

            SecondsStyle.LIQUID -> if (!landed) {
                paint.color = scene.matterColor
                canvas.drawCircle(x, y, size * DROP, paint)
            }

            SecondsStyle.WAVE -> Unit

            SecondsStyle.MARBLES, SecondsStyle.DOTS -> {
                // Landed, they swell into each other as the digits set
                val melt = if (landed) 1 + MELT * (1 - fade) else 1f
                val radius = size * (if (style == SecondsStyle.MARBLES) MARBLE else DOT) * melt

                paint.color = scene.matterColor
                paint.alpha = (OPAQUE * fade).toInt()
                canvas.drawCircle(x, y, radius, paint)

                if (style == SecondsStyle.MARBLES) {
                    paint.color = ColorUtils.blendARGB(scene.matterColor, Color.WHITE, GLOSS)
                    paint.alpha = (OPAQUE * fade).toInt()
                    canvas.drawCircle(x - radius * GLOSS_OFFSET, y - radius * GLOSS_OFFSET, radius * GLOSS_SIZE, paint)
                }
            }

            SecondsStyle.BUBBLES -> drawBubble(canvas, flight, time, x, y)
        }
    }

    private fun drawBubble(canvas: Canvas, flight: Flight, time: Float, x: Float, y: Float) {
        val radius = size * BUBBLE
        ring.color = scene.matterColor
        ring.strokeWidth = radius * RING

        if (!flight.landed(time)) {
            ring.alpha = OPAQUE
            canvas.drawCircle(x, y, radius, ring)
            return
        }

        // A burst: the ring flies apart and fades
        val since = (time - flight.delay - flight.travel) / POP
        if (since < 1f) {
            ring.alpha = (OPAQUE * (1 - since)).toInt()
            canvas.drawCircle(x, y, radius * (1 + since * BURST), ring)
        }
    }

    // The wave washes left to right: the new digits behind its crest, the old ones ahead of it
    private fun drawWave(canvas: Canvas, time: Float) {
        val crest = bounds.left - bounds.width() * BAND +
            bounds.width() * (1 + 2 * BAND) * ((time - WAVE_START) / (WAVE_END - WAVE_START)).coerceIn(0f, 1f)
        val band = bounds.width() * BAND
        val lean = size * LEAN

        clip.rewind()
        crestPath(clip, crest, lean, time)
        canvas.withClip(clip) {
            fill(this, scene.newDigits, scene.digitColor, 1f)
        }

        // Ahead of the crest, the old digits wait to be washed away, unless they already went
        if (keepOld) {
            canvas.withSave {
                clipOutPath(clip)
                fill(this, scene.oldDigits, scene.digitColor, 1f)
            }
        }

        // The water of the crest, over both
        water.rewind()
        crestPath(water, crest + band, lean, time)
        water.op(clip, Path.Op.DIFFERENCE)
        canvas.withClip(water) {
            fill(this, scene.newDigits, scene.matterColor, 1f)

            if (keepOld) {
                fill(this, scene.oldDigits, scene.matterColor, 1f)
            }
        }

        // Spray thrown up from the seconds, landing on the crest
        paint.color = scene.matterColor
        for (flight in flights) {
            if (time >= flight.delay && !flight.landed(time)) {
                MorphMotion.place(style, flight, time, centerX, centerY, place)
                canvas.drawCircle(place[0], place[1], size * SPRAY, paint)
            }
        }
    }

    // Everything left of a curling crest line at [x]
    private fun crestPath(path: Path, x: Float, lean: Float, time: Float) {
        val top = bounds.top - size
        val bottom = bounds.bottom + size
        val steps = RIPPLE_STEPS * 2

        path.moveTo(bounds.left - size * 2, top)
        for (i in 0..steps) {
            val y = top + (bottom - top) * i / steps
            val share = (y - bounds.top) / bounds.height().coerceAtLeast(1f)
            path.lineTo(x + lean * (1 - share) + lean * HALF * sin(share * TURN + time * TURN * RIPPLE_SPEED), y)
        }
        path.lineTo(bounds.left - size * 2, bottom)
        path.close()
    }

    private fun shade(seed: Float): Int {
        val dark = ColorUtils.blendARGB(scene.matterColor, Color.BLACK, SAND_DARK)
        val light = ColorUtils.blendARGB(scene.matterColor, Color.WHITE, SAND_LIGHT)

        return ColorUtils.blendARGB(dark, light, seed)
    }

    private fun fill(canvas: Canvas, path: Path, color: Int, alpha: Float) {
        if (alpha <= 0f) {
            return
        }

        paint.color = color
        paint.alpha = (Color.alpha(color) * alpha.coerceAtMost(1f)).toInt()
        canvas.drawPath(path, paint)
    }

    companion object {
        /** How long the seconds take to become a minute, and the minutes an hour. */
        private const val MINUTE_MILLIS = 1400L
        private const val HOUR_MILLIS = 1700L

        /**
         * The seconds of [style] becoming the minutes: [scene] gives the pill and the minute
         * digits, old and new. Before [startMillis] the old digits show if [keepOld].
         */
        @JvmStatic
        fun toMinutes(style: SecondsStyle, scene: MorphScene, startMillis: Long, keepOld: Boolean) =
            ClockMorph(style, scene, startMillis, MINUTE_MILLIS, keepOld, fromDigits = false)

        /** The minutes, given as [MorphScene.sourceDigits], becoming the hours, in the matter of [style]. */
        @JvmStatic
        fun toHours(style: SecondsStyle, scene: MorphScene, startMillis: Long) =
            ClockMorph(style, scene, startMillis, HOUR_MILLIS, keepOld = true, fromDigits = true)

        private const val TURN = (2 * PI).toFloat()
        private const val HALF = 0.5f
        private const val OPAQUE = 255
        private const val SECONDS = 60

        // How many pieces each matter is made of
        private const val GRAINS = 900
        private const val HOURGLASS_GRAINS = 700
        private const val DROPS = 220
        private const val BUBBLES = 70

        // Sizes, as shares of the height of the digits
        private const val GRAIN = 0.022f
        private const val DROP = 0.05f
        private const val SPRAY = 0.03f
        private const val MARBLE = 0.075f
        private const val DOT = 0.05f
        private const val BUBBLE = 0.065f
        private const val RING = 0.22f
        private const val UNCOVER = 0.16f
        private const val RIPPLE = 0.025f
        private const val LEAN = 0.18f

        // Timings, as shares of the morph
        private const val SOURCE_FADE = 0.18f
        private const val OLD_FADE = 0.3f
        private const val SOLID_FROM = 0.82f
        private const val SAND_SPREAD = 0.42f
        private const val SAND_TRAVEL = 0.4f
        private const val HOURGLASS_WAIT = 0.22f
        private const val HOURGLASS_SPREAD = 0.42f
        private const val HOURGLASS_TRAVEL = 0.18f
        private const val LIQUID_SPREAD = 0.45f
        private const val LIQUID_TRAVEL = 0.3f
        private const val WAVE_START = 0.2f
        private const val WAVE_END = 0.9f
        private const val WAVE_TRAVEL = 0.3f
        private const val MARBLE_SPREAD = 0.38f
        private const val MARBLE_TRAVEL = 0.42f
        private const val BUBBLE_SPREAD = 0.5f
        private const val BUBBLE_TRAVEL = 0.3f
        private const val POP = 0.1f
        private const val DOT_SPREAD = 0.22f
        private const val DOT_TRAVEL = 0.58f

        // Looks
        private const val SPOUT = 0.16f
        private const val OLD_SHRINK = 0.1f
        private const val OVERFILL = 1.05f
        private const val RIPPLES = 3f
        private const val RIPPLE_STEPS = 12
        private const val RIPPLE_SPEED = 1.5f
        private const val BAND = 0.12f
        private const val MELT = 0.6f
        private const val BURST = 1.2f
        private const val GLOSS = 0.55f
        private const val GLOSS_OFFSET = 0.35f
        private const val GLOSS_SIZE = 0.3f
        private const val SAND_DARK = 0.3f
        private const val SAND_LIGHT = 0.2f
    }
}
