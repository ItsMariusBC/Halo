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

package com.stario.launcher.sheet.drawer.category.bar

import com.stario.launcher.R
import com.stario.launcher.sheet.drawer.category.folder.Folder
import com.stario.launcher.ui.Measurements
import java.util.UUID

/**
 * The applications of one category, as a page of [CategoryBarPage]. It behaves like a
 * [Folder] but leaves the title to the header of the bar page, and fills the space it is given.
 */
class CategoryGridPage : Folder() {
    var category: UUID? = null
        private set

    fun show(identifier: UUID) {
        category = identifier

        updateCategory(identifier)
    }

    override fun hasTitle() = false

    override fun getListTopPadding(statusBarHeight: Int) = Measurements.dpToPx(LIST_PADDING_DP)

    override fun getListBottomPadding(searchBarSpace: Int) = Measurements.dpToPx(LIST_PADDING_DP)

    override fun getLayoutResID() = R.layout.drawer_category_grid

    private companion object {
        const val LIST_PADDING_DP = 8f
    }
}
