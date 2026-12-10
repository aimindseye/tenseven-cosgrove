package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class PrivateTransportTest {
    @Test
    fun runtimeLocalPolicyRejectsPublicEndpointAndUnsafeCredentials() {
        val settings =
            AssistantSettings(
                provider = AssistantProvider.Custom,
                address = "https://public.invalid/v1",
                apiKey = "fixture",
            )
        val denied = CallResult.HttpError("Connection policy denied")
        assertEquals(denied, C1Transport.models(settings))
        assertEquals(denied, C1Transport.chat(settings, "{}"))
        assertEquals(denied, C1Transport.models(settings.copy(address = "http://127.0.0.1/v1")))
        assertEquals(
            denied,
            C1Transport.models(settings.copy(address = "https://local.ts.net/v1", apiKey = "bad\rkey")),
        )
        assertEquals(
            CallResult.HttpError("Invalid configuration"),
            C1Transport.models(settings.copy(address = "")),
        )
    }
}
