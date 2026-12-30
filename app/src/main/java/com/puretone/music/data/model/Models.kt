package com.puretone.music.data.model

import android.net.Uri

data class Track(
    val id: Long,
    val contentUri: Uri,
    val filePath: String,
    val folderPath: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val albumArtUri: Uri,
    val durationMs: Long,
    val trackNumber: Int,
    val year: Int,
    val mimeType: String,
    val sizeBytes: Long,
    val dateAdded: Long,
)

data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val albumArtUri: Uri,
    val trackCount: Int,
    val year: Int,
)

data class Artist(
    val name: String,
    val albumCount: Int,
    val trackCount: Int,
    val representativeArtUri: Uri?,
)

data class Playlist(
    val id: Long,
    val name: String,
    val trackIds: List<Long>,
    val createdAt: Long,
)

data class AudioFolder(
    val path: String,
    val displayName: String,
    val trackCount: Int,
    val isExcluded: Boolean,
)

data class AudioSpec(
    val codec: String,
    val sampleRateHz: Int,
    val bitDepth: Int?,
    val channels: Int,
    val bitrateKbps: Int?,
    val isLossless: Boolean,
) {
    fun toBadgeString(): String {
        val parts = mutableListOf<String>()
        parts += codec.uppercase()
        if (bitDepth != null && bitDepth > 0) {
            parts += "${bitDepth}-bit"
        }
        if (sampleRateHz > 0) {
            val khz = if (sampleRateHz % 1000 == 0) {
                "${sampleRateHz / 1000} kHz"
            } else {
                String.format("%.1f kHz", sampleRateHz / 1000.0)
            }
            parts += khz
        }
        if (bitrateKbps != null && bitrateKbps > 0) {
            parts += "$bitrateKbps kbps"
        }
        return parts.joinToString(" · ")
    }
}
