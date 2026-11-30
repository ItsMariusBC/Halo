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

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.CalendarContract
import android.util.Log
import java.util.TimeZone

/**
 * An event of the calendar, as the clock lists it.
 *
 * @property begin start of this occurrence, in local time, also for an event of the whole day.
 * @property instanceBegin start as the calendar keeps it, to open the event at this occurrence.
 */
data class ClockEvent(
    val id: Long,
    val title: String,
    val begin: Long,
    val allDay: Boolean,
    val instanceBegin: Long,
    val instanceEnd: Long
) {
    /** Opens the event in the calendar app. */
    fun openIntent(): Intent = Intent(
        Intent.ACTION_VIEW,
        ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)
    ).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, instanceBegin)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, instanceEnd)
}

/** Reads the coming events of the calendars shown on the phone. */
object ClockEvents {
    private const val TAG = "ClockEvents"

    /** How far ahead an event is shown: two days. */
    const val WINDOW_MILLIS = 2 * 24 * 60 * 60 * 1000L

    /** How many events the clock lists at most. */
    const val MAX_EVENTS = 3

    private val PROJECTION = arrayOf(
        CalendarContract.Instances.EVENT_ID,
        CalendarContract.Instances.TITLE,
        CalendarContract.Instances.BEGIN,
        CalendarContract.Instances.END,
        CalendarContract.Instances.ALL_DAY
    )

    private const val SELECTION = "${CalendarContract.Instances.VISIBLE} = 1 AND " +
            "${CalendarContract.Instances.SELF_ATTENDEE_STATUS} != " +
            "${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED}"

    fun canRead(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /**
     * @return the events that are not over and start within [WINDOW_MILLIS] of [now], soonest
     * first; none when the calendar cannot be read.
     */
    fun upcoming(context: Context, now: Long): List<ClockEvent> {
        if (!canRead(context)) {
            return emptyList()
        }

        // Events of the whole day are kept in UTC: the range is widened by a day each way
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now - DAY_MILLIS)
            ContentUris.appendId(it, now + WINDOW_MILLIS + DAY_MILLIS)
        }.build()

        val events = ArrayList<ClockEvent>()

        try {
            context.contentResolver.query(uri, PROJECTION, SELECTION, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    read(cursor, now)?.let(events::add)
                }
            }
        } catch (exception: SecurityException) {
            Log.w(TAG, "The calendar cannot be read", exception)
        }

        return events.sortedBy { it.begin }.take(MAX_EVENTS)
    }

    // The event at the cursor, when it is not over and starts soon enough
    private fun read(cursor: Cursor, now: Long): ClockEvent? {
        val allDay = cursor.getInt(COLUMN_ALL_DAY) != 0
        val instanceBegin = cursor.getLong(COLUMN_BEGIN)
        val instanceEnd = cursor.getLong(COLUMN_END)
        val begin = if (allDay) toLocal(instanceBegin) else instanceBegin
        val end = if (allDay) toLocal(instanceEnd) else instanceEnd

        if (end <= now || begin >= now + WINDOW_MILLIS) {
            return null
        }

        return ClockEvent(
            cursor.getLong(COLUMN_ID),
            cursor.getString(COLUMN_TITLE).orEmpty(),
            begin, allDay, instanceBegin, instanceEnd
        )
    }

    // The same wall-clock time in the time zone of the phone
    private fun toLocal(utc: Long): Long = utc - TimeZone.getDefault().getOffset(utc)

    private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
    private const val COLUMN_ID = 0
    private const val COLUMN_TITLE = 1
    private const val COLUMN_BEGIN = 2
    private const val COLUMN_END = 3
    private const val COLUMN_ALL_DAY = 4
}
