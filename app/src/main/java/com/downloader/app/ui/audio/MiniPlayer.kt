package com.downloader.app.ui.audio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/** What [AudioService] has open, above the tabs. Takes no room while there is nothing. */
@Composable
fun MiniPlayer(modifier: Modifier = Modifier) {
    val playing by AudioService.nowPlaying.collectAsStateWithLifecycle()
    val track = playing ?: return
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val progress by produceState(0f, track) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = AudioService.fraction()
                if (!track.isPlaying) break
                delay(500)
            }
        }
    }
    val color = rememberArtworkColor(track.artworkUrl)
    Box(modifier.fillMaxWidth().padding(start = 14.dp, top = 8.dp, end = 14.dp), contentAlignment = Alignment.Center) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(Modifier.widthIn(max = 480.dp).clip(MaterialTheme.shapes.medium).background(color)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClickLabel = "Buka pemutar audio") { AudioActivity.openCurrent(context) }
                        .heightIn(min = 64.dp)
                        .padding(start = 10.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ArtworkPicture(track.artworkUrl, Modifier.size(44.dp).clip(MaterialTheme.shapes.extraSmall), iconSize = 20.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        Text(track.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            track.platform, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(AudioService::togglePlay) { PlayIcon(track.isPlaying, Modifier.size(30.dp)) }
                    // Apart from the other one, because closing by mistake cannot be undone.
                    IconButton(AudioService::close, Modifier.padding(start = 12.dp)) { Icon(Icons.Default.Close, contentDescription = "Tutup pemutar audio") }
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.2f))) {
                    Box(Modifier.fillMaxWidth(progress).height(2.dp).background(Color.White))
                }
            }
        }
    }
}
