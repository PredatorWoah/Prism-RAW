package com.rawr.camera.ui.gallery

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import com.rawr.camera.renderer.library.DngLibrary
import com.rawr.camera.storage.RawrCaptureMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

internal enum class GalleryFrameStyle(val label: String) {
    Minimal("Minimal"),
    InfoStrip("Info Strip"),
    GalleryCard("Gallery Card")
}

internal enum class GalleryFrameTheme(val label: String) {
    Light("Light"),
    Dark("Dark")
}

internal object GalleryFrameExporter {
    const val MAX_EXPORT_EDGE = 4096

    /**
     * Pure non-destructive bitmap renderer for preview and export.
     * Scales down if [source] exceeds [maxEdge] to prevent OOM on 50 MP shots, never upscaling.
     */
    fun renderFramedBitmap(
        source: Bitmap,
        metadata: GalleryMetadata,
        style: GalleryFrameStyle,
        theme: GalleryFrameTheme,
        maxEdge: Int = MAX_EXPORT_EDGE
    ): Bitmap {
        val longest = max(source.width, source.height).coerceAtLeast(1)
        val photo = if (longest > maxEdge) {
            val scale = maxEdge.toFloat() / longest.toFloat()
            val nw = (source.width * scale).roundToInt().coerceAtLeast(1)
            val nh = (source.height * scale).roundToInt().coerceAtLeast(1)
            source.scale(nw, nh, filter = true)
        } else source

        val w = photo.width
        val h = photo.height
        val shortEdge = minOf(w, h).coerceAtLeast(1)
        val paper = if (theme == GalleryFrameTheme.Light) Color.rgb(250, 250, 250) else Color.rgb(16, 17, 20)
        val primaryText = if (theme == GalleryFrameTheme.Light) Color.rgb(20, 22, 26) else Color.rgb(245, 246, 250)
        val secondaryText = if (theme == GalleryFrameTheme.Light) Color.rgb(100, 105, 115) else Color.rgb(155, 160, 172)
        val dividerColor = if (theme == GalleryFrameTheme.Light) Color.argb(40, 20, 22, 26) else Color.argb(48, 255, 255, 255)

        val (padSide, padTop, padBottom) = when (style) {
            GalleryFrameStyle.Minimal -> {
                val m = (shortEdge * 0.05f).roundToInt().coerceAtLeast(8)
                Triple(m, m, m)
            }
            GalleryFrameStyle.InfoStrip -> {
                val bar = (shortEdge * 0.10f).roundToInt().coerceAtLeast(36)
                Triple(0, 0, bar)
            }
            GalleryFrameStyle.GalleryCard -> {
                val side = (shortEdge * 0.055f).roundToInt().coerceAtLeast(12)
                val bottom = (shortEdge * 0.15f).roundToInt().coerceAtLeast(48)
                Triple(side, side, bottom)
            }
        }

        val outW = w + padSide * 2
        val outH = h + padTop + padBottom
        val out = createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        out.eraseColor(paper)
        val canvas = Canvas(out)
        canvas.drawColor(paper)
        canvas.drawBitmap(photo, padSide.toFloat(), padTop.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))

