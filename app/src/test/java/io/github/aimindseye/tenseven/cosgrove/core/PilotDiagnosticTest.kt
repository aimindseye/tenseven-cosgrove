package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PilotDiagnosticTest {
    @Test fun scopeAndResult() {
        assertTrue(PilotDiagnostic.allowed("https://box.tailnet.ts.net:8443/v1", "fixture"))
        assertFalse(PilotDiagnostic.allowed("https://box.tailnet.ts.net:8443/v1", ""))
        assertFalse(PilotDiagnostic.allowed("https://example.com/v1", "fixture"))
        assertFalse(PilotDiagnostic.allowed("http://box.tailnet.ts.net:8443/v1", "fixture"))
        assertEquals(PilotDiagnostic.MARKER, PilotDiagnostic.result(PilotDiagnostic.MARKER))
        assertEquals("Text response received (not the synthetic pilot marker).", PilotDiagnostic.result("other"))
        assertEquals("AI response test failed. Check connection and model.", PilotDiagnostic.result(null))
        assertEquals("AI response test failed. Check connection and model.", PilotDiagnostic.result(" "))
    }
}
