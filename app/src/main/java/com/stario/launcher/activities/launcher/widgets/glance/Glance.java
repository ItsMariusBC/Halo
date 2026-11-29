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

package com.stario.launcher.activities.launcher.widgets.glance;

import android.animation.LayoutTransition;
import android.animation.ObjectAnimator;
import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Path;
import android.graphics.Rect;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.core.content.res.ResourcesCompat;
import androidx.fragment.app.FragmentActivity;

import com.stario.launcher.R;
import com.stario.launcher.activities.settings.dialogs.HomeScreenDialog;
import com.stario.launcher.blocks.BackgroundDialog;
import com.stario.launcher.blocks.Block;
import com.stario.launcher.blocks.BlockBackgrounds;
import com.stario.launcher.themes.ThemedActivity;
import com.stario.launcher.ui.Measurements;
import com.stario.launcher.ui.common.frame.FramedMenu;
import com.stario.launcher.ui.common.glance.GlanceConstraintLayout;
import com.stario.launcher.ui.common.grid.ContentBounds;
import com.stario.launcher.ui.common.grid.DraggableGridItem;
import com.stario.launcher.ui.common.grid.DynamicGridLayout;
import com.stario.launcher.ui.popup.PopupMenu;
import com.stario.launcher.ui.utils.UiUtils;
import com.stario.launcher.ui.utils.animation.Animation;

import java.util.ArrayList;

public class Glance {
    public static final String GLANCE_WIDGET_KEY = "com.stario.HOMESCREEN_GLANCE_VISIBLE";

    private static final String GLANCE_TAG = "GridGlance";
    private static final int FRAME_GAP_DP = 3;

    private final ArrayList<GlanceExtension> extensions;
    private final ThemedActivity activity;
    private final SharedPreferences settings;
    private final Runnable rearrange;

    private LinearLayout extensionContainer;
    private GlanceConstraintLayout root;
    private DraggableGridItem gridItem;
    private DynamicGridLayout.ItemLayoutData layoutData;
    private SharedPreferences.OnSharedPreferenceChangeListener listener;
    private boolean isAttached;
    private float backgroundOpacity;
    private int roomy;
    private int roomyHeight;
    private FramedMenu menu;

    /**
     * @param rearrange puts the home screen in rearrange mode
     */
    public Glance(ThemedActivity activity, Runnable rearrange) {
        this.activity = activity;
        this.settings = activity.getApplicationContext().getSettings();
        this.rearrange = rearrange;
        this.extensions = new ArrayList<>();
    }

