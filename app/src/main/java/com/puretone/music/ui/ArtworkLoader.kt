package com.puretone.music.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.Collections

data class CachedThumb(
    val imageBitmap: ImageBitmap,
    val aspectRatio: Float,
)

/**
 * Fast cached artwork loader that reads embedded picture frames FIRST (preserving true 16:9
 * YouTube Music thumbnails instead of MediaStore's pre-cropped 1:1 albumart cache), caches up
 * to 512 thumbnails + negative lookups, and throttles concurrent MediaMetadataRetriever calls
 * so fast library flings never drop frames.
 */
object ArtworkLoader {
    private const val THUMB_CACHE_SIZE = 512
    private val thumbCache = LruCache<Long, CachedThumb>(THUMB_CACHE_SIZE)
    private val missingThumbIds: MutableSet<Long> = Collections.synchronizedSet(HashSet())
    private val decodeSemaphore = Semaphore(4)

    fun getCachedThumb(trackId: Long): CachedThumb? = thumbCache.get(trackId)

    fun isKnownMissing(trackId: Long): Boolean = missingThumbIds.contains(trackId)

    suspend fun loadThumb(
        context: Context,
        trackId: Long,
        contentUri: Uri,
        albumArtUri: Uri,
        maxDim: Int = 160,
    ): CachedThumb? = withContext(Dispatchers.IO) {
        thumbCache.get(trackId)?.let { return@withContext it }
        if (missingThumbIds.contains(trackId)) return@withContext null

        decodeSemaphore.withPermit {
            thumbCache.get(trackId)?.let { return@withPermit it }
            if (missingThumbIds.contains(trackId)) return@withPermit null

            val bmp = decodeEmbeddedBitmap(context, contentUri, maxDim)
                ?: decodeUriBitmap(context, albumArtUri, maxDim)
            if (bmp == null) {
                missingThumbIds.add(trackId)
                return@withPermit null
            }

            val aspect = if (bmp.height > 0) (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.55f, 2.2f) else 1f
            val cached = CachedThumb(bmp.asImageBitmap(), aspect)
            thumbCache.put(trackId, cached)
            cached
        }
    }

    suspend fun loadFullArtwork(
        context: Context,
        contentUri: Uri,
        albumArtUri: Uri,
        maxDim: Int = 1024,
    ): Bitmap? = withContext(Dispatchers.IO) {
        decodeEmbeddedBitmap(context, contentUri, maxDim)
            ?: decodeUriBitmap(context, albumArtUri, maxDim)
    }

    private fun decodeEmbeddedBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val bytes = retriever.embeddedPicture ?: return null
            decodeSampledBytes(bytes, maxDim)
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrNull()

    private fun decodeUriBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val src = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val maxSide = maxOf(info.size.width, info.size.height)
                if (maxSide > maxDim) {
                    val sample = (maxSide / maxDim).coerceAtLeast(1)
                    decoder.setTargetSampleSize(sample)
                }
            }
        } else {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            decodeSampledBytes(bytes, maxDim)
        }
    }.getOrNull()

    private fun decodeSampledBytes(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var inSampleSize = 1
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        while ((maxSide / inSampleSize) > maxDim * 2) {
            inSampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
}
