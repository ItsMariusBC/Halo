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

package com.stario.launcher.ui.common.grid;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;

/**
 * The part of a view that shows something: the bounds of the views at the end of its
 * hierarchy that are visible, put together.
 */
public final class ContentBounds {
    private ContentBounds() {
    }

    /**
     * @param view     the view whose content is measured
     * @param ancestor the view whose coordinates the result is in
     * @param bounds   receives the content; empty when nothing shows
     */
    public static void of(@NonNull View view, @NonNull ViewGroup ancestor, @NonNull Rect bounds) {
        bounds.setEmpty();
        collect(view, ancestor, bounds, new Rect());
    }

    private static void collect(View view, ViewGroup ancestor, Rect bounds, Rect scratch) {
        if (view.getVisibility() != View.VISIBLE || view.getWidth() == 0 || view.getHeight() == 0) {
            return;
        }

        if (view instanceof ViewGroup && ((ViewGroup) view).getChildCount() > 0) {
            ViewGroup group = (ViewGroup) view;

            for (int index = 0; index < group.getChildCount(); index++) {
                collect(group.getChildAt(index), ancestor, bounds, scratch);
            }

            return;
        }

        scratch.set(0, 0, view.getWidth(), view.getHeight());
        ancestor.offsetDescendantRectToMyCoords(view, scratch);
        bounds.union(scratch);
    }
}