    @SuppressLint("ClickableViewAccessibility")
    public void attach(DynamicGridLayout container) {
        DraggableGridItem gridItem = new DraggableGridItem(activity);
        gridItem.itemId = GLANCE_TAG;

        root = (GlanceConstraintLayout) activity.getLayoutInflater()
                .inflate(R.layout.glance, gridItem, false);

        extensionContainer = root.findViewById(R.id.extensions);

        LayoutTransition transition = new LayoutTransition();

        ObjectAnimator changeIn = ObjectAnimator.ofFloat(null, "alpha", 0f, 1f);
        ObjectAnimator changeOut = ObjectAnimator.ofFloat(null, "alpha", 1f, 0f);

        transition.setAnimator(LayoutTransition.APPEARING, changeIn);
        transition.setAnimator(LayoutTransition.DISAPPEARING, changeOut);
        transition.setAnimator(LayoutTransition.CHANGE_APPEARING, changeIn);
        transition.setAnimator(LayoutTransition.CHANGE_DISAPPEARING, changeOut);
        transition.setAnimator(LayoutTransition.CHANGING, changeIn);

        gridItem.addView(root);

        roomy = root.getPaddingTop();
        roomyHeight = extensionContainer.getMinimumHeight();
        this.gridItem = gridItem;

        // See-through, the Glance shrinks to its content, and so does its place
        gridItem.setFit(new DraggableGridItem.Fit() {
            @Override
            public int fittedHeight(int width) {
                if (backgroundOpacity > 0) {
                    return 0;
                }

                root.measure(View.MeasureSpec.makeMeasureSpec(width - gridItem.getPaddingLeft()
                                - gridItem.getPaddingRight(), View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));

                return root.getMeasuredHeight() + gridItem.getPaddingTop() + gridItem.getPaddingBottom();
            }

            @Override
            public boolean contentBounds(@NonNull Rect bounds) {
                if (backgroundOpacity > 0) {
                    return false;
                }

                ContentBounds.of(root, gridItem, bounds);

                return !bounds.isEmpty();
            }
        });

        setBackgroundOpacity(BlockBackgrounds.get(activity, Block.GLANCE));

        // Drawn on the grid item, which leaves room around the pill
        menu = new FramedMenu(activity, gridItem, (path, side) -> {
            float gap = Measurements.dpToPx(FRAME_GAP_DP);
            float radius = Math.min(root.getWidth(), root.getHeight()) / 2f + gap;

            path.addRoundRect(root.getLeft() - gap, root.getTop() - gap,
                    root.getRight() + gap, root.getBottom() + gap,
                    radius, radius, Path.Direction.CW);
        });
        root.setOnTouchListener(menu.touchListener(null, this::createMenu));

        DynamicGridLayout.ItemLayoutData defaultLayoutData =
                new DynamicGridLayout.ItemLayoutData(GLANCE_TAG, 0, 0, 3, 1);
        defaultLayoutData.minColSpan = 3;
        defaultLayoutData.minWidth = Measurements.dpToPx(330);
        defaultLayoutData.maxColSpan = 4;
        defaultLayoutData.maxRowSpan = 1;

        layoutData = defaultLayoutData;

        listener = (sharedPreferences, key) -> {
            if (GLANCE_WIDGET_KEY.equals(key)) {
                updateContainerState(container, sharedPreferences.getBoolean(GLANCE_WIDGET_KEY, true));
            }
        };
        settings.registerOnSharedPreferenceChangeListener(listener);

        updateContainerState(container, settings.getBoolean(GLANCE_WIDGET_KEY, true));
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
            settings.unregisterOnSharedPreferenceChangeListener(listener);
        }
    }

    public void attachViewExtension(GlanceViewExtension extension,
                                    View.OnClickListener additionalClickListener) {
        if (root == null) {
            throw new RuntimeException("Glance should attach itself first before attaching extensions.");
        }

        View view = extension.inflate(activity, extensionContainer);

        extensionContainer.addView(view);
        view.setHapticFeedbackEnabled(false);
        view.setOnTouchListener(menu.touchListener(
                view1 -> {
                    if (extension.getClickListener() != null) {
                        extension.getClickListener().onClick(view1);
                    }

                    if (additionalClickListener != null) {
                        additionalClickListener.onClick(view1);
                    }
                }, this::createMenu));

        extensions.add(extension);
    }

    public void attachViewExtension(GlanceViewExtension extension) {
        attachViewExtension(extension, null);
    }

    public void attachDialogExtension(GlanceDialogExtension extension,
                                      GlanceDialogExtension.TransitionListener listener) {
        if (root == null) {
            throw new RuntimeException("Glance should attach itself first before attaching extensions.");
        }

        extension.addTransitionListener(progress -> {
            // hide the blur
            root.setAlpha(1f - progress);

            if (listener != null) {
                listener.onProgressFraction(progress);
            }

            if (progress == 0) {
                extensionContainer.animate()
                        .alpha(1f)
                        .setDuration(Animation.SHORT.getDuration());
            } else {
                extensionContainer.animate().cancel();
                extensionContainer.setAlpha(0f);
            }
        });

        extension.attach(this);
        extensions.add(extension);
    }

    private void setBackgroundOpacity(float opacity) {
        backgroundOpacity = opacity;
        root.setBackgroundOpacity(opacity);

        // Without a card, the room around the content is no longer needed
        int padding = opacity > 0 ? roomy : 0;
        root.setPadding(root.getPaddingLeft(), padding, root.getPaddingRight(), padding);
        extensionContainer.setMinimumHeight(opacity > 0 ? roomyHeight : 0);

        gridItem.requestFit();
    }

    private PopupMenu createMenu() {
        PopupMenu menu = new PopupMenu(activity);
        Resources resources = activity.getResources();

        menu.add(new PopupMenu.Item(resources.getString(R.string.home),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_home, activity.getTheme()),
                view -> new HomeScreenDialog(activity).show()));

        menu.add(new PopupMenu.Item(resources.getString(R.string.background),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_opacity, activity.getTheme()),
                view -> new BackgroundDialog(activity, Block.GLANCE,
                        this::setBackgroundOpacity).show()));

        menu.add(new PopupMenu.Item(resources.getString(R.string.remove_block),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_delete, activity.getTheme()),
                view -> settings.edit().putBoolean(GLANCE_WIDGET_KEY, false).apply()));

        menu.add(new PopupMenu.Item(resources.getString(R.string.rearrange),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_move, activity.getTheme()),
                view -> view.post(rearrange)));

        return menu;
    }

    View getRootView() {
        return root;
    }

    public void updateSheetSystemUI(boolean value) {
        for (GlanceExtension extension : extensions) {
            if (extension instanceof GlanceDialogExtension) {
                ((GlanceDialogExtension) extension).updateSheetSystemUI(value);
            }
        }
    }

    public FragmentActivity getActivity() {
        return activity;
    }

    public void post(Runnable runnable) {
        root.post(runnable);
    }

    public float getHeight() {
        return root.getHeight();
    }

    public float getWidth() {
        return root.getWidth();
    }

    public void update() {
        for (GlanceExtension extension : extensions) {
            extension.update();
        }
    }

    public boolean hasFocus() {
        for (GlanceExtension extension : extensions) {
            if (extension instanceof GlanceDialogExtension) {
                Dialog dialog = ((GlanceDialogExtension) extension).getDialog();

                if (dialog != null && dialog.isShowing()) {
                    return true;
                }
            }
        }

        return false;
    }
}
