package com.rawr.camera.model

import kotlin.math.abs
import kotlin.math.roundToInt

/** Maximum total magnification exposed in the zoom dial and pinch gesture. */
const val MAX_TOTAL_ZOOM = 20.0f

/** One physical camera group mapped onto the continuous optical + digital zoom axis. */
internal data class ZoomAnchor(
    val group: PhysicalLensGroup,
    val baseZoom: Float,
    val representativeLensId: String,
    val isHardwareIsz: Boolean = false
)

/** Result of mapping a requested total magnification to a lens + per-lens digital crop. */
internal data class ZoomResolution(
    val lensId: String,
    val baseZoom: Float,
    val digitalFactor: Float,
    val totalZoom: Float,
    val isHardwareIsz: Boolean = false
) {
    val isDigitalCrop: Boolean get() = digitalFactor > 1.001f
}

/**
 * Pure Kotlin zoom topology mapping total magnification (`0.6x..20.0x`) onto
 * physical lens groups, verified hardware ISZ stops, and honest per-lens digital crops (`>= 1.0x`).
 */
internal object ZoomTopology {
    private val ZoomLabelPattern = Regex("""^(\d+(?:\.\d+)?)\s*[x×]""", RegexOption.IGNORE_CASE)
    private val IszIdPattern = Regex("""^Z\d+(?:mm)?$""", RegexOption.IGNORE_CASE)
    private val HighRes200Pattern = Regex("""\b200\s*MP\b|^F\d{2,3}$|^\d+(?:\.\d+)?xF$""", RegexOption.IGNORE_CASE)
    private val HighRes25Pattern = Regex("""50>25|\b25\s*MP\b|^H\d+(?:\.\d+)?x25$""", RegexOption.IGNORE_CASE)
    private val HighRes32Pattern = Regex("""\b32\s*MP\b|^HSELF32$""", RegexOption.IGNORE_CASE)
    private val HighRes50Pattern = Regex("""\b50\s*MP\b|200>50|^HUW$|^HSELF$|^[HQ]\d+(?:\.\d+)?x?$""", RegexOption.IGNORE_CASE)
    private const val HYSTERESIS = 0.06f

    /** Returns the nominal high-resolution tier (`200`, `50`, `32`, `25`), or `0` for standard binned/base lenses. */
    internal fun highResTier(id: String, displayName: String = id): Int = when {
        HighRes200Pattern.containsMatchIn(id) || HighRes200Pattern.containsMatchIn(displayName) -> 200
        HighRes50Pattern.containsMatchIn(id) || HighRes50Pattern.containsMatchIn(displayName) -> 50
        HighRes32Pattern.containsMatchIn(id) || HighRes32Pattern.containsMatchIn(displayName) -> 32
        HighRes25Pattern.containsMatchIn(id) || HighRes25Pattern.containsMatchIn(displayName) -> 25
        else -> 0
    }

    /** True when the lens represents a high-resolution (25 / 32 / 50 / 200 MP) sensor mode. */
    internal fun isHighResLens(lens: LensCapability): Boolean = highResTier(lens.id, lens.displayName) > 0

    /** True when the lens represents a verified hardware in-sensor-zoom profile route. */
    internal fun isHardwareIszLens(lens: LensCapability): Boolean {
        val id = lens.id.trim()
        val name = lens.displayName.trim()
        return id.contains("ISZ", ignoreCase = true) ||
            name.contains("ISZ", ignoreCase = true) ||
            IszIdPattern.matches(id)
    }

    /** True when the group represents a verified hardware in-sensor-zoom profile route. */
    fun isHardwareIsz(group: PhysicalLensGroup): Boolean =
        group.lenses.any(::isHardwareIszLens)

    /** Infers the nominal optical zoom factor of a lens group relative to 1x main. */
    fun baseZoomOf(group: PhysicalLensGroup): Float {
        val sample = group.lenses.firstOrNull { !it.id.startsWith("H", ignoreCase = true) }
            ?: group.lenses.firstOrNull()
            ?: return 1f
        val id = sample.id.trim().uppercase().removePrefix("H")
        val name = sample.displayName.trim().uppercase().removePrefix("H")
        return when {
            id == "Z170" -> 7.0f
            id == "Z340" -> 14.0f
            id.startsWith("0.5") || name.contains("0.5") -> 0.5f
            id == "UW" || id.startsWith("0.6") || name.contains("0.6") || id == "0.6X" -> 0.6f
            id == "1X" || name.startsWith("1X") || name.startsWith("1×") -> 1.0f
            else -> ZoomLabelPattern.find(id)?.groupValues?.get(1)?.toFloatOrNull()
                ?: ZoomLabelPattern.find(name)?.groupValues?.get(1)?.toFloatOrNull()
                ?: 1.0f
        }.coerceIn(0.4f, 16.0f)
    }

