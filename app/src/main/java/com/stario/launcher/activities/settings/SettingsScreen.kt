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

package com.stario.launcher.activities.settings

import android.util.TypedValue
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stario.launcher.R
import com.stario.launcher.themes.DmSansMedium
import com.stario.launcher.themes.DmSansRegular
import com.stario.launcher.themes.viewTextStyle
import com.stario.launcher.ui.Measurements
import com.stario.launcher.ui.common.fadingEdges
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// Views center children with an integer division, Compose rounds half pixels up
internal val ViewCenterVertically = Alignment.Vertical { size, space -> (space - size) / 2 }
private val ViewCenterHorizontally = Alignment.Horizontal { size, space, _ -> (space - size) / 2 }

// The header title shrinks by a third (30sp to 20sp) while it collapses
private const val TITLE_SHRINK = 0.333f
private const val DISABLED_ALPHA = 0.6f

// The mark of the header ends up a little smaller than the collapsed title
private const val MARK_SHRINK = 0.4f
private const val PRESSED_SCALE = 0.97f

@Stable
class SettingsState {
    var themeName by mutableStateOf("")
    var hiddenApps by mutableStateOf("")
    var iconPackName by mutableStateOf("")
    var notificationDots by mutableStateOf("")
    var searchEngineName by mutableStateOf("")
    var version by mutableStateOf("")

    var categoryBar by mutableStateOf(false)
    var searchResults by mutableStateOf(false)
    var searchHiddenApps by mutableStateOf(false)
    var lowSpec by mutableStateOf(false)
    var batterySaver by mutableStateOf(false)
    var vibrations by mutableStateOf(false)

    var landscape by mutableStateOf(false)
    var statusBarHeight by mutableIntStateOf(0)
    var navigationBarHeight by mutableIntStateOf(0)
    var sideInset by mutableIntStateOf(0)
}

// One callback per row of the screen
@Suppress("LongParameterList")
class SettingsActions(
    val onPageManager: () -> Unit,
    val onCategories: () -> Unit,
    val onTheme: () -> Unit,
    val onHiddenApps: () -> Unit,
    val onIcons: () -> Unit,
    val onNotificationDots: () -> Unit,
    val onCategoryBarChange: (Boolean) -> Unit,
    val onSearchEngine: () -> Unit,
    val onSearchResults: () -> Unit,
    val onSearchResultsChange: (Boolean) -> Unit,
    val onSearchHiddenAppsChange: (Boolean) -> Unit,
    val onLowSpecChange: (Boolean) -> Unit,
    val onVibrationsChange: (Boolean) -> Unit,
    val onRestart: () -> Unit,
    val onDefaultLauncher: () -> Unit,
    val onAppInfo: () -> Unit,
    val onLicenses: () -> Unit,
    val onUrl: (String) -> Unit
)

@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions) {
    val density = LocalDensity.current
    val motion = rememberMotionEnabled() && !state.lowSpec

    Box(
        Modifier
            .fillMaxSize()
            .padding(
                top = with(density) { state.statusBarHeight.toDp() },
                bottom = with(density) { state.navigationBarHeight.toDp() }
            )
            .fadingEdges(bottom = 20.dp)
            .padding(horizontal = with(density) { state.sideInset.toDp() })
    ) {
        CompositionLocalProvider(LocalOverscrollFactory provides null, LocalHaloStyle provides true) {
            // Scroll position and header start over when the orientation changes
            key(state.landscape) {
                if (state.landscape) {
                    Box(Modifier.fillMaxSize().fadingEdges(top = 20.dp)) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            SettingsContent(state, actions, motion)
                        }
                    }
                } else {
                    CollapsingHeaderLayout(
                        title = stringResource(R.string.settings),
                        trailing = { collapse -> HeaderMark(collapse, motion) }
                    ) {
                        SettingsContent(state, actions, motion)
                    }
                }
            }
        }
    }
}

