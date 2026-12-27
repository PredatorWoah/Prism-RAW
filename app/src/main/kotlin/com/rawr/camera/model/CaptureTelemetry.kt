package com.rawr.camera.model

data class DiagnosticsTelemetry(
    val cameraId: String = "",
    val physicalCameraId: String = "",
    val rawWidth: Int = 0,
    val rawHeight: Int = 0,
    val keptWidth: Int = 0,
    val keptHeight: Int = 0,
    val rawCpuIngress: Boolean = false,
    val afState: Int? = null,
    val zslTotal: Int = 0,
    val zslReady: Int = 0,
    val zslPinned: Int = 0,
    val zslFree: Int = 0,
    val zslUsedBytes: Long = 0L
)

/** Only values displayed in the compact monitor; this stream is collected inside the monitor slot. */
data class CaptureMonitorState(
    val exposureMode: ExposureMode,
    val whiteBalanceTemperatureK: Int,
    val whiteBalanceTint: Int,
    val exposureApplied: ExposureAppliedState,
    val focusDiopters: Float?,
    val rawFps: Double?,
    val viewfinderFps: Double?,
    val sensitivityBoost: Int?
)

fun CaptureUiState.monitorProjection() = CaptureMonitorState(
    exposureControl.mode, whiteBalanceTemperatureK, whiteBalanceTint, exposureApplied,
    focus.appliedFocusDiopters, rawFps, viewfinderFps, sensitivityBoost
)

/** Excludes observation fields that have dedicated render slots. Applied control seeds are retained. */
fun CaptureUiState.controlProjection(): CaptureUiState = copy(
    rawFps = null,
    viewfinderFps = null,
    sensitivityBoost = null,
    faceDetections = emptyList(),
    diagnostics = DiagnosticsTelemetry()
)
