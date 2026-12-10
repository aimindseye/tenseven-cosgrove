package io.github.aimindseye.tenseven.cosgrove.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Synthetic catalog, no network or credentials. Run on a compact device/emulator. */
class CatalogScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(models: List<String>): AssistantState {
        val state = AssistantState()
        state.settings = AssistantSettings(provider = AssistantProvider.Custom, address = "https://fixture.ts.net:8443/v1")
        val actions =
            object : AssistantActions {
                override fun send(text: String) = Unit

                override fun test(settings: AssistantSettings) {
                    state.models = models
                    state.testStatus = "Fixture catalog"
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
        return state
    }

    @Test
    fun soleModelIsDisplayedButRequiresExplicitSelectionAndSave() {
        val state = show(listOf("local-chat"))
        compose.onNodeWithTag("catalog-model-local-chat").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals("", state.settings.model) }
        compose.onNodeWithTag("r643-choose-model").performScrollTo().performClick()
        compose.onNodeWithTag("catalog-model-local-chat").performScrollTo().performClick()
        compose.onNodeWithTag("r643-use-model").performClick()
        compose.onNodeWithTag("r643-save").performClick()
        compose.onNodeWithTag("settings-done").performClick()
        compose.runOnIdle { assertEquals("local-chat", state.settings.model) }
    }

    @Test
    fun multipleModelsAreSelectable() {
        val state = show(listOf("local-chat", "other"))
        compose.onNodeWithTag("r643-choose-model").performScrollTo().performClick()
        compose
            .onNodeWithTag("catalog-model-other")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        compose.onNodeWithTag("r643-use-model").performClick()
        compose.onNodeWithTag("r643-save").performClick()
        compose.onNodeWithTag("settings-done").performClick()
        compose.runOnIdle { assertEquals("other", state.settings.model) }
    }
}
