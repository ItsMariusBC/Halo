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

package com.stario.launcher.activities.launcher.widgets;

import android.annotation.SuppressLint;
import android.app.ActivityOptions;
import android.content.ActivityNotFoundException;
import android.content.ContentUris;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.database.ContentObserver;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.stario.launcher.R;
import com.stario.launcher.activities.launcher.widgets.glance.extensions.weather.Weather;
import com.stario.launcher.activities.settings.dialogs.ClockDialog;
import com.stario.launcher.activities.settings.dialogs.MorphDemoDialog;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.preferences.Vibrations;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.common.StylizedClockView;
import com.stario.launcher.ui.common.clock.ClockEvent;
import com.stario.launcher.ui.common.clock.ClockEvents;
import com.stario.launcher.ui.common.frame.FramedMenu;
import com.stario.launcher.ui.common.frame.MenuFrame;
import com.stario.launcher.ui.common.grid.DraggableGridItem;
import com.stario.launcher.ui.common.grid.DynamicGridLayout;
import com.stario.launcher.ui.popup.PopupMenu;
import com.stario.launcher.ui.utils.UiUtils;
import com.stario.launcher.utils.Utils;

import java.util.Collections;
import java.util.List;

/**
 * The clock of the home screen, with what it can show around the time: the weather on its
 * right, the date and the coming events under it. A tap opens what was touched.
 */
public class ClockWidget {
    public static final String CLOCK_WIDGET_KEY = "com.stario.HOMESCREEN_CLOCK_WIDGET_VISIBLE";

    // The demo plays once the sheet that started it has slid away
    private static final long DEMO_DELAY_MS = 450L;
    private static final String TAG = "ClockWidget";
    private static final String CLOCK_TAG = "StylizedClockGlance";

    // Events also end, or start to be close enough, while nothing changes in the calendar
    private static final long EVENTS_REFRESH_MILLIS = 5 * 60 * 1000L;

    private final SharedPreferences preferences;
    private final SharedPreferences clockPreferences;
    private final SharedPreferences weatherPreferences;
    private final ThemedActivity activity;
    private final Runnable rearrange;
    private final Weather weather;
    private final Handler handler;
    private final Runnable eventsRefresh;
    private final ContentObserver calendarObserver;

    private SharedPreferences.OnSharedPreferenceChangeListener listener;
    private SharedPreferences.OnSharedPreferenceChangeListener clockListener;
    private SharedPreferences.OnSharedPreferenceChangeListener weatherListener;
    private DefaultLifecycleObserver lifecycleObserver;
    private DynamicGridLayout.ItemLayoutData layoutData;
    private DraggableGridItem gridItem;
    private StylizedClockView root;
    private Weather.Data weatherData;
    private List<ClockEvent> events;
    private boolean observingCalendar;
    private boolean isAttached;
    private float touchX;
    private float touchY;

    /**
     * @param rearrange puts the home screen in rearrange mode
     * @param weather   the weather the clock shows, and opens on a tap
     */
    public ClockWidget(ThemedActivity activity, Runnable rearrange, Weather weather) {
        this.isAttached = false;
        this.activity = activity;
        this.rearrange = rearrange;
        this.weather = weather;
        this.events = Collections.emptyList();
        this.handler = new Handler(Looper.getMainLooper());

        this.preferences = activity.getApplicationContext().getSettings();
        this.clockPreferences = activity.getApplicationContext().getSharedPreferences(Entry.CLOCK);
        this.weatherPreferences = activity.getApplicationContext().getSharedPreferences(Entry.WEATHER);

        this.eventsRefresh = new Runnable() {
            @Override
            public void run() {
                refreshEvents();
                handler.postDelayed(this, EVENTS_REFRESH_MILLIS);
            }
        };
        this.calendarObserver = new ContentObserver(handler) {
            @Override
            public void onChange(boolean selfChange) {
                refreshEvents();
            }
        };
    }

