package com.rawr.camera.ui

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import com.rawr.camera.architecture.CaptureQuickEvent
import com.rawr.camera.architecture.ToggleScope
import com.rawr.camera.fixtures.CaptureFixtures
import com.rawr.camera.fixtures.InMemoryCaptureScreenController
import com.rawr.camera.model.CaptureElement
import com.rawr.camera.model.CaptureMode
import com.rawr.camera.model.ControlArrangement
import com.rawr.camera.model.ControlSlot
import com.rawr.camera.model.DrawerEdge
import com.rawr.camera.model.DrawerPage
import com.rawr.camera.model.ExposureMode
import com.rawr.camera.model.GridMode
import com.rawr.camera.model.GlowColor
import com.rawr.camera.model.GlowStyle
import com.rawr.camera.model.FocusMode
import com.rawr.camera.model.HighlightQuickMode
import com.rawr.camera.model.LensCapability
import com.rawr.camera.model.ScopeType
import com.rawr.camera.model.TrayRow
import com.rawr.camera.model.WhiteBalanceMode
import com.rawr.camera.model.ViewfinderQuickState
import com.rawr.camera.settings.model.AutoKeyExposure
import com.rawr.camera.settings.model.CaptureSharpeningLevel
import com.rawr.camera.settings.model.AntiFlicker
import com.rawr.camera.settings.model.HighlightProtection
import com.rawr.camera.settings.model.RawrAeSettings
import com.rawr.camera.settings.model.RawrBalance
import com.rawr.camera.settings.model.RawrShutterLimit
import com.rawr.camera.settings.model.RawrMetering
import com.rawr.camera.model.physicalLensGroups
import com.rawr.camera.model.requestedCandidateIndexFor
import com.rawr.camera.model.capabilityFor
import com.rawr.camera.registerComposeTestActivity
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import com.rawr.camera.ui.controls.DrawerBaseHeight
import com.rawr.camera.ui.drawers.BottomDrawerHeight

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w384dp-h800dp")
class CaptureLayoutTest {
    init { registerComposeTestActivity() }

    @get:Rule val compose = createComposeRule()
    private val lenses = listOf("L14", "D14", "L35", "D35", "L85", "D85", "Z170", "Z340", "H14", "H35", "H85", "F35", "F85")
    private val controller = InMemoryCaptureScreenController(
        CaptureFixtures.baseline().copy(
            lenses = lenses.map { name ->
                val cameraId = when {
                    name.endsWith("14") -> "4"
                    name.endsWith("35") -> "3"
                    else -> "5"
                }
                LensCapability(name, name, cameraId = cameraId)
            },
            cameraProfileId = "vivo_x300_ultra"
        ),
        initialSelectedLensId = "L35"
    )
    private var preferredVariants by mutableStateOf(emptyMap<String, String>())
    private val compareLog = mutableListOf<Boolean>()
    private var quickState by mutableStateOf(ViewfinderQuickState(rawrAe = RawrAeSettings()))

    @After fun tearDown() = controller.close()

    private var systemFontScale by mutableStateOf(1f)

    /** Two looks, as a phone with no imported ones has: the first row of the Look drawer and strip shows both. */
    private val renderProfiles = com.rawr.camera.model.RenderProfileQuickState(
        options = listOf(
            com.rawr.camera.model.RenderProfileQuickOption(
                com.rawr.camera.model.RenderProfileSelection.BuiltIn(com.rawr.camera.settings.model.ColorRenderProfile.RawrBase), "PRISM NTRL"
            ),
            com.rawr.camera.model.RenderProfileQuickOption(
                com.rawr.camera.model.RenderProfileSelection.BuiltIn(com.rawr.camera.settings.model.ColorRenderProfile.SRgb), "SRGB"
            )
        )
    )
    private var activeProfiles by mutableStateOf(renderProfiles)

