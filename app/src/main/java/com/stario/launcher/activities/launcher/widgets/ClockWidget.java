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

import android.app.ActivityOptions;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.provider.AlarmClock;
import android.view.View;

import androidx.core.content.res.ResourcesCompat;

import com.stario.launcher.R;
import com.stario.launcher.activities.settings.dialogs.ClockDialog;
import com.stario.launcher.preferences.Vibrations;
import com.stario.launcher.sheet.SheetsFocusController;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.common.StylizedClockView;
import com.stario.launcher.ui.common.grid.DraggableGridItem;
import com.stario.launcher.ui.common.grid.DynamicGridLayout;
import com.stario.launcher.ui.popup.PopupMenu;
import com.stario.launcher.ui.utils.UiUtils;

public class ClockWidget {
    public static final String CLOCK_WIDGET_KEY = "com.stario.HOMESCREEN_CLOCK_WIDGET_VISIBLE";

    private static final String CLOCK_TAG = "StylizedClockGlance";

    private final SharedPreferences preferences;
    private final ThemedActivity activity;
    private final Runnable rearrange;

    private SharedPreferences.OnSharedPreferenceChangeListener listener;
    private DynamicGridLayout.ItemLayoutData layoutData;
    private DraggableGridItem gridItem;
    private boolean isAttached;
    private boolean menuRequested;

    /**
     * @param rearrange puts the home screen in rearrange mode
     */
    public ClockWidget(ThemedActivity activity, Runnable rearrange) {
        this.isAttached = false;
        this.activity = activity;
        this.rearrange = rearrange;

        this.preferences = activity.getApplicationContext().getSettings();
    }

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

        StylizedClockView root = (StylizedClockView) activity.getLayoutInflater()
                .inflate(R.layout.home_clock, gridItem, false);
        root.setHapticFeedbackEnabled(false);
        root.setOnTouchListener(SheetsFocusController.createClickTouchListener(view -> {
            Vibrations.getInstance().vibrate();

            Intent intent = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            if (intent.resolveActivity(activity.getPackageManager()) != null) {
                activity.startActivity(intent, ActivityOptions.makeScaleUpAnimation(root,
                        0, 0, root.getMeasuredWidth(), root.getMeasuredHeight()).toBundle());
            }
        }, view -> {
            Vibrations.getInstance().vibrate();

            menuRequested = true;
            showOptions(root);
            return true;
        }, new SheetsFocusController.OnLongClickEventListener() {
            @Override
            public void onDown(long duration) {
                menuRequested = false;
                root.formFrame(duration, isMenuBelow(root));
            }

            @Override
            public void onFinished() {
                // Released before the long press: the frame stays only while the menu is open
                if (!menuRequested) {
                    root.hideFrame();
                }
            }
        }));

        gridItem.addView(root);

        listener = (sharedPreferences, key) -> {
            if (CLOCK_WIDGET_KEY.equals(key)) {
                updateContainerState(container,
                        sharedPreferences.getBoolean(CLOCK_WIDGET_KEY, true));
            }
        };
        preferences.registerOnSharedPreferenceChangeListener(listener);

        updateContainerState(container, preferences.getBoolean(CLOCK_WIDGET_KEY, true));
    }

    // The menu opens under the clock, unless the clock is in the lower half of the screen
    private boolean isMenuBelow(StylizedClockView clock) {
        int[] location = new int[2];
        clock.getLocationInWindow(location);

        return location[1] + clock.getContentBounds().centerY()
                < activity.getWindow().getDecorView().getHeight() / 2f;
    }

    private void showOptions(StylizedClockView clock) {
        PopupMenu menu = new PopupMenu(activity);
        Resources resources = activity.getResources();

        menu.add(new PopupMenu.Item(resources.getString(R.string.clock_settings),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_watch, activity.getTheme()),
                view -> new ClockDialog(activity).show()));

        menu.add(new PopupMenu.Item(resources.getString(R.string.rearrange),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_move, activity.getTheme()),
                view -> view.post(rearrange)));

        menu.setOnDismissListener(clock::hideFrame);

        // The frame grows an arrow, and the menu opens where it points
        boolean below = isMenuBelow(clock);
        clock.pointFrame(() -> menu.showCentered(activity, clock, clock.getContentBounds(),
                below, PopupMenu.PIVOT_CENTER_HORIZONTAL));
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
    }
}