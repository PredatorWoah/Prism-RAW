package com.rawr.camera.settings.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.net.toUri
import com.rawr.camera.BuildConfig
import com.rawr.camera.settings.architecture.*
import com.rawr.camera.settings.model.*
import com.rawr.camera.update.PrismReleaseInfo
import com.rawr.camera.update.PrismUpdateDialog
import com.rawr.camera.update.PrismUpdater
import com.rawr.camera.update.UpdateCheckResult
import kotlinx.coroutines.launch

@Composable
internal fun AboutSettings() {
    var showLicenses by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf("Tap to check GitHub Releases") }
    var checking by remember { mutableStateOf(false) }
    var availableRelease by remember { mutableStateOf<PrismReleaseInfo?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    SettingsPageContainer(testTag = SettingsTestTags.sectionRoot("About")) {
        SettingsGroup {
            SettingsRow(
                "Prism RAW",
                "Version ${BuildConfig.VERSION_NAME}",
                testTag = SettingsTestTags.row("About", "app_version")
            )
            SettingDivider()
            SettingsRow(
                "Check for updates",
                updateStatus,
                enabled = !checking,
                testTag = SettingsTestTags.row("About", "check_updates"),
                onClick = {
                    if (checking) return@SettingsRow
                    checking = true
                    updateStatus = "Checking GitHub Releases…"
                    scope.launch {
                        when (val result = PrismUpdater.checkForUpdate()) {
                            is UpdateCheckResult.UpdateAvailable -> {
                                PrismUpdater.recordChecked(context)
                                PrismUpdater.clearDismissed(context)
                                updateStatus = "Update available: ${result.release.tagName}"
                                availableRelease = result.release
                            }
                            is UpdateCheckResult.UpToDate -> {
                                PrismUpdater.recordChecked(context)
                                updateStatus = "Up to date (${result.currentVersion})"
                            }
                            is UpdateCheckResult.Error -> {
                                updateStatus = "Check failed (${result.message})"
                            }
                        }
                        checking = false
                    }
                }
            )
            SettingDivider()
            SettingsRow(
                "Built on Rawr by adityawarmanfw",
                "github.com/adityawarmanfw/rawr",
                testTag = SettingsTestTags.row("About", "upstream"),
                onClick = { uriHandler.openUri("https://github.com/adityawarmanfw/rawr") }
            )
            SettingDivider()
            SettingsRow(
                "Prism RAW on GitHub",
                "PredatorWoah/Prism-RAW",
                testTag = SettingsTestTags.row("About", "fork"),
                onClick = { uriHandler.openUri("https://github.com/PredatorWoah/Prism-RAW") }
            )
            SettingDivider()
            SettingsRow(
                "Rawr Telegram community",
                "t.me/comrawr",
                testTag = SettingsTestTags.row("About", "telegram"),
                onClick = { uriHandler.openUri("https://t.me/comrawr") }
            )
            SettingDivider()
            SettingsRow(
                "License",
                "GNU GPL v3.0 only",
                testTag = SettingsTestTags.row("About", "license")
            )
            SettingDivider()
            SettingsRow(
                "Open-source licenses",
                "Third-party notices and full license texts",
                testTag = SettingsTestTags.row("About", "licenses"),
                onClick = { showLicenses = true }
            )
        }
    }
    if (showLicenses) {
        LicensesDialog(onDismiss = { showLicenses = false })
    }
    availableRelease?.let { release ->
        PrismUpdateDialog(
            release = release,
            onDismiss = { availableRelease = null },
            onSkipVersion = { tag ->
                PrismUpdater.dismissTag(context, tag)
                availableRelease = null
            }
        )
    }
}

@Composable
internal fun StorageSettings(state: SettingsUiState, onPickSaveDirectory: () -> Unit) {
    val id = state.values.saveLocationId
    val saveLocation =
        if (id.startsWith("storage.tree:")) {
            val uri = id.removePrefix("storage.tree:").toUri()
            android.net.Uri
                .decode(uri.lastPathSegment ?: "Selected folder")
                .substringAfterLast(':')
                .ifBlank { "Selected folder" }
        } else {
            state.capabilities.saveLocationChoices
                .firstOrNull { it.id == id }
                ?.label ?: "Unavailable"
        }
    SettingsPageContainer(testTag = SettingsTestTags.sectionRoot("Storage")) {
        SettingsGroup(
            description = "Photos and videos use this location. Choose any folder exposed by Android's system directory picker. Prism RAW keeps access after reboot."
        ) {
            SettingsRow(
                "Save Location",
                saveLocation,
                testTag = SettingsTestTags.row("Storage", "save_location"),
                onClick = onPickSaveDirectory
            )
        }
    }
}

@Composable
internal fun BackupSettings(onExportBackup: () -> Unit = {}, onImportBackup: () -> Unit = {}) {
    SettingsPageContainer(testTag = SettingsTestTags.sectionRoot("Backup")) {
        SettingsGroup(
            description = "Pick what goes in: settings, saved looks, lens profiles and LUT profiles, as one zip. " +
                "Save location and GPU driver stay on this phone."
        ) {
            SettingsRow(
                "Export Backup",
                "Zip",
                testTag = SettingsTestTags.row("Backup", "export_backup"),
                onClick = onExportBackup
            )
            SettingDivider()
            SettingsRow(
                "Import Backup",
                "Pick a zip, then choose what to restore",
                testTag = SettingsTestTags.row("Backup", "import_backup"),
                onClick = onImportBackup
            )
        }
    }
}