/**
 * Header that collapses from [Measurements.HEADER_SIZE_DP] to the action bar size
 * before the content scrolls, and snaps to either state when the scroll ends.
 */
@Composable
internal fun CollapsingHeaderLayout(
    title: String,
    trailing: @Composable BoxScope.(collapse: Float) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val expandedHeight = Measurements.dpToPx(Measurements.HEADER_SIZE_DP.toFloat())
    val collapsedHeight = remember(context, resources) {
        val value = TypedValue()
        context.theme.resolveAttribute(androidx.appcompat.R.attr.actionBarSize, value, true)

        TypedValue.complexToDimensionPixelSize(value.data, resources.displayMetrics)
    }
    val range = (expandedHeight - collapsedHeight).toFloat()

    var offset by remember { mutableFloatStateOf(0f) }
    val scrollState = rememberScrollState()

    val connection = remember(range) {
        object : NestedScrollConnection {
            private fun consume(delta: Float): Offset {
                val target = (offset + delta).coerceIn(-range, 0f)
                val consumed = target - offset
                offset = target

                return Offset(0f, consumed)
            }

            // The header collapses before the content scrolls...
            override fun onPreScroll(available: Offset, source: NestedScrollSource) =
                if (available.y < 0) consume(available.y) else Offset.Zero

            // ...and expands once the content reached its top
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ) = if (available.y > 0) consume(available.y) else Offset.Zero
        }
    }

    LaunchedEffect(scrollState.isScrollInProgress) {
        if (!scrollState.isScrollInProgress && offset < 0 && offset > -range) {
            animate(offset, if (offset < -range / 2) -range else 0f) { value, _ ->
                offset = value
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .nestedScroll(connection)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(
                        constraints.copy(minHeight = expandedHeight, maxHeight = expandedHeight)
                    )

                    layout(placeable.width, expandedHeight) {
                        placeable.place(0, offset.roundToInt())
                    }
                }
        ) {
            BasicText(
                text = title,
                style = viewTextStyle(30.sp, DmSansMedium, MaterialTheme.colorScheme.onSurface, true),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 30.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val scale = 1 - TITLE_SHRINK * (-offset / range)

                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(pivotFractionX = 0f, pivotFractionY = 0.5f)
                    }
                    .padding(vertical = 12.dp)
            )

            trailing(-offset / range)
        }

        Box(
            Modifier
                .layout { measurable, constraints ->
                    val height = constraints.maxHeight - collapsedHeight
                    val placeable = measurable.measure(
                        constraints.copy(minHeight = height, maxHeight = height)
                    )

                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(0, expandedHeight + offset.roundToInt())
                    }
                }
                .fadingEdges(top = 20.dp)
        ) {
            Column(Modifier.verticalScroll(scrollState), content = content)
        }
    }
}

// The mark sits at the end of the title, and shrinks with it as the header collapses
@Composable
private fun BoxScope.HeaderMark(collapse: Float, motion: Boolean) {
    HaloMark(
        MaterialTheme.colorScheme.primary,
        Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 30.dp, bottom = 16.dp)
            .size(48.dp, 42.dp)
            .graphicsLayer {
                val scale = 1 - MARK_SHRINK * collapse

                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(1f, 1f)
            },
        animate = motion
    )
}

