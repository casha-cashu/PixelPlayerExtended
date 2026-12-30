package com.pixel.player.desktop.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixel.player.desktop.data.DesktopAlbum
import com.pixel.player.desktop.data.DesktopArtist
import com.pixel.player.desktop.data.DesktopPlaylist
import com.pixel.player.desktop.data.DesktopTrack
import com.pixel.player.desktop.data.PlayHistoryEntry
import com.pixel.player.desktop.state.LibraryTab
import com.pixel.player.desktop.ui.components.ArtworkImage
import com.pixel.player.desktop.ui.components.CookieFlowerShape
import com.pixel.player.desktop.ui.components.formatDurationMs
import com.pixel.player.desktop.ui.theme.DesktopFonts

@Composable
private fun desktopScrollbarStyle() = defaultScrollbarStyle().copy(
    unhoverColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f),
    hoverColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
    thickness = 6.dp
)

private fun pluralTracksRu(n: Int): String {
    val mod100 = n % 100
    val mod10 = n % 10
    val word = when {
        mod100 in 11..14 -> "треков"
        mod10 == 1 -> "трек"
        mod10 in 2..4 -> "трека"
        else -> "треков"
    }
    return "$n $word"
}

@Composable
fun HomeScreen(
    tracks: List<DesktopTrack>,
    albums: List<DesktopAlbum>,
    recentHistory: List<PlayHistoryEntry>,
    currentTrackId: String?,
    playlists: List<DesktopPlaylist>,
    bottomInset: Dp = 24.dp,
    onPlayTrack: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onPlayQueue: (List<DesktopTrack>, Boolean) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onToggleFavorite: (DesktopTrack) -> Unit,
    onAddToQueue: (DesktopTrack) -> Unit,
    onPlayNext: (DesktopTrack) -> Unit,
    onAddToPlaylist: (String, String) -> Unit
) {
    val listState = rememberLazyListState()
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 28.dp, top = 16.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item {
                val collageArts = remember(albums, tracks) {
                    (albums.mapNotNull { it.artPath } + tracks.mapNotNull { it.artPath }).distinct().take(5)
                }
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val narrow = maxWidth < 680.dp
                    val titleSize = if (narrow) 44.sp else 56.sp
                    val collageW = if (narrow) 240.dp else 330.dp
                    val collageH = if (narrow) 172.dp else 224.dp
                    val scale = if (narrow) 0.74f else 1f

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (narrow) 12.dp else 28.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ваш\nмикс",
                                fontFamily = DesktopFonts.displayFontFor("Ваш микс"),
                                fontSize = titleSize,
                                lineHeight = titleSize * 0.92f,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(10.dp))
                            val hiRes = tracks.count { it.isHiRes }
                            Text(
                                text = "Микс на сегодня · ${pluralTracksRu(tracks.size)} · $hiRes Hi-Res",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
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
                                        .size(if (narrow) 60.dp else 72.dp)
                                        .clip(CircleShape)
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable(enabled = tracks.isNotEmpty()) {
                                            onPlayQueue(tracks.shuffled(), true)
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Shuffle,
                                            "Перемешать всё",
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(if (narrow) 26.dp else 30.dp)
                                        )
                                    }
                                }
                                Button(
                                    onClick = { if (tracks.isNotEmpty()) onPlayQueue(tracks, false) },
                                    enabled = tracks.isNotEmpty(),
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = if (narrow) 20.dp else 26.dp, vertical = 15.dp),
                                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Слушать всё", style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                }
                            }
                        }

                        // 5-shape non-colliding M3E collage matching `alpha40_home.png`
                        Box(modifier = Modifier.size(width = collageW, height = collageH)) {
                            ArtworkImage(
                                artPath = collageArts.getOrNull(3),
                                contentDescription = null,
                                shape = CircleShape,
                                decodeSizePx = 160,
                                iconSize = 20.dp,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 10.dp * scale, top = 10.dp * scale)
                                    .size(64.dp * scale)
                            )
                            ArtworkImage(
                                artPath = collageArts.getOrNull(0),
                                contentDescription = null,
                                shape = CircleShape,
                                decodeSizePx = 320,
                                iconSize = 36.dp,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(bottom = 14.dp * scale, end = 6.dp * scale)
                                    .size(width = 114.dp * scale, height = 168.dp * scale)
                                    .graphicsLayer { rotationZ = 28f }
                            )
                            ArtworkImage(
                                artPath = collageArts.getOrNull(4) ?: collageArts.getOrNull(1),
                                contentDescription = null,
                                shape = CircleShape,
                                decodeSizePx = 160,
                                iconSize = 18.dp,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 4.dp * scale, bottom = 22.dp * scale)
                                    .size(66.dp * scale)
                            )
                            ArtworkImage(
                                artPath = collageArts.getOrNull(1),
                                contentDescription = null,
                                shape = RoundedCornerShape(22.dp * scale),
                                decodeSizePx = 220,
                                iconSize = 26.dp,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 24.dp * scale, bottom = 6.dp * scale)
                                    .size(84.dp * scale)
                                    .graphicsLayer { rotationZ = -18f }
                            )
                            ArtworkImage(
                                artPath = collageArts.getOrNull(2),
                                contentDescription = null,
                                shape = CookieFlowerShape,
                                decodeSizePx = 220,
                                iconSize = 26.dp,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 42.dp * scale, bottom = 2.dp * scale)
                                    .size(86.dp * scale)
                            )
                        }
                    }
                }
            }

            if (recentHistory.isNotEmpty()) {
                item {
                    Text("Недавние", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(12.dp))
                    val recentTracks = recentHistory.mapNotNull { h -> tracks.find { it.id == h.trackId } }.distinctBy { it.id }.take(12)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(recentTracks, key = { it.id }) { t ->
                            AlbumOrTrackMiniCard(
                                artPath = t.artPath,
                                title = t.title,
                                subtitle = t.artist,
                                onClick = { onPlayTrack(t, tracks) }
                            )
                        }
                    }
                }
            }

            item {
                Text("Альбомы", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(albums.take(14), key = { it.key }) { alb ->
                        AlbumOrTrackMiniCard(
                            artPath = alb.artPath,
                            title = alb.name,
                            subtitle = alb.artist,
                            cardWidth = 148.dp,
                            artSize = 136.dp,
                            onClick = { onOpenAlbum(alb.key) }
                        )
                    }
                }
            }

            item {
                Text("Ваш микс", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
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
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(listState),
            style = desktopScrollbarStyle(),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 4.dp, top = 8.dp, bottom = bottomInset)
        )
    }
}

