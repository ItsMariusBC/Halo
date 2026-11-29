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

package com.stario.launcher.blocks

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.Measurements
import com.stario.launcher.ui.common.grid.DynamicGridLayout
import com.stario.launcher.ui.popup.PopupMenu

/**
 * A block of the home screen that can be added and removed.
 *
 * [HomeBlocks] gives it a place on the grid, the frame and the menu of a long press, and
 * tells it when it comes and goes.
 */
abstract class HomeBlock(protected val activity: ThemedActivity, val block: Block) {
    /**
     * Whether the view deals with touches itself, as a block that holds something to swipe
     * or tap inside it. It then calls [showMenu] on a long press. Otherwise the whole block
     * is one target: a tap calls [onClick], a long press opens the menu.
     */
    open val handlesTouches: Boolean = false

    /** Radius of the corners of the block, which its frame follows. */
    open val cornerRadius: Float = Measurements.dpToPx(CORNER_RADIUS_DP).toFloat()

    /**
     * How opaque the card behind the block is, from 0 to 1. Blocks written in Compose read
     * it while they draw, so they follow it on their own.
     */
    var backgroundOpacity by mutableFloatStateOf(1f)

    /** Opens the menu of the block. Set by [HomeBlocks]. */
    var showMenu: () -> Unit = {}

    /** Where the block goes the first time, and how small or large it may be, in cells. */
    abstract fun layoutData(id: String): DynamicGridLayout.ItemLayoutData

    abstract fun createView(): View

    /** The block is on the home screen: time to listen to what it shows. */
    open fun onAttached() = Unit

    open fun onDetached() = Unit

    open fun onClick() = Unit

    /** Entries of the menu that are specific to the block; the common ones come after. */
    open fun addMenuItems(menu: PopupMenu) = Unit

    companion object {
        const val CORNER_RADIUS_DP = 28f
    }
}
