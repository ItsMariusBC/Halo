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
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.stario.launcher.R
import com.stario.launcher.activities.customize.CustomizePage
import com.stario.launcher.activities.settings.Label
import com.stario.launcher.activities.settings.Section
import com.stario.launcher.activities.settings.ViewCenterVertically
import com.stario.launcher.activities.settings.rowBackground
import com.stario.launcher.themes.DmSansRegular
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.themes.viewTextStyle
import com.stario.launcher.ui.common.text.WaveUnderlineTextView
import com.stario.launcher.ui.dialogs.ActionDialog

// Each line comes in a little after the one above it
private const val ENTRANCE_MILLIS = 320
private const val ENTRANCE_STAGGER_MILLIS = 45
private val EntranceOffset = 18.dp

/**
 * The menu of the home screen: a sheet that slides up from the bottom of the screen and
 * leads to the pages where the launcher is set up.
 */
class LauncherMenuDialog(
    activity: ThemedActivity,
    private val actions: Actions
) : ActionDialog(activity) {
    /** What the launcher does when an entry is picked. */
    interface Actions {
        fun openSettings()

        fun openPage(page: CustomizePage)

        fun rearrange()
    }

    override fun inflateContent(inflater: LayoutInflater): View =
        ComposeView(activity).apply {
            setContent {
                StarioTheme(activity) {
                    LauncherMenu(
                        onRearrange = { leave(actions::rearrange) },
                        onPage = { page -> leave { actions.openPage(page) } },
                        onSettings = { leave(actions::openSettings) }
                    )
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
private fun LauncherMenu(
    onRearrange: () -> Unit,
    onPage: (CustomizePage) -> Unit,
    onSettings: () -> Unit
) {
    Column(
        Modifier
            .nestedScroll(rememberNestedScrollInteropConnection())
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 6.dp, end = 20.dp, bottom = 20.dp)
    ) {
        // The title with its wave, as on the application page
        AndroidView(
            factory = { context ->
                LayoutInflater.from(context).inflate(
                    R.layout.drawer_category_title, FrameLayout(context), false
                ) as WaveUnderlineTextView
            },
            update = { view -> view.setText(R.string.home) },
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 14.dp)
        )

        // The blocks of the home screen
        Section {
            MenuRow(
                position = 0, CustomizePage.BLOCKS.icon, stringResource(R.string.add_block),
                stringResource(R.string.blocks_hint)
            ) { onPage(CustomizePage.BLOCKS) }
            MenuRow(
                position = 1, R.drawable.ic_move, stringResource(R.string.rearrange),
                stringResource(R.string.rearrange_hint), onRearrange
            )
        }

        Spacer(Modifier.height(14.dp))

        // How the launcher looks
        Section {
            MenuRow(
                position = 2, CustomizePage.WALLPAPERS.icon, stringResource(R.string.wallpapers),
                stringResource(R.string.wallpapers_hint)
            ) { onPage(CustomizePage.WALLPAPERS) }
            MenuRow(
                position = 3, CustomizePage.THEMES.icon, stringResource(R.string.themes),
                stringResource(R.string.themes_hint)
            ) { onPage(CustomizePage.THEMES) }
        }

        Spacer(Modifier.height(14.dp))

        Section {
            MenuRow(
                position = 4, R.drawable.ic_settings, stringResource(R.string.settings),
                stringResource(R.string.settings_hint), onSettings
            )
        }
    }
}

/**
 * A line of the menu: its icon in a badge, what it leads to, and an arrow.
 *
 * @param position place of the line in the menu, which sets when it comes in.
 */
@Composable
private fun MenuRow(
    position: Int,
    @DrawableRes icon: Int,
    title: String,
    detail: String,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val entrance = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        entrance.animateTo(
            1f,
            tween(ENTRANCE_MILLIS, position * ENTRANCE_STAGGER_MILLIS, FastOutSlowInEasing)
        )
    }

    Row(
        modifier = Modifier
            .graphicsLayer {
                alpha = entrance.value
                translationY = (1 - entrance.value) * EntranceOffset.toPx()
            }
            .rowBackground(onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = ViewCenterVertically
    ) {
        Box(
            Modifier
                .size(44.dp)
                .background(colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painterResource(icon), null, Modifier.size(22.dp),
                colorFilter = ColorFilter.tint(colors.onPrimaryContainer)
            )
        }

        Spacer(Modifier.width(14.dp))

        Column(Modifier.weight(1f)) {
            Label(title, Modifier.fillMaxWidth(), size = 19.sp)
            BasicText(
                text = detail,
                style = viewTextStyle(14.sp, DmSansRegular, colors.secondary),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.width(10.dp))
        Image(painterResource(R.drawable.ic_chevron), null, Modifier.size(22.dp))
    }
}
