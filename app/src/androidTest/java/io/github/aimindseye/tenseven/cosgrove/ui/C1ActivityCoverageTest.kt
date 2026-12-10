package io.github.aimindseye.tenseven.cosgrove.ui

import android.view.KeyEvent
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import io.github.aimindseye.tenseven.cosgrove.BuildConfig
import io.github.aimindseye.tenseven.cosgrove.MainActivity
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.AssistantText.t
import io.github.aimindseye.tenseven.cosgrove.platform.AssistantStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Real activity on a fresh private debug emulator. All requests must fail before networking. */
class C1ActivityCoverageTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val profile =
        AssistantSettings(
            provider = AssistantProvider.Custom,
            address = "https://fixture.invalid/v1",
            apiKey = "fixture-only",
            model = "fixture-model",
        )

    private fun load(settings: AssistantSettings) {
        assertFalse(BuildConfig.GENERAL_PROVIDERS)
        compose.activityRule.scenario.onActivity { activity ->
            assertTrue(AssistantStore(activity).save(settings))
        }
        compose.activityRule.scenario.recreate()
    }

    private fun menu() {
        compose.activityRule.scenario.onActivity { activity ->
            activity.onKeyDown(KeyEvent.KEYCODE_MENU, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU))
        }
    }

    private fun awaitText(expected: String) {
        compose.waitUntil(TIMEOUT_MS) {
            compose.onAllNodesWithText(expected, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun incompleteSavedConfigurationStopsBeforeNetwork() {
        load(profile.copy(address = ""))
        menu()
        compose.onNodeWithTag("c1-save-test").performClick()
        awaitText("Complete the provider and connection settings first.")
        compose.onNodeWithText("Connection needs attention").assertExists()
        compose.onNodeWithTag("r643-overview").performScrollTo().performClick()
        compose.onNodeWithTag("c1-last-result").performScrollTo().assertExists()
        menu()
        compose.onNodeWithTag("settings-done").assertDoesNotExist()
    }

    @Test
    fun unapprovedSavedGatewayCompletesAsFailureAndCanBeEdited() {
        load(profile)
        menu()
        compose.onNodeWithTag("c1-save-test").performClick()
        awaitText("This build does not permit the selected provider or credential.")
        compose.onNodeWithText("AI is ready").assertDoesNotExist()
        compose.onNodeWithTag("r643-overview").performScrollTo().performClick()
        compose.onNodeWithTag("c1-last-result").performScrollTo().assertExists()
        compose.onNodeWithTag("r643-endpoint").performScrollTo().performTextReplacement("https://other.invalid/v1")
        compose.onNodeWithTag("c1-last-result").assertDoesNotExist()
        menu()
        compose.onNodeWithText("Save your changes before leaving settings?").assertExists()
        compose.onNodeWithText("Save and close").performClick()
        compose.activityRule.scenario.onActivity { activity ->
            assertEquals("https://other.invalid/v1", AssistantStore(activity).load().address)
        }
        compose.onNodeWithTag("settings-done").assertDoesNotExist()
    }

    @Test
    fun deniedConversationIsClearedWhenChangingEndpoint() {
        load(profile)
        val question = "Explain a synthetic rectangle."
        compose.onNode(hasSetTextAction()).performTextReplacement(question)
        compose.onNodeWithText(t("send")).performClick()
        awaitText("Private gateway required")
        compose.onNodeWithText(question).assertExists()
        menu()
        compose.onNodeWithTag("r643-endpoint").performScrollTo().performTextReplacement("https://next.invalid/v1")
        compose.onNodeWithTag("r643-save").performClick()
        compose.onNodeWithTag("settings-done").performClick()
        compose.onNodeWithText(question).assertDoesNotExist()
        compose.onNodeWithText("Private gateway required", substring = true).assertDoesNotExist()
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
    }
}
