package io.github.aimindseye.tenseven.cosgrove.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ManualDiagnosticScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun catalogAndResponseRequireExplicitSelectionAndMessage() {
        val state = AssistantState()
        state.settings =
            AssistantSettings(provider = AssistantProvider.Custom, address = "https://fixture.ts.net:8443/v1", apiKey = "fixture-only")
        var submitted = ""
        val actions =
            object : AssistantActions {
                override fun send(text: String) = error("Diagnostic must not use personal chat")

                override fun test(settings: AssistantSettings) {
                    state.models = listOf("local-chat")
                    state.testStatus = "Fixture catalog"
                }

                override val testResponse: (AssistantSettings, String) -> Unit = { settings, message ->
                    assertEquals("local-chat", settings.model)
                    submitted = message
                    state.responseStatus = "Fixture response received"
                }

                override fun save(settings: AssistantSettings) {
                    state.settings = settings
                }

                override fun talkDown() = Unit

                override fun talkUp() = Unit

                override fun downloadVoice() = Unit

                override fun removeVoice() = Unit

                override fun chooseVoice(id: String) = Unit

                override fun chooseAssistant() = Unit

                override fun answerSms(answer: SmsAnswer) = Unit
            }
        compose.setContent { MaterialTheme { AssistantSettingsScreen(state, actions) } }
        compose.onNodeWithTag("r643-model").performScrollTo().performClick()
        compose.onNodeWithTag("catalog-test").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("r643-choose-model").performScrollTo().performClick()
        compose.onNodeWithTag("catalog-model-local-chat").performScrollTo().performClick()
        compose.onNodeWithTag("r643-use-model").performClick()
        compose.onNodeWithTag("r643-save").performClick()
        compose.onNodeWithTag("r643-overview").performScrollTo().performClick()
        compose.onNodeWithTag("r643-diagnostics").performScrollTo().performClick()
        compose.onNodeWithTag("r641-test-response").performScrollTo().performClick()
        compose.onNodeWithTag("response-send").assertIsNotEnabled()
        compose.onNodeWithTag("response-message").performTextReplacement("My explicit fixture message")
        compose.onNodeWithTag("response-send").performClick()
        compose.onNodeWithTag("r641-response-result").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Fixture response received").assertExists()
        compose.runOnIdle { assertEquals("My explicit fixture message", submitted) }
    }
}
