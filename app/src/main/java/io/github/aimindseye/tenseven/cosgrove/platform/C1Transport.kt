package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.ApiBase
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.C1Access

/** Use only the configuration saved by the owner. No alternate destination or fallback. */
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
        val base = (settings.base() as? ApiBase.Ready)?.url
        return if (base != null && C1Access.allowed(settings)) {
            AssistantClient.request(base, settings.apiKey, body, route)
        } else {
            CallResult.HttpError("Connection configuration not permitted")
        }
    }
}
