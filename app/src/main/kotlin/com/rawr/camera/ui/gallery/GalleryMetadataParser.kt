package com.rawr.camera.ui.gallery

import android.content.Context
import android.graphics.Bitmap
import android.location.Geocoder
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import com.rawr.camera.storage.CaptureFile
import com.rawr.camera.storage.RawrCaptureMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class HistogramData(
    val red: IntArray,
    val green: IntArray,
    val blue: IntArray,
    val luma: IntArray
) {
    override fun equals(other: Any?): Boolean = other is HistogramData &&
        red.contentEquals(other.red) && green.contentEquals(other.green) &&
        blue.contentEquals(other.blue) && luma.contentEquals(other.luma)

    override fun hashCode(): Int =
        ((red.contentHashCode() * 31 + green.contentHashCode()) * 31 + blue.contentHashCode()) * 31 + luma.contentHashCode()
}

internal data class FileSpecDetail(
    val label: String,
    val format: String,
    val resolution: String,
    val megapixels: String,
    val sizeMb: String,
    val bitDepth: String
)

internal data class GpsInfo(
    val latitude: Double,
    val longitude: Double,
    val locality: String? = null
) {
    val coordsLabel: String
        get() = String.format(
            Locale.US,
            "%.4f° %s, %.4f° %s",
            abs(latitude), if (latitude >= 0) "N" else "S",
            abs(longitude), if (longitude >= 0) "E" else "W"
        )
    val mapsUri: String get() = String.format(Locale.US, "geo:%.6f,%.6f?q=%.6f,%.6f", latitude, longitude, latitude, longitude)
}

internal data class GalleryMetadata(
    val dateTitle: String,
    val relativeDay: String,
    val timeLabel: String,
    val filename: String,
    val storagePath: String,
    val cameraModel: String,
    val cameraMake: String,
    val lensModel: String,
    val focalMm: String?,
    val focal35Mm: String?,
    val digitalZoomLabel: String?,
    val aperture: String?,
    val iso: String?,
    val shutter: String?,
    val evBias: String?,
    val flashLabel: String?,
    val whiteBalance: String?,
    val colorProfile: String?,
    val appliedLut: String?,
    val jpgSpec: FileSpecDetail?,
    val dngSpec: FileSpecDetail?,
    val histogram: HistogramData?,
    val gps: GpsInfo?
) {
    fun formatClipboardSummary(): String = buildString {
        appendLine("$dateTitle · $timeLabel")
        appendLine("File: $filename")
        appendLine("Path: $storagePath")
        if (cameraModel.isNotBlank()) appendLine("Camera: ${listOf(cameraMake, cameraModel).filter { it.isNotBlank() }.joinToString(" ")}")
        if (lensModel.isNotBlank()) appendLine("Lens: $lensModel")
        val exposure = listOfNotNull(iso, focal35Mm ?: focalMm, evBias, aperture, shutter).joinToString(" · ")
        if (exposure.isNotBlank()) appendLine("Exposure: $exposure")
        dngSpec?.let { appendLine("RAW: ${it.resolution} (${it.megapixels}) · ${it.sizeMb} · ${it.bitDepth}") }
        jpgSpec?.let { appendLine("JPG: ${it.resolution} (${it.megapixels}) · ${it.sizeMb} · ${it.bitDepth}") }
        whiteBalance?.let { appendLine("WB: $it") }
        colorProfile?.let { appendLine("Color: $it") }
        appliedLut?.let { appendLine("Look / LUT: $it") }
        gps?.let { appendLine("Location: ${it.locality?.plus(" · ").orEmpty()}${it.coordsLabel}") }
    }.trim()
}

