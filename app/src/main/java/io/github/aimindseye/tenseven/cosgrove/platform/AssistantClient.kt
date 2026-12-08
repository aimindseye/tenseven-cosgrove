package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.ChatProtocol
import io.github.aimindseye.tenseven.cosgrove.core.ChatReply
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.URI
import javax.net.ssl.SSLException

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

    fun chat(
        base: String,
        apiKey: String,
        body: String,
    ): CallResult = call("$base/chat/completions", apiKey, body)

    fun models(
        base: String,
        apiKey: String,
    ): CallResult = call("$base/models", apiKey, null)

    fun diagnosticModels(
        base: String,
        apiKey: String,
    ): CallResult = call("$base/models", apiKey, null, diagnostic = true)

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
        } catch (_: SSLException) {
            if (diagnostic) CallResult.HttpError("TLS verification failed") else CallResult.Unreachable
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
        if (diagnostic) {
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Connection", "close")
            connection.setRequestProperty("Accept-Encoding", "identity")
        }
        connection.connectTimeout = CONNECT_MS
        connection.readTimeout = READ_MS
        connection.setRequestProperty("Accept", "application/json")
        if (apiKey.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
        if (body != null) {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val bytes = body.toByteArray(Charsets.UTF_8)
            if (diagnostic) connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
        }
    }

    private fun diagnosticResult(connection: HttpURLConnection): CallResult {
        val code = connection.responseCode
        if (code != HTTP_OK) return CallResult.HttpError("$code")
        return connection.inputStream.use { BoundedResponse.read(it, connection.contentLengthLong) }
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
