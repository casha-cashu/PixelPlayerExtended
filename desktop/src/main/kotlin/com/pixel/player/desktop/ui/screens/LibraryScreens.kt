package com.pixel.player.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixel.player.desktop.data.DesktopAlbum
import com.pixel.player.desktop.data.DesktopArtist
import com.pixel.player.desktop.data.DesktopPlaylist
import com.pixel.player.desktop.data.DesktopTrack
import com.pixel.player.desktop.data.PlayHistoryEntry
import com.pixel.player.desktop.ui.components.ArtworkImage
import com.pixel.player.desktop.ui.components.CookieFlowerShape
import com.pixel.player.desktop.ui.components.formatDurationMs
import com.pixel.player.desktop.ui.theme.DesktopFonts

@Composable
fun HomeScreen(
    tracks: List<DesktopTrack>,
    albums: List<DesktopAlbum>,
    recentHistory: List<PlayHistoryEntry>,
    currentTrackId: String?,
    playlists: List<DesktopPlaylist>,
    onPlayTrack: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onPlayQueue: (List<DesktopTrack>, Boolean) -> Unit,
    onToggleFavorite: (DesktopTrack) -> Unit,
    onAddToQueue: (DesktopTrack) -> Unit,
    onPlayNext: (DesktopTrack) -> Unit,
    onAddToPlaylist: (String, String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            // Expressive mobile-authentic hero ("alpha40_home.png"):
            // Bold display "Ваш / микс" + circular plum Shuffle FAB + organic 4-shape album collage.
            val collageArts = remember(albums, tracks) {
                (albums.mapNotNull { it.artPath } + tracks.mapNotNull { it.artPath }).distinct().take(4)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ваш\nмикс",
                        fontFamily = DesktopFonts.displayFontFor("Ваш микс"),
                        fontSize = 54.sp,
                        lineHeight = 52.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(10.dp))
                    val hiRes = tracks.count { it.isHiRes }
                    Text(
                        text = "Микс на сегодня · ${tracks.size} треков · $hiRes Hi-Res",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .clickable(enabled = tracks.isNotEmpty()) {
                                    onPlayQueue(tracks.shuffled(), true)
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Shuffle,
                                    "Перемешать всё",
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Button(
                            onClick = { if (tracks.isNotEmpty()) onPlayQueue(tracks, false) },
                            enabled = tracks.isNotEmpty(),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Слушать всё", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }

                // Organic collage inspired directly by `alpha40_home.png`
                Box(modifier = Modifier.size(width = 300.dp, height = 220.dp)) {
                    // Main tilted capsule pill
                    ArtworkImage(
                        artPath = collageArts.getOrNull(0),
                        contentDescription = null,
                        shape = CircleShape,
                        decodeSizePx = 320,
                        iconSize = 40.dp,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(width = 128.dp, height = 186.dp)
                            .graphicsLayer { rotationZ = 28f }
                    )
                    // Tilted squircle bottom-left
                    ArtworkImage(
                        artPath = collageArts.getOrNull(1),
                        contentDescription = null,
                        shape = RoundedCornerShape(24.dp),
                        decodeSizePx = 220,
                        iconSize = 28.dp,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 6.dp, bottom = 6.dp)
                            .size(86.dp)
                            .graphicsLayer { rotationZ = -18f }
                    )
                    // Cookie flower bottom-right
                    ArtworkImage(
                        artPath = collageArts.getOrNull(2),
                        contentDescription = null,
                        shape = CookieFlowerShape,
                        decodeSizePx = 220,
                        iconSize = 28.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = 10.dp)
                            .size(92.dp)
                    )
                    // Floating small circle top-left
                    ArtworkImage(
                        artPath = collageArts.getOrNull(3),
                        contentDescription = null,
                        shape = CircleShape,
                        decodeSizePx = 160,
                        iconSize = 22.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 18.dp, top = 12.dp)
                            .size(62.dp)
                    )
                }
            }
        }

        if (recentHistory.isNotEmpty()) {
            item {
                Text("Недавние", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                val recentTracks = recentHistory.mapNotNull { h -> tracks.find { it.id == h.trackId } }.distinctBy { it.id }.take(12)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(recentTracks, key = { it.id }) { t ->
                        Column(
                            modifier = Modifier.width(132.dp).clip(RoundedCornerShape(16.dp)).clickable { onPlayTrack(t, tracks) }.padding(6.dp)
                        ) {
                            ArtworkImage(t.artPath, t.title, shape = RoundedCornerShape(18.dp), decodeSizePx = 240, modifier = Modifier.size(124.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        item {
            Text("Альбомы", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(albums.take(14), key = { it.key }) { alb ->
                    val albTracks = tracks.filter { "${it.albumArtist.lowercase()}||${it.album.lowercase()}" == alb.key }
                    Column(
                        modifier = Modifier.width(146.dp).clip(RoundedCornerShape(16.dp)).clickable {
                            albTracks.firstOrNull()?.let { onPlayTrack(it, albTracks) }
                        }.padding(6.dp)
                    ) {
                        ArtworkImage(alb.artPath, alb.name, shape = RoundedCornerShape(20.dp), decodeSizePx = 280, modifier = Modifier.size(138.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(alb.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(alb.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        item {
            Text("Ваш микс", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
        }
        itemsIndexed(tracks.take(20), key = { _, t -> "mix_${t.id}" }) { idx, track ->
            TrackRowItem(
                index = idx + 1,
                track = track,
                isPlaying = track.id == currentTrackId,
                playlists = playlists,
                onClick = { onPlayTrack(track, tracks) },
                onToggleFavorite = { onToggleFavorite(track) },
                onAddToQueue = { onAddToQueue(track) },
                onPlayNext = { onPlayNext(track) },
                onAddToPlaylist = { pid -> onAddToPlaylist(pid, track.id) }
            )
        }
    }
}

private enum class TrackSort { TITLE, ARTIST, ALBUM, DURATION, BITRATE }

@Composable
fun TracksScreen(
    title: String,
    tracks: List<DesktopTrack>,
    currentTrackId: String?,
    playlists: List<DesktopPlaylist>,
    onPlayTrack: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onToggleFavorite: (DesktopTrack) -> Unit,
    onAddToQueue: (DesktopTrack) -> Unit,
    onPlayNext: (DesktopTrack) -> Unit,
    onAddToPlaylist: (String, String) -> Unit
) {
    var sortBy by remember { mutableStateOf(TrackSort.ARTIST) }
    var ascending by remember { mutableStateOf(true) }

    val sorted = remember(tracks, sortBy, ascending) {
        val base = when (sortBy) {
            TrackSort.TITLE -> tracks.sortedBy { it.title.lowercase() }
            TrackSort.ARTIST -> tracks.sortedBy { it.artist.lowercase() }
            TrackSort.ALBUM -> tracks.sortedBy { it.album.lowercase() }
            TrackSort.DURATION -> tracks.sortedBy { it.durationMs }
            TrackSort.BITRATE -> tracks.sortedBy { it.sampleRateHz * 1000L + it.bitrateKbps }
        }
        if (ascending) base else base.reversed()
    }

    fun clickHeader(col: TrackSort) {
        if (sortBy == col) ascending = !ascending else {
            sortBy = col
            ascending = true
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(12.dp))
            Text("${sorted.size}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            FilledTonalButton(onClick = { sorted.shuffled().let { if (it.isNotEmpty()) onPlayTrack(it.first(), it) } }) {
                Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Перемешать")
            }
        }

        // Table headers
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("#", Modifier.width(34.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SortHeader("Название", sortBy == TrackSort.TITLE, ascending, Modifier.weight(2.2f)) { clickHeader(TrackSort.TITLE) }
            SortHeader("Артист", sortBy == TrackSort.ARTIST, ascending, Modifier.weight(1.4f)) { clickHeader(TrackSort.ARTIST) }
            SortHeader("Альбом", sortBy == TrackSort.ALBUM, ascending, Modifier.weight(1.4f)) { clickHeader(TrackSort.ALBUM) }
            SortHeader("Качество", sortBy == TrackSort.BITRATE, ascending, Modifier.width(110.dp)) { clickHeader(TrackSort.BITRATE) }
            SortHeader("Время", sortBy == TrackSort.DURATION, ascending, Modifier.width(64.dp)) { clickHeader(TrackSort.DURATION) }
            Spacer(Modifier.width(72.dp))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
            itemsIndexed(sorted, key = { _, t -> t.id }) { idx, track ->
                TrackRowItem(
                    index = idx + 1,
                    track = track,
                    isPlaying = track.id == currentTrackId,
                    playlists = playlists,
                    onClick = { onPlayTrack(track, sorted) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToPlaylist = { pid -> onAddToPlaylist(pid, track.id) }
                )
            }
        }
    }
}

@Composable
private fun SortHeader(label: String, active: Boolean, asc: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        if (active) {
            Icon(
                if (asc) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                null,
                modifier = Modifier.size(13.dp).padding(start = 2.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun TrackRowItem(
    index: Int,
    track: DesktopTrack,
    isPlaying: Boolean,
    playlists: List<DesktopPlaylist>,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToPlaylist: (String) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val bg = if (isPlaying) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else androidx.compose.ui.graphics.Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(34.dp), contentAlignment = Alignment.CenterStart) {
            if (isPlaying) {
                Icon(Icons.Rounded.PlayArrow, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            } else {
                Text("$index", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.weight(2.2f), verticalAlignment = Alignment.CenterVertically) {
            ArtworkImage(track.artPath, track.title, shape = RoundedCornerShape(10.dp), iconSize = 18.dp, decodeSizePx = 96, modifier = Modifier.size(40.dp))
            Spacer(Modifier.width(12.dp))
            Text(
                track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(track.artist, Modifier.weight(1.4f).padding(end = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(track.album, Modifier.weight(1.4f).padding(end = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.width(110.dp)) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (track.isHiRes) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Text(
                    track.qualityBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (track.isHiRes) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    maxLines = 1
                )
            }
        }
        Text(formatDurationMs(track.durationMs), Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
            Icon(
                if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                "Избранное",
                modifier = Modifier.size(18.dp),
                tint = if (track.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.MoreVert, "Меню", modifier = Modifier.size(18.dp))
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                DropdownMenuItem(text = { Text("Играть следующим") }, leadingIcon = { Icon(Icons.Rounded.QueueMusic, null) }, onClick = { onPlayNext(); menuExpanded = false })
                DropdownMenuItem(text = { Text("Добавить в очередь") }, leadingIcon = { Icon(Icons.Rounded.Add, null) }, onClick = { onAddToQueue(); menuExpanded = false })
                if (playlists.isNotEmpty()) {
                    HorizontalDivider()
                    playlists.forEach { pl ->
                        DropdownMenuItem(
                            text = { Text("В «${pl.name}»") },
                            leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null) },
                            onClick = { onAddToPlaylist(pl.id); menuExpanded = false }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AlbumsScreen(
    albums: List<DesktopAlbum>,
    tracks: List<DesktopTrack>,
    onPlayAlbum: (List<DesktopTrack>) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Альбомы (${albums.size})", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(180.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(albums, key = { it.key }) { alb ->
                val albTracks = tracks.filter { "${it.albumArtist.lowercase()}||${it.album.lowercase()}" == alb.key }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.clickable { if (albTracks.isNotEmpty()) onPlayAlbum(albTracks) }
                ) {
                    Column(Modifier.padding(12.dp)) {
                        ArtworkImage(alb.artPath, alb.name, shape = RoundedCornerShape(16.dp), iconSize = 40.dp, decodeSizePx = 320, modifier = Modifier.fillMaxWidth().height(156.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(alb.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${alb.artist} · ${alb.trackCount} тр.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ArtistsScreen(
    artists: List<DesktopArtist>,
    tracks: List<DesktopTrack>,
    onPlayArtist: (List<DesktopTrack>) -> Unit
) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Артисты (${artists.size})", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(168.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            items(artists, key = { it.name }) { artist ->
                val aTracks = tracks.filter { it.artist.equals(artist.name, ignoreCase = true) }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.clickable { if (aTracks.isNotEmpty()) onPlayArtist(aTracks) }
                ) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        ArtworkImage(artist.artPath, artist.name, shape = CircleShape, iconSize = 36.dp, decodeSizePx = 240, modifier = Modifier.size(112.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(artist.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${artist.trackCount} тр. · ${artist.albumCount} альб.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistsScreen(
    playlists: List<DesktopPlaylist>,
    tracks: List<DesktopTrack>,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onPlayTrack: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onRemoveFromPlaylist: (String, Int) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }
    var selectedId by remember(playlists) { mutableStateOf(playlists.firstOrNull()?.id) }
    val selected = playlists.find { it.id == selectedId } ?: playlists.firstOrNull()

    Row(Modifier.fillMaxSize().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(Modifier.width(260.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Плейлисты", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = { showCreate = true }) { Icon(Icons.Rounded.Add, "Создать плейлист") }
            }
            Spacer(Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(playlists, key = { it.id }) { pl ->
                    val active = pl.id == selected?.id
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().clickable { selectedId = pl.id }
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(pl.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${pl.trackIds.size} треков", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onDeletePlaylist(pl.id) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, "Удалить", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.weight(1f).fillMaxSize()) {
            if (selected == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Создайте первый плейлист кнопкой «+»", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                val trackMap = tracks.associateBy { it.id }
                val plTracks = selected.trackIds.mapNotNull { trackMap[it] }
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(selected.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (plTracks.isNotEmpty()) {
                            Button(onClick = { onPlayTrack(plTracks.first(), plTracks) }) {
                                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Играть")
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        itemsIndexed(plTracks) { idx, t ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPlayTrack(t, plTracks) }.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkImage(t.artPath, t.title, shape = RoundedCornerShape(8.dp), iconSize = 16.dp, modifier = Modifier.size(38.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(t.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(formatDurationMs(t.durationMs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                IconButton(onClick = { onRemoveFromPlaylist(selected.id, idx) }) {
                                    Icon(Icons.Rounded.DeleteOutline, "Убрать", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Новый плейлист") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { onCreatePlaylist(name); showCreate = false }) { Text("Создать") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Отмена") } }
        )
    }
}

@Composable
fun StatsScreen(
    tracks: List<DesktopTrack>,
    history: List<PlayHistoryEntry>
) {
    val totalPlays = history.size
    val totalTimeMs = history.sumOf { it.durationPlayedMs }
    val topTracks = remember(tracks) { tracks.filter { it.playCount > 0 }.sortedByDescending { it.playCount }.take(10) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Статистика", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Треков в медиатеке", "${tracks.size}", Modifier.weight(1f))
                StatCard("Прослушиваний", "$totalPlays", Modifier.weight(1f))
                StatCard("Время", "${totalTimeMs / 60_000L} мин", Modifier.weight(1f))
                StatCard("Hi-Res", "${tracks.count { it.isHiRes }}", Modifier.weight(1f))
            }
        }
        if (topTracks.isNotEmpty()) {
            item { Text("Топ треков", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
            items(topTracks, key = { it.id }) { t ->
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ArtworkImage(t.artPath, t.title, shape = RoundedCornerShape(8.dp), modifier = Modifier.size(40.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(t.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${t.playCount}×", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        } else {
            item {
                Text(
                    "Послушайте пару треков — здесь появится статистика.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier) {
        Column(Modifier.padding(18.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
