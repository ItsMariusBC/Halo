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

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.material.slider.LabelFormatter
import com.google.android.material.slider.Slider
import com.stario.launcher.R
import com.stario.launcher.activities.settings.Label
import com.stario.launcher.activities.settings.RowIcon
import com.stario.launcher.activities.settings.ViewCenterVertically
import com.stario.launcher.activities.settings.rowBackground

/** Highest value of [OpacityRow]: a background that hides what is behind it. */
const val OPAQUE = 255

/**
 * A row with a slider for how opaque a background is, from 0 (not drawn) to [OPAQUE].
 *
 * @param alpha where the slider starts; it then keeps its own position.
 */
@Composable
internal fun OpacityRow(alpha: Int, onAlpha: (Int) -> Unit) {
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
                    valueTo = OPAQUE.toFloat()
                    stepSize = 1f
                    value = alpha.toFloat()
                    labelBehavior = LabelFormatter.LABEL_GONE
                    isTickVisible = false

                    addOnChangeListener { _, value, _ -> onAlpha(value.toInt()) }
                }
            },
            modifier = Modifier.weight(1f)
        )
    }
}
