package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.ApiBase
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.ChatProtocol
import io.github.aimindseye.tenseven.cosgrove.core.ChatReply
import io.github.aimindseye.tenseven.cosgrove.core.ChatTurn
import io.github.aimindseye.tenseven.cosgrove.core.F4Planner
import io.github.aimindseye.tenseven.cosgrove.core.Json
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.URI
import javax.net.ssl.HttpsURLConnection

/** Private-only chat integration. Never consumes model output as a phone action. */
object F4Private {
    private const val VERSION = "2025-11-25"
    private const val MAX_RESULT = 65536
    private const val MAX_CALENDAR_DAYS = 3_652_058.0
    private const val MAX_QUESTION = 2048
    private const val MAX_CLASSIFIER_BYTES = 4096
    private const val HTTP_OK = 200
    private const val HTTP_ACCEPTED = 202
    private const val CONNECT_MS = 8000
    private const val READ_MS = 45000
    private val hostPattern = Regex("[a-z0-9][a-z0-9-]{0,62}\\.[a-z0-9][a-z0-9-]{0,62}\\.ts\\.net")
    private val tokenPattern = Regex("p_[A-Za-z0-9_-]{43}")

    internal fun base(settings: AssistantSettings): URI? {
        val raw = (settings.base() as? ApiBase.Ready)?.url ?: return null
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        return uri.takeIf {
            settings.provider == AssistantProvider.Custom && settings.localOnly && settings.model == "local-chat" &&
                tokenPattern.matches(settings.apiKey) && it.scheme == "https" && it.port == 8443 && it.rawPath == "/v1" &&
                hostPattern.matches(it.host.orEmpty()) && it.rawUserInfo == null && it.rawQuery == null && it.rawFragment == null
        }
    }

    private fun tailnet(host: String): Boolean = runCatching {
        val addresses = InetAddress.getAllByName(host)
        addresses.isNotEmpty() && addresses.all {
            val bytes = it.address
            bytes.size == 4 && bytes[0].toInt() == 100 && (bytes[1].toInt() and 255) in 64..127
        }
    }.getOrDefault(false)

    private fun failure() = CallResult.HttpError("Private Gateway or tool unavailable")

    fun answer(settings: AssistantSettings, body: String, question: String): CallResult =
        answer(settings, body, question, ::tailnet, C1Transport::chat, ::rpc)

    internal fun answer(
        settings: AssistantSettings,
        body: String,
        question: String,
        resolves: (String) -> Boolean,
        chat: (AssistantSettings, String) -> CallResult,
        exchange: (URI, String, String, Int?, Map<String, Any>) -> Map<*, *>?,
    ): CallResult {
        val uri = base(settings) ?: return failure()
        if (!resolves(uri.host)) return failure()
        val classifier = F4Planner.classifier(question)
        if (question.length > MAX_QUESTION || classifier.toByteArray(Charsets.UTF_8).size > MAX_CLASSIFIER_BYTES) {
            return chat(settings, body)
        }
        val planBody = ChatProtocol.chatBody("local-chat", "Private classification", listOf(ChatTurn(true, classifier)))
        val classification = chat(settings, planBody) as? CallResult.Ok ?: return failure()
        val plan = (ChatProtocol.reply(classification.body) as? ChatReply.Text)?.text ?: return failure()
        // An invalid classification is not a tool permission; ordinary chat remains local.
        val tool = F4Planner.tool(plan, question) ?: return chat(settings, body)
        // No model-directed URLs, arbitrary arguments, loops or external provider fallback.
        return try {
            val initialized = exchange(uri, settings.apiKey, "initialize", 1, mapOf("protocolVersion" to VERSION, "capabilities" to emptyMap<String, Any>(), "clientInfo" to mapOf("name" to "Cosgrove", "version" to "F4"))) ?: return failure()
            if (initialized["protocolVersion"] != VERSION) return failure()
            exchange(uri, settings.apiKey, "notifications/initialized", null, emptyMap()) ?: return failure()
            val result = exchange(uri, settings.apiKey, "tools/call", 2, mapOf("name" to tool.name, "arguments" to tool.arguments)) ?: return failure()
            val structured = result["structuredContent"] as? Map<*, *> ?: return failure()
            if (result["isError"] != false) return failure()
            val answer = render(tool.name, structured) ?: return failure()
            CallResult.Ok(Json.write(mapOf("choices" to listOf(mapOf("message" to mapOf("content" to answer))))))
        } catch (_: IOException) {
            failure()
        } catch (_: IllegalArgumentException) {
            failure()
        }
    }

