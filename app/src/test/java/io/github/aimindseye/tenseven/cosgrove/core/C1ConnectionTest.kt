package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class C1ConnectionTest {
    @Test
    fun successfulCatalogDoesNotClaimAuthenticationOrInference() {
        var catalogCalls = 0
        val result =
            C1Connection.check("owner-model", true) {
                catalogCalls++
                C1Catalog.Available(listOf("owner-model", "owner-model", ""))
            }
        assertTrue(result.ready)
        assertEquals(1, catalogCalls)
        assertEquals(listOf("owner-model"), result.models)
        assertEquals(C1Status.Passed, result.status(C1Stage.Connection))
        assertEquals(C1Status.Passed, result.status(C1Stage.Model))
        assertEquals(C1Status.NotTested, result.status(C1Stage.Authentication))
        assertEquals(C1Status.NotTested, result.status(C1Stage.Response))
        assertEquals(C1Status.NotTested, result.status(C1Stage.Setup))
    }

    @Test
    fun absentOrWrongModelRequiresOwnerSelection() {
        listOf("", "missing").forEach { model ->
            val result = C1Connection.check(model, false) { C1Catalog.Available(listOf("owner-model")) }
            assertFalse(result.ready)
            assertEquals(C1Stage.Model, result.stage)
            assertEquals(C1Status.NeedsSelection, result.status(C1Stage.Model))
            assertEquals(C1Status.NotRequired, result.status(C1Stage.Authentication))
            assertEquals(C1Status.Passed, result.status(C1Stage.Connection))
            assertEquals(C1Status.NotTested, result.status(C1Stage.Response))
        }
        val empty = C1Connection.check("owner-model", true) { C1Catalog.Available(emptyList()) }
        assertEquals(C1Status.Failed, empty.status(C1Stage.Model))
        assertFalse(empty.ready)
    }

    @Test
    fun catalogErrorsDistinguishAuthenticationAndConnection() {
        val auth = C1Connection.check("m", true) { C1Catalog.Rejected("Auth", true) }
        assertEquals(C1Status.Passed, auth.status(C1Stage.Connection))
        assertEquals(C1Status.Failed, auth.status(C1Stage.Authentication))
        assertEquals(C1Status.NotTested, auth.status(C1Stage.Model))
        assertEquals(C1Status.NotTested, auth.status(C1Stage.Response))
        val offline = C1Connection.check("m", true) { C1Catalog.Rejected("Offline") }
        assertEquals(C1Status.Failed, offline.status(C1Stage.Connection))
        assertEquals(C1Status.NotTested, offline.status(C1Stage.Authentication))
        assertFalse(offline.ready)
    }
}
