/*
 * Copyright (C) 2026 Halo contributors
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

package com.clyse.halo.activities.settings

import android.graphics.RuntimeShader
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.min

/** Whether the rows below take the look of the Halo settings: icon badges, liquid switches. */
internal val LocalHaloStyle = staticCompositionLocalOf { false }

/** Whether the system lets animations play (they are off when the animator scale is 0). */
@Composable
internal fun rememberMotionEnabled(): Boolean {
    val context = LocalContext.current

    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
}

// The mark in its own units: a band joining two drops, 17 wide and 15 high
private const val MARK_WIDTH = 17f
private const val MARK_HEIGHT = 15f
private const val DROP_RADIUS = 3.5f

// Places in the mark, in its own units
@Suppress("MagicNumber")
private val FirstDrop = Offset(3.5f, 3.5f)

@Suppress("MagicNumber")
private val SecondDrop = Offset(13.5f, 11.5f)

@Suppress("MagicNumber")
private val MarkCenter = Offset(8.5f, 7.5f)

// How far the drops start from their place, in mark units, before they join the band
@Suppress("MagicNumber")
private val DropTravel = Offset(5f, 4f)
// Long enough for the screen to have slid in, so the mark is seen coming together
private const val JOIN_DELAY_MS = 380L

private val MarkBand = PathParser().parsePathString(
    "M 0 7.5 L 3.5 7.5 A 4 4 0 0 0 6.96 5.5 L 8.5 5.5 C 9.33 5.5 10 4.83 10 4 L 10 3.5 " +
        "A 3.5 3.5 0 0 1 17 3.5 L 17 7.5 L 13.5 7.5 A 4 4 0 0 0 10.04 9.5 L 8.5 9.5 " +
        "C 7.67 9.5 7 10.17 7 11 L 7 11.5 A 3.5 3.5 0 0 1 0 11.5 Z"
).toPath()

/**
 * The Halo mark, drawn so it can come together: with [animate], its two drops slide in
 * and merge into the band, which swells into place, once when it first shows.
 */
@Composable
internal fun HaloMark(color: Color, modifier: Modifier = Modifier, animate: Boolean = true) {
    val join = remember { Animatable(if (animate) 0f else 1f) }

    if (animate) {
        LaunchedEffect(Unit) {
            delay(JOIN_DELAY_MS)
            join.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 220f))
        }
    }

    Canvas(modifier) {
        drawMark(color, join.value)
    }
}

private fun DrawScope.drawMark(color: Color, join: Float) {
    val unit = min(size.width / MARK_WIDTH, size.height / MARK_HEIGHT)

    translate((size.width - MARK_WIDTH * unit) / 2f, (size.height - MARK_HEIGHT * unit) / 2f) {
        scale(unit, Offset.Zero) {
            val apart = DropTravel * (1f - join)

            scale(join.coerceAtLeast(0f), MarkCenter) {
                drawPath(MarkBand, color)
            }

            drawCircle(color, DROP_RADIUS, FirstDrop - apart)
            drawCircle(color, DROP_RADIUS, SecondDrop + apart)
        }
    }
}

private val SwitchWidth = 52.dp
private val SwitchHeight = 32.dp
private val ThumbOff = 8.dp
private val ThumbOn = 12.dp
private val TrackBorder = 2.dp

// The thumb is a drop: its front runs ahead, its back follows, and it thins while stretched
private const val STRETCH_THINNING = 0.22f

/**
 * A switch whose thumb flows from one end to the other like a drop, as the two halves of the
 * mark joined by their band. Toggled by its row when [onCheckedChange] is null.
 */
@Composable
internal fun HaloSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val target = if (checked) 1f else 0f
    val front by animateFloatAsState(target, spring(dampingRatio = 0.7f, stiffness = 700f), label = "front")
    val back by animateFloatAsState(target, spring(dampingRatio = 0.85f, stiffness = 170f), label = "back")
    val track by animateColorAsState(
        if (checked) colors.primary else colors.surfaceContainerHighest, label = "track"
    )
    val thumb by animateColorAsState(if (checked) colors.onPrimary else colors.outline, label = "thumb")
    val border by animateColorAsState(if (checked) colors.primary else colors.outline, label = "border")

    val toggle = if (onCheckedChange != null) {
        Modifier.toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange)
    } else {
        Modifier
    }

    Canvas(toggle.size(SwitchWidth, SwitchHeight)) {
        val radius = size.height / 2f
        val borderWidth = TrackBorder.toPx()

        drawRoundRect(track, cornerRadius = CornerRadius(radius))
        drawRoundRect(
            border, topLeft = Offset(borderWidth / 2f, borderWidth / 2f),
            size = Size(size.width - borderWidth, size.height - borderWidth),
            cornerRadius = CornerRadius(radius - borderWidth / 2f), style = Stroke(borderWidth)
        )

        val start = radius
        val end = size.width - radius
        val thumbRadius = ThumbOff.toPx() + (ThumbOn.toPx() - ThumbOff.toPx()) * front
        val frontX = start + (end - start) * front
        val backX = start + (end - start) * back
        val stretch = (abs(frontX - backX) / (end - start)).coerceIn(0f, 1f)
        val half = thumbRadius * (1f - STRETCH_THINNING * stretch)

        drawRoundRect(
            thumb,
            topLeft = Offset(min(frontX, backX) - half, radius - half),
            size = Size(abs(frontX - backX) + half * 2f, half * 2f),
            cornerRadius = CornerRadius(half)
        )
    }
}

