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

package com.stario.launcher.utils;

import java.text.SimpleDateFormat;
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
}
