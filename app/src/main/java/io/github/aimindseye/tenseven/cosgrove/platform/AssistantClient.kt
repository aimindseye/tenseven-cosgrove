package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.ChatProtocol
import io.github.aimindseye.tenseven.cosgrove.core.ChatReply
import java.io.IOException
import java.net.HttpURLConnection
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

/**
 * Plain HTTP to an OpenAI-style server: POST /chat/completions and GET /models. Blocking; call it
 * off the main thread. Only the owner's question, the recent turns and the system prompt are sent.
 */
object AssistantClient {
    private const val CONNECT_MS = 8_000
    private const val READ_MS = 120_000
    private const val HTTP_ERROR = 400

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
        val connection =
            if (diagnostic) {
                URI(url).toURL().openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection
            } else {
                URI(url).toURL().openConnection() as HttpURLConnection
            }
        return try {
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
            val code = connection.responseCode
            if (diagnostic && code != 200) return CallResult.HttpError("$code")
            val stream = if (code >= HTTP_ERROR) connection.errorStream else connection.inputStream
            val text =
                if (diagnostic) {
                    val bytes = stream?.use { it.readNBytes(131_073) } ?: ByteArray(0)
                    if (bytes.size > 131_072) return CallResult.HttpError("Response too large")
                    bytes.toString(Charsets.UTF_8)
                } else {
                    stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                }
            if (code >= HTTP_ERROR) {
                val reply = ChatProtocol.reply(text)
                CallResult.HttpError(if (reply is ChatReply.Failed) "$code ${reply.message}" else "$code")
            } else {
                CallResult.Ok(text)
            }
        } catch (_: SocketTimeoutException) {
            CallResult.Timeout
        } catch (_: IOException) {
            CallResult.Unreachable
        } finally {
            connection.disconnect()
        }
    }
}
