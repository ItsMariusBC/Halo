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

package com.stario.launcher.ui.common.frame

import android.graphics.RectF
import android.view.View
import com.stario.launcher.preferences.Vibrations
import com.stario.launcher.sheet.SheetsFocusController
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.Measurements
import com.stario.launcher.ui.common.frame.MenuFrame.Side
import com.stario.launcher.ui.popup.PopupMenu
import java.lang.ref.WeakReference
import kotlin.math.abs

/**
 * Gives a block its long-press menu: a [MenuFrame] is traced around the block while it is
 * held, and the menu opens where the arrow of the frame points.
 *
 * The menu goes on the side of the block where it covers the least of the other blocks:
 * under it, above it, to its left or to its right.
 *
 * @param host the view the frame is drawn on.
 * @param outline the shape of the block, in the coordinates of the host.
 */
class FramedMenu(
    private val activity: ThemedActivity,
    private val host: View,
    outline: MenuFrame.Outline
) {
    fun interface Factory {
        fun create(): PopupMenu
    }

    fun interface FramedListener {
        /** @param framed whether the frame is around the block, from the press to the end. */
        fun onFramedChanged(framed: Boolean)
    }

    /** Told when the frame comes and goes, for a block that has to hold still meanwhile. */
    var framedListener: FramedListener? = null

    private val frame = MenuFrame(
        host, activity.getAttributeData(androidx.appcompat.R.attr.colorPrimary), outline
    )
    private val anchor = RectF()
    private val menuBounds = RectF()
    private val candidate = RectF()
    private val overlap = RectF()
    private val screen = RectF()
    private val obstacles = ArrayList<RectF>()
    private val location = IntArray(2)
    private var opening = false

    init {
        all.add(WeakReference(this))
    }

    /**
     * Touch listener for a view that sits in a [SheetsFocusController]. The frame starts to
     * form as soon as the view is pressed.
     */
    fun touchListener(onClick: View.OnClickListener?, menu: Factory): View.OnTouchListener =
        SheetsFocusController.createClickTouchListener(
            onClick,
            {
                open(menu.create())
                true
            },
            object : SheetsFocusController.OnLongClickEventListener {
                override fun onDown(duration: Long) {
                    opening = false
                    framedListener?.onFramedChanged(true)
                    frame.form(duration, place(Measurements.dpToPx(TYPICAL_MENU_HEIGHT_DP.toFloat())))
                }

                override fun onFinished() {
                    // Released before the long press: the frame only stays for the menu
                    if (!opening) {
                        frame.hide()
                        framedListener?.onFramedChanged(false)
                    }
                }
            }
        )

    /**
     * Frames the block, then opens [menu]. For views that detect the long press themselves.
     *
     * @param onDismiss called when the menu closes; the menu's own dismiss listener is taken.
     */
    @JvmOverloads
    fun open(menu: PopupMenu, interceptTouches: Boolean = false, onDismiss: Runnable? = null) {
        Vibrations.getInstance().vibrate()

        opening = true
        framedListener?.onFramedChanged(true)

        // Leaves the place of the menu in menuBounds
        val side = place(menu.measureHeight())

        menu.setOnDismissListener {
            frame.hide()
            framedListener?.onFramedChanged(false)
            onDismiss?.run()
        }
        frame.point(side) {
            menu.showAt(
                activity, host, menuBounds.left.toInt(), menuBounds.top.toInt(),
                PopupMenu.PIVOT_CENTER_HORIZONTAL, interceptTouches
            )
        }
    }

    /**
     * Picks the side the menu opens on, and leaves its place in [menuBounds].
     *
     * Each side is tried with the menu centred on the arrow, then slid along the block just
     * enough to clear the other blocks. The place that covers the least of them wins; among
     * equals, the one closest to centred, then the first side in the order of [Side].
     */
    private fun place(menuHeight: Int): Side {
        val margin = Measurements.dpToPx(PopupMenu.SCREEN_MARGIN_DP.toFloat()).toFloat()
        val decor = activity.window.decorView

        screen.set(
            margin,
            Measurements.getSysUIHeight() + margin,
            decor.width - margin,
            decor.height - Measurements.getNavHeight() - margin
        )
        collectObstacles()

        var bestSide = Side.BELOW
        var bestSlide = 0f
        var bestCovered = Float.MAX_VALUE
        var found = false

        for (side in Side.entries) {
            locate(side, menuHeight)

            for (slide in slides(side)) {
                candidate.set(menuBounds)
                candidate.offset(slide * abs(side.y), slide * abs(side.x))

                if (!screen.contains(candidate)) {
                    continue
                }

                val covered = covered(candidate)
                val better = covered < bestCovered - 1 ||
                        (covered < bestCovered + 1 && abs(slide) < abs(bestSlide) - 1)

                if (!found || better) {
                    found = true
                    bestSide = side
                    bestSlide = slide
                    bestCovered = covered
                }
            }
        }

        locate(bestSide, menuHeight)

        if (found) {
            menuBounds.offset(bestSlide * abs(bestSide.y), bestSlide * abs(bestSide.x))
        } else {
            // Nowhere fits: under the block, pushed back into the screen
            menuBounds.offsetTo(
                menuBounds.left.coerceIn(screen.left, maxOf(screen.left, screen.right - menuBounds.width())),
                menuBounds.top.coerceIn(screen.top, maxOf(screen.top, screen.bottom - menuBounds.height()))
            )
        }

        return bestSide
    }

    /**
     * How far the menu, now centred in [menuBounds], may be moved along the block: not at all,
     * or just past each end of the screen and of the blocks in its way. The arrow keeps
     * pointing at the menu.
     */
    private fun slides(side: Side): List<Float> {
        val along = side.x == 0
        val start = if (along) menuBounds.left else menuBounds.top
        val end = if (along) menuBounds.right else menuBounds.bottom
        val limit = (end - start) / 2 - Measurements.dpToPx(ARROW_KEEP_DP.toFloat())
        val gap = Measurements.dpToPx(PopupMenu.PADDING.toFloat()).toFloat()

        val slides = arrayListOf(0f)

        fun consider(slide: Float) {
            if (abs(slide) <= limit) {
                slides.add(slide)
            }
        }

        consider((if (along) screen.left else screen.top) - start)
        consider((if (along) screen.right else screen.bottom) - end)

        for (obstacle in obstacles) {
            if (RectF.intersects(obstacle, menuBounds)) {
                consider((if (along) obstacle.left else obstacle.top) - gap - end)
                consider((if (along) obstacle.right else obstacle.bottom) + gap - start)
            }
        }

        return slides
    }

    private fun covered(place: RectF): Float {
        var area = 0f

        for (obstacle in obstacles) {
            if (overlap.setIntersect(obstacle, place)) {
                area += overlap.width() * overlap.height()
            }
        }

        return area
    }

    // The other blocks of the same window, in window coordinates
    private fun collectObstacles() {
        obstacles.clear()

        val iterator = all.iterator()
        while (iterator.hasNext()) {
            val other = iterator.next().get()

            if (other == null) {
                iterator.remove()
            } else if (other !== this && other.host.isShown && other.host.rootView === host.rootView) {
                val bounds = RectF()

                other.frame.blockBounds(bounds)
                other.host.getLocationInWindow(location)
                bounds.offset(location[0].toFloat(), location[1].toFloat())
                obstacles.add(bounds)
            }
        }
    }

    /** Where the menu goes on a side, centred on the arrow, in window coordinates. */
    private fun locate(side: Side, menuHeight: Int) {
        frame.anchor(side, anchor)
        host.getLocationInWindow(location)
        anchor.offset(location[0].toFloat(), location[1].toFloat())

        val width = Measurements.dpToPx(PopupMenu.WIDTH.toFloat()).toFloat()
        val gap = Measurements.dpToPx(PopupMenu.PADDING.toFloat()).toFloat()

        val left = when (side) {
            Side.LEFT -> anchor.left - gap - width
            Side.RIGHT -> anchor.right + gap
            else -> anchor.centerX() - width / 2
        }
        val top = when (side) {
            Side.BELOW -> anchor.bottom + gap
            Side.ABOVE -> anchor.top - gap - menuHeight
            else -> anchor.centerY() - menuHeight / 2f
        }

        menuBounds.set(left, top, left + width, top + menuHeight)
    }

    private companion object {
        // Used to pick a side before the menu exists; a menu of two or three entries
        const val TYPICAL_MENU_HEIGHT_DP = 150

        // How close to an end of the menu the arrow may point
        const val ARROW_KEEP_DP = 32

        // Every block with a framed menu: they keep out of the way of each other's menus
        val all = ArrayList<WeakReference<FramedMenu>>()
    }
}
