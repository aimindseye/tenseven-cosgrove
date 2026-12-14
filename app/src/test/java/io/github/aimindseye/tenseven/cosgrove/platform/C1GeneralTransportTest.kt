package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.C1Stage
import io.github.aimindseye.tenseven.cosgrove.core.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun savedLocalProfileUsesCatalogAndOnlyExplicitMessageWithoutRedirect() {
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
        val catalog = C1Diagnostics.run(settings)
        assertEquals(C1Stage.CatalogReady, catalog.stage)
        assertFalse(catalog.ready)
        assertEquals(1, requests.get())
        assertTrue(C1Diagnostics.run(settings, MESSAGE).ready)
        assertEquals(3, requests.get())
        val missing = C1Diagnostics.run(settings.copy(model = "missing"), MESSAGE)
        assertEquals(C1Stage.Model, missing.stage)
        assertEquals(4, requests.get())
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
                2 -> "POST /v1/chat/completions HTTP/1.1"
                4 -> "GET /redirect/models HTTP/1.1"
                else -> "GET /v1/models HTTP/1.1"
            }
        assertEquals(expected, reader.readLine())
        val headers = readHeaders(reader)
        assertEquals(null, headers["authorization"])
        if (index == 2) checkBody(reader, headers)
        val status = if (index == 4) "302 Found" else "200 OK"
        val location = if (index == 4) "Location: /v1/models\r\n" else ""
        val body =
            when (index) {
                2 -> """{"choices":[{"message":{"content":"Fixture answer"}}]}"""
                4 -> ""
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
        val messages = Json.at(Json.parse(body), "messages") as List<*>
        assertEquals(listOf("system", "user"), messages.map { Json.at(it, "role") })
        assertEquals(MESSAGE, Json.at(messages, 1, "content"))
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
    fun localOnlyRejectsPublicConfigurationWithoutNetworking() {
        val settings =
            AssistantSettings(
                provider = AssistantProvider.Custom,
                address = "https://public.invalid/v1",
                model = "fixture",
            )
        assertEquals(CallResult.HttpError("Connection policy denied"), C1Transport.models(settings))
        assertTrue(C1Transport.chat(settings, MESSAGE) is CallResult.HttpError)
        assertEquals(C1Stage.Connection, C1Diagnostics.run(settings).stage)
    }

    private companion object {
        const val TIMEOUT_MS = 5_000
        const val EXPECTED_REQUESTS = 5
        const val MESSAGE = "Manually entered fixture message"
        const val MAX_HEADERS = 64
        const val MAX_REQUEST = 8192
    }
}
