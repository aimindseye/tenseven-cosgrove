package io.github.aimindseye.tenseven.cosgrove.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException

class TransportCoverageTest {
    @Test
    fun admissionCoversGetPostAndUtf8ByteLimit() {
        val key = "p_" + "a".repeat(KEY_LENGTH)
        var sends = 0
        val send: (ByteArray?) -> CallResult = { bytes ->
            sends++
            CallResult.Ok(bytes?.toString(Charsets.UTF_8) ?: "GET")
        }
        assertEquals(CallResult.Ok("GET"), AssistantClient.admitted(BASE, key, null, send))
        assertEquals(CallResult.Ok("{}"), AssistantClient.admitted(BASE, key, "{}", send))
        val boundary = "é".repeat(MAX_BYTES / 2)
        assertEquals(CallResult.Ok(boundary), AssistantClient.admitted(BASE, key, boundary, send))
        val invalid = CallResult.HttpError("Request too large or empty")
        assertEquals(invalid, AssistantClient.admitted(BASE, key, boundary + "é", send))
        assertEquals(invalid, AssistantClient.admitted(BASE, key, "", send))
        val denied = CallResult.HttpError("Private gateway required")
        assertEquals(denied, AssistantClient.admitted("https://example.invalid/v1", key, null, send))
        assertEquals(denied, AssistantClient.admitted(BASE, "invalid", null, send))
        assertEquals(EXPECTED_SENDS, sends)
    }

    @Test
    fun fixedRoutesConstructHttpsConnectionsWithoutSendingRequests() {
        val routes = listOf(PrivateRoute.CHAT to "chat/completions", PrivateRoute.MODELS to "models")
        for ((route, path) in routes) {
            val connection = AssistantClient.privateConnection(route)
            try {
                assertTrue(connection is HttpsURLConnection)
                assertEquals("$BASE/$path", connection.url.toExternalForm())
                assertFalse(connection.usingProxy())
            } finally {
                connection.disconnect()
            }
        }
    }

    @Test
    fun getAndPostConfigureBoundedConnectionAndClose() {
        val get = RecordingConnection()
        assertEquals(CallResult.Ok("fixture"), AssistantClient.exchange("fixture", null) { get })
        assertEquals("GET", get.requestMethod)
        assertFalse(get.doOutput)
        assertEquals("Bearer fixture", get.authorization)
        assertFalse(get.instanceFollowRedirects)
        assertEquals("identity", get.encoding)
        assertEquals("close", get.connectionHeader)
        assertEquals("application/json", get.accept)
        assertEquals(CONNECT_MS, get.connectTimeout)
        assertEquals(READ_MS, get.readTimeout)
        assertTrue(get.disconnected)
        val post = RecordingConnection()
        val body = "{}".toByteArray(Charsets.UTF_8)
        assertEquals(CallResult.Ok("fixture"), AssistantClient.exchange("fixture", body) { post })
        assertEquals("POST", post.requestMethod)
        assertTrue(post.doOutput)
        assertEquals(body.size, post.fixedLength)
        assertEquals("{}", post.payload.toString(Charsets.UTF_8.name()))
        assertEquals("application/json; charset=utf-8", post.requestContentType)
        assertTrue(post.disconnected)
    }

    @Test
    fun failureBeforeAndAfterOpenIsSanitizedAndConnectionsClose() {
        val cases =
            listOf(
                SocketTimeoutException("private detail") to CallResult.Timeout,
                SSLException("private detail") to CallResult.HttpError("TLS verification failed"),
                IOException("private detail") to CallResult.Unreachable,
            )
        for ((error, expected) in cases) {
            assertEquals(expected, AssistantClient.exchange("fixture", null) { throw error })
            val connection = RecordingConnection(error)
            assertEquals(expected, AssistantClient.exchange("fixture", null) { connection })
            assertTrue(connection.disconnected)
        }
    }

    private class RecordingConnection(
        private val failure: IOException? = null,
    ) : HttpURLConnection(URI("http://127.0.0.1/fixture").toURL()) {
        var disconnected = false
        val payload = ByteArrayOutputStream()
        val fixedLength: Int get() = fixedContentLength
        val authorization: String? get() = getRequestProperty("Authorization")
        val encoding: String? get() = getRequestProperty("Accept-Encoding")
        val connectionHeader: String? get() = getRequestProperty("Connection")
        val accept: String? get() = getRequestProperty("Accept")
        val requestContentType: String? get() = getRequestProperty("Content-Type")

        override fun connect() = Unit

        override fun disconnect() {
            disconnected = true
        }

        override fun usingProxy() = false

        override fun getResponseCode(): Int {
            failure?.let { throw it }
            return HTTP_OK
        }

        override fun getInputStream() = ByteArrayInputStream("fixture".toByteArray(Charsets.UTF_8))

        override fun getOutputStream() = payload

        override fun getContentLengthLong() = "fixture".length.toLong()
    }

    private companion object {
        const val BASE = "https://private-gateway.invalid:8443/v1"
        const val KEY_LENGTH = 43
        const val MAX_BYTES = 8192
        const val EXPECTED_SENDS = 3
        const val CONNECT_MS = 8_000
        const val READ_MS = 120_000
        const val HTTP_OK = 200
    }
}
