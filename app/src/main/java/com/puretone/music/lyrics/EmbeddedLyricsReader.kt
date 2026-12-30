package com.puretone.music.lyrics

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Header-only embedded lyrics reader supporting:
 * - FLAC (Vorbis Comment block)
 * - OGG / OPUS (Vorbis/OpusTags comment header)
 * - MP3 (ID3v2.3 / ID3v2.4 USLT, SYLT, TXXX=LYRICS)
 * - MP4 / M4A (©lyr atom)
 * - Sibling `.lrc` sidecar file
 */
object EmbeddedLyricsReader {
    private val LYRIC_KEYS = setOf(
        "LYRICS",
        "SYNCEDLYRICS",
        "UNSYNCEDLYRICS",
        "LYRICS-ENG",
        "UNSYNCED LYRICS",
        "SYLT",
        "USLT",
    )

    private const val OGG_SCAN_LIMIT = 1024 * 1024
    private const val MAX_MOOV_BYTES = 16 * 1024 * 1024
    private const val MAX_ID3_BYTES = 4 * 1024 * 1024

    fun readEmbedded(context: Context, uri: Uri): String? = runCatching {
        val sniff = context.contentResolver.openInputStream(uri)?.use { readExactUpTo(it, 12) } ?: return null
        if (sniff.size < 4) return null

        when {
            sniff.size >= 4 && sniff[0] == 'f'.code.toByte() && sniff[1] == 'L'.code.toByte() &&
                sniff[2] == 'a'.code.toByte() && sniff[3] == 'C'.code.toByte() ->
                context.contentResolver.openInputStream(uri)?.use { readFlac(it) }

            sniff.size >= 4 && sniff[0] == 'O'.code.toByte() && sniff[1] == 'g'.code.toByte() &&
                sniff[2] == 'g'.code.toByte() && sniff[3] == 'S'.code.toByte() ->
                context.contentResolver.openInputStream(uri)?.use { readOgg(it) }

            sniff.size >= 3 && sniff[0] == 'I'.code.toByte() && sniff[1] == 'D'.code.toByte() &&
                sniff[2] == '3'.code.toByte() ->
                context.contentResolver.openInputStream(uri)?.use { readId3v2(it) }

            sniff.size >= 8 && String(sniff, 4, 4, StandardCharsets.US_ASCII) == "ftyp" ->
                readMp4(context, uri)

            else -> null
        }
    }.getOrNull()

    fun readSidecarLrc(filePath: String): String? = runCatching {
        if (filePath.isBlank()) return null
        val audioFile = File(filePath)
        val lrcFile = File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.lrc")
        if (lrcFile.exists() && lrcFile.canRead() && lrcFile.length() in 1..1_000_000) {
            lrcFile.readText(StandardCharsets.UTF_8)
        } else null
    }.getOrNull()

    private fun readFlac(stream: InputStream): String? {
        val magic = readExactUpTo(stream, 4)
        if (magic.size < 4) return null
        while (true) {
            val header = readExactUpTo(stream, 4)
            if (header.size < 4) return null
            val isLast = (header[0].toInt() and 0x80) != 0
            val blockType = header[0].toInt() and 0x7F
            val length = ((header[1].toInt() and 0xFF) shl 16) or
                ((header[2].toInt() and 0xFF) shl 8) or
                (header[3].toInt() and 0xFF)
            if (length < 0 || length > 16 * 1024 * 1024) return null

            if (blockType == 4) { // VORBIS_COMMENT
                val data = readExactUpTo(stream, length)
                return parseVorbisComment(data)
            } else {
                skipFully(stream, length.toLong())
            }
            if (isLast) return null
        }
    }

    private fun readOgg(stream: InputStream): String? {
        val bytes = readExactUpTo(stream, OGG_SCAN_LIMIT)
        val markers = listOf("OpusTags".toByteArray(StandardCharsets.US_ASCII), byteArrayOf(3) + "vorbis".toByteArray(StandardCharsets.US_ASCII))
        for (marker in markers) {
            val idx = indexOfBytes(bytes, marker)
            if (idx >= 0) {
                val start = idx + marker.size
                if (start < bytes.size) {
                    val slice = bytes.copyOfRange(start, bytes.size)
                    val found = parseVorbisComment(slice)
                    if (!found.isNullOrBlank()) return found
                }
            }
        }
        return null
    }

    private fun parseVorbisComment(data: ByteArray): String? {
        if (data.size < 8) return null
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val vendorLen = buf.int
        if (vendorLen < 0 || vendorLen > data.size - buf.position()) return null
        buf.position(buf.position() + vendorLen)
        if (buf.remaining() < 4) return null
        val count = buf.int.coerceIn(0, 10_000)

        var bestSynced: String? = null
        var bestPlain: String? = null

        repeat(count) {
            if (buf.remaining() < 4) return bestSynced ?: bestPlain
            val len = buf.int
            if (len < 0 || len > buf.remaining()) return bestSynced ?: bestPlain
            val entryBytes = ByteArray(len)
            buf.get(entryBytes)
            val entry = String(entryBytes, StandardCharsets.UTF_8)
            val eq = entry.indexOf('=')
            if (eq > 0) {
                val key = entry.substring(0, eq).trim().uppercase()
                val value = entry.substring(eq + 1).trim()
                if (key in LYRIC_KEYS && value.isNotEmpty()) {
                    if (value.contains('[') && value.contains(':')) {
                        if (bestSynced == null) bestSynced = value
                    } else {
                        if (bestPlain == null) bestPlain = value
                    }
                }
            }
        }
        return bestSynced ?: bestPlain
    }

