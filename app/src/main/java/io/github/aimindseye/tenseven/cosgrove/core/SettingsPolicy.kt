package io.github.aimindseye.tenseven.cosgrove.core

/** A provider change cannot reuse a different provider's credential. Model changes do not touch it. */
object SettingsPolicy {
    fun selectProvider(
        settings: AssistantSettings,
        provider: AssistantProvider,
        stored: AssistantSettings? = null,
    ): AssistantSettings {
        val matching = stored?.takeIf { it.provider == provider }
        return if (settings.provider == provider) {
            settings
        } else {
            settings.copy(
                provider = provider,
                address = matching?.address.orEmpty(),
                apiKey = matching?.apiKey.orEmpty(),
                model = matching?.model.orEmpty(),
            )
        }
    }

    fun hasAddress(provider: AssistantProvider?): Boolean = provider?.onOwnNetwork == true

    fun hasKey(provider: AssistantProvider?): Boolean {
        val requiresKey = provider?.needsKey == true
        return requiresKey || provider == AssistantProvider.Custom
    }

    fun normalized(settings: AssistantSettings): AssistantSettings =
        settings.copy(
            name = Persona.cleanName(settings.name),
            address = settings.address.trim(),
            apiKey = settings.apiKey.trim(),
            model = settings.model.trim(),
        )

    fun discovered(
        saved: AssistantSettings,
        draft: AssistantSettings,
        models: List<String>,
    ): AssistantSettings? =
        if (saved == draft && models.size == 1 && models.single().isNotBlank()) {
            saved.copy(model = models.single())
        } else {
            null
        }

    fun privatePilot(settings: AssistantSettings): Boolean {
        val base = settings.base() as? ApiBase.Ready ?: return false
        return settings.provider == AssistantProvider.Custom && PilotDiagnostic.allowed(base.url, settings.apiKey)
    }
}
