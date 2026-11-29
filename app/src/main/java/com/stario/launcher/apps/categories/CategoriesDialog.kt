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

package com.stario.launcher.apps.categories

import android.view.LayoutInflater
import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.stario.launcher.R
import com.stario.launcher.activities.settings.ActionRow
import com.stario.launcher.activities.settings.DetailRow
import com.stario.launcher.activities.settings.Section
import com.stario.launcher.activities.settings.SectionTitle
import com.stario.launcher.apps.CategoryManager
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.dialogs.ActionDialog
import java.util.UUID

/** Lists the categories, to create one or to change the name, the icon of one, or delete it. */
class CategoriesDialog(activity: ThemedActivity) : ActionDialog(activity) {
    override fun inflateContent(inflater: LayoutInflater): View = ComposeView(activity).apply {
        setContent {
            StarioTheme(activity) {
                // Bumped when a category comes back from its dialog, to read the list again
                var version by remember { mutableIntStateOf(0) }

                Categories(version) { identifier ->
                    val dialog = CategoryEditDialog(activity, identifier)

                    dialog.setOnDismissListener { version++ }
                    dialog.show()
                }
            }
        }
    }

    override fun blurBehind(): Boolean = true

    override fun getDesiredInitialState(): Int = BottomSheetBehavior.STATE_EXPANDED
}

@Composable
private fun Categories(version: Int, edit: (UUID?) -> Unit) {
    val manager = CategoryManager.getInstance()
    val categories = remember(version) { manager.choices }

    Column(
        Modifier
            .nestedScroll(rememberNestedScrollInteropConnection())
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        SectionTitle(R.string.categories, first = true)
        Section {
            categories.forEach { identifier ->
                val size = manager.get(identifier)?.size ?: 0

                DetailRow(
                    CategoryIcons.of(identifier),
                    manager.getCategoryName(identifier).orEmpty(),
                    if (size > 0) {
                        pluralStringResource(R.plurals.category_apps, size, size)
                    } else {
                        stringResource(R.string.category_empty)
                    },
                    { edit(identifier) }
                )
            }
        }

        Section {
            ActionRow(R.drawable.ic_add, stringResource(R.string.category_new)) { edit(null) }
        }
    }
}
