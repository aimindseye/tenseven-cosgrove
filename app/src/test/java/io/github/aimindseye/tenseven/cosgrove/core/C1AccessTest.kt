package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class C1AccessTest {
    private val bound = "https://fixture.ts.net:8443/v1"
    private val privateSettings =
        AssistantSettings(
            provider = AssistantProvider.Custom,
            address = bound,
            apiKey = "p_" + "a".repeat(43),
            model = "local-chat",
        )

    @Test
    fun privateBuildNeverRoutesToOtherProvidersOrEndpoints() {
        assertEquals(C1Route.Private, C1Access.route(privateSettings, bound, false))
        assertEquals(C1Route.Denied, C1Access.route(privateSettings, "", false))
        assertEquals(
            C1Route.Denied,
            C1Access.route(privateSettings.copy(address = "https://other.invalid/v1"), bound, false),
        )
        assertEquals(C1Route.Denied, C1Access.route(privateSettings.copy(apiKey = "other"), bound, false))
        AssistantProvider.entries.filter { it != AssistantProvider.Custom }.forEach {
            assertEquals(C1Route.Denied, C1Access.route(privateSettings.copy(provider = it), bound, false))
        }
        assertEquals(C1Route.Denied, C1Access.route(privateSettings, bound, true))
        assertEquals(C1Route.Denied, C1Access.route(privateSettings, "", true))
    }

    @Test
    fun generalProviderProfilesHaveExplicitRoutes() {
        AssistantProvider.entries.filter { it.hostedBase != null }.forEach { provider ->
            val settings = AssistantSettings(provider = provider, apiKey = "fixture-key")
            assertEquals(C1Route.General, C1Access.route(settings, "", true))
            assertEquals(C1Route.Denied, C1Access.route(settings.copy(apiKey = ""), "", true))
        }
        val ollama = AssistantSettings(provider = AssistantProvider.Ollama, address = "http://192.168.1.20:11434")
        assertEquals(C1Route.General, C1Access.route(ollama, "", true))
        assertEquals(C1Route.Denied, C1Access.route(ollama.copy(apiKey = "fixture-key"), "", true))
        val custom = AssistantSettings(provider = AssistantProvider.Custom, address = "https://example.invalid/v1")
        assertEquals(C1Route.General, C1Access.route(custom, "", true))
        assertEquals(C1Route.General, C1Access.route(custom.copy(apiKey = "fixture-key"), "", true))
        assertEquals(
            C1Route.Denied,
            C1Access.route(custom.copy(address = "http://192.168.1.20/v1", apiKey = "fixture-key"), "", true),
        )
        assertEquals(C1Route.Denied, C1Access.route(custom.copy(address = "http://example.invalid/v1"), "", true))
        assertEquals(C1Route.Denied, C1Access.route(custom.copy(apiKey = "bad\r\nkey"), "", true))
        assertEquals(C1Route.Denied, C1Access.route(custom.copy(apiKey = "a".repeat(2049)), "", true))
        assertEquals(
            C1Route.Denied,
            C1Access.route(custom.copy(address = "https://example.invalid:65536/v1"), "", true),
        )
        assertEquals(C1Route.Denied, C1Access.route(AssistantSettings(), "", true))
    }

    @Test
    fun changingDestinationOrCredentialRequiresConversationIsolation() {
        assertFalse(C1Access.changedConnection(privateSettings, privateSettings.copy(model = "other")))
        assertTrue(
            C1Access.changedConnection(privateSettings, privateSettings.copy(provider = AssistantProvider.Gemini)),
        )
        assertTrue(
            C1Access.changedConnection(privateSettings, privateSettings.copy(address = "https://other.invalid/v1")),
        )
        assertTrue(C1Access.changedConnection(privateSettings, privateSettings.copy(apiKey = "new")))
    }
}
