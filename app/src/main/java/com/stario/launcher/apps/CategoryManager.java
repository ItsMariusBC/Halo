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
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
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
    private final SharedPreferences categoryIcons;
    private final SharedPreferences remappedCategories;
    private final AppFamilyResolver familyResolver;
    private final PackageManager packageManager;
    private final List<Category> categories;

    private CategoryManager(@NonNull Stario stario) {
        this.categories = Collections.synchronizedList(new ArrayList<>());
        this.remappedCategories = stario.getSharedPreferences(Entry.CATEGORIES);
        this.customCategoryNames = stario.getSharedPreferences(Entry.CATEGORY_NAMES);
        this.categoryIcons = stario.getSharedPreferences(Entry.CATEGORY_ICONS);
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

        return getAutomaticCategory(applicationInfo, handle, systemLabel);
    }

    // Where the application goes when the user has not moved it
    private @NonNull UUID getAutomaticCategory(@NonNull ApplicationInfo applicationInfo, @NonNull UserHandle handle,
                                               @Nullable String systemLabel) {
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
     * @return the category the application would be sorted in if the user had not moved it
     */
    public @NonNull UUID getAutomaticCategory(@NonNull LauncherApplication application) {
        return getAutomaticCategory(application.info, application.handle, null);
    }

    /**
     * @return whether the application is where the automatic sorting put it
     */
    public boolean isSortedAutomatically(@NonNull LauncherApplication application) {
        return !remappedCategories.contains(getRemappedCategoryKey(application.info, application.handle));
    }

    /**
     * Gives the application back to the automatic sorting.
     */
    public void sortAutomatically(@NonNull LauncherApplication application) {
        remappedCategories.edit()
                .remove(getRemappedCategoryKey(application.info, application.handle))
                .apply();

        place(application, getCategoryIdentifier(application.info, application.handle));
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

    /**
     * Puts the application in the category, where it stays whatever the automatic sorting says.
     */
    public void updateCategory(LauncherApplication application, UUID uuid) {
        if (uuid == null) {
            return;
        }

        remappedCategories.edit()
                .putString(getRemappedCategoryKey(application.info, application.handle), uuid.toString())
                .apply();

        place(application, getCategoryIdentifier(application.info, application.handle));
    }

    private void place(LauncherApplication application, UUID category) {
        if (!application.category.equals(category)) {
            removeApplication(application);
            application.category = category;
            addApplication(application);
        }
    }

    /**
     * @return whether the category was created by the user, as opposed to a family or the
     * category of the work profile
     */
    public boolean isCustom(@NonNull UUID identifier) {
        return !resolvedCategoryResources.containsKey(identifier.toString());
    }

    /**
     * Every category an application can be put in, in the order of the drawer: the ones
     * holding applications, then the families and the categories of the user that are empty.
     * The category of the work profile is left out.
     */
    public List<UUID> getChoices() {
        LinkedHashSet<UUID> identifiers = new LinkedHashSet<>();

        synchronized (categories) {
            for (Category category : categories) {
                identifiers.add(category.identifier);
            }
        }

        for (AppFamily family : AppFamily.values()) {
            identifiers.add(AppFamilyResolver.identifierOf(family));
        }

        for (String key : customCategoryNames.getAll().keySet()) {
            try {
                UUID identifier = UUID.fromString(key);

                if (isCustom(identifier)) {
                    identifiers.add(identifier);
                }
            } catch (IllegalArgumentException exception) {
                // Not a category
            }
        }

        identifiers.remove(Utils.intToUUID(MANAGED_CATEGORY));

        ArrayList<UUID> choices = new ArrayList<>(identifiers);
        choices.sort(Comparator.comparingInt((UUID identifier) -> {
                    int index = indexOf(identifier);

                    return index == NO_CATEGORY ? Integer.MAX_VALUE : index;
                })
                .thenComparingInt(AppFamilyResolver::defaultRank)
                .thenComparing(identifier -> String.valueOf(getCategoryName(identifier)),
                        String.CASE_INSENSITIVE_ORDER));

        return choices;
    }

    // Names are compared without case, as the drawer shows them
    private boolean isNameTaken(String name, @Nullable UUID except) {
        for (UUID identifier : getChoices()) {
            if (!identifier.equals(except) && name.equalsIgnoreCase(getCategoryName(identifier))) {
                return true;
            }
        }

        return false;
    }

    /**
     * Creates an empty category. It shows in the drawer once an application is put in it.
     *
     * @return the new category, or {@code null} when the name is empty or already used
     */
    public @Nullable UUID createCategory(@Nullable String name) {
        String trimmed = name != null ? name.trim() : "";

        if (trimmed.isEmpty() || isNameTaken(trimmed, null)) {
            return null;
        }

        UUID identifier = UUID.randomUUID();
        customCategoryNames.edit()
                .putString(identifier.toString(), trimmed)
                .apply();

        return identifier;
    }

    /**
     * @return whether the category took the name, which fails when it is empty or used by another
     */
    public boolean renameCategory(@NonNull UUID identifier, @Nullable String name) {
        String trimmed = name != null ? name.trim() : "";

        if (trimmed.isEmpty() || isNameTaken(trimmed, identifier)) {
            return false;
        }

        customCategoryNames.edit()
                .putString(identifier.toString(), trimmed)
                .apply();
        notifyChanged(identifier);

        return true;
    }

    /**
     * @return the key of the icon the user chose for the category, {@code null} for its own
     */
    public @Nullable String getCategoryIcon(@NonNull UUID identifier) {
        return categoryIcons.getString(identifier.toString(), null);
    }

    public void setCategoryIcon(@NonNull UUID identifier, @Nullable String icon) {
        if (icon == null) {
            categoryIcons.edit().remove(identifier.toString()).apply();
        } else {
            categoryIcons.edit().putString(identifier.toString(), icon).apply();
        }

        notifyChanged(identifier);
    }

    /**
     * Deletes a category the user created. Its applications go back to the category the
     * automatic sorting puts them in.
     */
    public void deleteCategory(@NonNull UUID identifier) {
        if (!isCustom(identifier)) {
            return;
        }

        String key = identifier.toString();
        SharedPreferences.Editor editor = remappedCategories.edit();

        for (Map.Entry<String, ?> entry : remappedCategories.getAll().entrySet()) {
            if (key.equals(entry.getValue())) {
                editor.remove(entry.getKey());
            }
        }

        editor.apply();
        customCategoryNames.edit().remove(key).apply();
        categoryIcons.edit().remove(key).apply();

        Category category = get(identifier);
        if (category == null) {
            return;
        }

        // All the removals are posted before the additions, so the index they captured holds
        List<LauncherApplication> applications = new ArrayList<>(category.getAll());

        for (LauncherApplication application : applications) {
            removeApplication(application);
        }

        for (LauncherApplication application : applications) {
            application.category = getCategoryIdentifier(application.info, application.handle);
            addApplication(application);
        }
    }

    private void notifyChanged(UUID identifier) {
        Category category = get(identifier);

        if (category != null) {
            for (CategoryListener listener : categoryListeners) {
                listener.onChanged(category);
            }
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