@Composable
private fun SettingsContent(state: SettingsState, actions: SettingsActions, motion: Boolean) {
    val colors = MaterialTheme.colorScheme

    Column(
        Modifier
            .fillMaxWidth()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 500.dp)
            .padding(start = 20.dp, top = 15.dp, end = 20.dp, bottom = 20.dp)
    ) {
        if (state.landscape) {
            BasicText(
                text = stringResource(R.string.settings),
                style = viewTextStyle(30.sp, DmSansMedium, colors.onSurface, true),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp)
            )
        }

        SectionTitle(R.string.preferences, first = true)
        Section {
            ActionRow(R.drawable.ic_pages, stringResource(R.string.pages), actions.onPageManager)
            DetailRow(
                R.drawable.ic_theme, stringResource(R.string.theme),
                state.themeName, actions.onTheme
            )
        }

        SectionTitle(R.string.apps)
        Section {
            ActionRow(R.drawable.ic_category, stringResource(R.string.categories), actions.onCategories)
            DetailRow(
                R.drawable.ic_hidden, stringResource(R.string.hide_applications),
                state.hiddenApps, actions.onHiddenApps
            )
            DetailRow(
                R.drawable.ic_icons, stringResource(R.string.icons),
                state.iconPackName, actions.onIcons
            )
            DetailRow(
                R.drawable.ic_notification_dots, stringResource(R.string.notification_dots),
                state.notificationDots, actions.onNotificationDots
            )
            SwitchRow(
                R.drawable.ic_family_utilities, stringResource(R.string.category_bar),
                state.categoryBar, actions.onCategoryBarChange
            )
        }

        SectionTitle(R.string.search)
        Section {
            DetailRow(
                R.drawable.ic_search_engine, stringResource(R.string.search_engine),
                state.searchEngineName, actions.onSearchEngine,
                enabled = !state.searchResults
            )
            DetailRow(
                R.drawable.ic_search_results, stringResource(R.string.search_results),
                stringResource(R.string.kagi_integration), actions.onSearchResults
            ) {
                HaloSwitch(state.searchResults, actions.onSearchResultsChange)
            }
            SwitchRow(
                R.drawable.ic_search_hidden_apps, stringResource(R.string.search_hidden_apps),
                state.searchHiddenApps, actions.onSearchHiddenAppsChange
            )
        }

        SectionTitle(R.string.miscellaneous)
        Section {
            DetailRow(
                R.drawable.ic_memory, stringResource(R.string.low_spec),
                stringResource(R.string.low_spec_description),
                onClick = { actions.onLowSpecChange(!state.lowSpec) },
                enabled = !state.batterySaver
            ) {
                StaticSwitch(state.lowSpec)
            }
            SwitchRow(
                R.drawable.ic_vibrations, stringResource(R.string.vibrations),
                state.vibrations, actions.onVibrationsChange
            )
            ActionRow(R.drawable.ic_restart, stringResource(R.string.restart), actions.onRestart)
            ActionRow(
                R.drawable.ic_launch, stringResource(R.string.system_launcher),
                actions.onDefaultLauncher
            )
        }

        SectionTitle(R.string.about)
        Section {
            AboutCard(state.version, motion, actions.onUrl)
            ActionRow(R.drawable.ic_about, stringResource(R.string.about), actions.onAppInfo)
            ActionRow(R.drawable.ic_license, stringResource(R.string.licenses), actions.onLicenses)
        }
    }
}

@Composable
internal fun SectionTitle(text: Int, first: Boolean = false) {
    BasicText(
        text = stringResource(text),
        style = viewTextStyle(16.sp, DmSansRegular, MaterialTheme.colorScheme.secondary),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, bottom = 10.dp)
            .padding(top = if (first) 0.dp else 40.dp)
    )
}

@Composable
internal fun Section(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp)),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content
    )
}

@Composable
internal fun Modifier.rowBackground(enabled: Boolean = true, onClick: (() -> Unit)? = null): Modifier {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // The Halo rows give way a little under the finger
    val scale by animateFloatAsState(
        if (pressed && LocalHaloStyle.current) PRESSED_SCALE else 1f, spring(stiffness = 600f), label = "press"
    )
    val base = this
        .fillMaxWidth()
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .alpha(if (enabled) 1f else DISABLED_ALPHA)
        .clip(RoundedCornerShape(5.dp))
        .background(colors.surfaceContainerHighest)

    return if (onClick == null) base else base.clickable(
        interactionSource = interaction,
        indication = ripple(color = colors.surfaceVariant),
        enabled = enabled,
        onClick = onClick
    )
}

