package io.github.aimindseye.tenseven.cosgrove.core

import java.net.URI

/** The general-provider build is explicit and mutually exclusive with a bound private release. */
enum class C1Route { Denied, Private, General }

object C1Access {
    private const val MAX_KEY_LENGTH = 2048
    private const val MAX_PORT = 65535
    private val privateKey = Regex("p_[A-Za-z0-9_-]{43}")

    fun route(
        settings: AssistantSettings,
        boundBase: String,
        generalEnabled: Boolean,
    ): C1Route {
        val base = (settings.base() as? ApiBase.Ready)?.url ?: return C1Route.Denied
        return when {
            !generalEnabled && privateAllowed(settings, base, boundBase) -> C1Route.Private
            generalEnabled && boundBase.isEmpty() && generalAllowed(settings, base) -> C1Route.General
            else -> C1Route.Denied
        }
    }

    private fun privateAllowed(
        settings: AssistantSettings,
        base: String,
        bound: String,
    ): Boolean =
        settings.provider == AssistantProvider.Custom && bound.isNotEmpty() &&
            base == bound && privateKey.matches(settings.apiKey)

    private fun generalAllowed(
        settings: AssistantSettings,
        base: String,
    ): Boolean {
        val provider = settings.provider
        val uri = runCatching { URI(base) }.getOrNull()
        return provider != null && uri != null && validAddress(uri) && ServerAddress.allowed(base) &&
            profileAddress(settings, provider, base) && validKey(settings, provider, uri.scheme)
    }

    private fun validAddress(uri: URI): Boolean =
        !uri.host.isNullOrBlank() && uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null &&
            (uri.port == -1 || uri.port in 1..MAX_PORT)

    private fun profileAddress(
        settings: AssistantSettings,
        provider: AssistantProvider,
        base: String,
    ): Boolean {
        val hosted = provider.hostedBase
        val input = settings.address.trim()
        return if (hosted != null) {
            base == hosted
        } else {
            val raw = runCatching { URI(if ("://" in input) input else "http://$input") }.getOrNull()
            raw != null && validAddress(raw)
        }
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

            // A private-plane credential is never sent by a general-provider build.
            key.startsWith("p_") -> false

            else -> true
        }
    }

    fun changedConnection(
        old: AssistantSettings,
        next: AssistantSettings,
    ): Boolean = old.provider != next.provider || old.address != next.address || old.apiKey != next.apiKey
}
