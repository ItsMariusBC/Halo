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

package com.clyse.halo.activities.settings

import android.app.Activity
import android.app.ActivityOptions
import android.app.Dialog
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.ActivityOptionsCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.clyse.halo.BuildConfig
import com.clyse.halo.R
import com.clyse.halo.activities.launcher.sheets.LauncherSheets
import com.clyse.halo.activities.pages.PageManager
import com.clyse.halo.activities.settings.dialogs.hide.HideApplicationsDialog
import com.clyse.halo.activities.settings.dialogs.icons.IconsDialog
import com.clyse.halo.activities.settings.dialogs.license.LicensesDialog
import com.clyse.halo.activities.settings.dialogs.notifications.NotificationDotsDialog
import com.clyse.halo.activities.settings.dialogs.search.engine.SearchEngineDialog
import com.clyse.halo.activities.settings.dialogs.search.results.SearchResultsDialog
import com.clyse.halo.activities.settings.dialogs.theme.ThemeDialog
import com.clyse.halo.apps.IconPackManager
import com.clyse.halo.apps.LauncherApplication
import com.clyse.halo.apps.ProfileManager
import com.clyse.halo.apps.categories.CategoriesDialog
import com.clyse.halo.preferences.Entry
import com.clyse.halo.preferences.NotificationDots
import com.clyse.halo.preferences.Vibrations
import com.clyse.halo.sheet.drawer.category.bar.CategoryBarPage
import com.clyse.halo.sheet.drawer.dialog.ApplicationsDialog
import com.clyse.halo.sheet.drawer.search.SearchEngine
import com.clyse.halo.sheet.drawer.search.SearchFragment
import com.clyse.halo.sheet.drawer.search.recyclers.adapters.WebAdapter
import com.clyse.halo.themes.HaloTheme
import com.clyse.halo.themes.ThemedActivity
import com.clyse.halo.ui.Measurements
import com.clyse.halo.ui.dialogs.DialogBackgroundDimmingController
import java.util.Locale
import kotlin.math.max
import kotlin.system.exitProcess

private const val RGB_MASK = 0xFFFFFF

class Settings : ThemedActivity() {
    private val state = SettingsState()

    // Data
    private lateinit var settingsPrefs: SharedPreferences
    private lateinit var drawerPrefs: SharedPreferences
    private lateinit var searchPrefs: SharedPreferences
    private lateinit var iconsPrefs: SharedPreferences
    private lateinit var themePrefs: SharedPreferences
    private lateinit var notificationDotsPrefs: SharedPreferences
    private lateinit var powerManager: PowerManager

    // Misc
    private lateinit var homeRoleLauncher: ActivityResultLauncher<Intent>
    private var batterySaverReceiver: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val view = ComposeView(this)
        view.isForceDarkAllowed = false
        view.isTransitionGroup = true

        setContentView(view)
        postponeEnterTransition()

        init()

        setupWindowInsets(view)
        setupLifecycleObservers()

        updateThemeName()
        updateHiddenAppsCount()
        updateIconPackName()
        updateNotificationDotsStatus()
        updateEngineName()
        updateLowSpecState()

        state.categoryBar = drawerPrefs.getBoolean(CategoryBarPage.ENABLED, false)
        state.searchResults = searchPrefs.getBoolean(WebAdapter.SEARCH_RESULTS, false)
        state.searchHiddenApps = searchPrefs.getBoolean(SearchFragment.SEARCH_HIDDEN_APPS, false)
        state.vibrations = settingsPrefs.getBoolean(Vibrations.PREFERENCE_ENTRY, true)
        state.version = BuildConfig.DISPLAY_VERSION
        state.landscape = Measurements.isLandscape()

        val actions = createActions()
        view.setContent {
            HaloTheme(this) {
                SettingsScreen(state, actions)
            }
        }

