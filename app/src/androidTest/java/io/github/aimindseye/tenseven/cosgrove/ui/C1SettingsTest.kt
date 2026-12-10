package io.github.aimindseye.tenseven.cosgrove.ui

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.C1Result
import io.github.aimindseye.tenseven.cosgrove.core.C1Stage
import io.github.aimindseye.tenseven.cosgrove.core.SettingsPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Synthetic Compose fixtures only; no saved owner credentials and no network operations. */
class C1SettingsTest {
    @get:Rule val compose = createComposeRule()

    private fun fixture(provider: AssistantProvider?): AssistantSettings =
        AssistantSettings(
            provider = provider,
            address = if (provider == AssistantProvider.Ollama) "http://192.0.2.1:11434" else "https://fixture.invalid/v1",
            apiKey = if (provider == AssistantProvider.Ollama || provider == null) "" else "fixture-not-a-secret",
            model = if (provider == null) "" else "fixture-model",
            localOnly = provider?.onOwnNetwork != false,
        )

    private class Actions(
        private val state: AssistantState,
    ) : AssistantActions {
        var checks = 0
        var reject = false
        var outcome: C1Result? = null
        var defer = false

        override fun send(text: String) = error("Unexpected conversation")

        override fun test(settings: AssistantSettings) = error("Unexpected separate discovery")

        override fun save(settings: AssistantSettings) {
            state.settingsSaveFailed = reject
            if (!reject) state.settings = settings
        }

        override val checkConnection: (AssistantSettings, String) -> Unit = { settings, message ->
            checks++
            assertEquals(state.settings, settings)
            if (defer) {
                state.connectionChecking = true
            } else {
                val result =
                    outcome ?: C1Result(
                        if (message.isBlank()) C1Stage.CatalogReady else C1Stage.Ready,
                        "Fixture result",
                        listOf(settings.model),
                        true,
                        true,
                        authenticationRequired = settings.provider != AssistantProvider.Ollama,
                    )
                state.connectionResult = result
                state.models = result.models
            }
        }

        override fun talkDown() = Unit

        override fun talkUp() = Unit

        override fun downloadVoice() = Unit

        override fun removeVoice() = Unit

        override fun chooseVoice(id: String) = Unit

        override fun chooseAssistant() = Unit

        override fun answerSms(answer: SmsAnswer) = error("Unexpected SMS")
    }

    @Test
    fun oneActionSavesThenChecksAndRendersStages() {
        val state = AssistantState().apply { settings = fixture(AssistantProvider.Custom) }
        val actions = Actions(state)
        compose.setContent { MaterialTheme { AssistantSettingsScreen(state, actions) } }
        compose.runOnIdle { actions.reject = true }
        compose.onNodeWithTag("c1-save-test").performClick()
        compose.runOnIdle { assertEquals(0, actions.checks) }
        compose.onNodeWithText("Save failed — settings not confirmed").assertExists()
        compose.runOnIdle { actions.reject = false }
        compose.onNodeWithTag("c1-save-test").performClick()
        compose.onNodeWithTag("c1-result").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Model available").assertExists()
        compose.onNodeWithTag("c1-stage-Response").assertExists()
        compose.runOnIdle { assertEquals(1, actions.checks) }
        compose.onNodeWithTag("manual-response").performScrollTo().performClick()
        compose.onNodeWithTag("response-send").assertIsNotEnabled()
        compose.onNodeWithTag("response-message").performTextReplacement("Manual fixture message")
        compose.onNodeWithTag("response-send").performClick()
        compose.onNodeWithText("AI is ready").assertExists()
        compose.runOnIdle { assertEquals(2, actions.checks) }
    }

