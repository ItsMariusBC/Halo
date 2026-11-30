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

package com.clyse.halo.utils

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

    private fun at(day: Int, hour: Int, minute: Int = 0) = Calendar.getInstance().apply {
        set(2026, Calendar.NOVEMBER, day, hour, minute, 0)
    }.timeInMillis

    private fun event(begin: Long, allDay: Boolean = false, twentyFour: Boolean = true) =
        DateLabels.eventTime(begin, allDay, at(29, 10), Locale.FRENCH, twentyFour, "Aujourd’hui", "Demain")

    @Test
    fun eventsOfToday() {
        assertEquals("14:00", event(at(29, 14)))
        assertEquals("Aujourd’hui", event(at(29, 0), allDay = true))
    }

    @Test
    fun eventsOfTomorrow() {
        assertEquals("Demain 09:30", event(at(30, 9, 30)))
        assertEquals("Demain", event(at(30, 0), allDay = true))
    }

    @Test
    fun eventsLater() {
        assertEquals("Mar. 18:00", event(at(31, 18)))
        assertEquals("Mar.", event(at(31, 0), allDay = true))
    }

    @Test
    fun aStartedEventShowsItsTime() {
        assertEquals("09:00", event(at(29, 9)))
    }

    @Test
    fun twelveHours() {
        assertEquals("2:00\u00A0PM", DateLabels.eventTime(at(29, 14), false, at(29, 10), Locale.ENGLISH,
            false, "Today", "Tomorrow"))
    }

    @Test
    fun english() {
        assertEquals("Sunday, ", DateLabels.weekday(time, Locale.ENGLISH))
        assertEquals("29 Nov", DateLabels.day(time, Locale.ENGLISH))
    }
}
