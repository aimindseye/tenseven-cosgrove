package io.github.aimindseye.tenseven.cosgrove.platform

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SettingsPersistenceTest {
    @Test fun savedConfigurationSurvivesNewStoreInstance() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = "r643-fixture-" + UUID.randomUUID()
        val isolated =
            object : ContextWrapper(context) {
                override fun getApplicationContext(): Context = this

                override fun getSharedPreferences(
                    name: String,
                    mode: Int,
                ): SharedPreferences = context.getSharedPreferences(fixture, mode)
            }
        try {
            val settings =
                AssistantSettings(
                    provider = AssistantProvider.Custom,
                    address = "https://fixture.ts.net:8443/v1",
                    apiKey = "fixture-only",
                    model = "local-chat",
                )
            assertTrue(AssistantStore(isolated).save(settings))
            assertEquals(settings, AssistantStore(isolated).load())
            val changed = settings.copy(model = "another")
            assertTrue(AssistantStore(isolated).save(changed))
            assertEquals(changed, AssistantStore(isolated).load())
            val hosted = changed.copy(provider = AssistantProvider.Gemini, address = "", apiKey = "other-fixture")
            assertTrue(AssistantStore(isolated).save(hosted))
            assertEquals(hosted, AssistantStore(isolated).load())
            assertEquals(changed, AssistantStore(isolated).loadProvider(AssistantProvider.Custom))
        } finally {
            context.deleteSharedPreferences(fixture)
        }
    }
}