    /** The view the weather opens out of. */
    @Nullable
    public View getAnchorView() {
        return root;
    }

    @SuppressLint("ClickableViewAccessibility")
    public void attach(DynamicGridLayout container) {
        if (gridItem != null) {
            return;
        }

        gridItem = new DraggableGridItem(activity);
        gridItem.itemId = CLOCK_TAG;

        layoutData = new DynamicGridLayout.ItemLayoutData(CLOCK_TAG,
                0, 0, 2, 2);
        layoutData.minColSpan = 2;
        layoutData.minRowSpan = 1;

        root = (StylizedClockView) activity.getLayoutInflater()
                .inflate(R.layout.home_clock, gridItem, false);
        root.setHapticFeedbackEnabled(false);
        // The frame follows the card of the clock and keeps its arrow inside it. It is drawn
        // on the grid item: the clock view draws itself without its overlay.
        FramedMenu menu = new FramedMenu(activity, gridItem, (path, side) -> {
            RectF content = root.getContentBounds();

            MenuFrame.roundRect(path,
                    root.getLeft() + content.left, root.getTop() + content.top,
                    root.getLeft() + content.right, root.getTop() + content.bottom,
                    Math.min(content.width(), content.height()) * 0.1f, side);
        });

        View.OnTouchListener touchListener = menu.touchListener(view -> {
            Vibrations.getInstance().vibrate();

            open(root.targetAt(touchX, touchY));
        }, this::createMenu);

        // Where the finger went down tells what the tap is for
        root.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                touchX = event.getX();
                touchY = event.getY();
            }

