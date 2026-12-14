package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.F4Planner
import io.github.aimindseye.tenseven.cosgrove.core.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class F456PlannerTest {
    @Test
    fun readOnlyPlans() {
        val accepted =
            mapOf(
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
            "NONE",
            "SHELL id",
            "DOC /etc/passwd",
            "ARTICLE Other",
            "CALC divide 3 0",
            "CALC add NaN 0",
            "CALC add 1e99 0",
            "DATE 2026-02-29 2026-03-01",
            "CONVERT url 1",
            "SEARCH\nDOC solar",
            "DOC solar extra",
            "",
            "X".repeat(129),
            "SEARCH extra",
            "DOC",
            "ARTICLE",
            "CALC add 1",
            "CALC bad 1 2",
            "CALC add 1 NaN",
            "DATE 0000-01-01 2026-01-01",
            "DATE 2026-01-01 2026-02-30",
            "DATE 2026-01-01",
            "CONVERT mi_to_km NaN",
            "CONVERT mi_to_km",
        ).forEach { assertNull(F4Planner.tool(it, "solar")) }
        assertNull(F4Planner.tool("SEARCH", " "))
        assertNull(F4Planner.tool("SEARCH", "q".repeat(257)))
        assertNull(F4Planner.tool("SEARCH", "q\n"))
        assertEquals("solar", F4Planner.tool("SEARCH", "solar")?.arguments?.get("query"))
    }

    @Test
    fun privateProfileOnly() {
        val profile =
            AssistantSettings(
                provider = AssistantProvider.Custom,
                localOnly = true,
                address = "https://gateway.tail.ts.net:8443/v1",
                apiKey = "p_" + "a".repeat(43),
                model = "local-chat",
            )
        assertNotNull(F4Private.base(profile))
        listOf(
            profile.copy(localOnly = false),
            profile.copy(provider = AssistantProvider.Gemini),
            profile.copy(model = "hybrid-chat"),
            profile.copy(apiKey = "v_" + "a".repeat(43)),
            profile.copy(address = "https://public.invalid:8443/v1"),
            profile.copy(address = "https://gateway.tail.ts.net:443/v1"),
            profile.copy(address = "http://gateway.tail.ts.net:8443/v1"),
            profile.copy(address = "https://gateway.tail.ts.net:8443/v1?x=1"),
            profile.copy(address = "https://gateway.tail.ts.net:8443/v1#x"),
            profile.copy(address = "https://user@gateway.tail.ts.net:8443/v1"),
            profile.copy(address = "https://gateway.tail.ts.net:8443/v2"),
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
            F4Private.render(
                "read_document",
                mapOf("hits" to listOf(mapOf("source_id" to "solar", "text" to "fixture"))),
            ),
        )
        assertNull(
            F4Private.render(
                "read_document",
                mapOf("hits" to listOf(mapOf("source_id" to "secret", "text" to "fixture"))),
            ),
        )
        assertNull(F4Private.render("shell", emptyMap<String, String>()))
    }

    @Test
    fun renderRejectsUntrustedShapes() {
        val hits = listOf(null, emptyList<Any>(), listOf("bad"), listOf(mapOf("source_id" to "solar")))
        for (rows in hits) {
            assertNull(F4Private.render("semantic_search", mapOf("hits" to rows)))
        }
        val article =
            mapOf(
                "title" to "Solar energy",
                "content_scope" to "MINI_INTRO_ONLY",
                "text" to "fixture",
                "attribution" to mapOf("license" to "fixture"),
            )
        val result = F4Private.render("offline_article", mapOf("article" to article))
        assertTrue(result.orEmpty().contains("Attribution:"))
        for (key in article.keys) {
            assertNull(F4Private.render("offline_article", mapOf("article" to (article - key))))
        }
        assertNull(F4Private.render("offline_article", emptyMap<String, Any>()))
        assertNull(F4Private.render("offline_article", mapOf("article" to (article + ("title" to "Unknown")))))
        assertNull(F4Private.render("offline_article", mapOf("article" to (article + ("content_scope" to "FULL")))))
        assertNull(F4Private.render("date_difference", mapOf("days" to 9_000_000)))
        assertNull(F4Private.render("date_difference", emptyMap<String, Any>()))
        assertNull(F4Private.render("calculate", emptyMap<String, Any>()))
        assertEquals("2.5", F4Private.render("convert_units", mapOf("value" to 2.5)))
        val large = mapOf("source_id" to "solar", "text" to "x".repeat(65537))
        assertNull(F4Private.render("read_document", mapOf("hits" to listOf(large))))
    }

    @Test
    fun rpcAndNetworkShapeValidation() {
        assertTrue(F4Private.tailnetAddress(byteArrayOf(100, 64, 0, 1)))
        assertTrue(F4Private.tailnetAddress(byteArrayOf(100, 127, 0, 1)))
        val denied =
            listOf(
                byteArrayOf(100, 63, 0, 1),
                byteArrayOf(100, -128, 0, 1),
                byteArrayOf(1, 2, 3, 4),
                ByteArray(16),
            )
        for (bytes in denied) {
            assertFalse(F4Private.tailnetAddress(bytes))
        }
        val valid = mapOf("jsonrpc" to "2.0", "id" to 2, "result" to mapOf("value" to 5))
        assertNotNull(F4Private.parseRpc(Json.write(valid), 2))
        for (bad in listOf(valid - "jsonrpc", valid + ("id" to 1), valid + ("error" to "bad"), valid - "result")) {
            assertNull(F4Private.parseRpc(Json.write(bad), 2))
        }
        assertNull(F4Private.parseRpc(null, 2))
        assertNull(F4Private.parseRpc("x".repeat(65537), 2))
        assertNull(F4Private.parseRpc("[]", 2))
    }
}
