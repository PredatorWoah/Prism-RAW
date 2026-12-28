package com.rawr.camera.storage

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri

internal data class CaptureFile(
    val uri: Uri,
    val folder: String,
    val name: String,
    val bytes: Long,
    val time: Long,
    val width: Int = 0,
    val height: Int = 0,
    val rotation: Int = 0,
    val relativePath: String = "",
    val mimeType: String = ""
) {
    val raw get() = name.endsWith(".dng", true)
    val storageLabel: String
        get() = when {
            relativePath.isNotBlank() -> "Phone storage/${relativePath.trimEnd('/')}"
            folder.contains('/') -> "Phone storage/${folder.substringAfter('/').trimEnd('/')}"
            else -> "Phone storage/DCIM/Camera"
        }
}

internal data class RawrCaptureMedia(
    val jpg: CaptureFile?,
    val dng: CaptureFile?,
    val burstGroupId: String? = null,
    val burstItems: List<RawrCaptureMedia> = emptyList()
) {
    val preview = requireNotNull(jpg ?: dng)
    val files = listOfNotNull(jpg, dng)
    val format = if (files.size == 2) "RAW + JPG" else if (dng != null) "RAW" else "JPG"
    val isPaired: Boolean get() = jpg != null && dng != null
    val isRawOnly: Boolean get() = dng != null && jpg == null
    val id: String get() = preview.uri.toString()
    val burstCount: Int get() = if (burstItems.size > 1) burstItems.size else 1
    val isBurst: Boolean get() = burstCount > 1
}

private val BurstStemPattern = Regex("""^(.*_BURST\d*)(?:_\d+)?$""", RegexOption.IGNORE_CASE)

/** Pair matching JPG + DNG files sharing the exact same folder and filename stem. */
internal fun pairCaptures(rows: List<CaptureFile>, limit: Int): List<RawrCaptureMedia> {
    val groups = linkedMapOf<Pair<String, String>, MutableList<CaptureFile>>()
    for (row in rows) {
        if (!row.raw && !row.name.endsWith(".jpg", true)) continue
        val base = row.name.substringBeforeLast('.').lowercase()
        if (!base.startsWith("prism_") && !base.startsWith("rawr_")) continue
        groups.getOrPut(row.folder to base) { mutableListOf() }.add(row)
    }
    return groups.values.flatMap { files ->
        if (files.size == 2 && files.first().raw != files.last().raw) {
            listOf(RawrCaptureMedia(files.first { !it.raw }, files.first { it.raw }))
        } else {
            files.map { if (it.raw) RawrCaptureMedia(null, it) else RawrCaptureMedia(it, null) }
        }
    }.sortedByDescending { entry -> entry.files.maxOf { it.time } }.take(limit.coerceAtLeast(0))
}

/**
 * Groups consecutive burst captures that share a burst stem or were captured within
 * [windowMs] of each other in the same folder. Singletons remain unchanged.
 */
internal fun groupBursts(entries: List<RawrCaptureMedia>, windowMs: Long = 900L): List<RawrCaptureMedia> {
    if (entries.size <= 1) return entries
    val sorted = entries.sortedByDescending { it.preview.time }
    val out = mutableListOf<RawrCaptureMedia>()
    var i = 0
    while (i < sorted.size) {
        val head = sorted[i]
        val headStem = BurstStemPattern.matchEntire(head.preview.name.substringBeforeLast('.'))?.groupValues?.get(1)
        val cluster = mutableListOf(head)
        var j = i + 1
        while (j < sorted.size) {
            val prev = cluster.last()
            val next = sorted[j]
            val sameFolder = prev.preview.folder == next.preview.folder
            val nextStem = BurstStemPattern.matchEntire(next.preview.name.substringBeforeLast('.'))?.groupValues?.get(1)
            val stemMatch = headStem != null && headStem.equals(nextStem, ignoreCase = true)
            val timeMatch = (prev.preview.time - next.preview.time) in 0L..windowMs
            if (sameFolder && (stemMatch || timeMatch)) {
                cluster.add(next)
                j++
            } else {
                break
            }
        }
        if (cluster.size > 1) {
            val groupId = headStem ?: "burst_${head.preview.time}"
            out.add(head.copy(burstGroupId = groupId, burstItems = cluster))
        } else {
            out.add(head)
        }
        i = j
    }
    return out
}

