package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class C1AccessTest {
    private val local =
        AssistantSettings(
            provider = AssistantProvider.Custom,
            address = "https://fixture.ts.net:8443/v1",
            apiKey = "owner-chosen-fixture-key",
            model = "fixture",
        )

    @Test
    fun localModeAllowsEnteredLocalProfilesAndRejectsPublicDestinations() {
        assertTrue(C1Access.allowed(local))
        assertTrue(C1Access.allowed(local.copy(address = "https://other.ts.net:443/v1")))
        assertTrue(C1Access.allowed(local.copy(apiKey = "")))
        assertFalse(C1Access.allowed(local.copy(address = "https://public.invalid/v1")))
        assertFalse(C1Access.allowed(local.copy(provider = AssistantProvider.Gemini)))
        assertFalse(C1Access.allowed(AssistantSettings()))
        assertFalse(C1Access.allowed(local.copy(address = "")))
    }

    @Test
    fun hostedProfilesRequireExplicitAddressKeyAndCloudPermission() {
        AssistantProvider.entries.filter { !it.onOwnNetwork }.forEach { provider ->
            val settings = local.copy(provider = provider, address = "https://api.invalid/v1", localOnly = false)
            assertTrue(C1Access.allowed(settings))
            assertFalse(C1Access.allowed(settings.copy(apiKey = "")))
            assertFalse(C1Access.allowed(settings.copy(address = "")))
            assertFalse(C1Access.allowed(settings.copy(localOnly = true)))
            assertFalse(C1Access.allowed(settings.copy(address = "http://192.168.1.10/v1")))
        }
    }

    @Test
    fun onlySafeAddressesAndHeaderValuesAreAccepted() {
        val ollama = AssistantSettings(provider = AssistantProvider.Ollama, address = "http://192.168.1.10")
        assertTrue(C1Access.allowed(ollama))
        assertFalse(C1Access.allowed(ollama.copy(apiKey = "key")))
        assertFalse(C1Access.allowed(local.copy(address = "http://192.168.1.10/v1")))
        assertFalse(C1Access.allowed(local.copy(apiKey = "bad\r\nkey")))
        assertFalse(C1Access.allowed(local.copy(apiKey = "a".repeat(2049))))
        listOf(
            "https://owner@fixture.ts.net/v1",
            "https://fixture.ts.net/v1?x=1",
            "https://fixture.ts.net/v1#x",
            "https://fixture.ts.net:65536/v1",
        ).forEach { address -> assertFalse(C1Access.allowed(local.copy(address = address))) }
    }

    @Test
    fun changingDestinationCredentialOrPrivacyRequiresConversationIsolation() {
        assertFalse(C1Access.changedConnection(local, local.copy(model = "other")))
        assertTrue(C1Access.changedConnection(local, local.copy(provider = AssistantProvider.Gemini)))
        assertTrue(C1Access.changedConnection(local, local.copy(address = "https://other.invalid/v1")))
        assertTrue(C1Access.changedConnection(local, local.copy(apiKey = "new")))
        assertTrue(C1Access.changedConnection(local, local.copy(localOnly = false)))
    }
}
