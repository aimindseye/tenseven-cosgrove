package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class PrivateTransportTest {
    @Test
    fun publicEntryPointsRejectUnsafeOwnerSettings() {
        val saved =
            AssistantSettings(
                provider = AssistantProvider.Custom,
                address = "https://fixture.ts.net/v1",
                apiKey = "fixture-key",
            )
        val denied = CallResult.HttpError("Connection configuration not permitted")
        val invalid =
            listOf(
                saved.copy(address = "https://outside.invalid/v1"),
                saved.copy(address = "http://127.0.0.1:1234/v1"),
                saved.copy(address = "https://fixture.ts.net/v1?x=1"),
                saved.copy(address = "https://fixture.ts.net/v1#fragment"),
                saved.copy(apiKey = "invalid\nkey"),
                saved.copy(address = ""),
                saved.copy(provider = null),
            )
        invalid.forEach { settings ->
            assertEquals(denied, C1Transport.models(settings))
            assertEquals(denied, C1Transport.chat(settings, "{}"))
        }
        val invalidRequest = CallResult.HttpError("Request too large or empty")
        assertEquals(invalidRequest, C1Transport.chat(saved, ""))
        assertEquals(invalidRequest, C1Transport.chat(saved, "x".repeat(8193)))
    }
}
