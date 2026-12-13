package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.ChatProtocol
import io.github.aimindseye.tenseven.cosgrove.core.ChatReply
import io.github.aimindseye.tenseven.cosgrove.core.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class F456OrchestrationTest {
    private val profile = AssistantSettings(
        provider = AssistantProvider.Custom,
        localOnly = true,
        address = "https://gateway.tail.ts.net:8443/v1",
        apiKey = "p_" + "a".repeat(43),
        model = "local-chat",
    )

    private fun reply(text: String) = CallResult.Ok(
        Json.write(mapOf("choices" to listOf(mapOf("message" to mapOf("content" to text))))),
    )

    @Test
    fun oneBoundedTool() {
        val methods = mutableListOf<String>()
        val result = F4Private.answer(profile, "body", "2+3", { true }, { _, _ -> reply("CALC add 2 3") }) {
            _, _, method, _, params ->
            methods.add(method)
            when (method) {
                "initialize" -> mapOf("protocolVersion" to "2025-11-25")
                "notifications/initialized" -> emptyMap<String, Any>()
                "tools/call" -> {
                    assertEquals("calculate", params["name"])
                    mapOf("isError" to false, "structuredContent" to mapOf("value" to 5.0))
                }
                else -> error("Unexpected method")
            }
        }
        assertEquals(listOf("initialize", "notifications/initialized", "tools/call"), methods)
        assertEquals(ChatReply.Text("5.0"), ChatProtocol.reply((result as CallResult.Ok).body))
    }

    @Test
    fun invalidPlanUsesOnlyPrivateChat() {
        var calls = 0
        val result = F4Private.answer(profile, "body", "question", { true }, { _, body ->
            calls++
            if (body == "body") reply("ordinary") else reply("SHELL id")
        }) { _, _, _, _, _ -> error("Unexpected tool") }
        assertEquals(2, calls)
        assertEquals(reply("ordinary"), result)
    }

    @Test
    fun deniedProfileCannotDispatch() {
        val result = F4Private.answer(profile.copy(localOnly = false), "body", "question", { error("DNS") }, {
            _, _ -> error("Chat")
        }) { _, _, _, _, _ -> error("RPC") }
        assertTrue(result is CallResult.HttpError)
    }

    @Test
    fun invalidInitializationStops() {
        val result = F4Private.answer(profile, "body", "2+3", { true }, { _, _ -> reply("CALC add 2 3") }) {
            _, _, method, _, _ ->
            assertEquals("initialize", method)
            mapOf("protocolVersion" to "bad")
        }
        assertTrue(result is CallResult.HttpError)
    }
}