        root.post(::startPostponedEnterTransition)
    }

    override fun onDestroy() {
        super.onDestroy()

        batterySaverReceiver?.let(::unregisterReceiver)
    }

    override fun onConfigurationChanged(configuration: Configuration) {
        super.onConfigurationChanged(configuration)

        state.landscape = Measurements.isLandscape()
    }

    private fun init() {
        val halo = applicationContext

        settingsPrefs = halo.settings
        drawerPrefs = halo.getSharedPreferences(Entry.DRAWER)
        iconsPrefs = halo.getSharedPreferences(Entry.ICONS)
        notificationDotsPrefs = halo.getSharedPreferences(Entry.NOTIFICATION_DOTS)
        searchPrefs = halo.getSharedPreferences(Entry.SEARCH)
        themePrefs = halo.getSharedPreferences(Entry.THEME)

        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager

        homeRoleLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                finishAfterTransition()
            }
        }
    }

    private fun setupWindowInsets(view: ComposeView) {
        Measurements.addStatusBarListener { value -> state.statusBarHeight = value }
        Measurements.addNavListener { value -> state.navigationBarHeight = value }

        // Keep the content centered between the notch and the navigation bar
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val navigation = insets.getInsets(WindowInsetsCompat.Type.navigationBars())

            state.sideInset = max(
                cutout.left + navigation.left,
                cutout.right + navigation.right
            )

            insets
        }
    }

    private fun setupLifecycleObservers() {
        state.batterySaver = powerManager.isPowerSaveMode

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                state.batterySaver = powerManager.isPowerSaveMode
                updateLowSpecState()
            }
        }

        registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
        batterySaverReceiver = receiver
    }

    private fun createActions(): SettingsActions {
        val searchResults = showOnce(
            { SearchResultsDialog(this).apply { setStatusListener(::setSearchResults) } }
        )

        return SettingsActions(
            onPageManager = ::openPageManager,
            onCategories = showOnce({ CategoriesDialog(this) }),
            onTheme = showTheme(),
            onHiddenApps = showHiddenApps(),
            onIcons = showOnce({ IconsDialog(this) }, ::updateIconPackName),
            onNotificationDots = showOnce(
                { NotificationDotsDialog(this) }, ::updateNotificationDotsStatus
            ),
            onCategoryBarChange = ::setCategoryBar,
            onSearchEngine = showOnce({ SearchEngineDialog(this) }, ::updateEngineName),
            onSearchResults = searchResults,
            onSearchResultsChange = { checked ->
                val key = searchPrefs.getString(WebAdapter.KAGI_API_KEY, null)

                if (checked && key.isNullOrEmpty()) {
                    searchResults()
                } else {
                    setSearchResults(checked)
                }
            },
            onSearchHiddenAppsChange = { checked ->
                searchPrefs.edit()
                    .putBoolean(SearchFragment.SEARCH_HIDDEN_APPS, checked)
                    .apply()
                state.searchHiddenApps = checked
            },
            onLowSpecChange = { checked ->
                if (!state.batterySaver) {
                    settingsPrefs.edit()
                        .putBoolean(DialogBackgroundDimmingController.LOW_SPEC_KEY, checked)
                        .apply()
                    state.lowSpec = checked
                }
            },
            onVibrationsChange = { checked ->
                settingsPrefs.edit()
                    .putBoolean(Vibrations.PREFERENCE_ENTRY, checked)
                    .apply()
                state.vibrations = checked
            },
            onRestart = ::restart,
            onDefaultLauncher = ::requestDefaultLauncherRole,
            onAppInfo = {
                val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                intent.data = Uri.parse("package:$packageName")
                startActivity(intent)
            },
            onLicenses = showOnce({ LicensesDialog(this) }),
            onUrl = { url -> startActivity(Intent(Intent.ACTION_DEFAULT, Uri.parse(url))) }
        )
    }

    // Helpers

    /** Creates the dialog on first use and ignores clicks while it is showing. */
    private fun <D : Dialog> showOnce(create: () -> D, onDismiss: () -> Unit = {}): () -> Unit {
        var dialog: D? = null
        var showing = false

        return {
            val target = dialog ?: create().also { dialog = it }
            target.setOnDismissListener {
                onDismiss()
                showing = false
            }

            if (!showing) {
                target.show()
                showing = true
            }
        }
    }

    private fun showTheme(): () -> Unit {
        var dialog: ThemeDialog? = null
        var showing = false

        return {
            val target = dialog ?: ThemeDialog(this).also {
                it.setOnDismissListener(ThemeDialog.OnDismissListener { stateChanged ->
                    showing = false

                    if (stateChanged) {
                        restart()
                    }
                })

                dialog = it
            }

            if (!showing) {
                target.show()
                showing = true
            }
        }
    }

    private fun showHiddenApps(): () -> Unit {
        var dialog: HideApplicationsDialog? = null
        var showing = false

        return {
            val target = dialog ?: HideApplicationsDialog().also {
                it.setOnHideListener {
                    updateHiddenAppsCount()
                    showing = false
                }

                dialog = it
            }

            if (!showing) {
                if (!target.isAdded) {
                    target.show(supportFragmentManager, "HideApplications")
                } else {
                    target.show()
                }

                showing = true
            }
        }
    }

    private fun openPageManager() {
        startActivity(
            Intent(this, PageManager::class.java),
            ActivityOptions.makeSceneTransitionAnimation(this).toBundle()
        )
    }

    private fun setCategoryBar(enabled: Boolean) {
        drawerPrefs.edit()
            .putBoolean(CategoryBarPage.ENABLED, enabled)
            .apply()
        state.categoryBar = enabled

        // The application page is rebuilt to switch between folders and the category bar
        LocalBroadcastManager.getInstance(this).sendBroadcast(
            Intent(LauncherSheets.ACTION_MOVE_SHEET)
                .putExtra(LauncherSheets.INTENT_SHEET_CLASS_EXTRA, ApplicationsDialog::class.java)
        )
    }

    private fun setSearchResults(enabled: Boolean) {
        searchPrefs.edit()
            .putBoolean(WebAdapter.SEARCH_RESULTS, enabled)
            .apply()

        state.searchResults = enabled
        updateEngineName()
    }

    private fun requestDefaultLauncherRole() {
        val roleManager = getSystemService(RoleManager::class.java)

        if (roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
            if (!roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
                homeRoleLauncher.launch(intent, ActivityOptionsCompat.makeBasic())
            } else {
                val intent = Intent(android.provider.Settings.ACTION_HOME_SETTINGS)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                startActivity(intent)
            }
        }
    }

    private fun updateThemeName() {
        var name = getString(themeType.displayName)

        if (themePrefs.getBoolean(FORCE_DARK, false)) {
            name += " " + getString(R.string.dark)
        }

        state.themeName = name
    }

    private fun updateLowSpecState() {
        state.lowSpec = state.batterySaver ||
                settingsPrefs.getBoolean(DialogBackgroundDimmingController.LOW_SPEC_KEY, false)
    }

    private fun updateEngineName() {
        state.searchEngineName = SearchEngine.getEngine(applicationContext).toString()
    }

    private fun updateIconPackName() {
        val packPackageName = iconsPrefs.getString(IconPackManager.ICON_PACK_ENTRY, null)

        if (packPackageName != null) {
            val iconPackApp = ProfileManager.getInstance().getApplication(packPackageName)

            if (iconPackApp !== LauncherApplication.FALLBACK_APP) {
                state.iconPackName = iconPackApp.label

                return
            }
        }

        state.iconPackName = getString(R.string.default_text)
    }

    private fun updateHiddenAppsCount() {
        var count = 0

        for (manager in ProfileManager.getInstance().profiles) {
            count += manager.actualSize - manager.size
        }

        state.hiddenApps = getString(R.string.hidden_apps) + ": " + count
    }

    private fun updateNotificationDotsStatus() {
        val enabled = notificationDotsPrefs.getBoolean(
            NotificationDots.NOTIFICATION_DOTS_ENABLED, true
        )

        state.notificationDots = if (enabled) {
            val color = notificationDotsPrefs.getInt(
                NotificationDots.NOTIFICATION_DOTS_COLOR, NotificationDots.DEFAULT_COLOR
            )

            String.format(Locale.ROOT, "#%06X", RGB_MASK and color)
        } else {
            getString(R.string.display_notification_counter)
        }
    }

    // Utils
    private fun restart() {
        val intent = packageManager.getLaunchIntentForPackage(BuildConfig.APPLICATION_ID)

        if (intent != null) {
            val mainIntent = Intent.makeRestartActivityTask(intent.component)
            mainIntent.setPackage(BuildConfig.APPLICATION_ID)

            startActivity(mainIntent)
            exitProcess(0)
        }
    }

    override fun isOpaque() = true

    override fun isAffectedByBackGesture() = true
}
