package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.ChatProtocol
import io.github.aimindseye.tenseven.cosgrove.core.ChatReply
import io.github.aimindseye.tenseven.cosgrove.core.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class F456OrchestrationTest {
    private val profile =
        AssistantSettings(
            provider = AssistantProvider.Custom,
            localOnly = true,
            address = "https://gateway.tail.ts.net:8443/v1",
            apiKey = "p_" + "a".repeat(43),
            model = "local-chat",
        )

    private fun reply(text: String): CallResult.Ok {
        val message = mapOf("message" to mapOf("content" to text))
        return CallResult.Ok(Json.write(mapOf("choices" to listOf(message))))
    }

    private fun answerWith(
        question: String = "2+3",
        settings: AssistantSettings = profile,
        resolves: (String) -> Boolean = { true },
        chat: (AssistantSettings, String) -> CallResult = { _, _ -> reply("CALC add 2 3") },
        exchange: (String, Map<String, Any>) -> Map<*, *>? = { _, _ -> error("Unexpected RPC") },
    ): CallResult =
        F4Private.answer(
            settings,
            "body",
            question,
            F4Private.Transport(resolves, chat) { _, _, method, _, params -> exchange(method, params) },
        )

    private fun toolResponse(method: String): Map<*, *>? =
        when (method) {
            "initialize" -> mapOf("protocolVersion" to "2025-11-25")
            "notifications/initialized" -> emptyMap<String, Any>()
            "tools/call" -> mapOf("isError" to false, "structuredContent" to mapOf("value" to 5.0))
            else -> error("Unexpected method")
        }

    @Test
    fun oneBoundedTool() {
        val methods = mutableListOf<String>()
        val result =
            answerWith { method, params ->
                methods.add(method)
                if (method == "tools/call") assertEquals("calculate", params["name"])
                toolResponse(method)
            }
        assertEquals(listOf("initialize", "notifications/initialized", "tools/call"), methods)
        assertEquals(ChatReply.Text("5.0"), ChatProtocol.reply((result as CallResult.Ok).body))
    }

    @Test
    fun invalidPlanUsesOnlyPrivateChat() {
        var calls = 0
        val result =
            answerWith(chat = { _, body ->
                calls++
                if (body == "body") reply("ordinary") else reply("SHELL id")
            })
        assertEquals(2, calls)
        assertEquals(reply("ordinary"), result)
    }

    @Test
    fun deniedProfileCannotDispatch() {
        val denied = answerWith(settings = profile.copy(localOnly = false), resolves = { error("DNS") })
        assertTrue(denied is CallResult.HttpError)
        assertTrue(answerWith(resolves = { false }, chat = { _, _ -> error("Chat") }) is CallResult.HttpError)
    }

    @Test
    fun longQuestionsOnlyUsePrivateChat() {
        listOf("x".repeat(2049), "界".repeat(1500)).forEach { question ->
            val result =
                answerWith(question = question, chat = { _, body ->
                    assertEquals("body", body)
                    reply("ordinary")
                })
            assertEquals(reply("ordinary"), result)
        }
    }

    @Test
    fun classificationFailureStops() {
        val failed = answerWith(chat = { _, _ -> CallResult.HttpError("fixture") })
        assertTrue(failed is CallResult.HttpError)
        val malformed = answerWith(chat = { _, _ -> CallResult.Ok("{}") })
        assertTrue(malformed is CallResult.HttpError)
    }

    @Test
    fun invalidInitializationStops() {
        for (initial in listOf(null, mapOf("protocolVersion" to "bad"))) {
            val result =
                answerWith { method, _ ->
                    assertEquals("initialize", method)
                    initial
                }
            assertTrue(result is CallResult.HttpError)
        }
        val noNotice =
            answerWith { method, _ ->
                if (method == "notifications/initialized") null else toolResponse(method)
            }
        assertTrue(noNotice is CallResult.HttpError)
    }

    @Test
    fun invalidToolResultsStop() {
        val invalid =
            listOf(
                null,
                mapOf("isError" to true, "structuredContent" to mapOf("value" to 5.0)),
                mapOf("isError" to false),
                mapOf("isError" to false, "structuredContent" to mapOf("value" to "invalid")),
            )
        for (response in invalid) {
            val result =
                answerWith { method, _ ->
                    if (method == "tools/call") response else toolResponse(method)
                }
            assertTrue(result is CallResult.HttpError)
        }
    }

    @Test
    fun transportExceptionsStop() {
        assertTrue(answerWith { _, _ -> throw IOException("fixture") } is CallResult.HttpError)
        assertTrue(answerWith { _, _ -> throw IllegalArgumentException("fixture") } is CallResult.HttpError)
    }
}
