package io.github.aimindseye.tenseven.cosgrove.platform

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URI
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

/** Real one-request loopback HTTP fixture, using only standard Android-visible Java APIs. */
class DiagnosticTransportTest {
    @Test
    fun successAndSizeLimit() {
        assertEquals(
            CallResult.Ok("x".repeat(MAX_BYTES)),
            exchange("200 OK", "x".repeat(MAX_BYTES)),
        )
        assertEquals(
            CallResult.HttpError("Response too large"),
            exchange("200 OK", "x".repeat(MAX_BYTES + 1)),
        )
    }

    @Test
    fun redirectAndErrorAreNotFollowedOrEchoed() {
        // The fixture closes the listener after one request. A followed redirect cannot return 307.
        assertEquals(CallResult.HttpError("307"), exchange("307 Temporary Redirect", "", redirect = true))
        assertEquals(CallResult.HttpError("401"), exchange("401 Unauthorized", "sensitive server error"))
    }

    private fun exchange(
        status: String,
        body: String,
        redirect: Boolean = false,
    ): CallResult =
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = TIMEOUT_MS
            val base = "http://127.0.0.1:${server.localPort}/v1"
            val location = if (redirect) "Location: $base/redirected\r\n" else ""
            val task =
                FutureTask {
                    server.accept().use { socket ->
                        server.close()
                        serve(socket, status, body, location)
                    }
                }
            val worker = Thread(task, "diagnostic-test-loopback").apply { isDaemon = true }
            worker.start()
            try {
                val result =
                    AssistantClient.exchange("fixture", REQUEST.toByteArray(Charsets.UTF_8)) {
                        URI("$base/chat/completions").toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection
                    }
                task.get(TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                result
            } finally {
                server.close()
                worker.join(TIMEOUT_MS.toLong())
            }
        }

    private fun serve(
        socket: Socket,
        status: String,
        body: String,
        location: String,
    ) {
        socket.soTimeout = TIMEOUT_MS
        val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
        assertEquals("POST /v1/chat/completions HTTP/1.1", reader.readLine())
        val headers = readHeaders(reader)
        assertEquals("Bearer fixture", headers["authorization"])
        assertEquals(REQUEST.length.toString(), headers["content-length"])
        val request = CharArray(REQUEST.length)
        for (index in request.indices) request[index] = reader.read().toChar()
        assertEquals(REQUEST, String(request))
        val bytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status\r\n${location}Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        try {
            socket.getOutputStream().apply {
                write(header.toByteArray(Charsets.US_ASCII))
                write(bytes)
                flush()
            }
        } catch (closed: SocketException) {
            // The bounded client may close immediately on an oversized declared entity.
            if (bytes.size <= MAX_BYTES) throw closed
        }
    }

    private fun readHeaders(reader: java.io.BufferedReader): Map<String, String> {
        val headers = mutableMapOf<String, String>()
        repeat(MAX_HEADERS) {
            val line = checkNotNull(reader.readLine())
            if (line.isEmpty()) return headers
            val separator = line.indexOf(':')
            check(separator > 0)
            headers[line.substring(0, separator).lowercase()] = line.substring(separator + 1).trim()
        }
        error("Too many fixture request headers")
    }

    private companion object {
        const val MAX_BYTES = 131_072
        const val TIMEOUT_MS = 5_000
        const val MAX_HEADERS = 64
        const val REQUEST = "synthetic fixture request"
    }
}
