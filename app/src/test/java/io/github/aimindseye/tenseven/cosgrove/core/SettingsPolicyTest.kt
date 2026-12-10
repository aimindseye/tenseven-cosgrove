package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
            assertTrue(SettingsPolicy.hasAddress(provider))
            assertEquals(provider.needsKey || provider == AssistantProvider.Custom, SettingsPolicy.hasKey(provider))
        }
        assertFalse(SettingsPolicy.hasAddress(null))
        assertFalse(SettingsPolicy.hasKey(null))
    }

    @Test fun changedAddressClearsCredentialAndModelUntilOwnerEntersThem() {
        assertEquals(saved, SettingsPolicy.withAddress(saved, " ${saved.address} "))
        val changed = SettingsPolicy.withAddress(saved, "https://another.ts.net/v1")
        assertEquals("https://another.ts.net/v1", changed.address)
        assertEquals("", changed.apiKey)
        assertEquals("", changed.model)
        assertEquals(saved.provider, changed.provider)
        assertEquals(saved.localOnly, changed.localOnly)
        assertEquals("fixture-only", saved.apiKey)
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
}
