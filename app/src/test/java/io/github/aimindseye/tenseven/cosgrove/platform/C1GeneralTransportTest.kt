package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.BuildConfig
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.C1Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.BufferedReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Real loopback HTTP, using only Android-visible standard Java networking APIs. */
class C1GeneralTransportTest {
    @Test
    fun explicitGeneralBuildUsesCatalogAndOneSyntheticRequestWithoutAuthOrRedirect() {
        assumeTrue(BuildConfig.GENERAL_PROVIDERS)
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = TIMEOUT_MS
            val requests = AtomicInteger()
            val task =
                FutureTask {
                    repeat(EXPECTED_REQUESTS) { index ->
                        server.accept().use { socket ->
                            requests.incrementAndGet()
                            serve(socket, index)
                        }
                    }
                    server.close()
                }
            val worker = Thread(task, "c1-test-loopback").apply { isDaemon = true }
            worker.start()
            try {
                exercise(server.localPort, requests)
                task.get(TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            } finally {
                server.close()
                worker.join(TIMEOUT_MS.toLong())
            }
        }
    }

    private fun exercise(
        port: Int,
        requests: AtomicInteger,
    ) {
        val base = "http://127.0.0.1:$port"
        val settings =
            AssistantSettings(
                provider = AssistantProvider.Ollama,
                address = base,
                model = "fixture",
                name = "Private name",
            )
        assertTrue(C1Diagnostics.run(settings).ready)
        assertEquals(2, requests.get())
        val missing = C1Diagnostics.run(settings.copy(model = "missing"))
        assertEquals(C1Stage.Model, missing.stage)
        assertEquals(3, requests.get())
        val redirect = settings.copy(provider = AssistantProvider.Custom, address = "$base/redirect")
        assertEquals(CallResult.HttpError("302"), C1Transport.models(redirect))
        assertEquals(EXPECTED_REQUESTS, requests.get())
        assertTrue(C1Transport.chat(settings, "x".repeat(8193)) is CallResult.HttpError)
        assertEquals(EXPECTED_REQUESTS, requests.get())
    }

    private fun serve(
        socket: Socket,
        index: Int,
    ) {
        socket.soTimeout = TIMEOUT_MS
        val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
        val expected =
            when (index) {
                1 -> "POST /v1/chat/completions HTTP/1.1"
                3 -> "GET /redirect/models HTTP/1.1"
                else -> "GET /v1/models HTTP/1.1"
            }
        assertEquals(expected, reader.readLine())
        val headers = readHeaders(reader)
        assertEquals(null, headers["authorization"])
        if (index == 1) checkBody(reader, headers)
        val status = if (index == 3) "302 Found" else "200 OK"
        val location = if (index == 3) "Location: /v1/models\r\n" else ""
        val body =
            when (index) {
                1 -> """{"choices":[{"message":{"content":"Fixture answer"}}]}"""
                3 -> ""
                else -> """{"data":[{"id":"fixture"}]}"""
            }
        val bytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status\r\n${location}Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        socket.getOutputStream().apply {
            write(header.toByteArray(Charsets.US_ASCII))
            write(bytes)
            flush()
        }
    }

    private fun checkBody(
        reader: BufferedReader,
        headers: Map<String, String>,
    ) {
        val length = checkNotNull(headers["content-length"]?.toIntOrNull())
        check(length in 1..MAX_REQUEST)
        val chars = CharArray(length)
        for (index in chars.indices) {
            val value = reader.read()
            check(value >= 0)
            chars[index] = value.toChar()
        }
        val body = String(chars)
        assertFalse(body.contains("Private name"))
        assertTrue(body.contains("square and a rectangle"))
    }

    private fun readHeaders(reader: BufferedReader): Map<String, String> {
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

    @Test
    fun unapprovedBuildRouteDoesNotReachLoopback() {
        assumeTrue(!BuildConfig.GENERAL_PROVIDERS)
        val settings =
            AssistantSettings(
                provider = AssistantProvider.Ollama,
                address = "http://127.0.0.1:1",
                model = "fixture",
            )
        assertEquals(CallResult.HttpError("Private gateway required"), C1Transport.models(settings))
        assertTrue(C1Transport.chat(settings, "fixture") is CallResult.HttpError)
        assertEquals(C1Stage.Connection, C1Diagnostics.run(settings).stage)
    }

    private companion object {
        const val TIMEOUT_MS = 5_000
        const val EXPECTED_REQUESTS = 4
        const val MAX_HEADERS = 64
        const val MAX_REQUEST = 8192
    }
}
