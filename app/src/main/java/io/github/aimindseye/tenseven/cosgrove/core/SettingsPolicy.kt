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

    fun hasAddress(provider: AssistantProvider?): Boolean = provider != null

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

    /** Never carry the previous server's credential or model to a changed address. */
    fun withAddress(
        settings: AssistantSettings,
        address: String,
    ): AssistantSettings =
        if (settings.address.trim() == address.trim()) {
            settings.copy(address = address.trim())
        } else {
            settings.copy(address = address.trim(), apiKey = "", model = "")
        }
}
