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
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentPagerAdapter
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager
import com.stario.launcher.R
import com.stario.launcher.apps.Category
import com.stario.launcher.apps.CategoryManager
import com.stario.launcher.apps.families.AppFamily
import com.stario.launcher.apps.families.AppFamilyResolver
import com.stario.launcher.apps.popup.RenameCategoryDialog
import com.stario.launcher.preferences.Entry
import com.stario.launcher.sheet.drawer.category.Categories
import com.stario.launcher.sheet.drawer.dialog.ApplicationsDialog
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.Measurements
import com.stario.launcher.ui.common.FadingEdgeLayout
import com.stario.launcher.ui.common.text.WaveUnderlineTextView
import java.util.UUID

private class CategoryTab(val identifier: UUID, val name: String, @DrawableRes val icon: Int)

/**
 * Application page showing one category at a time: a fixed header with its name, its
 * applications, and a bar docked at the bottom to switch category. Categories can also be
 * swiped through. An alternative to the grid of folders of [Categories].
 */
class CategoryBarPage : Fragment() {
    private val tabs = mutableStateListOf<CategoryTab>()
    private var selected by mutableStateOf<UUID?>(null)
    private var statusBarHeight by mutableIntStateOf(0)
    private var navigationBarHeight by mutableIntStateOf(0)

    // Position of the pager, between two pages while it is swiped
    private var pagerPosition by mutableFloatStateOf(0f)
    private var pagerMoving by mutableStateOf(false)

    private lateinit var preferences: SharedPreferences
    private var overlay: ComposeView? = null
    private var pager: ViewPager? = null
    private var list: View? = null

    // The categories the pager currently holds a page for
    private var identifiers = emptyList<UUID>()

    // Pages are kept once built, so that no category has to be built when it is selected.
    // They are built a few at a time, when the main thread is idle.
    private val prewarm = MessageQueue.IdleHandler {
        val pager = pager

        if (pager != null && pager.offscreenPageLimit < identifiers.size) {
            pager.offscreenPageLimit += 1
        }

        pager != null && pager.offscreenPageLimit < identifiers.size
    }

    private val categoryListener = object : CategoryManager.CategoryListener {
        override fun onCreated(category: Category) = scheduleRefresh()

        override fun onChanged(category: Category) = scheduleRefresh()

        override fun onRemoved(category: Category) = scheduleRefresh()
    }

