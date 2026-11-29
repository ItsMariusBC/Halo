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

package com.stario.launcher.blocks.battery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stario.launcher.R
import com.stario.launcher.blocks.Block
import com.stario.launcher.blocks.HomeBlock
import com.stario.launcher.blocks.blockCard
import com.stario.launcher.themes.DmSansMedium
import com.stario.launcher.themes.DmSansRegular
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.themes.viewTextStyle
import com.stario.launcher.ui.common.grid.DynamicGridLayout

private const val FULL = 100

// The gauge: a rounded body that fills from the left, and its cap
private val GaugeWidth = 42.dp
private val GaugeHeight = 22.dp
private const val GAUGE_CORNER = 0.3f
private const val GAUGE_INSET = 0.14f
private const val CAP_WIDTH = 0.07f
private const val CAP_HEIGHT = 0.36f

/** The battery of the phone: its level, a gauge, and whether it is charging. */
class BatteryBlock(activity: ThemedActivity) : HomeBlock(activity, Block.BATTERY) {
    private var level by mutableIntStateOf(0)
    private var charging by mutableStateOf(false)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = read(intent)
    }

    override fun layoutData(id: String) =
        DynamicGridLayout.ItemLayoutData(id, 0, 0, 2, 1).apply {
            minColSpan = 2
            maxRowSpan = 1
        }

    override fun createView(): View = ComposeView(activity).apply {
        setContent {
            StarioTheme(activity) {
                Battery(level, charging, backgroundOpacity)
            }
        }
    }

    override fun onAttached() {
        // The system keeps the last battery state and hands it over on registration
        activity.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::read)
    }

    override fun onDetached() {
        activity.unregisterReceiver(receiver)
    }

    private fun read(intent: Intent) {
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, FULL)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)

        level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * FULL / scale.coerceAtLeast(1)
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
    }
}

@Composable
private fun Battery(level: Int, charging: Boolean, opacity: Float) {
    val colors = MaterialTheme.colorScheme

    // The gauge and the level side by side, and what the battery is doing under them:
    // it has to fit in a block two cells wide
    Column(
        modifier = Modifier
            .fillMaxSize()
            .blockCard(opacity)
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(GaugeWidth, GaugeHeight)) {
                val capWidth = size.width * CAP_WIDTH
                val body = Size(size.width - capWidth, size.height)
                val corner = CornerRadius(size.height * GAUGE_CORNER)
                val inset = size.height * GAUGE_INSET

                drawRoundRect(colors.primaryContainer, size = body, cornerRadius = corner)
                drawRoundRect(
                    colors.primaryContainer,
                    topLeft = Offset(body.width - capWidth, size.height * (1 - CAP_HEIGHT) / 2),
                    size = Size(capWidth * 2, size.height * CAP_HEIGHT),
                    cornerRadius = CornerRadius(capWidth)
                )
                drawRoundRect(
                    colors.primary,
                    topLeft = Offset(inset, inset),
                    size = Size((body.width - 2 * inset) * level / FULL, body.height - 2 * inset),
                    cornerRadius = CornerRadius(size.height * GAUGE_CORNER - inset)
                )
            }

            Spacer(Modifier.width(10.dp))

            BasicText(
                text = "$level %",
                style = viewTextStyle(26.sp, DmSansMedium, colors.onSurface, true),
                maxLines = 1,
                softWrap = false
            )
        }

        BasicText(
            text = stringResource(if (charging) R.string.battery_charging else R.string.block_battery),
            style = viewTextStyle(15.sp, DmSansRegular, colors.secondary),
            maxLines = 1,
            softWrap = false
        )
    }
}
