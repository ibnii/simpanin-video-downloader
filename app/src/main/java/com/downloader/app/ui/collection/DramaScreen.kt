package com.downloader.app.ui.collection

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.downloader.app.R
import com.downloader.app.core.DownloadRecord
import com.downloader.app.core.WatchProgress
import com.downloader.app.ui.common.BackTitle
import com.downloader.app.ui.common.LocalAppColors
import com.downloader.app.ui.common.LocalBottomBarSpace
import com.downloader.app.ui.common.MediaThumbnail
import com.downloader.app.ui.common.formatSize
import com.downloader.app.ui.downloads.episodeLabel
import com.downloader.app.ui.downloads.extractEpisodeNumber
import com.downloader.app.ui.episodes.PosterHeader
import com.downloader.app.ui.episodes.fitsPoster
import com.downloader.app.ui.player.episodeToContinue

/** How far the user watched, from the player. */
internal data class WatchState(
    /** Drama title to the episode it was left at. */
    val lastEpisodes: Map<String, Int> = emptyMap(),
    /** By download id. */
    val progress: Map<Long, WatchProgress> = emptyMap(),
)

/** The episodes of one drama. Draws behind the status bar, so the screen around it must not add that space itself. */
@Composable
internal fun DramaContent(
    drama: CollectionEntry.Drama,
    watch: WatchState,
    movingIds: Set<Long>,
    actions: CollectionActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val last = watch.lastEpisodes[drama.folder]
    val items = remember(drama, last) { dramaItems(drama.episodes, last) }
    val list = rememberLazyListState()
    val hasPoster = fitsPoster()
    // The poster takes the title and the way back along when it scrolls away.
    val isPastPoster by remember(list, hasPoster) {
        derivedStateOf {
            val poster = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == HEADER }
            !hasPoster || list.firstVisibleItemIndex > 0 || poster != null && -poster.offset > poster.size / 2
        }
    }
    val menu = @Composable { DramaMenu(drama, items, movingIds, actions) }

    Box(modifier.fillMaxSize()) {
        Column {
            if (!hasPoster) BackTitle(drama.title, onBack, Modifier.statusBarsPadding(), menu)
            LazyColumn(
                state = list,
                // Leaves the menu of the last episode free of the play button.
                contentPadding = PaddingValues(bottom = LocalBottomBarSpace.current + 80.dp),
            ) {
                item(key = HEADER) {
                    if (hasPoster) {
                        PosterHeader(
                            title = drama.title,
                            cover = drama.thumbnail,
                            summary = drama.placeSummary(),
                            onClose = onBack,
                            modifier = Modifier.padding(bottom = 8.dp),
                            coverWidth = 120.dp,
                            lightStatusBarIcons = !isPastPoster,
                            action = menu,
                        )
                    } else {
                        Text(
                            drama.placeSummary(),
                            Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(items, key = { it.key }) { item ->
                    when (item) {
                        is DramaItem.Episode -> EpisodeRow(
                            item = item,
                            progress = watch.progress[item.record.id].takeIf { _ -> item.isCurrent },
                            showPlace = drama.isMixed,
                            isMoving = item.record.id in movingIds,
                            actions = actions,
                        )
                        is DramaItem.Missing -> LinkRow(item.label(), "Unduh") { actions.openLink(drama.link) }
                    }
                }
                // How many episodes there are is only known after reading the link again.
                if (drama.episodes.any { extractEpisodeNumber(it.spec) != null }) {
                    item(key = "more") { LinkRow("Cari episode lainnya", "Lihat episode") { actions.openLink(drama.link) } }
                }
            }
        }
        if (hasPoster) {
            AnimatedVisibility(isPastPoster, enter = fadeIn(), exit = fadeOut()) {
                Surface {
                    Column {
                        BackTitle(drama.title, onBack, Modifier.statusBarsPadding(), menu)
                        HorizontalDivider()
                    }
                }
            }
        }
        episodeToContinue(drama.episodes, last)?.let { record ->
            PlayButton(
                record = record,
                last = last,
                onClick = { record.media?.let(actions.open) },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    // The space of the bar includes the fade above it, which would darken a button placed any lower.
                    .padding(end = 16.dp, bottom = (LocalBottomBarSpace.current - 4.dp).coerceAtLeast(16.dp)),
            )
        }
    }
}

@Composable
private fun PlayButton(record: DownloadRecord, last: Int?, onClick: () -> Unit, modifier: Modifier) {
    val colors = LocalAppColors.current
    val number = extractEpisodeNumber(record.spec)
    val episode = episodeLabel(record.spec)
    // Only when everything here is watched does playing go back to an earlier episode.
    val startsOver = last != null && number != null && number < last
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier.semantics {
            contentDescription = when {
                startsOver -> "Putar dari awal, $episode"
                last != null -> "Lanjutkan $episode"
                else -> "Putar $episode"
            }
        },
        containerColor = colors.action,
        contentColor = colors.onAction,
    ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(
            when {
                startsOver -> "Dari awal"
                number != null -> episode
                else -> "Putar"
            },
            Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
private fun EpisodeRow(
    item: DramaItem.Episode,
    progress: WatchProgress?,
    showPlace: Boolean,
    isMoving: Boolean,
    actions: CollectionActions,
) {
    val record = item.record
    val media = record.media ?: return
    val scheme = MaterialTheme.colorScheme
    val detail = if (isMoving) {
        "Memindahkan"
    } else {
        listOfNotNull(
            "Ditonton".takeIf { item.isWatched },
            formatSize(media.sizeBytes),
            progress?.let(::timeLeft),
            (if (media.inGallery) "Galeri" else "Pribadi").takeIf { showPlace },
        ).joinToString(" · ")
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !isMoving, onClickLabel = "Putar", role = Role.Button) { actions.open(media) }
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaThumbnail(media.uri, record.spec.kind, Modifier.size(48.dp, 64.dp).clip(MaterialTheme.shapes.small))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                episodeLabel(record.spec),
                style = MaterialTheme.typography.bodyLarge,
                color = if (item.isCurrent) scheme.primary else scheme.onSurface,
                fontWeight = if (item.isCurrent) FontWeight.SemiBold else null,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (item.isWatched && !isMoving) {
                    Icon(Icons.Default.Check, null, Modifier.padding(end = 4.dp).size(14.dp), tint = scheme.onSurfaceVariant)
                }
                Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    // The time left already says it.
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics {},
                    drawStopIndicator = {},
                )
            }
        }
        FileActions(record, isMoving, actions, menuLabel = "Menu ${episodeLabel(record.spec)}")
    }
}

