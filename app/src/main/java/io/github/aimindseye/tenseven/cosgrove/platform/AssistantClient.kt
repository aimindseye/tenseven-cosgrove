package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.URI
import javax.net.ssl.SSLException

/** Only the build-bound private gateway is reachable; an unconfigured release denies requests. */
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

internal enum class PrivateRoute(
    val path: String,
) {
    CHAT("chat/completions"),
    MODELS("models"),
}

object AssistantClient {
    private const val BASE = BuildConfig.PRIVATE_GATEWAY_BASE
    private const val CONNECT_MS = 8_000
    private const val READ_MS = 120_000
    private const val MAX_REQUEST = 8192
    private const val HTTP_OK = 200
    private val keyPattern = Regex("p_[A-Za-z0-9_-]{43}")

    fun chat(
        base: String,
        apiKey: String,
        body: String,
    ): CallResult = call(base, apiKey, body, PrivateRoute.CHAT)

    fun models(
        base: String,
        apiKey: String,
    ): CallResult = call(base, apiKey, null, PrivateRoute.MODELS)

    fun diagnosticModels(
        base: String,
        apiKey: String,
    ): CallResult = models(base, apiKey)

    fun diagnosticChat(
        base: String,
        apiKey: String,
        body: String,
    ): CallResult = chat(base, apiKey, body)

    internal fun allowed(
        base: String,
        apiKey: String,
    ): Boolean = base.isNotEmpty() && base == BASE && keyPattern.matches(apiKey)

    private fun call(
        base: String,
        apiKey: String,
        body: String?,
        route: PrivateRoute,
    ): CallResult =
        admitted(base, apiKey, body) { bytes ->
            exchange(apiKey, bytes) { privateConnection(route) }
        }

    // The route is fixed by the public method, never by caller-supplied URL text.
    internal fun privateConnection(route: PrivateRoute): HttpURLConnection =
        URI("$BASE/${route.path}").toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection

    internal fun admitted(
        base: String,
        apiKey: String,
        body: String?,
        send: (ByteArray?) -> CallResult,
    ): CallResult {
        if (!allowed(base, apiKey)) return CallResult.HttpError("Private gateway required")
        val bytes = body?.toByteArray(Charsets.UTF_8)
        return if (bytes != null && bytes.size !in 1..MAX_REQUEST) {
            CallResult.HttpError("Request too large or empty")
        } else {
            send(bytes)
        }
    }

    // Internal transport seam for deterministic loopback tests. The public API never
    // accepts a caller-provided connection factory or alternate destination.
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