internal object GalleryMetadataParser {
    private val timeFmt get() = DateFormat.getTimeInstance(DateFormat.SHORT)
    private val fullDateFmt get() = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault())
    private val shortDateFmt get() = SimpleDateFormat("MMM d", Locale.getDefault())

    suspend fun parse(
        context: Context,
        shot: RawrCaptureMedia,
        bitmap: Bitmap?
    ): GalleryMetadata = withContext(Dispatchers.IO) {
        val primary = shot.preview
        val exif = runCatching { context.contentResolver.openInputStream(primary.uri)?.use { ExifInterface(it) } }.getOrNull()
        val rawExif = shot.dng?.takeIf { it.uri != primary.uri }?.let { dng ->
            runCatching { context.contentResolver.openInputStream(dng.uri)?.use { ExifInterface(it) } }.getOrNull()
        } ?: exif

        fun dbl(source: ExifInterface?, key: String): Double? =
            source?.getAttributeDouble(key, Double.NaN)?.takeIf { it.isFinite() }

        val date = Date(primary.time)
        val relDay = relativeDayLabel(primary.time)
        val dateTitle = fullDateFmt.format(date)
        val timeLabel = timeFmt.format(date)

        val make = exif?.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
        val model = exif?.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
        val lens = exif?.getAttribute("LensModel")?.trim().orEmpty()

        val focalVal = dbl(exif, ExifInterface.TAG_FOCAL_LENGTH)
        val focal35 = exif?.getAttributeInt(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM, 0)?.takeIf { it > 0 }
        val digitalZoom = dbl(exif, ExifInterface.TAG_DIGITAL_ZOOM_RATIO)?.takeIf { it > 1.02 }
        val apertureVal = dbl(exif, ExifInterface.TAG_F_NUMBER)
        val exposureVal = dbl(exif, ExifInterface.TAG_EXPOSURE_TIME)?.takeIf { it > 0 }
        val isoVal = dbl(exif, "ISOSpeedRatings")?.toInt()
        val evVal = dbl(exif, ExifInterface.TAG_EXPOSURE_BIAS_VALUE)
        val flashAttr = exif?.getAttributeInt(ExifInterface.TAG_FLASH, -1) ?: -1
        val flashLabel = when {
            flashAttr < 0 -> null
            (flashAttr and 1) == 1 -> "Flash fired"
            else -> "No flash"
        }

        val desc = listOfNotNull(
            exif?.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION),
            rawExif?.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION),
            exif?.getAttribute(ExifInterface.TAG_SOFTWARE)
        ).joinToString("\n")
        val wbMode = exif?.getAttributeInt(ExifInterface.TAG_WHITE_BALANCE, -1)
        val whiteBalance = when (wbMode) {
            0 -> "Auto WB"
            1 -> "Manual WB"
            else -> null
        }
        val colorSpace = exif?.getAttributeInt(ExifInterface.TAG_COLOR_SPACE, -1)
        val colorProfile = parseColorProfile(desc, colorSpace)
        val appliedLut = parseAppliedLut(desc)

        val jpgSpec = shot.jpg?.let { buildSpec(it, exif, isRaw = false, isUltraHdr = desc.contains("hdr", true)) }
        val dngSpec = shot.dng?.let { buildSpec(it, rawExif, isRaw = true, isUltraHdr = false) }
        val histogram = bitmap?.let(::computeHistogram)

        val gps = exif?.latLong?.takeIf { it.size == 2 && it[0].isFinite() && it[1].isFinite() }?.let { ll ->
            val locality = runCatching {
                if (Geocoder.isPresent()) {
                    @Suppress("DEPRECATION")
                    val list = Geocoder(context, Locale.getDefault()).getFromLocation(ll[0], ll[1], 1)
                    list?.firstOrNull()?.let { a ->
                        listOfNotNull(a.subLocality ?: a.locality, a.adminArea ?: a.countryName).distinct().joinToString(", ").ifBlank { null }
                    }
                } else null
            }.getOrNull()
            GpsInfo(ll[0], ll[1], locality)
        }

        GalleryMetadata(
            dateTitle = dateTitle,
            relativeDay = relDay,
            timeLabel = timeLabel,
            filename = primary.name.substringBeforeLast('.'),
            storagePath = primary.storageLabel,
            cameraModel = model,
            cameraMake = make,
            lensModel = lens,
            focalMm = focalVal?.let { String.format(Locale.US, "%.2fmm", it) },
            focal35Mm = focal35?.let { "${it}mm" },
            digitalZoomLabel = digitalZoom?.let { String.format(Locale.US, "%.1f× crop", it) },
            aperture = apertureVal?.let { String.format(Locale.US, "f/%.2f", it).trimEnd('0').trimEnd('.') },
            iso = isoVal?.let { "ISO $it" },
            shutter = exposureVal?.let { formatShutter(it) },
            evBias = evVal?.let { String.format(Locale.US, "%+.1f EV", it).replace("+0.0 EV", "0 EV").replace("-0.0 EV", "0 EV") },
            flashLabel = flashLabel,
            whiteBalance = whiteBalance,
            colorProfile = colorProfile,
            appliedLut = appliedLut,
            jpgSpec = jpgSpec,
            dngSpec = dngSpec,
            histogram = histogram,
            gps = gps
        )
    }

    internal fun formatShutter(seconds: Double): String = when {
        seconds <= 0 -> ""
        seconds < 0.4 -> "1/${(1.0 / seconds).roundToInt()}s"
        else -> String.format(Locale.US, "%.2f", seconds).trimEnd('0').trimEnd('.') + "s"
    }

    internal fun parseAppliedLut(description: String): String? {
        if (description.isBlank()) return null
        val patterns = listOf(
            Regex("""(?:LUT|Look|Film|Profile)\s*[:=]\s*([^\n;|,]{2,48})""", RegexOption.IGNORE_CASE),
            Regex("""Hasselblad\s+[A-Za-z0-9._ -]+""", RegexOption.IGNORE_CASE)
        )
        for (p in patterns) {
            val match = p.find(description)?.let { if (it.groupValues.size > 1) it.groupValues[1] else it.value }?.trim()
            if (!match.isNullOrBlank() && !match.equals("none", true) && !match.equals("off", true)) {
                return match
            }
        }
        return null
    }

    internal fun parseColorProfile(description: String, colorSpace: Int?): String? = when {
        description.contains("Display P3", ignoreCase = true) || description.contains("P3", ignoreCase = true) -> "Display P3"
        colorSpace == 1 -> "sRGB"
        colorSpace == 65535 -> "Wide Gamut / Uncalibrated"
        else -> null
    }

    private fun buildSpec(file: CaptureFile, exif: ExifInterface?, isRaw: Boolean, isUltraHdr: Boolean): FileSpecDetail {
        val w = file.width.takeIf { it > 0 } ?: exif?.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0) ?: 0
        val h = file.height.takeIf { it > 0 } ?: exif?.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0) ?: 0
        val mp = if (w > 0 && h > 0) String.format(Locale.US, "%.1f MP", (w.toDouble() * h) / 1e6) else "—"
        val res = if (w > 0 && h > 0) "$w × $h" else "—"
        val sizeMb = String.format(Locale.US, "%.2f MB", file.bytes / 1e6)
        val bits = exif?.getAttributeInt(ExifInterface.TAG_BITS_PER_SAMPLE, 0)?.takeIf { it > 0 }
        val bitLabel = when {
            isRaw && bits != null -> "$bits-bit RAW"
            isRaw -> "16-bit RAW"
            isUltraHdr -> "8-bit + HDR"
            else -> "8-bit"
        }
        val fmt = when {
            isRaw -> "DNG"
            isUltraHdr -> "UltraHDR"
            else -> "JPG"
        }
        return FileSpecDetail(
            label = if (isRaw) "RAW" else "JPG",
            format = fmt,
            resolution = res,
            megapixels = mp,
            sizeMb = sizeMb,
            bitDepth = bitLabel
        )
    }

    private fun relativeDayLabel(timeMs: Long): String {
        val now = Calendar.getInstance()
        val cal = Calendar.getInstance().apply { timeInMillis = timeMs }
        return when {
            now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR) -> "Today"
            now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) - 1 == cal.get(Calendar.DAY_OF_YEAR) -> "Yesterday"
            else -> shortDateFmt.format(Date(timeMs))
        }
    }

    internal fun computeHistogram(bitmap: Bitmap): HistogramData {
        val bins = 96
        val r = IntArray(bins)
        val g = IntArray(bins)
        val b = IntArray(bins)
        val y = IntArray(bins)
        val sample = bitmap.scale(160, 120)
        val px = IntArray(160 * 120)
        sample.getPixels(px, 0, 160, 0, 0, 160, 120)
        for (p in px) {
            val rv = (p shr 16) and 255
            val gv = (p shr 8) and 255
            val bv = p and 255
            val yv = (54 * rv + 183 * gv + 19 * bv) shr 8
            r[rv * bins / 256]++
            g[gv * bins / 256]++
            b[bv * bins / 256]++
            y[yv.coerceIn(0, 255) * bins / 256]++
        }
        if (sample !== bitmap) sample.recycle()
        return HistogramData(r, g, b, y)
    }
}
