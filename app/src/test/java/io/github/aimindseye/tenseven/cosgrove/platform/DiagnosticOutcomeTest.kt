package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.Json
import io.github.aimindseye.tenseven.cosgrove.core.PilotDiagnostic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class DiagnosticOutcomeTest {
    @Test fun responseClassificationDoesNotExposeRawContent() {
        val secret = "private fixture text"

        fun response(text: String) =
            CallResult.Ok(
                Json.write(
                    mapOf(
                        "choices" to
                            listOf(mapOf("message" to mapOf("content" to text))),
                    ),
                ),
            )
        assertEquals(PilotDiagnostic.MARKER, DiagnosticOutcome.message(response(PilotDiagnostic.MARKER)))
        assertTrue(DiagnosticOutcome.message(response("")).contains("empty"))
        assertTrue(DiagnosticOutcome.message(CallResult.Ok("{")).contains("invalid"))
        assertFalse(DiagnosticOutcome.message(response(secret)).contains(secret))
        assertFalse(DiagnosticOutcome.message(CallResult.HttpError(secret)).contains(secret))
        assertTrue(DiagnosticOutcome.message(CallResult.Timeout).contains("timed out"))
        assertTrue(DiagnosticOutcome.message(CallResult.Unreachable).contains("transport failed"))
    }

    @Test fun statusCategories() {
        mapOf(
            "401" to "authentication",
            "403" to "authentication",
            "400" to "rejected",
            "404" to "rejected",
            "422" to "rejected",
            "429" to "limit",
            "302" to "rejected",
            "503" to "rejected",
            "TLS verification failed" to "TLS",
            "Response too large" to "size",
            "Incomplete response" to "declared length",
        ).forEach { (code, expected) ->
            assertTrue(DiagnosticOutcome.message(CallResult.HttpError(code)).contains(expected))
        }
    }

    @Test fun fixedLengthDoesNotReadPastEntity() {
        val bytes = "marker".toByteArray()
        val stream =
            object : InputStream() {
                private var offset = 0

                override fun read(): Int = error("Unexpected single byte read")

                override fun read(
                    b: ByteArray,
                    off: Int,
                    len: Int,
                ): Int {
                    check(offset < bytes.size)
                    val count = minOf(2, len, bytes.size - offset)
                    bytes.copyInto(b, off, offset, offset + count)
                    offset += count
                    return count
                }
            }
        assertEquals(CallResult.Ok("marker"), BoundedResponse.read(stream, bytes.size.toLong()))
    }

    @Test fun boundedAndTruncatedEntities() {
        fun input(size: Int) = ByteArrayInputStream(ByteArray(size) { 'x'.code.toByte() })
        val limit = BoundedResponse.MAX_BYTES
        assertEquals(CallResult.Ok(""), BoundedResponse.read(input(0), 0))
        assertEquals(CallResult.Ok("xxx"), BoundedResponse.read(input(3), -1))
        assertEquals(CallResult.HttpError("Incomplete response"), BoundedResponse.read(input(3), 4))
        assertEquals(CallResult.HttpError("Response too large"), BoundedResponse.read(input(0), limit.toLong() + 1))
        assertEquals(CallResult.HttpError("Response too large"), BoundedResponse.read(input(limit + 1), -1))
        assertEquals(CallResult.Ok("x".repeat(limit)), BoundedResponse.read(input(limit), -1))
    }
}