    private fun readId3v2(stream: InputStream): String? {
        val header = readExactUpTo(stream, 10)
        if (header.size < 10) return null
        val majorVersion = header[3].toInt() and 0xFF
        val flags = header[5].toInt() and 0xFF
        val tagSize = syncSafeInt(header, 6).coerceAtMost(MAX_ID3_BYTES)
        if (tagSize <= 0) return null
        val body = readExactUpTo(stream, tagSize)
        var pos = 0

        // Skip extended header if present
        if ((flags and 0x40) != 0 && body.size >= 4) {
            val extSize = if (majorVersion == 4) syncSafeInt(body, 0) else bigEndianInt(body, 0)
            pos += extSize
        }

        var bestSynced: String? = null
        var bestPlain: String? = null

        while (pos + 10 <= body.size) {
            val frameId = String(body, pos, 4, StandardCharsets.US_ASCII)
            if (frameId[0].code == 0) break
            val frameSize = if (majorVersion == 4) syncSafeInt(body, pos + 4) else bigEndianInt(body, pos + 4)
            pos += 10
            if (frameSize <= 0 || pos + frameSize > body.size) break
            val frameData = body.copyOfRange(pos, pos + frameSize)
            pos += frameSize

            when (frameId) {
                "USLT" -> {
                    val text = decodeUsltFrame(frameData)
                    if (!text.isNullOrBlank()) {
                        if (text.contains('[') && text.contains(':')) {
                            if (bestSynced == null) bestSynced = text
                        } else if (bestPlain == null) {
                            bestPlain = text
                        }
                    }
                }
                "SYLT" -> {
                    val lrc = decodeSyltFrame(frameData)
                    if (!lrc.isNullOrBlank()) {
                        bestSynced = lrc
                    }
                }
                "TXXX" -> {
                    val pair = decodeTxxxFrame(frameData)
                    if (pair != null && pair.first.uppercase() in LYRIC_KEYS && pair.second.isNotBlank()) {
                        if (pair.second.contains('[') && pair.second.contains(':')) {
                            if (bestSynced == null) bestSynced = pair.second
                        } else if (bestPlain == null) {
                            bestPlain = pair.second
                        }
                    }
                }
            }
        }
        return bestSynced ?: bestPlain
    }

    private fun decodeUsltFrame(data: ByteArray): String? {
        if (data.size < 5) return null
        val enc = data[0].toInt() and 0xFF
        val charset = id3Charset(enc)
        val descStart = 4 // skip encoding (1) + language (3)
        val sepIndex = findNullTerminator(data, descStart, enc)
        val textStart = if (sepIndex < 0) descStart else sepIndex + if (enc == 1 || enc == 2) 2 else 1
        if (textStart >= data.size) return null
        return String(data, textStart, data.size - textStart, charset).trim('\u0000', ' ', '\n')
    }

    private fun decodeSyltFrame(data: ByteArray): String? {
        if (data.size < 7) return null
        val enc = data[0].toInt() and 0xFF
        val timestampFormat = data[4].toInt() and 0xFF // 2 = ms
        if (timestampFormat != 2) return null
        val charset = id3Charset(enc)
        var pos = 6 // encoding(1) + lang(3) + tsFormat(1) + contentType(1)
        val descEnd = findNullTerminator(data, pos, enc)
        if (descEnd < 0) return null
        pos = descEnd + if (enc == 1 || enc == 2) 2 else 1

        val sb = StringBuilder()
        while (pos < data.size) {
            val textEnd = findNullTerminator(data, pos, enc)
            if (textEnd < 0 || textEnd + (if (enc == 1 || enc == 2) 2 else 1) + 4 > data.size) break
            val lineText = String(data, pos, textEnd - pos, charset).replace("\n", " ").trim()
            pos = textEnd + if (enc == 1 || enc == 2) 2 else 1
            val tsMs = bigEndianInt(data, pos).toLong() and 0xFFFFFFFFL
            pos += 4
            if (lineText.isNotEmpty()) {
                val min = tsMs / 60_000L
                val sec = (tsMs % 60_000L) / 1000L
                val cs = (tsMs % 1000L) / 10L
                sb.append(String.format("[%02d:%02d.%02d]%s\n", min, sec, cs, lineText))
            }
        }
        return sb.toString().trim().ifEmpty { null }
    }

