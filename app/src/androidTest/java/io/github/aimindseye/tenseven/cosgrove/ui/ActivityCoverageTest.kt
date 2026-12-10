package io.github.aimindseye.tenseven.cosgrove.ui

import android.view.KeyEvent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import io.github.aimindseye.tenseven.cosgrove.MainActivity
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.platform.AssistantStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Runs only in an empty disposable emulator package with synthetic settings. */
class ActivityCoverageTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun realActivityBlocksPublicEndpointInLocalOnlyMode() {
        compose.activityRule.scenario.onActivity { activity ->
            assertTrue(
                AssistantStore(activity).save(
                    AssistantSettings(
                        provider = AssistantProvider.Custom,
                        address = "https://fixture.invalid/v1",
                        apiKey = "fixture-only",
                        model = "local-chat",
                    ),
                ),
            )
        }
        compose.activityRule.scenario.recreate()
        compose.activityRule.scenario.onActivity { activity ->
            activity.onKeyDown(KeyEvent.KEYCODE_MENU, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU))
        }
        compose.onNodeWithTag("r643-model").performScrollTo().performClick()
        compose.onNodeWithTag("r643-model-value").performScrollTo().performTextReplacement("fixture-model")
        compose.onNodeWithTag("r643-save").performClick()
        compose.activityRule.scenario.onActivity { activity ->
            assertEquals("fixture-model", AssistantStore(activity).load().model)
        }
        compose.onNodeWithTag("catalog-test").performScrollTo().performClick()
        awaitText("Connection policy denied")
        compose.onNodeWithTag("r643-overview").performScrollTo().performClick()
        compose.onNodeWithTag("r643-diagnostics").performScrollTo().performClick()
        compose.onNodeWithTag("r641-test-response").performScrollTo().performClick()
        compose.onNodeWithTag("response-message").performTextReplacement("Manual fixture message")
        compose.onNodeWithTag("response-send").performClick()
        awaitText("Check the local-only policy, server address and API key.")
        compose.onNodeWithTag("settings-done").performClick()
    }

    private fun awaitText(expected: String) {
        compose.waitUntil(WAIT_MS) {
            compose.onAllNodesWithText(expected, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val WAIT_MS = 10_000L
    }
}
