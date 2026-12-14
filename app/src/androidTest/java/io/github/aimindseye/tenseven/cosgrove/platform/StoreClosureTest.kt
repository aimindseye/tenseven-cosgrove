package io.github.aimindseye.tenseven.cosgrove.platform

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class StoreClosureTest {
    @Test
    fun savedProfileWithAbsentFieldsDoesNotReuseActiveCredential() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = "r644c-closure-" + UUID.randomUUID()
        val preferences = context.getSharedPreferences(fixture, Context.MODE_PRIVATE)
        val isolated =
            object : ContextWrapper(context) {
                override fun getApplicationContext(): Context = this

                override fun getSharedPreferences(
                    name: String,
                    mode: Int,
                ): SharedPreferences = preferences
            }
        try {
            val store = AssistantStore(isolated)
            val active = AssistantSettings(provider = AssistantProvider.Gemini, apiKey = "active-fixture")
            assertTrue(store.save(active))
            assertTrue(preferences.edit().putBoolean("provider.Custom.saved", true).commit())
            val expected = active.copy(provider = AssistantProvider.Custom, address = "", apiKey = "", model = "")
            assertEquals(expected, store.loadProvider(AssistantProvider.Custom))
            assertEquals(active, store.load())
        } finally {
            context.deleteSharedPreferences(fixture)
        }
    }
}
