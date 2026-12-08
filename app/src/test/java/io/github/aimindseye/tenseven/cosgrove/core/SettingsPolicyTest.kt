package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPolicyTest {
    private val saved =
        AssistantSettings(
            provider = AssistantProvider.Custom,
            address = "https://fixture.ts.net:8443/v1",
            apiKey = "fixture-only",
            model = "old",
        )

    @Test fun sameProviderPreservesAllFields() {
        assertEquals(saved, SettingsPolicy.selectProvider(saved, AssistantProvider.Custom))
    }

    @Test fun anotherProviderDoesNotInheritCredentials() {
        val changed = SettingsPolicy.selectProvider(saved, AssistantProvider.Gemini)
        assertEquals(AssistantProvider.Gemini, changed.provider)
        assertEquals("", changed.address)
        assertEquals("", changed.apiKey)
        assertEquals("", changed.model)
        assertEquals(saved.name, changed.name)
    }

    @Test fun storedProfilesAreProviderScoped() {
        val hosted = saved.copy(provider = AssistantProvider.Gemini, apiKey = "other-fixture")
        assertEquals(hosted, SettingsPolicy.selectProvider(saved, AssistantProvider.Gemini, hosted))
        assertEquals("", SettingsPolicy.selectProvider(saved, AssistantProvider.Gemini, saved).apiKey)
        assertEquals(saved, SettingsPolicy.selectProvider(hosted, AssistantProvider.Custom, saved))
    }

    @Test fun conditionalFields() {
        AssistantProvider.entries.forEach { provider ->
            assertEquals(provider.onOwnNetwork, SettingsPolicy.hasAddress(provider))
            assertEquals(provider.needsKey || provider == AssistantProvider.Custom, SettingsPolicy.hasKey(provider))
        }
        assertFalse(SettingsPolicy.hasAddress(null))
        assertFalse(SettingsPolicy.hasKey(null))
    }

    @Test fun soleModelPersistsWithoutChangingKey() {
        assertEquals(saved.copy(model = "local-chat"), SettingsPolicy.discovered(saved, saved, listOf("local-chat")))
        assertNull(SettingsPolicy.discovered(saved, saved.copy(address = "other"), listOf("local-chat")))
        assertNull(SettingsPolicy.discovered(saved, saved, emptyList()))
        assertNull(SettingsPolicy.discovered(saved, saved, listOf("a", "b")))
        assertNull(SettingsPolicy.discovered(saved, saved, listOf(" ")))
    }

    @Test fun normalization() {
        assertEquals(
            saved,
            SettingsPolicy.normalized(
                saved.copy(
                    name = " Cosgrove ",
                    model = " old ",
                    apiKey = " fixture-only ",
                    address = " ${saved.address} ",
                ),
            ),
        )
    }

    @Test fun onlyPrivatePilotAllowed() {
        assertTrue(SettingsPolicy.privatePilot(saved))
        assertFalse(SettingsPolicy.privatePilot(saved.copy(apiKey = "")))
        assertFalse(SettingsPolicy.privatePilot(saved.copy(address = "https://example.org/v1")))
        assertFalse(SettingsPolicy.privatePilot(saved.copy(address = "")))
        assertFalse(SettingsPolicy.privatePilot(saved.copy(provider = AssistantProvider.Ollama)))
    }
}
