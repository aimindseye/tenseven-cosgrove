package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class C1ConnectionTest {
    @Test
    fun readyChecksCatalogAndResponseOnce() {
        var catalogCalls = 0
        var responseCalls = 0
        val result =
            C1Connection.check("local-chat", true, {
                catalogCalls++
                C1Catalog.Available(listOf("local-chat", "local-chat", ""))
            }, {
                responseCalls++
                C1Reply.Text
            })
        assertTrue(result.ready)
        assertEquals(1, catalogCalls)
        assertEquals(1, responseCalls)
        assertEquals(listOf("local-chat"), result.models)
        listOf(C1Stage.Connection, C1Stage.Authentication, C1Stage.Model, C1Stage.Response).forEach {
            assertEquals(C1Status.Passed, result.status(it))
        }
        assertEquals(C1Status.NotTested, result.status(C1Stage.Setup))
    }

    @Test
    fun absentOrWrongModelDoesNotInfer() {
        listOf("", "missing").forEach { model ->
            val result =
                C1Connection.check(
                    model,
                    false,
                    { C1Catalog.Available(listOf("local-chat")) },
                    { error("No inference") },
                )
            assertEquals(C1Stage.Model, result.stage)
            assertEquals(C1Status.NeedsSelection, result.status(C1Stage.Model))
            assertEquals(C1Status.NotRequired, result.status(C1Stage.Authentication))
            assertEquals(C1Status.Passed, result.status(C1Stage.Connection))
            assertEquals(C1Status.NotTested, result.status(C1Stage.Response))
        }
        val empty =
            C1Connection.check(
                "local-chat",
                true,
                { C1Catalog.Available(emptyList()) },
                { error("No inference") },
            )
        assertEquals(C1Status.Failed, empty.status(C1Stage.Model))
    }

    @Test
    fun catalogErrorsStopAndDistinguishAuthentication() {
        val auth = C1Connection.check("m", true, { C1Catalog.Rejected("Auth", true) }, { error("No inference") })
        assertEquals(C1Status.Passed, auth.status(C1Stage.Connection))
        assertEquals(C1Status.Failed, auth.status(C1Stage.Authentication))
        assertEquals(C1Status.NotTested, auth.status(C1Stage.Model))
        val offline = C1Connection.check("m", true, { C1Catalog.Rejected("Offline") }, { error("No inference") })
        assertEquals(C1Status.Failed, offline.status(C1Stage.Connection))
        assertEquals(C1Status.NotTested, offline.status(C1Stage.Authentication))
        assertFalse(offline.ready)
    }

    @Test
    fun failedResponsesNeverPass() {
        listOf(C1Reply.Rejected("Unavailable")).forEach { reply ->
            val result = C1Connection.check("m", true, { C1Catalog.Available(listOf("m")) }, { reply })
            assertEquals(C1Stage.Response, result.stage)
            assertEquals(C1Status.Passed, result.status(C1Stage.Model))
            assertEquals(C1Status.Failed, result.status(C1Stage.Response))
            assertFalse(result.ready)
        }
    }

    @Test
    fun catalogOnlyNeverClaimsResponseOrAuthenticationPassed() {
        val result = C1Connection.check("m", true, { C1Catalog.Available(listOf("m")) })
        assertEquals(C1Stage.CatalogReady, result.stage)
        assertEquals(C1Status.Passed, result.status(C1Stage.Connection))
        assertEquals(C1Status.Passed, result.status(C1Stage.Model))
        assertEquals(C1Status.NotTested, result.status(C1Stage.Authentication))
        assertEquals(C1Status.NotTested, result.status(C1Stage.Response))
        assertFalse(result.ready)
    }

    @Test
    fun responseAuthenticationFailureDoesNotBecomeReady() {
        var calls = 0
        val result =
            C1Connection.check(
                "m",
                true,
                { C1Catalog.Available(listOf("m")) },
                {
                    calls++
                    C1Reply.Rejected("Authentication failed", true)
                },
            )
        assertEquals(1, calls)
        assertEquals(C1Stage.Authentication, result.stage)
        assertEquals(C1Status.Passed, result.status(C1Stage.Connection))
        assertEquals(C1Status.Passed, result.status(C1Stage.Model))
        assertEquals(C1Status.Failed, result.status(C1Stage.Authentication))
        assertEquals(C1Status.Failed, result.status(C1Stage.Response))
        assertFalse(result.ready)
    }
}
