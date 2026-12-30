package com.puretone.music.lyrics

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.os.Build
import android.provider.MediaStore
import com.puretone.music.data.model.Track
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

sealed class EmbedResult {
    data object EmbeddedInFlac : EmbedResult()
    data class SavedSidecarLrc(val path: String) : EmbedResult()
    data class NeedsWriteConsent(val intentSender: IntentSender) : EmbedResult()
    data class Error(val message: String) : EmbedResult()
}

/**
 * Safely embeds synced lyrics directly inside FLAC files (VORBIS_COMMENT `LYRICS` key)
 * while preserving all existing metadata blocks and 100% of audio frames bit-identically.
 * Falls back to writing a sibling UTF-8 `.lrc` file for non-FLAC containers.
 */
object EmbeddedLyricsWriter {
    private val LYRIC_KEYS_UPPER = setOf("LYRICS", "SYNCEDLYRICS", "UNSYNCEDLYRICS", "LYRICS-ENG")
    private const val MAX_IN_MEMORY_FLAC_BYTES = 180L * 1024L * 1024L

    fun embedForTrack(context: Context, track: Track, rawLrc: String): EmbedResult {
        if (rawLrc.isBlank()) return EmbedResult.Error("Empty lyrics")

        if (track.sizeBytes > MAX_IN_MEMORY_FLAC_BYTES) {
            return saveSidecarLrc(track, rawLrc)
        }

        val isFlac = runCatching {
            context.contentResolver.openInputStream(track.contentUri)?.use { stream ->
                val magic = ByteArray(4)
                stream.read(magic) == 4 && String(magic, StandardCharsets.US_ASCII) == "fLaC"
            } ?: false
        }.getOrDefault(false)

        if (!isFlac) {
            return saveSidecarLrc(track, rawLrc)
        }

        return try {
            val originalBytes = context.contentResolver.openInputStream(track.contentUri)?.use { it.readBytes() }
                ?: return EmbedResult.Error("Could not read file")
            val updatedBytes = embedIntoFlacBytes(originalBytes, rawLrc)

            context.contentResolver.openOutputStream(track.contentUri, "wt")?.use { out ->
                out.write(updatedBytes)
                out.flush()
            } ?: return EmbedResult.Error("Could not open file for writing")

            EmbedResult.EmbeddedInFlac
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pending = runCatching {
                    MediaStore.createWriteRequest(context.contentResolver, listOf(track.contentUri))
                }.getOrNull()
                if (pending != null) {
                    return EmbedResult.NeedsWriteConsent(pending.intentSender)
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                return EmbedResult.NeedsWriteConsent(e.userAction.actionIntent.intentSender)
            }
            // Fallback to sidecar .lrc if OS rejects direct modification
            saveSidecarLrc(track, rawLrc)
        } catch (t: Throwable) {
            EmbedResult.Error(t.message ?: t.javaClass.simpleName)
        }
    }

    private fun saveSidecarLrc(track: Track, rawLrc: String): EmbedResult {
        return runCatching {
            if (track.filePath.isBlank()) return@runCatching EmbedResult.Error("No file path")
            val audioFile = File(track.filePath)
            val lrcFile = File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.lrc")
            lrcFile.writeText(rawLrc, StandardCharsets.UTF_8)
            EmbedResult.SavedSidecarLrc(lrcFile.absolutePath)
        }.getOrElse {
            EmbedResult.Error(it.message ?: "Failed to save .lrc")
        }
    }

