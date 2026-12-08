package io.github.aimindseye.tenseven.cosgrove.platform

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class StoreCoverageTest {
    @Test
    fun providerProfilesSurviveSwitchAndUnknownProfileIsAbsent() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = "r644c-fixture-" + UUID.randomUUID()
        val isolated =
            object : ContextWrapper(context) {
                override fun getApplicationContext(): Context = this

                override fun getSharedPreferences(
                    name: String,
                    mode: Int,
                ): SharedPreferences = context.getSharedPreferences(fixture, mode)
            }
        try {
            val store = AssistantStore(isolated)
            assertEquals(AssistantSettings(), store.load())
            assertNull(store.loadProvider(AssistantProvider.Custom))
            val privateSettings =
                AssistantSettings(
                    provider = AssistantProvider.Custom,
                    address = "https://fixture.ts.net:8443/v1",
                    apiKey = "fixture-only",
                    model = "local-chat",
                )
            assertTrue(store.save(privateSettings))
            assertEquals(privateSettings, store.loadProvider(AssistantProvider.Custom))
            val hosted = privateSettings.copy(provider = AssistantProvider.Gemini, address = "", apiKey = "synthetic")
            assertTrue(store.save(hosted))
            assertEquals(hosted, AssistantStore(isolated).load())
            assertEquals(privateSettings, AssistantStore(isolated).loadProvider(AssistantProvider.Custom))
            assertTrue(store.save(privateSettings.copy(provider = null)))
            assertEquals(null, store.load().provider)
        } finally {
            context.deleteSharedPreferences(fixture)
        }
    }
}
