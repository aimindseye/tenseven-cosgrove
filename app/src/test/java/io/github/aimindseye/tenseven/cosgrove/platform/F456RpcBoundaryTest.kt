package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URI
import java.security.cert.Certificate
import javax.net.ssl.HttpsURLConnection

class F456RpcBoundaryTest {
    private class FixtureConnection(
        private val status: Int,
        private val content: String,
        private val length: Long = content.toByteArray().size.toLong(),
    ) : HttpsURLConnection(URI("https://fixture.invalid/mcp").toURL()) {
        val sent = ByteArrayOutputStream()
        var disconnected = false
        var read = false

        override fun connect() = Unit

        override fun disconnect() {
            disconnected = true
        }

        override fun usingProxy() = false

        override fun getCipherSuite() = "fixture"

        override fun getLocalCertificates(): Array<Certificate>? = null

        override fun getServerCertificates(): Array<Certificate>? = null

        override fun getResponseCode() = status

        override fun getContentLengthLong() = length

        override fun getOutputStream() = sent

        override fun getInputStream(): InputStream {
            read = true
            return ByteArrayInputStream(content.toByteArray())
        }
    }

    private val token = "p_" + "a".repeat(43)
    private val request = "fixture".toByteArray()
    private val valid = Json.write(mapOf("jsonrpc" to "2.0", "id" to 2, "result" to mapOf("value" to 5)))

    @Test
    fun successfulExchangeIsBoundedAndClosed() {
        val conn = FixtureConnection(200, valid)
        val result = F4Private.exchangeHttp(conn, token, request, 2)
        assertEquals(5.0, result?.get("value"))
        assertTrue(conn.disconnected)
        assertTrue(conn.read)
        assertEquals("fixture", conn.sent.toString("UTF-8"))
        assertEquals("Bearer $token", conn.getRequestProperty("Authorization"))
        assertFalse(conn.instanceFollowRedirects)
    }

    @Test
    fun statusAndSizeDeniedWithoutReading() {
        val fixtures = listOf(FixtureConnection(302, valid), FixtureConnection(200, valid, 65537))
        for (conn in fixtures) {
            assertNull(F4Private.exchangeHttp(conn, token, request, 2))
            assertFalse(conn.read)
            assertTrue(conn.disconnected)
        }
    }

    @Test
    fun noticesAndMalformedRepliesAreClosed() {
        val accepted = FixtureConnection(202, "")
        assertEquals(emptyMap<String, Any>(), F4Private.exchangeHttp(accepted, token, request, null))
        assertFalse(accepted.read)
        assertTrue(accepted.disconnected)
        val denied = FixtureConnection(200, "")
        assertNull(F4Private.exchangeHttp(denied, token, request, null))
        assertFalse(denied.read)
        assertTrue(denied.disconnected)
        val malformed = FixtureConnection(200, "[]")
        assertNull(F4Private.exchangeHttp(malformed, token, request, 2))
        assertTrue(malformed.disconnected)
    }
}