    private fun showCapture() {
        compose.setContent {
          androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                androidx.compose.ui.platform.LocalDensity.current.density, systemFontScale
            )
          ) {
            val state by controller.state.collectAsState()
            CaptureTheme {
                CaptureScreen(
                    state, controller::dispatch,
                    renderProfiles = activeProfiles,
                    quick = quickState.copy(lensVariants = preferredVariants),
                    onQuickEvent = { event ->
                        when (event) {
                            CaptureQuickEvent.ToggleRawrAe -> quickState = quickState.copy(rawrAe = quickState.rawrAe.copy(enabled = !quickState.rawrAeEnabled))
                            is CaptureQuickEvent.SetHighlightMode ->
                                quickState = quickState.copy(highlight = quickState.highlight.copy(mode = event.mode))
                            is CaptureQuickEvent.SetMetering -> quickState = quickState.copy(rawrAe = quickState.rawrAe.copy(metering = event.metering))
                            is CaptureQuickEvent.SetRawrAe -> quickState = quickState.copy(rawrAe = event.value)
                            is CaptureQuickEvent.SetMemSlots -> quickState = quickState.copy(memSlots = event.slots)
                            is CaptureQuickEvent.SetAntiFlicker -> quickState = quickState.copy(antiFlicker = event.value)
                            is CaptureQuickEvent.SetAutoMinFps ->
                                quickState = quickState.copy(deviceAe = quickState.deviceAe.copy(autoMinFpsId = event.id))
                            is CaptureQuickEvent.SetMaxPostGain ->
                                quickState = quickState.copy(deviceAe = quickState.deviceAe.copy(maxPostGainId = event.id))
                            is CaptureQuickEvent.SetHighlightProtection ->
                                quickState = quickState.copy(deviceAe = quickState.deviceAe.copy(highlightProtection = event.value))
                            is CaptureQuickEvent.SetAePriorityDisabled ->
                                quickState = quickState.copy(deviceAe = quickState.deviceAe.copy(aePriorityDisabled = event.disabled))
                            is CaptureQuickEvent.CompareLook -> compareLog += event.active
                            is CaptureQuickEvent.SetUltraHdr -> quickState = quickState.copy(ultraHdr = event.enabled)
                            is CaptureQuickEvent.SetArrangement -> quickState = quickState.copy(arrangement = event.arrangement)
                            is CaptureQuickEvent.SetLevelMeter -> quickState = quickState.copy(levelMeterEnabled = event.enabled)
                            is CaptureQuickEvent.SetFocusPeakingColor -> quickState = quickState.copy(focusPeakingColor = event.value)
                            is CaptureQuickEvent.SetMfLoupe -> quickState = quickState.copy(mfLoupe = event.value)
                            is CaptureQuickEvent.SetPreviewMagnification -> Unit
                            is CaptureQuickEvent.SetDynamicRange -> quickState = quickState.copy(dynamicRange = event.level)
                            is CaptureQuickEvent.SetCaptureSharpening -> quickState = quickState.copy(captureSharpening = event.level)
                            is CaptureQuickEvent.SetHighlightCompression ->
                                quickState = quickState.copy(highlight = quickState.highlight.copy(compression = event.value))
                            is CaptureQuickEvent.SetHighlightThreshold ->
                                quickState = quickState.copy(highlight = quickState.highlight.copy(threshold = event.value))
                            else -> Unit
                        }
                        if (event is CaptureQuickEvent.PreferLensVariant) {
                            val group = physicalLensGroups(state.capabilities.lenses)
                                .first { group -> group.lenses.any { it.id == event.lensId } }
                            preferredVariants = preferredVariants + (group.preferenceKey(state.capabilities.cameraProfileId) to event.lensId)
                        }
                    }
                )
            }
          }
        }
    }

    private fun tile(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
    private fun center() = compose.onNodeWithTag("obsidian_tools").performClick()

    @Test fun oneDockSwitchesPhotoAndProWithoutVideoMode() {
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.captureMode("Photo")).assertIsSelected()
        compose.onNodeWithTag("obsidian_pro").performClick().assertIsSelected()
        compose.onNodeWithTag(CaptureTestTags.captureMode("Video")).assertDoesNotExist()
        compose.onNodeWithTag(CaptureTestTags.VIDEO_RECORD).assertDoesNotExist()
        compose.onNodeWithTag(CaptureTestTags.captureMode("Photo")).performClick().assertIsSelected()
        compose.onNodeWithTag(CaptureTestTags.SHUTTER).assertIsDisplayed()
    }
    @Test fun heldLensDefersModeChangeUntilReleaseAndCanCancel() {
        showCapture()
        val photo = compose.onNodeWithTag(CaptureTestTags.captureMode("Photo"))
        val pro = compose.onNodeWithTag("obsidian_pro")
        photo.performTouchInput {
            down(center)
            advanceEventTime(360)
            moveTo(center + Offset(width.toFloat(), 0f))
        }
        photo.assertIsSelected()
        photo.performTouchInput { cancel() }
        photo.assertIsSelected()
        photo.performTouchInput {
            down(center)
            moveTo(center + Offset(width.toFloat(), 0f))
            up()
        }
        pro.assertIsSelected()
        pro.performTouchInput { longClick() }
        pro.assertIsSelected()
    }

    @Test fun glassCopiesOnlyForOverlappingSurfacesOrThumbnailReaders() {
        val camera = GlassCamera()
        camera.origin = Offset(10f, 40f)
        camera.bounds = androidx.compose.ui.unit.IntSize(300, 400)
        val key = Any()
        camera.surfaces[key] = androidx.compose.ui.geometry.Rect(30f, 440f, 260f, 490f)
        assertEquals(false, camera.needsFrame())
        camera.surfaces[key] = androidx.compose.ui.geometry.Rect(30f, 420f, 260f, 470f)
        assertEquals(true, camera.needsFrame())
        camera.surfaces.remove(key)
        assertEquals(false, camera.needsFrame())
        camera.thumbnailReaders++
        assertEquals(true, camera.needsFrame())
    }

    @Test fun raisedModeLensLeavesHitTargetsAndShutterInPlace() {
        showCapture()
        val photo = compose.onNodeWithTag(CaptureTestTags.captureMode("Photo"))
        val pro = compose.onNodeWithTag("obsidian_pro")
        val shutter = compose.onNodeWithTag(CaptureTestTags.SHUTTER)
        fun bounds() = listOf(photo, pro, shutter).map { it.fetchSemanticsNode().boundsInRoot }
        val original = bounds()
        photo.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(320)
        assertEquals(original, bounds())
        photo.performTouchInput { moveTo(center + Offset(width * .75f, 0f)) }
        compose.mainClock.advanceTimeBy(160)
        assertEquals(original, bounds())
        photo.performTouchInput { cancel() }
        photo.assertIsSelected()
        assertEquals(original, bounds())
    }

    @Test fun heldModeLensRetainsPointerBeyondRailAndAcrossEdges() {
        showCapture()
        val photo = compose.onNodeWithTag(CaptureTestTags.captureMode("Photo"))
        val pro = compose.onNodeWithTag("obsidian_pro")
        photo.performTouchInput {
            down(center)
            advanceEventTime(240)
            moveTo(center - Offset(0f, height * 1.6f))
            moveTo(center + Offset(width.toFloat(), -height * 1.4f))
            up()
        }
        pro.assertIsSelected()
        pro.performTouchInput {
            down(center)
            moveTo(center - Offset(width.toFloat(), 0f))
            moveTo(center - Offset(width.toFloat(), height * 1.5f))
            up()
        }
        photo.assertIsSelected()
    }

    @Test fun titaniumAccentAndThreeStopsRoundTripThroughSettings() {
        showCapture()
        center()
        openPage("customize")
        tile("glow_sky").performScrollTo().performClick()
        assertEquals("sky", quickState.arrangement.glow.id)
        tile("accent_mode_3_stops").performScrollTo().performClick()
        tile("stop_1").performScrollTo().performClick()
        tile("glow_lime").performScrollTo().performClick()
        val selected = quickState.arrangement
        assertEquals(listOf("sky", "lime", "rose"), selected.gradient.map { it.id })
        assertEquals(selected, com.rawr.camera.model.ControlArrangement.decode(selected.encode()))
        assertEquals(androidx.compose.ui.graphics.Color(selected.gradient[1].argb), selected.palette().middle)
        tile("accent_mode_2_stops").performScrollTo().performClick()
        assertEquals(listOf("sky", "rose"), quickState.arrangement.gradient.map { it.id })
        tile("accent_mode_solid").performScrollTo().performClick()
        assertTrue(quickState.arrangement.gradient.isEmpty())
        assertEquals(quickState.arrangement.palette().start, quickState.arrangement.palette().end)
    }

    @Test fun proAutoAndResetAreAvailableWithoutClosingThePanel() {
        showCapture()
        compose.onNodeWithTag("obsidian_pro").performClick()
        for (name in listOf("iso", "shutter", "ev")) {
            compose.onNodeWithTag("precision_$name").performClick()
            compose.onNodeWithTag("precision_auto").assertIsDisplayed().performClick()
            compose.onNodeWithTag("precision_ev").assertIsSelected()
        }
        compose.onNodeWithTag("precision_wb").performClick()
        compose.onNodeWithTag("precision_reset").assertIsDisplayed().performClick()
        compose.onNodeWithTag("precision_ev").assertIsSelected()
    }

    @Test fun precisionStripStaysStillDuringRepeatedChanges() {
        showCapture()
        compose.onNodeWithTag("obsidian_pro").performClick()
        val iso = compose.onNodeWithTag("precision_iso")
        val initial = iso.fetchSemanticsNode().boundsInRoot
        for (name in listOf("iso", "shutter", "ev", "wb", "mf", "iso", "ev")) {
            val button = compose.onNodeWithTag("precision_$name")
            button.performTouchInput { click() }
            button.assertIsSelected()
            assertEquals(initial, iso.fetchSemanticsNode().boundsInRoot)
        }
    }

    @Test fun proModeManualFocusTabScrubsAndResetsToAf() {
        showCapture()
        compose.onNodeWithTag("obsidian_pro").performClick()
        compose.onNodeWithTag("precision_mf").performClick()
        compose.onNodeWithTag("precision_mf_rail").assertExists()
        compose.onNodeWithTag("precision_auto_focus").assertExists()
        val focusScrub = compose.onNodeWithTag(CaptureTestTags.FOCUS_SCRUB)
        focusScrub.assertExists()
        focusScrub.performTouchInput {
            click(Offset(width * 0.75f, centerY))
        }
        compose.runOnIdle {
            assertEquals(FocusMode.Mf, controller.state.value.focus.mode)
        }
        compose.onNodeWithTag("precision_auto_focus").performClick()
        compose.runOnIdle {
            assertEquals(FocusMode.Af, controller.state.value.focus.mode)
        }
        compose.onNodeWithTag("precision_auto_focus").performClick()
        compose.runOnIdle {
            assertEquals(FocusMode.AfLock, controller.state.value.focus.mode)
        }
    }

    @Test fun modeLensIgnoresVerticalEscape() {
        showCapture()
        compose.onNodeWithTag("obsidian_pro").performTouchInput {
            down(center)
            moveTo(center + Offset(0f, -height.toFloat() * 1.5f))
            up()
        }
        compose.onNodeWithTag(CaptureTestTags.captureMode("Photo")).assertIsSelected()
    }

    @Test fun hdrStripSelectsIndependentGainMapAndMergeFlags() {
        showCapture()
        HdrChoice.entries.forEachIndexed { i, choice ->
            compose.onNodeWithTag("obsidian_hdr").performClick()
            compose.onNodeWithTag("hud_Hdr_$i").assertIsDisplayed().performClick()
            compose.onNodeWithTag("hud_strip").assertDoesNotExist()
            assertEquals(choice.ultra, quickState.ultraHdr)
            assertEquals(choice.merge, controller.state.value.experimentalMultiframeEnabled)
        }
    }

    @Test fun formatStripChoosesRawPairOrJpegWithoutCycling() {
        showCapture()
        listOf(true to false, true to true, false to true).forEachIndexed { i, flags ->
            compose.onNodeWithTag(CaptureTestTags.TOPBAR_JPEG).performClick()
            compose.onNodeWithTag("hud_Format_$i").assertIsDisplayed().performClick()
            val current = controller.state.value
            assertEquals(flags, current.dngEnabled to current.jpegEnabled)
        }
    }

    @Test fun doubleTapProAxesAndKeepProOpen() {
        showCapture()
        compose.onNodeWithTag("obsidian_pro").performClick()
        for (name in listOf("iso", "shutter", "ev", "wb", "mf")) {
            compose.onNodeWithTag("precision_$name").performTouchInput { doubleClick() }
            compose.onNodeWithTag("precision_reset").assertIsDisplayed()
            assertEquals(ExposureMode.Auto, controller.state.value.exposureControl.mode)
        }
        assertTrue(!controller.state.value.whiteBalancePanelOpen)
        assertEquals(com.rawr.camera.model.FocusMode.Af, controller.state.value.focus.mode)
    }

    @Test fun classicStopsRespectActualFocalLengthsAndSensorHandoff() {
        val stops = com.rawr.camera.model.ZoomTopology.classicStops(
            listOf(.6f to 15, 1f to 24, 3.5f to 85), 20f)
        assertEquals(listOf(28, 35, 50, 75, 85, 135), stops.keys.toList())
        assertEquals(35f / 24, stops.getValue(35), .001f)
        assertEquals(3.5f, stops.getValue(85), .001f)
        assertEquals(3.5f * 135 / 85, stops.getValue(135), .001f)
        assertEquals(listOf(35, 50), com.rawr.camera.model.ZoomTopology.classicStops(listOf(1f to 35), 2f).keys.toList())
    }

    @Test fun glassOpensProAndLooks() {
        showCapture()
        compose.onNodeWithTag("obsidian_pro").performClick()
        compose.onNodeWithTag("precision_wb").performClick()
        compose.onNodeWithTag("precision_kelvin").assertExists()
        compose.onNodeWithTag("obsidian_looks").performClick()
        compose.onNodeWithTag("looks_tab_2").performClick()
        compose.onNodeWithTag("looks_import").assertExists()
    }

    @Config(sdk = [34], qualifiers = "w320dp-h654dp-xxxhdpi")
    @Test fun aLargeDisplaySizeStillGivesTheViewfinderNearlyTheFullWidth() {
        showCapture()
        val width = compose.onNodeWithTag(CaptureTestTags.VIEWFINDER).fetchSemanticsNode().boundsInRoot.width
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        // The top bar is tall enough to tap, so a screen this short gives up a few percent of width.
        assertTrue(width >= screen * .96f, "viewfinder $width of $screen")
        compose.onNodeWithTag("obsidian_hud_pill").assertIsDisplayed()
    }

    @Test fun controlCenterDoesNotDisplacePreviewOrSwapCaptureControls() {
        showCapture()
        val view = compose.onNodeWithTag(CaptureTestTags.VIEWFINDER)
        val before = view.fetchSemanticsNode().boundsInRoot
        view.performTouchInput { swipeDown(startY = height * 0.2f) }
        compose.onNodeWithTag("obsidian_control_center").assertIsDisplayed()
        for (tab in listOf("exposure", "image", "mem", "customize", "tools")) {
            openPage(tab)
            compose.onNodeWithTag("center_$tab").assertIsDisplayed()
            compose.onNodeWithTag("obsidian_brand").assertIsDisplayed()
            compose.onNodeWithTag("obsidian_tools").assertIsDisplayed()
            compose.onNodeWithTag("obsidian_return").assertDoesNotExist()
            assertEquals(before, view.fetchSemanticsNode().boundsInRoot)
        }
        tile("close_drawer").performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithTag("obsidian_control_center").assertDoesNotExist()
    }

    @Test fun quickTimerLevelAndGrid() {
        showCapture()
        center()
        tile("timer_5s").performClick()
        assertEquals(5, controller.state.value.selfTimer.seconds)
        val level = quickState.levelMeterEnabled
        tile("level").performClick()
        assertEquals(!level, quickState.levelMeterEnabled)
        val grid = controller.state.value.grid
        tile("grid").performClick()
        assertTrue(controller.state.value.grid != grid)
    }
    @Test fun lensPickerShowsOnlyVariantsOfTheActivePhysicalCameraAndRemembersTheChoice() {
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.lens("L35")).performClick()
        compose.onNodeWithTag(CaptureTestTags.panelItem("lens_option_D35")).assertIsDisplayed()
        compose.onNodeWithTag(CaptureTestTags.panelItem("lens_option_L85")).assertDoesNotExist()
        compose.onNodeWithTag(CaptureTestTags.panelItem("lens_option_H35")).performClick()
        assertEquals("H35", controller.state.value.selectedLensId)
        compose.onNodeWithTag(CaptureTestTags.LENS_VARIANTS).assertDoesNotExist()

        compose.onNodeWithTag(CaptureTestTags.lens("Z340")).assertDoesNotExist()
        val tele = compose.onNodeWithTag(CaptureTestTags.lens("L85"))
        tele.performClick()
        tele.performClick()
        compose.onNodeWithTag(CaptureTestTags.panelItem("lens_option_H35")).assertDoesNotExist()
        compose.onNodeWithTag(CaptureTestTags.panelItem("lens_option_Z170")).assertIsDisplayed()
        compose.onNodeWithTag(CaptureTestTags.panelItem("lens_option_Z340")).performClick()
        assertEquals("Z340", controller.state.value.selectedLensId)
        compose.onNodeWithTag(CaptureTestTags.lens("L35")).assertDoesNotExist()
        compose.onNodeWithTag(CaptureTestTags.lens("H35")).performClick()
        assertEquals("H35", controller.state.value.selectedLensId)
        compose.onNodeWithTag(CaptureTestTags.lens("Z340")).performClick()
        assertEquals("Z340", controller.state.value.selectedLensId)
    }

    private fun openPage(name: String) {
        compose.onNodeWithTag(CaptureTestTags.panelItem("page_$name")).performClick()
        compose.waitForIdle()
    }

    @Test fun aeSelectorsLiveInQuickControlsAndTheStripHasNoRail() {
        showCapture()
        center()
        openPage("exposure")
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        // Exposure page: each auto exposure shows its own settings.
        item("metering_avg").assertIsEnabled().performClick()
        assertEquals(RawrMetering.Average, quickState.metering)
        // The slowest shutter is a scrub cell: assert it starts at Auto and can be scrolled into view and reset.
        item("slowest_shutter").performScrollTo().assertIsDisplayed()
        assertEquals(RawrShutterLimit.AUTO_NS, quickState.rawrAe.maxShutterNs)
        item("balance_faster").performScrollTo().performClick()
        assertEquals(RawrBalance.Faster, quickState.rawrAe.balance)
        item("digital_gain_max").performScrollTo().performClick()
        assertEquals(com.rawr.camera.settings.model.RawrDigitalGain.Maximum, quickState.rawrAe.digitalGain)
        item("min_fps_15").assertDoesNotExist()
        item("ae_mode_device").performScrollTo().performClick()
        assertEquals(false, quickState.rawrAeEnabled)
        item("metering_avg").assertDoesNotExist()
        item("min_fps_15").performScrollTo().performClick()
        assertEquals("fps.15", quickState.deviceAe.autoMinFpsId)
        item("above_limit_soft").performScrollTo().performClick()
        assertEquals(HighlightProtection.Low, quickState.deviceAe.highlightProtection)
        item("boost_limit_1x").performScrollTo().performClick()
        item("above_limit_soft").performScrollTo().assertIsNotEnabled()
        item("shutter_iso_lock_manual").performScrollTo().performClick()
        assertEquals(true, quickState.deviceAe.aePriorityDisabled)
        item("anti_flicker_50_hz").performScrollTo().performClick()
        assertEquals(AntiFlicker.Hz50, quickState.antiFlicker)
        item("ae_mode_prism_raw").performScrollTo().performClick()
        assertEquals(true, quickState.rawrAeEnabled)
        item("anti_flicker_50_hz").performScrollTo().assertIsEnabled()

        // Image page: the highlight sliders only apply to Opposed. Every row is always there, only dimmed.
        openPage("image")
        item("highlight_threshold").assertIsNotEnabled()
        item("highlights_opposed").performClick()
        assertEquals(HighlightQuickMode.Opposed, quickState.highlight.mode)
        item("highlight_threshold").assertIsEnabled()
        item("highlight_compression").assertIsEnabled()
        item("highlights_off").performClick()
        assertEquals(HighlightQuickMode.Off, quickState.highlight.mode)
        item("highlight_threshold").assertIsNotEnabled()
    }

    @Test fun tappingBesideTheEvValueStepsItAndTheValueItselfDoesNot() {
        showCapture()
        compose.onNodeWithTag("obsidian_ev_toggle").performClick()
        compose.waitForIdle()
        fun index() = controller.state.value.requestedCandidateIndexFor(com.rawr.camera.model.ExposureParameter.Ev)
        val rail = compose.onNodeWithTag(CaptureTestTags.EXPOSURE_SCRUB_EV)
        fun tap(fraction: Float) {
            rail.performTouchInput { click(androidx.compose.ui.geometry.Offset(width * fraction, centerY)) }
            compose.mainClock.advanceTimeBy(600)   // past the double-tap window
            compose.waitForIdle()
        }
        val start = index()
        tap(.85f)
        assertEquals(start + 1, index())
        val ev = controller.state.value.capabilities.capabilityFor(com.rawr.camera.model.ExposureParameter.Ev)
        compose.onNode(
            hasText(ev.candidates[index()].displayLabel) and hasAnyAncestor(hasTestTag("photo_ev_island"))
        ).assertIsDisplayed()
        tap(.15f)
        assertEquals(start, index())
        tap(.5f)
        assertEquals(start, index())
        tap(.15f)
        assertEquals(start - 1, index())
    }

    @Test fun waveformAndItsStyleAreOneSegmentedControl() {
        showCapture()
        controller.dispatch(com.rawr.camera.architecture.ToggleMonitorPanel)
        compose.waitForIdle()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        fun scopes() = controller.state.value.activeScopes
        item("waveform_rgb").performClick()
        assertTrue(ScopeType.Waveform in scopes())
        assertEquals(com.rawr.camera.model.WaveformMode.RgbOverlay, controller.state.value.waveformMode)
        item("waveform_parade").performClick()
        assertTrue(ScopeType.Waveform in scopes())
        assertEquals(com.rawr.camera.model.WaveformMode.RgbParade, controller.state.value.waveformMode)
        item("waveform_luma").performClick()
        assertTrue(ScopeType.Waveform in scopes())
        assertEquals(com.rawr.camera.model.WaveformMode.Luma, controller.state.value.waveformMode)
        item("waveform_off").performClick()
        assertTrue(ScopeType.Waveform !in scopes())
        item("vectorscope_on").performClick()
        assertTrue(ScopeType.Vectorscope in scopes())
    }

    @Test fun swipingUpOnTheViewfinderOpensTheLookDrawerAtTheDrawerHeight() {
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.LOOK_DRAWER).assertDoesNotExist()
        compose.onNodeWithTag(CaptureTestTags.VIEWFINDER).performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        val look = compose.onNodeWithTag(CaptureTestTags.LOOK_DRAWER)
        look.assertIsDisplayed()
        assertEquals(BottomDrawerHeight.value, look.fetchSemanticsNode().boundsInRoot.height / compose.density.density, 1f)
        // Sections for the plain profile are Light / Colour / Output; the quick-controls scrim is not used.
        compose.onNodeWithTag(CaptureTestTags.panelItem("look_section_light")).assertIsDisplayed()
        compose.onNodeWithTag(CaptureTestTags.panelItem("look_section_colour")).assertIsDisplayed()
        compose.onNodeWithTag(CaptureTestTags.panelItem("panel_scrim")).assertDoesNotExist()
        compose.onNodeWithTag(CaptureTestTags.panelItem("close_look")).performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.LOOK_DRAWER).assertDoesNotExist()
    }

    @Test fun aToneCardEditsTheRenderToneAndResets() {
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.VIEWFINDER).performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        item("look_reset_all").assertDoesNotExist()
        item("look_section_colour").performClick()
        compose.waitForIdle()
        item("look_param_contrast").performSemanticsAction(SemanticsActions.SetProgress) { it(30f) }
        compose.waitForIdle()
        assertEquals(30, controller.state.value.contrast)
        item("look_param_contrast").performTouchInput { doubleClick() }
        compose.waitForIdle()
        assertEquals(0, controller.state.value.contrast)
        item("look_param_saturation").performSemanticsAction(SemanticsActions.SetProgress) { it(15f) }
        item("look_param_vibrance").performSemanticsAction(SemanticsActions.SetProgress) { it(-10f) }
        compose.waitForIdle()
        item("look_reset_all").performClick()
        compose.waitForIdle()
        assertEquals(0, controller.state.value.saturation)
        assertEquals(0, controller.state.value.vibrance)
    }

    /** Hold until the cell arms, then drag sideways and let go. */
    @Test fun theFlashButtonCyclesOnTapAndLightsTheTorchOnLongPress() {
        showCapture()
        val flash = compose.onNodeWithTag(CaptureTestTags.TOPBAR_FLASH)
        assertEquals(com.rawr.camera.settings.model.FlashMode.Off, controller.state.value.flashMode)
        flash.performClick()
        assertEquals(com.rawr.camera.settings.model.FlashMode.On, controller.state.value.flashMode)
        flash.performClick()
        assertEquals(com.rawr.camera.settings.model.FlashMode.Auto, controller.state.value.flashMode)
        flash.performClick()
        assertEquals(com.rawr.camera.settings.model.FlashMode.Off, controller.state.value.flashMode)
        flash.performTouchInput { longClick() }
        assertEquals(com.rawr.camera.settings.model.FlashMode.Torch, controller.state.value.flashMode)
        flash.performTouchInput { longClick() }
        assertEquals(com.rawr.camera.settings.model.FlashMode.Off, controller.state.value.flashMode)
        // No palette opens: the button changes the mode itself.
        compose.onNodeWithTag("capture_flash_panel").assertDoesNotExist()
    }

    @Test fun captureModeVideoCoercesBackToPhotoMode() {
        controller.dispatch(com.rawr.camera.architecture.SetCaptureMode(CaptureMode.Video))
        showCapture()
        compose.waitForIdle()
        assertEquals(CaptureMode.Photo, controller.state.value.captureMode)
        compose.onNodeWithTag(CaptureTestTags.SHUTTER).assertIsDisplayed()
    }

    private fun androidx.compose.ui.test.TouchInjectionScope.holdAndDrag(dx: Float) {
        down(center)
        advanceEventTime(250)
        moveBy(Offset(dx / 2, 0f))
        moveBy(Offset(dx / 2, 0f))
        up()
    }

    @Test fun draggingACellScrubsItRelatively() {
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.VIEWFINDER).performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        item("look_section_colour").performClick()
        compose.waitForIdle()
        val start = controller.state.value.contrast
        item("look_param_contrast").performTouchInput { holdAndDrag(150f) }
        compose.waitForIdle()
        assertTrue(controller.state.value.contrast > start)
        for (i in 1..2) {
            item("look_param_contrast").performTouchInput { holdAndDrag(-150f) }
            compose.waitForIdle()
            }
        assertTrue(controller.state.value.contrast < start)
    }

    @Test fun theLookDrawerIsFlatSoEveryCellKeepsItsFullHeight() {
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.VIEWFINDER).performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        item("look_section_colour").performClick()
        compose.waitForIdle()
        val cell = item("look_param_contrast").fetchSemanticsNode().boundsInRoot
        assertTrue(cell.height / compose.density.density >= 51.5f, "cell squeezed to ${cell.height / compose.density.density} dp")
    }

    @Test fun aSidewaysSwipeOnACellScrollsTheRowInsteadOfScrubbing() {
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.VIEWFINDER).performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        // Light has four cells, which is wider than this screen. (positionInRoot: boundsInRoot is clipped.)
        val start = controller.state.value.renderExposureTenths
        val before = item("look_param_renderExposure").fetchSemanticsNode().positionInRoot.x
        item("look_param_renderExposure").performTouchInput { swipeLeft(startX = centerX, endX = centerX - 60f) }
        compose.waitForIdle()
        assertEquals(start, controller.state.value.renderExposureTenths)
        val after = item("look_param_renderExposure").fetchSemanticsNode().positionInRoot.x
        assertTrue(after < before, "the row did not scroll: $before -> $after")
    }

    @Test fun sidewaysSwipesOnTheLookPageStayOnItsRowsAndDoNotFlipTheDrawerPages() {
        // Look, Exposure and Image share the bottom drawer, as they do by default.
        quickState = quickState.copy(
            arrangement = ControlArrangement.Default.copy(
                bottomDrawer = listOf(DrawerPage.Look, DrawerPage.Exposure, DrawerPage.Image)
            )
        )
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.VIEWFINDER).performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        item("look_param_renderExposure").assertIsDisplayed()
        // As long and quick as a thumb's: short test swipes never flip a page.
        item("look_param_renderExposure").performTouchInput { swipeLeft(startX = centerX, endX = centerX - 300f, durationMillis = 120) }
        compose.waitForIdle()
        item("look_pick_0").performTouchInput { swipeLeft(startX = centerX, endX = centerX - 300f, durationMillis = 120) }
        compose.waitForIdle()
        // Still on the Look page; the tab changes pages.
        item("look_section_light").assertIsDisplayed()
        item("page_exposure").performClick()
        compose.waitForIdle()
        item("mode_auto").assertIsDisplayed()
    }

    @Test fun undoAndRedoStepThroughTheLooksChanges() {
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.VIEWFINDER).performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        // Always there, dimmed until it has something to do.
        item("look_undo").assertIsNotEnabled()
        item("look_redo").assertIsNotEnabled()
        item("look_section_colour").performClick()
        compose.waitForIdle()
        item("look_param_contrast").performSemanticsAction(SemanticsActions.SetProgress) { it(30f) }
        item("look_param_saturation").performSemanticsAction(SemanticsActions.SetProgress) { it(15f) }
        compose.waitForIdle()
        item("look_undo").performClick()
        compose.waitForIdle()
        assertEquals(0, controller.state.value.saturation)
        assertEquals(30, controller.state.value.contrast)
        item("look_undo").performClick()
        compose.waitForIdle()
        assertEquals(0, controller.state.value.contrast)
        item("look_undo").assertIsNotEnabled()
        item("look_redo").performClick()
        compose.waitForIdle()
        assertEquals(30, controller.state.value.contrast)
        // Reset all is one step.
        item("look_reset_all").performClick()
        compose.waitForIdle()
        assertEquals(0, controller.state.value.contrast)
        item("look_undo").performClick()
        compose.waitForIdle()
        assertEquals(30, controller.state.value.contrast)
    }

    @Test fun theBottomDrawerHeightIsDraggedFromItsHandleAndKept() {
        quickState = quickState.copy(
            arrangement = ControlArrangement.Default.copy(bottomDrawer = listOf(DrawerPage.Look, DrawerPage.Exposure, DrawerPage.Image))
        )
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.VIEWFINDER).performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        fun height() = compose.onNodeWithTag(CaptureTestTags.BOTTOM_DRAWER).fetchSemanticsNode().boundsInRoot.height / compose.density.density
        assertEquals(BottomDrawerHeight.value, height(), 1f)
        compose.onNodeWithTag(CaptureTestTags.BOTTOM_DRAWER_HANDLE).performTouchInput { swipeUp(startY = centerY, endY = centerY - 80f, durationMillis = 300) }
        compose.waitForIdle()
        assertTrue(height() > BottomDrawerHeight.value + 40f, "height ${height()}")
        assertTrue(quickState.arrangement.bottomDrawerHeight > BottomDrawerHeight.value.toInt() + 40)
        // Dragged down it stops at the height of the controls it covers, and a double tap puts the default back.
        compose.onNodeWithTag(CaptureTestTags.BOTTOM_DRAWER_HANDLE).performTouchInput { swipeDown(startY = centerY, endY = centerY + 600f, durationMillis = 300) }
        compose.waitForIdle()
        assertEquals(DrawerBaseHeight.value, height(), 1f)
        compose.onNodeWithTag(CaptureTestTags.BOTTOM_DRAWER_HANDLE).performTouchInput { doubleClick() }
        compose.waitForIdle()
        assertEquals(BottomDrawerHeight.value, height(), 1f)
        assertEquals(0, quickState.arrangement.bottomDrawerHeight)
    }

    @Test fun holdingBeforeComparesAndReleasingRestores() {
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.VIEWFINDER).performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        item("look_compare").assertDoesNotExist()                 // nothing to compare yet
        item("look_section_colour").performClick()
        compose.waitForIdle()
        item("look_param_contrast").performSemanticsAction(SemanticsActions.SetProgress) { it(25f) }
        compose.waitForIdle()
        item("look_compare").assertIsDisplayed()
        item("look_compare_badge").assertDoesNotExist()
        item("look_compare").performTouchInput { down(center) }
        compose.waitForIdle()
        assertEquals(listOf(true), compareLog.toList())
        item("look_compare_badge").assertIsDisplayed()          // the preview says it is showing the original
        item("look_compare").performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(listOf(true, false), compareLog.toList())
        item("look_compare_badge").assertDoesNotExist()
    }


    @Test fun everyLookSitsBesideTheActiveOneAndPickingKeepsTheControls() {
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.VIEWFINDER).performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        // No chooser to open: the looks are the first row.
        item("look_pick_0").assertIsDisplayed()
        item("look_pick_1").assertIsDisplayed()
        item("look_section_light").assertIsDisplayed()
        item("look_pick_1").performClick()
        compose.waitForIdle()
        item("look_pick_0").assertIsDisplayed()
        item("look_section_light").assertIsDisplayed()
    }

    @Test fun exposureModeRowPicksAnyModeDirectly() {
        showCapture()
        center()
        openPage("exposure")
        compose.waitForIdle()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        item("mode_iso").performClick()
        assertEquals(ExposureMode.IsoPriority, controller.state.value.exposureControl.mode)
        item("mode_manual").performClick()
        assertEquals(ExposureMode.Manual, controller.state.value.exposureControl.mode)
        item("mode_auto").performClick()
        assertEquals(ExposureMode.Auto, controller.state.value.exposureControl.mode)
        openPage("tools")
        item("auto_exposure").assertDoesNotExist()
        item("wb_presets").assertDoesNotExist()
    }

    @Test fun dynamicRangeAndCaptureSharpeningAreQuickControls() {
        showCapture()
        center()
        openPage("image")
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        item("dynamic_range_strong").performClick()
        assertEquals(AutoKeyExposure.Strong, quickState.dynamicRange)
        item("dynamic_range_off").performClick()
        assertEquals(AutoKeyExposure.Off, quickState.dynamicRange)

        item("sharpening_sharp").performScrollTo().performClick()
        assertEquals(CaptureSharpeningLevel.Sharp, quickState.captureSharpening)
        item("sharpening_max").performScrollTo().performClick()
        assertEquals(CaptureSharpeningLevel.Sharpest, quickState.captureSharpening)
        item("sharpening_off").performScrollTo().performClick()
        assertEquals(null, quickState.captureSharpening)
    }

    @Test fun controlCenterCustomizeStaysFixedHeightAndUpdatesArrangement() {
        showCapture()
        center()
        openPage("exposure")
        val panel = compose.onNodeWithTag("obsidian_control_center")
        val tall = panel.fetchSemanticsNode().boundsInRoot.height
        openPage("customize")
        assertEquals(tall, panel.fetchSemanticsNode().boundsInRoot.height, 2f)
        tile("viewfinder_hud_off").performClick()
        assertTrue(!quickState.arrangement.viewfinderHud)
        tile("lens_labels_mm").performClick()
        assertTrue(quickState.arrangement.focalLengthLabels)
    }
    @Test fun theHighlightCellsScrubAndDoubleTapResets() {
        showCapture()
        center()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        openPage("image")
        item("highlight_threshold").assertIsNotEnabled()          // only Opposed uses them
        item("highlights_opposed").performClick()
        item("highlight_threshold").assertIsEnabled()

        item("highlight_threshold").performSemanticsAction(SemanticsActions.SetProgress) { it(1.5f) }
        assertEquals(1.5f, quickState.highlight.threshold, .001f)
        item("highlight_threshold").performTouchInput { doubleClick() }
        compose.waitForIdle()
        assertEquals(1f, quickState.highlight.threshold, .001f)

        val start = quickState.highlight.compression
        item("highlight_compression").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertTrue(quickState.highlight.compression > start)
    }

    @Test fun galleryIsInPlaceAndBackRestoresTheSameCamera() {
        showCapture()
        val before = controller.state.value.selectedLensId
        compose.onNodeWithTag(CaptureTestTags.THUMBNAIL).performClick()
        compose.onNodeWithTag("gallery_review").assertIsDisplayed()
        compose.onNodeWithTag("gallery_Back").performClick()
        compose.onNodeWithTag("gallery_review").assertDoesNotExist()
        assertEquals(before, controller.state.value.selectedLensId)
    }

    @Test fun controlCenterIsHeightCappedAndScrollableAcrossAllTabs() {
        showCapture()
        center()
        compose.onNodeWithTag("obsidian_control_center").assertIsDisplayed()
        val sheetBounds = compose.onNodeWithTag("obsidian_control_center").fetchSemanticsNode().boundsInRoot
        val shutterBounds = compose.onNodeWithTag(CaptureTestTags.SHUTTER).fetchSemanticsNode().boundsInRoot
        assertTrue(sheetBounds.height < 460f * compose.density.density, "sheet took too much height: ${sheetBounds.height}")
        assertTrue(sheetBounds.bottom < shutterBounds.top, "sheet overlapped shutter: ${sheetBounds.bottom} >= ${shutterBounds.top}")
        listOf("exposure", "image", "mem", "customize", "tools").forEach { page ->
            tile("page_$page").performClick()
            compose.waitForIdle()
            val afterBounds = compose.onNodeWithTag("obsidian_control_center").fetchSemanticsNode().boundsInRoot
            assertEquals(sheetBounds.height, afterBounds.height, 2f)
        }
        compose.onNodeWithTag(CaptureTestTags.SHUTTER).assertIsDisplayed()
    }
    @Test fun theBottomDrawerClosesWithATapOrASwipeDownAboveItLikeTheTopOne() {
        showCapture()
        fun openLook() {
            compose.onNodeWithTag(CaptureTestTags.VIEWFINDER).performTouchInput { swipeUp() }
            compose.mainClock.advanceTimeBy(400)
            compose.waitForIdle()
            compose.onNodeWithTag(CaptureTestTags.LOOK_DRAWER).assertIsDisplayed()
        }
        fun assertClosed() {
            compose.mainClock.advanceTimeBy(400)
            compose.waitForIdle()
            compose.onNodeWithTag(CaptureTestTags.LOOK_DRAWER).assertDoesNotExist()
        }
        openLook()
        // Clear, not dimmed like the top drawer's scrim, so the look stays visible.
        compose.onNodeWithTag(CaptureTestTags.panelItem("panel_scrim")).assertDoesNotExist()
        compose.onNodeWithTag(CaptureTestTags.panelItem("bottom_scrim")).performTouchInput { click(Offset(centerX, top + 60f)) }
        assertClosed()
        openLook()
        compose.onNodeWithTag(CaptureTestTags.panelItem("bottom_scrim")).performTouchInput {
            swipeDown(startY = top + 40f, endY = top + 400f)
        }
        assertClosed()
    }

    @Test fun minimalKeepsTheToolsButtonToRestoreControls() {
        showCapture()
        center()
        tile("minimal").performScrollTo().performClick()
        compose.onNodeWithTag("obsidian_brand").assertDoesNotExist()
        tile("minimal").performClick()
        compose.onNodeWithTag("obsidian_brand").assertIsDisplayed()
    }
    @Test fun separateLensesGiveEveryVariantItsOwnButtonAndNoPicker() {
        quickState = quickState.copy(arrangement = ControlArrangement.Default.copy(groupLenses = false))
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.lens("D35")).assertExists()
        compose.onNodeWithTag(CaptureTestTags.lens("L35")).performClick()
        compose.onNodeWithTag(CaptureTestTags.LENS_VARIANTS).assertDoesNotExist()
        compose.onNodeWithTag(CaptureTestTags.lens("D35")).performScrollTo().performClick()
        assertEquals("D35", controller.state.value.selectedLensId)
    }

    @Test fun customizeSetsTheAccentColourAndScreenOptions() {
        showCapture()
        center()
        openPage("customize")
        compose.onNodeWithTag(CaptureTestTags.panelItem("glow_sky")).performScrollTo().performClick()
        assertEquals(GlowColor.Sky, quickState.arrangement.glow)
        compose.onNodeWithTag(CaptureTestTags.panelItem("group_lenses_separate")).performScrollTo().performClick()
        assertEquals(false, quickState.arrangement.groupLenses)
        compose.onNodeWithTag(CaptureTestTags.panelItem("reset")).performScrollTo().performClick()
        assertEquals(ControlArrangement.Default, quickState.arrangement)
    }

    @Test fun customizePicksTheGlowStyle() {
        showCapture()
        center()
        openPage("customize")
        compose.onNodeWithTag(CaptureTestTags.panelItem("glow_style_neon")).performScrollTo().performClick()
        assertEquals(GlowStyle.Neon, quickState.arrangement.glowStyle)
        compose.onNodeWithTag(CaptureTestTags.panelItem("glow_style_off")).performScrollTo().performClick()
        assertEquals(GlowStyle.Off, quickState.arrangement.glowStyle)
    }

    private fun everythingFitsOnThisScreen() {
        showCapture()
        fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val shutter = bounds(CaptureTestTags.SHUTTER)
        assertTrue(bounds(CaptureTestTags.THUMBNAIL).right <= shutter.left)
        assertTrue(shutter.right <= bounds("obsidian_tools").left)
        assertTrue(bounds(CaptureTestTags.MODE_SELECTOR).bottom <= shutter.top + 1)
        assertTrue(shutter.bottom <= screen.bottom)
        center()
        openPage("customize")
        val panel = bounds("obsidian_control_center")
        assertTrue(panel.left > screen.left && panel.right < screen.right)
        assertTrue(panel.bottom < screen.bottom)
        tile("reset").performScrollTo().assertIsDisplayed()
    }
    @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
    @Test fun everythingFitsOnASmallPhone() = everythingFitsOnThisScreen()

    @Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi")
    @Test fun everythingFitsOnATallPhone() = everythingFitsOnThisScreen()

    @Config(sdk = [34], qualifiers = "w320dp-h654dp-xxxhdpi")
    @Test fun everythingFitsWithTheLargestDisplaySize() = everythingFitsOnThisScreen()

    @Config(sdk = [34], qualifiers = "w360dp-h560dp-xhdpi")
    @Test fun everythingFitsOnAShortScreen() = everythingFitsOnThisScreen()

    @Config(sdk = [34], qualifiers = "w600dp-h960dp-mdpi")
    @Test fun everythingFitsOnAWideScreen() = everythingFitsOnThisScreen()

    @Config(sdk = [34], qualifiers = "w384dp-h800dp")
    @Test fun everythingFitsWithALargeFont() { systemFontScale = 1.3f; everythingFitsOnThisScreen() }

    @Test fun appearanceResetAndUndoPreserveLensSettings() {
        showCapture()
        center()
        openPage("customize")
        tile("glow_sky").performScrollTo().performClick()
        tile("group_lenses_separate").performScrollTo().performClick()
        val before = quickState.arrangement
        tile("reset").performScrollTo().performClick()
        assertEquals(ControlArrangement.Default, quickState.arrangement)
        tile("undo").performScrollTo().performClick()
        assertEquals(before, quickState.arrangement)
        tile("undo").assertIsNotEnabled()
    }
    private fun openMemoryTab() {
        androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSharedPreferences("rawr_mem_slots", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        showCapture()
        center()
        openPage("mem")
    }

    @Test fun memSavesIntoAnEmptyPlaceAndAppliesItAgain() {
        openMemoryTab()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        item("mem_slot_1").assertIsDisplayed()
        item("mem_off").assertIsNotEnabled()
        item("mem_save_1").performClick() // empty: saves the settings in use (auto exposure)
        compose.waitForIdle()
        controller.dispatch(com.rawr.camera.architecture.SetExposureMode(com.rawr.camera.model.ExposureMode.Manual))
        compose.waitForIdle()
        assertEquals(com.rawr.camera.model.ExposureMode.Manual, controller.state.value.exposureControl.mode)
        item("mem_slot_1").performClick() // used: applies
        compose.waitForIdle()
        assertEquals(com.rawr.camera.model.ExposureMode.Auto, controller.state.value.exposureControl.mode)
        item("mem_off").assertIsEnabled()
        item("mem_off").performClick()
        compose.waitForIdle()
        assertEquals(com.rawr.camera.model.ExposureMode.Manual, controller.state.value.exposureControl.mode)
        item("mem_off").assertIsNotEnabled()
    }

    @Test fun holdingAUsedMemPlaceOffersSaveRenameAndDeleteAndAsksBeforeLosingOne() {
        openMemoryTab()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        item("mem_save_1").performClick()
        compose.waitForIdle()
        item("mem_rename").assertDoesNotExist()
        item("mem_slot_1").performTouchInput { longClick() }
        compose.waitForIdle()
        item("mem_save_here").assertIsDisplayed()
        item("mem_rename").assertIsDisplayed()
        // Delete asks first; Cancel keeps the place.
        item("mem_delete").performClick()
        compose.waitForIdle()
        item("mem_confirm_yes").assertIsDisplayed()
        item("mem_confirm_cancel").performClick()
        compose.waitForIdle()
        item("mem_delete").assertIsDisplayed()
        // Confirmed, it is gone.
        item("mem_delete").performClick()
        compose.waitForIdle()
        item("mem_confirm_yes").performClick()
        compose.waitForIdle()
        item("mem_rename").assertDoesNotExist()
        item("mem_off").assertIsNotEnabled()
        item("mem_save_1").assertIsDisplayed()
    }

    @Test fun theInfoButtonOnAUsedMemSlotShowsEverySettingAndTheActionsAreSeparate() {
        openMemoryTab()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        item("mem_save_1").performClick()
        compose.waitForIdle()
        item("mem_details_1").assertDoesNotExist()
        item("mem_info_1").performClick()
        compose.waitForIdle()
        item("mem_details_1").assertIsDisplayed()
        item("mem_rename").assertDoesNotExist()
        item("mem_edit_1").performClick() // the actions replace the details
        compose.waitForIdle()
        item("mem_rename").assertIsDisplayed()
        item("mem_details_1").assertDoesNotExist()
    }

    @Test fun thePencilOnAUsedMemPlaceOpensItsActionsWithoutAHold() {
        openMemoryTab()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id))
        item("mem_save_1").performClick() // saves
        compose.waitForIdle()
        item("mem_edit_1").performClick()
        compose.waitForIdle()
        item("mem_rename").assertIsDisplayed()
        item("mem_edit_1").performClick() // again closes them
        compose.waitForIdle()
        item("mem_rename").assertDoesNotExist()
    }

    @Test fun savingOverAUsedMemPlaceAsksFirstAndNothingIsAddedToThePage() {
        openMemoryTab()
        fun item(id: String) = compose.onNodeWithTag(CaptureTestTags.panelItem(id), useUnmergedTree = true)
        item("mem_save_1").performClick()
        compose.waitForIdle()
        item("mem_status").assertDoesNotExist() // nothing is added to the page, so nothing moves
        item("mem_slot_1").performClick() // applies: the highlighted place says so
        compose.waitForIdle()
        item("mem_status").assertDoesNotExist()
        item("mem_slot_1").performTouchInput { longClick() }
        compose.waitForIdle()
        item("mem_save_here").performClick()
        compose.waitForIdle()
        item("mem_confirm_yes").assertIsDisplayed()
        item("mem_confirm_yes").performClick()
        compose.waitForIdle()
        item("mem_confirm_yes").assertDoesNotExist()
    }

    @Test fun resolveResolutionToggleWorksAcrossSupportedModels() {
        // vivo X300 Ultra (L35 -> D35 -> H35 -> F35 -> L35)
        val x300u = controller.state.value
        val l35 = resolveResolutionToggle(x300u.copy(selectedLensId = "L35"))
        assertEquals("12.5 MP", l35.label)
        assertEquals("D35", l35.nextLensId)
        val d35 = resolveResolutionToggle(x300u.copy(selectedLensId = "D35"))
        assertEquals("DCG", d35.label)
        assertEquals("H35", d35.nextLensId)
        val h35 = resolveResolutionToggle(x300u.copy(selectedLensId = "H35"))
        assertEquals("50 MP", h35.label)
        assertEquals("F35", h35.nextLensId)
        val f35 = resolveResolutionToggle(x300u.copy(selectedLensId = "F35"))
        assertEquals("200 MP", f35.label)
        assertEquals("L35", f35.nextLensId)

        // vivo X300 Pro (1x <-> H1x, single UW)
        val v2514Caps = CaptureFixtures.baseline().copy(
            cameraProfileId = "vivo_x300_pro_v2514",
            lenses = listOf(
                LensCapability("UW", "UW", cameraId = "4"),
                LensCapability("1x", "1x", cameraId = "2"),
                LensCapability("H1x", "H1x", cameraId = "2")
            )
        )
        val x300pState = x300u.copy(capabilities = v2514Caps, selectedLensId = "H1x")
        val h1x = resolveResolutionToggle(x300pState)
        assertEquals("50 MP", h1x.label)
        assertEquals("1x", h1x.nextLensId)
        val uw = resolveResolutionToggle(x300pState.copy(selectedLensId = "UW"))
        assertEquals("12.5 MP", uw.label)
        assertEquals(null, uw.nextLensId)

        val v2515 = x300u.copy(capabilities = v2514Caps.copy(
            cameraProfileId = "vivo_x300_global_v2515",
            lenses = listOf("UW" to "4", "1x" to "2", "3x" to "3").flatMap { (label, id) ->
                listOf(LensCapability(label, label, cameraId = id), LensCapability("H$label", "H$label", cameraId = id))
            }
        ))
        for (name in listOf("UW", "1x", "3x")) {
            assertEquals("H$name", resolveResolutionToggle(v2515.copy(selectedLensId = name)).nextLensId)
            val high = resolveResolutionToggle(v2515.copy(selectedLensId = "H$name"))
            assertEquals("50 MP", high.label)
            assertEquals(name, high.nextLensId)
        }

        // OPPO Find X9 Ultra 200MP (1x <-> 1xF) & Xiaomi 17 Ultra (1x Normal -> 1x 50MP -> 1x 50>25)
        val oppoCaps = CaptureFixtures.baseline().copy(
            cameraProfileId = "oppo_x9u_200mp",
            lenses = listOf(
                LensCapability("1x", "1x", cameraId = "2"),
                LensCapability("1xF", "1xF", cameraId = "2")
            )
        )
        val oppo200 = resolveResolutionToggle(x300u.copy(capabilities = oppoCaps, selectedLensId = "1xF"))
        assertEquals("200 MP", oppo200.label)
        assertEquals("1x", oppo200.nextLensId)

        val xiaomiCaps = CaptureFixtures.baseline().copy(
            cameraProfileId = "xiaomi_17_ultra",
            lenses = listOf(
                LensCapability("1x Normal", "1x Normal", cameraId = "2"),
                LensCapability("1x 50MP", "1x 50MP", cameraId = "2"),
                LensCapability("1x 50>25", "1x 50>25", cameraId = "2")
            )
        )
        val xm50 = resolveResolutionToggle(x300u.copy(capabilities = xiaomiCaps, selectedLensId = "1x 50MP"))
        assertEquals("50 MP", xm50.label)
        assertEquals("1x 50>25", xm50.nextLensId)
        val xm25 = resolveResolutionToggle(x300u.copy(capabilities = xiaomiCaps, selectedLensId = "1x 50>25"))
        assertEquals("25 MP", xm25.label)
        assertEquals("1x Normal", xm25.nextLensId)

        // vivo S50 Pro Mini (H1x25 -> 25 MP, H3x25 -> 25 MP) & OPPO shared-camera 2x crop label
        assertEquals("25 MP", resolutionChipLabel(LensCapability("H1x25", "H1x25", cameraId = "0"), 1))
        assertEquals("25 MP", resolutionChipLabel(LensCapability("H3x25", "H3x25", cameraId = "4"), 1))
        assertEquals("12.5 MP", resolutionChipLabel(LensCapability("1x", "1x", cameraId = "2"), 0))
        assertEquals("2x", resolutionChipLabel(LensCapability("2x", "2x", cameraId = "2"), 1))
        assertEquals("50 MP", resolutionChipLabel(LensCapability("H1x", "H1x", cameraId = "2"), 2))

        // OnePlus 12: resolution cycling stays within 1x <-> H1x (excludes 2x ISZ); HSELF32 shows 32 MP.
        val op12Caps = CaptureFixtures.baseline().copy(
            cameraProfileId = "oneplus_12",
            lenses = listOf(
                LensCapability("0.6x", "0.6x", cameraId = "3"),
                LensCapability("1x", "1x", cameraId = "0"),
                LensCapability("H1x", "H1x", cameraId = "0"),
                LensCapability("2x ISZ", "2x ISZ", cameraId = "0"),
                LensCapability("3x", "3x", cameraId = "4"),
                LensCapability("6x ISZ", "6x ISZ", cameraId = "5", physicalCameraId = "4"),
                LensCapability("SELF", "SELF", cameraId = "1"),
                LensCapability("HSELF32", "HSELF32", cameraId = "1")
            )
        )
        val op12Main = resolveResolutionToggle(x300u.copy(capabilities = op12Caps, selectedLensId = "1x"))
        assertEquals("12.5 MP", op12Main.label)
        assertEquals("H1x", op12Main.nextLensId)
        val op12Isz2 = resolveResolutionToggle(x300u.copy(capabilities = op12Caps, selectedLensId = "2x ISZ"))
        assertEquals("2x ISZ", op12Isz2.label)
        assertTrue(op12Isz2.highlighted)
        assertNull(op12Isz2.nextLensId)
        val op12Self32 = resolveResolutionToggle(x300u.copy(capabilities = op12Caps, selectedLensId = "HSELF32"))
        assertEquals("32 MP", op12Self32.label)
        assertTrue(op12Self32.highlighted)
        assertEquals("32 MP", resolutionChipLabel(LensCapability("HSELF32", "HSELF32", cameraId = "1"), 1))
    }

    @Test fun zoomPillActiveStopTapOpensResolutionStripAndPortraitDisablesResolution() {
        val v2515Controller = InMemoryCaptureScreenController(
            CaptureFixtures.baseline().copy(
                cameraProfileId = "vivo_x300_global_v2515",
                lenses = listOf(
                    LensCapability("UW", "UW", cameraId = "4"),
                    LensCapability("HUW", "HUW", cameraId = "4"),
                    LensCapability("1x", "1x", cameraId = "2"),
                    LensCapability("H1x", "H1x", cameraId = "2"),
                    LensCapability("3x", "3x", cameraId = "3"),
                    LensCapability("H3x", "H3x", cameraId = "3")
                )
            ),
            initialSelectedLensId = "1x"
        )
        try {
            compose.setContent {
                val state by v2515Controller.state.collectAsState()
                CaptureTheme {
                    CaptureScreen(
                        state, v2515Controller::dispatch,
                        renderProfiles = activeProfiles,
                        quick = quickState,
                        onQuickEvent = {}
                    )
                }
            }
            compose.onNodeWithTag("zoom_stop_1").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("hud_strip").assertIsDisplayed()
            compose.onNodeWithTag("hud_Resolution_1").performClick()
            compose.waitForIdle()
            assertEquals("H1x", v2515Controller.state.value.selectedLensId)
            compose.onNodeWithTag("hud_strip").assertDoesNotExist()

            // Portrait mode disables the top-bar resolution toggle.
            compose.onNodeWithTag("obsidian_portrait").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("obsidian_resolution").assertIsNotEnabled()
        } finally {
            v2515Controller.close()
        }
    }

    @Test fun twoSecondHoldShowsBriefDetailWithoutTriggeringClick() {
        showCapture()
        compose.onNodeWithTag("obsidian_tooltip").assertDoesNotExist()
        compose.onNodeWithTag("obsidian_monitor").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(2_105L)
        compose.onNodeWithTag("obsidian_tooltip").assertExists()
        compose.onNodeWithTag("obsidian_monitor").performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(false, controller.state.value.monitorPanelOpen)
    }

    @Test fun holdDetailInMonitoringPopupShowsTooltipWithoutTogglingScope() {
        showCapture()
        compose.onNodeWithTag("obsidian_monitor").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.MONITOR_PANEL).assertIsDisplayed()
        compose.onNodeWithTag("obsidian_tooltip").assertDoesNotExist()
        val target = CaptureTestTags.panelItem("waveform_luma")
        compose.onNodeWithTag(target).performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_300L)
        compose.onNodeWithTag("obsidian_tooltip").assertIsDisplayed()
        compose.onNodeWithTag(target).performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(false, com.rawr.camera.model.ScopeType.Waveform in controller.state.value.activeScopes)
    }

    @Test fun holdDetailInTopDrawerShowsTooltipOverDrawerWithoutChangingMode() {
        showCapture()
        center()
        openPage("exposure")
        compose.waitForIdle()
        compose.onNodeWithTag("obsidian_control_center").assertIsDisplayed()
        val initialMode = controller.state.value.exposureControl.mode
        val modeManual = CaptureTestTags.panelItem("mode_manual")
        compose.onNodeWithTag(modeManual).performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_300L)
        compose.onNodeWithTag("obsidian_tooltip").assertIsDisplayed()
        compose.onNodeWithTag(modeManual).performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(initialMode, controller.state.value.exposureControl.mode)
    }

    @Test fun obsidianHudPillDisplaysOpticsAndHidesDuringTooltip() {
        showCapture()
        compose.onNodeWithTag("obsidian_hud_pill").assertIsDisplayed()
        compose.onNodeWithTag("obsidian_monitor").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_300L)
        compose.onNodeWithTag("obsidian_tooltip").assertIsDisplayed()
        compose.onNodeWithTag("obsidian_hud_pill").assertDoesNotExist()
        compose.onNodeWithTag("obsidian_monitor").performTouchInput { up() }
        compose.waitForIdle()

        quickState = quickState.copy(arrangement = quickState.arrangement.copy(viewfinderHud = false))
        compose.waitForIdle()
        compose.onNodeWithTag("obsidian_hud_pill").assertDoesNotExist()
    }

    @Test fun lensRailDisplaysFocalMmWhenEnabled() {
        showCapture()
        compose.onNodeWithText("14mm", useUnmergedTree = true).assertDoesNotExist()
        quickState = quickState.copy(arrangement = quickState.arrangement.copy(focalLengthLabels = true))
        compose.waitForIdle()
        compose.onNodeWithText("14mm", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("35mm", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("85mm", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun highlightChipOpensEttrStripAndShowsTooltipOnHold() {
        showCapture()
        assertEquals(RawrMetering.Matrix, quickState.rawrAe.metering)
        compose.onNodeWithTag("obsidian_hl").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_300L)
        compose.onNodeWithTag("obsidian_tooltip").assertIsDisplayed()
        compose.onNodeWithTag("obsidian_hl").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(4_000L)
        compose.waitForIdle()
        assertEquals(RawrMetering.Matrix, quickState.rawrAe.metering)

        compose.onNodeWithTag("obsidian_hl").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hud_strip").assertIsDisplayed()
        compose.onNodeWithTag("hud_Highlight_1").performClick()
        compose.waitForIdle()
        assertEquals(RawrMetering.Highlight, quickState.rawrAe.metering)

        compose.onNodeWithTag("obsidian_hl").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hud_Highlight_2").performClick()
        compose.waitForIdle()
        assertEquals(RawrMetering.Ettr05, quickState.rawrAe.metering)

        compose.onNodeWithTag("obsidian_hl").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hud_Highlight_3").performClick()
        compose.waitForIdle()
        assertEquals(RawrMetering.Ettr10, quickState.rawrAe.metering)

        compose.onNodeWithTag("obsidian_hl").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hud_Highlight_0").performClick()
        compose.waitForIdle()
        assertEquals(RawrMetering.Matrix, quickState.rawrAe.metering)
    }

    @Test fun zoomPillSlidesStopsWithoutOpeningPopoutOrDialAndDoubleTapOpensDial() {
        val proController = InMemoryCaptureScreenController(
            CaptureFixtures.baseline().copy(
                cameraProfileId = "vivo_x300_pro_v2514",
                lenses = listOf(
                    LensCapability("UW", "UW", cameraId = "4"),
                    LensCapability("1x", "1x", cameraId = "2"),
                    LensCapability("H1x", "H1x", cameraId = "2"),
                    LensCapability("3.5x", "3.5x", cameraId = "3"),
                    LensCapability("H3.5x", "H3.5x", cameraId = "3")
                )
            ),
            initialSelectedLensId = "1x"
        )
        try {
            compose.setContent {
                val state by proController.state.collectAsState()
                CaptureTheme {
                    CaptureScreen(
                        state, proController::dispatch,
                        renderProfiles = activeProfiles,
                        quick = quickState,
                        onQuickEvent = {}
                    )
                }
            }
            compose.onNodeWithTag("zoom_stop_1").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag(CaptureTestTags.LENS_VARIANTS).assertDoesNotExist()
            compose.onNodeWithTag("obsidian_zoom_dial").assertDoesNotExist()

            compose.onNodeWithTag(CaptureTestTags.LENS_RAIL).performTouchInput {
                swipeRight()
            }
            compose.waitForIdle()
            compose.onNodeWithTag("obsidian_zoom_dial").assertDoesNotExist()
            compose.onNodeWithTag(CaptureTestTags.LENS_VARIANTS).assertDoesNotExist()

            compose.onNodeWithTag("zoom_stop_1").performTouchInput {
                doubleClick(center)
            }
            compose.waitForIdle()
            compose.onNodeWithTag("obsidian_zoom_dial").assertIsDisplayed()
        } finally {
            proController.close()
        }
    }

    @Test fun looksDrawerReTapTogglesStrengthSlider() {
        val imported = com.rawr.camera.model.RenderProfileSelection.Imported("lut_gold")
        activeProfiles = com.rawr.camera.model.RenderProfileQuickState(
            options = listOf(
                com.rawr.camera.model.RenderProfileQuickOption(
                    com.rawr.camera.model.RenderProfileSelection.BuiltIn(com.rawr.camera.settings.model.ColorRenderProfile.RawrBase),
                    "PRISM NTRL"
                ),
                com.rawr.camera.model.RenderProfileQuickOption(imported, "Kodak Gold")
            ),
            selectedId = imported,
            lutStrength = 0.75f
        )
        showCapture()
        compose.onNodeWithTag("obsidian_looks").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("looks_strength").assertDoesNotExist()
        compose.onNodeWithTag("looks_item_" + imported.key).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("looks_strength").assertIsDisplayed()
    }

    @Test fun glassModeOpensControlCenterFromThreeDots() {
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.EXPOSURE_MONITOR).assertDoesNotExist()
        compose.onNodeWithTag("obsidian_brand").assertIsDisplayed()
        compose.onNodeWithTag("obsidian_all_controls").assertDoesNotExist()
        compose.onNodeWithTag("obsidian_tools").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("obsidian_control_center").assertIsDisplayed()
    }

    @Test fun monitoringToggleReOpensAndRestoresDefaultLookDeckCleanly() {
        showCapture()
        compose.onNodeWithTag("obsidian_looks").assertIsDisplayed()
        compose.onNodeWithTag("obsidian_monitor").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.MONITOR_PANEL).assertIsDisplayed()
        compose.onNodeWithTag("obsidian_monitor").assertDoesNotExist()
        compose.onNodeWithTag(CaptureTestTags.panelItem("close_panel")).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(CaptureTestTags.MONITOR_PANEL).assertDoesNotExist()
        compose.onNodeWithTag("obsidian_monitor").assertIsDisplayed()
        compose.onNodeWithTag("obsidian_looks").assertIsDisplayed()
    }

    @Test fun galleryCancelNeverRequestsDeletionOfEitherFile() {
        fun file(id: Int, format: String) = com.rawr.camera.storage.CaptureFile(
            android.net.Uri.parse("content://media/external/images/media/$id"), "DCIM", "PRISM_1.$format", 100, 1)
        val shot = com.rawr.camera.storage.RawrCaptureMedia(file(1, "jpg"), file(2, "dng"))
        var cancellations = 0
        var requests = 0
        compose.setContent {
            CaptureTheme {
                com.rawr.camera.ui.gallery.DeleteConfirmation(shot, { cancellations++ }, { requests++ })
            }
        }
        compose.onNodeWithText("PRISM_1.jpg").assertIsDisplayed()
        compose.onNodeWithText("PRISM_1.dng").assertIsDisplayed()
        compose.onNodeWithTag("delete_cancel").performClick()
        assertEquals(1, cancellations)
        assertEquals(0, requests)
    }

    @Test fun quickPageSurvivesDirectJumpAcrossMemToCustomize() {
        showCapture()
        center()
        openPage("customize")
        tile("lens_labels_mm").performClick()
        openPage("tools")
        tile("level").assertIsDisplayed()
        openPage("customize")
        assertTrue(quickState.arrangement.focalLengthLabels)
        tile("undo").performScrollTo().performClick()
        assertTrue(!quickState.arrangement.focalLengthLabels)
    }

    @Test fun quickPagesAreReachableWhenLegacyDrawerListsAreEmpty() {
        quickState = quickState.copy(arrangement = ControlArrangement.Default.copy(
            topDrawer = emptyList(), bottomDrawer = emptyList()))
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.VIEWFINDER).performTouchInput { swipeDown(startY = height * 0.2f) }
        tile("level").assertIsDisplayed()
        tile("page_image").performClick()
        tile("dcp").performScrollTo().assertIsDisplayed()
    }

    @Test fun diagnosticsSheetOpensFromQuickHubAndDisplaysZslAndHalMetrics() {
        showCapture()
        center()
        tile("diagnostics").performScrollTo().performClick()
        compose.onNodeWithTag("obsidian_diagnostics_sheet").assertIsDisplayed()
        compose.onNodeWithTag("diag_zsl_ring").assertIsDisplayed()
        tile("diag_profile").assertIsDisplayed()
        tile("diag_lens").assertIsDisplayed()
        tile("diag_af").performScrollTo().assertIsDisplayed()
        tile("close_diagnostics").performClick()
        compose.onNodeWithTag("obsidian_diagnostics_sheet").assertDoesNotExist()
    }

    @Test fun portraitModeShowsControlsAndDismissesBackToPhoto() {
        showCapture()
        compose.onNodeWithTag("obsidian_portrait").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("portrait_35").assertIsDisplayed()
        compose.onNodeWithTag("portrait_50").assertIsDisplayed()
        compose.onNodeWithTag("portrait_85").assertIsDisplayed()
        compose.onNodeWithTag("portrait_aperture").assertIsDisplayed()
        compose.onNodeWithTag(CaptureTestTags.captureMode("Photo")).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("portrait_aperture").assertDoesNotExist()
    }

    @Test fun photoDialModeCyclesEvZoomOffAndSettingsButtonVisible() {
        showCapture()
        compose.onNodeWithTag(CaptureTestTags.TOPBAR_SETTINGS).assertIsDisplayed()
        compose.onNodeWithTag("obsidian_ev_toggle").assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("photo_ev_island").assertIsDisplayed()
        compose.onNodeWithTag("obsidian_ev_toggle").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("photo_ev_island").assertDoesNotExist()
        compose.onNodeWithTag("obsidian_pro").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("pro_glass_island").assertIsDisplayed()
        compose.onNodeWithTag("obsidian_ev_toggle").assertDoesNotExist()
    }
}
