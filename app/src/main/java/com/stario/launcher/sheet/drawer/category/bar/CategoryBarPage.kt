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

package com.stario.launcher.sheet.drawer.category.bar

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Looper
import android.os.MessageQueue
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.fragment.app.Fragment
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.stario.launcher.R
import com.stario.launcher.apps.CategoryManager
import com.stario.launcher.apps.Category
import com.stario.launcher.apps.families.AppFamily
import com.stario.launcher.apps.families.AppFamilyResolver
import com.stario.launcher.preferences.Entry
import com.stario.launcher.sheet.drawer.category.Categories
import com.stario.launcher.sheet.drawer.category.folder.Folder
import com.stario.launcher.sheet.drawer.dialog.ApplicationsDialog
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.Measurements
import java.util.UUID

private class CategoryTab(val identifier: UUID, val name: String, @DrawableRes val icon: Int)

/**
 * Application page showing the content of one category at a time, with a bar at the bottom
 * to switch between categories. An alternative to the grid of folders of [Categories].
 */
class CategoryBarPage : Fragment() {
    private val tabs = mutableStateListOf<CategoryTab>()
    private var selected by mutableStateOf<UUID?>(null)
    private var statusBarHeight by mutableIntStateOf(0)
    private var navigationBarHeight by mutableIntStateOf(0)

    private lateinit var preferences: SharedPreferences
    private var overlay: ComposeView? = null

    // One folder page per category, each in its own container. They are built ahead of time
    // and kept, so that switching category only animates views that are ready to draw.
    private val pages = LinkedHashMap<UUID, View>()
    private var shown: UUID? = null
    private var prewarming = false

    // Builds the pages that are not on screen one at a time, when the main thread is idle
    private val prewarm = MessageQueue.IdleHandler {
        if (view != null) {
            tabs.firstOrNull { it.identifier !in pages }?.let { createPage(it.identifier) }
        }

        prewarming = view != null && tabs.any { it.identifier !in pages }
        prewarming
    }

    private val categoryListener = object : CategoryManager.CategoryListener {
        override fun onCreated(category: Category) = scheduleRefresh()

        override fun onChanged(category: Category) = scheduleRefresh()

        override fun onRemoved(category: Category) = scheduleRefresh()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val activity = requireActivity() as ThemedActivity
        preferences = activity.applicationContext.getSharedPreferences(Entry.DRAWER)

        // Pages of a previous view sit in containers that no longer exist
        if (childFragmentManager.fragments.isNotEmpty()) {
            val transaction = childFragmentManager.beginTransaction()
            childFragmentManager.fragments.forEach(transaction::remove)
            transaction.commitNowAllowingStateLoss()
        }

        Measurements.addStatusBarListener { value -> statusBarHeight = value }
        Measurements.addNavListener { value -> navigationBarHeight = value }

        // The bar is drawn in a view of the dialog, above the fading edges of the pager
        overlay = container?.rootView?.findViewById(R.id.category_bar)
        overlay?.setContent {
            StarioTheme(activity) {
                CategoryBarOverlay(
                    tabs = tabs,
                    selected = selected,
                    statusBarHeight = statusBarHeight,
                    navigationBarHeight = navigationBarHeight,
                    onSelect = ::show,
                    onSearch = ::launchSearch
                )
            }
        }

        return FrameLayout(activity)
    }

    override fun onDestroyView() {
        Looper.myQueue().removeIdleHandler(prewarm)
        prewarming = false

        overlay?.setContent {}
        overlay = null
        pages.clear()
        shown = null

        super.onDestroyView()
    }

    override fun onStart() {
        super.onStart()

        val manager = CategoryManager.getInstance()
        manager.addOnCategoryUpdateListener(categoryListener)
        manager.addOnReadyListener(::scheduleRefresh)
    }

    override fun onStop() {
        CategoryManager.getInstance().removeOnCategoryUpdateListener(categoryListener)

        super.onStop()
    }

    // Category callbacks can come from any thread, and before the category list is updated
    private fun scheduleRefresh() {
        view?.post(::refresh)
    }