    internal fun render(name: String, result: Map<*, *>): String? {
        // Use returned evidence directly, never invent citations or ask the model to rewrite it.
        val output = when (name) {
            "calculate", "convert_units" -> (result["value"] as? Number)?.takeIf { it.toDouble().isFinite() }?.toString()
            "date_difference" -> (result["days"] as? Number)?.toDouble()?.takeIf {
                it.isFinite() && it % 1.0 == 0.0 && it in -MAX_CALENDAR_DAYS..MAX_CALENDAR_DAYS
            }?.toLong()?.toString()?.plus(" days")
            "read_document", "semantic_search" -> {
                val hits = result["hits"] as? List<*> ?: return null
                if (hits.size !in 1..3) return null
                hits.map {
                    val hit = it as? Map<*, *> ?: return null
                    val id = hit["source_id"] as? String ?: return null
                    if (id !in setOf("battery", "dictionary", "solar", "water")) return null
                    val text = hit["text"] as? String ?: return null
                    "$text\nSource: $id"
                }.joinToString("\n\n")
            }
            "offline_article" -> {
                val article = result["article"] as? Map<*, *> ?: return null
                val title = article["title"] as? String ?: return null
                if (title !in setOf("Photosynthesis", "Solar energy", "Water cycle") || article["content_scope"] != "MINI_INTRO_ONLY") return null
                val text = article["text"] as? String ?: return null
                val attribution = article["attribution"] as? Map<*, *> ?: return null
                "$title — offline introduction\n$text\nAttribution: ${Json.write(attribution)}"
            }
            else -> null
        }
        return output?.takeIf { it.isNotBlank() && it.toByteArray(Charsets.UTF_8).size <= MAX_RESULT }
    }

    private fun rpc(uri: URI, token: String, method: String, id: Int?, params: Map<String, Any>): Map<*, *>? {
        if (!tailnet(uri.host)) return null
        val envelope = mutableMapOf<String, Any>("jsonrpc" to "2.0", "method" to method, "params" to params)
        if (id != null) envelope["id"] = id
        val bytes = Json.write(envelope).toByteArray(Charsets.UTF_8)
        if (bytes.size > ChatProtocol.MAX_REQUEST_BYTES) return null
        val target = URI("https://${uri.host}:8443/mcp")
        val connection = target.toURL().openConnection(Proxy.NO_PROXY) as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = CONNECT_MS
            connection.readTimeout = READ_MS
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Accept", "application/json, text/event-stream")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("MCP-Protocol-Version", VERSION)
            connection.setRequestProperty("Accept-Encoding", "identity")
            connection.setRequestProperty("Connection", "close")
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            if (id == null) return if (code == HTTP_ACCEPTED) emptyMap<String, Any>() else null
            if (code != HTTP_OK || connection.contentLengthLong > MAX_RESULT) return null
            val raw = connection.inputStream.use { BoundedResponse.read(it, connection.contentLengthLong) } as? CallResult.Ok ?: return null
            if (raw.body.toByteArray(Charsets.UTF_8).size > MAX_RESULT) return null
            val json = Json.parse(raw.body) as? Map<*, *> ?: return null
            if (json["jsonrpc"] != "2.0" || json["error"] != null || (json["id"] as? Number)?.toDouble() != id.toDouble()) return null
            return json["result"] as? Map<*, *>
        } finally {
            connection.disconnect()
        }
    }
}
