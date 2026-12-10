package io.github.aimindseye.tenseven.cosgrove.ui

import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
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
        val response = state.responseVersion
        state.testing = true
        state.responseTesting = true
        state.models = listOf("fixture")
        state.testStatus = "pending"
        state.responseStatus = "pending"
        state.invalidateCatalog()
        assertEquals(catalog + 1, state.catalogVersion)
        assertEquals(response + 1, state.responseVersion)
        assertFalse(state.testing)
        assertFalse(state.responseTesting)
        assertTrue(state.models.isEmpty())
        assertNull(state.testStatus)
        assertNull(state.responseStatus)
        state.responseStatus = "next"
        state.responseTesting = true
        state.invalidateResponse()
        assertEquals(response + 2, state.responseVersion)
        assertNull(state.responseStatus)
        assertFalse(state.responseTesting)
        state.turns.add(ChatTurn(true, "fixture"))
        state.error = "fixture"
        state.newChat()
        assertTrue(state.turns.isEmpty())
        assertNull(state.error)
    }

    @Test
    fun defaultActionsHaveNoProviderOrResponseSideEffects() {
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
        actions.testResponse(AssistantSettings(), "Fixture")
    }
}
