package io.github.aimindseye.tenseven.cosgrove.ui

import android.view.KeyEvent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.aimindseye.tenseven.cosgrove.MainActivity
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.platform.AssistantStore
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The measurement manifest denies network access; no personal settings are used. */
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
    fun incompleteHostedProfileIsRejectedWithoutSendingAnything() {
        open(
            AssistantSettings(
                provider = AssistantProvider.Gemini,
                address = "",
                apiKey = "fixture-only",
            ),
        )
        compose.onNodeWithTag("c1-save-test").performClick()
        compose.onNodeWithText("Complete the provider and connection settings first.").assertExists()
    }

    @Test
    fun catalogWithoutProviderIsRejected() {
        open(AssistantSettings())
        compose.onNodeWithText("Choose your AI").assertExists()
        compose.onNodeWithTag("c1-save-test").assertDoesNotExist()
    }
}