    @Test
    fun providerFramesLightAndDark() {
        var selected by mutableStateOf<AssistantProvider?>(null)
        var dark by mutableStateOf(false)
        compose.setContent {
            key(selected, dark) {
                val state = remember { AssistantState().apply { settings = fixture(selected) } }
                val actions = remember { Actions(state) }
                MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                    AssistantSettingsScreen(state, actions)
                }
            }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val output = requireNotNull(context.getExternalFilesDir("c1-frames"))
        listOf(false, true).forEach { night ->
            (listOf<AssistantProvider?>(null) + AssistantProvider.entries).forEach { provider ->
                compose.runOnIdle {
                    selected = provider
                    dark = night
                }
                compose.waitForIdle()
                val name = "${provider?.name ?: "Unconfigured"}-${if (night) "dark" else "light"}"
                capture(File(output, "$name-top.png"))
                if (provider == null) {
                    compose.onNodeWithText("Choose your AI").assertExists()
                    compose.onNodeWithTag("c1-save-test").assertDoesNotExist()
                } else {
                    if (SettingsPolicy.hasAddress(provider)) {
                        compose.onNodeWithTag("r643-endpoint").performScrollTo().assertIsDisplayed()
                    } else {
                        compose.onNodeWithTag("r643-endpoint").assertDoesNotExist()
                    }
                    if (SettingsPolicy.hasKey(provider)) {
                        compose.onNodeWithTag("c1-api-key").performScrollTo().assertIsDisplayed()
                    } else {
                        compose.onNodeWithTag("c1-api-key").assertDoesNotExist()
                    }
                    compose.onNodeWithTag("r643-model").performScrollTo().performClick()
                    compose.onNodeWithTag("r643-model-value").assertIsDisplayed()
                    capture(File(output, "$name-model.png"))
                    compose.onNodeWithTag("r643-overview").performScrollTo().performClick()
                    compose.onNodeWithTag("c1-save-test").performClick()
                    compose.onNodeWithTag("c1-result").assertIsDisplayed()
                    compose.onNodeWithTag("r643-save").assertDoesNotExist()
                    if (provider == AssistantProvider.Ollama) {
                        compose.onNodeWithText("Not required").assertExists()
                    }
                    capture(File(output, "$name-result.png"))
                }
            }
        }
    }

    @Test
    fun pendingCheckAndMissingModelRequireExplicitSelection() {
        val state = AssistantState().apply { settings = fixture(AssistantProvider.Custom).copy(model = "") }
        val actions = Actions(state).apply { defer = true }
        compose.setContent { MaterialTheme { AssistantSettingsScreen(state, actions) } }
        compose.onNodeWithTag("c1-save-test").performClick()
        compose.onNodeWithTag("c1-checking").assertExists()
        compose.onNodeWithTag("r643-overview").performScrollTo().performClick()
        compose.onNodeWithTag("c1-save-test").assertIsNotEnabled()
        compose.runOnIdle {
            state.connectionChecking = false
            actions.defer = false
            actions.outcome = C1Result(C1Stage.Model, "Choose a model", listOf("fixture-model"), true)
        }
        compose.onNodeWithTag("c1-save-test").performClick()
        compose.onNodeWithText("Select model").assertExists()
        compose.onNodeWithTag("c1-select-model").performScrollTo().performClick()
        compose.onNodeWithTag("r643-choose-model").performScrollTo().performClick()
        compose.onNodeWithTag("catalog-model-fixture-model").performScrollTo().performClick()
        compose.onNodeWithTag("r643-use-model").performClick()
        compose.runOnIdle { assertEquals("", state.settings.model) }
        compose.onNodeWithTag("r643-save").performClick()
        compose.runOnIdle { assertEquals("fixture-model", state.settings.model) }
    }

    @Test
    fun focusedEndpointCanEnterAndLeavePendingAndCompletedResults() {
        val state = AssistantState().apply { settings = fixture(AssistantProvider.Custom) }
        val actions = Actions(state).apply { defer = true }
        compose.setContent { MaterialTheme { AssistantSettingsScreen(state, actions) } }
        val stages = listOf(C1Stage.Connection, C1Stage.Ready, C1Stage.Connection)
        stages.forEach { stage ->
            compose
                .onNodeWithTag("r643-endpoint")
                .performScrollTo()
                .performClick()
                .assertIsFocused()
            compose.onNodeWithTag("c1-save-test").performClick()
            compose.onNodeWithTag("c1-checking").assertExists()
            compose.runOnIdle {
                state.connectionResult = C1Result(stage, "Synthetic result")
                state.connectionChecking = false
            }
            compose.onNodeWithTag("c1-result").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("r643-overview").performScrollTo().performClick()
            compose.onNodeWithTag("r643-endpoint").performScrollTo().assertIsDisplayed()
        }
        compose.runOnIdle { assertEquals(stages.size, actions.checks) }
    }

    private fun capture(file: File) {
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        file.outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }
}
