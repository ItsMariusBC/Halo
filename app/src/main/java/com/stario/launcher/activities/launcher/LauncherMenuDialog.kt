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
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.stario.launcher.activities.settings.Label
import com.stario.launcher.activities.settings.Section
import com.stario.launcher.activities.settings.rowBackground
import com.stario.launcher.themes.DmSansMedium
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.dialogs.ActionDialog

private const val ENTRIES_PER_ROW = 3

/**
 * The menu of the home screen: it slides up from the bottom of the screen and leads to the
 * pages where the launcher is set up.
 */
class LauncherMenuDialog(
    activity: ThemedActivity,
    private val entries: List<Entry>
) : ActionDialog(activity) {
    class Entry(@StringRes val label: Int, @DrawableRes val icon: Int, val action: Runnable)

    override fun inflateContent(inflater: LayoutInflater): View =
        ComposeView(activity).apply {
            setContent {
                StarioTheme(activity) {
                    LauncherMenu(entries) { entry ->
                        dismiss()
                        // Once the sheet is on its way out
                        activity.window.decorView.post(entry.action)
                    }
                }
            }
        }

    override fun blurBehind(): Boolean = true

    override fun getDesiredInitialState(): Int = BottomSheetBehavior.STATE_EXPANDED
}

@Composable
private fun LauncherMenu(entries: List<LauncherMenuDialog.Entry>, onEntry: (LauncherMenuDialog.Entry) -> Unit) {
    Column(Modifier.padding(20.dp)) {
        Section {
            entries.chunked(ENTRIES_PER_ROW).forEach { row ->
                // Every entry of a row is as tall as the one with the longest label
                Row(
                    modifier = Modifier.height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    row.forEach { entry ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .rowBackground(onClick = { onEntry(entry) })
                                .padding(horizontal = 4.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(painterResource(entry.icon), null, Modifier.size(28.dp))
                            Spacer(Modifier.size(10.dp))
                            Label(
                                stringResource(entry.label),
                                Modifier.fillMaxWidth(),
                                size = 14.sp,
                                font = DmSansMedium,
                                tight = false,
                                align = TextAlign.Center
                            )
                        }
                    }

                    repeat(ENTRIES_PER_ROW - row.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
