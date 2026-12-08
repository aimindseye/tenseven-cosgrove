package io.github.aimindseye.tenseven.cosgrove.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.aimindseye.tenseven.cosgrove.core.Appearance
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.AssistantText.t
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

/** Synthetic settings actions: no network, owner data, or permission requests. */
class ThresholdSettingsTest {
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

    private fun render() {
        state.settings = initial
        state.showSettings = true
        compose.setContent { MaterialTheme { AssistantSettingsScreen(state, actions) } }
    }

    private fun tag(value: String) = compose.onNodeWithTag(value)

    private fun click(value: String) {
        tag(value).performScrollTo().performClick()
    }

    @Test
    fun saveAppearanceAndClose() {
        render()
        tag("r643-tab-About").performClick()
        compose.onNodeWithText(t("appearance_tenseven")).performScrollTo().performClick()
        tag("settings-done").performClick()
        compose.onNodeWithText("Save and close").performClick()
        compose.runOnIdle {
            assertFalse(state.showSettings)
            assertEquals(Appearance.TenSeven, state.settings.appearance)
            assertEquals(1, actions.saves)
        }
    }

    @Test
    fun appearanceCanReturnToOriginalWithoutSaving() {
        render()
        tag("r643-tab-About").performClick()
        compose.onNodeWithText(t("appearance_tenseven")).performScrollTo().performClick()
        compose.onNodeWithText(t("appearance_phone")).performScrollTo().performClick()
        tag("settings-done").performClick()
        compose.runOnIdle {
            assertFalse(state.showSettings)
            assertEquals(initial, state.settings)
            assertEquals(0, actions.saves)
        }
    }

    @Test
    fun activeProviderFallbackPreservesSettings() {
        render()
        click("r643-provider")
        compose.onNodeWithText("Private gateway / custom server").performScrollTo().performClick()
        tag("r643-endpoint").assertExists()
        tag("settings-done").performClick()
        compose.runOnIdle {
            assertFalse(state.showSettings)
            assertEquals(initial, state.settings)
            assertEquals(0, actions.saves)
        }
    }

    @Test
    fun catalogCannotStartWhenAlreadyTesting() {
        render()
        click("r643-model")
        compose.runOnIdle { state.testing = true }
        tag("catalog-test").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { assertEquals(0, actions.catalogs) }
    }

    @Test
    fun responseCannotStartWhenAlreadyTesting() {
        render()
        click("r643-diagnostics")
        compose.runOnIdle { state.responseTesting = true }
        tag("r641-test-response").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { assertEquals(0, actions.responses) }
    }

    private class FixtureActions(
        private val state: AssistantState,
    ) : AssistantActions {
        var saves = 0
        var catalogs = 0
        var responses = 0

        override fun send(text: String) = error("Unexpected send")

        override fun test(settings: AssistantSettings) {
            catalogs++
        }

        override val testResponse: (AssistantSettings) -> Unit = { responses++ }

        override fun save(settings: AssistantSettings) {
            saves++
            state.settings = settings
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
