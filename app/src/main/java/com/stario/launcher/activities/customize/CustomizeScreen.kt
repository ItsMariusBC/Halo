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

package com.stario.launcher.activities.customize

import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stario.launcher.R
import com.stario.launcher.activities.settings.ActionRow
import com.stario.launcher.activities.settings.CollapsingHeaderLayout
import com.stario.launcher.activities.settings.Label
import com.stario.launcher.activities.settings.RowIcon
import com.stario.launcher.activities.settings.Section
import com.stario.launcher.activities.settings.SectionTitle
import com.stario.launcher.activities.settings.SwitchRow
import com.stario.launcher.activities.settings.ViewCenterVertically
import com.stario.launcher.activities.settings.rowBackground
import com.stario.launcher.blocks.Block
import com.stario.launcher.themes.DmSansMedium
import com.stario.launcher.themes.DmSansRegular
import com.stario.launcher.themes.viewTextStyle
import com.stario.launcher.ui.common.fadingEdges

/** A page laid out like the Settings screen: a title that collapses, then the content. */
@Composable
fun CustomizeScreen(
    page: CustomizePage,
    statusBarHeight: Int,
    navigationBarHeight: Int,
    landscape: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val title = stringResource(page.title)

    Box(
        Modifier
            .fillMaxSize()
            .padding(
                top = with(density) { statusBarHeight.toDp() },
                bottom = with(density) { navigationBarHeight.toDp() }
            )
            .fadingEdges(bottom = 20.dp)
    ) {
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            // Scroll position and header start over when the orientation changes
            key(landscape) {
                if (landscape) {
                    Box(Modifier.fillMaxSize().fadingEdges(top = 20.dp)) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            PageContent(title, content)
                        }
                    }
                } else {
                    CollapsingHeaderLayout(title = title) {
                        PageContent(null, content)
                    }
                }
            }
        }
    }
}

// In landscape there is no room for the header, so the title leads the content
@Composable
private fun PageContent(title: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 500.dp)
            .padding(start = 20.dp, top = 15.dp, end = 20.dp, bottom = 20.dp)
    ) {
        if (title != null) {
            BasicText(
                text = title,
                style = viewTextStyle(30.sp, DmSansMedium, MaterialTheme.colorScheme.onSurface, true),
                modifier = Modifier.padding(start = 10.dp, bottom = 20.dp)
            )
        }

        content()
    }
}

/** What a page that is not built yet says in place of its content. */
@Composable
private fun ComingSoon(text: Int) {
    Section {
        Box(
            Modifier
                .rowBackground()
                .padding(20.dp)
        ) {
            Label(stringResource(text), size = 16.sp, font = DmSansRegular, tight = false)
        }
    }
}

@Composable
fun WallpapersPage(onSystemWallpapers: () -> Unit) {
    ComingSoon(R.string.wallpapers_soon)

    Spacer(Modifier.height(20.dp))
    Section {
        ActionRow(R.drawable.ic_palette, stringResource(R.string.wallpaper), onSystemWallpapers)
    }
}

@Composable
fun ThemesPage() {
    ComingSoon(R.string.themes_soon)
}

@Composable
fun BlocksPage(
    visible: Map<Block, Boolean>,
    onVisibleChange: (Block, Boolean) -> Unit,
    onClockSettings: () -> Unit
) {
    SectionTitle(R.string.home, first = true)
    Section {
        Block.entries.filter { it.available }.forEach { block ->
            if (block.visibilityKey != null) {
                SwitchRow(block.icon, stringResource(block.label), visible[block] ?: true) {
                    onVisibleChange(block, it)
                }
            } else {
                BlockRow(block, enabled = true)
            }
        }
    }

    SectionTitle(R.string.clock)
    Section {
        ActionRow(R.drawable.ic_watch, stringResource(R.string.clock_settings), onClockSettings)
    }

    SectionTitle(R.string.coming_soon)
    Section {
        Block.entries.filterNot { it.available }.forEach { block ->
            BlockRow(block, enabled = false)
        }
    }
}

@Composable
private fun BlockRow(block: Block, enabled: Boolean) {
    Row(
        modifier = Modifier
            .rowBackground(enabled)
            .padding(15.dp),
        verticalAlignment = ViewCenterVertically
    ) {
        RowIcon(block.icon)
        Label(stringResource(block.label), Modifier.weight(1f))
    }
}
