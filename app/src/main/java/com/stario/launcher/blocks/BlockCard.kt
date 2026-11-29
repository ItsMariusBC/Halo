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

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.stario.launcher.activities.settings.Section
import com.stario.launcher.activities.settings.SectionTitle
import com.stario.launcher.activities.settings.dialogs.OPAQUE
import com.stario.launcher.Stario
import com.stario.launcher.activities.settings.dialogs.OpacityRow
import com.stario.launcher.preferences.Entry
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.dialogs.ActionDialog

/**
 * The card a block is drawn on: the surface of the theme, with rounded corners and a thin
 * edge, as opaque as the user set it for this block.
 *
 * @param edge how visible the thin edge is, from 0 to 1, for a block whose own background
 * takes the whole card.
 */
@Composable
fun Modifier.blockCard(opacity: Float, edge: Float = 1f): Modifier {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(HomeBlock.CORNER_RADIUS_DP.dp)

    return this
        .clip(shape)
        .background(colors.surfaceContainer.copy(alpha = opacity))
        .border(1.dp, colors.surfaceContainerHigh.copy(alpha = opacity * edge), shape)
}

/** How opaque the background of each block is, from 0 to 1, kept in `Entry.BLOCKS`. */
object BlockBackgrounds {
    private const val KEY = "com.stario.BLOCK_BACKGROUND."

    @JvmStatic
    fun get(context: Context, block: Block): Float =
        (context.applicationContext as Stario).getSharedPreferences(Entry.BLOCKS)
            .getFloat(KEY + block.name, 1f)

    @JvmStatic
    fun set(context: Context, block: Block, opacity: Float) =
        (context.applicationContext as Stario).getSharedPreferences(Entry.BLOCKS)
            .edit { putFloat(KEY + block.name, opacity) }
}

/** Opens the background setting of a block from its menu, and keeps what is chosen. */
class BackgroundDialog(
    activity: ThemedActivity,
    private val block: Block,
    private val onOpacity: OnOpacity
) : ActionDialog(activity) {
    fun interface OnOpacity {
        fun onOpacity(opacity: Float)
    }

    override fun inflateContent(inflater: LayoutInflater): View =
        ComposeView(activity).apply {
            setContent {
                StarioTheme(activity) {
                    Column(Modifier.padding(20.dp)) {
                        SectionTitle(block.label, first = true)
                        Section {
                            OpacityRow((BlockBackgrounds.get(activity, block) * OPAQUE).toInt()) { alpha ->
                                val opacity = alpha / OPAQUE.toFloat()

                                BlockBackgrounds.set(activity, block, opacity)
                                onOpacity.onOpacity(opacity)
                            }
                        }
                    }
                }
            }
        }

    override fun blurBehind(): Boolean = false

    override fun getDesiredInitialState(): Int = BottomSheetBehavior.STATE_EXPANDED
}
