package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.BuildConfig
import io.github.aimindseye.tenseven.cosgrove.core.ApiBase
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.C1Access
import io.github.aimindseye.tenseven.cosgrove.core.C1Route
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URI

/** Private transport remains the original build-bound implementation; no provider fallback. */
object C1Transport {
    private const val MAX_REQUEST = 8192

    fun models(settings: AssistantSettings): CallResult = call(settings, PrivateRoute.MODELS, null)

    fun chat(
        settings: AssistantSettings,
        body: String,
    ): CallResult = call(settings, PrivateRoute.CHAT, body)

    private fun call(
        settings: AssistantSettings,
        route: PrivateRoute,
        body: String?,
    ): CallResult {
        val base = (settings.base() as? ApiBase.Ready)?.url ?: return CallResult.HttpError("Invalid configuration")
        return when (C1Access.route(settings, BuildConfig.PRIVATE_GATEWAY_BASE, BuildConfig.GENERAL_PROVIDERS)) {
            C1Route.Denied -> {
                CallResult.HttpError(deniedMessage())
            }

            C1Route.Private -> {
                if (body == null) {
                    AssistantClient.models(base, settings.apiKey)
                } else {
                    AssistantClient.chat(base, settings.apiKey, body)
                }
            }

            C1Route.General -> {
                general(base, settings.apiKey, body, route)
            }
        }
    }

    private fun deniedMessage(): String =
        if (BuildConfig.GENERAL_PROVIDERS) {
            "Provider or credential not permitted by this build"
        } else {
            "Private gateway required"
        }

    private fun general(
        base: String,
        key: String,
        body: String?,
        route: PrivateRoute,
    ): CallResult {
        val bytes = body?.toByteArray(Charsets.UTF_8)
        if (bytes != null && bytes.size !in 1..MAX_REQUEST) return CallResult.HttpError("Request too large or empty")
        return AssistantClient.exchange(key, bytes) {
            URI("$base/${route.path}").toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection
        }
    }
}
