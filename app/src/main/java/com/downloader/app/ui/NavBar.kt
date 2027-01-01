package com.downloader.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.downloader.app.R
import com.downloader.app.core.ThemeMode
import com.downloader.app.download.LinkState
import com.downloader.app.download.PendingLink
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.LocalAppColors
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class Tab(val label: String, @DrawableRes val icon: Int) {
    HOME("Unduh", R.drawable.ic_download),
    COLLECTION("Koleksi", R.drawable.ic_collection),
    STATUS("Status", R.drawable.ic_status),
    DOWNLOADS("Riwayat", R.drawable.ic_history),
    SETTINGS("Pengaturan", R.drawable.ic_settings),
}

/** A number on a tab. [description] tells what is counted. */
internal data class TabBadge(val count: Int, val description: String)

/** For the links on Unduh that need the user. Null without any. */
internal fun linkBadge(pending: List<PendingLink>): TabBadge? {
    val waiting = pending.count { it.state is LinkState.Choosing }
    val failed = pending.count { it.state is LinkState.Failed }
    if (waiting + failed == 0) return null
    val description = listOfNotNull(
        "$waiting link menunggu pilihan".takeIf { waiting > 0 },
        "$failed link gagal dibaca".takeIf { failed > 0 },
    ).joinToString()
    return TabBadge(waiting + failed, description)
}

private const val SLIDE_MS = 260
private val SlideEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** From here on five labels next to each other would stay too small, so only the selected tab shows its own. */
private const val LARGE_FONT_SCALE = 1.3f
private val LabelSize = 11.5.sp
private val LabelPadding = 8.dp
private val MinTabWidth = 48.dp

private fun labelStyle(size: TextUnit, selected: Boolean) =
    TextStyle(fontSize = size, lineHeight = 1.3.em, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)

/** Capsule that floats over the screen, which fades out behind it unless [hasDock]: then the screen draws that itself. */
@Composable
internal fun NavBar(
    selected: Tab,
    badges: Map<Tab, TabBadge>,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
    hasDock: Boolean = false,
) {
    val colors = LocalAppColors.current
    val background = MaterialTheme.colorScheme.background
    val isLarge = LocalDensity.current.fontScale > LARGE_FONT_SCALE
    val side = if (isLarge) 8.dp else 14.dp
    Box(
        modifier
            .fillMaxWidth()
            .then(
                if (hasDock) Modifier else Modifier.background(Brush.verticalGradient(0f to background.copy(alpha = 0f), 0.75f to background)),
            )
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(start = side, end = side, top = if (hasDock) 12.dp else 24.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            // A full round end would cut into the corners of a large label.
            shape = if (isLarge) RoundedCornerShape(26.dp) else CircleShape,
            color = colors.navigationBar,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, colors.navigationBorder),
        ) {
            BoxWithConstraints(Modifier.padding(6.dp)) {
                val even = maxWidth / Tab.entries.size
                val large = if (isLarge) largeLabel(maxWidth - MinTabWidth * (Tab.entries.size - 1)) else null
                val wide = large?.slot?.coerceAtLeast(even) ?: even
                val narrow = (maxWidth - wide) / (Tab.entries.size - 1)
                // The slots cannot grow with the font size, so the labels stop where the longest one still fits.
                val labelSize = large?.size ?: with(LocalDensity.current) { min(LabelSize.toDp(), even / 5.6f).toSp() }
                val shape = if (isLarge) RoundedCornerShape(20.dp) else CircleShape
                val position = animateFloatAsState(
                    selected.ordinal.toFloat(), tween(SLIDE_MS, easing = SlideEasing), label = "tab",
                )
                Box(Modifier.matchParentSize()) {
                    Box(
                        Modifier
                            .offset { IntOffset((narrow.toPx() * position.value).roundToInt(), 0) }
                            .width(wide)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.secondaryContainer, shape),
                    )
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).height(IntrinsicSize.Min).selectableGroup()) {
                    Tab.entries.forEach { tab ->
                        // The wide slot moves along with the background, and the others make room for it.
                        val weight = if (isLarge) {
                            val share = (1f - abs(tab.ordinal - position.value)).coerceAtLeast(0f)
                            narrow.value + (wide - narrow).value * share
                        } else {
                            1f
                        }
                        NavItem(
                            tab = tab,
                            selected = tab == selected,
                            badge = badges[tab],
                            labelSize = labelSize.takeIf { !isLarge || tab == selected },
                            sidePadding = if (isLarge && tab == selected) LabelPadding else 0.dp,
                            onClick = { onSelect(tab) },
                            modifier = Modifier.weight(weight).fillMaxHeight().clip(shape),
                        )
                    }
                }
            }
        }
    }
}

private class LargeLabel(val size: TextUnit, val slot: Dp)

