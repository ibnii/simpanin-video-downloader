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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.downloader.app.R
import com.downloader.app.core.ThemeMode
import com.downloader.app.ui.common.DownloaderTheme
import com.downloader.app.ui.common.LocalAppColors
import kotlin.math.roundToInt

internal enum class Tab(val label: String, @DrawableRes val icon: Int) {
    HOME("Unduh", R.drawable.ic_download),
    COLLECTION("Koleksi", R.drawable.ic_collection),
    STATUS("Status", R.drawable.ic_status),
    DOWNLOADS("Riwayat", R.drawable.ic_history),
    SETTINGS("Pengaturan", R.drawable.ic_settings),
}

private const val SLIDE_MS = 260
private val SlideEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Capsule that floats over the screen, which fades out behind it unless [hasDock]: then the screen draws that itself. */
@Composable
internal fun NavBar(
    selected: Tab,
    activeDownloads: Int,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
    hasDock: Boolean = false,
) {
    val colors = LocalAppColors.current
    val background = MaterialTheme.colorScheme.background
    Box(
        modifier
            .fillMaxWidth()
            .then(
                if (hasDock) Modifier else Modifier.background(Brush.verticalGradient(0f to background.copy(alpha = 0f), 0.75f to background)),
            )
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(start = 14.dp, end = 14.dp, top = if (hasDock) 12.dp else 24.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().height(66.dp),
            shape = CircleShape,
            color = colors.navigationBar,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, colors.navigationBorder),
        ) {
            BoxWithConstraints(Modifier.padding(6.dp)) {
                val slot = maxWidth / Tab.entries.size
                // The slots cannot grow with the font size, so the labels stop where the longest one still fits.
                val labelSize = with(LocalDensity.current) { min(11.5.sp.toDp(), slot / 5.6f).toSp() }
                val position by animateFloatAsState(
                    selected.ordinal.toFloat(), tween(SLIDE_MS, easing = SlideEasing), label = "tab",
                )
                Box(
                    Modifier
                        .offset { IntOffset((slot.toPx() * position).roundToInt(), 0) }
                        .width(slot)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                )
                Row(Modifier.fillMaxSize().selectableGroup()) {
                    Tab.entries.forEach { tab ->
                        NavItem(
                            tab = tab,
                            selected = tab == selected,
                            badge = if (tab == Tab.DOWNLOADS) activeDownloads else 0,
                            labelSize = labelSize,
                            onClick = { onSelect(tab) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavItem(
    tab: Tab,
    selected: Boolean,
    badge: Int,
    labelSize: TextUnit,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val color by animateColorAsState(
        if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant, tween(SLIDE_MS), label = "tabColor",
    )
    Column(
        modifier.fillMaxHeight().clip(CircleShape).selectable(selected, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        BadgedBox({
            if (badge > 0) {
                Badge(
                    Modifier.clearAndSetSemantics { contentDescription = "$badge unduhan aktif" },
                    containerColor = scheme.primary,
                    contentColor = scheme.onPrimary,
                ) { Text("$badge") }
            }
        }) {
            Icon(painterResource(tab.icon), contentDescription = null, tint = color)
        }
        Text(
            tab.label,
            color = color,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(
                fontSize = labelSize,
                lineHeight = labelSize * 1.3f,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
        )
    }
}

@Preview(widthDp = 360)
@Preview(widthDp = 320, fontScale = 2f)
@Composable
private fun LightPreview() = DownloaderTheme(ThemeMode.LIGHT) { NavBar(Tab.HOME, 2, {}) }

@Preview(widthDp = 360)
@Composable
private fun DarkPreview() = DownloaderTheme(ThemeMode.DARK) { NavBar(Tab.SETTINGS, 12, {}) }
