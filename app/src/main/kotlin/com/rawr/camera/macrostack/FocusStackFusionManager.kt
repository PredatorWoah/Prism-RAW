package com.rawr.camera.macrostack

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import androidx.core.graphics.createBitmap
import androidx.exifinterface.media.ExifInterface
import com.rawr.camera.macrostack.fusion.GrayImage
import com.rawr.camera.macrostack.fusion.Parallel
import com.rawr.camera.macrostack.fusion.RgbImage
import com.rawr.camera.macrostack.fusion.StackFusion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/** Live progress state for MacroStack shooting and on-device fusion. */
sealed interface FocusStackState {
    data object Idle : FocusStackState

    data class Shooting(val done: Int, val total: Int) : FocusStackState

    data class Fusing(
        val phase: StackFusion.Phase,
        val done: Int,
        val total: Int,
        val fraction: Float,
        val method: StackFusion.Method
    ) : FocusStackState

    data class Done(
        val uri: Uri,
        val width: Int,
        val height: Int,
        val frameCount: Int,
        val elapsedMs: Long
    ) : FocusStackState

    data class Error(val message: String) : FocusStackState
}

/**
 * Runs MacroStack's pure-Kotlin [StackFusion] engine in the background on a captured
 * focus-bracket sequence and publishes the stacked result to `DCIM/Camera`.
 *
 * Adapted from MacroStack (https://github.com/macrostackapp/macrostack, GPL-3.0).
 */