    private fun refresh() {
        if (!isAdded || view == null) {
            return
        }

        val manager = CategoryManager.getInstance()
        val current = manager.all.map { category ->
            CategoryTab(
                category.identifier,
                manager.getCategoryName(category.identifier).orEmpty(),
                iconOf(category.identifier)
            )
        }

        tabs.clear()
        tabs.addAll(current)

        pages.keys
            .filter { identifier -> current.none { it.identifier == identifier } }
            .forEach(::removePage)

        fun UUID?.ifPresent() = takeIf { identifier -> current.any { it.identifier == identifier } }

        val target = selected.ifPresent()
            ?: savedSelection().ifPresent()
            ?: current.firstOrNull()?.identifier
            ?: return

        show(target)

        if (!prewarming && current.any { it.identifier !in pages }) {
            prewarming = true
            Looper.myQueue().addIdleHandler(prewarm)
        }
    }

    private fun show(identifier: UUID) {
        if (identifier != selected) {
            selected = identifier
            preferences.edit()
                .putString(SELECTED, identifier.toString())
                .apply()
        }

        val page = pages[identifier] ?: createPage(identifier)
        val previous = shown

        if (previous == identifier) {
            return
        }

        shown = identifier

        if (previous == null) {
            page.alpha = 1f
            page.visibility = View.VISIBLE

            return
        }

        // The new page comes from the side of its tab, the others leave the opposite way.
        // Every page runs its own animation, so a tap in the middle of a switch just redirects.
        val towardsEnd = indexOf(identifier) > indexOf(previous)
        val shift = Measurements.dpToPx(SWITCH_SHIFT_DP) * if (towardsEnd) 1f else -1f

        pages.forEach { (other, view) ->
            if (other != identifier && view.visibility == View.VISIBLE) {
                leave(view, shift)
            }
        }

        enter(page, shift)
    }

    private fun enter(page: View, shift: Float) {
        page.animate().cancel()

        if (page.visibility != View.VISIBLE) {
            page.alpha = 0f
            page.translationX = shift
            page.visibility = View.VISIBLE
        }

        // Above the pages that are leaving, for drawing and for touches
        page.translationZ = 1f
        page.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(SWITCH_IN_MS)
            .setInterpolator(DecelerateInterpolator(2f))
            .withLayer()
    }

    private fun leave(page: View, shift: Float) {
        page.animate().cancel()

        page.translationZ = 0f
        page.animate()
            .alpha(0f)
            .translationX(-shift)
            .setDuration(SWITCH_OUT_MS)
            .setInterpolator(AccelerateInterpolator())
            .withLayer()
            .withEndAction {
                // Still laid out while hidden, so it is ready when it comes back
                page.visibility = View.INVISIBLE
                page.translationX = 0f
            }
    }

    private fun createPage(identifier: UUID): View {
        val root = requireView() as ViewGroup
        val container = FrameLayout(root.context).apply {
            id = View.generateViewId()
            alpha = 0f
            visibility = View.INVISIBLE
        }

        root.addView(
            container,
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        )

        val folder = Folder()
        childFragmentManager.beginTransaction()
            .add(container.id, folder)
            .commitAllowingStateLoss()

        folder.updateCategory(identifier)
        pages[identifier] = container

        return container
    }

    private fun removePage(identifier: UUID) {
        val container = pages.remove(identifier) ?: return

        childFragmentManager.findFragmentById(container.id)?.let { folder ->
            childFragmentManager.beginTransaction()
                .remove(folder)
                .commitAllowingStateLoss()
        }

        container.animate().cancel()
        (view as? ViewGroup)?.removeView(container)

        if (shown == identifier) {
            shown = null
        }
    }

    private fun indexOf(identifier: UUID?) = tabs.indexOfFirst { it.identifier == identifier }

    private fun savedSelection(): UUID? =
        try {
            preferences.getString(SELECTED, null)?.let(UUID::fromString)
        } catch (exception: IllegalArgumentException) {
            Log.w(TAG, "Ignoring the saved category.", exception)

            null
        }

    private fun launchSearch() {
        LocalBroadcastManager.getInstance(requireContext())
            .sendBroadcast(Intent(ApplicationsDialog.INTENT_LAUNCH_SEARCH))
    }

    @DrawableRes
    private fun iconOf(identifier: UUID): Int {
        val family = AppFamily.entries.firstOrNull {
            AppFamilyResolver.identifierOf(it) == identifier
        }

        return when {
            family != null -> family.icon
            CategoryManager.isManaged(identifier) -> R.drawable.ic_family_work
            else -> R.drawable.ic_family_other
        }
    }

