package com.puretone.music.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.puretone.music.R
import com.puretone.music.data.model.Album
import com.puretone.music.data.model.Artist
import com.puretone.music.data.model.Playlist
import com.puretone.music.data.model.Track
import com.puretone.music.data.prefs.CoverAspectMode
import com.puretone.music.ui.ArtworkLoader
import com.puretone.music.ui.CachedThumb
import com.puretone.music.ui.LocalPureToneHaptics
import com.puretone.music.ui.MainViewModel
import com.puretone.music.ui.player.formatTime
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScaffold(
    viewModel: MainViewModel,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    val tracks by viewModel.tracks.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val searchOpen by viewModel.searchOpen.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    var selectedAlbumId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedArtistName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedPlaylistId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var trackForPlaylist by remember { mutableStateOf<Track?>(null) }

    val selectedAlbum: Album? = remember(albums, selectedAlbumId) {
        selectedAlbumId?.let { id -> albums.firstOrNull { it.id == id } }
    }
    val selectedArtist: Artist? = remember(artists, selectedArtistName) {
        selectedArtistName?.let { name -> artists.firstOrNull { it.name == name } }
    }
    val selectedPlaylist: Playlist? = remember(playlists, selectedPlaylistId) {
        selectedPlaylistId?.let { id -> playlists.firstOrNull { it.id == id } }
    }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    val tracksById = remember(tracks) { tracks.associateBy { it.id } }

    val filteredTracks = remember(tracks, searchQuery) {
        if (searchQuery.isBlank()) tracks
        else tracks.filter {
            it.title.contains(searchQuery, true) ||
                it.artist.contains(searchQuery, true) ||
                it.album.contains(searchQuery, true)
        }
    }

    val preserveAspect = settings.coverAspectMode == CoverAspectMode.ORIGINAL_FIT

    val navItems = listOf(
        Triple(0, R.string.nav_songs, Icons.Rounded.LibraryMusic),
        Triple(1, R.string.nav_albums, Icons.Rounded.Album),
        Triple(2, R.string.nav_artists, Icons.Rounded.Person),
        Triple(3, R.string.nav_playlists, Icons.AutoMirrored.Rounded.PlaylistPlay),
    )

    val clearSelection = {
        selectedAlbumId = null
        selectedArtistName = null
        selectedPlaylistId = null
    }

    val hasDetailSelection = selectedAlbumId != null || selectedArtistName != null || selectedPlaylistId != null
    BackHandler(enabled = searchOpen || hasDetailSelection) {
        haptics.tap()
        if (searchOpen) {
            keyboardController?.hide()
            viewModel.setSearchOpen(false)
        } else {
            clearSelection()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        val topBar: @Composable () -> Unit = {
            if (searchOpen) {
                TopAppBar(
                    title = {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = viewModel::setSearchQuery,
                            placeholder = { Text(stringResource(R.string.search_hint)) },
                            singleLine = true,
                            modifier = Modifier
                                .widthIn(max = 520.dp)
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                    },
                    actions = {
                        IconButton(onClick = {
                            haptics.tap()
                            keyboardController?.hide()
                            viewModel.setSearchOpen(false)
                        }) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.action_close))
                        }
                    },
                )
            } else {
                TopAppBar(
                    title = {
                        Text(
                            text = when {
                                selectedAlbum != null -> selectedAlbum.title
                                selectedArtist != null -> selectedArtist.name
                                selectedPlaylist != null -> selectedPlaylist.name
                                else -> stringResource(R.string.app_name)
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        if (selectedAlbum != null || selectedArtist != null || selectedPlaylist != null) {
                            IconButton(onClick = { haptics.tap(); clearSelection() }) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.action_back))
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { haptics.click(); viewModel.runAudioProbe(autoApply = true) }) {
                            Icon(Icons.Rounded.Speed, stringResource(R.string.action_quick_probe))
                        }
                        IconButton(onClick = { haptics.tap(); viewModel.setSearchOpen(true) }) {
                            Icon(Icons.Rounded.Search, stringResource(R.string.action_search))
                        }
                        IconButton(onClick = { haptics.tap(); onOpenSettings() }) {
                            Icon(Icons.Rounded.Settings, stringResource(R.string.action_settings))
                        }
                    },
                )
            }
        }

        val fab: @Composable () -> Unit = {
            if (hasPermission && selectedTab == 0 && filteredTracks.isNotEmpty() &&
                selectedAlbum == null && selectedArtist == null && selectedPlaylist == null
            ) {
                FloatingActionButton(
                    onClick = {
                        haptics.click()
                        // Start shuffled playback minimized (do not auto-open fullscreen)
                        viewModel.playTracks(filteredTracks.shuffled(), 0)
                    },
                ) {
                    Icon(Icons.Rounded.Shuffle, stringResource(R.string.action_shuffle_play))
                }
            } else if (hasPermission && selectedTab == 3 && selectedPlaylist == null) {
                FloatingActionButton(onClick = { haptics.click(); showCreatePlaylist = true }) {
                    Icon(Icons.Rounded.Add, stringResource(R.string.action_new_playlist))
                }
            }
        }

        val bodyContent: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier = modifier.fillMaxSize()) {
                if (!hasPermission) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            Icons.Rounded.LibraryMusic,
                            null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            stringResource(R.string.permission_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.permission_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(max = 420.dp),
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { haptics.click(); onRequestPermission() }) {
                            Text(stringResource(R.string.action_allow_permission))
                        }
                    }
                    return@Box
                }

                val hPad = if (isWide) 24.dp else 16.dp
                PullToRefreshBox(
                    isRefreshing = isScanning,
                    onRefresh = { haptics.click(); viewModel.scanLibrary() },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    when {
                        selectedAlbum != null -> {
                            val albumId = selectedAlbum.id
                            val albumTracks = remember(tracks, albumId) {
                                tracks.filter { it.albumId == albumId }.sortedBy { it.trackNumber }
                            }
                            TrackListView(
                                tracks = albumTracks,
                                playingId = currentTrack?.id,
                                horizontalPadding = hPad,
                                preserveAspect = preserveAspect,
                                onPlay = { idx -> viewModel.playTracks(albumTracks, idx) },
                                onAddToPlaylist = { trackForPlaylist = it },
                            )
                        }
                        selectedArtist != null -> {
                            val artistName = selectedArtist.name
                            val artistTracks = remember(tracks, artistName) {
                                tracks.filter { it.artist == artistName }
                            }
                            TrackListView(
                                tracks = artistTracks,
                                playingId = currentTrack?.id,
                                horizontalPadding = hPad,
                                preserveAspect = preserveAspect,
                                onPlay = { idx -> viewModel.playTracks(artistTracks, idx) },
                                onAddToPlaylist = { trackForPlaylist = it },
                            )
                        }
                        selectedPlaylist != null -> {
                            val activePlId = selectedPlaylist.id
                            val plIds = selectedPlaylist.trackIds
                            val plTracks = remember(tracksById, plIds) {
                                plIds.mapNotNull { id -> tracksById[id] }
                            }
                            TrackListView(
                                tracks = plTracks,
                                playingId = currentTrack?.id,
                                horizontalPadding = hPad,
                                preserveAspect = preserveAspect,
                                onPlay = { idx -> viewModel.playTracks(plTracks, idx) },
                                onAddToPlaylist = { trackForPlaylist = it },
                                onRemoveFromPlaylist = { viewModel.removeTrackFromPlaylist(activePlId, it.id) },
                            )
                        }
                        selectedTab == 0 -> {
                            if (filteredTracks.isEmpty()) {
                                EmptyLibraryHint(
                                    stringResource(
                                        if (isScanning) R.string.empty_songs_scanning else R.string.empty_songs_none
                                    )
                                )
                            } else {
                                TrackListView(
                                    tracks = filteredTracks,
                                    playingId = currentTrack?.id,
                                    horizontalPadding = hPad,
                                    preserveAspect = preserveAspect,
                                    onPlay = { idx ->
                                        // Play minimized in bottom mini-bar without closing search or popping fullscreen
                                        viewModel.playTracks(filteredTracks, idx)
                                    },
                                    onAddToPlaylist = { trackForPlaylist = it },
                                )
                            }
                        }
                        selectedTab == 1 -> {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(if (isWide) 172.dp else 148.dp),
                                contentPadding = PaddingValues(horizontal = hPad, vertical = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp),
                            ) {
                                items(albums, key = { it.id }, contentType = { "album" }) { album ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { haptics.tap(); selectedAlbumId = album.id },
                                    ) {
                                        AsyncImage(
                                            model = album.albumArtUri,
                                            contentDescription = album.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            album.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            album.artist,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        selectedTab == 2 -> {
                            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp, horizontal = if (isWide) 8.dp else 0.dp)) {
                                itemsIndexed(artists, key = { _, a -> a.name }, contentType = { _, _ -> "artist" }) { _, artist ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { haptics.tap(); selectedArtistName = artist.name }
                                            .padding(horizontal = hPad, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AsyncImage(
                                            model = artist.representativeArtUri,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(24.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        Column {
                                            Text(artist.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                stringResource(R.string.artist_stats, artist.albumCount, artist.trackCount),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        selectedTab == 3 -> {
                            if (playlists.isEmpty()) {
                                EmptyLibraryHint(stringResource(R.string.empty_playlists))
                            } else {
                                LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                                    itemsIndexed(playlists, key = { _, p -> p.id }, contentType = { _, _ -> "playlist" }) { _, pl ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { haptics.tap(); selectedPlaylistId = pl.id }
                                                .padding(horizontal = hPad, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.PlaylistPlay,
                                                null,
                                                modifier = Modifier.size(32.dp),
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                            Spacer(Modifier.width(14.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(pl.name, fontWeight = FontWeight.SemiBold)
                                                Text(
                                                    stringResource(R.string.playlist_track_count, pl.trackIds.size),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(onClick = { haptics.tap(); viewModel.deletePlaylist(pl.id) }) {
                                                Icon(Icons.Rounded.Delete, stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        HorizontalDivider(modifier = Modifier.padding(horizontal = hPad))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                NavigationRail(
                    modifier = Modifier
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Spacer(Modifier.height(12.dp))
                    navItems.forEach { (idx, labelRes, icon) ->
                        NavigationRailItem(
                            selected = selectedTab == idx,
                            onClick = { haptics.tap(); selectedTab = idx; clearSelection() },
                            icon = { Icon(icon, null) },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
                VerticalDivider()
                Scaffold(
                    modifier = Modifier.weight(1f),
                    topBar = topBar,
                    floatingActionButton = fab,
                    bottomBar = {
                        currentTrack?.let { active ->
                            NowPlayingMiniBar(
                                track = active,
                                isPlaying = isPlaying,
                                preserveAspect = preserveAspect,
                                onOpen = onOpenNowPlaying,
                                onTogglePlay = viewModel::togglePlayPause,
                                onNext = viewModel::skipNext,
                            )
                        }
                    },
                ) { innerPadding ->
                    bodyContent(Modifier.padding(innerPadding))
                }
            }
        } else {
            Scaffold(
                topBar = topBar,
                floatingActionButton = fab,
                bottomBar = {
                    Column {
                        currentTrack?.let { active ->
                            NowPlayingMiniBar(
                                track = active,
                                isPlaying = isPlaying,
                                preserveAspect = preserveAspect,
                                onOpen = onOpenNowPlaying,
                                onTogglePlay = viewModel::togglePlayPause,
                                onNext = viewModel::skipNext,
                            )
                        }
                        NavigationBar {
                            navItems.forEach { (idx, labelRes, icon) ->
                                NavigationBarItem(
                                    selected = selectedTab == idx,
                                    onClick = { haptics.tap(); selectedTab = idx; clearSelection() },
                                    icon = { Icon(icon, null) },
                                    label = { Text(stringResource(labelRes)) },
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                bodyContent(Modifier.padding(innerPadding))
            }
        }
    }

    if (showCreatePlaylist) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text(stringResource(R.string.create_playlist_title)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.playlist_name_label)) },
                )
            },
            confirmButton = {
                TextButton(onClick = { haptics.click(); viewModel.createPlaylist(name); showCreatePlaylist = false }) {
                    Text(stringResource(R.string.action_create))
                }
            },
            dismissButton = {
                TextButton(onClick = { haptics.tap(); showCreatePlaylist = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    trackForPlaylist?.let { target ->
        AlertDialog(
            onDismissRequest = { trackForPlaylist = null },
            title = { Text(stringResource(R.string.action_add_to_playlist)) },
            text = {
                if (playlists.isEmpty()) {
                    Text(stringResource(R.string.playlist_add_empty))
                } else {
                    Column {
                        playlists.forEach { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptics.tap()
                                        viewModel.addTrackToPlaylist(pl.id, target.id)
                                        trackForPlaylist = null
                                    }
                                    .padding(vertical = 12.dp),
                            ) {
                                Text(pl.name, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { haptics.tap(); trackForPlaylist = null }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}

@Composable
private fun TrackListView(
    tracks: List<Track>,
    playingId: Long?,
    horizontalPadding: Dp,
    preserveAspect: Boolean,
    onPlay: (Int) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onRemoveFromPlaylist: ((Track) -> Unit)? = null,
) {
    val haptics = LocalPureToneHaptics.current
    LazyColumn(contentPadding = PaddingValues(bottom = 84.dp)) {
        itemsIndexed(
            items = tracks,
            key = { _, t -> t.id },
            contentType = { _, _ -> "track" },
        ) { idx, track ->
            val isPlaying = track.id == playingId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { haptics.tap(); onPlay(idx) }
                    .padding(horizontal = horizontalPadding, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackThumbnail(
                    track = track,
                    height = 48.dp,
                    preserveAspect = preserveAspect,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        track.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Normal,
                        color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "${track.artist} · ${formatTime(track.durationMs)}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (onRemoveFromPlaylist != null) {
                    IconButton(onClick = { haptics.tap(); onRemoveFromPlaylist(track) }) {
                        Icon(
                            Icons.Rounded.RemoveCircleOutline,
                            stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    IconButton(onClick = { haptics.tap(); onAddToPlaylist(track) }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.PlaylistAdd,
                            stringResource(R.string.action_add_to_playlist),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Lightweight LRU-cached thumbnail that reads embedded picture frames first so 16:9 YouTube
 * thumbnails display cleanly uncropped in the song list and mini-player without scroll jank.
 */
@Composable
fun TrackThumbnail(
    track: Track,
    height: Dp,
    preserveAspect: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var thumb by remember(track.id) { mutableStateOf<CachedThumb?>(ArtworkLoader.getCachedThumb(track.id)) }

    LaunchedEffect(track.id) {
        if (thumb == null && !ArtworkLoader.isKnownMissing(track.id)) {
            // Brief 18ms debounce so rows flying past during a fast fling cancel before opening MediaMetadataRetriever
            delay(18L)
            thumb = ArtworkLoader.loadThumb(context, track.id, track.contentUri, track.albumArtUri, maxDim = 160)
        }
    }

    val isWideArt = preserveAspect && (thumb?.aspectRatio ?: 1f) > 1.25f
    val width = if (isWideArt) (height * (thumb?.aspectRatio ?: 1.77f)).coerceAtMost(height * 1.78f) else height

    Box(
        modifier = modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = thumb
        if (loaded != null) {
            Image(
                bitmap = loaded.imageBitmap,
                contentDescription = null,
                contentScale = if (preserveAspect) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun NowPlayingMiniBar(
    track: Track,
    isPlaying: Boolean,
    preserveAspect: Boolean,
    onOpen: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
) {
    val haptics = LocalPureToneHaptics.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { haptics.tap(); onOpen() },
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrackThumbnail(
                track = track,
                height = 48.dp,
                preserveAspect = preserveAspect,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(
                    track.artist,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { haptics.click(); onTogglePlay() }) {
                Icon(
                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    stringResource(R.string.action_play_pause),
                )
            }
            IconButton(onClick = { haptics.tap(); onNext() }) {
                Icon(Icons.Rounded.SkipNext, stringResource(R.string.action_next))
            }
        }
    }
}

@Composable
private fun EmptyLibraryHint(text: String) {
    Box(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}
