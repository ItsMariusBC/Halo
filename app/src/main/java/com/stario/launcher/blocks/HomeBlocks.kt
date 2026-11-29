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

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.core.content.edit
import androidx.core.content.res.ResourcesCompat
import com.stario.launcher.R
import com.stario.launcher.blocks.battery.BatteryBlock
import com.stario.launcher.blocks.music.MusicBlock
import com.stario.launcher.preferences.Entry
import com.stario.launcher.blocks.widgets.RotatingWidgetsBlock
import com.stario.launcher.sheet.SheetsFocusController
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.Measurements
import com.stario.launcher.ui.common.frame.FramedMenu
import com.stario.launcher.ui.common.grid.DraggableGridItem
import com.stario.launcher.ui.common.grid.DynamicGridLayout
import com.stario.launcher.ui.popup.PopupMenu

/**
 * Puts on the home screen the [HomeBlock]s whose setting is on, and follows that setting:
 * turning a block on or off on the "Blocks" page adds or removes it right away.
 *
 * @param rearrange puts the home screen in rearrange mode.
 */
class HomeBlocks(
    private val activity: ThemedActivity,
    private val grid: DynamicGridLayout,
    private val rearrange: Runnable
) {
    private class Placed(val block: HomeBlock, val item: DraggableGridItem)

    private val settings: SharedPreferences = activity.applicationContext.settings
    private val preferences = activity.applicationContext.getSharedPreferences(Entry.BLOCKS)
    private val placed = HashMap<Block, Placed>()

    private val factories: Map<Block, () -> HomeBlock> = mapOf(
        Block.ROTATING_WIDGETS to { RotatingWidgetsBlock(activity) },
        Block.BATTERY to { BatteryBlock(activity) },
        Block.MUSIC to { MusicBlock(activity) }
    )

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        factories.keys.firstOrNull { it.visibilityKey == key }?.let { block ->
            grid.post { sync(block) }
        }
    }

    fun attach() {
        factories.keys.forEach(::sync)
        settings.registerOnSharedPreferenceChangeListener(listener)
    }

    fun detach() {
        settings.unregisterOnSharedPreferenceChangeListener(listener)
        placed.values.forEach { it.block.onDetached() }
        placed.clear()
    }

    private fun sync(block: Block) {
        val wanted = settings.getBoolean(block.visibilityKey, block.shownByDefault)
        val current = placed[block]

        if (wanted && current == null) {
            add(block)
        } else if (!wanted && current != null) {
            placed.remove(block)
            grid.removeItem(current.item)
            current.block.onDetached()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun add(block: Block) {
        val homeBlock = factories.getValue(block)()
        homeBlock.backgroundOpacity = preferences.getFloat(BACKGROUND + block.name, 1f)
        val item = DraggableGridItem(activity)
        item.itemId = ITEM_PREFIX + block.name

        val content = homeBlock.createView()
        // A block that is one target takes the touches of everything inside it; one that
        // deals with touches itself still has to keep the home screen from answering them
        val view = (if (homeBlock.handlesTouches) Guard(activity) else Shield(activity))
            .apply { addView(content) }
        item.addView(view)

        val menu = FramedMenu(activity, item) { path, _ ->
            val gap = Measurements.dpToPx(FRAME_GAP_DP).toFloat()
            val radius = homeBlock.cornerRadius + gap

            path.addRoundRect(
                view.left - gap, view.top - gap, view.right + gap, view.bottom + gap,
                radius, radius, Path.Direction.CW
            )
        }

        if (homeBlock.handlesTouches) {
            homeBlock.showMenu = { menu.open(createMenu(homeBlock)) }
        } else {
            view.setOnTouchListener(
                menu.touchListener({ homeBlock.onClick() }) { createMenu(homeBlock) }
            )
        }

        grid.addItem(item, homeBlock.layoutData(item.itemId))
        placed[block] = Placed(homeBlock, item)
        homeBlock.onAttached()
    }

    private fun createMenu(homeBlock: HomeBlock): PopupMenu {
        val menu = PopupMenu(activity)
        val resources = activity.resources

        homeBlock.addMenuItems(menu)

        menu.add(
            PopupMenu.Item(
                resources.getString(R.string.background),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_opacity, activity.theme)
            ) {
                BlockDialog(activity, homeBlock) { opacity ->
                    homeBlock.backgroundOpacity = opacity
                    preferences.edit { putFloat(BACKGROUND + homeBlock.block.name, opacity) }
                }.show()
            }
        )
        menu.add(
            PopupMenu.Item(
                resources.getString(R.string.remove_block),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_delete, activity.theme)
            ) { settings.edit { putBoolean(homeBlock.block.visibilityKey, false) } }
        )
        menu.add(
            PopupMenu.Item(
                resources.getString(R.string.rearrange),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_move, activity.theme)
            ) { view -> view.post(rearrange) }
        )

        return menu
    }

    /** Keeps the touches from the views inside it, so the block gets them as a whole. */
    private class Shield(context: Context) : FrameLayout(context) {
        override fun onInterceptTouchEvent(event: MotionEvent): Boolean = true
    }

    /**
     * Tells the home screen that a press on the block is not a press on the wallpaper, or a
     * long press would open the menu of the home screen along with the one of the block.
     */
    private class Guard(context: Context) : FrameLayout(context) {
        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                var ancestor = parent

                while (ancestor != null && ancestor !is SheetsFocusController) {
                    ancestor = ancestor.parent
                }

                (ancestor as? SheetsFocusController)?.cancelLongPress()
            }

            return super.dispatchTouchEvent(event)
        }
    }

    private companion object {
        const val ITEM_PREFIX = "Block."
        const val BACKGROUND = "com.stario.BLOCK_BACKGROUND."
        const val FRAME_GAP_DP = 3f
    }
}
