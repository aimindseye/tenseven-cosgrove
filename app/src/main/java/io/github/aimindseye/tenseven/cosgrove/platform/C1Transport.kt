package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.ApiBase
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.C1Access
import io.github.aimindseye.tenseven.cosgrove.core.ChatProtocol
import io.github.aimindseye.tenseven.cosgrove.core.ServerAddress
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.URI

/** Use only the explicitly saved destination; never follow redirects or switch providers. */
object C1Transport {
    fun models(settings: AssistantSettings): CallResult = call(settings, ApiRoute.MODELS, null)

    fun chat(
        settings: AssistantSettings,
        body: String,
    ): CallResult = call(settings, ApiRoute.CHAT, body)

    private fun call(
        settings: AssistantSettings,
        route: ApiRoute,
        body: String?,
    ): CallResult {
        val base = (settings.base() as? ApiBase.Ready)?.url ?: return CallResult.HttpError("Invalid configuration")
        return if (C1Access.allowed(settings)) {
            request(settings, URI(base), route, body)
        } else {
            CallResult.HttpError("Connection policy denied")
        }
    }

    private fun request(
        settings: AssistantSettings,
        base: URI,
        route: ApiRoute,
        body: String?,
    ): CallResult {
        val bytes = body?.toByteArray(Charsets.UTF_8)
        return when {
            bytes != null && bytes.size !in 1..ChatProtocol.MAX_REQUEST_BYTES -> {
                CallResult.HttpError("Request too large or empty")
            }

            requiresLocal(settings, base) && !resolvesLocally(base.host) -> {
                CallResult.HttpError("Local network required")
            }

            else -> {
                AssistantClient.exchange(settings.apiKey, bytes) {
                    connection(base, route)
                }
            }
        }
    }

    private fun requiresLocal(
        settings: AssistantSettings,
        base: URI,
    ): Boolean = settings.localOnly || base.scheme == "http"

    private fun resolvesLocally(host: String): Boolean =
        runCatching {
            val addresses = InetAddress.getAllByName(host)
            addresses.isNotEmpty() && addresses.all { ServerAddress.isLocalHost(it.hostAddress.orEmpty()) }
        }.getOrDefault(false)

    internal fun connection(
        base: URI,
        route: ApiRoute,
    ): HttpURLConnection = URI("$base/${route.path}").toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection
}
