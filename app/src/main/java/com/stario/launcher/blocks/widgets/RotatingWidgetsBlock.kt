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

package com.stario.launcher.blocks.widgets

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import androidx.core.content.edit
import androidx.core.content.res.ResourcesCompat
import com.stario.launcher.R
import com.stario.launcher.blocks.Block
import com.stario.launcher.blocks.HomeBlock
import com.stario.launcher.preferences.Entry
import com.stario.launcher.sheet.widgets.configurator.WidgetConfigurator
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.Measurements
import com.stario.launcher.ui.common.grid.DynamicGridLayout
import com.stario.launcher.ui.popup.PopupMenu
import com.stario.launcher.ui.widgets.RoundedWidgetHost

/**
 * A place on the home screen that several Android widgets share. A tap on the empty block
 * adds the first one; the menu adds more; a swipe to the side shows the next one.
 */
class RotatingWidgetsBlock(activity: ThemedActivity) : HomeBlock(activity, Block.ROTATING_WIDGETS) {
    private val preferences = activity.applicationContext.getSharedPreferences(Entry.BLOCKS)
    private val manager = AppWidgetManager.getInstance(activity)

    // Its own host: the widgets page deletes the widgets of its host that it does not know
    private val host = object : AppWidgetHost(activity.applicationContext, HOST_ID) {
        override fun onCreateView(
            context: Context,
            appWidgetId: Int,
            appWidget: AppWidgetProviderInfo?
        ): AppWidgetHostView = RoundedWidgetHost(context)
    }

    private val widgets = ArrayList<Int>()
    private val views = HashMap<Int, AppWidgetHostView>()
    private var current = 0
    private var picker: WidgetConfigurator? = null
    private lateinit var view: RotatingWidgetsView

    override val handlesTouches = true

    override val cornerRadius = Measurements.dpToPx(RoundedWidgetHost.RADIUS_DP.toFloat()).toFloat()

    override fun layoutData(id: String) =
        DynamicGridLayout.ItemLayoutData(id, 0, 0, 2, 2).apply {
            minColSpan = 2
        }

    override fun createView(): View {
        view = RotatingWidgetsView(
            activity,
            onSwipe = { step -> show(current + step, step) },
            onLongPress = { showMenu() },
            onEmptyClick = ::pickWidget
        )

        // Widgets whose app was removed are gone from the system
        preferences.getString(WIDGETS, "").orEmpty()
            .split(SEPARATOR)
            .mapNotNull(String::toIntOrNull)
            .filterTo(widgets) { manager.getAppWidgetInfo(it) != null }
        current = preferences.getInt(CURRENT, 0)

        show(current, 0)
        view.cardOpacity = backgroundOpacity

        return view
    }

    override fun onAttached() {
        host.startListening()
    }

    override fun onDetached() {
        host.stopListening()
    }

    override fun addMenuItems(menu: PopupMenu) {
        val resources = activity.resources

        menu.add(
            PopupMenu.Item(
                resources.getString(R.string.create_a_widget),
                ResourcesCompat.getDrawable(resources, R.drawable.ic_add, activity.theme)
            ) { pickWidget() }
        )

        if (widgets.isNotEmpty()) {
            menu.add(
                PopupMenu.Item(
                    resources.getString(R.string.remove_widget),
                    ResourcesCompat.getDrawable(resources, R.drawable.ic_delete, activity.theme)
                ) { removeCurrent() }
            )
        }
    }

    private fun pickWidget() {
        picker = WidgetConfigurator(activity) { info, _ ->
            picker?.dismiss()
            bind(info)
        }.also { it.show() }
    }

    private fun bind(info: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()

        if (manager.bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) {
            configure(id, info)

            return
        }

        // The user has to allow the launcher to show widgets
        val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)

        awaitResult(id) { configure(id, info) }
        @Suppress("DEPRECATION")
        activity.startActivityForResult(intent, REQUEST_CODE)
    }

    private fun configure(id: Int, info: AppWidgetProviderInfo) {
        if (info.configure == null) {
            add(id)

            return
        }

        awaitResult(id) { add(id) }

        try {
            host.startAppWidgetConfigureActivityForResult(activity, id, 0, REQUEST_CODE, null)
        } catch (exception: ActivityNotFoundException) {
            Log.w(TAG, "No configuration screen for widget $id", exception)

            activity.removeOnActivityResultListener(REQUEST_CODE)
            add(id)
        }
    }

    // The widget is given up when the screen that was opened for it is cancelled
    private fun awaitResult(id: Int, onAccepted: () -> Unit) {
        activity.removeOnActivityResultListener(REQUEST_CODE)
        activity.addOnActivityResultListener(REQUEST_CODE) { resultCode, _ ->
            activity.removeOnActivityResultListener(REQUEST_CODE)

            if (resultCode == Activity.RESULT_OK) {
                onAccepted()
            } else {
                host.deleteAppWidgetId(id)
            }
        }
    }

    private fun add(id: Int) {
        widgets.add(id)
        show(widgets.lastIndex, 1)
    }

    private fun removeCurrent() {
        val id = widgets.removeAt(current)

        views.remove(id)
        host.deleteAppWidgetId(id)
        show(current, 0)
    }

    /**
     * @param target place of the widget to show; past either end, it goes round.
     * @param step +1 when coming from the right, -1 from the left, 0 without a move.
     */
    private fun show(target: Int, step: Int) {
        current = if (widgets.isEmpty()) 0 else Math.floorMod(target, widgets.size)

        preferences.edit {
            putString(WIDGETS, widgets.joinToString(SEPARATOR))
            putInt(CURRENT, current)
        }

        val widget = widgets.getOrNull(current)?.let { id ->
            views.getOrPut(id) {
                host.createView(activity.applicationContext, id, manager.getAppWidgetInfo(id))
            }
        }

        view.show(widget, if (widgets.size > 1) step else 0, widgets.size, current)
    }

    private companion object {
        const val TAG = "RotatingWidgetsBlock"
        const val HOST_ID = 219673
        const val REQUEST_CODE = 7341
        const val WIDGETS = "com.stario.ROTATING_WIDGETS"
        const val CURRENT = "com.stario.ROTATING_WIDGETS_CURRENT"
        const val SEPARATOR = ","
    }
}