    private val pageListener = object : ViewPager.SimpleOnPageChangeListener() {
        override fun onPageScrolled(position: Int, offset: Float, offsetPixels: Int) {
            pagerPosition = position + offset
        }

        override fun onPageSelected(position: Int) {
            identifiers.getOrNull(position)?.let(::remember)
        }

        override fun onPageScrollStateChanged(state: Int) {
            pagerMoving = state != ViewPager.SCROLL_STATE_IDLE
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val activity = requireActivity() as ThemedActivity
        preferences = activity.applicationContext.getSharedPreferences(Entry.DRAWER)

        // Pages of a previous view belong to a pager that no longer exists
        if (childFragmentManager.fragments.isNotEmpty()) {
            val transaction = childFragmentManager.beginTransaction()
            childFragmentManager.fragments.forEach(transaction::remove)
            transaction.commitNowAllowingStateLoss()
        }

        identifiers = emptyList()

        val pager = ViewPager(activity).apply {
            id = View.generateViewId()
            overScrollMode = View.OVER_SCROLL_NEVER
            adapter = PagesAdapter()
            addOnPageChangeListener(pageListener)
        }

        // The list sits between the header and the bar, and fades towards both
        val fade = Measurements.dpToPx(LIST_FADE_DP)
        val list = FadingEdgeLayout(activity).apply {
            setFadeEdges(true, false, true, false)
            setFadeSizes(fade, 0, fade, 0)
            addView(
                pager,
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        this.pager = pager
        this.list = list

        val root = FrameLayout(activity)
        root.addView(
            list,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        Measurements.addStatusBarListener { value ->
            statusBarHeight = value
            updateListBounds()
        }
        Measurements.addNavListener { value ->
            navigationBarHeight = value
            updateListBounds()
        }

        // The header and the bar are drawn in a view of the dialog, over the pager
        overlay = container?.rootView?.findViewById(R.id.category_bar)
        overlay?.setContent {
            StarioTheme(activity) {
                CategoryBarOverlay(
                    tabs = tabs,
                    selected = selected,
                    pagerPosition = pagerPosition,
                    pagerMoving = pagerMoving,
                    statusBarHeight = statusBarHeight,
                    navigationBarHeight = navigationBarHeight,
                    onSelect = { select(it, animate = true) },
                    onSearch = ::launchSearch,
                    onRename = ::rename
                )
            }
        }

        return root
    }

    override fun onDestroyView() {
        Looper.myQueue().removeIdleHandler(prewarm)

        overlay?.setContent {}
        overlay = null
        pager = null
        list = null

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

    private fun updateListBounds() {
        val list = list ?: return
        val params = list.layoutParams as ViewGroup.MarginLayoutParams

        params.topMargin = statusBarHeight + Measurements.dpToPx(HEADER_HEIGHT_DP)
        params.bottomMargin = navigationBarHeight + Measurements.dpToPx(BAR_ZONE_DP)
        list.layoutParams = params
    }

    // Category callbacks can come from any thread, and before the category list is updated
    private fun scheduleRefresh() {
        view?.post(::refresh)
    }

    private fun refresh() {
        val pager = pager

        if (!isAdded || pager == null) {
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

        val currentIdentifiers = current.map { it.identifier }
        if (currentIdentifiers != identifiers) {
            identifiers = currentIdentifiers
            pager.adapter?.notifyDataSetChanged()
        }

        val target = selected?.takeIf { it in identifiers }
            ?: savedSelection()?.takeIf { it in identifiers }
            ?: identifiers.firstOrNull()

        if (target != null) {
            select(target, animate = false)

            Looper.myQueue().removeIdleHandler(prewarm)
            Looper.myQueue().addIdleHandler(prewarm)
        }
    }

    private fun select(identifier: UUID, animate: Boolean) {
        val pager = pager ?: return
        val index = identifiers.indexOf(identifier)

        if (index < 0) {
            return
        }

        val previous = pager.currentItem
        remember(identifier)

        if (previous != index) {
            // Jumps straight to the page, however far it is, then lets it settle in
            pager.setCurrentItem(index, false)

            if (animate) {
                val shift = Measurements.dpToPx(SWITCH_SHIFT_DP) * if (index > previous) 1f else -1f

                pager.animate().cancel()
                pager.alpha = 0f
                pager.translationX = shift
                pager.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(SWITCH_MS)
                    .setInterpolator(DecelerateInterpolator(2f))
                    .withLayer()
            }
        }
    }

    private fun remember(identifier: UUID) {
        if (identifier != selected) {
            selected = identifier
            preferences.edit()
                .putString(SELECTED, identifier.toString())
                .apply()
        }
    }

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

    private fun rename() {
        val identifier = selected ?: return

        RenameCategoryDialog(requireActivity() as ThemedActivity, identifier).show()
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

    private inner class PagesAdapter : FragmentPagerAdapter(
        childFragmentManager, BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT
    ) {
        override fun getCount() = identifiers.size

        override fun getItem(position: Int): Fragment =
            CategoryGridPage().also { it.show(identifiers[position]) }

        // A category keeps its page when the others change around it
        override fun getItemId(position: Int): Long =
            identifiers[position].let { it.mostSignificantBits xor it.leastSignificantBits }

        override fun getItemPosition(item: Any): Int =
            identifiers.indexOf((item as? CategoryGridPage)?.category)
                .takeIf { it >= 0 } ?: PagerAdapter.POSITION_NONE
    }

    companion object {
        /** Boolean preference of [Entry.DRAWER] enabling this page. */
        const val ENABLED = "com.stario.CATEGORY_BAR"
        private const val SELECTED = "com.stario.CATEGORY_BAR_SELECTED"
        private const val TAG = "CategoryBarPage"

        // Same duration whatever the distance between the two categories
        private const val SWITCH_SHIFT_DP = 20f
        private const val SWITCH_MS = 160L

        private const val LIST_FADE_DP = 14f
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

// The header and the bar each keep a zone of the page to themselves
private const val HEADER_HEIGHT_DP = 64f
private const val BAR_HEIGHT_DP = 60f
private const val BAR_MARGIN_DP = 16f
private const val BAR_GAP_DP = 10f
private const val BAR_ZONE_DP = BAR_HEIGHT_DP + BAR_MARGIN_DP + BAR_GAP_DP

// Corners tight enough, and tabs far enough from them, for the lower edge of the bar to be
// straight under the first and last tabs: the indicator then looks the same under every tab
private val BarShape = RoundedCornerShape(22.dp)
private val BarInnerPadding = 12.dp
private val BarMaxWidth = 468.dp
private val MinTabWidth = 44.dp
private val IndicatorWidth = 22.dp
private const val UNSELECTED_ALPHA = 0.55f

@Composable
private fun CategoryBarOverlay(
    tabs: List<CategoryTab>,
    selected: UUID?,
    pagerPosition: Float,
    pagerMoving: Boolean,
    statusBarHeight: Int,
    navigationBarHeight: Int,
    onSelect: (UUID) -> Unit,
    onSearch: () -> Unit,
    onRename: () -> Unit
) {
    val statusBar = with(LocalDensity.current) { statusBarHeight.toDp() }
    val navigationBar = with(LocalDensity.current) { navigationBarHeight.toDp() }

    Box(Modifier.fillMaxSize()) {
        CategoryHeader(
            title = tabs.firstOrNull { it.identifier == selected }?.name.orEmpty(),
            onSearch = onSearch,
            onRename = onRename,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = statusBar)
        )

        CategoryBar(
            tabs = tabs,
            selected = selected,
            pagerPosition = pagerPosition,
            pagerMoving = pagerMoving,
            onSelect = onSelect,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = BAR_MARGIN_DP.dp,
                    end = BAR_MARGIN_DP.dp,
                    bottom = navigationBar + BAR_MARGIN_DP.dp
                )
        )
    }
}

@Composable
private fun CategoryHeader(
    title: String,
    onSearch: () -> Unit,
    onRename: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(HEADER_HEIGHT_DP.dp)
            .padding(start = 24.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The title of the launcher's pages, with its animated wave
        AndroidView(
            factory = { context ->
                LayoutInflater.from(context).inflate(
                    R.layout.drawer_category_title, FrameLayout(context), false
                ) as WaveUnderlineTextView
            },
            update = { view ->
                view.text = title
                view.setOnClickListener { onRename() }
            },
            modifier = Modifier.weight(1f)
        )

        Image(
            painter = painterResource(R.drawable.ic_search),
            contentDescription = stringResource(R.string.search),
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .clickable(onClick = onSearch)
                .padding(9.dp)
        )
    }
}

@Composable
private fun CategoryBar(
    tabs: List<CategoryTab>,
    selected: UUID?,
    pagerPosition: Float,
    pagerMoving: Boolean,
    onSelect: (UUID) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme

    BoxWithConstraints(
        modifier
            .widthIn(max = BarMaxWidth)
            .fillMaxWidth()
            .height(BAR_HEIGHT_DP.dp)
            .clip(BarShape)
            .background(colors.surfaceContainer)
            .border(1.dp, colors.surfaceContainerHigh, BarShape)
            .padding(horizontal = BarInnerPadding)
    ) {
        // Tabs share the bar evenly, and scroll once there are too many of them
        val tabWidth = max(MinTabWidth, maxWidth / tabs.size.coerceAtLeast(1))

        // Follows the finger while the pages are swiped. After a tap it moves in a fixed
        // time, as quick between distant tabs as between neighbours.
        val position = animateFloatAsState(
            targetValue = pagerPosition,
            animationSpec = if (pagerMoving) {
                snap()
            } else {
                tween(durationMillis = 160, easing = FastOutSlowInEasing)
            },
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

            if (tabs.isNotEmpty()) {
                // Rests on the lower edge of the bar. Its position is read while it is
                // placed, so that following a swipe moves it without recomposing the bar.
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .offset {
                            val x = tabWidth * position.value + (tabWidth - IndicatorWidth) / 2

                            IntOffset(x.roundToPx(), 0)
                        }
                        .padding(bottom = 7.dp)
                        .size(width = IndicatorWidth, height = 3.dp)
                        .clip(CircleShape)
                        .background(colors.primary)
                )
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
