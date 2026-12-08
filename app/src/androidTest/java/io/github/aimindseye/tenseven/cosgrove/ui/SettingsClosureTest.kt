package io.github.aimindseye.tenseven.cosgrove.ui

import android.view.KeyEvent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** All actions are synthetic and never use a provider or the owner's storage. */
class SettingsClosureTest {
    @get:Rule
    val compose = createComposeRule()
    private val state = AssistantState()
    private val initial =
        AssistantSettings(
            provider = AssistantProvider.Custom,
            address = "https://fixture.ts.net:8443/v1",
            apiKey = "fixture-only",
            model = "local-chat",
        )
    private val actions = FixtureActions(state)
    private var hideInput: () -> Unit = {}

    private fun render() {
        state.settings = initial
        state.showSettings = true
        compose.setContent {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            SideEffect {
                hideInput = {
                    focus.clearFocus()
                    keyboard?.hide()
                }
            }
            MaterialTheme { AssistantSettingsScreen(state, actions) }
        }
    }

    private fun tag(value: String) = compose.onNodeWithTag(value)

    private fun click(value: String) {
        tag(value).performScrollTo().performClick()
    }

    private fun pressBack() {
        compose.waitForIdle()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
    }

    @Test
    fun backFromPanelThenTabClosesCleanSettings() {
        render()
        click("r643-model")
        pressBack()
        tag("r643-model").assertExists()
        tag("r643-tab-About").performClick()
        pressBack()
        compose.runOnIdle { assertFalse(state.showSettings) }
    }

    @Test
    fun failedSaveAndCloseRetainsDraftUntilDiscard() {
        render()
        click("r643-model")
        tag("r643-model-value").performScrollTo().performTextReplacement("new-fixture")
        compose.runOnIdle { hideInput() }
        compose.runOnIdle { actions.reject = true }
        tag("settings-done").performClick()
        compose.onNodeWithText("Save and close").performClick()
        compose.runOnIdle {
            assertTrue(state.showSettings)
            assertTrue(state.settingsSaveFailed)
            assertEquals(initial, state.settings)
        }
        compose.onNodeWithText("Discard").performClick()
        compose.runOnIdle { assertFalse(state.showSettings) }
    }

    @Test
    fun discoveryWhileResponsePendingAndExistingSoleModel() {
        render()
        click("r643-model")
        compose.runOnIdle { state.responseTesting = true }
        tag("catalog-test").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { state.responseTesting = false }
        click("catalog-test")
        tag("catalog-model-local-chat").performScrollTo().assertExists()
        compose.runOnIdle {
            assertEquals(initial, state.settings)
            assertEquals(0, actions.saves)
        }
    }

    @Test
    fun storedProviderProfileAndUnsavedDiagnosticBlocked() {
        render()
        click("r643-provider")
        compose.onNodeWithText("Gemini").performScrollTo().performClick()
        click("r643-overview")
        click("r643-diagnostics")
        tag("r641-test-response").performScrollTo().assertIsNotEnabled()
        tag("r643-save").performClick()
        compose.runOnIdle { assertEquals(actions.hosted, state.settings) }
    }

    @Test
    fun emptyPickerAndDirtyDraftDoNotCommitDiscovery() {
        render()
        click("r643-model")
        click("r643-choose-model")
        tag("r643-use-model").assertIsNotEnabled()
        compose.onNodeWithText("Cancel").performClick()
        tag("r643-model-value").performScrollTo().performTextReplacement("draft-model")
        compose.runOnIdle { hideInput() }
        compose.runOnIdle { state.models = listOf("new-model") }
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(initial, state.settings)
            assertEquals(0, actions.saves)
        }
        tag("catalog-test").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun diagnosticUnavailableWhileCatalogBusyOrSaveFailed() {
        render()
        click("r643-diagnostics")
        compose.runOnIdle { state.testing = true }
        tag("r641-test-response").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle {
            state.testing = false
            state.settingsSaveFailed = true
        }
        tag("r641-test-response").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { assertEquals(null, state.responseStatus) }
    }

    private class FixtureActions(
        private val state: AssistantState,
    ) : AssistantActions {
        var reject = false
        var saves = 0
        val hosted = AssistantSettings(provider = AssistantProvider.Gemini, apiKey = "synthetic", model = "fixture")

        override val providerSettings: (AssistantProvider) -> AssistantSettings? = {
            hosted.takeIf { profile -> profile.provider == it }
        }

        override fun send(text: String) = error("Unexpected send")

        override fun test(settings: AssistantSettings) {
            state.models = listOf("local-chat")
        }

        override fun save(settings: AssistantSettings) {
            saves++
            state.settingsSaveFailed = reject
            if (!reject) state.settings = settings
        }

        override fun talkDown() = Unit

        override fun talkUp() = Unit

        override fun downloadVoice() = Unit

        override fun removeVoice() = Unit

        override fun chooseVoice(id: String) = Unit

        override fun chooseAssistant() = Unit

        override fun answerSms(answer: SmsAnswer) = error("Unexpected SMS")
    }
}
