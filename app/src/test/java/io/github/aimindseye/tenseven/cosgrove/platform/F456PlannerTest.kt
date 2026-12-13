package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.F4Planner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class F456PlannerTest {
    @Test
    fun readOnlyPlans() {
        val accepted = mapOf(
            "SEARCH" to "semantic_search",
            "DOC solar" to "read_document",
            "ARTICLE Solar energy" to "offline_article",
            "CALC add 2 3" to "calculate",
            "DATE 2024-02-29 2024-03-01" to "date_difference",
            "CONVERT mi_to_km 7" to "convert_units",
        )
        accepted.forEach { (plan, tool) ->
            assertEquals(tool, F4Planner.tool(plan, "solar")?.name)
        }
        listOf(
            "NONE", "SHELL id", "DOC /etc/passwd", "ARTICLE Other", "CALC divide 3 0",
            "CALC add NaN 0", "CALC add 1e99 0", "DATE 2026-02-29 2026-03-01",
            "CONVERT url 1", "SEARCH\nDOC solar", "DOC solar extra", "", "X".repeat(129),
        ).forEach { assertNull(F4Planner.tool(it, "solar")) }
        assertNull(F4Planner.tool("SEARCH", " "))
        assertNull(F4Planner.tool("SEARCH", "q".repeat(257)))
        assertNull(F4Planner.tool("SEARCH", "q\n"))
        assertEquals("solar", F4Planner.tool("SEARCH", "solar")?.arguments?.get("query"))
    }

    @Test
    fun privateProfileOnly() {
        val profile = AssistantSettings(
            provider = AssistantProvider.Custom,
            localOnly = true,
            address = "https://gateway.tail.ts.net:8443/v1",
            apiKey = "p_" + "a".repeat(43),
            model = "local-chat",
        )
        assertNotNull(F4Private.base(profile))
        listOf(
            profile.copy(localOnly = false), profile.copy(provider = AssistantProvider.Gemini),
            profile.copy(model = "hybrid-chat"), profile.copy(apiKey = "v_" + "a".repeat(43)),
            profile.copy(address = "https://public.invalid:8443/v1"),
            profile.copy(address = "https://gateway.tail.ts.net:443/v1"),
            profile.copy(address = "http://gateway.tail.ts.net:8443/v1"),
        ).forEach { assertNull(F4Private.base(it)) }
    }

    @Test
    fun renderBoundedResults() {
        assertEquals("4.0", F4Private.render("calculate", mapOf("value" to 4.0)))
        assertNull(F4Private.render("calculate", mapOf("value" to Double.NaN)))
        assertEquals("3 days", F4Private.render("date_difference", mapOf("days" to 3.0)))
        assertNull(F4Private.render("date_difference", mapOf("days" to 3.5)))
        assertNull(F4Private.render("date_difference", mapOf("days" to Double.POSITIVE_INFINITY)))
        assertEquals(
            "fixture\nSource: solar",
            F4Private.render("read_document", mapOf("hits" to listOf(mapOf("source_id" to "solar", "text" to "fixture")))),
        )
        assertNull(F4Private.render("read_document", mapOf("hits" to listOf(mapOf("source_id" to "secret", "text" to "fixture")))))
        assertNull(F4Private.render("shell", emptyMap<String, String>()))
    }
}