    companion object {
        /** Boolean preference of [Entry.DRAWER] enabling this page. */
        const val ENABLED = "com.stario.CATEGORY_BAR"
        private const val SELECTED = "com.stario.CATEGORY_BAR_SELECTED"
        private const val TAG = "CategoryBarPage"

        // Same duration whatever the distance between the two categories
        private const val SWITCH_SHIFT_DP = 20f
        private const val SWITCH_OUT_MS = 100L
        private const val SWITCH_IN_MS = 160L
    }
}

private val AppFamily.icon: Int
    @DrawableRes get() = when (this) {
        AppFamily.COMMUNICATION -> R.drawable.ic_family_communication
        AppFamily.INTERNET -> R.drawable.ic_family_internet
        AppFamily.GAMES -> R.drawable.ic_family_games
        AppFamily.MEDIA -> R.drawable.ic_family_media
        AppFamily.FINANCE -> R.drawable.ic_family_finance
        AppFamily.SMART_HOME -> R.drawable.ic_family_smart_home
        AppFamily.UTILITIES -> R.drawable.ic_family_utilities
    }

// Same footprint as the search bar this bar takes the place of
private val BarShape = RoundedCornerShape(30.dp)
private val BarHeight = 60.dp
private val BarMaxWidth = 460.dp
private val BarMargin = 20.dp
private val MinTabWidth = 44.dp
private val IndicatorWidth = 18.dp
private const val UNSELECTED_ALPHA = 0.55f

@Composable
private fun CategoryBarOverlay(
    tabs: List<CategoryTab>,
    selected: UUID?,
    statusBarHeight: Int,
    navigationBarHeight: Int,
    onSelect: (UUID) -> Unit,
    onSearch: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val statusBar = with(LocalDensity.current) { statusBarHeight.toDp() }
    val navigationBar = with(LocalDensity.current) { navigationBarHeight.toDp() }

    Box(Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = stringResource(R.string.search),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = statusBar + 12.dp, end = BarMargin)
                .size(48.dp)
                .clip(CircleShape)
                .background(colors.secondaryContainer)
                .clickable(onClick = onSearch)
                .padding(9.dp)
        )

        BoxWithConstraints(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(start = BarMargin, end = BarMargin, bottom = navigationBar + BarMargin)
                .widthIn(max = BarMaxWidth)
                .fillMaxWidth()
                .height(BarHeight)
                .clip(BarShape)
                .background(colors.surfaceContainer)
                .border(1.dp, colors.surfaceContainerHigh, BarShape)
        ) {
            // Tabs share the bar evenly, and scroll once there are too many of them
            val tabWidth = max(MinTabWidth, maxWidth / tabs.size.coerceAtLeast(1))

            val selectedIndex = tabs.indexOfFirst { it.identifier == selected }
            // A fixed duration: the indicator is as quick between distant tabs as between
            // neighbours
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * selectedIndex.coerceAtLeast(0) +
                        (tabWidth - IndicatorWidth) / 2,
                animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                label = "indicator"
            )

            Box(
                Modifier
                    .fillMaxHeight()
                    .horizontalScroll(rememberScrollState())
            ) {
                Row(Modifier.fillMaxHeight()) {
                    tabs.forEach { tab ->
                        CategoryTabButton(tab, tab.identifier == selected, tabWidth) {
                            onSelect(tab.identifier)
                        }
                    }
                }

                if (selectedIndex >= 0) {
                    // A single indicator that slides from tab to tab
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = indicatorOffset)
                            .padding(bottom = 9.dp)
                            .size(width = IndicatorWidth, height = 3.dp)
                            .clip(CircleShape)
                            .background(colors.primary)
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryTabButton(
    tab: CategoryTab,
    selected: Boolean,
    width: Dp,
    onClick: () -> Unit
) {
    val iconAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else UNSELECTED_ALPHA,
        animationSpec = tween(durationMillis = 120),
        label = "icon"
    )

    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(tab.icon),
            contentDescription = tab.name,
            modifier = Modifier
                .size(24.dp)
                .alpha(iconAlpha)
        )
    }
}