// Four drops wander over the card and merge where they meet
private const val FIELD_SHADER = """
uniform float2 size;
uniform float time;
layout(color) uniform half4 base;
layout(color) uniform half4 first;
layout(color) uniform half4 second;
layout(color) uniform half4 third;

float drop(float2 p, float2 center, float radius) {
    float2 d = p - center;
    return radius * radius / max(dot(d, d), 0.0001);
}

half4 main(float2 coord) {
    float2 p = coord / size.y;
    float w = size.x / size.y;
    float t = time;
    float a = drop(p, float2(w * (0.18 + 0.10 * sin(t * 0.50)), 0.28 + 0.12 * cos(t * 0.40)), 0.22);
    float b = drop(p, float2(w * (0.82 + 0.08 * cos(t * 0.35)), 0.74 + 0.14 * sin(t * 0.45)), 0.26);
    float c = drop(p, float2(w * (0.50 + 0.32 * sin(t * 0.23 + 1.7)), 0.55 + 0.30 * cos(t * 0.31 + 0.6)), 0.16);
    float d = drop(p, float2(w * (0.30 + 0.22 * cos(t * 0.29 + 2.1)), 0.90 + 0.10 * sin(t * 0.37)), 0.13);
    float field = a + b + c + d;
    half3 tint = (first.rgb * a + second.rgb * b + third.rgb * (c + d)) / max(field, 0.0001);
    float edge = smoothstep(0.95, 1.0, field);
    float depth = smoothstep(1.0, 2.2, field);
    half3 color = mix(tint * 1.12, tint, depth);
    return half4(mix(base.rgb, color, edge), 1.0);
}
"""

// Slow enough to stay in the background
private const val FIELD_SPEED = 0.0006f

/**
 * Drops of the colors of the theme that drift and merge, as the halves of the mark do.
 * Still when [animate] is false; plain drops where the system has no shaders for it.
 */
@Composable
internal fun HaloField(modifier: Modifier, animate: Boolean) {
    val colors = MaterialTheme.colorScheme
    val time by produceState(0f, animate) {
        if (animate) {
            val start = withFrameMillis { it }

            while (true) {
                withFrameMillis { value = (it - start) * FIELD_SPEED }
            }
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { RuntimeShader(FIELD_SHADER) }

        Canvas(modifier) {
            shader.setup(size, time, colors.surfaceContainer, colors.primaryContainer,
                colors.tertiaryContainer, colors.secondaryContainer)
            drawRect(ShaderBrush(shader))
        }
    } else {
        Canvas(modifier) {
            drawRect(colors.surfaceContainer)
            drawStillDrops(colors.primaryContainer, colors.tertiaryContainer, colors.secondaryContainer)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Suppress("LongParameterList")
private fun RuntimeShader.setup(size: Size, time: Float, base: Color, first: Color, second: Color, third: Color) {
    setFloatUniform("size", size.width, size.height)
    setFloatUniform("time", time)
    setColorUniform("base", base.toArgb())
    setColorUniform("first", first.toArgb())
    setColorUniform("second", second.toArgb())
    setColorUniform("third", third.toArgb())
}

// Where the drops of the field rest, as fractions of the card
@Suppress("MagicNumber")
private fun DrawScope.drawStillDrops(first: Color, second: Color, third: Color) {
    val unit = size.height

    drawCircle(Brush.radialGradient(listOf(first, Color.Transparent), Offset(size.width * 0.2f, unit * 0.3f),
        unit * 0.5f), unit * 0.5f, Offset(size.width * 0.2f, unit * 0.3f))
    drawCircle(Brush.radialGradient(listOf(second, Color.Transparent), Offset(size.width * 0.8f, unit * 0.75f),
        unit * 0.55f), unit * 0.55f, Offset(size.width * 0.8f, unit * 0.75f))
    drawCircle(Brush.radialGradient(listOf(third, Color.Transparent), Offset(size.width * 0.5f, unit * 0.6f),
        unit * 0.35f), unit * 0.35f, Offset(size.width * 0.5f, unit * 0.6f))
}
