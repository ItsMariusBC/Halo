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

package com.clyse.halo.preferences

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import java.io.File

/**
 * Moves the settings saved under the old names to the names Halo uses now, once, before
 * anything reads them. Each file is copied in full, then the old one is deleted, so a move that
 * stops halfway is finished the next time the app starts.
 */
object PreferenceMigration {
    private const val TAG = "PreferenceMigration"
    private const val SUFFIX = ".xml"

    @JvmStatic
    fun migrate(context: Context) {
        val folder = File(context.dataDir, "shared_prefs")
        val names = folder.list()?.filter { it.endsWith(SUFFIX) }?.map { it.removeSuffix(SUFFIX) }.orEmpty()

        for (name in names) {
            val target = LegacyNames.file(name) ?: continue

            copy(context.getSharedPreferences(name, Context.MODE_PRIVATE),
                context.getSharedPreferences(target, Context.MODE_PRIVATE))
            context.deleteSharedPreferences(name)
            Log.i(TAG, "Moved $name to $target")
        }
    }

    private fun copy(from: SharedPreferences, to: SharedPreferences) {
        val editor = to.edit()

        for ((key, value) in from.all) {
            val renamed = LegacyNames.key(key)

            @Suppress("UNCHECKED_CAST")
            when (val moved = LegacyNames.value(value)) {
                is Boolean -> editor.putBoolean(renamed, moved)
                is Int -> editor.putInt(renamed, moved)
                is Long -> editor.putLong(renamed, moved)
                is Float -> editor.putFloat(renamed, moved)
                is String -> editor.putString(renamed, moved)
                is Set<*> -> editor.putStringSet(renamed, moved as Set<String>)
                else -> Unit
            }
        }

        // Written before the old file goes away
        editor.commit()
    }
}