@Composable
internal fun RowIcon(@DrawableRes icon: Int) {
    if (LocalHaloStyle.current) {
        // In a badge, as in the home screen menu
        val colors = MaterialTheme.colorScheme

        Box(
            Modifier
                .size(38.dp)
                .background(colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painterResource(icon), null, Modifier.size(21.dp),
                colorFilter = ColorFilter.tint(colors.onPrimaryContainer)
            )
        }
        Spacer(Modifier.width(14.dp))
    } else {
        Image(painterResource(icon), null, Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
    }
}

@Composable
internal fun Label(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 20.sp,
    font: FontFamily = DmSansMedium,
    tight: Boolean = true,
    align: TextAlign = TextAlign.Start
) {
    BasicText(
        text = text,
        style = viewTextStyle(size, font, MaterialTheme.colorScheme.onSurface, tight)
            .copy(textAlign = align),
        modifier = modifier
    )
}

@Composable
internal fun ActionRow(@DrawableRes icon: Int, title: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .rowBackground(onClick = onClick)
            .padding(15.dp),
        verticalAlignment = ViewCenterVertically
    ) {
        RowIcon(icon)
        Label(title, Modifier.weight(1f))
    }
}

@Composable
internal fun DetailRow(
    @DrawableRes icon: Int,
    title: String,
    detail: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .rowBackground(enabled, onClick)
            .padding(horizontal = 15.dp, vertical = 7.dp),
        verticalAlignment = ViewCenterVertically
    ) {
        RowIcon(icon)

        Column(Modifier.weight(1f)) {
            Label(
                title,
                Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            )
            Label(
                detail,
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                size = 16.sp, font = DmSansRegular, tight = false
            )
        }

        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

@Composable
internal fun SwitchRow(
    @DrawableRes icon: Int,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .rowBackground(onClick = { onCheckedChange(!checked) })
            .padding(7.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = ViewCenterVertically
    ) {
        RowIcon(icon)
        Label(title, Modifier.weight(1f))
        StaticSwitch(checked)
    }
}

// A switch toggled by its row; keeps the 48dp height of a touchable one
@Composable
private fun StaticSwitch(checked: Boolean) {
    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        if (LocalHaloStyle.current) {
            HaloSwitch(checked)
        } else {
            Switch(checked, null)
        }
    }
}

// The drops of the field drift behind the mark, as its halves do
@Composable
private fun AboutCard(version: String, motion: Boolean, onUrl: (String) -> Unit) {
    Box(Modifier.rowBackground()) {
        HaloField(Modifier.matchParentSize(), animate = motion)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = ViewCenterHorizontally
        ) {
            HaloMark(MaterialTheme.colorScheme.onSurface, Modifier.size(68.dp, 60.dp), animate = false)
            Spacer(Modifier.height(14.dp))
            Label(
                stringResource(R.string.app_name), Modifier.fillMaxWidth(),
                size = 34.sp, font = DmSansMedium, align = TextAlign.Center
            )
            Label(
                version, Modifier.fillMaxWidth().padding(top = 2.dp),
                size = 16.sp, font = DmSansRegular, tight = false, align = TextAlign.Center
            )

            Row(Modifier.padding(top = 18.dp)) {
                LinkButton(R.drawable.ic_website, 13.dp) { onUrl("https://yutila.com/software/stario") }
                LinkButton(R.drawable.ic_github, 13.dp) { onUrl("https://github.com/ItsMariusBC/Halo") }
                LinkButton(R.drawable.ic_discord, 13.dp) { onUrl("https://discord.gg/ndZdYbzVGP") }
            }
        }
    }
}

@Composable
private fun LinkButton(@DrawableRes icon: Int, padding: Dp, onClick: () -> Unit) {
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }

    Image(
        painter = painterResource(icon),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .padding(6.dp)
            .size(50.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                scope.launch {
                    scale.snapTo(targetValue = 0.99f)
                    scale.animateTo(1f, tween(durationMillis = 200))
                }

                onClick()
            }
            .padding(padding)
    )
}
