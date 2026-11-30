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

package com.clyse.halo.activities.customize

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.clyse.halo.R

/** The pages of the launcher that the menu of the home screen opens. */
enum class CustomizePage(@StringRes val title: Int, @DrawableRes val icon: Int) {
    WALLPAPERS(R.string.wallpapers, R.drawable.ic_palette),
    THEMES(R.string.themes, R.drawable.ic_theme),
    BLOCKS(R.string.blocks, R.drawable.ic_category)
}
