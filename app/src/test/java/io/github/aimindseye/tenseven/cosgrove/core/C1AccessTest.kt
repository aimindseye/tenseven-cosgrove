package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class C1AccessTest {
    private val saved =
        AssistantSettings(
            provider = AssistantProvider.Custom,
            address = "https://fixture.ts.net:8443/v1",
            apiKey = "owner-entered-key",
            model = "owner-model",
        )

    @Test
    fun everyProviderRequiresAnOwnerEnteredAddress() {
        val empty = AssistantSettings()
        assertTrue(empty.localOnly)
        assertEquals(null, empty.provider)
        assertEquals("", empty.address)
        assertEquals("", empty.apiKey)
        assertEquals("", empty.model)
        AssistantProvider.entries.forEach { provider ->
            val profile = empty.copy(provider = provider)
            assertEquals(ApiBase.Problem(SetupProblem.NoAddress), profile.base())
            assertFalse(C1Access.allowed(profile))
        }
    }

    @Test
    fun localOnlyUsesTheSavedAddressAndRejectsExternalDestinations() {
        assertTrue(C1Access.allowed(saved))
        assertTrue(C1Access.allowed(saved.copy(address = "https://another.ts.net:9443/api/v1", apiKey = "other-key")))
        assertTrue(C1Access.allowed(saved.copy(apiKey = "p_" + "a".repeat(43))))
        assertFalse(C1Access.allowed(saved.copy(address = "https://outside.invalid/v1")))
        assertTrue(C1Access.allowed(saved.copy(address = "https://outside.invalid/v1", localOnly = false)))
        AssistantProvider.entries.filter { !it.onOwnNetwork }.forEach { provider ->
            val profile = saved.copy(provider = provider, address = "https://fixture.invalid/v1")
            assertFalse(C1Access.allowed(profile))
            assertTrue(C1Access.allowed(profile.copy(localOnly = false)))
            assertFalse(C1Access.allowed(profile.copy(localOnly = false, apiKey = "")))
            assertFalse(C1Access.allowed(profile.copy(localOnly = false, address = "http://192.168.1.20/v1")))
        }
    }

    @Test
    fun unsafeAddressAndCredentialInputsAreRejected() {
        val malformed =
            listOf(
                "",
                "https://name@fixture.ts.net/v1",
                "https://fixture.ts.net/v1?q=1",
                "https://fixture.ts.net/v1#fragment",
                "https://fixture.ts.net:65536/v1",
                "http://outside.invalid/v1",
                "http://192.168.1.20/v1",
            )
        malformed.forEach { assertFalse(C1Access.allowed(saved.copy(address = it))) }
        assertFalse(C1Access.allowed(saved.copy(apiKey = "bad\r\nkey")))
        assertFalse(C1Access.allowed(saved.copy(apiKey = "a".repeat(2049))))
        val ollama = AssistantSettings(provider = AssistantProvider.Ollama, address = "http://192.168.1.20:11434")
        assertTrue(C1Access.allowed(ollama))
        assertFalse(C1Access.allowed(ollama.copy(apiKey = "fixture-key")))
        assertTrue(C1Access.allowed(saved.copy(apiKey = "")))
    }

    @Test
    fun changingDestinationCredentialOrPrivacyRequiresConversationIsolation() {
        assertFalse(C1Access.changedConnection(saved, saved.copy(model = "other")))
        assertTrue(C1Access.changedConnection(saved, saved.copy(provider = AssistantProvider.Gemini)))
        assertTrue(C1Access.changedConnection(saved, saved.copy(address = "https://other.invalid/v1")))
        assertTrue(C1Access.changedConnection(saved, saved.copy(apiKey = "new")))
        assertTrue(C1Access.changedConnection(saved, saved.copy(localOnly = false)))
    }
}