            return touchListener.onTouch(view, event);
        });

        gridItem.addView(root);

        listener = (sharedPreferences, key) -> {
            if (CLOCK_WIDGET_KEY.equals(key)) {
                updateContainerState(container,
                        sharedPreferences.getBoolean(CLOCK_WIDGET_KEY, true));
            }
        };
        preferences.registerOnSharedPreferenceChangeListener(listener);

        clockListener = (sharedPreferences, key) -> {
            if (StylizedClockView.INCLUDE_EVENTS_KEY.equals(key)) {
                refreshEvents();
            } else if (StylizedClockView.BACKGROUND_ALPHA_KEY.equals(key)
                    || StylizedClockView.INCLUDE_DATE_KEY.equals(key)) {
                root.relayout();
            }
        };
        clockPreferences.registerOnSharedPreferenceChangeListener(clockListener);

        weather.setOnUpdate(data -> {
            weatherData = data;
            showWeather();
        });
        weatherListener = (sharedPreferences, key) -> {
            if (Weather.FORECAST_KEY.equals(key)) {
                showWeather();

                if (sharedPreferences.getBoolean(Weather.FORECAST_KEY, true)) {
                    weather.update();
                }
            } else if (Weather.IMPERIAL_KEY.equals(key)) {
                showWeather();
            }
        };
        weatherPreferences.registerOnSharedPreferenceChangeListener(weatherListener);

        lifecycleObserver = new DefaultLifecycleObserver() {
            @Override
            public void onResume(@NonNull LifecycleOwner owner) {
                handler.removeCallbacks(eventsRefresh);
                eventsRefresh.run();
            }

            @Override
            public void onPause(@NonNull LifecycleOwner owner) {
                handler.removeCallbacks(eventsRefresh);
            }
        };
        activity.getLifecycle().addObserver(lifecycleObserver);

        updateContainerState(container, preferences.getBoolean(CLOCK_WIDGET_KEY, true));
    }

    private void open(int target) {
        try {
            if (target == StylizedClockView.TARGET_WEATHER) {
                weather.open();
            } else if (target == StylizedClockView.TARGET_DATE) {
                Uri.Builder builder = CalendarContract.CONTENT_URI.buildUpon().appendPath("time");
                ContentUris.appendId(builder, System.currentTimeMillis());

                startActivity(new Intent(Intent.ACTION_VIEW).setData(builder.build()));
            } else if (target >= 0 && target < events.size()) {
                startActivity(events.get(target).openIntent());
            } else {
                startActivity(new Intent(AlarmClock.ACTION_SHOW_ALARMS));
            }
        } catch (ActivityNotFoundException exception) {
            Log.w(TAG, "Nothing to open for " + target, exception);
        }
    }

    private void startActivity(Intent intent) {
        activity.startActivity(intent, ActivityOptions.makeScaleUpAnimation(root,
                0, 0, root.getMeasuredWidth(), root.getMeasuredHeight()).toBundle());
    }

    private void showWeather() {
        if (!weatherPreferences.getBoolean(Weather.FORECAST_KEY, true) || weatherData == null) {
            root.setWeather(null, null);

            return;
        }

        root.setWeather(weatherData.iconCode != null
                        ? ResourcesCompat.getDrawable(activity.getResources(),
                        Weather.getIcon(weatherData.iconCode), activity.getTheme())
                        : null,
                Weather.formatTemperature(activity, weatherData));
    }

    // Read away from the main thread: a calendar can hold many events
    private void refreshEvents() {
        boolean wanted = clockPreferences.getBoolean(StylizedClockView.INCLUDE_EVENTS_KEY, false)
                && ClockEvents.INSTANCE.canRead(activity);

        watchCalendar(wanted);

        if (!wanted) {
            events = Collections.emptyList();
            root.setEvents(events);

            return;
        }

        long now = System.currentTimeMillis();

        Utils.submitTask(() -> {
            List<ClockEvent> upcoming = ClockEvents.INSTANCE.upcoming(activity, now);

            UiUtils.post(() -> {
                events = upcoming;
                root.setEvents(upcoming);
            });
        });
    }

    private void watchCalendar(boolean watch) {
        if (watch && !observingCalendar) {
            activity.getContentResolver().registerContentObserver(
                    CalendarContract.CONTENT_URI, true, calendarObserver);
            observingCalendar = true;
        } else if (!watch && observingCalendar) {
            activity.getContentResolver().unregisterContentObserver(calendarObserver);
            observingCalendar = false;
        }
    }

    private PopupMenu createMenu() {
        PopupMenu menu = new PopupMenu(activity);
        Resources resources = activity.getResources();

        menu.add(new PopupMenu.Item(resources.getString(R.string.clock_settings),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_watch, activity.getTheme()),
                view -> new ClockDialog(activity).show()));

        menu.add(new PopupMenu.Item(resources.getString(R.string.morph_demo),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_animation, activity.getTheme()),
                view -> new MorphDemoDialog(activity, (style, toHours) ->
                        root.postDelayed(() -> root.demo(style, toHours), DEMO_DELAY_MS)).show()));

        menu.add(new PopupMenu.Item(resources.getString(R.string.rearrange),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_move, activity.getTheme()),
                view -> view.post(rearrange)));

        return menu;
    }

    private void updateContainerState(DynamicGridLayout container, boolean shouldBeVisible) {
        UiUtils.post(() -> {
            if (shouldBeVisible && !isAttached) {
                container.addItem(gridItem, layoutData);
                isAttached = true;
            } else if (!shouldBeVisible && isAttached) {
                container.removeItem(gridItem);
                isAttached = false;
            }
        });
    }

    public void detach() {
        if (listener != null) {
            preferences.unregisterOnSharedPreferenceChangeListener(listener);
        }

        if (clockListener != null) {
            clockPreferences.unregisterOnSharedPreferenceChangeListener(clockListener);
        }

        if (weatherListener != null) {
            weatherPreferences.unregisterOnSharedPreferenceChangeListener(weatherListener);
        }

        if (lifecycleObserver != null) {
            activity.getLifecycle().removeObserver(lifecycleObserver);
        }

        weather.setOnUpdate(null);
        handler.removeCallbacks(eventsRefresh);
        watchCalendar(false);
    }
}
