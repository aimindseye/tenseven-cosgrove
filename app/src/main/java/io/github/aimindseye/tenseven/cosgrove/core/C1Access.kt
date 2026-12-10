package io.github.aimindseye.tenseven.cosgrove.core

import java.net.URI

/** Runtime policy applies equally to chat and model discovery. No build-specific destinations. */
object C1Access {
    private const val MAX_KEY_LENGTH = 2048

    fun allowed(settings: AssistantSettings): Boolean {
        val base = (settings.base() as? ApiBase.Ready)?.url
        val provider = settings.provider
        if (base == null || provider == null) return false
        val uri = URI(base)
        return allowedDestination(settings, provider, uri) && validKey(settings, provider, uri.scheme)
    }

    private fun allowedDestination(
        settings: AssistantSettings,
        provider: AssistantProvider,
        uri: URI,
    ): Boolean =
        when {
            !provider.onOwnNetwork && uri.scheme != "https" -> false
            settings.localOnly -> provider.onOwnNetwork && ServerAddress.isLocalHost(uri.host.orEmpty())
            else -> true
        }

    private fun validKey(
        settings: AssistantSettings,
        provider: AssistantProvider,
        scheme: String,
    ): Boolean {
        val key = settings.apiKey
        return when {
            settings.missingKey() -> false
            key.length > MAX_KEY_LENGTH || key.any { it !in '!'..'~' } -> false
            provider == AssistantProvider.Ollama && key.isNotEmpty() -> false
            scheme != "https" && key.isNotEmpty() -> false
            else -> true
        }
    }

    fun changedConnection(
        old: AssistantSettings,
        next: AssistantSettings,
    ): Boolean =
        old.provider != next.provider || old.address != next.address || old.apiKey != next.apiKey ||
            old.localOnly != next.localOnly
}
