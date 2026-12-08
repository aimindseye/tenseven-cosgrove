package io.github.aimindseye.tenseven.cosgrove.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Tests only synthetic state; never accesses owner preferences, credentials, or a live provider. */
class SettingsDesignTest {
    @get:Rule val compose = createComposeRule()

    private fun render(): AssistantState {
        val state =
            AssistantState().apply {
                settings =
                    AssistantSettings(
                        provider = AssistantProvider.Custom,
                        address = "https://fixture.ts.net:8443/v1",
                        apiKey = "fixture-only",
                        model = "local-chat",
                    )
                showSettings = true
            }
        val actions =
            object : AssistantActions {
                override fun send(text: String) = error("Unexpected chat")

                override fun test(settings: AssistantSettings) = error("Unexpected network test")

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
        return state
    }

    @Test fun tabShellAndProviderSpecificFields() {
        val state = render()
        listOf("AI", "Voice", "Actions", "About").forEach { tab ->
            compose.onNodeWithTag("r643-tab-$tab").assertIsDisplayed().performClick()
        }
        compose.onNodeWithTag("r643-tab-AI").performClick()
        compose.onNodeWithTag("r643-connection").performScrollTo().performClick()
        compose.onNodeWithTag("r643-endpoint").assertIsDisplayed()
        compose.onNodeWithTag("r643-overview").performScrollTo().performClick()
        compose.onNodeWithTag("r643-provider").performScrollTo().performClick()
        compose.onNodeWithText("Gemini").performScrollTo().performClick()
        compose.onNodeWithTag("r643-endpoint").assertDoesNotExist()
        compose.onNodeWithText("Unsaved changes").assertExists()
        compose.runOnIdle { assertEquals(AssistantProvider.Custom, state.settings.provider) }
        compose.onNodeWithTag("settings-done").performClick()
        compose.onNodeWithText("Discard").performClick()
        compose.runOnIdle {
            assertEquals(AssistantProvider.Custom, state.settings.provider)
            assertEquals("fixture-only", state.settings.apiKey)
        }
    }
}