@Composable
private fun AlbumOrTrackMiniCard(
    artPath: String?,
    title: String,
    subtitle: String,
    cardWidth: Dp = 136.dp,
    artSize: Dp = 124.dp,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (hovered) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
        modifier = Modifier
            .width(cardWidth)
            .clip(RoundedCornerShape(20.dp))
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            ArtworkImage(artPath, title, shape = RoundedCornerShape(18.dp), decodeSizePx = 280, modifier = Modifier.size(artSize))
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Unified mobile-authentic `Библиотека` screen matching `alpha40_library.png`:
 * expressive header + pill tab strip inside a rounded tonal sheet container +
 * Album/Artist drill-down detail views.
 */
@Composable
fun LibraryScreen(
    tab: LibraryTab,
    selectedAlbumKey: String?,
    selectedArtistName: String?,
    tracks: List<DesktopTrack>,
    albums: List<DesktopAlbum>,
    artists: List<DesktopArtist>,
    playlists: List<DesktopPlaylist>,
    currentTrackId: String?,
    bottomInset: Dp = 20.dp,
    onSelectTab: (LibraryTab) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onBackFromDetail: () -> Unit,
    onPlayTrack: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onPlayQueue: (List<DesktopTrack>, Boolean) -> Unit,
    onToggleFavorite: (DesktopTrack) -> Unit,
    onAddToQueue: (DesktopTrack) -> Unit,
    onPlayNext: (DesktopTrack) -> Unit,
    onAddToPlaylist: (String, String) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveFromPlaylist: (String, Int) -> Unit
) {
    val detailKey = when {
        selectedAlbumKey != null && albums.any { it.key == selectedAlbumKey } -> "album:$selectedAlbumKey"
        selectedArtistName != null && artists.any { it.name.equals(selectedArtistName, ignoreCase = true) } -> "artist:$selectedArtistName"
        else -> "root"
    }
    AnimatedContent(
        targetState = detailKey,
        transitionSpec = {
            (fadeIn(tween(190, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(200, easing = FastOutSlowInEasing)) { it / 36 })
                .togetherWith(fadeOut(tween(120)))
        },
        label = "libraryDetailTransition"
    ) { activeKey ->
    if (activeKey.startsWith("album:")) {
        val key = activeKey.removePrefix("album:")
        val album = albums.find { it.key == key }
        if (album != null) {
            val albumTracks = remember(tracks, key) {
                tracks
                    .filter { "${it.albumArtist.lowercase()}||${it.album.lowercase()}" == key }
                    .sortedWith(compareBy({ it.discNumber }, { it.trackNumber }, { it.title.lowercase() }))
            }
            AlbumDetailView(
                album = album,
                tracks = albumTracks,
                currentTrackId = currentTrackId,
                playlists = playlists,
                bottomInset = bottomInset,
                onBack = onBackFromDetail,
                onPlayTrack = onPlayTrack,
                onPlayQueue = onPlayQueue,
                onToggleFavorite = onToggleFavorite,
                onAddToQueue = onAddToQueue,
                onPlayNext = onPlayNext,
                onAddToPlaylist = onAddToPlaylist,
                onOpenArtist = onOpenArtist
            )
            return@AnimatedContent
        }
    }

    if (activeKey.startsWith("artist:")) {
        val name = activeKey.removePrefix("artist:")
        val artist = artists.find { it.name.equals(name, ignoreCase = true) }
        if (artist != null) {
            val artistTracks = remember(tracks, name) {
                tracks.filter { it.artist.equals(name, ignoreCase = true) }
            }
            val artistAlbums = remember(albums, artistTracks) {
                val keys = artistTracks.map { "${it.albumArtist.lowercase()}||${it.album.lowercase()}" }.toSet()
                albums.filter { it.key in keys }
            }
            ArtistDetailView(
                artist = artist,
                albums = artistAlbums,
                tracks = artistTracks,
                currentTrackId = currentTrackId,
                playlists = playlists,
                bottomInset = bottomInset,
                onBack = onBackFromDetail,
                onOpenAlbum = onOpenAlbum,
                onPlayTrack = onPlayTrack,
                onPlayQueue = onPlayQueue,
                onToggleFavorite = onToggleFavorite,
                onAddToQueue = onAddToQueue,
                onPlayNext = onPlayNext,
                onAddToPlaylist = onAddToPlaylist
            )
            return@AnimatedContent
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(top = 6.dp)) {
        // Mobile-authentic lavender Library headline (`alpha40_library.png`)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Библиотека",
                fontFamily = DesktopFonts.displayFontFor("Библиотека"),
                fontSize = 34.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier
                    .clip(CircleShape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(enabled = tracks.isNotEmpty()) {
                        onPlayQueue(tracks.shuffled(), true)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Shuffle, null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(17.dp))
                    Text("Перемешать", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
            }
        }

        // Bright active pill tab strip matching `alpha40_library.png`
        val tabs = remember {
            listOf(
                LibraryTab.TRACKS to "ТРЕКИ",
                LibraryTab.ALBUMS to "АЛЬБОМЫ",
                LibraryTab.ARTISTS to "АРТИСТЫ",
                LibraryTab.PLAYLISTS to "ПЛЕЙЛИСТЫ",
                LibraryTab.FAVORITES to "ИЗБРАННОЕ"
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEach { (id, label) ->
                val active = tab == id
                Surface(
                    shape = CircleShape,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { onSelectTab(id) }
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 11.dp),
                        maxLines = 1
                    )
                }
            }
        }

        // Rounded tonal sheet container matching `alpha40_library.png`
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    (fadeIn(tween(190, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(200, easing = FastOutSlowInEasing)) { it / 36 })
                        .togetherWith(fadeOut(tween(120)))
                },
                label = "libraryTabTransition"
            ) { activeTab ->
            when (activeTab) {
                LibraryTab.TRACKS -> TracksContent(
                    tracks = tracks,
                    currentTrackId = currentTrackId,
                    playlists = playlists,
                    bottomInset = bottomInset,
                    onPlayTrack = onPlayTrack,
                    onToggleFavorite = onToggleFavorite,
                    onAddToQueue = onAddToQueue,
                    onPlayNext = onPlayNext,
                    onAddToPlaylist = onAddToPlaylist
                )
                LibraryTab.FAVORITES -> TracksContent(
                    tracks = tracks.filter { it.isFavorite },
                    currentTrackId = currentTrackId,
                    playlists = playlists,
                    bottomInset = bottomInset,
                    emptyText = "В избранном пока пусто. Нажмите ♡ на любом треке.",
                    onPlayTrack = onPlayTrack,
                    onToggleFavorite = onToggleFavorite,
                    onAddToQueue = onAddToQueue,
                    onPlayNext = onPlayNext,
                    onAddToPlaylist = onAddToPlaylist
                )
                LibraryTab.ALBUMS -> AlbumsGridContent(
                    albums = albums,
                    bottomInset = bottomInset,
                    onOpenAlbum = onOpenAlbum
                )
                LibraryTab.ARTISTS -> ArtistsGridContent(
                    artists = artists,
                    bottomInset = bottomInset,
                    onOpenArtist = onOpenArtist
                )
                LibraryTab.PLAYLISTS -> PlaylistsContent(
                    playlists = playlists,
                    tracks = tracks,
                    bottomInset = bottomInset,
                    onCreatePlaylist = onCreatePlaylist,
                    onDeletePlaylist = onDeletePlaylist,
                    onPlayTrack = onPlayTrack,
                    onRemoveFromPlaylist = onRemoveFromPlaylist
                )
            }
            }
        }
    }
    }
}