/** Lightweight favorites store persisted locally per capture key (filename/URI). */
internal class GalleryFavoritesStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("gallery_favorites", Context.MODE_PRIVATE)

    fun load(): Set<String> = prefs.getStringSet(KEY_FAVORITES, emptySet()).orEmpty().toSet()

    fun toggle(key: String, current: Set<String>): Set<String> {
        val next = if (key in current) current - key else current + key
        prefs.edit { putStringSet(KEY_FAVORITES, next) }
        return next
    }

    companion object {
        private const val KEY_FAVORITES = "favorites"
        fun keyOf(shot: RawrCaptureMedia): String = shot.preview.name.substringBeforeLast('.').lowercase()
    }
}

class GalleryMediaStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("gallery_thumbnail", Context.MODE_PRIVATE)

    fun rememberPublishedCapture(uri: Uri) {
        prefs.edit { putString("latest_jpeg_uri", uri.toString()) }
    }

    fun rememberPublishedJpeg(uri: Uri) = rememberPublishedCapture(uri)

    internal fun queryRecentRawrCaptures(limit: Int = 80): List<RawrCaptureMedia> {
        if (limit <= 0) return emptyList()
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf(
            "_id", "_display_name", "volume_name", "relative_path", "_size",
            "datetaken", "date_added", "width", "height", "orientation", "mime_type"
        )
        val patterns = arrayOf("PRISM_%.jpg", "PRISM_%.dng", "RAWR_%.jpg", "RAWR_%.dng")
        val selection = patterns.joinToString(" OR ", "(", ") AND is_pending = 0") { "_display_name LIKE ?" }
        val files = mutableListOf<CaptureFile>()
        runCatching {
            context.contentResolver.query(collection, columns, selection, patterns, "date_added DESC, _id DESC")?.use { cursor ->
                while (files.size < limit * 4 && cursor.moveToNext()) {
                    val volume = cursor.getString(2) ?: MediaStore.VOLUME_EXTERNAL
                    val relPath = cursor.getString(3).orEmpty()
                    val uri = android.content.ContentUris.withAppendedId(
                        MediaStore.Images.Media.getContentUri(volume),
                        cursor.getLong(0)
                    )
                    files.add(
                        CaptureFile(
                            uri = uri,
                            folder = "$volume/$relPath",
                            name = cursor.getString(1) ?: continue,
                            bytes = cursor.getLong(4),
                            time = cursor.getLong(5).takeIf { it > 0 } ?: (cursor.getLong(6) * 1000),
                            width = cursor.getInt(7),
                            height = cursor.getInt(8),
                            rotation = cursor.getInt(9),
                            relativePath = relPath,
                            mimeType = cursor.getString(10).orEmpty()
                        )
                    )
                }
            }
        }.onFailure {
            Log.w("PrismGallery", "queryRecentRawrCaptures failed", it)
        }
        return pairCaptures(files, limit)
    }

    fun findLatestRawrImage(): Uri? = queryRecentRawrCaptures(2).firstOrNull()?.preview?.uri ?: rememberedJpeg()

    private fun rememberedJpeg(): Uri? =
        prefs.getString("latest_jpeg_uri", null)?.toUri()?.takeIf { remembered ->
            runCatching { context.contentResolver.openFileDescriptor(remembered, "r")?.use { true } ?: false }.getOrDefault(false)
        }

    /** True for DNG content (loadThumbnail cannot decode most RAWs). */
    fun isDng(uri: Uri): Boolean {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (mime == "image/x-adobe-dng" || mime == "image/dng" || mime == "image/x-dng") return true
        if (uri.lastPathSegment?.endsWith(".dng", ignoreCase = true) == true) return true
        return runCatching {
            context.contentResolver.query(uri, arrayOf("_display_name"), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.endsWith(".dng", ignoreCase = true) == true else false
            } ?: false
        }.getOrDefault(false)
    }
}
