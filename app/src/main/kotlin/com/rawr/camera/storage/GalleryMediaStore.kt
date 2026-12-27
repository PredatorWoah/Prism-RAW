package com.rawr.camera.storage

import androidx.core.content.edit
import android.content.Context
import android.net.Uri
import android.provider.MediaStore

internal data class CaptureFile(
    val uri: Uri, val folder: String, val name: String, val bytes: Long, val time: Long,
    val width: Int = 0, val height: Int = 0, val rotation: Int = 0
) {
    val raw get() = name.endsWith(".dng", true)
}

internal data class RawrCaptureMedia(val jpg: CaptureFile?, val dng: CaptureFile?) {
    val preview = requireNotNull(jpg ?: dng)
    val files = listOfNotNull(jpg, dng)
    val format = if (files.size == 2) "DNG + JPG" else if (dng != null) "DNG" else "JPG"
}

// Keep duplicates separate. Never pair two different directories or volumes for deletion.
internal fun pairCaptures(rows: List<CaptureFile>, limit: Int): List<RawrCaptureMedia> {
    val groups = linkedMapOf<Pair<String, String>, MutableList<CaptureFile>>()
    for (row in rows) {
        if (!row.raw && !row.name.endsWith(".jpg", true)) continue
        val base = row.name.substringBeforeLast('.').lowercase()
        if (!base.startsWith("prism_") && !base.startsWith("rawr_")) continue
        groups.getOrPut(row.folder to base) { mutableListOf() }.add(row)
    }
    return groups.values.flatMap { files ->
        if (files.size == 2 && files.first().raw != files.last().raw)
            listOf(RawrCaptureMedia(files.first { !it.raw }, files.first { it.raw }))
        else files.map { if (it.raw) RawrCaptureMedia(null, it) else RawrCaptureMedia(it, null) }
    }.sortedByDescending { entry -> entry.files.maxOf { it.time } }.take(limit.coerceAtLeast(0))
}

class GalleryMediaStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("gallery_thumbnail", Context.MODE_PRIVATE)

    fun rememberPublishedJpeg(uri: Uri) {
        prefs.edit { putString("latest_jpeg_uri", uri.toString()) }
    }

    internal fun queryRecentRawrCaptures(limit: Int = 60): List<RawrCaptureMedia> {
        if (limit <= 0) return emptyList()
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val columns = arrayOf("_id", "_display_name", "volume_name", "relative_path", "_size",
            "datetaken", "date_added", "width", "height", "orientation")
        val patterns = arrayOf("PRISM_%.jpg", "PRISM_%.dng", "RAWR_%.jpg", "RAWR_%.dng")
        val selection = patterns.joinToString(" OR ", "(", ") AND is_pending = 0") { "_display_name LIKE ?" }
        val files = mutableListOf<CaptureFile>()
        context.contentResolver.query(collection, columns, selection, patterns, "date_added DESC, _id DESC")?.use { cursor ->
            while (files.size < limit * 4 && cursor.moveToNext()) {
                val volume = cursor.getString(2) ?: MediaStore.VOLUME_EXTERNAL
                val uri = android.content.ContentUris.withAppendedId(MediaStore.Images.Media.getContentUri(volume), cursor.getLong(0))
                files.add(CaptureFile(uri, "$volume/${cursor.getString(3)}", cursor.getString(1) ?: continue,
                    cursor.getLong(4), cursor.getLong(5).takeIf { it > 0 } ?: (cursor.getLong(6) * 1000),
                    cursor.getInt(7), cursor.getInt(8), cursor.getInt(9)))
            }
        }
        return pairCaptures(files, limit)
    }

    fun findLatestRawrImage(): Uri? = queryRecentRawrCaptures(2).firstOrNull()?.preview?.uri ?: rememberedJpeg()

    private fun rememberedJpeg(): Uri? =
        prefs.getString("latest_jpeg_uri", null)?.let(Uri::parse)?.takeIf { remembered ->
            runCatching { context.contentResolver.openFileDescriptor(remembered, "r")?.use { true } ?: false }.getOrDefault(false)
        }

    /** True for DNG content (loadThumbnail cannot decode most RAWs). */
    fun isDng(uri: Uri): Boolean =
        context.contentResolver.getType(uri)?.let { it == "image/x-adobe-dng" || it == "image/dng" || it == "image/x-dng" } == true
}