class FocusStackFusionManager(
    context: Context,
    private val onPublished: (Uri) -> Unit
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow<FocusStackState>(FocusStackState.Idle)
    val state: StateFlow<FocusStackState> = _state.asStateFlow()

    private val cancelled = AtomicBoolean(false)
    private var job: Job? = null

    fun setShooting(done: Int, total: Int) {
        _state.value = FocusStackState.Shooting(done, total)
    }

    fun setError(message: String) {
        _state.value = FocusStackState.Error(message)
    }

    fun clearStatus() {
        if (_state.value is FocusStackState.Done || _state.value is FocusStackState.Error) {
            _state.value = FocusStackState.Idle
        }
    }

    fun cancel() {
        cancelled.set(true)
        job?.cancel()
        if (_state.value !is FocusStackState.Done) {
            _state.value = FocusStackState.Idle
        }
    }

    fun enqueue(uris: List<Uri>, plan: FocusStackPlan) {
        if (uris.size < 2) {
            _state.value = FocusStackState.Error("Need at least 2 frames to stack")
            return
        }
        cancelled.set(false)
        job?.cancel()
        job = scope.launch {
            val startedMs = SystemClock.elapsedRealtime()
            val prefetcher = Executors.newSingleThreadExecutor()
            val parallel = Parallel(Runtime.getRuntime().availableProcessors().coerceIn(2, 6))
            try {
                val (rawW, rawH) = readBounds(uris.first())
                if (rawW <= 0 || rawH <= 0) {
                    _state.value = FocusStackState.Error("Unable to read bracket frame dimensions")
                    return@launch
                }
                val longEdge = max(rawW, rawH)
                val alignSample = computeSampleSize(longEdge, MAX_ALIGN_LONG_EDGE)

                val frames = uris.map { uri -> UriFrame(appContext, uri, alignSample, rawW, rawH) }
                val fusion = StackFusion(parallel, prefetcher)
                val listener = object : StackFusion.Listener {
                    override val isCancelled: Boolean get() = cancelled.get()
                    override fun onProgress(phase: StackFusion.Phase, done: Int, total: Int) {
                        val safeTotal = total.coerceAtLeast(1)
                        val f = done.toFloat() / safeTotal
                        val measuring = if (plan.method == StackFusion.Method.DEPTH_MAP) 0.43f else 0.30f
                        val fraction = when (phase) {
                            StackFusion.Phase.ALIGNING -> 0.10f * f
                            StackFusion.Phase.MEASURING -> 0.10f + measuring * f
                            StackFusion.Phase.STACKING -> 0.10f + measuring + (0.86f - measuring) * f
                            StackFusion.Phase.FINISHING -> 0.97f
                        }.coerceIn(0f, 1f)
                        _state.value = FocusStackState.Fusing(phase, done, safeTotal, fraction, plan.method)
                    }
                }

                _state.value = FocusStackState.Fusing(StackFusion.Phase.ALIGNING, 0, uris.size, 0.02f, plan.method)
                val dynamicBudget = (Runtime.getRuntime().maxMemory() * 0.65).toLong()
                    .coerceIn(MAX_FUSION_MEMORY_BYTES, MAX_DYNAMIC_FUSION_MEMORY_BYTES)
                val fusedResult = fusion.run(
                    frames = frames,
                    listener = listener,
                    memoryBudget = dynamicBudget,
                    method = plan.method
                )
                val result = fusedResult.image

                val savedUri = saveStackedJpeg(result, uris[uris.size / 2])
                if (savedUri == null) {
                    _state.value = FocusStackState.Error("Could not save stacked JPEG")
                    return@launch
                }

                // Only clean up exact URIs recorded for this bracket session after successful save.
                if (!plan.keepFrames) {
                    for (u in uris) {
                        runCatching { appContext.contentResolver.delete(u, null, null) }
                    }
                }

                val elapsed = SystemClock.elapsedRealtime() - startedMs
                _state.value = FocusStackState.Done(savedUri, result.width, result.height, uris.size, elapsed)
                onPublished(savedUri)
                Log.i(TAG, "Stacked ${uris.size} frames -> ${result.width}x${result.height} in ${elapsed}ms")
            } catch (_: CancellationException) {
                _state.value = FocusStackState.Idle
            } catch (t: Throwable) {
                Log.e(TAG, "Focus stacking failed", t)
                _state.value = FocusStackState.Error(t.message ?: "Focus stacking failed")
            } finally {
                prefetcher.shutdownNow()
            }
        }
    }

    private fun readBounds(uri: Uri): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
        val rot = readExifRotation(uri)
        return if (rot == 90 || rot == 270) opts.outHeight to opts.outWidth else opts.outWidth to opts.outHeight
    }

    private fun readExifRotation(uri: Uri): Int = runCatching {
        appContext.contentResolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    }.getOrDefault(0)

    private fun saveStackedJpeg(image: RgbImage, referenceUri: Uri): Uri? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "PRISM_STACK_$stamp.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_DCIM + "/Camera")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = appContext.contentResolver
        val outUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        val bitmap = createBitmap(image.width, image.height)
        return try {
            bitmap.setPixels(image.pixels, 0, image.width, 0, 0, image.width, image.height)
            resolver.openOutputStream(outUri)?.use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 96, out)) { "JPEG encode failed" }
            } ?: return null
            copyBasicExif(referenceUri, outUri)
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(outUri, done, null, null)
            outUri
        } catch (t: Throwable) {
            runCatching { resolver.delete(outUri, null, null) }
            Log.e(TAG, "Failed saving stacked JPEG", t)
            null
        } finally {
            bitmap.recycle()
        }
    }

    private fun copyBasicExif(srcUri: Uri, dstUri: Uri) {
        runCatching {
            val tags = listOf(
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_F_NUMBER,
                ExifInterface.TAG_EXPOSURE_TIME,
                ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                ExifInterface.TAG_FOCAL_LENGTH,
                ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
                ExifInterface.TAG_WHITE_BALANCE,
                ExifInterface.TAG_DATETIME_ORIGINAL
            )
            val copied = mutableMapOf<String, String>()
            appContext.contentResolver.openInputStream(srcUri)?.use { input ->
                val src = ExifInterface(input)
                for (tag in tags) {
                    src.getAttribute(tag)?.let { copied[tag] = it }
                }
            }
            if (copied.isEmpty()) return
            appContext.contentResolver.openFileDescriptor(dstUri, "rw")?.use { pfd ->
                val dst = ExifInterface(pfd.fileDescriptor)
                for ((k, v) in copied) dst.setAttribute(k, v)
                dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                dst.saveAttributes()
            }
        }
    }

    private class UriFrame(
        private val context: Context,
        private val uri: Uri,
        private val alignSample: Int,
        private val displayWidth: Int,
        private val displayHeight: Int
    ) : StackFusion.Frame {

        override fun loadSmall(): GrayImage {
            val bmp = decodeRotated(alignSample)
            val w = bmp.width
            val h = bmp.height
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            bmp.recycle()
            val gray = FloatArray(w * h)
            for (i in px.indices) {
                val c = px[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                gray[i] = 0.299f * r + 0.587f * g + 0.114f * b
            }
            return GrayImage(w, h, gray)
        }

        override fun openFull(sampleSize: Int): StackFusion.FullFrame {
            val bmp = decodeRotated(sampleSize)
            return BitmapFullFrame(bmp)
        }

        private fun decodeRotated(sampleSize: Int): Bitmap {
            val rot = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270
                        else -> 0
                    }
                } ?: 0
            }.getOrDefault(0)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: error("Failed to decode frame $uri (${displayWidth}x${displayHeight})")
            if (rot == 0) return raw
            val m = Matrix().apply { postRotate(rot.toFloat()) }
            val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
            if (rotated !== raw) raw.recycle()
            return rotated
        }
    }

    private class BitmapFullFrame(bitmap: Bitmap) : StackFusion.FullFrame {
        override val width: Int = bitmap.width
        override val height: Int = bitmap.height
        private val pixels = IntArray(width * height)

        init {
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            bitmap.recycle()
        }

        override fun readRows(y: Int, count: Int, dst: IntArray) {
            val safeY = y.coerceIn(0, height - 1)
            val safeCount = count.coerceIn(0, height - safeY)
            if (safeCount > 0) {
                System.arraycopy(pixels, safeY * width, dst, 0, safeCount * width)
            }
        }

        override fun close() = Unit
    }

    companion object {
        private const val TAG = "FocusStackFusion"
        private const val MAX_FUSION_MEMORY_BYTES = 180L * 1024L * 1024L
        private const val MAX_DYNAMIC_FUSION_MEMORY_BYTES = 420L * 1024L * 1024L
        private const val MAX_ALIGN_LONG_EDGE = 768

        internal fun computeSampleSize(longEdge: Int, maxEdge: Int): Int {
            var sample = 1
            while (longEdge / sample > maxEdge) sample *= 2
            return sample
        }
    }
}
