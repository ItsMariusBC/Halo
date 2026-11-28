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

package com.stario.launcher.apps;

import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.UserHandle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.stario.launcher.R;
import com.stario.launcher.Stario;
import com.stario.launcher.activities.launcher.widgets.pins.PinnedCategory;
import com.stario.launcher.apps.families.AppFamily;
import com.stario.launcher.apps.families.AppFamilyResolver;
import com.stario.launcher.apps.interfaces.LauncherApplicationListener;
import com.stario.launcher.apps.interfaces.LauncherProfileListener;
import com.stario.launcher.preferences.Entry;
import com.stario.launcher.ui.utils.UiUtils;
import com.stario.launcher.utils.Utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CategoryManager {
    private static final HashMap<Integer, Integer> DEFAULT_CATEGORIES = new HashMap<>() {{
        putIfAbsent(MANAGED_CATEGORY, R.string.managed);
        putIfAbsent(AppFamily.COMMUNICATION.getId(), R.string.communication);
        putIfAbsent(AppFamily.INTERNET.getId(), R.string.internet);
        putIfAbsent(AppFamily.GAMES.getId(), R.string.games);
        putIfAbsent(AppFamily.MEDIA.getId(), R.string.media);
        putIfAbsent(AppFamily.FINANCE.getId(), R.string.finance);
        putIfAbsent(AppFamily.SMART_HOME.getId(), R.string.smart_home);
        putIfAbsent(AppFamily.UTILITIES.getId(), R.string.utilities);
    }};
    private static final int NO_CATEGORY = -1;
    private static final int MANAGED_CATEGORY = -2;
    private static CategoryManager instance = null;

    private final Map<UserHandle, LauncherApplicationListener> profileListeners;
    private final HashMap<String, String> resolvedCategoryResources;
    private final CategoryMappings.Comparator<Category> comparator;
    private final List<CategoryListener> categoryListeners;
    private final SharedPreferences customCategoryNames;
    private final SharedPreferences remappedCategories;
    private final AppFamilyResolver familyResolver;
    private final PackageManager packageManager;
    private final List<Category> categories;

    private CategoryManager(@NonNull Stario stario) {
        this.categories = Collections.synchronizedList(new ArrayList<>());
        this.remappedCategories = stario.getSharedPreferences(Entry.CATEGORIES);
        this.customCategoryNames = stario.getSharedPreferences(Entry.CATEGORY_NAMES);
        this.packageManager = stario.getPackageManager();
        this.familyResolver = new AppFamilyResolver(packageManager);
        this.resolvedCategoryResources = new HashMap<>();
        this.profileListeners = new HashMap<>();
        this.categoryListeners = new ArrayList<>();

        migrateLegacyCategories(stario.getSharedPreferences(Entry.PINNED_CATEGORY));

        CategoryMappings.from(stario);
        comparator = CategoryMappings.getCategoryComparator();

        for (ProfileApplicationManager manager : ProfileManager.getInstance().getProfiles()) {
            registerProfile(manager);
        }

        ProfileManager.getInstance()
                .addLauncherProfileListener(new LauncherProfileListener() {
                    @Override
                    public void onInserted(UserHandle handle) {
                        ProfileApplicationManager manager = ProfileManager
                                .getInstance().getProfile(handle);

                        if (manager != null) {
                            registerProfile(manager);
                        }
                    }

                    @Override
                    public void onRemoved(UserHandle handle) {
                        unregisterProfile(handle);
                    }
                });
    }

    public static CategoryManager from(Stario stario) {
        if (instance == null) {
            instance = new CategoryManager(stario);
        }

        DEFAULT_CATEGORIES.forEach((id, resource) ->
                instance.resolvedCategoryResources.put(Utils.intToUUID(id).toString(),
                        stario.getResources().getString(resource))
        );

        return instance;
    }

    public static CategoryManager getInstance() {
        if (instance == null) {
            throw new RuntimeException("Applications not initialized.");
        }

        return instance;
    }

    /**
     * @return whether the identifier is the one of the work profile category
     */
    public static boolean isManaged(UUID identifier) {
        return Utils.intToUUID(MANAGED_CATEGORY).equals(identifier);
    }

    private void registerProfile(ProfileApplicationManager manager) {
        LauncherApplicationListener listener = new LauncherApplicationListener() {
            @Override
            public void onUpdated(LauncherApplication application) {
                for (Category category : categories) {
                    if (category.applications.contains(application)) {
                        for (Category.CategoryItemListener itemListener : category.listeners) {
                            itemListener.onUpdated(application);
                        }

                        for (CategoryListener categoryListener : categoryListeners) {
                            categoryListener.onChanged(category);
                        }
                    }
                }
            }
        };

        manager.addApplicationListener(listener);
        profileListeners.put(manager.handle, listener);
    }

    private void unregisterProfile(UserHandle handle) {
        LauncherApplicationListener listener = profileListeners.remove(handle);
        ProfileApplicationManager manager = ProfileManager.getInstance().getProfile(handle);

        if (manager != null && listener != null) {
            manager.removeApplicationListener(listener);
        }
    }

    public void addOnReadyListener(CategoryManager.OnLoadReadyListener readyListener) {
        if (isReady()) {
            readyListener.onReady();

            return;
        }

        for (ProfileApplicationManager manager : ProfileManager.getInstance().getProfiles()) {
            manager.addOnReadyListener(m -> {
                if (isReady()) {
                    readyListener.onReady();
                }
            });
        }
    }

    public boolean isReady() {
        for (ProfileApplicationManager manager : ProfileManager.getInstance().getProfiles()) {
            if (!manager.isReady()) {
                return false;
            }
        }

        return true;
    }

    public Category get(int index) {
        return categories.get(index);
    }

    public Category get(UUID identifier) {
        for (Category category : categories) {
            if (category.identifier.equals(identifier)) {
                return category;
            }
        }

        return null;
    }

    public UUID getIdentifier(String name) {
        return getIdentifier(name, false);
    }

    public UUID getIdentifier(String name, boolean includeDefaults) {
        if (name == null) {
            return null;
        }

        ArrayList<UUID> testedDefaults = new ArrayList<>();

        for (Category category : categories) {
            String categoryName = getCategoryName(category.identifier);

            if (categoryName != null && categoryName.equalsIgnoreCase(name)) {
                return category.identifier;
            }

            if (resolvedCategoryResources.containsKey(category.identifier.toString())) {
                testedDefaults.add(category.identifier);
            }
        }

        if (includeDefaults) {
            for (Map.Entry<String, String> tester : resolvedCategoryResources.entrySet()) {
                if (tester.getValue().equalsIgnoreCase(name) &&
                        !testedDefaults.contains(UUID.fromString(tester.getKey()))) {

                    return UUID.fromString(tester.getKey());
                }
            }
        }

        return null;
    }

    public String getCategoryName(UUID identifier) {
        String name = customCategoryNames.getString(identifier.toString(), null);

        if (name == null) {
            name = resolvedCategoryResources.get(identifier.toString());
        }

        return name;
    }

    private int indexOf(UUID identifier) {
        for (int index = 0; index < size(); index++) {
            if (get(index).identifier.equals(identifier)) {
                return index;
            }
        }

        return NO_CATEGORY;
    }

    public int indexOf(Category category) {
        return categories.indexOf(category);
    }

    public List<Category> getAll() {
        return Collections.unmodifiableList(categories);
    }

    public String getSuggestion(String input) {
        if (input == null) {
            return null;
        }

        for (String tester : resolvedCategoryResources.values()) {
            if (tester.toLowerCase().startsWith(input.toLowerCase())) {
                return tester;
            }
        }

        for (Category category : categories) {
            String name = getCategoryName(category.identifier);

            if (name != null && name.toLowerCase().startsWith(input.toLowerCase())) {
                return name;
            }
        }

        return null;
    }

    private String getRemappedCategoryKey(@NonNull ApplicationInfo info, @NonNull UserHandle handle) {
        return handle.equals(ProfileManager.getOwner()) ?
                info.packageName : info.packageName + ":" + handle.hashCode();
    }

    public @NonNull UUID getCategoryIdentifier(@NonNull ApplicationInfo applicationInfo, @NonNull UserHandle handle) {
        return getCategoryIdentifier(applicationInfo, handle, null);
    }

    /**
     * Unless the user moved the application, this queries the package manager.
     *
     * @param systemLabel the label the application ships with; loaded when {@code null}
     */
    public @NonNull UUID getCategoryIdentifier(@NonNull ApplicationInfo applicationInfo, @NonNull UserHandle handle,
                                               @Nullable String systemLabel) {
        String key = getRemappedCategoryKey(applicationInfo, handle);

        if (remappedCategories.contains(key)) {
            String identifier = remappedCategories.getString(key, null);

            try {
                return UUID.fromString(identifier);
            } catch (IllegalArgumentException exception) {
                remappedCategories.edit()
                        .remove(key)
                        .apply();
            }
        }

        if (!handle.equals(ProfileManager.getOwner())) {
            return Utils.intToUUID(MANAGED_CATEGORY);
        }

        if (systemLabel == null) {
            systemLabel = applicationInfo.loadLabel(packageManager).toString();
        }

        return AppFamilyResolver.identifierOf(
                familyResolver.familyOf(applicationInfo, systemLabel));
    }

    /**
     * To be called when an application is installed, updated or removed.
     */
    public void invalidateFamilies() {
        familyResolver.invalidate();
    }

    // Categories used to mirror what applications declare. Applications the user moved
    // to one of them, and the pinned category, now point to the family that replaces it.
    private void migrateLegacyCategories(SharedPreferences pinnedCategory) {
        SharedPreferences.Editor editor = remappedCategories.edit();

        for (Map.Entry<String, ?> entry : remappedCategories.getAll().entrySet()) {
            String migrated = migrate(entry.getValue());

            if (migrated == null) {
                editor.remove(entry.getKey());
            } else if (!migrated.equals(entry.getValue())) {
                editor.putString(entry.getKey(), migrated);
            }
        }

        editor.apply();

        String pinned = pinnedCategory.getString(PinnedCategory.PINNED_CATEGORY, null);
        if (pinned != null) {
            String migrated = migrate(pinned);

            if (migrated == null) {
                pinnedCategory.edit().remove(PinnedCategory.PINNED_CATEGORY).apply();
            } else if (!migrated.equals(pinned)) {
                pinnedCategory.edit().putString(PinnedCategory.PINNED_CATEGORY, migrated).apply();
            }
        }
    }

    private static String migrate(Object identifier) {
        if (!(identifier instanceof String)) {
            return null;
        }

        try {
            UUID migrated = AppFamilyResolver.migrate(UUID.fromString((String) identifier));

            return migrated != null ? migrated.toString() : null;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    public int size() {
        return categories.size();
    }

    private synchronized int addCategory(UUID identifier) {
        Category categoryToAdd = new Category(identifier);

        int left = 0;
        int right = size() - 1;

        while (left <= right) {
            int middle = (left + right) / 2;

            Category categoryAtMiddle = get(middle);
            int compareValue = comparator.compare(categoryAtMiddle, categoryToAdd);

            if (compareValue < 0) {
                left = middle + 1;
            } else if (compareValue > 0) {
                right = middle - 1;
            } else {
                return middle;
            }
        }

        categories.add(left, categoryToAdd);

        for (CategoryListener listener : categoryListeners) {
            listener.onCreated(categoryToAdd);
        }

        return left;
    }

    public UUID addCustomCategory(String name) {
        UUID identifier = getIdentifier(name, true);
        if (identifier == null) {
            identifier = UUID.randomUUID();

            customCategoryNames.edit()
                    .putString(identifier.toString(), name).apply();
        } else {
            if (indexOf(identifier) == NO_CATEGORY) {
                addCategory(identifier);
            }
        }

        return identifier;
    }

    public void updateCategory(LauncherApplication application, UUID uuid) {
        if (uuid == null || application.getCategory().equals(uuid)) {
            return;
        }

        remappedCategories.edit()
                .putString(getRemappedCategoryKey(application.info, application.handle), uuid.toString())
                .apply();

        UUID category = getCategoryIdentifier(application.info, application.handle);

        if (!application.category.equals(category)) {
            removeApplication(application);
            application.category = category;
            addApplication(application);
        }
    }

    public void updateCategory(UUID categoryIdentifier, String text) {
        if (getIdentifier(text, true) != null) {
            return;
        }

        customCategoryNames.edit()
                .putString(categoryIdentifier.toString(), text)
                .apply();

        for (CategoryListener listener : categoryListeners) {
            listener.onChanged(get(categoryIdentifier));
        }
    }

    public synchronized void addApplication(LauncherApplication application) {
        ProfileApplicationManager manager =
                ProfileManager.getInstance()
                        .getProfile(application.getProfile());

        if (manager != null && manager.isVisibleToUser(application)) {
            UiUtils.post(() -> {
                int index = indexOf(application.getCategory());

                if (index == NO_CATEGORY) {
                    index = addCategory(application.getCategory());
                }

                Category category = get(index);
                category.addApplication(application);
            });
        }
    }

    public synchronized void removeApplication(LauncherApplication application) {
        int index = indexOf(application.getCategory());

        if (index != NO_CATEGORY) {
            UiUtils.post(() -> {
                Category category = get(index);
                category.removeApplication(application);

                if (category.getSize() == 0) {
                    for (CategoryListener listener : categoryListeners) {
                        listener.onPrepareRemoval(category);
                    }

                    category.clearListeners();
                    categories.remove(index);

                    for (CategoryListener listener : categoryListeners) {
                        listener.onRemoved(category);
                    }
                }
            });
        }
    }

    public void swap(int index1, int index2) {
        Collections.swap(categories, index1, index2);

        comparator.updatePermutation();
    }

    public void addOnCategoryUpdateListener(CategoryListener updateListener) {
        if (updateListener != null) {
            categoryListeners.add(updateListener);
        }
    }

    public void removeOnCategoryUpdateListener(CategoryListener updateListener) {
        if (updateListener != null) {
            categoryListeners.remove(updateListener);
        }
    }

    /**
     * These callbacks do not guarantee that will be run on the UI thread
     */
    public interface CategoryListener {
        default void onCreated(Category category) {
        }

        default void onChanged(Category category) {
        }

        /**
         * This will always be called before {@link #onRemoved(Category)}
         */
        default void onPrepareRemoval(Category category) {
        }

        /**
         * This will always be called after {@link #onPrepareRemoval(Category)}
         */
        default void onRemoved(Category category) {
        }
    }

    public interface OnLoadReadyListener {
        void onReady();
    }
}