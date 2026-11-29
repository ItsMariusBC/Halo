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

package com.stario.launcher.themes

import androidx.annotation.AttrRes
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import com.stario.launcher.R
import kotlin.math.roundToInt
import com.google.android.material.R as MaterialR

val DmSansRegular = FontFamily(Font(R.font.dm_sans_regular))
val DmSansMedium = FontFamily(Font(R.font.dm_sans_medium))

// Same line breaking as a default TextView
private val ViewLineBreak = LineBreak(
    LineBreak.Strategy.HighQuality,
    LineBreak.Strictness.Default,
    LineBreak.WordBreak.Default
)

/**
 * Text style that measures and draws like a TextView with the same attributes.
 *
 * @param tight applies the -0.03 letter spacing used by titles
 */
@Composable
@ReadOnlyComposable
fun viewTextStyle(
    size: TextUnit,
    font: FontFamily,
    color: Color,
    tight: Boolean = false
): TextStyle {
    // Text sizes read from XML are rounded to whole pixels
    val fontSize = with(LocalDensity.current) { size.toPx().roundToInt().toFloat().toSp() }

    return TextStyle(
        color = color,
        fontSize = fontSize,
        fontFamily = font,
        letterSpacing = if (tight) (-0.03).em else TextUnit.Unspecified,
        lineBreak = ViewLineBreak,
        platformStyle = PlatformTextStyle(includeFontPadding = true)
    )
}

/**
 * Exposes the colors of the activity's XML theme to Compose,
 * so both UI toolkits draw with the same palette.
 */
@Composable
fun StarioTheme(activity: ThemedActivity, content: @Composable () -> Unit) {
    val scheme = remember(activity) { activity.composeColorScheme() }

    MaterialTheme(colorScheme = scheme, content = content)
}

private fun ThemedActivity.composeColorScheme(): ColorScheme {
    fun color(@AttrRes attr: Int) = Color(getAttributeData(attr))

    return lightColorScheme(
        primary = color(androidx.appcompat.R.attr.colorPrimary),
        onPrimary = color(MaterialR.attr.colorOnPrimary),
        primaryContainer = color(MaterialR.attr.colorPrimaryContainer),
        onPrimaryContainer = color(MaterialR.attr.colorOnPrimaryContainer),
        inversePrimary = color(MaterialR.attr.colorPrimaryInverse),
        secondary = color(MaterialR.attr.colorSecondary),
        onSecondary = color(MaterialR.attr.colorOnSecondary),
        secondaryContainer = color(MaterialR.attr.colorSecondaryContainer),
        onSecondaryContainer = color(MaterialR.attr.colorOnSecondaryContainer),
        tertiary = color(MaterialR.attr.colorTertiary),
        onTertiary = color(MaterialR.attr.colorOnTertiary),
        tertiaryContainer = color(MaterialR.attr.colorTertiaryContainer),
        onTertiaryContainer = color(MaterialR.attr.colorOnTertiaryContainer),
        background = color(MaterialR.attr.colorSurface),
        onBackground = color(MaterialR.attr.colorOnBackground),
        surface = color(MaterialR.attr.colorSurface),
        onSurface = color(MaterialR.attr.colorOnSurface),
        surfaceVariant = color(MaterialR.attr.colorSurfaceVariant),
        onSurfaceVariant = color(MaterialR.attr.colorOnSurfaceVariant),
        inverseSurface = color(MaterialR.attr.colorSurfaceInverse),
        inverseOnSurface = color(MaterialR.attr.colorOnSurfaceInverse),
        outline = color(MaterialR.attr.colorOutline),
        outlineVariant = color(MaterialR.attr.colorOutlineVariant),
        surfaceBright = color(MaterialR.attr.colorSurfaceBright),
        surfaceDim = color(MaterialR.attr.colorSurfaceDim),
        surfaceContainer = color(MaterialR.attr.colorSurfaceContainer),
        surfaceContainerLow = color(MaterialR.attr.colorSurfaceContainerLow),
        surfaceContainerLowest = color(MaterialR.attr.colorSurfaceContainerLowest),
        surfaceContainerHigh = color(MaterialR.attr.colorSurfaceContainerHigh),
        surfaceContainerHighest = color(MaterialR.attr.colorSurfaceContainerHighest)
    )
}
