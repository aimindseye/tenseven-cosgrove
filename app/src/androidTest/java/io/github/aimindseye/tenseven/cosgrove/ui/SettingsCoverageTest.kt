package io.github.aimindseye.tenseven.cosgrove.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import io.github.aimindseye.tenseven.cosgrove.core.Appearance
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.AssistantText.t
import io.github.aimindseye.tenseven.cosgrove.core.MessagingApps
import io.github.aimindseye.tenseven.cosgrove.core.SpeechModels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Synthetic UI actions only. No real inference, voice download, settings intents or SMS. */
class SettingsCoverageTest {
    @get:Rule
    val compose = createComposeRule()

    private val state = AssistantState()
    private val actions = FixtureActions(state)

    private fun render(settings: AssistantSettings = AssistantSettings()) {
        state.settings = settings
        state.showSettings = true
        state.messagingApps = listOf(MessagingApps.MESSAGES, MessagingApps.byId("whatsapp"))
        compose.setContent { MaterialTheme { AssistantSettingsScreen(state, actions) } }
    }

    private fun tag(value: String) = compose.onNodeWithTag(value)

    private fun click(value: String) {
        tag(value).performScrollTo().performClick()
    }

    private fun text(value: String) {
        compose.onNodeWithText(value).performScrollTo().performClick()
    }

    private fun tab(value: String) {
        tag("r643-tab-$value").performClick()
    }

    @Test
    fun providerConnectionSaveFailureAndExit() {
        render()
        click("r643-provider")
        text(t("provider_ollama"))
        tag("r643-endpoint").performScrollTo().performTextReplacement("http://192.0.2.1:11434")
        tag("r643-save").performClick()
        compose.runOnIdle { assertEquals(AssistantProvider.Ollama, state.settings.provider) }
        click("r643-overview")
        click("r643-model")
        tag("r643-model-value").performScrollTo().performTextReplacement("fixture-model")
        tag("catalog-test").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { actions.rejectSave = true }
        tag("r643-save").performClick()
        compose.onNodeWithText("Save failed — settings not confirmed").assertExists()
        tag("settings-done").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { actions.rejectSave = false }
        tag("settings-done").performClick()
        compose.onNodeWithText("Save and close").performClick()
        compose.runOnIdle {
            assertFalse(state.showSettings)
            assertEquals("fixture-model", state.settings.model)
        }
    }

    @Test
    fun discoveryPickerAndDiagnosticsStates() {
        render(
            AssistantSettings(
                provider = AssistantProvider.Custom,
                address = "https://fixture.ts.net:8443/v1",
                apiKey = "fixture-only",
                model = "local-chat",
            ),
        )
        click("r643-model")
        compose.runOnIdle { state.testing = true }
        tag("catalog-test").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { state.testing = false }
        click("catalog-test")
        click("r643-choose-model")
        compose.onNode(hasSetTextAction() and hasText("Search models")).performTextReplacement("other")
        tag("catalog-model-local-chat").assertDoesNotExist()
        tag("catalog-model-other").performScrollTo().performClick()
        compose.onNodeWithText("Cancel").performClick()
        click("r643-overview")
        click("r643-diagnostics")
        compose.runOnIdle { state.responseTesting = true }
        tag("r641-test-response").performScrollTo().assertIsNotEnabled()
        compose.runOnIdle { state.responseTesting = false }
        click("r641-test-response")
        tag("r641-response-result").assertExists()
        text("Reset test status")
        compose.runOnIdle { assertEquals(null, state.responseStatus) }
    }

    @Test
    fun voiceActionsAndAppearance() {
        render()
        tab("Voice")
        text(SpeechModels.ALL.last().name)
        compose.runOnIdle { assertEquals(SpeechModels.ALL.last().id, state.settings.speechModel) }
        text(
            t(
                "voice_download",
                SpeechModels.ALL
                    .last()
                    .megabytes
                    .toString(),
            ),
        )
        compose.runOnIdle { assertTrue(state.voiceDownloading) }
        compose.runOnIdle {
            state.voiceDownloading = false
            state.voiceReady = true
            state.voiceStatus = "Fixture ready"
        }
        text(t("voice_remove"))
        compose.runOnIdle { assertFalse(state.voiceReady) }
        tab("Actions")
        text(t("assistant_choose"))
        compose.runOnIdle { assertTrue(state.isAssistant) }
        text("WhatsApp")
        tag("r643-save").performClick()
        compose.runOnIdle { assertEquals("whatsapp", state.settings.messagingApp) }
        text(t("messages_app"))
        tab("About")
        compose.onNode(hasSetTextAction() and hasText(t("name"))).performScrollTo().performTextReplacement("Fixture")
        text(t("appearance_tenseven"))
        tag("r643-save").performClick()
        compose.runOnIdle {
            assertEquals(Appearance.TenSeven, state.settings.appearance)
            assertEquals("Fixture", state.settings.name)
        }
    }

    @Test
    fun unavailablePrivateDiagnosticsAndCleanExit() {
        render()
        click("r643-diagnostics")
        compose
            .onNodeWithText(
                "Synthetic response test requires a saved private Tailscale HTTPS gateway.",
            ).assertExists()
        tag("settings-done").performClick()
        compose.runOnIdle { assertFalse(state.showSettings) }
    }

    private class FixtureActions(
        private val state: AssistantState,
    ) : AssistantActions {
        var rejectSave = false

        override fun send(text: String) = error("Unexpected send")

        override fun test(settings: AssistantSettings) {
            state.models = listOf("local-chat", "other")
            state.testStatus = "Fixture catalog"
        }

        override val testResponse: (AssistantSettings) -> Unit = {
            state.responseStatus = "Fixture response"
        }

        override fun save(settings: AssistantSettings) {
            state.settingsSaveFailed = rejectSave
            if (!rejectSave) state.settings = settings
        }

        override fun talkDown() = Unit

        override fun talkUp() = Unit

        override fun downloadVoice() {
            state.voiceDownloading = true
        }

        override fun removeVoice() {
            state.voiceReady = false
        }

        override fun chooseVoice(id: String) {
            state.settings = state.settings.copy(speechModel = id)
        }

        override fun chooseAssistant() {
            state.isAssistant = true
        }

        override fun answerSms(answer: SmsAnswer) = error("Unexpected SMS")
    }
}
