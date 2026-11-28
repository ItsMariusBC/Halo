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

package com.stario.launcher.activities.launcher

import android.view.LayoutInflater
import android.view.View
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.stario.launcher.R
import com.stario.launcher.activities.customize.CustomizePage
import com.stario.launcher.activities.launcher.widgets.ClockWidget
import com.stario.launcher.activities.launcher.widgets.SearchWidget
import com.stario.launcher.activities.settings.Label
import com.stario.launcher.activities.settings.RowIcon
import com.stario.launcher.activities.settings.Section
import com.stario.launcher.activities.settings.ViewCenterVertically
import com.stario.launcher.activities.settings.dialogs.ClockDialog
import com.stario.launcher.activities.settings.rowBackground
import com.stario.launcher.themes.DmSansMedium
import com.stario.launcher.themes.DmSansRegular
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.themes.viewTextStyle
import com.stario.launcher.ui.dialogs.ActionDialog

/**
 * The menu of the home screen: a sheet that slides up from the bottom of the screen, with
 * the settings of the home screen at hand and the way to the pages of the launcher.
 */
class LauncherMenuDialog(
    activity: ThemedActivity,
    private val actions: Actions
) : ActionDialog(activity) {
    /** What the launcher does for the entries that leave the sheet. */
    interface Actions {
        fun openSettings()

        fun openPage(page: CustomizePage)

        fun rearrange()
    }

    override fun inflateContent(inflater: LayoutInflater): View {
        val settings = activity.applicationContext.settings

        return ComposeView(activity).apply {
            setContent {
                StarioTheme(activity) {
                    var clock by remember {
                        mutableStateOf(settings.getBoolean(ClockWidget.CLOCK_WIDGET_KEY, true))
                    }
                    var search by remember {
                        mutableStateOf(settings.getBoolean(SearchWidget.SEARCH_WIDGET_KEY, true))
                    }

                    LauncherMenu(
                        clock = clock,
                        onClock = {
                            clock = it
                            settings.edit { putBoolean(ClockWidget.CLOCK_WIDGET_KEY, it) }
                        },
                        search = search,
                        onSearch = {
                            search = it
                            settings.edit { putBoolean(SearchWidget.SEARCH_WIDGET_KEY, it) }
                        },
                        onClockSettings = { leave { ClockDialog(activity).show() } },
                        onRearrange = { leave(actions::rearrange) },
                        onPage = { page -> leave { actions.openPage(page) } },
                        onSettings = { leave(actions::openSettings) }
                    )
                }
            }
        }
    }

    // Closes the sheet, then acts once it is on its way out
    private fun leave(action: () -> Unit) {
        dismiss()
        activity.window.decorView.post(action)
    }

    override fun blurBehind(): Boolean = true

    override fun getDesiredInitialState(): Int = BottomSheetBehavior.STATE_EXPANDED
}

@Composable
@Suppress("LongParameterList")
private fun LauncherMenu(
    clock: Boolean,
    onClock: (Boolean) -> Unit,
    search: Boolean,
    onSearch: (Boolean) -> Unit,
    onClockSettings: () -> Unit,
    onRearrange: () -> Unit,
    onPage: (CustomizePage) -> Unit,
    onSettings: () -> Unit
) {
    Column(
        Modifier
            .nestedScroll(rememberNestedScrollInteropConnection())
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        BasicText(
            text = stringResource(R.string.home),
            style = viewTextStyle(26.sp, DmSansMedium, MaterialTheme.colorScheme.onSurface, true),
            modifier = Modifier.padding(start = 10.dp, top = 4.dp, bottom = 20.dp)
        )

        // What is on the home screen
        Section {
            MenuRow(R.drawable.ic_watch, stringResource(R.string.clock_settings), onClick = onClockSettings)
            MenuRow(
                R.drawable.ic_watch, stringResource(R.string.clock),
                stringResource(R.string.show_on_home), checked = clock, onClick = { onClock(!clock) }
            )
            MenuRow(
                R.drawable.ic_search, stringResource(R.string.search),
                stringResource(R.string.show_on_home), checked = search, onClick = { onSearch(!search) }
            )
            MenuRow(
                CustomizePage.BLOCKS.icon, stringResource(R.string.add_block),
                stringResource(R.string.blocks_hint), onClick = { onPage(CustomizePage.BLOCKS) }
            )
            MenuRow(R.drawable.ic_move, stringResource(R.string.rearrange), onClick = onRearrange)
        }

        Spacer(Modifier.height(20.dp))

        // How the launcher looks
        Section {
            MenuRow(
                CustomizePage.WALLPAPERS.icon, stringResource(R.string.wallpapers),
                stringResource(R.string.wallpapers_hint), onClick = { onPage(CustomizePage.WALLPAPERS) }
            )
            MenuRow(
                CustomizePage.THEMES.icon, stringResource(R.string.themes),
                stringResource(R.string.themes_hint), onClick = { onPage(CustomizePage.THEMES) }
            )
        }

        Spacer(Modifier.height(20.dp))

        Section {
            MenuRow(R.drawable.ic_settings, stringResource(R.string.settings), onClick = onSettings)
        }
    }
}

/**
 * A line of the menu: what it is about, then a switch when [checked] is given, or an arrow
 * when the line leads somewhere.
 */
@Composable
private fun MenuRow(
    @DrawableRes icon: Int,
    title: String,
    detail: String? = null,
    checked: Boolean? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .rowBackground(onClick = onClick)
            .heightIn(min = 62.dp)
            .padding(horizontal = 15.dp, vertical = 8.dp),
        verticalAlignment = ViewCenterVertically
    ) {
        RowIcon(icon)
        Spacer(Modifier.width(4.dp))

        Column(Modifier.weight(1f)) {
            Label(title, Modifier.fillMaxWidth())

            if (detail != null) {
                Label(detail, Modifier.fillMaxWidth(), size = 15.sp, font = DmSansRegular, tight = false)
            }
        }

        Spacer(Modifier.width(10.dp))

        if (checked != null) {
            Switch(checked, null)
        } else {
            Image(painterResource(R.drawable.ic_chevron), null, Modifier.size(24.dp))
        }
    }
}
