package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.ChatProtocol
import io.github.aimindseye.tenseven.cosgrove.core.ChatReply
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.URI

/** What a request ended in, before the screen words it. */
sealed interface CallResult {
    data class Ok(
        val body: String,
    ) : CallResult

    data class HttpError(
        val message: String,
    ) : CallResult

    data object Unreachable : CallResult

    data object Timeout : CallResult
}

/** OpenAI-style POST /chat/completions and GET /models. Blocking; call off the main thread. */
object AssistantClient {
    private const val CONNECT_MS = 8_000
    private const val READ_MS = 120_000
    private const val HTTP_ERROR = 400
    private const val HTTP_OK = 200
    private const val MAX_DIAGNOSTIC_BYTES = 131_072

    fun chat(
        base: String,
        apiKey: String,
        body: String,
    ): CallResult = call("$base/chat/completions", apiKey, body)

    fun models(
        base: String,
        apiKey: String,
    ): CallResult = call("$base/models", apiKey, null)

    fun diagnosticChat(
        base: String,
        apiKey: String,
        body: String,
    ): CallResult = call("$base/chat/completions", apiKey, body, diagnostic = true)

    private fun call(
        url: String,
        apiKey: String,
        body: String?,
        diagnostic: Boolean = false,
    ): CallResult {
        val target = URI(url).toURL()
        val connection =
            if (diagnostic) {
                target.openConnection(Proxy.NO_PROXY) as HttpURLConnection
            } else {
                target.openConnection() as HttpURLConnection
            }
        return try {
            configure(connection, apiKey, body, diagnostic)
            if (diagnostic) diagnosticResult(connection) else regularResult(connection)
        } catch (_: SocketTimeoutException) {
            CallResult.Timeout
        } catch (_: IOException) {
            CallResult.Unreachable
        } finally {
            connection.disconnect()
        }
    }

    private fun configure(
        connection: HttpURLConnection,
        apiKey: String,
        body: String?,
        diagnostic: Boolean,
    ) {
        if (diagnostic) connection.instanceFollowRedirects = false
        connection.connectTimeout = CONNECT_MS
        connection.readTimeout = READ_MS
        connection.setRequestProperty("Accept", "application/json")
        if (apiKey.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
        if (body != null) {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
    }

    private fun diagnosticResult(connection: HttpURLConnection): CallResult {
        val code = connection.responseCode
        if (code != HTTP_OK) return CallResult.HttpError("$code")
        val bytes = connection.inputStream.use { it.readNBytes(MAX_DIAGNOSTIC_BYTES + 1) }
        return if (bytes.size > MAX_DIAGNOSTIC_BYTES) {
            CallResult.HttpError("Response too large")
        } else {
            CallResult.Ok(bytes.toString(Charsets.UTF_8))
        }
    }

    private fun regularResult(connection: HttpURLConnection): CallResult {
        val code = connection.responseCode
        val stream = if (code >= HTTP_ERROR) connection.errorStream else connection.inputStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        return if (code >= HTTP_ERROR) {
            val reply = ChatProtocol.reply(text)
            CallResult.HttpError(if (reply is ChatReply.Failed) "$code ${reply.message}" else "$code")
        } else {
            CallResult.Ok(text)
        }
    }
}
