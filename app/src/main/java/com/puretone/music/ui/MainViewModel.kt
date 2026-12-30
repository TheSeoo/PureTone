package com.puretone.music.ui

import android.app.Application
import android.content.ComponentName
import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.puretone.music.PureToneApp
import com.puretone.music.R
import com.puretone.music.audio.ActiveAudioRoute
import com.puretone.music.audio.AudioCapabilityProber
import com.puretone.music.audio.AudioProbeReport
import com.puretone.music.audio.AudioSpecInspector
import com.puretone.music.audio.PlaybackService
import com.puretone.music.audio.resolveEffectiveBackend
import com.puretone.music.data.model.Album
import com.puretone.music.data.model.Artist
import com.puretone.music.data.model.AudioFolder
import com.puretone.music.data.model.AudioSpec
import com.puretone.music.data.model.Playlist
import com.puretone.music.data.model.Track
import com.puretone.music.data.prefs.AppSettings
import com.puretone.music.data.prefs.AudioOutputBackend
import com.puretone.music.data.prefs.LyricsSourceMode
import com.puretone.music.data.repository.FolderFilter
import com.puretone.music.lyrics.EmbedResult
import com.puretone.music.lyrics.EmbeddedLyricsWriter
import com.puretone.music.lyrics.LrcLibResponse
import com.puretone.music.lyrics.LyricsSource
import com.puretone.music.lyrics.ParsedLyrics
import com.puretone.music.lyrics.SuperLyricBridge
import com.puretone.music.lyrics.SuperLyricStatus
import com.puretone.music.lyrics.YouTubeCaptionCandidate
import com.puretone.music.ui.player.ArtworkColorExtractor
import com.puretone.music.ui.player.PlayerPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PureToneApp
    val settingsRepo = app.settingsRepository
    private val libraryRepo = app.libraryRepository
    private val lyricsRepo = app.lyricsRepository
    val usbAudioManager = app.usbAudioManager

    val settings: StateFlow<AppSettings> = settingsRepo.settings.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppSettings(),
    )

    val activeRoute: StateFlow<ActiveAudioRoute> = app.audioRouteMonitor.activeRoute

    val effectiveBackend: StateFlow<AudioOutputBackend> = combine(
        settings,
        activeRoute,
    ) { s, route ->
        resolveEffectiveBackend(s, route.type)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AudioOutputBackend.FLOAT_PCM)

    val isScanning: StateFlow<Boolean> = libraryRepo.isScanning

    val tracks: StateFlow<List<Track>> = combine(
        libraryRepo.allRawTracks,
        settings,
    ) { raw, s ->
        libraryRepo.filteredTracks(raw, s)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albums: StateFlow<List<Album>> = tracks.map { libraryRepo.buildAlbums(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artists: StateFlow<List<Artist>> = tracks.map { libraryRepo.buildArtists(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<Playlist>> = libraryRepo.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allFolders: StateFlow<List<AudioFolder>> = combine(
        libraryRepo.allRawTracks,
        settings,
    ) { raw, s ->
        libraryRepo.buildFolders(raw, s.excludedFolders)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentTrack = MutableStateFlow<Track?>(null)
    val currentTrack: StateFlow<Track?> = _currentTrack.asStateFlow()

    private val _queue = MutableStateFlow<List<Track>>(emptyList())
    val queue: StateFlow<List<Track>> = _queue.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _currentSpec = MutableStateFlow<AudioSpec?>(null)
    val currentSpec: StateFlow<AudioSpec?> = _currentSpec.asStateFlow()

    private val _lyrics = MutableStateFlow(
        ParsedLyrics(emptyList(), isSynced = false, isWordSynced = false, source = LyricsSource.NONE)
    )
    val lyrics: StateFlow<ParsedLyrics> = _lyrics.asStateFlow()

    private val _isLoadingLyrics = MutableStateFlow(false)
    val isLoadingLyrics: StateFlow<Boolean> = _isLoadingLyrics.asStateFlow()

    private val _playerPalette = MutableStateFlow(ArtworkColorExtractor.defaultDarkPalette())
    val playerPalette: StateFlow<PlayerPalette> = _playerPalette.asStateFlow()

    private val _probeReport = MutableStateFlow<AudioProbeReport?>(null)
    val probeReport: StateFlow<AudioProbeReport?> = _probeReport.asStateFlow()

    private val _sleepTimerEndMs = MutableStateFlow<Long?>(null)
    val sleepTimerEndMs: StateFlow<Long?> = _sleepTimerEndMs.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _artworkAspectRatio = MutableStateFlow(1f)
    val artworkAspectRatio: StateFlow<Float> = _artworkAspectRatio.asStateFlow()

    private val _currentArtworkBitmap = MutableStateFlow<Bitmap?>(null)
    val currentArtworkBitmap: StateFlow<Bitmap?> = _currentArtworkBitmap.asStateFlow()

    private val _searchOpen = MutableStateFlow(false)
    val searchOpen: StateFlow<Boolean> = _searchOpen.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _pendingWriteConsent = MutableStateFlow<IntentSender?>(null)
    val pendingWriteConsent: StateFlow<IntentSender?> = _pendingWriteConsent.asStateFlow()

    val superLyricStatus: StateFlow<SuperLyricStatus> = SuperLyricBridge.status

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var lastBitmap: Bitmap? = null
    private var sleepTimerJob: Job? = null
    private var progressJob: Job? = null
    private var trackMetaJob: Job? = null

    init {
        connectMediaController()
        startProgressLoop()
        SuperLyricBridge.refreshAvailability()
        viewModelScope.launch {
            settings.map { it.enableSuperLyric }.distinctUntilChanged().collect { enabled ->
                if (!enabled) {
                    SuperLyricBridge.clear()
                } else {
                    syncSuperLyric(_currentTrack.value, _lyrics.value)
                }
            }
        }
        viewModelScope.launch {
            settings.map { it.lyricsSourceMode }.distinctUntilChanged().collect { mode ->
                val activeTrack = _currentTrack.value ?: return@collect
                _isLoadingLyrics.value = true
                val parsed = lyricsRepo.loadLyrics(activeTrack, settings.value.enableLrcLibFallback, mode)
                _lyrics.value = parsed
                _isLoadingLyrics.value = false
                syncSuperLyric(activeTrack, parsed)
            }
        }
        viewModelScope.launch {
            settings.map { it.monochromeCoverMode }.collect { mode ->
                val bmp = lastBitmap
                if (bmp != null) {
                    _playerPalette.value = withContext(Dispatchers.Default) {
                        ArtworkColorExtractor.extract(bmp, mode)
                    }
                }
            }
        }
    }

    private fun connectMediaController() {
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching { future.get() }.getOrNull()?.let { mc ->
                controller = mc
                mc.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _isPlaying.value = isPlaying
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val id = mediaItem?.mediaId?.toLongOrNull() ?: return
                        val track = _queue.value.firstOrNull { it.id == id }
                            ?: libraryRepo.allRawTracks.value.firstOrNull { it.id == id }
                            ?: mediaItemToFallbackTrack(mediaItem, id)
                        if (track != null) {
                            onTrackChanged(track, preservePosition = false)
                        }
                    }

                    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                        _shuffleEnabled.value = shuffleModeEnabled
                    }

                    override fun onRepeatModeChanged(repeatMode: Int) {
                        _repeatMode.value = repeatMode
                    }
                })
                _isPlaying.value = mc.isPlaying
                _shuffleEnabled.value = mc.shuffleModeEnabled
                _repeatMode.value = mc.repeatMode
                restorePlaybackStateFromController(mc)
            }
        }, app.mainExecutor)
    }

    private fun restorePlaybackStateFromController(mc: MediaController) {
        if (mc.mediaItemCount <= 0) return
        val rawById = libraryRepo.allRawTracks.value.associateBy { it.id }
        val restoredQueue = (0 until mc.mediaItemCount).mapNotNull { idx ->
            val item = mc.getMediaItemAt(idx)
            val id = item.mediaId.toLongOrNull() ?: return@mapNotNull null
            rawById[id] ?: mediaItemToFallbackTrack(item, id)
        }
        if (restoredQueue.isNotEmpty()) {
            _queue.value = restoredQueue
        }
        val activeItem = mc.currentMediaItem ?: return
        val activeId = activeItem.mediaId.toLongOrNull() ?: return
        val activeTrack = rawById[activeId]
            ?: restoredQueue.firstOrNull { it.id == activeId }
            ?: mediaItemToFallbackTrack(activeItem, activeId)
            ?: return

        val currentLoaded = _currentTrack.value
        if (currentLoaded == null || currentLoaded.id != activeTrack.id || currentLoaded.filePath.isBlank() && activeTrack.filePath.isNotBlank()) {
            onTrackChanged(activeTrack, preservePosition = true)
            _positionMs.value = mc.currentPosition.coerceAtLeast(0L)
            if (mc.duration > 0L) _durationMs.value = mc.duration
        }
    }

    private fun mediaItemToFallbackTrack(item: MediaItem, id: Long): Track? {
        val uri = item.localConfiguration?.uri ?: Uri.parse("content://media/external/audio/media/$id")
        val meta = item.mediaMetadata
        return Track(
            id = id,
            contentUri = uri,
            filePath = "",
            folderPath = "/Music",
            title = meta.title?.toString()?.takeIf { it.isNotBlank() } ?: app.getString(R.string.unknown_title),
            artist = meta.artist?.toString()?.takeIf { it.isNotBlank() } ?: app.getString(R.string.unknown_artist),
            album = meta.albumTitle?.toString()?.takeIf { it.isNotBlank() } ?: app.getString(R.string.unknown_album),
            albumId = 0L,
            albumArtUri = meta.artworkUri ?: Uri.EMPTY,
            durationMs = 0L,
            trackNumber = 0,
            year = 0,
            mimeType = "audio/*",
            sizeBytes = 0L,
            dateAdded = 0L,
        )
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (true) {
                val mc = controller
                if (mc != null) {
                    _positionMs.value = mc.currentPosition.coerceAtLeast(0L)
                    if (mc.duration > 0L) _durationMs.value = mc.duration
                }
                delay(if (_isPlaying.value) 33L else 400L)
            }
        }
    }

    private var hasInitializedLibrary = false

    fun loadLibraryOnStartup() {
        if (hasInitializedLibrary) return
        hasInitializedLibrary = true
        viewModelScope.launch {
            val cachedCount = libraryRepo.loadCachedTracks()
            val doneBefore = settingsRepo.settings.first().hasCompletedInitialScan
            // Remember the cached song list; only auto-scan on very first launch before any scan has completed
            if (!doneBefore && cachedCount == 0) {
                libraryRepo.scanMediaStore()
                settingsRepo.update { it.copy(hasCompletedInitialScan = true) }
            }
            // Refresh any active background session track with full cached metadata (filePath, sizeBytes, duration)
            controller?.let { restorePlaybackStateFromController(it) }
        }
    }

    fun scanLibrary() {
        viewModelScope.launch {
            libraryRepo.scanMediaStore()
            settingsRepo.update { it.copy(hasCompletedInitialScan = true) }
        }
    }

    fun playTracks(list: List<Track>, startIndex: Int) {
        if (list.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, list.lastIndex)
        _queue.value = list
        val mc = controller ?: return
        val items = list.map { t ->
            MediaItem.Builder()
                .setMediaId(t.id.toString())
                .setUri(t.contentUri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(t.title)
                        .setArtist(t.artist)
                        .setAlbumTitle(t.album)
                        .setArtworkUri(t.albumArtUri)
                        .build()
                )
                .build()
        }
        mc.setMediaItems(items, safeIndex, 0L)
        mc.prepare()
        mc.play()
        onTrackChanged(list[safeIndex])
    }

    private fun onTrackChanged(track: Track, preservePosition: Boolean = false) {
        _currentTrack.value = track
        if (track.durationMs > 0L) _durationMs.value = track.durationMs
        if (!preservePosition) _positionMs.value = 0L
        trackMetaJob?.cancel()
        trackMetaJob = viewModelScope.launch {
            // 1. Audio spec inspection
            launch {
                val spec = withContext(Dispatchers.IO) {
                    AudioSpecInspector.inspect(
                        app,
                        track.contentUri,
                        track.filePath,
                        track.mimeType,
                        track.sizeBytes,
                        track.durationMs,
                    )
                }
                _currentSpec.value = spec
            }
            // 2. Full uncropped artwork (embedded picture first for 16:9 YouTube covers!) & color extraction
            launch {
                val bmp = ArtworkLoader.loadFullArtwork(app, track.contentUri, track.albumArtUri, maxDim = 1024)
                lastBitmap = bmp
                _currentArtworkBitmap.value = bmp
                _artworkAspectRatio.value = if (bmp != null && bmp.height > 0) {
                    (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.55f, 2.2f)
                } else 1f
                val mode = settings.value.monochromeCoverMode
                _playerPalette.value = withContext(Dispatchers.Default) {
                    ArtworkColorExtractor.extract(bmp, mode)
                }
            }
            // 3. Lyrics respecting user source mode (Auto / Embedded Only / LRCLIB Preferred)
            launch {
                _isLoadingLyrics.value = true
                val allowOnline = settings.value.enableLrcLibFallback
                val sourceMode = settings.value.lyricsSourceMode
                val parsed = lyricsRepo.loadLyrics(track, allowOnline, sourceMode)
                _lyrics.value = parsed
                _isLoadingLyrics.value = false
                syncSuperLyric(track, parsed)
            }
        }
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    fun skipNext() {
        controller?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3000L) mc.seekTo(0L) else mc.seekToPreviousMediaItem()
    }

    fun seekTo(posMs: Long) {
        controller?.seekTo(posMs.coerceAtLeast(0L))
        _positionMs.value = posMs.coerceAtLeast(0L)
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        mc.shuffleModeEnabled = !mc.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        mc.repeatMode = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setSleepTimerMinutes(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _sleepTimerEndMs.value = null
            return
        }
        val end = System.currentTimeMillis() + minutes * 60_000L
        _sleepTimerEndMs.value = end
        sleepTimerJob = viewModelScope.launch {
            delay(minutes * 60_000L)
            controller?.pause()
            _sleepTimerEndMs.value = null
        }
    }

    // Lyrics controls
    suspend fun searchLrcLib(query: String): List<LrcLibResponse> = lyricsRepo.searchOnline(query)

    suspend fun searchYouTubeCaptions(queryOrUrl: String): List<YouTubeCaptionCandidate> =
        lyricsRepo.searchYouTubeCaptions(queryOrUrl)

    fun applyYouTubeCaption(candidate: YouTubeCaptionCandidate) {
        val track = _currentTrack.value ?: return
        viewModelScope.launch {
            _isLoadingLyrics.value = true
            val parsed = lyricsRepo.fetchAndSaveYouTubeCaption(track, candidate)
            if (parsed != null) {
                _lyrics.value = parsed
                syncSuperLyric(track, parsed)
            }
            _isLoadingLyrics.value = false
        }
    }

    fun embedCurrentLyrics() {
        val track = _currentTrack.value ?: return
        val raw = _lyrics.value.rawText.trim()
        if (raw.isEmpty()) {
            showBanner(app.getString(R.string.banner_embed_no_lyrics))
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                EmbeddedLyricsWriter.embedForTrack(app, track, raw)
            }
            when (result) {
                is EmbedResult.EmbeddedInFlac -> {
                    val refreshed = lyricsRepo.promoteLocalLyricsAfterEmbed(track, _lyrics.value.offsetMs)
                    _lyrics.value = refreshed
                    syncSuperLyric(track, refreshed)
                    showBanner(app.getString(R.string.banner_embed_flac_success))
                }
                is EmbedResult.SavedSidecarLrc -> {
                    val refreshed = lyricsRepo.promoteLocalLyricsAfterEmbed(track, _lyrics.value.offsetMs)
                    _lyrics.value = refreshed
                    syncSuperLyric(track, refreshed)
                    showBanner(app.getString(R.string.banner_embed_lrc_fallback))
                }
                is EmbedResult.NeedsWriteConsent -> _pendingWriteConsent.value = result.intentSender
                is EmbedResult.Error -> showBanner(app.getString(R.string.banner_embed_failed, result.message))
            }
        }
    }

    fun onWritePermissionResult(granted: Boolean) {
        _pendingWriteConsent.value = null
        if (granted) embedCurrentLyrics()
    }

    fun applyManualLyrics(result: LrcLibResponse) {
        val track = _currentTrack.value ?: return
        viewModelScope.launch {
            val parsed = lyricsRepo.saveManualSelection(track, result)
            _lyrics.value = parsed
            syncSuperLyric(track, parsed)
        }
    }

    fun adjustLyricsOffset(deltaMs: Long) {
        val track = _currentTrack.value ?: return
        val newOffset = (_lyrics.value.offsetMs + deltaMs).coerceIn(-15_000L, 15_000L)
        val updated = _lyrics.value.copy(offsetMs = newOffset)
        _lyrics.value = updated
        viewModelScope.launch {
            lyricsRepo.updateOffset(track, newOffset)
            syncSuperLyric(track, updated)
        }
    }

    fun resetLyricsOffset() {
        val track = _currentTrack.value ?: return
        val updated = _lyrics.value.copy(offsetMs = 0L)
        _lyrics.value = updated
        viewModelScope.launch {
            lyricsRepo.updateOffset(track, 0L)
            syncSuperLyric(track, updated)
        }
    }

    private fun syncSuperLyric(track: Track?, parsed: ParsedLyrics) {
        if (!settings.value.enableSuperLyric || track == null || !parsed.isSynced || parsed.lines.isEmpty()) {
            SuperLyricBridge.clear()
            return
        }
        val durationMs = _durationMs.value.takeIf { it > 0L } ?: track.durationMs
        viewModelScope.launch {
            SuperLyricBridge.publish(track, parsed, durationMs)
        }
    }

    fun setSearchOpen(open: Boolean) {
        _searchOpen.value = open
        if (!open) _searchQuery.value = ""
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setLyricsSourceMode(mode: LyricsSourceMode) {
        updateSettings { it.copy(lyricsSourceMode = mode) }
    }

    fun clearLyricsCache() {
        viewModelScope.launch {
            lyricsRepo.clearCache()
            showBanner(app.getString(R.string.banner_lyrics_cache_cleared))
        }
    }

    // Audio capability probe & auto-apply
    fun runAudioProbe(autoApply: Boolean) {
        viewModelScope.launch {
            val report = withContext(Dispatchers.Default) {
                AudioCapabilityProber.probe(app, usbAudioManager)
            }
            _probeReport.value = report
            if (autoApply) {
                AudioCapabilityProber.applyRecommended(settingsRepo, report.recommended)
                showBanner(app.getString(R.string.banner_probe_applied))
            } else {
                showBanner(app.getString(R.string.banner_probe_done))
            }
        }
    }

    // Excluded folders
    fun toggleFolderExcluded(path: String) {
        val norm = FolderFilter.normalizePath(path)
        viewModelScope.launch {
            settingsRepo.update { s ->
                val next = s.excludedFolders.toMutableSet()
                if (next.any { FolderFilter.normalizePath(it).equals(norm, ignoreCase = true) }) {
                    next.removeAll { FolderFilter.normalizePath(it).equals(norm, ignoreCase = true) }
                } else {
                    next.add(norm)
                }
                s.copy(excludedFolders = next)
            }
        }
    }

    fun excludeCommonNonMusicFolders() {
        viewModelScope.launch {
            val detected = libraryRepo.allRawTracks.value
                .map { it.folderPath }
                .distinct()
                .filter { FolderFilter.isLikelyNonMusicFolder(it) }
            settingsRepo.update { s ->
                s.copy(excludedFolders = s.excludedFolders + detected)
            }
            showBanner(
                if (detected.isEmpty()) app.getString(R.string.banner_no_non_music_folders)
                else app.getString(R.string.banner_excluded_non_music_count, detected.size)
            )
        }
    }

    // Playlists CRUD
    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { libraryRepo.createPlaylist(name) }
    }

    fun renamePlaylist(id: Long, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { libraryRepo.renamePlaylist(id, name) }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch { libraryRepo.deletePlaylist(id) }
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            libraryRepo.addTrackToPlaylist(playlistId, trackId)
            showBanner(app.getString(R.string.banner_added_to_playlist))
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch { libraryRepo.removeTrackFromPlaylist(playlistId, trackId) }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepo.update(transform) }
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    override fun onCleared() {
        progressJob?.cancel()
        sleepTimerJob?.cancel()
        trackMetaJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        super.onCleared()
    }
}
