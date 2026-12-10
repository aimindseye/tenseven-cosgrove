package io.github.aimindseye.tenseven.cosgrove.ui

import android.view.KeyEvent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import io.github.aimindseye.tenseven.cosgrove.MainActivity
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.platform.AssistantStore
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Uses synthetic settings. Missing configuration is rejected before networking. */
class DiagnosticClosureTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun open(settings: AssistantSettings) {
        compose.activityRule.scenario.onActivity { activity ->
            assertTrue(AssistantStore(activity).save(settings))
        }
        compose.activityRule.scenario.recreate()
        compose.activityRule.scenario.onActivity { activity ->
            activity.onKeyDown(KeyEvent.KEYCODE_MENU, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU))
        }
    }

    @Test
    fun manualDiagnosticWithoutModelIsRejected() {
        open(
            AssistantSettings(
                provider = AssistantProvider.Custom,
                address = "https://fixture.ts.net:8443/v1",
                apiKey = "fixture-only",
            ),
        )
        compose.onNodeWithTag("r643-diagnostics").performScrollTo().performClick()
        compose.onNodeWithTag("r641-test-response").performScrollTo().performClick()
        compose.onNodeWithTag("response-message").performTextReplacement("Manual fixture message")
        compose.onNodeWithTag("response-send").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Complete the connection settings and choose a model.").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun catalogWithoutProviderIsRejected() {
        open(AssistantSettings())
        compose.onNodeWithText("Choose your AI").assertExists()
        compose.onNodeWithTag("c1-save-test").assertDoesNotExist()
    }
}
