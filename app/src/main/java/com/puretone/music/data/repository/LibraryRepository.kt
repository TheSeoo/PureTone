package com.puretone.music.data.repository

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.puretone.music.R
import com.puretone.music.data.db.CachedTrackEntity
import com.puretone.music.data.db.PlaylistDao
import com.puretone.music.data.db.PlaylistEntity
import com.puretone.music.data.db.TrackCacheDao
import com.puretone.music.data.model.Album
import com.puretone.music.data.model.Artist
import com.puretone.music.data.model.AudioFolder
import com.puretone.music.data.model.Playlist
import com.puretone.music.data.model.Track
import com.puretone.music.data.prefs.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.io.File

object FolderFilter {
    private val NON_MUSIC_KEYWORDS = listOf(
        "recordings",
        "call",
        "callrecording",
        "voice",
        "alarms",
        "notifications",
        "ringtones",
        "whatsapp voice notes",
        "whatsapp audio",
        "kakaotalk",
        "audiobook",
        "telegram audio",
    )

    fun normalizePath(path: String): String {
        return path.trim()
            .replace('\\', '/')
            .trimEnd('/')
            .ifEmpty { "/" }
    }

    fun isExcluded(folderPath: String, excludedFolders: Set<String>): Boolean {
        if (excludedFolders.isEmpty()) return false
        val normalized = normalizePath(folderPath)
        return excludedFolders.any { raw ->
            val rule = normalizePath(raw)
            normalized.equals(rule, ignoreCase = true) ||
                normalized.startsWith("$rule/", ignoreCase = true)
        }
    }

    fun isLikelyNonMusicFolder(folderPath: String): Boolean {
        val lower = normalizePath(folderPath).lowercase()
        val lastSegment = lower.substringAfterLast('/')
        return NON_MUSIC_KEYWORDS.any { keyword ->
            lastSegment.contains(keyword) || lower.contains("/$keyword/") || lower.endsWith("/$keyword")
        }
    }
}

