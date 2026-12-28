package com.rawr.camera.ui.gallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import com.rawr.camera.renderer.library.DngLibrary
import com.rawr.camera.storage.CaptureFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Memory-budgeted LRU cache and progressive decoder for the built-in gallery viewer.
 * Previews are capped to <= 64 MB; filmstrip thumbs to <= 12 MB; region decoders
 * decode only the visible 1:1 viewport tiles on zoom so 50 MP JPEGs never OOM.
 */
internal object GalleryImageCache {
    private val maxHeap = Runtime.getRuntime().maxMemory().coerceAtLeast(64L * 1024L * 1024L)
    private val previewBudgetBytes = min(64L * 1024L * 1024L, maxHeap / 7L).toInt()
    private val thumbBudgetBytes = min(12L * 1024L * 1024L, maxHeap / 24L).toInt()

    private val previews = object : LruCache<String, Bitmap>(previewBudgetBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    private val thumbs = object : LruCache<String, Bitmap>(thumbBudgetBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    private val regionDecoders = ConcurrentHashMap<String, BitmapRegionDecoder>()
    private val regionMutex = Mutex()

    fun peekPreview(file: CaptureFile): Bitmap? = previews.get(previewKey(file))

    fun peekThumb(file: CaptureFile): Bitmap? = thumbs.get(thumbKey(file))

    suspend fun loadPreview(context: Context, file: CaptureFile, maxLongEdge: Int = 2200): Bitmap? {
        val key = previewKey(file)
        previews.get(key)?.takeIf { !it.isRecycled }?.let { return it }
        return withContext(Dispatchers.IO) {
            previews.get(key)?.takeIf { !it.isRecycled }?.let { return@withContext it }
            val decoded = decodePreview(context, file, maxLongEdge)
            if (decoded != null && !decoded.isRecycled) {
                previews.put(key, decoded)
            }
            decoded
        }
    }

    suspend fun loadThumb(context: Context, file: CaptureFile, sizePx: Int = 180): Bitmap? {
        val key = thumbKey(file)
        thumbs.get(key)?.takeIf { !it.isRecycled }?.let { return it }
        return withContext(Dispatchers.IO) {
            thumbs.get(key)?.takeIf { !it.isRecycled }?.let { return@withContext it }
            val decoded = decodePreview(context, file, sizePx)
            if (decoded != null && !decoded.isRecycled) {
                thumbs.put(key, decoded)
            }
            decoded
        }
    }

    /** Fast cropped tile decode using cached [BitmapRegionDecoder] (JPEG only). */
    suspend fun decodeRegion(context: Context, file: CaptureFile, cropRect: Rect, inSampleSize: Int = 1): Bitmap? {
        if (file.raw || cropRect.isEmpty) return null
        return withContext(Dispatchers.IO) {
            regionMutex.withLock {
                runCatching {
                    val key = file.uri.toString()
                    val decoder = regionDecoders[key] ?: openRegionDecoder(context, file.uri)?.also {
                        // Cap open region decoders to keep file descriptors bounded.
                        if (regionDecoders.size >= 3) {
                            val oldest = regionDecoders.keys.firstOrNull()
                            oldest?.let { regionDecoders.remove(it)?.recycle() }
                        }
                        regionDecoders[key] = it
                    } ?: return@runCatching null
                    val safe = Rect(cropRect)
                    if (!safe.intersect(0, 0, decoder.width, decoder.height)) return@runCatching null
                    val opts = BitmapFactory.Options().apply {
                        this.inSampleSize = inSampleSize.coerceAtLeast(1)
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    decoder.decodeRegion(safe, opts)
                }.getOrNull()
            }
        }
    }

    fun trim() {
        previews.trimToSize(previewBudgetBytes / 3)
        thumbs.trimToSize(thumbBudgetBytes / 2)
        regionDecoders.values.forEach { runCatching { it.recycle() } }
        regionDecoders.clear()
    }

    fun clear() {
        previews.evictAll()
        thumbs.evictAll()
        regionDecoders.values.forEach { runCatching { it.recycle() } }
        regionDecoders.clear()
    }

    private fun openRegionDecoder(context: Context, uri: Uri): BitmapRegionDecoder? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapRegionDecoder.newInstance(stream)
        }
    }.getOrNull()

    private suspend fun decodePreview(context: Context, file: CaptureFile, maxLongEdge: Int): Bitmap? = runCatching {
        val resolver = context.contentResolver
        if (file.raw) {
            val embedded = runCatching {
                resolver.openInputStream(file.uri)?.use { stream ->
                    val exif = ExifInterface(stream)
                    exif.thumbnailBitmap?.let { image -> rotateBitmap(image, exifOrientationDegrees(exif)) }
                }
            }.getOrNull()
            val minAcceptable = min(maxLongEdge, 1024)
            embedded?.takeIf { max(it.width, it.height) >= minAcceptable }
                ?: DngLibrary.get(context).thumbnail(file.uri, min(maxLongEdge, 1600))
                ?: embedded
        } else {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, file.uri)) { decoder, info, _ ->
                val size = info.size
                val ratio = min(1f, maxLongEdge.toFloat() / max(size.width, size.height).coerceAtLeast(1))
                decoder.setTargetSize(
                    max(1, (size.width * ratio).roundToInt()),
                    max(1, (size.height * ratio).roundToInt())
                )
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
    }.getOrNull()

    private fun exifOrientationDegrees(exif: ExifInterface): Float = when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
        6 -> 90f
        3 -> 180f
        8 -> 270f
        else -> 0f
    }

    private fun rotateBitmap(image: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return image
        return Bitmap.createBitmap(image, 0, 0, image.width, image.height, Matrix().apply { postRotate(degrees) }, true)
    }

    private fun previewKey(file: CaptureFile) = "${file.uri}@${file.bytes}"
    private fun thumbKey(file: CaptureFile) = "t:${file.uri}@${file.bytes}"
}