/** As large as the user wants, unless the longest label would not fit in [available]. The same for all tabs. */
@Composable
private fun largeLabel(available: Dp): LargeLabel {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(available, density, measurer) {
        with(density) {
            val widest = Tab.entries.maxOf { tab ->
                measurer.measure(tab.label, labelStyle(LabelSize, selected = true), softWrap = false, maxLines = 1).size.width
            }
            val room = (available - LabelPadding * 2).coerceAtLeast(1.dp).toPx()
            if (widest <= room) {
                // With room to spare for rounding.
                LargeLabel(LabelSize, widest.toDp() + LabelPadding * 2 + 2.dp)
            } else {
                // Letters do not shrink in exact proportion.
                LargeLabel((LabelSize.toPx() * room / widest * 0.97f).toSp(), available)
            }
        }
    }
}

/** The tabs beside the screen, for a phone on its side, where a bar at the bottom would cover too much of it. */
@Composable
internal fun NavRail(
    selected: Tab,
    badges: Map<Tab, TabBadge>,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    Box(
        modifier
            .fillMaxHeight()
            .windowInsetsPadding(
                WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start + WindowInsetsSides.Vertical),
            )
            .padding(start = 10.dp, top = 6.dp, end = 4.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = colors.navigationBar,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, colors.navigationBorder),
        ) {
            Column(
                Modifier.width(IntrinsicSize.Max).verticalScroll(rememberScrollState()).padding(6.dp).selectableGroup(),
            ) {
                Tab.entries.forEach { tab -> RailItem(tab, tab == selected, badges[tab]) { onSelect(tab) } }
            }
        }
    }
}

@Composable
private fun RailItem(tab: Tab, selected: Boolean, badge: TabBadge?, onClick: () -> Unit) {
    val background by animateColorAsState(
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (selected) 1f else 0f), tween(SLIDE_MS), label = "railItem",
    )
    val requester = remember { BringIntoViewRequester() }
    // With large text the rail scrolls, and the selected tab can be outside of it.
    LaunchedEffect(selected) {
        if (!selected) return@LaunchedEffect
        // There is nothing to scroll before the first layout.
        withFrameNanos { }
        requester.bringIntoView()
    }
    NavItem(
        tab = tab,
        selected = selected,
        badge = badge,
        labelSize = LabelSize,
        sidePadding = LabelPadding,
        onClick = onClick,
        modifier = Modifier
            .bringIntoViewRequester(requester)
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(background),
    )
}

/** Without a [labelSize] the icon stands alone. */
@Composable
private fun NavItem(
    tab: Tab,
    selected: Boolean,
    badge: TabBadge?,
    labelSize: TextUnit?,
    sidePadding: Dp,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val color by animateColorAsState(
        if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant, tween(SLIDE_MS), label = "tabColor",
    )
    val isLarge = LocalDensity.current.fontScale > LARGE_FONT_SCALE
    Column(
        modifier
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = sidePadding, vertical = if (isLarge) 4.dp else 0.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        BadgedBox({ if (badge != null) CountBadge(badge) }) {
            Icon(painterResource(tab.icon), contentDescription = if (labelSize == null) tab.label else null, tint = color)
        }
        if (labelSize != null) {
            Text(tab.label, color = color, maxLines = 1, softWrap = false, style = labelStyle(labelSize, selected))
        }
    }
}

@Composable
private fun CountBadge(badge: TabBadge) {
    val scheme = MaterialTheme.colorScheme
    // A larger number would reach past the edge of its tab.
    val size = with(LocalDensity.current) { min(11.sp.toDp(), 14.dp).toSp() }
    Badge(
        Modifier.clearAndSetSemantics { contentDescription = badge.description },
        containerColor = scheme.primary,
        contentColor = scheme.onPrimary,
    ) { Text("${badge.count}", style = MaterialTheme.typography.labelSmall.copy(fontSize = size, lineHeight = 1.2.em)) }
}

private val previewBadges = mapOf(Tab.HOME to TabBadge(1, ""), Tab.DOWNLOADS to TabBadge(12, ""))

@Preview(widthDp = 360)
@Preview(widthDp = 320, fontScale = 1.3f)
@Preview(widthDp = 320, fontScale = 2f)
@Composable
private fun LightPreview() = DownloaderTheme(ThemeMode.LIGHT) { NavBar(Tab.HOME, previewBadges, {}) }

@Preview(widthDp = 360)
@Preview(widthDp = 320, fontScale = 2f)
@Composable
private fun DarkPreview() = DownloaderTheme(ThemeMode.DARK) { NavBar(Tab.SETTINGS, previewBadges, {}) }

@Preview(heightDp = 340)
@Preview(heightDp = 340, fontScale = 2f)
@Composable
private fun RailPreview() = DownloaderTheme(ThemeMode.LIGHT) { NavRail(Tab.HOME, previewBadges, {}) }
