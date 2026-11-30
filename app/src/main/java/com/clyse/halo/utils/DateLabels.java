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

package com.clyse.halo.utils;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * How the launcher writes the date: the day of the week, then the day and the month, as in
 * "Dimanche, 29 Nov.".
 */
public final class DateLabels {
    private DateLabels() {
    }

    /**
     * @return the day of the week followed by a comma and a space, as in "Dimanche, "
     */
    public static String weekday(long time, Locale locale) {
        return Casing.toTitleCase(new SimpleDateFormat("EEEE, ", locale).format(time));
    }

    /**
     * @return the day of the month and the short month, kept together, as in "29 Nov."
     */
    public static String day(long time, Locale locale) {
        // Capitalised on its own: the space that keeps them together does not separate words
        return new SimpleDateFormat("d", locale).format(time) + "\u00A0"
                + Casing.toTitleCase(new SimpleDateFormat("MMM", locale).format(time));
    }

    /**
     * When an event starts, as the clock lists it: its time today, "Tomorrow" and the time
     * tomorrow, or the short day of the week and the time later; only the day for an event
     * that lasts all day.
     *
     * @param begin    start of the event, in local time
     * @param today    the word for today, used for an event of the whole day
     * @param tomorrow the word for tomorrow
     */
    public static String eventTime(long begin, boolean allDay, long now, Locale locale,
                                   boolean twentyFourHours, String today, String tomorrow) {
        int days = daysBetween(now, begin);
        String time = new SimpleDateFormat(twentyFourHours ? "HH:mm" : "h:mm\u00A0a", locale).format(begin);
        String weekday = Casing.toTitleCase(new SimpleDateFormat("EEE", locale).format(begin));

        if (allDay) {
            return days <= 0 ? today : days == 1 ? tomorrow : weekday;
        }

        return days <= 0 ? time : (days == 1 ? tomorrow : weekday) + " " + time;
    }

    // Calendar days from the day of one time to the day of another, in local time
    private static int daysBetween(long from, long to) {
        Calendar start = Calendar.getInstance();
        start.setTimeInMillis(from);
        Calendar end = Calendar.getInstance();
        end.setTimeInMillis(to);

        int days = 0;
        while (start.get(Calendar.YEAR) < end.get(Calendar.YEAR)
                || start.get(Calendar.DAY_OF_YEAR) < end.get(Calendar.DAY_OF_YEAR)) {
            start.add(Calendar.DAY_OF_YEAR, 1);
            days++;
        }

        return days;
    }
}
