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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LegacyNamesTest {
    // Built in two pieces, as the old names are spelled out nowhere else in the code
    private val old = "com." + "stario."

    @Test
    fun filesMoveUnderTheNewPrefix() {
        assertEquals("com.clyse.halo.CLOCK", LegacyNames.file("${old}CLOCK"))
        assertEquals(
            "com.clyse.halo.GRID_TEMPLATE_MANAGER.homescreen",
            LegacyNames.file("${old}GRID_TEMPLATE_MANAGER.homescreen"),
        )
    }

    @Test
    fun theMainFileTakesTheNameOfHalo() {
        assertEquals("com.clyse.halo.HALO", LegacyNames.file("${old}STARIO"))
        assertEquals("com.clyse.halo.HALO.sub", LegacyNames.file("${old}STARIO.sub"))
    }

    @Test
    fun otherFilesAreLeftAlone() {
        assertNull(LegacyNames.file("WebViewChromiumPrefs"))
        assertNull(LegacyNames.file("com.clyse.halo.CLOCK"))
    }

    @Test
    fun keysMoveUnderTheNewPrefix() {
        assertEquals("com.clyse.halo.CLOCK_SECONDS_STYLE", LegacyNames.key("${old}CLOCK_SECONDS_STYLE"))
        assertEquals("state_4x6_steps4", LegacyNames.key("state_4x6_steps4"))
    }

    @Test
    fun classNamesAndIdentifiersInValuesFollow() {
        assertEquals(
            "com.clyse.halo.sheet.drawer.dialog.ApplicationsDialog",
            LegacyNames.value("${old}launcher.sheet.drawer.dialog.ApplicationsDialog")
        )
        assertEquals("com.clyse.halo.BOTTOM_SHEET", LegacyNames.value("${old}launcher.BOTTOM_SHEET"))
        assertEquals(setOf("com.clyse.halo.A", "b"), LegacyNames.value(setOf("${old}A", "b")))
    }

    @Test
    fun namesInsideSerializedValuesFollow() {
        val feeds = { prefix: String ->
            "[\"{\\\"${prefix}FEED_TITLE\\\":\\\"News\\\",\\\"${prefix}FEED_RSS\\\":\\\"https://a.b/rss\\\"}\"]"
        }

        assertEquals(feeds("com.clyse.halo."), LegacyNames.value(feeds(old)))
    }

    @Test
    fun otherValuesAreKept() {
        assertEquals("sand", LegacyNames.value("sand"))
        assertEquals(42, LegacyNames.value(42))
        assertEquals(true, LegacyNames.value(true))
    }
}