class LibraryRepository(
    private val context: Context,
    private val playlistDao: PlaylistDao,
    private val trackCacheDao: TrackCacheDao,
) {
    private val _allRawTracks = MutableStateFlow<List<Track>>(emptyList())
    val allRawTracks: StateFlow<List<Track>> = _allRawTracks.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    val playlists: Flow<List<Playlist>> = combine(
        playlistDao.observePlaylists(),
        playlistDao.observeAllCrossRefs(),
    ) { entities, refs ->
        val grouped = refs.groupBy { it.playlistId }
        entities.map { entity ->
            Playlist(
                id = entity.id,
                name = entity.name,
                trackIds = grouped[entity.id].orEmpty().sortedBy { it.position }.map { it.trackId },
                createdAt = entity.createdAt,
            )
        }
    }

    /**
     * Loads the remembered track list from Room without touching MediaStore.
     */
    suspend fun loadCachedTracks(): Int = withContext(Dispatchers.IO) {
        val entities = trackCacheDao.getAll()
        if (entities.isNotEmpty()) {
            _allRawTracks.value = entities.map { e ->
                Track(
                    id = e.id,
                    contentUri = Uri.parse(e.contentUri),
                    filePath = e.filePath,
                    folderPath = e.folderPath,
                    title = e.title,
                    artist = e.artist,
                    album = e.album,
                    albumId = e.albumId,
                    albumArtUri = Uri.parse(e.albumArtUri),
                    durationMs = e.durationMs,
                    trackNumber = e.trackNumber,
                    year = e.year,
                    mimeType = e.mimeType,
                    sizeBytes = e.sizeBytes,
                    dateAdded = e.dateAdded,
                )
            }
        }
        entities.size
    }

    suspend fun scanMediaStore() = withContext(Dispatchers.IO) {
        _isScanning.value = true
        try {
            val tracks = mutableListOf<Track>()
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }

            val projection = buildList {
                add(MediaStore.Audio.Media._ID)
                add(MediaStore.Audio.Media.TITLE)
                add(MediaStore.Audio.Media.ARTIST)
                add(MediaStore.Audio.Media.ALBUM)
                add(MediaStore.Audio.Media.ALBUM_ID)
                add(MediaStore.Audio.Media.DURATION)
                add(MediaStore.Audio.Media.TRACK)
                add(MediaStore.Audio.Media.YEAR)
                add(MediaStore.Audio.Media.MIME_TYPE)
                add(MediaStore.Audio.Media.SIZE)
                add(MediaStore.Audio.Media.DATE_ADDED)
                @Suppress("DEPRECATION")
                add(MediaStore.Audio.Media.DATA)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Audio.Media.RELATIVE_PATH)
                }
            }.toTypedArray()

            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.MIME_TYPE} LIKE 'audio/%'"
            val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1

                val artworkBase = Uri.parse("content://media/external/audio/albumart")

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val albumId = cursor.getLong(albumIdCol)
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val relPath = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                    val folderPath = when {
                        filePath.isNotBlank() -> FolderFilter.normalizePath(File(filePath).parent ?: "/")
                        relPath.isNotBlank() -> FolderFilter.normalizePath("/storage/emulated/0/$relPath")
                        else -> "/Music"
                    }
                    val rawTitle = cursor.getString(titleCol).orEmpty().trim()
                    val fallbackTitle = File(filePath).nameWithoutExtension.ifBlank { context.getString(R.string.unknown_title) }
                    val artist = cursor.getString(artistCol).orEmpty().trim()
                        .let { if (it.isBlank() || it == "<unknown>") context.getString(R.string.unknown_artist) else it }
                    val album = cursor.getString(albumCol).orEmpty().trim()
                        .let { if (it.isBlank() || it == "<unknown>") context.getString(R.string.unknown_album) else it }
                    val mime = cursor.getString(mimeCol).orEmpty()
                    val size = cursor.getLong(sizeCol)
                    val duration = cursor.getLong(durationCol).coerceAtLeast(0L)
                    if (size <= 0L) continue

                    tracks += Track(
                        id = id,
                        contentUri = contentUri,
                        filePath = filePath,
                        folderPath = folderPath,
                        title = rawTitle.ifBlank { fallbackTitle },
                        artist = artist,
                        album = album,
                        albumId = albumId,
                        albumArtUri = ContentUris.withAppendedId(artworkBase, albumId),
                        durationMs = duration,
                        trackNumber = cursor.getInt(trackCol),
                        year = cursor.getInt(yearCol),
                        mimeType = mime,
                        sizeBytes = size,
                        dateAdded = cursor.getLong(dateAddedCol),
                    )
                }
            }
            _allRawTracks.value = tracks
            trackCacheDao.replaceAll(
                tracks.map { t ->
                    CachedTrackEntity(
                        id = t.id,
                        contentUri = t.contentUri.toString(),
                        filePath = t.filePath,
                        folderPath = t.folderPath,
                        title = t.title,
                        artist = t.artist,
                        album = t.album,
                        albumId = t.albumId,
                        albumArtUri = t.albumArtUri.toString(),
                        durationMs = t.durationMs,
                        trackNumber = t.trackNumber,
                        year = t.year,
                        mimeType = t.mimeType,
                        sizeBytes = t.sizeBytes,
                        dateAdded = t.dateAdded,
                    )
                }
            )
        } finally {
            _isScanning.value = false
        }
    }

    fun filteredTracks(raw: List<Track>, settings: AppSettings): List<Track> {
        val minMs = settings.minTrackDurationSec * 1000L
        return raw.filter { track ->
            track.durationMs >= minMs && !FolderFilter.isExcluded(track.folderPath, settings.excludedFolders)
        }
    }

    fun buildFolders(raw: List<Track>, excluded: Set<String>): List<AudioFolder> {
        return raw.groupBy { it.folderPath }
            .map { (path, list) ->
                AudioFolder(
                    path = path,
                    displayName = path.removePrefix("/storage/emulated/0/").ifBlank { path },
                    trackCount = list.size,
                    isExcluded = FolderFilter.isExcluded(path, excluded),
                )
            }
            .sortedBy { it.displayName.lowercase() }
    }

    fun buildAlbums(tracks: List<Track>): List<Album> {
        return tracks.groupBy { it.albumId }
            .map { (albumId, list) ->
                val first = list.first()
                Album(
                    id = albumId,
                    title = first.album,
                    artist = first.artist,
                    albumArtUri = first.albumArtUri,
                    trackCount = list.size,
                    year = list.maxOfOrNull { it.year } ?: 0,
                )
            }
            .sortedBy { it.title.lowercase() }
    }

    fun buildArtists(tracks: List<Track>): List<Artist> {
        return tracks.groupBy { it.artist }
            .map { (name, list) ->
                Artist(
                    name = name,
                    albumCount = list.map { it.albumId }.distinct().size,
                    trackCount = list.size,
                    representativeArtUri = list.firstOrNull()?.albumArtUri,
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    suspend fun createPlaylist(name: String): Long =
        playlistDao.insertPlaylist(PlaylistEntity(name = name.trim()))

    suspend fun renamePlaylist(playlistId: Long, name: String) =
        playlistDao.renamePlaylist(playlistId, name.trim())

    suspend fun deletePlaylist(playlistId: Long) =
        playlistDao.deletePlaylistWithTracks(playlistId)

    suspend fun addTrackToPlaylist(playlistId: Long, trackId: Long) =
        playlistDao.addTrackToPlaylist(playlistId, trackId)

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) =
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
}
