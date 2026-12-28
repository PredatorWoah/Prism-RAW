package com.rawr.camera.ui

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import com.rawr.camera.model.LensCapability
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.hypot
import kotlin.math.roundToInt

internal data class LensOpticsInfo(
    val equivalentFocalMm: Int? = null,
    val aperture: Float? = null
)

internal object LensOpticsResolver {
    private val cache = ConcurrentHashMap<String, LensOpticsInfo>()
    private val ExplicitMmPattern = Regex("""^[LHDFQZ]?(\d{2,3})(?:mm)?$""", RegexOption.IGNORE_CASE)

    fun prewarm(context: Context, lenses: List<LensCapability>) {
        lenses.forEach { resolve(context, it) }
    }

    fun resolve(context: Context, lens: LensCapability): LensOpticsInfo {
        val key = "${lens.cameraId}|${lens.physicalCameraId}|${lens.id}|${lens.displayName}"
        cache[key]?.let { return it }

        val targetId = lens.physicalCameraId.ifBlank { lens.cameraId }
        val queried = if (targetId.isNotBlank()) queryCameraManager(context, targetId) else null
        val fallbackMm = fallbackFocalMm(lens)
        val info = LensOpticsInfo(
            equivalentFocalMm = queried?.equivalentFocalMm ?: fallbackMm,
            aperture = queried?.aperture
        )
        cache.putIfAbsent(key, info)
        return info
    }

    fun formatLensLabel(
        zoomLabel: String,
        optics: LensOpticsInfo,
        useFocalMm: Boolean
    ): String {
        if (!useFocalMm) return zoomLabel
        val mm = optics.equivalentFocalMm ?: return zoomLabel
        return "${mm}mm"
    }

    private fun queryCameraManager(context: Context, id: String): LensOpticsInfo? = runCatching {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return@runCatching null
        val chars = manager.getCameraCharacteristics(id)
        val focal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
        val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val diag = if (sensorSize != null && sensorSize.width > 0f && sensorSize.height > 0f) {
            hypot(sensorSize.width.toDouble(), sensorSize.height.toDouble())
        } else 0.0
        val eqMm = if (focal != null && focal > 0f && diag > 0.0) {
            (focal * 43.27 / diag).roundToInt().takeIf { it in 6..600 }
        } else null
        val aperture = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull()
            ?.takeIf { it in 0.8f..16f }
        if (eqMm == null && aperture == null) null else LensOpticsInfo(eqMm, aperture)
    }.getOrNull()

    internal fun fallbackFocalMm(lens: LensCapability): Int? {
        ExplicitMmPattern.matchEntire(lens.id.trim())?.groupValues?.get(1)?.toIntOrNull()
            ?.takeIf { it in 8..600 }?.let { return it }
        ExplicitMmPattern.matchEntire(lens.displayName.trim())?.groupValues?.get(1)?.toIntOrNull()
            ?.takeIf { it in 8..600 }?.let { return it }
        return when (lens.id.trim().uppercase()) {
            "UW", "HUW", "0.6X" -> 15
            "1X", "H1X" -> 23
            "2X", "H2X" -> 46
            "3X", "H3X" -> 70
            "3.5X", "H3.5X" -> 85
            else -> when {
                lens.displayName.contains("0.6") -> 15
                lens.displayName.startsWith("1x", ignoreCase = true) || lens.displayName.startsWith("1×") -> 23
                lens.displayName.contains("3.5") -> 85
                else -> null
            }
        }
    }
}
