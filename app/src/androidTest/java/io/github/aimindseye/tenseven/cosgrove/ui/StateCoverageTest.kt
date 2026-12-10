package io.github.aimindseye.tenseven.cosgrove.ui

import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.C1Result
import io.github.aimindseye.tenseven.cosgrove.core.C1Stage
import io.github.aimindseye.tenseven.cosgrove.core.ChatTurn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StateCoverageTest {
    @Test
    fun catalogInvalidationClearsBothPendingResults() {
        val state = AssistantState()
        val catalog = state.catalogVersion
        state.testing = true
        state.connectionChecking = true
        state.models = listOf("fixture")
        state.testStatus = "pending"
        state.connectionResult = C1Result(C1Stage.Model, "Pending selection")
        state.invalidateCatalog()
        assertEquals(catalog + 1, state.catalogVersion)
        assertFalse(state.testing)
        assertFalse(state.connectionChecking)
        assertTrue(state.models.isEmpty())
        assertNull(state.testStatus)
        assertNull(state.connectionResult)
        state.turns.add(ChatTurn(true, "fixture"))
        state.error = "fixture"
        state.newChat()
        assertTrue(state.turns.isEmpty())
        assertNull(state.error)
    }

    @Test
    fun defaultActionsHaveNoProviderOrConnectionSideEffects() {
        val actions =
            object : AssistantActions {
                override fun send(text: String) = Unit

                override fun test(settings: AssistantSettings) = Unit

                override fun save(settings: AssistantSettings) = Unit

                override fun talkDown() = Unit

                override fun talkUp() = Unit

                override fun downloadVoice() = Unit

                override fun removeVoice() = Unit

                override fun chooseVoice(id: String) = Unit

                override fun chooseAssistant() = Unit

                override fun answerSms(answer: SmsAnswer) = Unit
            }
        assertNull(actions.providerSettings(AssistantProvider.Custom))
        actions.checkConnection(AssistantSettings())
    }
}
