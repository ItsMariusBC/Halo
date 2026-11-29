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

package com.stario.launcher.activities.customize

import android.app.ActivityOptions
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.edit
import com.stario.launcher.activities.launcher.widgets.pins.PinnedCategory
import com.stario.launcher.activities.settings.dialogs.ClockDialog
import com.stario.launcher.activities.settings.dialogs.pin.PinnedCategoryDialog
import com.stario.launcher.blocks.Block
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.Measurements

/**
 * Hosts one [CustomizePage]: wallpapers, themes or blocks. The page comes in the [PAGE] extra.
 */
class Customize : ThemedActivity() {
    private val blocks = mutableStateMapOf<Block, Boolean>()
    private var statusBarHeight by mutableIntStateOf(0)
    private var navigationBarHeight by mutableIntStateOf(0)
    private var landscape by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val page = CustomizePage.entries.firstOrNull { it.name == intent.getStringExtra(PAGE) }
            ?: CustomizePage.BLOCKS

        val view = ComposeView(this)
        view.isForceDarkAllowed = false
        view.isTransitionGroup = true

        setContentView(view)
        postponeEnterTransition()

        Block.entries.forEach { block ->
            block.visibilityKey?.let {
                blocks[block] = preferences(block).getBoolean(it, block.shownByDefault)
            }
        }

        Measurements.addStatusBarListener { value -> statusBarHeight = value }
        Measurements.addNavListener { value -> navigationBarHeight = value }
        landscape = Measurements.isLandscape()

        view.setContent {
            StarioTheme(this) {
                CustomizeScreen(page, statusBarHeight, navigationBarHeight, landscape) {
                    when (page) {
                        CustomizePage.WALLPAPERS -> WallpapersPage(::openSystemWallpapers)
                        CustomizePage.THEMES -> ThemesPage()
                        CustomizePage.BLOCKS -> BlocksPage(blocks, ::setBlockVisible) {
                            ClockDialog(this@Customize).show()
                        }
                    }
                }
            }
        }

        root.post(::startPostponedEnterTransition)
    }

    override fun onConfigurationChanged(configuration: Configuration) {
        super.onConfigurationChanged(configuration)

        landscape = Measurements.isLandscape()
    }

    // The home screen listens to these settings and adds or removes the block
    private fun setBlockVisible(block: Block, visible: Boolean) {
        val key = block.visibilityKey ?: return
        val preferences = preferences(block)

        // A pinned category needs a category first: the list to pick one from opens instead
        if (block == Block.PINNED_CATEGORY && visible && !PinnedCategory.hasCategory(preferences)) {
            PinnedCategoryDialog(this, preferences) { checked ->
                val shown = checked && PinnedCategory.hasCategory(preferences)

                preferences.edit { putBoolean(key, shown) }
                blocks[block] = shown
                shown
            }.show()

            return
        }

        preferences.edit { putBoolean(key, visible) }
        blocks[block] = visible
    }

    private fun preferences(block: Block): SharedPreferences =
        applicationContext.getSharedPreferences(block.entry)

    private fun openSystemWallpapers() {
        val intent = Intent(Intent.ACTION_SET_WALLPAPER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("com.android.wallpaper.LAUNCH_SOURCE", "app_launched_launcher")

        startActivity(intent, ActivityOptions.makeBasic().toBundle())
    }

    override fun isOpaque() = true

    override fun isAffectedByBackGesture() = true

    companion object {
        /** Name of the [CustomizePage] to show. */
        const val PAGE = "com.stario.CUSTOMIZE_PAGE"
    }
}