    /**
     * Pure JVM-testable FLAC metadata block rewriter.
     * Replaces/creates VORBIS_COMMENT with `LYRICS=<lyricsText>` and copies audio frames verbatim.
     */
    fun embedIntoFlacBytes(inputBytes: ByteArray, lyricsText: String): ByteArray {
        require(inputBytes.size >= 8) { "Invalid FLAC: too short" }
        require(
            inputBytes[0] == 'f'.code.toByte() &&
                inputBytes[1] == 'L'.code.toByte() &&
                inputBytes[2] == 'a'.code.toByte() &&
                inputBytes[3] == 'C'.code.toByte()
        ) { "Invalid FLAC magic header" }

        data class Block(val type: Int, val data: ByteArray)

        val blocks = mutableListOf<Block>()
        var offset = 4
        var foundLast = false

        while (!foundLast && offset + 4 <= inputBytes.size) {
            val b0 = inputBytes[offset].toInt() and 0xFF
            foundLast = (b0 and 0x80) != 0
            val blockType = b0 and 0x7F
            val length = ((inputBytes[offset + 1].toInt() and 0xFF) shl 16) or
                ((inputBytes[offset + 2].toInt() and 0xFF) shl 8) or
                (inputBytes[offset + 3].toInt() and 0xFF)
            offset += 4
            require(offset + length <= inputBytes.size) { "Corrupt FLAC metadata block length" }
            val blockData = inputBytes.copyOfRange(offset, offset + length)
            offset += length
            blocks += Block(blockType, blockData)
        }
        require(foundLast) { "FLAC missing last metadata block flag" }

        val audioFrameOffset = offset

        var replacedVorbis = false
        val newBlocks = blocks.map { block ->
            if (block.type == 4) {
                replacedVorbis = true
                Block(4, rewriteVorbisComment(block.data, lyricsText))
            } else {
                block
            }
        }.toMutableList()

        if (!replacedVorbis) {
            newBlocks += Block(4, rewriteVorbisComment(null, lyricsText))
        }

        val out = ByteArrayOutputStream(inputBytes.size + lyricsText.length + 128)
        out.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))

        newBlocks.forEachIndexed { idx, block ->
            val isLast = idx == newBlocks.lastIndex
            val len = block.data.size
            require(len <= 0xFFFFFF) { "Metadata block exceeds 24-bit FLAC limit" }
            val headerByte0 = (block.type and 0x7F) or (if (isLast) 0x80 else 0)
            out.write(headerByte0)
            out.write((len ushr 16) and 0xFF)
            out.write((len ushr 8) and 0xFF)
            out.write(len and 0xFF)
            out.write(block.data)
        }

        // Copy audio frames 100% bit-identically
        out.write(inputBytes, audioFrameOffset, inputBytes.size - audioFrameOffset)
        return out.toByteArray()
    }

    private fun rewriteVorbisComment(existing: ByteArray?, lyricsText: String): ByteArray {
        var vendor = "PureTone"
        val keptComments = mutableListOf<String>()

        if (existing != null && existing.size >= 8) {
            val buf = ByteBuffer.wrap(existing).order(ByteOrder.LITTLE_ENDIAN)
            val vendorLen = buf.int
            if (vendorLen in 0..(buf.remaining())) {
                val vendorBytes = ByteArray(vendorLen)
                buf.get(vendorBytes)
                vendor = String(vendorBytes, StandardCharsets.UTF_8)
                if (buf.remaining() >= 4) {
                    val count = buf.int.coerceIn(0, 10_000)
                    repeat(count) {
                        if (buf.remaining() >= 4) {
                            val len = buf.int
                            if (len in 0..buf.remaining()) {
                                val entryBytes = ByteArray(len)
                                buf.get(entryBytes)
                                val entry = String(entryBytes, StandardCharsets.UTF_8)
                                val eq = entry.indexOf('=')
                                val key = if (eq > 0) entry.substring(0, eq).trim().uppercase() else ""
                                if (key !in LYRIC_KEYS_UPPER) {
                                    keptComments += entry
                                }
                            }
                        }
                    }
                }
            }
        }

        keptComments += "LYRICS=$lyricsText"

        val vendorBytes = vendor.toByteArray(StandardCharsets.UTF_8)
        val commentBytesList = keptComments.map { it.toByteArray(StandardCharsets.UTF_8) }
        val totalSize = 4 + vendorBytes.size + 4 + commentBytesList.sumOf { 4 + it.size }
        val out = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(vendorBytes.size)
        out.put(vendorBytes)
        out.putInt(commentBytesList.size)
        for (cb in commentBytesList) {
            out.putInt(cb.size)
            out.put(cb)
        }
        return out.array()
    }
}
