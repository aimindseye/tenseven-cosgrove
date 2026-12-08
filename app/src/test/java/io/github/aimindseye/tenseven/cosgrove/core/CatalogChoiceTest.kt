package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogChoiceTest {
    @Test
    fun retainsManualAliasWithoutDiscovery() {
        assertEquals("manual", CatalogChoice.resolve("manual", emptyList()))
        assertEquals("", CatalogChoice.resolve("", emptyList()))
    }

    @Test
    fun selectsSingleDiscoveredModel() {
        assertEquals("local-chat", CatalogChoice.resolve("", listOf("local-chat")))
        assertEquals("local-chat", CatalogChoice.resolve("stale", listOf("local-chat")))
    }

    @Test
    fun retainsValidChoiceOrRequiresSelection() {
        val models = listOf("local-chat", "other")
        assertEquals("other", CatalogChoice.resolve("other", models))
        assertEquals("", CatalogChoice.resolve("stale", models))
        assertEquals("", CatalogChoice.resolve("", models))
    }
}
