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
import com.stario.launcher.ui.popup.PopupMenu

/**
 * Gives a block its long-press menu: a [MenuFrame] is traced around the block while it is
 * held, and the menu opens where the arrow of the frame points, under the block when there is
 * room and above it otherwise.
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

    private val frame = MenuFrame(
        host, activity.getAttributeData(androidx.appcompat.R.attr.colorPrimary), outline
    )
    private val anchor = RectF()
    private val location = IntArray(2)
    private var opening = false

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
                    frame.form(duration, isMenuBelow(Measurements.dpToPx(TYPICAL_MENU_HEIGHT_DP.toFloat())))
                }

                override fun onFinished() {
                    // Released before the long press: the frame only stays for the menu
                    if (!opening) {
                        frame.hide()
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

        val below = isMenuBelow(menu.measureHeight())

        menu.setOnDismissListener {
            frame.hide()
            onDismiss?.run()
        }
        frame.point(below) {
            frame.anchor(below, anchor)
            menu.showCentered(
                activity, host, anchor, below, PopupMenu.PIVOT_CENTER_HORIZONTAL, interceptTouches
            )
        }
    }

    // Under the block if the menu fits there; otherwise on the side with the most room
    private fun isMenuBelow(menuHeight: Int): Boolean {
        frame.anchor(true, anchor)
        host.getLocationInWindow(location)

        val gap = Measurements.dpToPx(PopupMenu.PADDING.toFloat())
        val roomBelow = activity.window.decorView.height - Measurements.getNavHeight() -
                (location[1] + anchor.bottom) - gap

        frame.anchor(false, anchor)
        val roomAbove = location[1] + anchor.top - Measurements.getSysUIHeight() - gap

        return roomBelow >= menuHeight || roomBelow >= roomAbove
    }

    private companion object {
        // Used to pick a side before the menu exists; a menu of two or three entries
        const val TYPICAL_MENU_HEIGHT_DP = 150
    }
}
