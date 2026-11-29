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

package com.stario.launcher.activities.settings.dialogs

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Paint
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.stario.launcher.R
import com.stario.launcher.activities.launcher.widgets.glance.extensions.weather.Weather
import com.stario.launcher.activities.settings.DetailRow
import com.stario.launcher.activities.settings.Label
import com.stario.launcher.activities.settings.Section
import com.stario.launcher.activities.settings.SectionTitle
import com.stario.launcher.activities.settings.SwitchRow
import com.stario.launcher.activities.settings.dialogs.location.LocationDialog
import com.stario.launcher.activities.settings.rowBackground
import com.stario.launcher.preferences.Entry
import com.stario.launcher.themes.DmSansMedium
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.common.StylizedClockView
import com.stario.launcher.ui.common.clock.ClockEvents
import com.stario.launcher.ui.common.clock.SecondsFrame
import com.stario.launcher.ui.common.clock.SecondsStyle
import com.stario.launcher.ui.dialogs.ActionDialog
import com.stario.launcher.utils.Utils

private const val STYLES_PER_ROW = 4

// A preview runs through its minute in a few seconds
private const val PREVIEW_MINUTE_MILLIS = 10_000L

// Same proportions as the pill of the home screen clock
private val PreviewWidth = 57.dp
private val PreviewHeight = 50.dp
private const val PREVIEW_CORNER = 0.25f

/** Settings of the home screen clock, opened from the clock itself. */
class ClockDialog(activity: ThemedActivity) : ActionDialog(activity) {
    override fun inflateContent(inflater: LayoutInflater): View {
        val preferences = activity.applicationContext.getSharedPreferences(Entry.CLOCK)
        val weatherPreferences = activity.applicationContext.getSharedPreferences(Entry.WEATHER)

        return ComposeView(activity).apply {
            setContent {
                StarioTheme(activity) {
                    ClockSettingsContent(preferences, weatherPreferences, ::setEvents, ::chooseLocation)
                }
            }
        }
    }

    // The events need the calendar: it is asked for the first time they are turned on
    private fun setEvents(preferences: SharedPreferences, wanted: Boolean, onResult: (Boolean) -> Unit) {
        fun apply(value: Boolean) {
            preferences.edit { putBoolean(StylizedClockView.INCLUDE_EVENTS_KEY, value) }
            onResult(value)
        }

        if (!wanted || ClockEvents.canRead(activity)) {
            apply(wanted)

            return
        }

        activity.requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR)) { results ->
            apply(results.isNotEmpty() && results.all { it == PackageManager.PERMISSION_GRANTED })
        }
    }

    private fun chooseLocation(onChosen: () -> Unit) {
        val dialog = LocationDialog(activity)

        dialog.setOnLocationUpdateListener { onChosen() }
        dialog.show()
    }

    override fun blurBehind(): Boolean = true

    override fun getDesiredInitialState(): Int = BottomSheetBehavior.STATE_EXPANDED
}

@Composable
private fun ClockSettingsContent(
    preferences: SharedPreferences,
    weatherPreferences: SharedPreferences,
    setEvents: (SharedPreferences, Boolean, (Boolean) -> Unit) -> Unit,
    chooseLocation: (() -> Unit) -> Unit
) {
    val activity = LocalContext.current
    var style by remember {
        mutableStateOf(SecondsStyle.from(preferences.getString(SecondsStyle.PREFERENCE, null)))
    }
    var imperial by remember {
        mutableStateOf(
            preferences.getBoolean(
                StylizedClockView.IMPERIAL_KEY, Utils.isSystemUsingImperial(activity)
            )
        )
    }
    var includeDate by remember {
        mutableStateOf(preferences.getBoolean(StylizedClockView.INCLUDE_DATE_KEY, false))
    }
    var includeWeather by remember {
        mutableStateOf(weatherPreferences.getBoolean(Weather.FORECAST_KEY, true))
    }
    var imperialWeather by remember {
        mutableStateOf(
            weatherPreferences.getBoolean(Weather.IMPERIAL_KEY, Utils.isSystemUsingImperial(activity))
        )
    }
    var location by remember { mutableStateOf(locationName(activity, weatherPreferences)) }
    var includeEvents by remember {
        mutableStateOf(
            preferences.getBoolean(StylizedClockView.INCLUDE_EVENTS_KEY, false) &&
                ClockEvents.canRead(activity)
        )
    }

    ClockSettings(
        style = style,
        onStyle = {
            style = it
            preferences.edit { putString(SecondsStyle.PREFERENCE, it.key) }
        },
        backgroundAlpha = preferences.getInt(StylizedClockView.BACKGROUND_ALPHA_KEY, 0),
        onBackgroundAlpha = {
            preferences.edit { putInt(StylizedClockView.BACKGROUND_ALPHA_KEY, it) }
        },
        switches = listOf(
            FeatureSwitch(R.drawable.ic_ruler, R.string.imperial_units, imperial) {
                imperial = it
                preferences.edit { putBoolean(StylizedClockView.IMPERIAL_KEY, it) }
            },
            FeatureSwitch(R.drawable.ic_label, R.string.clock_include_date, includeDate) {
                includeDate = it
                preferences.edit { putBoolean(StylizedClockView.INCLUDE_DATE_KEY, it) }
            },
            FeatureSwitch(R.drawable.ic_weather, R.string.weather, includeWeather) {
                includeWeather = it
                weatherPreferences.edit { putBoolean(Weather.FORECAST_KEY, it) }
            },
            FeatureSwitch(R.drawable.ic_notifications, R.string.clock_events, includeEvents) { wanted ->
                setEvents(preferences, wanted) { includeEvents = it }
            }
        )
    ) {
        if (includeWeather) {
            SectionTitle(R.string.weather)
            Section {
                DetailRow(R.drawable.ic_location, stringResource(R.string.weather_location), location, {
                    chooseLocation { location = locationName(activity, weatherPreferences) }
                })
                SwitchRow(R.drawable.ic_ruler, stringResource(R.string.imperial_units), imperialWeather) {
                    imperialWeather = it
                    weatherPreferences.edit { putBoolean(Weather.IMPERIAL_KEY, it) }
                }
            }
        }
    }
}

