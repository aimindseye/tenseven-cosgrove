package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.C1Catalog
import io.github.aimindseye.tenseven.cosgrove.core.C1Reply
import io.github.aimindseye.tenseven.cosgrove.core.C1Stage
import io.github.aimindseye.tenseven.cosgrove.core.PilotDiagnostic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class C1DiagnosticsTest {
    @Test
    fun catalogAndResponseClassification() {
        assertEquals(
            C1Catalog.Available(listOf("local-chat")),
            C1Diagnostics.catalog(CallResult.Ok("""{"data":[{"id":"local-chat"}]}""")),
        )
        assertTrue((C1Diagnostics.catalog(CallResult.HttpError("401")) as C1Catalog.Rejected).authentication)
        assertFalse((C1Diagnostics.catalog(CallResult.Timeout) as C1Catalog.Rejected).authentication)

        fun body(text: String) = CallResult.Ok("""{"choices":[{"message":{"content":"$text"}}]}""")
        assertEquals(C1Reply.Text, C1Diagnostics.reply(body("Fixture response")))
        assertEquals(C1Reply.TransportOnly, C1Diagnostics.reply(body(PilotDiagnostic.MARKER)))
        assertTrue(C1Diagnostics.reply(body("")) is C1Reply.Rejected)
        assertTrue(C1Diagnostics.reply(CallResult.Ok("{}")) is C1Reply.Rejected)
        assertTrue(C1Diagnostics.reply(CallResult.Unreachable) is C1Reply.Rejected)
        assertEquals(C1Stage.Setup, C1Diagnostics.setupFailure().stage)
    }

    @Test
    fun rejectedResponseAuthenticationAndSetupStatuses() {
        val denied = C1Diagnostics.reply(CallResult.HttpError("403")) as C1Reply.Rejected
        assertTrue(denied.authentication)
        assertTrue(denied.detail.contains("Authentication failed"))
        val setup = C1Diagnostics.setupFailure()
        assertEquals(C1Stage.Setup, setup.stage)
        assertFalse(setup.ready)
        listOf(C1Stage.Connection, C1Stage.Authentication, C1Stage.Model, C1Stage.Response).forEach {
            assertEquals(io.github.aimindseye.tenseven.cosgrove.core.C1Status.NotTested, setup.status(it))
        }
    }

    @Test
    fun errorStringsNeverExposeUntrustedContent() {
        val codes =
            listOf(
                "401",
                "403",
                "429",
                "TLS verification failed",
                "Private gateway required",
                "Invalid configuration",
                "404",
                "Response too large",
                "Incomplete response",
                "untrusted-content",
                "Provider or credential not permitted by this build",
            )
        codes.forEach { code ->
            val message = C1Diagnostics.message(CallResult.HttpError(code))
            assertTrue(message.isNotBlank())
            assertFalse(message.contains("untrusted-content"))
        }
        assertTrue(C1Diagnostics.message(CallResult.Unreachable).contains("unavailable"))
        assertTrue(C1Diagnostics.message(CallResult.Timeout).contains("timed out"))
        assertTrue(C1Diagnostics.message(CallResult.Ok("untrusted-content")).contains("No valid"))
    }
}
