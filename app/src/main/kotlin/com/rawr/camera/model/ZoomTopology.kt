package com.rawr.camera.model

import kotlin.math.abs
import kotlin.math.roundToInt

/** Maximum total magnification exposed in the zoom dial and pinch gesture. */
const val MAX_TOTAL_ZOOM = 20.0f

/** One physical camera group mapped onto the continuous optical + digital zoom axis. */
internal data class ZoomAnchor(
    val group: PhysicalLensGroup,
    val baseZoom: Float,
    val representativeLensId: String
)

/** Result of mapping a requested total magnification to a lens + per-lens digital crop. */
internal data class ZoomResolution(
    val lensId: String,
    val baseZoom: Float,
    val digitalFactor: Float,
    val totalZoom: Float
) {
    val isDigitalCrop: Boolean get() = digitalFactor > 1.001f
}

/**
 * Pure Kotlin zoom topology mapping total magnification (`0.6x..20.0x`) onto
 * physical lens groups and honest per-lens digital crops (`>= 1.0x`).
 */
internal object ZoomTopology {
    private val ZoomLabelPattern = Regex("""^(\d+(?:\.\d+)?)\s*[x×]""", RegexOption.IGNORE_CASE)
    private const val HYSTERESIS = 0.06f

    /** Infers the nominal optical zoom factor of a lens group relative to 1x main. */
    fun baseZoomOf(group: PhysicalLensGroup): Float {
        val sample = group.lenses.firstOrNull { !it.id.startsWith("H", ignoreCase = true) }
            ?: group.lenses.firstOrNull()
            ?: return 1f
        val id = sample.id.trim().uppercase().removePrefix("H")
        val name = sample.displayName.trim().uppercase().removePrefix("H")
        return when {
            id.startsWith("0.5") || name.contains("0.5") -> 0.5f
            id == "UW" || id.startsWith("0.6") || name.contains("0.6") || id == "0.6X" -> 0.6f
            id == "1X" || name.startsWith("1X") || name.startsWith("1×") -> 1.0f
            else -> ZoomLabelPattern.find(id)?.groupValues?.get(1)?.toFloatOrNull()
                ?: ZoomLabelPattern.find(name)?.groupValues?.get(1)?.toFloatOrNull()
                ?: 1.0f
        }.coerceIn(0.4f, 12.0f)
    }

    /** Builds sorted optical anchors for all rear physical lens groups (skips front selfie). */
    fun anchors(
        groups: List<PhysicalLensGroup>,
        selectedLensId: String,
        profileId: String,
        preferredVariants: Map<String, String>
    ): List<ZoomAnchor> {
        val rear = groups.filterNot { g ->
            g.label.equals("SELF", ignoreCase = true) ||
                g.label.equals("FRONT", ignoreCase = true) ||
                g.lenses.all { it.id.equals("SELF", ignoreCase = true) || it.displayName.contains("Front", ignoreCase = true) }
        }
        return rear.map { group ->
            val rep = group.representative(selectedLensId, profileId, preferredVariants)
            ZoomAnchor(group, baseZoomOf(group), rep.id)
        }.sortedBy { it.baseZoom }
    }

    fun minZoom(anchors: List<ZoomAnchor>): Float =
        anchors.firstOrNull()?.baseZoom ?: 1.0f

    fun maxZoom(anchors: List<ZoomAnchor>): Float =
        if (anchors.isEmpty()) 1.0f else maxOf(MAX_TOTAL_ZOOM, anchors.last().baseZoom)

    /** Resolves requested total zoom to the best physical lens and honest digital crop factor. */
    fun resolve(
        requestedZoom: Float,
        anchors: List<ZoomAnchor>,
        currentLensId: String
    ): ZoomResolution {
        if (anchors.isEmpty()) {
            val z = requestedZoom.coerceIn(1f, MAX_TOTAL_ZOOM)
            return ZoomResolution(currentLensId, 1f, z, z)
        }
        val minZ = minZoom(anchors)
        val maxZ = maxZoom(anchors)
        val target = requestedZoom.coerceIn(minZ, maxZ)

        // Find the current anchor so we can apply hysteresis around optical handoff boundaries.
        val currentAnchor = anchors.firstOrNull { a -> a.group.lenses.any { it.id == currentLensId } }
        var chosen = anchors.lastOrNull { it.baseZoom <= target + 0.001f } ?: anchors.first()

        // Keep the current lens only when slightly crossing BELOW its own optical boundary
        // (avoids chatter while pinching down near 1.0x or 3.5x).
        if (currentAnchor != null && currentAnchor != chosen) {
            val nearBelowOwnStop = currentAnchor.baseZoom > target &&
                currentAnchor.baseZoom - target <= HYSTERESIS * currentAnchor.baseZoom
            if (nearBelowOwnStop) {
                chosen = currentAnchor
            }
        }

        // Preserve high-res mode (e.g. H1x -> H3.5x) when jumping between optical lenses.
        val currentIsHighRes = currentLensId.startsWith("H", ignoreCase = true)
        val targetLensId = when {
            currentAnchor == chosen -> currentLensId
            currentIsHighRes -> chosen.group.lenses.firstOrNull { it.id.startsWith("H", ignoreCase = true) }?.id
                ?: chosen.representativeLensId
            else -> chosen.representativeLensId
        }
        val rawDigital = (target / chosen.baseZoom).coerceIn(1f, MAX_TOTAL_ZOOM)
        val digital = if (abs(rawDigital - 1f) < 0.015f) 1f else rawDigital
        val actualTotal = chosen.baseZoom * digital
        return ZoomResolution(targetLensId, chosen.baseZoom, digital, actualTotal)
    }

    /** Computes quick-tap zoom presets (optical stops + crisp digital milestones up to 20x). */
    fun presets(anchors: List<ZoomAnchor>): List<Float> {
        val minZ = minZoom(anchors)
        val maxZ = maxZoom(anchors)
        val out = linkedSetOf<Float>()
        anchors.forEach { out.add(roundStop(it.baseZoom)) }
        listOf(2f, 5f, 10f, 20f).forEach { m ->
            if (m > minZ + 0.25f && m <= maxZ && out.none { abs(it - m) < 0.28f }) {
                out.add(m)
            }
        }
        return out.sorted()
    }

    fun formatZoom(zoom: Float): String {
        val rounded = (zoom * 10f).roundToInt() / 10f
        return if (rounded >= 10f || abs(rounded - rounded.roundToInt()) < 0.05f) {
            "${rounded.roundToInt()}×"
        } else {
            String.format(java.util.Locale.US, "%.1f×", rounded)
        }
    }

    private fun roundStop(v: Float): Float = (v * 10f).roundToInt() / 10f
}
