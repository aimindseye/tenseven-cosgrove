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
    private const val PORT = 8443
    private const val IPV4_BYTES = 4
    private const val CGN_FIRST = 100
    private const val BYTE_MASK = 255
    private const val CGN_MIN = 64
    private const val CGN_MAX = 127
    private const val MAX_HITS = 3
    private val hostPattern = Regex("[a-z0-9][a-z0-9-]{0,62}\\.[a-z0-9][a-z0-9-]{0,62}\\.ts\\.net")
    private val tokenPattern = Regex("p_[A-Za-z0-9_-]{43}")
    private val documents = setOf("battery", "dictionary", "solar", "water")
    private val articles = setOf("Photosynthesis", "Solar energy", "Water cycle")

    internal class Transport(
        val resolves: (String) -> Boolean,
        val chat: (AssistantSettings, String) -> CallResult,
        val exchange: (URI, String, String, Int?, Map<String, Any>) -> Map<*, *>?,
    )

    private fun privateProfile(settings: AssistantSettings): Boolean =
        settings.provider == AssistantProvider.Custom && settings.localOnly &&
            settings.model == "local-chat" && tokenPattern.matches(settings.apiKey)

    private fun privateUri(uri: URI): Boolean =
        uri.scheme == "https" && uri.port == PORT && uri.rawPath == "/v1" &&
            hostPattern.matches(uri.host.orEmpty()) && uri.rawUserInfo == null &&
            uri.rawQuery == null && uri.rawFragment == null

    internal fun base(settings: AssistantSettings): URI? {
        val raw = (settings.base() as? ApiBase.Ready)?.url ?: return null
        return runCatching { URI(raw) }.getOrNull()?.takeIf { privateProfile(settings) && privateUri(it) }
    }

    internal fun tailnetAddress(bytes: ByteArray): Boolean =
        bytes.size == IPV4_BYTES && bytes[0].toInt() == CGN_FIRST &&
            (bytes[1].toInt() and BYTE_MASK) in CGN_MIN..CGN_MAX

    private fun tailnet(host: String): Boolean =
        runCatching {
            val addresses = InetAddress.getAllByName(host)
            addresses.isNotEmpty() && addresses.all { tailnetAddress(it.address) }
        }.getOrDefault(false)

    private fun failure() = CallResult.HttpError("Private Gateway or tool unavailable")

    fun answer(
        settings: AssistantSettings,
        body: String,
        question: String,
    ): CallResult = answer(settings, body, question, Transport(::tailnet, C1Transport::chat, ::rpc))

    internal fun answer(
        settings: AssistantSettings,
        body: String,
        question: String,
        transport: Transport,
    ): CallResult {
        val uri = base(settings) ?: return failure()
        return if (transport.resolves(uri.host)) {
            classify(settings, body, question, uri, transport)
        } else {
            failure()
        }
    }

    private fun classify(
        settings: AssistantSettings,
        body: String,
        question: String,
        uri: URI,
        transport: Transport,
    ): CallResult {
        val classifier = F4Planner.classifier(question)
        val tooLong =
            question.length > MAX_QUESTION ||
                classifier.toByteArray(Charsets.UTF_8).size > MAX_CLASSIFIER_BYTES
        return if (tooLong) {
            transport.chat(settings, body)
        } else {
            classifyTool(settings, body, question, uri, transport)
        }
    }

    private fun classifyTool(
        settings: AssistantSettings,
        body: String,
        question: String,
        uri: URI,
        transport: Transport,
    ): CallResult {
        val classifier = F4Planner.classifier(question)
        val planBody = ChatProtocol.chatBody("local-chat", "Private classification", listOf(ChatTurn(true, classifier)))
        val classification = transport.chat(settings, planBody) as? CallResult.Ok
        val plan = classification?.let { (ChatProtocol.reply(it.body) as? ChatReply.Text)?.text } ?: return failure()
        val tool = F4Planner.tool(plan, question)
        return if (tool == null) transport.chat(settings, body) else executeTool(uri, settings.apiKey, tool, transport)
    }

    private fun initialize(
        uri: URI,
        token: String,
        transport: Transport,
    ): Boolean {
        val params =
            mapOf(
                "protocolVersion" to VERSION,
                "capabilities" to emptyMap<String, Any>(),
                "clientInfo" to mapOf("name" to "Cosgrove", "version" to "F4"),
            )
        val initialized = transport.exchange(uri, token, "initialize", 1, params)
        return initialized?.get("protocolVersion") == VERSION &&
            transport.exchange(uri, token, "notifications/initialized", null, emptyMap()) != null
    }

    private fun executeTool(
        uri: URI,
        token: String,
        tool: F4Planner.Tool,
        transport: Transport,
    ): CallResult =
        try {
            if (initialize(uri, token, transport)) {
                val result =
                    transport.exchange(
                        uri,
                        token,
                        "tools/call",
                        2,
                        mapOf("name" to tool.name, "arguments" to tool.arguments),
                    )
                toolReply(tool.name, result)
            } else {
                failure()
            }
        } catch (_: IOException) {
            failure()
        } catch (_: IllegalArgumentException) {
            failure()
        }

    private fun toolReply(
        name: String,
        result: Map<*, *>?,
    ): CallResult {
        val structured = result?.get("structuredContent") as? Map<*, *>
        val text = if (result?.get("isError") == false && structured != null) render(name, structured) else null
        return text?.let {
            CallResult.Ok(Json.write(mapOf("choices" to listOf(mapOf("message" to mapOf("content" to it))))))
        } ?: failure()
    }

    private fun days(result: Map<*, *>): String? =
        (result["days"] as? Number)
            ?.toDouble()
            ?.takeIf {
                it.isFinite() && it % 1.0 == 0.0 && it in -MAX_CALENDAR_DAYS..MAX_CALENDAR_DAYS
            }?.toLong()
            ?.toString()
            ?.plus(" days")

    private fun hitText(raw: Any?): String? {
        val hit = raw as? Map<*, *> ?: return null
        val id = hit["source_id"] as? String
        val text = hit["text"] as? String
        return if (id in documents && text != null) "$text\nSource: $id" else null
    }

    private fun hits(result: Map<*, *>): String? {
        val rows = (result["hits"] as? List<*>)?.takeIf { it.size in 1..MAX_HITS } ?: return null
        val texts = rows.mapNotNull(::hitText)
        return texts.takeIf { it.size == rows.size }?.joinToString("\n\n")
    }

    private fun article(result: Map<*, *>): String? {
        val article = result["article"] as? Map<*, *> ?: return null
        val title = article["title"] as? String
        val text = article["text"] as? String
        val attribution = article["attribution"] as? Map<*, *>
        val admitted = title in articles && article["content_scope"] == "MINI_INTRO_ONLY"
        return if (admitted && text != null && attribution != null) {
            "$title — offline introduction\n$text\nAttribution: ${Json.write(attribution)}"
        } else {
            null
        }
    }

    internal fun render(
        name: String,
        result: Map<*, *>,
    ): String? {
        val output =
            when (name) {
                "calculate", "convert_units" -> {
                    (result["value"] as? Number)?.takeIf { it.toDouble().isFinite() }?.toString()
                }

                "date_difference" -> {
                    days(result)
                }

                "read_document", "semantic_search" -> {
                    hits(result)
                }

                "offline_article" -> {
                    article(result)
                }

                else -> {
                    null
                }
            }
        return output?.takeIf { it.isNotBlank() && it.toByteArray(Charsets.UTF_8).size <= MAX_RESULT }
    }

    private fun rpc(
        uri: URI,
        token: String,
        method: String,
        id: Int?,
        params: Map<String, Any>,
    ): Map<*, *>? {
        if (!tailnet(uri.host)) return null
        val envelope = mutableMapOf<String, Any>("jsonrpc" to "2.0", "method" to method, "params" to params)
        if (id != null) envelope["id"] = id
        val bytes = Json.write(envelope).toByteArray(Charsets.UTF_8)
        return if (bytes.size <= ChatProtocol.MAX_REQUEST_BYTES) {
            val target = URI("https://${uri.host}:$PORT/mcp")
            exchangeHttp(target.toURL().openConnection(Proxy.NO_PROXY) as HttpsURLConnection, token, bytes, id)
        } else {
            null
        }
    }

    internal fun exchangeHttp(
        connection: HttpsURLConnection,
        token: String,
        bytes: ByteArray,
        id: Int?,
    ): Map<*, *>? =
        try {
            configure(connection, token, bytes.size)
            connection.outputStream.use { it.write(bytes) }
            readRpc(connection, id)
        } finally {
            connection.disconnect()
        }

    private fun configure(
        connection: HttpsURLConnection,
        token: String,
        length: Int,
    ) {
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
        connection.setFixedLengthStreamingMode(length)
    }

    private fun readRpc(
        connection: HttpsURLConnection,
        id: Int?,
    ): Map<*, *>? {
        val code = connection.responseCode
        return when {
            id == null -> {
                if (code == HTTP_ACCEPTED) emptyMap<String, Any>() else null
            }

            code != HTTP_OK || connection.contentLengthLong > MAX_RESULT -> {
                null
            }

            else -> {
                val raw = connection.inputStream.use { BoundedResponse.read(it, connection.contentLengthLong) }
                parseRpc((raw as? CallResult.Ok)?.body, id)
            }
        }
    }

    internal fun parseRpc(
        body: String?,
        id: Int,
    ): Map<*, *>? {
        val json =
            body
                ?.takeIf { it.toByteArray(Charsets.UTF_8).size <= MAX_RESULT }
                ?.let { Json.parse(it) as? Map<*, *> }
        return json?.let { envelope ->
            val matchingId = (envelope["id"] as? Number)?.toDouble() == id.toDouble()
            if (envelope["jsonrpc"] == "2.0" && envelope["error"] == null && matchingId) {
                envelope["result"] as? Map<*, *>
            } else {
                null
            }
        }
    }
}
