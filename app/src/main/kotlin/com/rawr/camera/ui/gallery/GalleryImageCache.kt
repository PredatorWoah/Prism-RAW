package com.rawr.camera.ui.gallery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.util.Log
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
    private const val TAG = "PrismGallery"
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
    private val regionInfos = ConcurrentHashMap<String, RegionSourceInfo>()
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

    /** Authoritative unrotated JPEG dimensions and EXIF orientation for region tiling. */
    suspend fun regionSourceInfo(context: Context, file: CaptureFile): RegionSourceInfo? {
        if (file.raw) return null
        val key = file.uri.toString()
        regionInfos[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            regionMutex.withLock {
                regionInfos[key]?.let { return@withLock it }
                val decoder = getOrOpenRegionDecoderLocked(context, file.uri, key) ?: return@withLock null
                val rotation = runCatching {
                    context.contentResolver.openInputStream(file.uri)?.use { stream ->
                        GalleryRegionTransform.exifOrientationToDegrees(
                            ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
                        )
                    }
                }.getOrNull() ?: GalleryRegionTransform.normalizeRotation(file.rotation)
                RegionSourceInfo(decoder.width, decoder.height, rotation).also {
                    regionInfos[key] = it
                }
            }
        }
    }

    /**
     * Fast cropped tile decode using cached [BitmapRegionDecoder] (JPEG only).
     * [displayCropRect] is in EXIF-oriented display pixel coordinates; the returned tile
     * is rotated back to display orientation so it overlays ImageDecoder previews cleanly.
     */
    suspend fun decodeRegion(context: Context, file: CaptureFile, displayCropRect: Rect, inSampleSize: Int = 1): Bitmap? {
        if (file.raw || displayCropRect.isEmpty) return null
        return withContext(Dispatchers.IO) {
            regionMutex.withLock {
                runCatching {
                    val key = file.uri.toString()
                    val decoder = getOrOpenRegionDecoderLocked(context, file.uri, key) ?: return@runCatching null
                    val info = regionInfos[key] ?: run {
                        val rotation = runCatching {
                            context.contentResolver.openInputStream(file.uri)?.use { stream ->
                                GalleryRegionTransform.exifOrientationToDegrees(
                                    ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
                                )
                            }
                        }.getOrNull() ?: GalleryRegionTransform.normalizeRotation(file.rotation)
                        RegionSourceInfo(decoder.width, decoder.height, rotation).also {
                            regionInfos[key] = it
                        }
                    }
                    val safeRaw = GalleryRegionTransform.displayRectToRawRect(
                        displayCropRect,
                        decoder.width,
                        decoder.height,
                        info.rotationDegrees
                    )
                    if (safeRaw.isEmpty) return@runCatching null
                    val opts = BitmapFactory.Options().apply {
                        this.inSampleSize = inSampleSize.coerceAtLeast(1)
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val rawTile = decoder.decodeRegion(safeRaw, opts) ?: return@runCatching null
                    if (info.rotationDegrees == 0) {
                        rawTile
                    } else {
                        val rotated = rotateBitmap(rawTile, info.rotationDegrees.toFloat())
                        if (rotated !== rawTile) rawTile.recycle()
                        rotated
                    }
                }.onFailure {
                    Log.w(TAG, "decodeRegion failed for ${file.name}", it)
                }.getOrNull()
            }
        }
    }

    private fun getOrOpenRegionDecoderLocked(context: Context, uri: Uri, key: String): BitmapRegionDecoder? {
        regionDecoders[key]?.let { return it }
        return openRegionDecoder(context, uri)?.also {
            // Cap open region decoders to keep file descriptors bounded.
            if (regionDecoders.size >= 3) {
                val oldest = regionDecoders.keys.firstOrNull()
                oldest?.let { oldKey ->
                    regionDecoders.remove(oldKey)?.recycle()
                    regionInfos.remove(oldKey)
                }
            }
            regionDecoders[key] = it
        }
    }

    fun trim() {
        previews.trimToSize(previewBudgetBytes / 3)
        thumbs.trimToSize(thumbBudgetBytes / 2)
        regionDecoders.values.forEach { runCatching { it.recycle() } }
        regionDecoders.clear()
        regionInfos.clear()
    }

    fun clear() {
        previews.evictAll()
        thumbs.evictAll()
        regionDecoders.values.forEach { runCatching { it.recycle() } }
        regionDecoders.clear()
        regionInfos.clear()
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
            }.onFailure {
                Log.w(TAG, "Embedded EXIF thumbnail read failed for ${file.name}", it)
            }.getOrNull()
            val minAcceptable = min(maxLongEdge, 1024)
            embedded?.takeIf { max(it.width, it.height) >= minAcceptable }
                ?: DngLibrary.get(context).thumbnail(file.uri, min(maxLongEdge, 1600))
                ?: DngLibrary.get(context).thumbnail(file.uri, min(maxLongEdge, 1024))
                ?: embedded
        } else {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, file.uri)) { decoder, info, _ ->
                    val size = info.size
                    val ratio = min(1f, maxLongEdge.toFloat() / max(size.width, size.height).coerceAtLeast(1))
                    decoder.setTargetSize(
                        max(1, (size.width * ratio).roundToInt()),
                        max(1, (size.height * ratio).roundToInt())
                    )
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.onFailure {
                Log.w(TAG, "ImageDecoder failed for ${file.name}, falling back to BitmapFactory", it)
            }.getOrNull() ?: decodeJpegFallback(context, file.uri, maxLongEdge)
        }
    }.onFailure {
        Log.w(TAG, "decodePreview failed for ${file.name} (raw=${file.raw})", it)
    }.getOrNull()

    private fun decodeJpegFallback(context: Context, uri: Uri, maxLongEdge: Int): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        var sample = 1
        while (longest / (sample * 2) >= maxLongEdge) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val degrees = runCatching {
            resolver.openInputStream(uri)?.use { exifOrientationDegrees(ExifInterface(it)) } ?: 0f
        }.getOrDefault(0f)
        return rotateBitmap(decoded, degrees)
    }

    internal fun exifOrientationDegrees(exif: ExifInterface): Float =
        GalleryRegionTransform.exifOrientationToDegrees(
            exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
        ).toFloat()

    private fun rotateBitmap(image: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return image
        return Bitmap.createBitmap(image, 0, 0, image.width, image.height, Matrix().apply { postRotate(degrees) }, true)
    }

    private fun previewKey(file: CaptureFile) = "${file.uri}@${file.bytes}"
    private fun thumbKey(file: CaptureFile) = "t:${file.uri}@${file.bytes}"
}
