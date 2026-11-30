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

package com.clyse.halo.ui.common.clock

import androidx.annotation.StringRes
import com.clyse.halo.R

/** The animations the seconds of the home screen clock can be shown with. */
enum class SecondsStyle(
    val key: String,
    @StringRes val label: Int,
    private val factory: () -> SecondsRenderer
) {
    LIQUID("liquid", R.string.clock_style_liquid, ::LiquidRenderer),
    WAVE("wave", R.string.clock_style_wave, ::WaveRenderer),
    HOURGLASS("hourglass", R.string.clock_style_hourglass, ::HourglassRenderer),
    SAND("sand", R.string.clock_style_sand, ::SandRenderer),
    MARBLES("marbles", R.string.clock_style_marbles, { BallsRenderer(rising = false) }),
    BUBBLES("bubbles", R.string.clock_style_bubbles, { BallsRenderer(rising = true) }),
    DOTS("dots", R.string.clock_style_dots, ::DotsRenderer);

    fun createRenderer(): SecondsRenderer = factory()

    companion object {
        /** Key of the chosen style, in `Entry.CLOCK`. */
        const val PREFERENCE = "com.clyse.halo.CLOCK_SECONDS_STYLE"

        @JvmStatic
        fun from(key: String?): SecondsStyle = entries.firstOrNull { it.key == key } ?: LIQUID
    }
}
