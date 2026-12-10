package io.github.aimindseye.tenseven.cosgrove.platform

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException

/** Bounded HTTP transport with sanitized failures. */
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

internal enum class ApiRoute(
    val path: String,
) {
    CHAT("chat/completions"),
    MODELS("models"),
}

object AssistantClient {
    private const val CONNECT_MS = 8_000
    private const val READ_MS = 120_000
    private const val HTTP_OK = 200

    internal fun exchange(
        apiKey: String,
        bytes: ByteArray?,
        open: () -> HttpURLConnection,
    ): CallResult =
        try {
            val active = open()
            try {
                transact(active, apiKey, bytes)
            } finally {
                active.disconnect()
            }
        } catch (_: SocketTimeoutException) {
            CallResult.Timeout
        } catch (_: SSLException) {
            CallResult.HttpError("TLS verification failed")
        } catch (_: IOException) {
            CallResult.Unreachable
        }

    private fun transact(
        active: HttpURLConnection,
        apiKey: String,
        bytes: ByteArray?,
    ): CallResult {
        active.instanceFollowRedirects = false
        active.connectTimeout = CONNECT_MS
        active.readTimeout = READ_MS
        active.setRequestProperty("Connection", "close")
        active.setRequestProperty("Accept-Encoding", "identity")
        active.setRequestProperty("Accept", "application/json")
        if (apiKey.isNotEmpty()) active.setRequestProperty("Authorization", "Bearer $apiKey")
        if (bytes != null) {
            active.requestMethod = "POST"
            active.doOutput = true
            active.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            active.setFixedLengthStreamingMode(bytes.size)
            active.outputStream.use { it.write(bytes) }
        }
        val code = active.responseCode
        return if (code != HTTP_OK) {
            CallResult.HttpError("$code")
        } else {
            active.inputStream.use { BoundedResponse.read(it, active.contentLengthLong) }
        }
    }
}
