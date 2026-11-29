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

package com.stario.launcher.activities.settings.dialogs.pin

import android.content.SharedPreferences
import android.view.LayoutInflater
import android.view.View
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.stario.launcher.R
import com.stario.launcher.activities.launcher.widgets.pins.PinnedCategory
import com.stario.launcher.activities.settings.ActionRow
import com.stario.launcher.activities.settings.DetailRow
import com.stario.launcher.activities.settings.Label
import com.stario.launcher.activities.settings.RowIcon
import com.stario.launcher.activities.settings.Section
import com.stario.launcher.activities.settings.SectionTitle
import com.stario.launcher.activities.settings.ViewCenterVertically
import com.stario.launcher.activities.settings.rowBackground
import com.stario.launcher.apps.CategoryManager
import com.stario.launcher.preferences.Entry
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.dialogs.ActionDialog
import java.util.UUID

/** Settings of the pinned category, opened from the block itself. */
class PinnedCategorySettingsDialog(activity: ThemedActivity) : ActionDialog(activity) {
    override fun inflateContent(inflater: LayoutInflater): View {
        val preferences = activity.applicationContext.getSharedPreferences(Entry.PINNED_CATEGORY)

        return ComposeView(activity).apply {
            setContent {
                StarioTheme(activity) {
                    PinnedCategorySettings(preferences) { onChosen -> chooseCategory(preferences, onChosen) }
                }
            }
        }
    }

    // The list of the categories, with the switch that shows the block
    private fun chooseCategory(preferences: SharedPreferences, onChosen: () -> Unit) {
        val dialog = PinnedCategoryDialog(activity, preferences) { checked ->
            val shown = checked && PinnedCategory.hasCategory(preferences)

            preferences.edit { putBoolean(PinnedCategory.PINNED_CATEGORY_VISIBLE, shown) }
            shown
        }

        dialog.setOnDismissListener { onChosen() }
        dialog.show()
    }

    override fun blurBehind(): Boolean = true

    override fun getDesiredInitialState(): Int = BottomSheetBehavior.STATE_EXPANDED
}

@Composable
private fun PinnedCategorySettings(
    preferences: SharedPreferences,
    chooseCategory: (onChosen: () -> Unit) -> Unit
) {
    var category by remember { mutableStateOf(categoryName(preferences)) }
    var mode by remember {
        mutableIntStateOf(preferences.getInt(PinnedCategory.PINNED_CATEGORY_MODE, PinnedCategory.MODE_FOLDER))
    }

    fun select(value: Int) {
        mode = value
        preferences.edit { putInt(PinnedCategory.PINNED_CATEGORY_MODE, value) }
    }

    Column(
        Modifier
            .nestedScroll(rememberNestedScrollInteropConnection())
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        SectionTitle(R.string.pinned_category, first = true)
        Section {
            val choose = { chooseCategory { category = categoryName(preferences) } }
            val name = category

            if (name != null) {
                DetailRow(R.drawable.ic_pin, stringResource(R.string.category), name, choose)
            } else {
                ActionRow(R.drawable.ic_pin, stringResource(R.string.category), choose)
            }
        }

        SectionTitle(R.string.pinned_category_mode)
        Section {
            ModeRow(R.drawable.ic_folder, R.string.pinned_category_mode_folder,
                mode == PinnedCategory.MODE_FOLDER) { select(PinnedCategory.MODE_FOLDER) }
            ModeRow(R.drawable.ic_scroll_pages, R.string.pinned_category_mode_scroll,
                mode == PinnedCategory.MODE_SCROLL) { select(PinnedCategory.MODE_SCROLL) }
        }
    }
}

@Composable
private fun ModeRow(@DrawableRes icon: Int, @StringRes label: Int, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .rowBackground(onClick = onSelect)
            .padding(7.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = ViewCenterVertically
    ) {
        RowIcon(icon)
        Label(stringResource(label), Modifier.weight(1f))
        RadioButton(selected, null)
    }
}

private fun categoryName(preferences: SharedPreferences): String? =
    preferences.getString(PinnedCategory.PINNED_CATEGORY, null)
        ?.takeIf { PinnedCategory.hasCategory(preferences) }
        ?.let { CategoryManager.getInstance().getCategoryName(UUID.fromString(it)) }
