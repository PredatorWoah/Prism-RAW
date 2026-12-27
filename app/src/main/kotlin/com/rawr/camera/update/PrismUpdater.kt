package com.rawr.camera.update

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.net.toUri
import com.rawr.camera.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

internal data class PrismReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val changelog: String,
    val apkUrl: String,
    val apkName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

internal sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: PrismReleaseInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

internal object PrismUpdater {
    const val LATEST_RELEASE_API = "https://api.github.com/repos/PredatorWoah/Prism-RAW/releases/latest"
    const val RELEASES_WEB_URL = "https://github.com/PredatorWoah/Prism-RAW/releases/latest"

    private const val PREFS_NAME = "prism_updater"
    private const val KEY_LAST_CHECKED_MS = "last_checked_ms"
    private const val KEY_DISMISSED_TAG = "dismissed_tag"
    private const val CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 12_000

    fun isTrustedDownloadUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return host == "github.com" || host == "api.github.com" || host.endsWith(".githubusercontent.com")
    }

    internal data class ParsedVersion(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val prismPatch: Int
    ) : Comparable<ParsedVersion> {
        override fun compareTo(other: ParsedVersion): Int {
            if (major != other.major) return major.compareTo(other.major)
            if (minor != other.minor) return minor.compareTo(other.minor)
            if (patch != other.patch) return patch.compareTo(other.patch)
            return prismPatch.compareTo(other.prismPatch)
        }
    }

    internal fun parseVersion(raw: String): ParsedVersion? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isEmpty()) return null
        val match = Regex("""^(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:[-.]prism\.(\d+))?""").find(cleaned)
            ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: 0
        val patch = match.groupValues[3].toIntOrNull() ?: 0
        val prismPatch = match.groupValues[4].toIntOrNull() ?: 0
        return ParsedVersion(major, minor, patch, prismPatch)
    }

    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remote = parseVersion(remoteTag) ?: return false
        val local = parseVersion(currentVersion) ?: return false
        return remote > local
    }

    fun parseLatestReleaseJson(json: String): PrismReleaseInfo? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) return null
        val tagName = root.optString("tag_name").trim()
        if (tagName.isEmpty()) return null
        val assets = root.optJSONArray("assets") ?: return null
        var preferredApk: JSONObject? = null
        var fallbackApk: JSONObject? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").trim()
            val url = asset.optString("browser_download_url").trim()
            if (!name.endsWith(".apk", ignoreCase = true) || !isTrustedDownloadUrl(url)) continue
            if (name.contains("debug", ignoreCase = true)) continue
            if (name.contains("prism", ignoreCase = true) && name.contains("arm64", ignoreCase = true)) {
                preferredApk = asset
                break
            }
            if (fallbackApk == null) fallbackApk = asset
        }
        val chosen = preferredApk ?: fallbackApk ?: return null
        val apkName = chosen.optString("name").trim().substringAfterLast('/')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (!apkName.endsWith(".apk", ignoreCase = true)) return null
        val apkUrl = chosen.optString("browser_download_url").trim()
        val versionName = tagName.removePrefix("v").removePrefix("V")
        val title = root.optString("name").trim().ifEmpty { "Prism RAW $versionName" }
        val changelog = root.optString("body").trim()
        val htmlUrl = root.optString("html_url").trim().takeIf(::isTrustedDownloadUrl) ?: RELEASES_WEB_URL
        return PrismReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            title = title,
            changelog = changelog,
            apkUrl = apkUrl,
            apkName = apkName,
            apkSizeBytes = chosen.optLong("size", 0L).coerceAtLeast(0L),
            htmlUrl = htmlUrl
        )
    }

    fun shouldAutoCheckOnBoot(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST_CHECKED_MS, 0L)
        return last == 0L || (nowMs - last) >= CHECK_INTERVAL_MS
    }

    fun recordChecked(context: Context, nowMs: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putLong(KEY_LAST_CHECKED_MS, nowMs)
        }
    }

    fun isTagDismissed(context: Context, tagName: String): Boolean {
        val dismissed = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DISMISSED_TAG, null)
        return dismissed != null && dismissed == tagName
    }

    fun dismissTag(context: Context, tagName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            putString(KEY_DISMISSED_TAG, tagName)
        }
    }

    fun clearDismissed(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            remove(KEY_DISMISSED_TAG)
        }
    }

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.RELEASE_VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Prism-RAW/$currentVersion")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    return@runCatching UpdateCheckResult.Error("GitHub returned HTTP $code")
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val release = parseLatestReleaseJson(body)
                    ?: return@runCatching UpdateCheckResult.UpToDate(currentVersion)
                if (isNewerVersion(release.tagName, currentVersion)) {
                    UpdateCheckResult.UpdateAvailable(release)
                } else {
                    UpdateCheckResult.UpToDate(currentVersion)
                }
            } finally {
                connection.disconnect()
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.message ?: "Unable to reach GitHub")
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: PrismReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        require(isTrustedDownloadUrl(release.apkUrl)) { "Untrusted update URL" }
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        updatesDir.listFiles()?.forEach { old -> if (old.isFile) old.delete() }
        val partFile = File(updatesDir, "${release.apkName}.part")
        val finalFile = File(updatesDir, release.apkName)

        var currentUrl = release.apkUrl
        var connection: HttpURLConnection? = null
        for (hop in 0..5) {
            require(isTrustedDownloadUrl(currentUrl)) { "Redirect to untrusted host" }
            val next = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = 30_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Prism-RAW/${BuildConfig.RELEASE_VERSION_NAME}")
            }
            val code = next.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = next.getHeaderField("Location").orEmpty()
                next.disconnect()
                check(location.isNotEmpty() && hop < 5) { "Broken update redirect" }
                currentUrl = URL(URL(currentUrl), location).toString()
                continue
            }
            connection = next
            break
        }
        val activeConn = checkNotNull(connection) { "Too many redirects" }
        try {
            val code = activeConn.responseCode
            check(code in 200..299) { "Download failed (HTTP $code)" }
            val total = activeConn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            var downloaded = 0L
            onProgress(0L, total)
            activeConn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                    output.fd.sync()
                }
            }
            check(partFile.length() > 1_000_000L) { "Downloaded APK is incomplete" }
            val magic = partFile.inputStream().use { s ->
                val b = ByteArray(4)
                if (s.read(b) == 4) b else ByteArray(0)
            }
            check(
                magic.size == 4 &&
                    magic[0] == 0x50.toByte() &&
                    magic[1] == 0x4B.toByte() &&
                    magic[2] == 0x03.toByte() &&
                    magic[3] == 0x04.toByte()
            ) {
                partFile.delete()
                "Downloaded file is not a valid APK"
            }
            if (finalFile.exists()) finalFile.delete()
            check(partFile.renameTo(finalFile)) { "Could not stage downloaded APK" }
            finalFile
        } catch (t: Throwable) {
            partFile.delete()
            throw t
        } finally {
            activeConn.disconnect()
        }
    }

    fun canInstallPackages(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun unknownSourcesSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun installApkIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
