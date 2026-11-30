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

/**
 * The names settings were saved under before Halo had names of its own: files, keys, and the
 * class names and identifiers some values hold, each with the name that replaces it.
 */
internal object LegacyNames {
    // Split so that renaming the code never rewrites them
    private const val OLD = "com." + "stario."
    private const val OLD_CODE = OLD + "launcher."
    private const val OLD_MAIN = OLD + "STARIO"
    private const val NEW = "com.clyse.halo."
    private const val NEW_MAIN = NEW + "HALO"

    /** @return the name the settings file [name] moves to, or null when it is not an old one. */
    fun file(name: String): String? = when {
        name == OLD_MAIN || name.startsWith("$OLD_MAIN.") -> NEW_MAIN + name.removePrefix(OLD_MAIN)
        name.startsWith(OLD) -> rename(name)
        else -> null
    }

    /** @return the key [key] is saved under now. */
    fun key(key: String): String = rename(key)

    /** @return [value] with the old class names, identifiers and keys it holds renamed. */
    fun value(value: Any?): Any? = when (value) {
        is String -> rename(value)
        is Set<*> -> value.mapTo(LinkedHashSet()) { if (it is String) rename(it) else it }
        else -> value
    }

    // Anywhere in the text, as some values are JSON holding old keys (the feeds of the briefing)
    private fun rename(text: String): String = text.replace(OLD_CODE, NEW).replace(OLD, NEW)
}
