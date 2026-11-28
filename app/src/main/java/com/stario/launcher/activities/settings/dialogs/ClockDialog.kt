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

import android.graphics.Paint
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.slider.LabelFormatter
import com.google.android.material.slider.Slider
import com.stario.launcher.R
import com.stario.launcher.activities.settings.DISABLED_ALPHA
import com.stario.launcher.activities.settings.Label
import com.stario.launcher.activities.settings.RowIcon
import com.stario.launcher.activities.settings.Section
import com.stario.launcher.activities.settings.SectionTitle
import com.stario.launcher.activities.settings.SwitchRow
import com.stario.launcher.activities.settings.ViewCenterVertically
import com.stario.launcher.activities.settings.rowBackground
import com.stario.launcher.preferences.Entry
import com.stario.launcher.themes.DmSansMedium
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.common.StylizedClockView
import com.stario.launcher.ui.common.clock.SecondsFrame
import com.stario.launcher.ui.common.clock.SecondsStyle
import com.stario.launcher.ui.dialogs.ActionDialog
import com.stario.launcher.utils.Utils

private const val STYLES_PER_ROW = 4
private const val MAX_ALPHA = 255f

// A preview runs through its minute in a few seconds
private const val PREVIEW_MINUTE_MILLIS = 10_000L

// Same proportions as the pill of the home screen clock
private val PreviewWidth = 57.dp
private val PreviewHeight = 50.dp
private const val PREVIEW_CORNER = 0.25f

/** Settings of the home screen clock, opened from the clock itself. */
class ClockDialog(activity: ThemedActivity) : ActionDialog(activity) {
    override fun inflateContent(inflater: LayoutInflater): View {
        val preferences = activity.applicationContext.getSharedPreferences(Entry.CLOCK)

        return ComposeView(activity).apply {
            setContent {
                StarioTheme(activity) {
                    var style by remember {
                        mutableStateOf(SecondsStyle.from(preferences.getString(SecondsStyle.PREFERENCE, null)))
                    }
                    var imperial by remember {
                        mutableStateOf(
                            preferences.getBoolean(
                                StylizedClockView.IMPERIAL_KEY, Utils.isSystemUsingImperial(activity)
                            )
                        )
                    }

                    ClockSettings(
                        style = style,
                        onStyle = {
                            style = it
                            preferences.edit { putString(SecondsStyle.PREFERENCE, it.key) }
                        },
                        backgroundAlpha = preferences.getInt(StylizedClockView.BACKGROUND_ALPHA_KEY, 0),
                        onBackgroundAlpha = {
                            preferences.edit { putInt(StylizedClockView.BACKGROUND_ALPHA_KEY, it) }
                        },
                        imperial = imperial,
                        onImperial = {
                            imperial = it
                            preferences.edit { putBoolean(StylizedClockView.IMPERIAL_KEY, it) }
                        }
                    )
                }
            }
        }
    }

    override fun blurBehind(): Boolean = true

    override fun getDesiredInitialState(): Int = BottomSheetBehavior.STATE_EXPANDED
}

@Composable
private fun ClockSettings(
    style: SecondsStyle,
    onStyle: (SecondsStyle) -> Unit,
    backgroundAlpha: Int,
    onBackgroundAlpha: (Int) -> Unit,
    imperial: Boolean,
    onImperial: (Boolean) -> Unit
) {
    Column(
        Modifier
            .nestedScroll(rememberNestedScrollInteropConnection())
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        SectionTitle(R.string.clock_seconds, first = true)
        // The 12-hour clock shows AM and PM where the seconds are
        StylePicker(style, onStyle, enabled = !imperial)

        SectionTitle(R.string.clock)
        Section {
            Row(
                modifier = Modifier
                    .rowBackground()
                    .padding(start = 15.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = ViewCenterVertically
            ) {
                RowIcon(R.drawable.ic_opacity)
                Label(stringResource(R.string.background))
                Spacer(Modifier.size(10.dp))
                AndroidView(
                    factory = { context ->
                        Slider(context).apply {
                            valueFrom = 0f
                            valueTo = MAX_ALPHA
                            stepSize = 1f
                            value = backgroundAlpha.toFloat()
                            labelBehavior = LabelFormatter.LABEL_GONE
                            isTickVisible = false

                            addOnChangeListener { _, value, _ -> onBackgroundAlpha(value.toInt()) }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            SwitchRow(R.drawable.ic_ruler, stringResource(R.string.imperial_units), imperial, onImperial)
        }
    }
}

@Composable
private fun StylePicker(selected: SecondsStyle, onSelect: (SecondsStyle) -> Unit, enabled: Boolean) {
    var uptime by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis { uptime = SystemClock.uptimeMillis() }
        }
    }

    Section {
        SecondsStyle.entries.chunked(STYLES_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                row.forEach { style ->
                    StyleTile(
                        style = style,
                        selected = style == selected,
                        enabled = enabled,
                        uptime = { uptime },
                        onClick = { onSelect(style) },
                        modifier = Modifier.weight(1f)
                    )
                }

                repeat(STYLES_PER_ROW - row.size) {
                    Box(
                        Modifier
                            .weight(1f)
                            .rowBackground(enabled)
                    )
                }
            }
        }
    }
}

@Composable
private fun StyleTile(
    style: SecondsStyle,
    selected: Boolean,
    enabled: Boolean,
    uptime: () -> Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .rowBackground(enabled, onClick)
            .then(
                if (selected) {
                    Modifier.border(2.dp, colors.primary, RoundedCornerShape(5.dp))
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SecondsPreview(style, uptime)
        Spacer(Modifier.size(8.dp))
        Label(
            stringResource(style.label),
            Modifier.fillMaxWidth(),
            size = 13.sp,
            font = DmSansMedium,
            tight = false,
            align = TextAlign.Center
        )
    }
}

@Composable
private fun SecondsPreview(style: SecondsStyle, uptime: () -> Long) {
    val colors = MaterialTheme.colorScheme
    val renderer = remember(style) { style.createRenderer() }
    val frame = remember { SecondsFrame() }
    val background = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val foreground = remember { Paint(Paint.ANTI_ALIAS_FLAG) }

    Canvas(Modifier.size(PreviewWidth, PreviewHeight)) {
        val now = uptime()

        background.color = colors.primaryContainer.toArgb()
        foreground.color = colors.primary.toArgb()

        frame.bounds.set(0f, 0f, size.width, size.height)
        frame.cornerRadius = size.height * PREVIEW_CORNER
        frame.progress = (now % PREVIEW_MINUTE_MILLIS) / PREVIEW_MINUTE_MILLIS.toFloat()
        frame.uptimeMillis = now
        frame.background = background
        frame.foreground = foreground

        drawIntoCanvas { renderer.draw(it.nativeCanvas, frame) }
    }
}