        val deviceLabel = metadata.cameraModel.ifBlank { metadata.cameraMake.ifBlank { "Prism RAW" } }
        val exposureLine = listOfNotNull(
            metadata.focal35Mm ?: metadata.focalMm,
            metadata.aperture,
            metadata.shutter,
            metadata.iso
        ).joinToString("  ·  ").ifBlank { metadata.dateTitle }

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryText
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val modelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryText
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryText
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryText
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        when (style) {
            GalleryFrameStyle.Minimal -> Unit
            GalleryFrameStyle.InfoStrip -> {
                val cy = h + padBottom * 0.5f
                val inset = (w * 0.036f).coerceAtLeast(14f)
                brandPaint.textSize = (padBottom * 0.24f).coerceAtLeast(11f)
                brandPaint.textAlign = Paint.Align.LEFT
                modelPaint.textSize = (padBottom * 0.19f).coerceAtLeast(9f)
                modelPaint.textAlign = Paint.Align.LEFT
                canvas.drawText("PRISM RAW", inset, cy - padBottom * 0.05f, brandPaint)
                canvas.drawText(deviceLabel, inset, cy + padBottom * 0.21f, modelPaint)

                metaPaint.textSize = (padBottom * 0.21f).coerceAtLeast(9f)
                metaPaint.textAlign = Paint.Align.RIGHT
                datePaint.textSize = (padBottom * 0.17f).coerceAtLeast(8f)
                datePaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(exposureLine, outW - inset, cy - padBottom * 0.05f, metaPaint)
                canvas.drawText(metadata.dateTitle, outW - inset, cy + padBottom * 0.21f, datePaint)
            }
            GalleryFrameStyle.GalleryCard -> {
                val footerTop = (padTop + h).toFloat()
                val footerCenterY = footerTop + padBottom * 0.5f
                val divPaint = Paint().apply {
                    color = dividerColor
                    strokeWidth = max(1f, shortEdge * 0.0012f)
                }
                val divHalf = w * 0.09f
                val cx = outW * 0.5f
                canvas.drawLine(cx - divHalf, footerCenterY, cx + divHalf, footerCenterY, divPaint)

                brandPaint.textSize = (padBottom * 0.18f).coerceAtLeast(11f)
                brandPaint.textAlign = Paint.Align.CENTER
                canvas.drawText("PRISM RAW  ·  $deviceLabel", cx, footerCenterY - padBottom * 0.12f, brandPaint)

                metaPaint.textSize = (padBottom * 0.145f).coerceAtLeast(9f)
                metaPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(exposureLine, cx, footerCenterY + padBottom * 0.20f, metaPaint)

                datePaint.textSize = (padBottom * 0.115f).coerceAtLeast(8f)
                datePaint.textAlign = Paint.Align.CENTER
                canvas.drawText(metadata.dateTitle, cx, footerCenterY + padBottom * 0.36f, datePaint)
            }
        }

        if (photo !== source) photo.recycle()
        return out
    }

    suspend fun loadSourceBitmap(context: Context, shot: RawrCaptureMedia, maxEdge: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            val jpg = shot.jpg
            if (jpg != null) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                runCatching {
                    context.contentResolver.openInputStream(jpg.uri)?.use {
                        BitmapFactory.decodeStream(it, null, bounds)
                    }
                }
                var sample = 1
                while (max(bounds.outWidth, bounds.outHeight) / sample > maxEdge * 2) sample *= 2
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = runCatching {
                    context.contentResolver.openInputStream(jpg.uri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                }.getOrNull() ?: return@withContext null
                val degrees = runCatching {
                    context.contentResolver.openInputStream(jpg.uri)?.use {
                        GalleryImageCache.exifOrientationDegrees(ExifInterface(it))
                    } ?: 0f
                }.getOrDefault(0f)
                if (degrees == 0f) decoded else {
                    val m = Matrix().apply { postRotate(degrees) }
                    val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
                    if (rotated !== decoded) decoded.recycle()
                    rotated
                }
            } else {
                val dngUri = shot.dng?.uri ?: return@withContext null
                runCatching { DngLibrary.get(context).thumbnail(dngUri, minOf(maxEdge, 2048)) }.getOrNull()
            }
        }

    suspend fun exportFramedJpeg(
        context: Context,
        shot: RawrCaptureMedia,
        metadata: GalleryMetadata,
        style: GalleryFrameStyle,
        theme: GalleryFrameTheme
    ): Uri? = withContext(Dispatchers.IO) {
        val source = loadSourceBitmap(context, shot, MAX_EXPORT_EDGE) ?: return@withContext null
        val framed = try {
            renderFramedBitmap(source, metadata, style, theme, MAX_EXPORT_EDGE)
        } finally {
            source.recycle()
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filename = "PRISM_FRAME_$stamp.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/Camera")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: run {
            framed.recycle()
            return@withContext null
        }
        try {
            val ok = resolver.openOutputStream(uri)?.use { out ->
                framed.compress(Bitmap.CompressFormat.JPEG, 95, out)
            } == true
            if (!ok) {
                resolver.delete(uri, null, null)
                return@withContext null
            }
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            uri
        } catch (_: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            null
        } finally {
            framed.recycle()
        }
    }
}