private enum class TrackSort { TITLE, ARTIST, ALBUM, DURATION, BITRATE }

@Composable
private fun TracksContent(
    tracks: List<DesktopTrack>,
    currentTrackId: String?,
    playlists: List<DesktopPlaylist>,
    bottomInset: Dp,
    emptyText: String = "В этой папке пока нет треков.",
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

    if (sorted.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(emptyText, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val listState = rememberLazyListState()
    val sortLabel = when (sortBy) {
        TrackSort.TITLE -> "Название"
        TrackSort.ARTIST -> "Артист"
        TrackSort.ALBUM -> "Альбом"
        TrackSort.DURATION -> "Время"
        TrackSort.BITRATE -> "Качество"
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        val wide = maxWidth >= 640.dp
        Column(Modifier.fillMaxSize()) {
            // Mobile-authentic compact controls row (`alpha40_library.png`)
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    pluralTracksRu(sorted.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable {
                            val entries = TrackSort.entries
                            sortBy = entries[(entries.indexOf(sortBy) + 1) % entries.size]
                        }
                ) {
                    Text(
                        "Сорт: $sortLabel",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { ascending = !ascending }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (ascending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                            "Направление сортировки",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 2.dp, bottom = bottomInset, end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(sorted, key = { _, t -> t.id }, contentType = { _, _ -> "track_row" }) { idx, track ->
                        TrackRowItem(
                            index = idx + 1,
                            track = track,
                            isPlaying = track.id == currentTrackId,
                            playlists = playlists,
                            showAlbumColumn = wide,
                            onClick = { onPlayTrack(track, sorted) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToPlaylist = { pid -> onAddToPlaylist(pid, track.id) }
                        )
                    }
                }
                VerticalScrollbar(
                    adapter = rememberScrollbarAdapter(listState),
                    style = desktopScrollbarStyle(),
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(bottom = bottomInset)
                )
            }
        }
    }
}

@Composable
private fun SortHeader(label: String, active: Boolean, asc: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        if (active) {
            Icon(
                if (asc) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                null,
                modifier = Modifier.size(12.dp).padding(start = 2.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * Ultra-lightweight mobile-authentic track card matching `alpha40_library.png`:
 * - Zero `ContextMenuArea` / `hoverable` / `Surface` wrappers during scroll -> silky smooth 120 FPS.
 * - `DropdownMenu` mounts ONLY when opened (via `⋮` button OR right-click!).
 * - Active playing row morphs into a FULL PILL (`32.dp`) with circular playing EQ badge and `primary` `⋮` button!
 */
@Composable
fun TrackRowItem(
    index: Int,
    track: DesktopTrack,
    isPlaying: Boolean,
    playlists: List<DesktopPlaylist>,
    showAlbumColumn: Boolean = true,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToPlaylist: (String) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val cornerRadius by animateDpAsState(
        targetValue = if (isPlaying) 32.dp else 20.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "trackRowRadius"
    )
    val bg by animateColorAsState(
        targetValue = if (isPlaying) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.80f)
        },
        animationSpec = tween(200),
        label = "trackRowBg"
    )
    val shape = RoundedCornerShape(cornerRadius)
    val titleColor = if (isPlaying) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val subColor = if (isPlaying) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg)
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(track.id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            menuExpanded = true
                        }
                    }
                }
            }
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isPlaying) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.GraphicEq,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            ArtworkImage(
                artPath = track.artPath,
                contentDescription = track.title,
                shape = RoundedCornerShape(14.dp),
                iconSize = 20.dp,
                decodeSizePx = 112,
                modifier = Modifier.size(48.dp)
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isPlaying) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (showAlbumColumn && track.album.isNotBlank()) {
                    "${track.artist} · ${track.album}"
                } else {
                    track.artist
                },
                style = MaterialTheme.typography.bodySmall,
                color = subColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val badgeBg = when {
            track.isHiRes -> MaterialTheme.colorScheme.tertiaryContainer
            isPlaying -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f)
            else -> MaterialTheme.colorScheme.surfaceContainerHighest
        }
        Text(
            track.qualityBadge,
            style = MaterialTheme.typography.labelSmall,
            color = if (track.isHiRes) MaterialTheme.colorScheme.onTertiaryContainer else subColor,
            maxLines = 1,
            modifier = Modifier
                .clip(CircleShape)
                .background(badgeBg)
                .padding(horizontal = 9.dp, vertical = 4.dp)
        )
        Text(
            formatDurationMs(track.durationMs),
            style = MaterialTheme.typography.bodySmall,
            color = subColor,
            maxLines = 1
        )
        if (track.isFavorite) {
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Rounded.Favorite,
                    "Избранное",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Box {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable { menuExpanded = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.MoreVert,
                    "Меню",
                    tint = if (isPlaying) MaterialTheme.colorScheme.onPrimary else titleColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (menuExpanded) {
                DropdownMenu(expanded = true, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Играть") }, leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) }, onClick = { onClick(); menuExpanded = false })
                    DropdownMenuItem(text = { Text("Играть следующим") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) }, onClick = { onPlayNext(); menuExpanded = false })
                    DropdownMenuItem(text = { Text("Добавить в очередь") }, leadingIcon = { Icon(Icons.Rounded.Add, null) }, onClick = { onAddToQueue(); menuExpanded = false })
                    DropdownMenuItem(
                        text = { Text(if (track.isFavorite) "Убрать из избранного" else "В избранное") },
                        leadingIcon = { Icon(if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null) },
                        onClick = { onToggleFavorite(); menuExpanded = false }
                    )
                    if (playlists.isNotEmpty()) {
                        HorizontalDivider()
                        playlists.forEach { pl ->
                            DropdownMenuItem(
                                text = { Text("В «${pl.name}»") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                                onClick = { onAddToPlaylist(pl.id); menuExpanded = false }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumsGridContent(
    albums: List<DesktopAlbum>,
    bottomInset: Dp,
    onOpenAlbum: (String) -> Unit
) {
    val gridState = rememberLazyGridState()
    Box(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(172.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = bottomInset, end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(albums, key = { it.key }) { alb ->
                AlbumGridCard(album = alb, onClick = { onOpenAlbum(alb.key) })
            }
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(gridState),
            style = desktopScrollbarStyle(),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(top = 16.dp, bottom = bottomInset)
        )
    }
}

@Composable
private fun AlbumGridCard(album: DesktopAlbum, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (hovered) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(12.dp)) {
            ArtworkImage(
                album.artPath,
                album.name,
                shape = RoundedCornerShape(16.dp),
                iconSize = 40.dp,
                decodeSizePx = 320,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f)
            )
            Spacer(Modifier.height(10.dp))
            Text(album.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${album.artist} · ${album.trackCount} тр.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ArtistsGridContent(
    artists: List<DesktopArtist>,
    bottomInset: Dp,
    onOpenArtist: (String) -> Unit
) {
    val gridState = rememberLazyGridState()
    Box(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(164.dp),
            contentPadding = PaddingValues(top = 16.dp, bottom = bottomInset, end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(artists, key = { it.name }) { artist ->
                ArtistGridCard(artist = artist, onClick = { onOpenArtist(artist.name) })
            }
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(gridState),
            style = desktopScrollbarStyle(),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(top = 16.dp, bottom = bottomInset)
        )
    }
}

@Composable
private fun ArtistGridCard(artist: DesktopArtist, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (hovered) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ArtworkImage(artist.artPath, artist.name, shape = CircleShape, iconSize = 36.dp, decodeSizePx = 240, modifier = Modifier.size(112.dp))
            Spacer(Modifier.height(10.dp))
            Text(artist.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${artist.trackCount} тр. · ${artist.albumCount} альб.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun AlbumDetailView(
    album: DesktopAlbum,
    tracks: List<DesktopTrack>,
    currentTrackId: String?,
    playlists: List<DesktopPlaylist>,
    bottomInset: Dp = 20.dp,
    onBack: () -> Unit,
    onPlayTrack: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onPlayQueue: (List<DesktopTrack>, Boolean) -> Unit,
    onToggleFavorite: (DesktopTrack) -> Unit,
    onAddToQueue: (DesktopTrack) -> Unit,
    onPlayNext: (DesktopTrack) -> Unit,
    onAddToPlaylist: (String, String) -> Unit,
    onOpenArtist: (String) -> Unit
) {
    val listState = rememberLazyListState()
    val badge = tracks.firstOrNull()?.qualityBadge

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 28.dp, top = 12.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onBack)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, modifier = Modifier.size(18.dp))
                        Text("Назад в библиотеку", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        ArtworkImage(
                            album.artPath,
                            album.name,
                            shape = RoundedCornerShape(22.dp),
                            iconSize = 54.dp,
                            decodeSizePx = 420,
                            modifier = Modifier.size(164.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text("АЛЬБОМ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                album.name,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    album.artist,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable { onOpenArtist(album.artist) }
                                )
                                Text(
                                    "· ${if (album.year > 0) "${album.year} · " else ""}${album.trackCount} тр. · ${formatDurationMs(album.totalDurationMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!badge.isNullOrBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer) {
                                    Text(
                                        badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { onPlayQueue(tracks, false) },
                                    enabled = tracks.isNotEmpty(),
                                    shape = CircleShape,
                                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Слушать")
                                }
                                FilledTonalButton(
                                    onClick = { onPlayQueue(tracks.shuffled(), true) },
                                    enabled = tracks.isNotEmpty(),
                                    shape = CircleShape,
                                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                                ) {
                                    Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Перемешать")
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            itemsIndexed(tracks, key = { _, t -> "alb_${t.id}" }) { idx, track ->
                TrackRowItem(
                    index = if (track.trackNumber > 0) track.trackNumber else idx + 1,
                    track = track,
                    isPlaying = track.id == currentTrackId,
                    playlists = playlists,
                    showAlbumColumn = false,
                    onClick = { onPlayTrack(track, tracks) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToPlaylist = { pid -> onAddToPlaylist(pid, track.id) }
                )
            }
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(listState),
            style = desktopScrollbarStyle(),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 4.dp, bottom = bottomInset)
        )
    }
}

@Composable
fun ArtistDetailView(
    artist: DesktopArtist,
    albums: List<DesktopAlbum>,
    tracks: List<DesktopTrack>,
    currentTrackId: String?,
    playlists: List<DesktopPlaylist>,
    bottomInset: Dp = 20.dp,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onPlayTrack: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onPlayQueue: (List<DesktopTrack>, Boolean) -> Unit,
    onToggleFavorite: (DesktopTrack) -> Unit,
    onAddToQueue: (DesktopTrack) -> Unit,
    onPlayNext: (DesktopTrack) -> Unit,
    onAddToPlaylist: (String, String) -> Unit
) {
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 28.dp, top = 12.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onBack)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, modifier = Modifier.size(18.dp))
                        Text("Назад в библиотеку", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    ArtworkImage(
                        artist.artPath,
                        artist.name,
                        shape = CircleShape,
                        iconSize = 48.dp,
                        decodeSizePx = 320,
                        modifier = Modifier.size(132.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text("АРТИСТ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(artist.name, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
                        Text(
                            "${artist.trackCount} треков · ${artist.albumCount} альбомов",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onPlayQueue(tracks, false) },
                                shape = CircleShape,
                                modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Слушать")
                            }
                            FilledTonalButton(
                                onClick = { onPlayQueue(tracks.shuffled(), true) },
                                shape = CircleShape,
                                modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                            ) {
                                Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Перемешать")
                            }
                        }
                    }
                }
            }
            if (albums.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("Альбомы", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(albums, key = { it.key }) { alb ->
                            AlbumOrTrackMiniCard(
                                artPath = alb.artPath,
                                title = alb.name,
                                subtitle = if (alb.year > 0) "${alb.year}" else "${alb.trackCount} тр.",
                                onClick = { onOpenAlbum(alb.key) }
                            )
                        }
                    }
                }
            }
            item {
                Spacer(Modifier.height(4.dp))
                Text("Треки", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            itemsIndexed(tracks, key = { _, t -> "art_${t.id}" }) { idx, track ->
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
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(listState),
            style = desktopScrollbarStyle(),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 4.dp, bottom = bottomInset)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    query: String,
    tracks: List<DesktopTrack>,
    albums: List<DesktopAlbum>,
    artists: List<DesktopArtist>,
    playlists: List<DesktopPlaylist>,
    currentTrackId: String?,
    bottomInset: Dp = 20.dp,
    onQueryChange: (String) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onPlayTrack: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onToggleFavorite: (DesktopTrack) -> Unit,
    onAddToQueue: (DesktopTrack) -> Unit,
    onPlayNext: (DesktopTrack) -> Unit,
    onAddToPlaylist: (String, String) -> Unit
) {
    val q = query.trim()
    val matchedTracks = remember(tracks, q) {
        if (q.isEmpty()) emptyList()
        else tracks.filter {
            it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true)
        }
    }
    val matchedAlbums = remember(albums, q) {
        if (q.isEmpty()) emptyList()
        else albums.filter { it.name.contains(q, true) || it.artist.contains(q, true) }
    }
    val matchedArtists = remember(artists, q) {
        if (q.isEmpty()) emptyList()
        else artists.filter { it.name.contains(q, true) }
    }
    val listState = rememberLazyListState()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 28.dp, top = 16.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Поиск", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            }
            if (q.isEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Введите название трека, альбома или артиста в строке сверху (Ctrl+K).",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (artists.isNotEmpty()) {
                            Text("Быстрый переход", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                artists.take(10).forEach { artist ->
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable { onQueryChange(artist.name) }
                                    ) {
                                        Text(
                                            artist.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (matchedTracks.isEmpty() && matchedAlbums.isEmpty() && matchedArtists.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(44.dp))
                        Text("Ничего не найдено по запросу «$q»", style = MaterialTheme.typography.titleMedium)
                    }
                }
            } else {
                if (matchedArtists.isNotEmpty()) {
                    item {
                        Text("Артисты (${matchedArtists.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(matchedArtists, key = { it.name }) { a ->
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .width(136.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable { onOpenArtist(a.name) }
                                ) {
                                    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        ArtworkImage(a.artPath, a.name, shape = CircleShape, decodeSizePx = 180, modifier = Modifier.size(84.dp))
                                        Spacer(Modifier.height(8.dp))
                                        Text(a.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
                if (matchedAlbums.isNotEmpty()) {
                    item {
                        Text("Альбомы (${matchedAlbums.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(matchedAlbums, key = { it.key }) { alb ->
                                AlbumOrTrackMiniCard(
                                    artPath = alb.artPath,
                                    title = alb.name,
                                    subtitle = alb.artist,
                                    onClick = { onOpenAlbum(alb.key) }
                                )
                            }
                        }
                    }
                }
                if (matchedTracks.isNotEmpty()) {
                    item {
                        Text("Треки (${matchedTracks.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    itemsIndexed(matchedTracks, key = { _, t -> "srch_${t.id}" }) { idx, track ->
                        TrackRowItem(
                            index = idx + 1,
                            track = track,
                            isPlaying = track.id == currentTrackId,
                            playlists = playlists,
                            onClick = { onPlayTrack(track, matchedTracks) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToPlaylist = { pid -> onAddToPlaylist(pid, track.id) }
                        )
                    }
                }
            }
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(listState),
            style = desktopScrollbarStyle(),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 4.dp, bottom = bottomInset)
        )
    }
}

@Composable
private fun PlaylistsContent(
    playlists: List<DesktopPlaylist>,
    tracks: List<DesktopTrack>,
    bottomInset: Dp,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onPlayTrack: (DesktopTrack, List<DesktopTrack>) -> Unit,
    onRemoveFromPlaylist: (String, Int) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }
    var selectedId by remember(playlists) { mutableStateOf(playlists.firstOrNull()?.id) }
    val selected = playlists.find { it.id == selectedId } ?: playlists.firstOrNull()

    Row(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = bottomInset), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(Modifier.width(240.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Плейлисты", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = { showCreate = true }, modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)) {
                    Icon(Icons.Rounded.Add, "Создать плейлист")
                }
            }
            Spacer(Modifier.height(10.dp))
            val plListState = rememberLazyListState()
            Box(Modifier.fillMaxSize()) {
                LazyColumn(state = plListState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        val active = pl.id == selected?.id
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .pointerHoverIcon(PointerIcon.Hand)
                                .clickable { selectedId = pl.id }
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
                VerticalScrollbar(
                    adapter = rememberScrollbarAdapter(plListState),
                    style = desktopScrollbarStyle(),
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                )
            }
        }
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.weight(1f).fillMaxSize()) {
            if (selected == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Создайте первый плейлист кнопкой «+»", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                val trackMap = tracks.associateBy { it.id }
                val plTracks = selected.trackIds.mapNotNull { trackMap[it] }
                val innerState = rememberLazyListState()
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(selected.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (plTracks.isNotEmpty()) {
                            Button(onClick = { onPlayTrack(plTracks.first(), plTracks) }, shape = CircleShape, modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)) {
                                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Играть")
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxSize()) {
                        LazyColumn(state = innerState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            itemsIndexed(plTracks) { idx, t ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .clickable { onPlayTrack(t, plTracks) }
                                        .padding(8.dp),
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
                        VerticalScrollbar(
                            adapter = rememberScrollbarAdapter(innerState),
                            style = desktopScrollbarStyle(),
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                        )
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
    history: List<PlayHistoryEntry>,
    bottomInset: Dp = 24.dp
) {
    val totalPlays = history.size
    val totalTimeMs = history.sumOf { it.durationPlayedMs }
    val topTracks = remember(tracks) { tracks.filter { it.playCount > 0 }.sortedByDescending { it.playCount }.take(10) }
    val listState = rememberLazyListState()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 28.dp, top = 20.dp, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Статистика", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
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
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            ArtworkImage(t.artPath, t.title, shape = RoundedCornerShape(10.dp), modifier = Modifier.size(42.dp))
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
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(listState),
            style = desktopScrollbarStyle(),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 4.dp, bottom = bottomInset)
        )
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier) {
        Column(Modifier.padding(18.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
