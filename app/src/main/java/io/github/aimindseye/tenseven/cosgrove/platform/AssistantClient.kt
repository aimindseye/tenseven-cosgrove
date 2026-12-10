package io.github.aimindseye.tenseven.cosgrove.platform

import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.URI
import javax.net.ssl.SSLException

/** Bounded HTTP outcomes; never echo credentials or error bodies. */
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
    private const val MAX_REQUEST = 8192
    private const val HTTP_OK = 200

    internal fun request(
        base: String,
        apiKey: String,
        body: String?,
        route: ApiRoute,
    ): CallResult =
        admitted(body) { bytes ->
            exchange(apiKey, bytes) { connection(base, route) }
        }

    internal fun connection(
        base: String,
        route: ApiRoute,
    ): HttpURLConnection = URI("$base/${route.path}").toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection

    internal fun admitted(
        body: String?,
        send: (ByteArray?) -> CallResult,
    ): CallResult {
        val bytes = body?.toByteArray(Charsets.UTF_8)
        return if (bytes != null && bytes.size !in 1..MAX_REQUEST) {
            CallResult.HttpError("Request too large or empty")
        } else {
            send(bytes)
        }
    }

    // The connection is always closed, including on transport failures.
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
