package io.github.aimindseye.tenseven.cosgrove.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class PrivateTransportTest {
    @Test
    fun publicEntryPointsRejectUnapprovedDestination() {
        val key = "p_" + "a".repeat(43)
        val denied = CallResult.HttpError("Private gateway required")
        for (base in listOf("http://127.0.0.1:1234/v1", "https://api.openai.com/v1", "$BASE/", "$BASE?x=1")) {
            assertEquals(denied, AssistantClient.models(base, key))
            assertEquals(denied, AssistantClient.chat(base, key, "{}"))
            assertEquals(denied, AssistantClient.diagnosticModels(base, key))
            assertEquals(denied, AssistantClient.diagnosticChat(base, key, "{}"))
        }
        assertEquals(denied, AssistantClient.models(BASE, "invalid"))
        assertEquals(denied, AssistantClient.models("", key))
        val invalidRequest = CallResult.HttpError("Request too large or empty")
        assertEquals(invalidRequest, AssistantClient.chat(BASE, key, ""))
        assertEquals(invalidRequest, AssistantClient.chat(BASE, key, "x".repeat(8193)))
    }

    private companion object {
        const val BASE = "https://private-gateway.invalid:8443/v1"
    }
}
