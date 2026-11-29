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

package com.stario.launcher.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class DateLabelsTest {
    // Sunday 29 November 2026, at noon wherever the test runs
    private val time = Calendar.getInstance(TimeZone.getDefault()).apply {
        set(2026, Calendar.NOVEMBER, 29, 12, 0, 0)
    }.timeInMillis

    @Test
    fun french() {
        assertEquals("Dimanche, ", DateLabels.weekday(time, Locale.FRENCH))
        assertEquals("29 Nov.", DateLabels.day(time, Locale.FRENCH))
    }

    @Test
    fun english() {
        assertEquals("Sunday, ", DateLabels.weekday(time, Locale.ENGLISH))
        assertEquals("29 Nov", DateLabels.day(time, Locale.ENGLISH))
    }
}
