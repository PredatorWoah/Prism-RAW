package com.rawr.camera.settings.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.rawr.camera.registerComposeTestActivity
import com.rawr.camera.settings.architecture.OpenSection
import com.rawr.camera.settings.architecture.PersistentSettingsController
import com.rawr.camera.settings.model.SettingsDestination
import com.rawr.camera.settings.model.SettingsSection
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w384dp-h800dp")
class SettingsTooltipTest {
    init { registerComposeTestActivity() }

    @get:Rule val compose = createComposeRule()

    @Test
    fun holdingSettingsRowShowsTooltipWithoutTriggeringNavigation() {
        val controller = PersistentSettingsController()
        controller.dispatch(OpenSection(SettingsSection.Capture))
        compose.setContent {
            MaterialTheme {
                SettingsRoute(controller = controller, onExitSettings = {})
            }
        }
        compose.waitForIdle()
        val beforeDestination = controller.state.value.presentation.destination
        assertEquals(SettingsDestination.Section(SettingsSection.Capture), beforeDestination)
        compose.onNodeWithTag("obsidian_tooltip").assertDoesNotExist()

        val multiframeRow = compose.onNodeWithTag(SettingsTestTags.row("Capture", "multiframe"))
        multiframeRow.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_300L)
        compose.onNodeWithTag("obsidian_tooltip").assertIsDisplayed()
        multiframeRow.performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(beforeDestination, controller.state.value.presentation.destination)
    }
}
