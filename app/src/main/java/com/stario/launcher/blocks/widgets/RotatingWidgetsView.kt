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

package com.stario.launcher.blocks.widgets

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.stario.launcher.R
import com.stario.launcher.blocks.HomeBlock
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.Measurements
import kotlin.math.abs

/**
 * Shows one widget at a time and tells a swipe to the side, a long press and a tap on the
 * empty block apart. Everything else goes to the widget.
 *
 * @param onSwipe called with +1 for the next widget (swipe to the left), -1 for the previous.
 */
@SuppressLint("ViewConstructor")
class RotatingWidgetsView(
    activity: ThemedActivity,
    private val onSwipe: (Int) -> Unit,
    private val onLongPress: () -> Unit,
    private val onEmptyClick: () -> Unit
) : FrameLayout(activity) {
    private val touchSlop = ViewConfiguration.get(activity).scaledTouchSlop
    private val swipeDistance = Measurements.dpToPx(SWIPE_DP)
    private val longPress = Runnable {
        held = true
        onLongPress()
    }

    private val card = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = activity.getAttributeData(com.google.android.material.R.attr.colorSurfaceContainer)
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = activity.getAttributeData(androidx.appcompat.R.attr.colorPrimary)
    }
    private val hint = TextView(activity).apply {
        setText(R.string.create_a_widget)
        setTextColor(activity.getAttributeData(com.google.android.material.R.attr.colorOnSurface))
        textSize = HINT_SP
        typeface = ResourcesCompat.getFont(activity, R.font.dm_sans_medium)
        gravity = Gravity.CENTER
        compoundDrawablePadding = Measurements.dpToPx(HINT_GAP_DP)
        setCompoundDrawablesRelativeWithIntrinsicBounds(0, R.drawable.ic_add, 0, 0)
    }

    /** How opaque the card of the empty block is, from 0 to 1. A widget draws its own. */
    var cardOpacity = 1f
        set(value) {
            field = value
            invalidate()
        }

    private var shown: View? = null
    private var count = 0
    private var position = 0

    private var downX = 0f
    private var downY = 0f
    private var swiping = false
    private var held = false

    init {
        setWillNotDraw(false)
        addView(hint, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    }

    /**
     * @param widget the widget to show, or null when the block is empty.
     * @param step +1 when it comes in from the right, -1 from the left, 0 at once.
     */
    fun show(widget: View?, step: Int, count: Int, position: Int) {
        this.count = count
        this.position = position
        hint.visibility = if (widget == null) VISIBLE else GONE
        invalidate()

        val previous = shown
        if (previous === widget) {
            return
        }
        shown = widget

        val slide = width * SLIDE * step

        if (previous != null) {
            previous.animate().cancel()

            if (step == 0) {
                removeView(previous)
            } else {
                previous.animate()
                    .translationX(-slide)
                    .alpha(0f)
                    .setDuration(SLIDE_MILLIS)
                    .withEndAction { removeView(previous) }
            }
        }

        if (widget != null) {
            widget.animate().cancel()
            (widget.parent as? FrameLayout)?.removeView(widget)
            addView(widget, 0, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

            widget.translationX = slide
            widget.alpha = if (step == 0) 1f else 0f
            widget.animate()
                .translationX(0f)
                .alpha(1f)
                .setInterpolator(DecelerateInterpolator())
                .setDuration(SLIDE_MILLIS)
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (shown == null) {
            val radius = Measurements.dpToPx(HomeBlock.CORNER_RADIUS_DP).toFloat()

            card.alpha = (OPAQUE * cardOpacity).toInt()
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, card)
        }
    }

    // One dot per widget, over the bottom of the one that is shown
    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)

        if (count < 2) {
            return
        }

        val radius = Measurements.dpToPx(DOT_RADIUS_DP).toFloat()
        val spacing = radius * DOT_SPACING
        val start = width / 2f - spacing * (count - 1) / 2
        val y = height - Measurements.dpToPx(DOT_MARGIN_DP).toFloat()

        for (i in 0 until count) {
            dot.alpha = if (i == position) OPAQUE else FAINT
            canvas.drawCircle(start + i * spacing, y, radius, dot)
        }
    }

    // While the finger is on a widget, this watches for a swipe or a long press and takes
    // the gesture over when it sees one
    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        track(event)

        return swiping || held
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Events come here directly once the gesture is taken over, or on the empty block
        if (event.actionMasked != MotionEvent.ACTION_DOWN) {
            track(event)
        }

        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val moved = event.x - downX

            if (swiping && abs(moved) > swipeDistance) {
                onSwipe(if (moved < 0) 1 else -1)
            } else if (!swiping && !held && shown == null) {
                onEmptyClick()
            }
        }

        return true
    }

    private fun track(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                swiping = false
                held = false

                // The pages of the launcher open with the same swipes: keep them for now
                parent?.requestDisallowInterceptTouchEvent(true)
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
            }

            MotionEvent.ACTION_MOVE -> {
                val movedX = abs(event.x - downX)
                val movedY = abs(event.y - downY)
                val undecided = !swiping && !held

                if (undecided && maxOf(movedX, movedY) > touchSlop) {
                    removeCallbacks(longPress)

                    if (movedX > movedY) {
                        swiping = true
                    } else {
                        // Up or down: the launcher may open a page after all
                        parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(longPress)
        }
    }

    private companion object {
        const val SWIPE_DP = 48f
        const val SLIDE = 0.35f
        const val SLIDE_MILLIS = 220L

        const val HINT_SP = 16f
        const val HINT_GAP_DP = 8f

        const val DOT_RADIUS_DP = 3f
        const val DOT_SPACING = 4f
        const val DOT_MARGIN_DP = 10f
        const val OPAQUE = 255
        const val FAINT = 90
    }
}