    /** Builds sorted optical/ISZ anchors for all rear physical lens groups (skips front selfie). */
    fun anchors(
        groups: List<PhysicalLensGroup>,
        selectedLensId: String,
        profileId: String,
        preferredVariants: Map<String, String>
    ): List<ZoomAnchor> {
        val rear = groups.filterNot { g ->
            g.label.equals("SELF", ignoreCase = true) ||
                g.label.equals("FRONT", ignoreCase = true) ||
                g.lenses.all {
                    it.id.equals("SELF", ignoreCase = true) ||
                        it.id.startsWith("HSELF", ignoreCase = true) ||
                        it.id.equals("F1x", ignoreCase = true) ||
                        it.displayName.contains("Front", ignoreCase = true)
                }
        }
        return rear.flatMap { group ->
            val (iszLenses, nonIszLenses) = group.lenses.partition(::isHardwareIszLens)
            buildList {
                if (nonIszLenses.isNotEmpty()) {
                    val baseGroup = if (iszLenses.isEmpty()) group else group.copy(lenses = nonIszLenses)
                    val rep = baseGroup.representative(selectedLensId, profileId, preferredVariants)
                    add(ZoomAnchor(baseGroup, baseZoomOf(baseGroup), rep.id, isHardwareIsz = false))
                }
                iszLenses.forEach { iszLens ->
                    val iszGroup = PhysicalLensGroup("isz:${group.id}:${iszLens.id}", iszLens.displayName, listOf(iszLens))
                    add(ZoomAnchor(iszGroup, baseZoomOf(iszGroup), iszLens.id, isHardwareIsz = true))
                }
            }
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

        // Preserve high-res tier (e.g. H1x -> H3.5x, Q35 -> Q85, 1xF -> 3xF, 1x 50MP -> 3x 50MP) across optical lenses.
        val currentLens = currentAnchor?.group?.lenses?.firstOrNull { it.id == currentLensId }
        val currentTier = currentLens?.let { highResTier(it.id, it.displayName) } ?: highResTier(currentLensId)
        val targetLensId = when {
            currentAnchor == chosen -> currentLensId
            currentTier > 0 ->
                chosen.group.lenses.firstOrNull { highResTier(it.id, it.displayName) == currentTier }?.id
                    ?: chosen.group.lenses.firstOrNull { isHighResLens(it) }?.id
                    ?: chosen.representativeLensId
            else -> chosen.representativeLensId
        }
        val rawDigital = (target / chosen.baseZoom).coerceIn(1f, MAX_TOTAL_ZOOM)
        val digital = if (abs(rawDigital - 1f) < 0.015f) 1f else rawDigital
        val actualTotal = chosen.baseZoom * digital
        return ZoomResolution(
            lensId = targetLensId,
            baseZoom = chosen.baseZoom,
            digitalFactor = digital,
            totalZoom = actualTotal,
            isHardwareIsz = digital <= 1.001f && chosen.isHardwareIsz
        )
    }

    /** Computes quick-tap zoom presets (optical stops + crisp digital milestones up to 20x). */
    fun classicStops(optics: List<Pair<Float, Int>>, maxZoom: Float): Map<Int, Float> {
        val usable = optics.filter { it.first > 0 && it.second > 0 }.sortedBy { it.first }
        return listOf(28, 35, 50, 75, 85, 135).mapNotNull { mm ->
            val lens = usable.lastOrNull { it.second <= mm } ?: return@mapNotNull null
            val zoom = lens.first * mm / lens.second
            if (zoom > maxZoom || usable.any { it.first > lens.first && it.first <= zoom }) null
            else mm to zoom
        }.toMap()
    }

    /**
     * Native-style zoom bar stops derived dynamically from the device's rear lenses.
     * Includes `3×` only when there is no optical telephoto (`>= 2.4×`), and includes `7×`
     * only when a verified hardware ISZ route exists in the `6.0×..7.8×` range.
     */
    fun barStops(anchors: List<ZoomAnchor>): List<Float> {
        val maxZ = maxZoom(anchors)
        val out = linkedSetOf<Float>()
        anchors.forEach { out.add(roundStop(it.baseZoom)) }
        if (maxZ >= 2.0f && out.none { abs(it - 2.0f) < 0.25f }) out.add(2.0f)
        val hasTele = anchors.any { it.baseZoom >= 2.4f }
        if (!hasTele && maxZ >= 3.0f && out.none { abs(it - 3.0f) < 0.35f }) out.add(3.0f)
        val has6xIsz = anchors.any { it.isHardwareIsz && it.baseZoom in 5.5f..6.5f }
        if (!has6xIsz && maxZ >= 5.0f && out.none { abs(it - 5.0f) < 0.5f }) out.add(5.0f)
        val has7xIsz = anchors.any { it.isHardwareIsz && it.baseZoom in 6.6f..7.8f }
        if (has7xIsz && out.none { abs(it - 7.0f) < 0.6f }) out.add(7.0f)
        if (maxZ >= 10.0f && out.none { abs(it - 10.0f) < 1.0f }) out.add(10.0f)
        return out.sorted()
    }

    /** Formats a stop label for the compact native-style zoom pill (`1×`/`2` or `24mm`/`48`). */
    fun formatStopLabel(stop: Float, active: Boolean, focalMm: Int?, useFocalMm: Boolean): String {
        if (useFocalMm && focalMm != null) {
            return if (active) "${focalMm}mm" else "$focalMm"
        }
        val rounded = (stop * 10f).roundToInt() / 10f
        val num = if (rounded >= 10f || abs(rounded - rounded.roundToInt()) < 0.05f) {
            rounded.roundToInt().toString()
        } else {
            String.format(java.util.Locale.US, "%.1f", rounded)
        }
        return if (active) "${num}×" else num
    }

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
