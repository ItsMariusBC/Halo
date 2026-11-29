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

package com.stario.launcher.blocks

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.stario.launcher.R
import com.stario.launcher.activities.launcher.widgets.ClockWidget
import com.stario.launcher.activities.launcher.widgets.SearchWidget
import com.stario.launcher.activities.launcher.widgets.glance.Glance

/**
 * The blocks the home screen is made of, and the ones that are planned.
 *
 * This is the catalogue the "Blocks" page lists. The first four are still built by their
 * own classes in `activities/launcher/widgets`; the others are [HomeBlock]s that
 * [HomeBlocks] puts on the home screen when their setting is on.
 *
 * @property visibilityKey key of the setting that shows or hides the block on the home
 * screen, in `Entry.STARIO`; null when the block cannot be hidden yet.
 * @property shownByDefault value of that setting until the user changes it.
 * @property available whether the block exists.
 */
enum class Block(
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
    val visibilityKey: String? = null,
    val shownByDefault: Boolean = true,
    val available: Boolean = true
) {
    CLOCK(R.string.clock, R.drawable.ic_watch, ClockWidget.CLOCK_WIDGET_KEY),
    SEARCH(R.string.search, R.drawable.ic_search, SearchWidget.SEARCH_WIDGET_KEY),
    GLANCE(R.string.block_glance, R.drawable.ic_home, Glance.GLANCE_WIDGET_KEY),
    PINNED_CATEGORY(R.string.pinned_category, R.drawable.ic_pin),

    /** Android widgets sharing one place: a swipe to the side shows the next one. */
    ROTATING_WIDGETS(
        R.string.block_rotating_widgets, R.drawable.ic_scroll_pages,
        "com.stario.BLOCK_ROTATING_WIDGETS", shownByDefault = false
    ),

    /** Battery of the phone. */
    BATTERY(
        R.string.block_battery, R.drawable.ic_memory,
        "com.stario.BLOCK_BATTERY", shownByDefault = false
    ),

    /** What is playing, with controls and an animated graph in the colours of the theme. */
    MUSIC(
        R.string.block_music, R.drawable.ic_music,
        "com.stario.BLOCK_MUSIC", shownByDefault = false
    ),

    /** Current conditions and the next hours. */
    WEATHER(R.string.weather, R.drawable.ic_weather, available = false),

    /** The next events of the calendar. */
    AGENDA(R.string.block_agenda, R.drawable.ic_label, available = false),

    /** A note that stays on the home screen. */
    NOTE(R.string.block_note, R.drawable.ic_edit, available = false),

    /** A few people to call or write to in one tap. */
    CONTACTS(R.string.block_contacts, R.drawable.ic_family_communication, available = false),

    /** A timer or stopwatch that keeps running in sight. */
    TIMER(R.string.block_timer, R.drawable.ic_animation, available = false)
}
