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

package com.stario.launcher.activities.settings.dialogs

import android.view.LayoutInflater
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.stario.launcher.R
import com.stario.launcher.activities.settings.Label
import com.stario.launcher.activities.settings.Section
import com.stario.launcher.activities.settings.SectionTitle
import com.stario.launcher.activities.settings.rowBackground
import com.stario.launcher.themes.DmSansMedium
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.common.clock.SecondsStyle
import com.stario.launcher.ui.dialogs.ActionDialog

private const val STYLES_PER_ROW = 3

/** Plays the morphs of the clock on demand, one style at a time, to see what they look like. */
class MorphDemoDialog(activity: ThemedActivity, private val onPlay: OnPlay) : ActionDialog(activity) {
    fun interface OnPlay {
        /** @param toHours whether the minutes become the hour, rather than the seconds the minute. */
        fun play(style: SecondsStyle, toHours: Boolean)
    }

    override fun inflateContent(inflater: LayoutInflater): View = ComposeView(activity).apply {
        setContent {
            StarioTheme(activity) {
                MorphDemo { style, toHours ->
                    // The clock shows once the sheet is out of the way
                    dismiss()
                    onPlay.play(style, toHours)
                }
            }
        }
    }

    override fun blurBehind(): Boolean = true

    override fun getDesiredInitialState(): Int = BottomSheetBehavior.STATE_EXPANDED
}

@Composable
private fun MorphDemo(play: (SecondsStyle, Boolean) -> Unit) {
    Column(
        Modifier
            .nestedScroll(rememberNestedScrollInteropConnection())
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        SectionTitle(R.string.morph_to_minute, first = true)
        StyleButtons { play(it, false) }

        SectionTitle(R.string.morph_to_hour)
        StyleButtons { play(it, true) }
    }
}

@Composable
private fun StyleButtons(onClick: (SecondsStyle) -> Unit) {
    Section {
        SecondsStyle.entries.chunked(STYLES_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                row.forEach { style ->
                    Label(
                        stringResource(style.label),
                        Modifier
                            .weight(1f)
                            .rowBackground(onClick = { onClick(style) })
                            .padding(vertical = 18.dp)
                            .fillMaxWidth(),
                        size = 16.sp,
                        font = DmSansMedium,
                        tight = false,
                        align = TextAlign.Center
                    )
                }

                repeat(STYLES_PER_ROW - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
