package io.github.aimindseye.tenseven.cosgrove.platform

import android.content.Context
import io.github.aimindseye.tenseven.cosgrove.core.Appearance
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.MessagingApps
import io.github.aimindseye.tenseven.cosgrove.core.SpeechModels

/**
 * Settings in Cosgrove's own preferences. The app is never backed up (allowBackup=false), so an
 * API key stays on this phone. Conversations are never stored.
 */
class AssistantStore(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun load(): AssistantSettings =
        AssistantSettings(
            name = preferences.getString(KEY_NAME, null) ?: AssistantSettings.DEFAULT_NAME,
            provider = AssistantProvider.byName(preferences.getString(KEY_PROVIDER, null)),
            address = preferences.getString(KEY_ADDRESS, null).orEmpty(),
            apiKey = preferences.getString(KEY_API_KEY, null).orEmpty(),
            model = preferences.getString(KEY_MODEL, null).orEmpty(),
            appearance = Appearance.byName(preferences.getString(KEY_APPEARANCE, null)),
            speechModel = SpeechModels.byId(preferences.getString(KEY_SPEECH_MODEL, null)).id,
            messagingApp = MessagingApps.byId(preferences.getString(KEY_MESSAGING_APP, null)).id,
            sendAutomatically = preferences.getBoolean(KEY_SEND_AUTOMATICALLY, true),
            localOnly = preferences.getBoolean(KEY_LOCAL_ONLY, true),
        )

    /** Existing active preferences remain the compatibility source; retain other providers separately. */
    fun loadProvider(provider: AssistantProvider): AssistantSettings? {
        val active = load()
        if (active.provider == provider) return active
        val prefix = "provider.${provider.name}."
        return if (preferences.getBoolean(prefix + "saved", false)) {
            active.copy(
                provider = provider,
                address = preferences.getString(prefix + KEY_ADDRESS, null).orEmpty(),
                apiKey = preferences.getString(prefix + KEY_API_KEY, null).orEmpty(),
                model = preferences.getString(prefix + KEY_MODEL, null).orEmpty(),
            )
        } else {
            null
        }
    }

    private fun rememberProvider(
        editor: android.content.SharedPreferences.Editor,
        settings: AssistantSettings,
    ) {
        val provider = settings.provider ?: return
        val prefix = "provider.${provider.name}."
        editor
            .putBoolean(prefix + "saved", true)
            .putString(prefix + KEY_ADDRESS, settings.address)
            .putString(prefix + KEY_API_KEY, settings.apiKey)
            .putString(prefix + KEY_MODEL, settings.model)
    }

    fun save(settings: AssistantSettings): Boolean {
        val editor = preferences.edit()
        rememberProvider(editor, load())
        rememberProvider(editor, settings)
        return editor
            .putString(KEY_NAME, settings.name)
            .putString(KEY_PROVIDER, settings.provider?.name)
            .putString(KEY_ADDRESS, settings.address)
            .putString(KEY_API_KEY, settings.apiKey)
            .putString(KEY_MODEL, settings.model)
            .putString(KEY_APPEARANCE, settings.appearance.name)
            .putString(KEY_SPEECH_MODEL, settings.speechModel)
            .putString(KEY_MESSAGING_APP, settings.messagingApp)
            .putBoolean(KEY_SEND_AUTOMATICALLY, settings.sendAutomatically)
            .putBoolean(KEY_LOCAL_ONLY, settings.localOnly)
            .commit()
    }

    private companion object {
        const val NAME = "assistant"
        const val KEY_NAME = "name"
        const val KEY_PROVIDER = "provider"
        const val KEY_ADDRESS = "address"
        const val KEY_API_KEY = "api_key"
        const val KEY_MODEL = "model"
        const val KEY_APPEARANCE = "appearance"
        const val KEY_SPEECH_MODEL = "speech_model"
        const val KEY_MESSAGING_APP = "messaging_app"
        const val KEY_SEND_AUTOMATICALLY = "send_automatically"
        const val KEY_LOCAL_ONLY = "local_only"
    }
}
