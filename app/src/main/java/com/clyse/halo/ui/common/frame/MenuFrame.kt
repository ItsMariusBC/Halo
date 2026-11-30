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

package com.clyse.halo.ui.common.frame

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.annotation.ColorInt
import com.clyse.halo.ui.Measurements
import kotlin.math.min

/**
 * A frame drawn around a block while it is pressed, then while its menu is open.
 *
 * The frame is traced from the side opposite its arrow, down both sides at once. When the two
 * ends meet, an arrow grows out of the frame to point at the menu.
 *
 * It draws on the overlay of [host], so the block itself does not have to know about it.
 */
class MenuFrame(
    private val host: View,
    @ColorInt color: Int,
    private val outline: Outline
) : Drawable() {
    /** The side of the block the arrow points from, which is where the menu opens. */
    enum class Side(val x: Int, val y: Int) {
        BELOW(x = 0, y = 1),
        ABOVE(x = 0, y = -1),
        LEFT(x = -1, y = 0),
        RIGHT(x = 1, y = 0)
    }

    /** The shape to draw around, as a closed path in the coordinates of the host. */
    fun interface Outline {
        /** @param side where the arrow will be, for outlines that keep room for it. */
        fun trace(path: Path, side: Side)
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = STROKE
    }

    private val shape = Path()
    private val drawn = Path()
    private val measure = PathMeasure()
    private val shapeBounds = RectF()
    private val point = FloatArray(2)

    private var animator: ValueAnimator? = null
    private var side = Side.BELOW
    private var progress = 0f
    private var arrow = 0f
    private var fade = 1f

    init {
        host.overlay.add(this)
    }

    /** Traces the frame over [duration], the time left before the press becomes a long press. */
    fun form(duration: Long, side: Side) {
        this.side = side
        arrow = 0f
        fade = 1f

        animate(0f, 1f, (duration - TAP_DELAY).coerceAtLeast(0), TAP_DELAY, { progress = it })
    }

    /** Closes the frame if it is not yet, grows the arrow, then calls [onPointed]. */
    fun point(side: Side, onPointed: Runnable) {
        this.side = side
        fade = 1f

        val growArrow = Runnable {
            animate(arrow, 1f, ARROW_DURATION, 0, { arrow = it }, onPointed)
        }

        if (progress < 1f) {
            animate(progress, 1f, CLOSING_DURATION, 0, { progress = it }, growArrow)
        } else {
            growArrow.run()
        }
    }

    fun hide() {
        animate(fade, 0f, FADE_DURATION, 0, { fade = it }) {
            progress = 0f
            arrow = 0f
        }
    }

    /** Bounds of the block the frame goes around, in the coordinates of the host. */
    fun blockBounds(bounds: RectF) {
        shape.rewind()
        outline.trace(shape, side)
        shape.computeBounds(bounds, true)
    }

    /** Bounds of the frame with its arrow, in the coordinates of the host. */
    fun anchor(side: Side, bounds: RectF) {
        shape.rewind()
        outline.trace(shape, side)
        shape.computeBounds(bounds, true)

        when (side) {
            Side.BELOW -> bounds.bottom += ARROW_HEIGHT
            Side.ABOVE -> bounds.top -= ARROW_HEIGHT
            Side.LEFT -> bounds.left -= ARROW_HEIGHT
            Side.RIGHT -> bounds.right += ARROW_HEIGHT
        }
    }

    @Suppress("LongParameterList")
    private fun animate(
        from: Float,
        to: Float,
        duration: Long,
        delay: Long,
        update: (Float) -> Unit,
        onEnd: Runnable? = null
    ) {
        animator?.cancel()

        animator = ValueAnimator.ofFloat(from, to).apply {
            this.duration = duration
            startDelay = delay
            interpolator = DecelerateInterpolator()

            addUpdateListener {
                update(it.animatedValue as Float)
                host.invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                private var canceled = false

                override fun onAnimationCancel(animation: Animator) {
                    canceled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (!canceled) {
                        onEnd?.run()
                    }
                }
            })

            start()
        }
    }

    override fun draw(canvas: Canvas) {
        if (progress <= 0f || fade <= 0f) {
            return
        }

        shape.rewind()
        outline.trace(shape, side)
        shape.computeBounds(shapeBounds, true)
        measure.setPath(shape, true)

        val length = measure.length
        if (length <= 0f) {
            return
        }

        // Distances are measured along the outline. The arrow sits at `tip`; the frame starts
        // on the other side, half an outline away, and stops short of the base of the arrow.
        val tip = tipDistance(length)
        val halfBase = min(ARROW_HALF_WIDTH, length * MAX_BASE)
        val branch = length / 2 - halfBase
        val reach = length / 2 * progress
        // Once both sides reach the base, they turn towards the tip
        val closing = ((reach - branch) / halfBase).coerceIn(0f, 1f)

        measure.getPosTan(tip, point, null)
        val tipX = point[0] + side.x * ARROW_HEIGHT * arrow
        val tipY = point[1] + side.y * ARROW_HEIGHT * arrow

        drawn.rewind()

        if (closing > 0f) {
            measure.getPosTan(wrap(tip + halfBase, length), point, null)
            drawn.moveTo(lerp(point[0], tipX, closing), lerp(point[1], tipY, closing))
            // A segment that does not start with a move is drawn from the current point,
            // which has to be where the segment starts
            drawn.lineTo(point[0], point[1])
        }

        val start = tip + length / 2
        appendSegment(start - min(reach, branch), start + min(reach, branch), length, closing <= 0f)

        if (closing > 0f) {
            measure.getPosTan(wrap(tip - halfBase, length), point, null)
            drawn.lineTo(lerp(point[0], tipX, closing), lerp(point[1], tipY, closing))

            if (closing >= 1f) {
                drawn.close()
            }
        }

        paint.alpha = (OPAQUE * fade).toInt()
        canvas.drawPath(drawn, paint)
    }

    // The point of the outline closest to the middle of the side the arrow is on
    private fun tipDistance(length: Float): Float {
        // A point well outside the outline, straight out of the middle of that side
        val targetX = shapeBounds.centerX() + side.x * shapeBounds.width() * FAR
        val targetY = shapeBounds.centerY() + side.y * shapeBounds.height() * FAR

        fun offTarget(distance: Float): Float {
            measure.getPosTan(wrap(distance, length), point, null)

            val x = point[0] - targetX
            val y = point[1] - targetY
            return x * x + y * y
        }

        val step = length / SAMPLES
        var best = 0f
        var bestOff = Float.MAX_VALUE

        for (i in 0 until SAMPLES) {
            val off = offTarget(i * step)

            if (off < bestOff) {
                bestOff = off
                best = i * step
            }
        }

        // Narrow down between the neighbours of the best sample
        var low = best - step
        var high = best + step

        repeat(REFINEMENTS) {
            val third = (high - low) / THIRDS

            if (offTarget(low + third) < offTarget(high - third)) {
                high -= third
            } else {
                low += third
            }
        }

        return wrap((low + high) / 2, length)
    }

    // Adds the part of the outline between two distances, which may go past its end
    private fun appendSegment(from: Float, to: Float, length: Float, startWithMove: Boolean) {
        val start = wrap(from, length)
        val end = start + (to - from)

        if (end <= length) {
            measure.getSegment(start, end, drawn, startWithMove)
        } else {
            measure.getSegment(start, length, drawn, startWithMove)
            measure.getSegment(0f, end - length, drawn, false)
        }
    }

    private fun wrap(distance: Float, length: Float): Float = ((distance % length) + length) % length

    private fun lerp(from: Float, to: Float, fraction: Float): Float = from + (to - from) * fraction

    override fun setAlpha(alpha: Int) {
        // The frame fades on its own
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        // Not tinted
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        /**
         * A rounded rectangle just inside the bounds of [view], which leaves room for the arrow:
         * for a block whose surroundings may clip what is drawn outside of it.
         */
        @JvmStatic
        fun inside(view: View, cornerRadius: Float) = Outline { path, side ->
            roundRect(path, 0f, 0f, view.width.toFloat(), view.height.toFloat(), cornerRadius, side)
        }

        /**
         * Adds to [path] the largest rounded rectangle that fits in the given bounds with
         * the line of the frame and the arrow on [side].
         */
        @JvmStatic
        @Suppress("LongParameterList")
        fun roundRect(
            path: Path,
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
            cornerRadius: Float,
            side: Side
        ) {
            val inset = STROKE / 2
            val insideLeft = left + inset + if (side == Side.LEFT) ARROW_HEIGHT else 0f
            val insideTop = top + inset + if (side == Side.ABOVE) ARROW_HEIGHT else 0f
            val insideRight = right - inset - if (side == Side.RIGHT) ARROW_HEIGHT else 0f
            val insideBottom = bottom - inset - if (side == Side.BELOW) ARROW_HEIGHT else 0f
            val radius = min(cornerRadius, min(insideRight - insideLeft, insideBottom - insideTop) / 2)

            path.addRoundRect(
                insideLeft, insideTop, insideRight, insideBottom, radius, radius, Path.Direction.CW
            )
        }

        /** Width of the line of the frame. */
        @JvmField
        val STROKE = Measurements.dpToPx(2f).toFloat()

        /** How far the arrow sticks out of the frame. */
        @JvmField
        val ARROW_HEIGHT = Measurements.dpToPx(8f).toFloat()

        private val ARROW_HALF_WIDTH = Measurements.dpToPx(9f).toFloat()

        // Largest share of the outline half of the base of the arrow can take
        private const val MAX_BASE = 0.08f

        // A tap ends before the frame starts to show
        private const val TAP_DELAY = 120L
        private const val CLOSING_DURATION = 160L
        private const val ARROW_DURATION = 140L
        private const val FADE_DURATION = 180L

        private const val OPAQUE = 255
        private const val SAMPLES = 64
        private const val FAR = 1.5f
        private const val REFINEMENTS = 24
        private const val THIRDS = 3
    }
}
