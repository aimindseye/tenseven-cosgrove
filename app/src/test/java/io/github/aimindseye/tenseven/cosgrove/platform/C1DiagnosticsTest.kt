package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.C1Catalog
import io.github.aimindseye.tenseven.cosgrove.core.C1Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class C1DiagnosticsTest {
    @Test
    fun catalogClassification() {
        assertEquals(
            C1Catalog.Available(listOf("local-chat")),
            C1Diagnostics.catalog(CallResult.Ok("""{"data":[{"id":"local-chat"}]}""")),
        )
        assertTrue((C1Diagnostics.catalog(CallResult.HttpError("401")) as C1Catalog.Rejected).authentication)
        assertFalse((C1Diagnostics.catalog(CallResult.Timeout) as C1Catalog.Rejected).authentication)

        assertEquals(C1Stage.Setup, C1Diagnostics.setupFailure().stage)
    }

    @Test
    fun rejectedCatalogAuthenticationAndSetupStatuses() {
        val denied = C1Diagnostics.catalog(CallResult.HttpError("403")) as C1Catalog.Rejected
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
    fun localOnlyRejectsExternalSettingsBeforeAnyNetworkRequest() {
        val settings =
            AssistantSettings(provider = AssistantProvider.Custom, address = "https://outside.invalid/v1", model = "m")
        val result = C1Diagnostics.run(settings)
        assertEquals(C1Stage.Setup, result.stage)
        assertFalse(result.ready)
        assertTrue(result.detail.contains("Local only"))
    }

    @Test
    fun errorStringsNeverExposeUntrustedContent() {
        val codes =
            listOf(
                "401",
                "403",
                "429",
                "TLS verification failed",
                "Connection configuration not permitted",
                "Invalid configuration",
                "404",
                "Response too large",
                "Incomplete response",
                "untrusted-content",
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
