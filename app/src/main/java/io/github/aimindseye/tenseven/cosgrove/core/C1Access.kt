package io.github.aimindseye.tenseven.cosgrove.core

import java.net.URI

/** Validate the owner's saved profile without embedded destinations or credential formats. */
object C1Access {
    private const val MAX_KEY_LENGTH = 2048

    fun allowed(settings: AssistantSettings): Boolean {
        val base = (settings.base() as? ApiBase.Ready)?.url ?: return false
        val uri = URI(base)
        val key = settings.apiKey
        val provider = settings.provider
        return provider != null && validDestination(settings, provider, uri) && validKey(settings, key, uri.scheme)
    }

    private fun validDestination(
        settings: AssistantSettings,
        provider: AssistantProvider,
        uri: URI,
    ): Boolean {
        val local = ServerAddress.isLocalHost(uri.host.orEmpty())
        return when {
            settings.localOnly -> provider.onOwnNetwork && local
            !provider.onOwnNetwork -> uri.scheme == "https"
            else -> true
        }
    }

    private fun validKey(
        settings: AssistantSettings,
        key: String,
        scheme: String,
    ): Boolean =
        !settings.missingKey() && key.length <= MAX_KEY_LENGTH && key.all { it in '!'..'~' } &&
            (key.isEmpty() || scheme == "https") &&
            (settings.provider != AssistantProvider.Ollama || key.isEmpty())

    fun changedConnection(
        old: AssistantSettings,
        next: AssistantSettings,
    ): Boolean =
        old.provider != next.provider || old.address != next.address ||
            old.apiKey != next.apiKey || old.localOnly != next.localOnly
}
