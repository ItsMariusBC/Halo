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

package com.stario.launcher.blocks.music

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.stario.launcher.R
import com.stario.launcher.blocks.blockCard
import com.stario.launcher.themes.DmSansMedium
import com.stario.launcher.themes.DmSansRegular
import com.stario.launcher.themes.viewTextStyle

private const val DIMMED = 0.45f

// The background of the cover fades in when music starts and out when it stops
private const val FADE_MILLIS = 600
private const val ARTIST_ALPHA = 0.75f
private const val PLAY_BACKGROUND_ALPHA = 0.2f

// Shares of the size of a control glyph
private const val GLYPH_INSET = 0.24f
private const val BAR_WIDTH = 0.18f
private const val HALF = 0.5f

private enum class Glyph { PREVIOUS, PLAY, PAUSE, NEXT }

@OptIn(ExperimentalFoundationApi::class)
@Composable
@Suppress("LongParameterList")
internal fun Music(
    state: MusicState,
    colors: IntArray,
    animate: Boolean,
    opacity: Float,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    val theme = MaterialTheme.colorScheme
    val active = state.access && state.title != null
    val shown = active && state.playing
    val fade by animateFloatAsState(if (shown) 1f else 0f, tween(FADE_MILLIS), label = "cover")

    // White over the background of the cover, the colours of the theme over the card
    val text = lerp(theme.onSurface, Color.White, fade)
    val secondary = lerp(theme.secondary, Color.White.copy(alpha = ARTIST_ALPHA), fade)
    val playBackground = lerp(theme.primaryContainer, Color.White.copy(alpha = PLAY_BACKGROUND_ALPHA), fade)
    val playGlyph = lerp(theme.onPrimaryContainer, Color.White, fade)

    Box(
        Modifier
            .fillMaxSize()
            // The background of the cover takes the whole card, edge included
            .blockCard(opacity, edge = 1f - fade)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onLongClick = onLongPress,
                onClick = onOpen
            )
    ) {
        if (fade > 0f) {
            AndroidView(
                factory = ::CoverGradientView,
                update = { view ->
                    view.setColors(colors)
                    view.setRunning(animate)
                    view.alpha = fade * opacity
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 22.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = when {
                        !state.access -> stringResource(R.string.music_access)
                        state.title == null -> stringResource(R.string.music_nothing)
                        else -> state.title
                    },
                    style = viewTextStyle(18.sp, DmSansMedium, text, true),
                    maxLines = if (state.access) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (active && !state.artist.isNullOrBlank()) {
                    BasicText(
                        text = state.artist,
                        style = viewTextStyle(14.sp, DmSansRegular, secondary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (state.access) {
                Spacer(Modifier.width(10.dp))

                Row(
                    modifier = Modifier.alpha(if (active) 1f else DIMMED),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Control(Glyph.PREVIOUS, text, enabled = active, onClick = onPrevious)
                    Control(
                        if (state.playing) Glyph.PAUSE else Glyph.PLAY, playGlyph,
                        enabled = active, background = playBackground, onClick = onPlayPause
                    )
                    Control(Glyph.NEXT, text, enabled = active, onClick = onNext)
                }
            }
        }
    }
}

@Composable
private fun Control(
    glyph: Glyph,
    color: Color,
    enabled: Boolean,
    background: Color = Color.Transparent,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = color),
                enabled = enabled,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(24.dp)) {
            val inset = size.width * GLYPH_INSET
            val left = inset
            val right = size.width - inset
            val top = inset
            val bottom = size.height - inset
            val bar = size.width * BAR_WIDTH

            when (glyph) {
                Glyph.PLAY -> drawTriangle(color, left + bar * HALF, right + bar * HALF, top, bottom)

                Glyph.PAUSE -> {
                    drawRect(color, Offset(left, top), Size(bar, bottom - top))
                    drawRect(color, Offset(right - bar, top), Size(bar, bottom - top))
                }

                Glyph.NEXT -> {
                    drawTriangle(color, left, right - bar, top, bottom)
                    drawRect(color, Offset(right - bar, top), Size(bar, bottom - top))
                }

                Glyph.PREVIOUS -> {
                    drawTriangle(color, right, left + bar, top, bottom)
                    drawRect(color, Offset(left, top), Size(bar, bottom - top))
                }
            }
        }
    }
}

// Points from `base` towards `tip`, which may be on its left
private fun DrawScope.drawTriangle(color: Color, base: Float, tip: Float, top: Float, bottom: Float) {
    val path = Path().apply {
        moveTo(base, top)
        lineTo(tip, (top + bottom) / 2)
        lineTo(base, bottom)
        close()
    }

    drawPath(path, color)
}