// The place the forecast is for, as the weather settings name it
private fun locationName(context: Context, weatherPreferences: SharedPreferences): String {
    val precise = weatherPreferences.getBoolean(Weather.PRECISE_LOCATION, false) &&
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    return if (precise) {
        context.getString(R.string.precise_location)
    } else {
        weatherPreferences.getString(Weather.LOCATION_NAME, null)
            ?: context.getString(R.string.location_ip_based)
    }
}

/** A line of the settings with a switch. */
private class FeatureSwitch(
    @DrawableRes val icon: Int,
    @StringRes val label: Int,
    val checked: Boolean,
    val onChange: (Boolean) -> Unit
)

@Composable
private fun ClockSettings(
    style: SecondsStyle,
    onStyle: (SecondsStyle) -> Unit,
    backgroundAlpha: Int,
    onBackgroundAlpha: (Int) -> Unit,
    switches: List<FeatureSwitch>,
    more: @Composable () -> Unit
) {
    Column(
        Modifier
            .nestedScroll(rememberNestedScrollInteropConnection())
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        SectionTitle(R.string.clock_seconds, first = true)
        StylePicker(style, onStyle)

        SectionTitle(R.string.clock)
        Section {
            OpacityRow(backgroundAlpha, onBackgroundAlpha)

            switches.forEach { feature ->
                SwitchRow(feature.icon, stringResource(feature.label), feature.checked, feature.onChange)
            }
        }

        more()
    }
}

@Composable
private fun StylePicker(selected: SecondsStyle, onSelect: (SecondsStyle) -> Unit) {
    var uptime by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis { uptime = SystemClock.uptimeMillis() }
        }
    }

    Section {
        SecondsStyle.entries.chunked(STYLES_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                row.forEach { style ->
                    StyleTile(
                        style = style,
                        selected = style == selected,
                        uptime = { uptime },
                        onClick = { onSelect(style) },
                        modifier = Modifier.weight(1f)
                    )
                }

                repeat(STYLES_PER_ROW - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StyleTile(
    style: SecondsStyle,
    selected: Boolean,
    uptime: () -> Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .rowBackground(onClick = onClick)
            .then(
                if (selected) {
                    Modifier.border(2.dp, colors.primary, RoundedCornerShape(5.dp))
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SecondsPreview(style, uptime)
        Spacer(Modifier.size(8.dp))
        Label(
            stringResource(style.label),
            Modifier.fillMaxWidth(),
            size = 13.sp,
            font = DmSansMedium,
            tight = false,
            align = TextAlign.Center
        )
    }
}

@Composable
private fun SecondsPreview(style: SecondsStyle, uptime: () -> Long) {
    val colors = MaterialTheme.colorScheme
    val renderer = remember(style) { style.createRenderer() }
    val frame = remember { SecondsFrame() }
    val background = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val foreground = remember { Paint(Paint.ANTI_ALIAS_FLAG) }

    Canvas(Modifier.size(PreviewWidth, PreviewHeight)) {
        val now = uptime()

        background.color = colors.primaryContainer.toArgb()
        foreground.color = colors.primary.toArgb()

        frame.bounds.set(0f, 0f, size.width, size.height)
        frame.cornerRadius = size.height * PREVIEW_CORNER
        frame.progress = (now % PREVIEW_MINUTE_MILLIS) / PREVIEW_MINUTE_MILLIS.toFloat()
        frame.uptimeMillis = now
        frame.background = background
        frame.foreground = foreground

        drawIntoCanvas { renderer.draw(it.nativeCanvas, frame) }
    }
}
