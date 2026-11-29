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
@file:JvmName("CategoryPicker")

package com.stario.launcher.apps.categories

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stario.launcher.R
import com.stario.launcher.activities.settings.ActionRow
import com.stario.launcher.activities.settings.Label
import com.stario.launcher.activities.settings.RowIcon
import com.stario.launcher.activities.settings.Section
import com.stario.launcher.activities.settings.ViewCenterVertically
import com.stario.launcher.activities.settings.rowBackground
import com.stario.launcher.apps.CategoryManager
import com.stario.launcher.apps.LauncherApplication
import com.stario.launcher.apps.ProfileManager
import com.stario.launcher.themes.DmSansRegular
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import java.util.UUID

/**
 * Fills [view] with the categories the application can be put in: the automatic sorting,
 * every category, and a way to create one for it.
 */
fun attach(view: ComposeView, activity: ThemedActivity, application: LauncherApplication) {
    view.setContent {
        StarioTheme(activity) {
            // Bumped after each move, to read where the application is again
            var version by remember { mutableIntStateOf(0) }

            Picker(application, version, onMoved = { version++ }) { onCreated ->
                CategoryEditDialog(activity, null, onCreated).show()
            }
        }
    }
}

@Composable
private fun Picker(
    application: LauncherApplication,
    version: Int,
    onMoved: () -> Unit,
    create: ((UUID) -> Unit) -> Unit
) {
    val manager = CategoryManager.getInstance()
    val choices = remember(version) { manager.choices }
    val automatic = remember(version) { manager.isSortedAutomatically(application) }

    fun move(identifier: UUID?) {
        if (identifier == null) {
            manager.sortAutomatically(application)
        } else {
            manager.updateCategory(application, identifier)
        }

        ProfileManager.getInstance().notifyUpdate(application.info.packageName)
        onMoved()
    }

    Section {
        ChoiceRow(
            R.drawable.ic_restart,
            stringResource(R.string.category_automatic),
            manager.getCategoryName(manager.getAutomaticCategory(application)),
            automatic
        ) { move(null) }

        choices.forEach { identifier ->
            ChoiceRow(
                CategoryIcons.of(identifier),
                manager.getCategoryName(identifier).orEmpty(),
                null,
                !automatic && application.category == identifier
            ) { move(identifier) }
        }

        ActionRow(R.drawable.ic_add, stringResource(R.string.category_new)) {
            create { move(it) }
        }
    }
}

@Composable
private fun ChoiceRow(icon: Int, title: String, detail: String?, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .rowBackground(onClick = onSelect)
            .padding(7.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = ViewCenterVertically
    ) {
        RowIcon(icon)

        Column(Modifier.weight(1f)) {
            Label(title)

            if (detail != null) {
                Label(detail, Modifier.padding(top = 2.dp), size = 16.sp, font = DmSansRegular, tight = false)
            }
        }

        RadioButton(selected, null)
    }
}