/** Something that is not on the phone yet, and the way to get it. */
@Composable
private fun LinkRow(text: String, actionLabel: String, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onAction) { Text(actionLabel) }
    }
}

@Composable
private fun DramaMenu(drama: CollectionEntry.Drama, items: List<DramaItem>, movingIds: Set<Long>, actions: CollectionActions) {
    val watched = items.filterIsInstance<DramaItem.Episode>().filter { it.isWatched }.map { it.record }
    val private = drama.episodes.filter { it.media?.inGallery == false }.map { it.id }
    var expanded by remember { mutableStateOf(false) }

    @Composable
    fun Choice(text: String, icon: @Composable () -> Unit, enabled: Boolean = true, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = icon,
        enabled = enabled,
        onClick = {
            expanded = false
            onClick()
        },
    )
    Box {
        IconButton({ expanded = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = "Menu drama", tint = LocalContentColor.current)
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            if (private.isNotEmpty()) {
                Choice(
                    "Pindahkan semua ke galeri",
                    { Icon(painterResource(R.drawable.ic_photo), contentDescription = null) },
                    enabled = private.none { it in movingIds },
                ) { actions.moveAll(private, true) }
            }
            if (watched.isNotEmpty()) {
                Choice("Hapus yang sudah ditonton", { Icon(Icons.Default.Delete, contentDescription = null) }) {
                    actions.deleteWatched(drama, watched)
                }
            }
            Choice("Hapus semua episode", { Icon(Icons.Default.Delete, contentDescription = null) }) { actions.deleteDrama(drama) }
        }
    }
}

private val DramaItem.key: String
    get() = when (this) {
        is DramaItem.Episode -> "episode:${record.id}"
        is DramaItem.Missing -> "missing:$first"
    }

private fun DramaItem.Missing.label() =
    if (first == last) "Episode $first belum diunduh" else "Episode $first–$last belum diunduh"

/** Some episodes go away with the app and others do not. */
private val CollectionEntry.Drama.isMixed: Boolean
    get() = episodes.distinctBy { it.media?.inGallery }.size > 1

private fun CollectionEntry.Drama.placeSummary() = when {
    isMixed -> detail()
    isPrivate -> "${detail()} · Pribadi"
    else -> "${detail()} · Galeri"
}

private val CollectionEntry.Drama.link: String
    get() = episodes.maxBy { it.createdAt }.spec.sourceUrl

private const val HEADER = "header"
