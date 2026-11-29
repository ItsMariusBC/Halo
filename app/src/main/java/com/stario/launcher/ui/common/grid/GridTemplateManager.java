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

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.RawRes;

import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;
import com.stario.launcher.Stario;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.utils.Utils;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GridTemplateManager {
    private static final String TAG = "GridTemplateManager";

    private final Map<String, GridTemplate> templateCache;
    private final SharedPreferences prefs;

    public GridTemplateManager(@NonNull Stario context,
                               @NonNull String identifier, @RawRes int templateId) {
        this.templateCache = new HashMap<>();
        this.prefs = context.getSharedPreferences(Entry.GRID_TEMPLATE_MANAGER
                .toSubPreference(identifier), Context.MODE_PRIVATE);

        if (templateId == 0) {
            Log.w(TAG, "GridTemplateManager: a template file has not been provided.");
        } else {
            try {
                InputStream inputStream = context.getResources().openRawResource(templateId);

                List<GridTemplate> list = Utils.getGsonInstance()
                        .fromJson(new InputStreamReader(inputStream),
                                new TypeToken<List<GridTemplate>>() {
                                }.getType());

                if (list != null) {
                    for (GridTemplate template : list) {
                        template.processItems();
                        templateCache.put(template.getDimensionsKey(), template);
                    }
                }
            } catch (Exception exception) {
                Log.e(TAG, "loadTemplates: " + exception);
            }
        }
    }

    public Map<String, DynamicGridLayout.ItemLayoutData> getLayoutForSize(int cols, int rows) {
        Map<String, DynamicGridLayout.ItemLayoutData> layout = new HashMap<>();
        String key = cols + "x" + rows;

        GridTemplate template = templateCache.get(key);
        if (template != null) {
            layout.putAll(template.getItemMap());
        }

        String savedJson = prefs.getString("state_" + key, null);
        if (savedJson != null) {
            Type type = new TypeToken<Map<String,
                    DynamicGridLayout.ItemLayoutData>>() {
            }.getType();

            Map<String, DynamicGridLayout.ItemLayoutData> savedMap =
                    Utils.getGsonInstance().fromJson(savedJson, type);
            layout.putAll(savedMap);
        }

        return layout;
    }

    /**
     * Layout of a grid whose rows are split into {@code steps}. Until one is saved, it is the
     * layout of the grid of whole rows, stretched to the finer rows.
     *
     * @param rows number of whole rows
     */
    public Map<String, DynamicGridLayout.ItemLayoutData> getFineLayout(int cols, int rows, int steps) {
        String savedJson = prefs.getString(fineKey(cols, rows, steps), null);

        if (savedJson != null) {
            Type type = new TypeToken<Map<String,
                    DynamicGridLayout.ItemLayoutData>>() {
            }.getType();

            Map<String, DynamicGridLayout.ItemLayoutData> savedMap =
                    Utils.getGsonInstance().fromJson(savedJson, type);

            if (savedMap != null) {
                return savedMap;
            }
        }

        return scaleRows(getLayoutForSize(cols, rows), steps);
    }

    public void saveFineLayout(int cols, int rows, int steps,
                               Map<String, DynamicGridLayout.ItemLayoutData> map) {
        prefs.edit().putString(fineKey(cols, rows, steps),
                Utils.getGsonInstance().toJson(map)).apply();
    }

    // Apart from the keys of whole rows, which a fine grid of another size could match
    private static String fineKey(int cols, int rows, int steps) {
        return "state_" + cols + "x" + rows + "_steps" + steps;
    }

    /**
     * The same layout on rows split into {@code steps}: every position and size along the
     * rows is multiplied, the columns stay as they are.
     */
    static Map<String, DynamicGridLayout.ItemLayoutData> scaleRows(
            Map<String, DynamicGridLayout.ItemLayoutData> layout, int steps) {
        Map<String, DynamicGridLayout.ItemLayoutData> scaled = new HashMap<>();

        for (Map.Entry<String, DynamicGridLayout.ItemLayoutData> entry : layout.entrySet()) {
            scaled.put(entry.getKey(), DynamicGridLayout.ItemLayoutData.scaledRows(entry.getValue(), steps));
        }

        return scaled;
    }

    public void saveUserLayout(int cols, int rows, Map<String, DynamicGridLayout.ItemLayoutData> map) {
        prefs.edit().putString("state_" + cols + "x" + rows,
                Utils.getGsonInstance().toJson(map)).apply();
    }

    public static class GridTemplate {
        private transient Map<String, DynamicGridLayout.ItemLayoutData> itemMap;

        @SerializedName("items")
        public List<DynamicGridLayout.ItemLayoutData> itemList;

        @SerializedName("cols")
        public int cols;

        @SerializedName("rows")
        public int rows;

        public GridTemplate() {
            this.itemMap = new HashMap<>();
            this.itemList = new ArrayList<>();
        }

        public void processItems() {
            itemMap = new HashMap<>();
            if (itemList != null) {
                for (DynamicGridLayout.ItemLayoutData item : itemList) {
                    itemMap.put(item.id, item);
                }
            }
        }

        public Map<String, DynamicGridLayout.ItemLayoutData> getItemMap() {
            if (itemMap == null || (itemMap.isEmpty() && !itemList.isEmpty())) {
                processItems();
            }

            return itemMap;
        }

        public String getDimensionsKey() {
            return cols + "x" + rows;
        }
    }
}