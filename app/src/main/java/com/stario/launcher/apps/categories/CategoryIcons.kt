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

package com.stario.launcher.apps.categories

import androidx.annotation.DrawableRes
import com.stario.launcher.R
import com.stario.launcher.apps.CategoryManager
import com.stario.launcher.apps.families.AppFamily
import com.stario.launcher.apps.families.AppFamilyResolver
import java.util.UUID

/** The icon each category shows in the category bar, chosen by the user or given by its family. */
object CategoryIcons {
    /** The icons a category can take, under the key it is saved with. */
    @JvmField
    val CHOICES: List<Pair<String, Int>> = listOf(
        "communication" to R.drawable.ic_family_communication,
        "internet" to R.drawable.ic_family_internet,
        "games" to R.drawable.ic_family_games,
        "media" to R.drawable.ic_family_media,
        "finance" to R.drawable.ic_family_finance,
        "smart_home" to R.drawable.ic_family_smart_home,
        "utilities" to R.drawable.ic_family_utilities,
        "work" to R.drawable.ic_family_work,
        "other" to R.drawable.ic_family_other,
        "folder" to R.drawable.ic_folder,
        "shared_folder" to R.drawable.ic_shared_folder,
        "music" to R.drawable.ic_music,
        "pictures" to R.drawable.ic_media,
        "home" to R.drawable.ic_home,
        "weather" to R.drawable.ic_weather,
        "time" to R.drawable.ic_watch,
        "notifications" to R.drawable.ic_notifications,
        "places" to R.drawable.ic_location,
        "pin" to R.drawable.ic_pin,
        "palette" to R.drawable.ic_palette,
        "lock" to R.drawable.ic_lock,
        "memory" to R.drawable.ic_memory,
        "label" to R.drawable.ic_label,
        "web" to R.drawable.ic_website,
        "settings" to R.drawable.ic_settings,
        "search" to R.drawable.ic_search,
        "edit" to R.drawable.ic_edit,
        "animation" to R.drawable.ic_animation,
        "accessibility" to R.drawable.ic_accessibility,
        "vibrations" to R.drawable.ic_vibrations
    )

    /** The icon of the category: the one the user chose, else the one of its family. */
    @JvmStatic
    @DrawableRes
    fun of(identifier: UUID): Int {
        val key = CategoryManager.getInstance().getCategoryIcon(identifier)

        return CHOICES.firstOrNull { it.first == key }?.second ?: default(identifier)
    }

    /** The icon a category has until the user chooses one. */
    @DrawableRes
    fun default(identifier: UUID): Int {
        val family = AppFamily.entries.firstOrNull { AppFamilyResolver.identifierOf(it) == identifier }

        return when {
            family != null -> family.icon
            CategoryManager.isManaged(identifier) -> R.drawable.ic_family_work
            else -> R.drawable.ic_family_other
        }
    }

    private val AppFamily.icon: Int
        get() = when (this) {
            AppFamily.COMMUNICATION -> R.drawable.ic_family_communication
            AppFamily.INTERNET -> R.drawable.ic_family_internet
            AppFamily.GAMES -> R.drawable.ic_family_games
            AppFamily.MEDIA -> R.drawable.ic_family_media
            AppFamily.FINANCE -> R.drawable.ic_family_finance
            AppFamily.SMART_HOME -> R.drawable.ic_family_smart_home
            AppFamily.UTILITIES -> R.drawable.ic_family_utilities
        }
}
