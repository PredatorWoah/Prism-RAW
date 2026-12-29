package com.rawr.camera.portrait

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import com.rawr.camera.model.PortraitShot
import com.rawr.camera.renderer.*
import com.rawr.camera.settings.model.SettingsValues
import com.rawr.camera.settings.model.SettingsCatalog
import com.rawr.camera.storage.StillOutputStore
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/** Each editor owns its DNG copy and linear caches. Never write beside a user's original. */
internal class PortraitRender(
    context: Context,
    private val uri: Uri,
    private val library: SettingsValues = SettingsCatalog.initialState().values
) {
    private val app = context.applicationContext
    private var folder: File? = null
    private var handle = 0L
    private lateinit var job: RenderJob

    private suspend fun open() {
        if (handle != 0L) return
        withTimeout(60_000) {
            while (StillOutputStore.hasActiveCaptures(app.filesDir)) delay(150)
        }
        val dir = folder ?: java.nio.file.Files.createTempDirectory(app.cacheDir.toPath(), "portrait-").toFile()
            .also { folder = it }
        val source = File(dir, "source.dng")
        if (!source.exists()) checkNotNull(app.contentResolver.openInputStream(uri)).use { input ->
            val part = File(dir, "copy.tmp")
            part.outputStream().use { input.copyTo(it) }
            check(part.renameTo(source))
        }
        val id = RendererNative.open(source.absolutePath, app.filesDir.absolutePath, app.applicationInfo.nativeLibraryDir, app.assets)
        try {
            job = inspectSource(RenderJob(dir.name, source.name), library,
                RendererNative.inspect(id), RendererAssets(app) { dir })
            handle = id
        } catch (e: Throwable) {
            RendererNative.close(id)
            throw e
        }
    }

    private fun render(fd: Int, map: DepthMap?, shot: PortraitShot, name: String): Bitmap? {
        val longEdge = if (fd < 0) 960 else 4096
        val scale = (longEdge.toDouble() / maxOf(job.width, job.height)).coerceAtMost(1.0)
        val w = (job.width * scale).roundToInt() and -2
        val h = (job.height * scale).roundToInt() and -2
        val recipe = JSONObject(job.draft).apply {
            put("export", JSONObject().put("displayName", name).put("portraitZoom", shot.zoom)
                .put("portraitAspectNum", shot.aspect.num).put("portraitAspectDen", shot.aspect.den)
                .put("wallClockMillis", System.currentTimeMillis()))
        }
        val plane = map?.at(shot.x, shot.y) ?: 0f
        val pixels = RendererNative.render(handle, recipe.toString(), w, h, fd, depth = map?.values,
            gridWidth = map?.width ?: 0, focus = plane, aperture = shot.aperture, shape = shot.iris.ordinal)
        Log.i("PrismPortrait", "rendered ${w}x$h orientation=${job.orientation} depth=${map != null} plane=$plane f=${shot.aperture} iris=${shot.iris} zoom=${shot.zoom}")
        if (fd >= 0) return null
        val rotate = job.orientation in 5..8
        return Bitmap.createBitmap(checkNotNull(pixels), if (rotate) h else w, if (rotate) w else h, Bitmap.Config.ARGB_8888)
    }

    suspend fun preview(map: DepthMap? = null, shot: PortraitShot = PortraitShot(2f)) =
        withContext(Dispatchers.IO) { lane.withLock {
            open()
            checkNotNull(render(-1, map, shot, ""))
        } }

    suspend fun export(map: DepthMap, shot: PortraitShot, base: String? = null) =
        withContext(Dispatchers.IO) { lane.withLock {
            open()
            val name = (base?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
                ?: "PRISM_${java.text.SimpleDateFormat("yyyyMMdd_HHmmss_SSS", java.util.Locale.US).format(java.util.Date())}_Portrait") + ".jpg"
            val resolver = app.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Camera")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val target = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
            try {
                checkNotNull(resolver.openFileDescriptor(target, "rw")).use {
                    render(it.fd, map, shot, name)
                    check(it.statSize > 0)
                }
                check(resolver.update(target, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null) == 1)
                target
            } catch (e: Throwable) {
                resolver.delete(target, null, null)
                throw e
            }
        } }

    suspend fun close() = withContext(NonCancellable + Dispatchers.IO) {
        lane.withLock {
            if (handle != 0L) RendererNative.close(handle)
            handle = 0
            folder?.deleteRecursively()
            folder = null
        }
    }

    companion object {
        private val lane = Mutex()
        val captures = Mutex()
    }
}
