package com.rawr.camera.portrait

import android.content.Context
import android.graphics.Bitmap
import android.util.AtomicFile
import android.util.Log
import androidx.core.graphics.scale
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.tflite.gpu.support.TfLiteGpu
import com.google.android.gms.tflite.java.TfLite
import com.google.android.gms.tflite.client.TfLiteInitializationOptions
import java.io.File
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.tensorflow.lite.InterpreterApi
import org.tensorflow.lite.gpu.GpuDelegateFactory

/** MiDaS v2.1 Small, MIT, FP16 NHWC conversion by mlboydaisuke. Downloaded only on request. */
internal object PortraitDepth {
    private const val SIDE = 256
    private const val BYTES = 33_507_904L
    private const val HASH = "bec9bce704789e504ec306196fcb0aabe90fd25c2b9d7db382339741950890ca"
    private const val SOURCE = "https://huggingface.co/mlboydaisuke/midas-small-litert/resolve/" +
        "98eddde95518188a532141fb2ff147a9ccdb293e/midas_small_256_fp16.tflite"
    private val lock = Mutex()
    private fun model(context: Context) = File(context.noBackupFilesDir, "midas-${HASH.take(12)}.tflite")
    fun installed(context: Context) = model(context).length() == BYTES

    private fun valid(file: File): Boolean {
        if (file.length() != BYTES) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val bytes = ByteArray(65536)
            while (true) {
                val n = input.read(bytes)
                if (n < 0) break
                digest.update(bytes, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) } == HASH
    }

    private suspend fun download(file: File, progress: (Int) -> Unit) {
        val request = URL(SOURCE).openConnection() as HttpsURLConnection
        request.connectTimeout = 15000
        request.readTimeout = 30000
        request.useCaches = false
        val target = AtomicFile(file)
        try {
            check(request.responseCode == 200) { "Download failed (HTTP ${request.responseCode})" }
            val out = target.startWrite()
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                var total = 0L
                val buffer = ByteArray(65536)
                request.inputStream.buffered().use { input ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        check(total <= BYTES) { "Unexpected download size" }
                        digest.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                        progress((total * 100 / BYTES).toInt())
                    }
                }
                check(total == BYTES && digest.digest().joinToString("") { "%02x".format(it) } == HASH) {
                    "Model verification failed"
                }
                target.finishWrite(out)
            } catch (error: Throwable) {
                target.failWrite(out)
                throw error
            }
        } finally {
            request.disconnect()
        }
    }

    suspend fun remove(context: Context) = withContext(Dispatchers.IO) {
        lock.withLock { AtomicFile(model(context)).delete() }
    }

    data class Result(val depth: DepthMap, val accelerator: String)

    suspend fun estimate(context: Context, source: Bitmap, allowDownload: Boolean, progress: (Int) -> Unit) =
        withContext(Dispatchers.IO) {
            lock.withLock {
                val app = context.applicationContext
                val file = model(app)
                if (!valid(file)) {
                    check(allowDownload) { "Download the verified model again" }
                    download(file, progress)
                }
                progress(-1)
                currentCoroutineContext().ensureActive()
                val gpu = try {
                    Tasks.await(TfLiteGpu.isGpuDelegateAvailable(app), 15, TimeUnit.SECONDS)
                } catch (_: Exception) { false }
                val input = normalizedInput(source)
                var accelerated = gpu
                // Keep GPU creation, inference and close together on this thread.
                fun predict(useGpu: Boolean): FloatArray {
                    val config = TfLiteInitializationOptions.builder().setEnableGpuDelegateSupport(useGpu).build()
                    Tasks.await(TfLite.initialize(app, config), 45, TimeUnit.SECONDS)
                    val options = InterpreterApi.Options()
                        .setRuntime(InterpreterApi.Options.TfLiteRuntime.FROM_SYSTEM_ONLY)
                        .setNumThreads(3)
                    if (useGpu) options.addDelegateFactory(GpuDelegateFactory())
                    val output = ByteBuffer.allocateDirect(SIDE * SIDE * 4).order(ByteOrder.nativeOrder())
                    InterpreterApi.create(file, options).use { engine ->
                        check(engine.getInputTensor(0).shape().contentEquals(intArrayOf(1, SIDE, SIDE, 3)))
                        check(engine.getOutputTensor(0).numBytes() == output.capacity())
                        input.rewind()
                        engine.run(input, output)
                    }
                    output.rewind()
                    return FloatArray(SIDE * SIDE).also { output.asFloatBuffer().get(it) }
                }
                val raw = try {
                    predict(gpu)
                } catch (e: Exception) {
                    if (!gpu) throw e
                    Log.w("PrismDepth", "GPU unavailable, retrying on CPU", e)
                    accelerated = false
                    predict(false)
                }
                currentCoroutineContext().ensureActive()
                val scale = minOf(1f, 960f / maxOf(source.width, source.height))
                val w = (source.width * scale).toInt().coerceAtLeast(1)
                val h = (source.height * scale).toInt().coerceAtLeast(1)
                val guide = pixels(source, w, h)
                Result(DepthMap.refine(raw, SIDE, guide, w, h), if (accelerated) "GPU" else "CPU")
            }
        }

    private fun pixels(bitmap: Bitmap, width: Int, height: Int): IntArray {
        val scaled = bitmap.scale(width, height)
        return IntArray(width * height).also {
            scaled.getPixels(it, 0, width, 0, 0, width, height)
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private fun normalizedInput(bitmap: Bitmap): ByteBuffer {
        val input = ByteBuffer.allocateDirect(SIDE * SIDE * 12).order(ByteOrder.nativeOrder())
        for (rgb in pixels(bitmap, SIDE, SIDE)) {
            input.putFloat(((rgb shr 16 and 255) / 255f - .485f) / .229f)
            input.putFloat(((rgb shr 8 and 255) / 255f - .456f) / .224f)
            input.putFloat(((rgb and 255) / 255f - .406f) / .225f)
        }
        input.rewind()
        return input
    }
}
