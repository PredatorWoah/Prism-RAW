package com.rawr.camera.update

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rawr.camera.BuildConfig
import com.rawr.camera.settings.ui.GlassButtonTone
import com.rawr.camera.settings.ui.SettingsGlassButton
import com.rawr.camera.ui.CaptureMono
import com.rawr.camera.ui.LocalPalette
import com.rawr.camera.ui.prismGlassBorderBrush
import com.rawr.camera.ui.prismGlassFillBrush
import com.rawr.camera.ui.prismTrackBrush
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private sealed interface UpdaterDialogState {
    data object Idle : UpdaterDialogState
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : UpdaterDialogState
    data class Ready(val apkFile: File, val needsPermission: Boolean) : UpdaterDialogState
    data class Failed(val message: String) : UpdaterDialogState
}

@Composable
internal fun PrismUpdateDialog(
    release: PrismReleaseInfo,
    onDismiss: () -> Unit,
    onSkipVersion: (String) -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var state by remember(release.tagName) { mutableStateOf<UpdaterDialogState>(UpdaterDialogState.Idle) }
    var downloadJob by remember(release.tagName) { mutableStateOf<Job?>(null) }

    fun launchInstaller(apkFile: File) {
        if (!PrismUpdater.canInstallPackages(context)) {
            state = UpdaterDialogState.Ready(apkFile, needsPermission = true)
            context.startActivity(PrismUpdater.unknownSourcesSettingsIntent(context))
            return
        }
        state = UpdaterDialogState.Ready(apkFile, needsPermission = false)
        runCatching {
            context.startActivity(PrismUpdater.installApkIntent(context, apkFile))
        }.onFailure { err ->
            state = UpdaterDialogState.Failed(err.message ?: "Unable to launch package installer")
        }
    }

    fun startDownload() {
        downloadJob?.cancel()
        state = UpdaterDialogState.Downloading(0L, release.apkSizeBytes)
        downloadJob = scope.launch {
            try {
                val apkFile = PrismUpdater.downloadApk(context, release) { done, total ->
                    state = UpdaterDialogState.Downloading(done, total)
                }
                if (PrismUpdater.canInstallPackages(context)) {
                    state = UpdaterDialogState.Ready(apkFile, needsPermission = false)
                    runCatching { context.startActivity(PrismUpdater.installApkIntent(context, apkFile)) }
                } else {
                    state = UpdaterDialogState.Ready(apkFile, needsPermission = true)
                }
            } catch (_: CancellationException) {
                state = UpdaterDialogState.Idle
            } catch (t: Throwable) {
                state = UpdaterDialogState.Failed(t.message ?: "Download failed")
            }
        }
    }

    val shape = RoundedCornerShape(26.dp)
    val sizeText = if (release.apkSizeBytes > 0L) {
        String.format(Locale.US, "%.1f MB", release.apkSizeBytes / (1024.0 * 1024.0))
    } else {
        "ARM64 APK"
    }

    Dialog(
        onDismissRequest = {
            if (state !is UpdaterDialogState.Downloading) onDismiss()
        },
        properties = DialogProperties(dismissOnClickOutside = state !is UpdaterDialogState.Downloading)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("prism_update_dialog")
                .clip(shape)
                .background(Color(0xF513141B), shape)
                .border(BorderStroke(1.1.dp, prismGlassBorderBrush(0.88f)), shape)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Update Available",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "${release.title} · $sizeText",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.70f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .background(prismGlassFillBrush(0.95f), CircleShape)
                        .border(0.85.dp, prismGlassBorderBrush(0.85f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${BuildConfig.RELEASE_VERSION_NAME} → ${release.versionName}",
                        fontFamily = CaptureMono,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = LocalPalette.current.accent
                    )
                }
            }

            if (release.changelog.isNotBlank()) {
                val changelogShape = RoundedCornerShape(16.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 210.dp)
                        .background(Color.White.copy(alpha = 0.05f), changelogShape)
                        .border(0.75.dp, Color.White.copy(alpha = 0.12f), changelogShape)
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        text = release.changelog,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.86f)
                    )
                }
            }

            when (val current = state) {
                UpdaterDialogState.Idle -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        SettingsGlassButton(
                            text = "Skip",
                            tone = GlassButtonTone.Subtle,
                            compact = true,
                            onClick = { onSkipVersion(release.tagName) }
                        )
                        SettingsGlassButton(
                            text = "Later",
                            tone = GlassButtonTone.Default,
                            compact = true,
                            onClick = onDismiss
                        )
                        SettingsGlassButton(
                            text = "Update Now",
                            tone = GlassButtonTone.Primary,
                            compact = true,
                            onClick = ::startDownload
                        )
                    }
                }
                is UpdaterDialogState.Downloading -> {
                    val fraction = if (current.totalBytes > 0L) {
                        (current.downloadedBytes.toFloat() / current.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val dlMb = String.format(Locale.US, "%.1f", current.downloadedBytes / (1024.0 * 1024.0))
                    val totMb = if (current.totalBytes > 0L) {
                        String.format(Locale.US, " / %.1f MB", current.totalBytes / (1024.0 * 1024.0))
                    } else " MB"
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Downloading APK…",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                            Text(
                                text = "$dlMb$totMb",
                                fontFamily = CaptureMono,
                                style = MaterialTheme.typography.labelMedium,
                                color = LocalPalette.current.accent
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction.coerceAtLeast(0.03f))
                                    .fillMaxHeight()
                                    .background(prismTrackBrush())
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        SettingsGlassButton(
                            text = "Cancel",
                            tone = GlassButtonTone.Default,
                            compact = true,
                            onClick = { downloadJob?.cancel() }
                        )
                    }
                }
                is UpdaterDialogState.Ready -> {
                    Text(
                        text = if (current.needsPermission) {
                            "Allow 'Install unknown apps' for Prism RAW, then tap Install Now."
                        } else {
                            "Update APK downloaded and ready to install."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        SettingsGlassButton(
                            text = "Close",
                            tone = GlassButtonTone.Subtle,
                            compact = true,
                            onClick = onDismiss
                        )
                        SettingsGlassButton(
                            text = if (current.needsPermission) "Allow & Install" else "Install Now",
                            tone = GlassButtonTone.Primary,
                            compact = true,
                            onClick = { launchInstaller(current.apkFile) }
                        )
                    }
                }
                is UpdaterDialogState.Failed -> {
                    Text(
                        text = current.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        SettingsGlassButton(
                            text = "GitHub",
                            tone = GlassButtonTone.Subtle,
                            compact = true,
                            onClick = { uriHandler.openUri(release.htmlUrl) }
                        )
                        SettingsGlassButton(
                            text = "Retry",
                            tone = GlassButtonTone.Primary,
                            compact = true,
                            onClick = ::startDownload
                        )
                    }
                }
            }
        }
    }
}
