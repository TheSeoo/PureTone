package com.puretone.music.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.puretone.music.data.model.AudioSpec
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

object AudioSpecInspector {

    fun inspect(
        context: Context,
        uri: Uri,
        filePath: String,
        mimeType: String,
        sizeBytes: Long,
        durationMs: Long,
    ): AudioSpec? {
        val fromHeader = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                readHeaderSpec(stream, sizeBytes, durationMs)
            }
        }.getOrNull()
        if (fromHeader != null) return fromHeader

        return runCatching {
            inspectViaExtractor(context, uri, mimeType, sizeBytes, durationMs)
        }.getOrNull()
    }

    /**
     * Pure JVM-testable header parser for FLAC (including ID3v2-prefixed FLACs and non-zero
     * leading metadata blocks) and RIFF/WAV (scanning past JUNK/bext/LIST chunks to find "fmt ").
     */
    internal fun readHeaderSpec(input: InputStream, sizeBytes: Long, durationMs: Long): AudioSpec? {
        val header = ByteArray(4096)
        var totalRead = 0
        while (totalRead < header.size) {
            val n = input.read(header, totalRead, header.size - totalRead)
            if (n <= 0) break
            totalRead += n
        }
        if (totalRead < 42) return null

        // Optional leading ID3v2 tag before fLaC magic (common in desktop rippers)
        var flacStart = 0
        if (header[0] == 'I'.code.toByte() &&
            header[1] == 'D'.code.toByte() &&
            header[2] == '3'.code.toByte() &&
            totalRead >= 14
        ) {
            val id3Size = ((header[6].toInt() and 0x7F) shl 21) or
                ((header[7].toInt() and 0x7F) shl 14) or
                ((header[8].toInt() and 0x7F) shl 7) or
                (header[9].toInt() and 0x7F)
            val candidate = 10 + id3Size
            if (candidate + 42 <= totalRead) {
                flacStart = candidate
            }
        }

        // FLAC STREAMINFO
        if (flacStart + 42 <= totalRead &&
            header[flacStart] == 'f'.code.toByte() &&
            header[flacStart + 1] == 'L'.code.toByte() &&
            header[flacStart + 2] == 'a'.code.toByte() &&
            header[flacStart + 3] == 'C'.code.toByte()
        ) {
            var pos = flacStart + 4
            var isLast = false
            while (!isLast && pos + 4 <= totalRead) {
                val b0 = header[pos].toInt() and 0xFF
                isLast = (b0 and 0x80) != 0
                val blockType = b0 and 0x7F
                val blockLen = ((header[pos + 1].toInt() and 0xFF) shl 16) or
                    ((header[pos + 2].toInt() and 0xFF) shl 8) or
                    (header[pos + 3].toInt() and 0xFF)
                pos += 4
                if (blockType == 0 && blockLen >= 18 && pos + 18 <= totalRead) {
                    val b10 = header[pos + 10].toInt() and 0xFF
                    val b11 = header[pos + 11].toInt() and 0xFF
                    val b12 = header[pos + 12].toInt() and 0xFF
                    val b13 = header[pos + 13].toInt() and 0xFF

                    val sampleRate = (b10 shl 12) or (b11 shl 4) or (b12 ushr 4)
                    val channels = ((b12 ushr 1) and 0x07) + 1
                    val bitDepth = (((b12 and 0x01) shl 4) or (b13 ushr 4)) + 1
                    val bitrateKbps = if (durationMs > 0 && sizeBytes > 0) {
                        ((sizeBytes * 8L) / durationMs).toInt()
                    } else null
                    return AudioSpec(
                        codec = "FLAC",
                        sampleRateHz = sampleRate,
                        bitDepth = bitDepth,
                        channels = channels,
                        bitrateKbps = bitrateKbps,
                        isLossless = true,
                    )
                }
                if (blockLen < 0 || pos + blockLen > totalRead) break
                pos += blockLen
            }
        }

        // WAV / RIFF: scan chunks dynamically to locate "fmt " past JUNK / bext / LIST headers
        if (header[0] == 'R'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() &&
            header[9] == 'A'.code.toByte() &&
            header[10] == 'V'.code.toByte() &&
            header[11] == 'E'.code.toByte()
        ) {
            var pos = 12
            while (pos + 8 <= totalRead) {
                val chunkId = String(header, pos, 4, StandardCharsets.US_ASCII)
                val chunkSize = ByteBuffer.wrap(header, pos + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val dataStart = pos + 8
                if (chunkSize < 0) break
                if (chunkId == "fmt " && chunkSize >= 16 && dataStart + 16 <= totalRead) {
                    val buf = ByteBuffer.wrap(header, dataStart, chunkSize.coerceAtMost(totalRead - dataStart))
                        .order(ByteOrder.LITTLE_ENDIAN)
                    val audioFormat = buf.short.toInt() and 0xFFFF
                    val channels = buf.short.toInt() and 0xFFFF
                    val sampleRate = buf.int
                    val byteRate = buf.int
                    buf.short // blockAlign
                    var bitDepth = buf.short.toInt() and 0xFFFF
                    var isFloat = audioFormat == 3
                    // WAVE_FORMAT_EXTENSIBLE (0xFFFE) stores validBitsPerSample + subFormat GUID
                    if (audioFormat == 0xFFFE && chunkSize >= 40 && dataStart + 40 <= totalRead) {
                        buf.short // cbSize
                        val validBits = buf.short.toInt() and 0xFFFF
                        if (validBits > 0) bitDepth = validBits
                        buf.int // channelMask
                        val subFormatTag = buf.short.toInt() and 0xFFFF
                        if (subFormatTag == 3) isFloat = true
                    }
                    val codecName = if (isFloat) "WAV Float" else "WAV"
                    return AudioSpec(
                        codec = codecName,
                        sampleRateHz = sampleRate,
                        bitDepth = if (bitDepth > 0) bitDepth else null,
                        channels = channels,
                        bitrateKbps = if (byteRate > 0) (byteRate * 8) / 1000 else null,
                        isLossless = true,
                    )
                }
                // RIFF chunks are word-aligned (padded to even byte boundary)
                val paddedSize = chunkSize + (chunkSize and 1)
                if (paddedSize < 0 || dataStart + paddedSize > totalRead) break
                pos = dataStart + paddedSize
            }
        }

        return null
    }

    private fun inspectViaExtractor(
        context: Context,
        uri: Uri,
        fallbackMime: String,
        sizeBytes: Long,
        durationMs: Long,
    ): AudioSpec? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (!mime.startsWith("audio/")) continue
                val sampleRate = format.getIntOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: 0
                val channels = format.getIntOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: 2
                var bitrate = format.getIntOrNull(MediaFormat.KEY_BIT_RATE)?.div(1000)
                if (bitrate == null && durationMs > 0 && sizeBytes > 0) {
                    bitrate = ((sizeBytes * 8L) / durationMs).toInt()
                }
                val pcmEncoding = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    format.getIntOrNull(MediaFormat.KEY_PCM_ENCODING)
                } else null
                val bitDepth = when (pcmEncoding) {
                    AudioFormat.ENCODING_PCM_8BIT -> 8
                    AudioFormat.ENCODING_PCM_16BIT -> 16
                    AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                    AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 32
                    else -> null
                }

                val codec = friendlyCodecName(mime.ifBlank { fallbackMime })
                val isLossless = codec in setOf("FLAC", "ALAC", "WAV", "AIFF", "APE", "WV", "DSD")
                return AudioSpec(
                    codec = codec,
                    sampleRateHz = sampleRate,
                    bitDepth = bitDepth,
                    channels = channels,
                    bitrateKbps = bitrate,
                    isLossless = isLossless,
                )
            }
        } finally {
            runCatching { extractor.release() }
        }

        // Last resort via MediaMetadataRetriever
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val br = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()?.div(1000)
            val sr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
            } else 0
            val codec = friendlyCodecName(fallbackMime)
            AudioSpec(
                codec = codec,
                sampleRateHz = sr,
                bitDepth = null,
                channels = 2,
                bitrateKbps = br,
                isLossless = codec in setOf("FLAC", "ALAC", "WAV", "AIFF", "APE", "WV", "DSD"),
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun MediaFormat.getIntOrNull(key: String): Int? =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrNull() else null

    fun friendlyCodecName(mime: String): String = when (mime.lowercase()) {
        "audio/flac" -> "FLAC"
        "audio/alac" -> "ALAC"
        "audio/wav", "audio/x-wav", "audio/wave", "audio/raw" -> "WAV"
        "audio/aiff", "audio/x-aiff" -> "AIFF"
        "audio/opus" -> "OPUS"
        "audio/ogg", "audio/vorbis" -> "OGG"
        "audio/mpeg", "audio/mp3" -> "MP3"
        "audio/mp4a-latm", "audio/aac", "audio/mp4" -> "AAC"
        "audio/x-ape", "audio/ape" -> "APE"
        "audio/x-wavpack" -> "WV"
        "audio/dsd", "audio/x-dsf", "audio/x-dff" -> "DSD"
        else -> mime.substringAfter('/').uppercase().ifBlank { "AUDIO" }
    }
}
