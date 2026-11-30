/*
 * Copyright (C) 2026 Yutila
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

package com.clyse.halo.activities.launcher.widgets;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Path;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;

import androidx.core.content.res.ResourcesCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.clyse.halo.R;
import com.clyse.halo.activities.settings.dialogs.search.engine.SearchEngineDialog;
import com.clyse.halo.blocks.BackgroundDialog;
import com.clyse.halo.blocks.Block;
import com.clyse.halo.blocks.BlockBackgrounds;
import com.clyse.halo.preferences.Vibrations;
import com.clyse.halo.sheet.drawer.dialog.ApplicationsDialog;
import com.clyse.halo.themes.ThemedActivity;
import com.clyse.halo.ui.Measurements;
import com.clyse.halo.ui.common.frame.FramedMenu;
import com.clyse.halo.ui.common.grid.DraggableGridItem;
import com.clyse.halo.ui.common.grid.DynamicGridLayout;
import com.clyse.halo.ui.popup.PopupMenu;
import com.clyse.halo.ui.utils.LayoutSizeObserver;

public class SearchWidget {
    public static final String SEARCH_WIDGET_KEY = "com.clyse.halo.HOMESCREEN_SEARCH_WIDGET_VISIBLE";

    private static final String SEARCH_TAG = "SearchWidget";
    private static final int FRAME_GAP_DP = 4;

    // How far the lobes of the button reach, as a share of half its view
    private static final float BUTTON_REACH = 1.08f;

    private final SharedPreferences preferences;
    private final ThemedActivity activity;
    private final Runnable rearrange;

    private SharedPreferences.OnSharedPreferenceChangeListener listener;
    private DynamicGridLayout.ItemLayoutData layoutData;
    private DraggableGridItem gridItem;
    private View background;

    /**
     * @param rearrange puts the home screen in rearrange mode
     */
    public SearchWidget(ThemedActivity activity, Runnable rearrange) {
        this.activity = activity;
        this.rearrange = rearrange;

        this.preferences = activity.getApplicationContext().getSettings();
    }

    public void attach(DynamicGridLayout container) {
        if (gridItem != null) {
            return;
        }

        gridItem = new DraggableGridItem(activity);
        gridItem.itemId = SEARCH_TAG;

        layoutData = new DynamicGridLayout.ItemLayoutData(SEARCH_TAG,
                0, 0, 1, 1);
        layoutData.maxColSpan = 1;
        layoutData.maxRowSpan = 1;

        ViewGroup root = (ViewGroup) activity.getLayoutInflater()
                .inflate(R.layout.home_search, gridItem, false);

        background = root.findViewById(R.id.background);
        setBackgroundOpacity(BlockBackgrounds.get(activity, Block.SEARCH));
        LayoutSizeObserver.attach(background, LayoutSizeObserver.WIDTH | LayoutSizeObserver.HEIGHT,
                new LayoutSizeObserver.OnChange() {
                    @Override
                    public void onChange(View view, int watchFlags) {
                        background.setPivotX(background.getWidth() / 2f);
                        background.setPivotY(background.getHeight() / 2f);
                    }
                });
        background.setPivotX(background.getWidth() / 2f);
        background.setPivotY(background.getHeight() / 2f);

        ObjectAnimator rotate = ObjectAnimator.ofFloat(background, View.ROTATION, 0f, 360f);
        rotate.setDuration(50000);
        rotate.setRepeatCount(ValueAnimator.INFINITE);
        rotate.setInterpolator(new LinearInterpolator());
        rotate.start();

        // A circle around the button, wide enough for its lobes. Drawn on the grid item,
        // which is not clipped: the circle is wider than this view.
        Rect button = new Rect();
        FramedMenu menu = new FramedMenu(activity, gridItem, (path, side) -> {
            button.set(0, 0, background.getWidth(), background.getHeight());
            gridItem.offsetDescendantRectToMyCoords(background, button);

            path.addCircle(button.exactCenterX(), button.exactCenterY(),
                    Math.min(button.width(), button.height()) / 2f * BUTTON_REACH
                            + Measurements.dpToPx(FRAME_GAP_DP), Path.Direction.CW);
        });
        // The button stops turning while it is framed
        menu.setFramedListener(framed -> {
            if (framed) {
                rotate.pause();
            } else {
                rotate.resume();
            }
        });

        root.setOnTouchListener(menu.touchListener(
                view1 -> {
                    Vibrations.getInstance().vibrate();

                    //noinspection deprecation
                    LocalBroadcastManager.getInstance(activity)
                            .sendBroadcastSync(new Intent(ApplicationsDialog.INTENT_LAUNCH_SEARCH));
                }, this::createMenu));

        gridItem.addView(root);

        listener = (sharedPreferences, key) -> {
            if (SEARCH_WIDGET_KEY.equals(key)) {
                container.showItem(gridItem, layoutData, sharedPreferences.getBoolean(SEARCH_WIDGET_KEY, true));
            }
        };
        preferences.registerOnSharedPreferenceChangeListener(listener);

        container.showItem(gridItem, layoutData, preferences.getBoolean(SEARCH_WIDGET_KEY, true));
    }

    private PopupMenu createMenu() {
        PopupMenu menu = new PopupMenu(activity);
        Resources resources = activity.getResources();

        menu.add(new PopupMenu.Item(resources.getString(R.string.search_engine),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_search_engine, activity.getTheme()),
                view -> new SearchEngineDialog(activity).show()));

        menu.add(new PopupMenu.Item(resources.getString(R.string.background),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_opacity, activity.getTheme()),
                view -> new BackgroundDialog(activity, Block.SEARCH, this::setBackgroundOpacity).show()));

        menu.add(new PopupMenu.Item(resources.getString(R.string.rearrange),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_move, activity.getTheme()),
                view -> view.post(rearrange)));

        return menu;
    }

    // The magnifier stays as it is
    private void setBackgroundOpacity(float opacity) {
        if (background.getBackground() != null) {
            background.getBackground().mutate().setAlpha(Math.round(opacity * 255));
        }
    }

    public void detach() {
        if (listener != null) {
            preferences.unregisterOnSharedPreferenceChangeListener(listener);
        }
    }
}