    private fun decodeTxxxFrame(data: ByteArray): Pair<String, String>? {
        if (data.size < 3) return null
        val enc = data[0].toInt() and 0xFF
        val charset = id3Charset(enc)
        val sep = findNullTerminator(data, 1, enc)
        if (sep < 0) return null
        val desc = String(data, 1, sep - 1, charset).trim()
        val valStart = sep + if (enc == 1 || enc == 2) 2 else 1
        if (valStart >= data.size) return null
        val value = String(data, valStart, data.size - valStart, charset).trim('\u0000', ' ')
        return desc to value
    }

    private fun readMp4(context: Context, uri: Uri): String? {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
        pfd.use {
            val channel = FileInputStream(it.fileDescriptor).channel
            val fileSize = channel.size()
            val header = ByteBuffer.allocate(8)
            var offset = 0L
            while (offset + 8 <= fileSize) {
                header.clear()
                if (channel.read(header, offset) < 8) return null
                header.flip()
                var boxSize = header.int.toLong() and 0xFFFFFFFFL
                val boxType = ByteArray(4).also { arr -> header.get(arr) }.let { String(it, StandardCharsets.US_ASCII) }
                var dataOffset = offset + 8
                if (boxSize == 1L && offset + 16 <= fileSize) {
                    val ext = ByteBuffer.allocate(8)
                    channel.read(ext, offset + 8)
                    ext.flip()
                    boxSize = ext.long
                    dataOffset = offset + 16
                } else if (boxSize == 0L) {
                    boxSize = fileSize - offset
                }
                if (boxSize < 8) return null

                if (boxType == "moov") {
                    val moovLen = (boxSize - (dataOffset - offset)).coerceAtMost(MAX_MOOV_BYTES.toLong()).toInt()
                    val buf = ByteBuffer.allocate(moovLen)
                    channel.read(buf, dataOffset)
                    return findMp4LyricsBox(buf.array(), 0, buf.position())
                }
                offset += boxSize
            }
        }
        return null
    }

    private fun findMp4LyricsBox(data: ByteArray, start: Int, end: Int): String? {
        var pos = start
        while (pos + 8 <= end) {
            val size = bigEndianInt(data, pos)
            if (size < 8 || pos + size > end) return null
            val type = String(data, pos + 4, 4, StandardCharsets.ISO_8859_1)
            when (type) {
                "udta", "ilst" -> {
                    findMp4LyricsBox(data, pos + 8, pos + size)?.let { return it }
                }
                "meta" -> {
                    if (pos + 12 < pos + size) {
                        findMp4LyricsBox(data, pos + 12, pos + size)?.let { return it }
                    }
                }
                "\u00A9lyr" -> {
                    if (pos + 16 < pos + size) {
                        // Expect child 'data' box: size(4) + 'data'(4) + type(4) + locale(4) + text
                        val dataSize = bigEndianInt(data, pos + 8)
                        val dataType = String(data, pos + 12, 4, StandardCharsets.ISO_8859_1)
                        if (dataType == "data" && dataSize > 16 && pos + 8 + dataSize <= pos + size) {
                            return String(data, pos + 24, dataSize - 16, StandardCharsets.UTF_8).trim()
                        }
                    }
                }
            }
            pos += size
        }
        return null
    }

    private fun id3Charset(enc: Int): Charset = when (enc) {
        1 -> StandardCharsets.UTF_16
        2 -> StandardCharsets.UTF_16BE
        3 -> StandardCharsets.UTF_8
        else -> StandardCharsets.ISO_8859_1
    }

    private fun findNullTerminator(data: ByteArray, start: Int, enc: Int): Int {
        return if (enc == 1 || enc == 2) {
            var i = start
            while (i + 1 < data.size) {
                if (data[i].toInt() == 0 && data[i + 1].toInt() == 0) return i
                i += 2
            }
            -1
        } else {
            for (i in start until data.size) {
                if (data[i].toInt() == 0) return i
            }
            -1
        }
    }

    private fun syncSafeInt(b: ByteArray, offset: Int): Int =
        ((b[offset].toInt() and 0x7F) shl 21) or
            ((b[offset + 1].toInt() and 0x7F) shl 14) or
            ((b[offset + 2].toInt() and 0x7F) shl 7) or
            (b[offset + 3].toInt() and 0x7F)

    private fun bigEndianInt(b: ByteArray, offset: Int): Int =
        ((b[offset].toInt() and 0xFF) shl 24) or
            ((b[offset + 1].toInt() and 0xFF) shl 16) or
            ((b[offset + 2].toInt() and 0xFF) shl 8) or
            (b[offset + 3].toInt() and 0xFF)

    private fun readExactUpTo(stream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val n = stream.read(out, total, maxBytes - total)
            if (n <= 0) break
            total += n
        }
        return if (total == maxBytes) out else out.copyOf(total)
    }

    private fun skipFully(stream: InputStream, bytes: Long) {
        var remaining = bytes
        while (remaining > 0) {
            val skipped = stream.skip(remaining)
            if (skipped <= 0) {
                if (stream.read() == -1) return
                remaining -= 1
            } else {
                remaining -= skipped
            }
        }
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty() || haystack.size < needle.size) return -1
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
