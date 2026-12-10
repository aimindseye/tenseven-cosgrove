package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.C1Access
import io.github.aimindseye.tenseven.cosgrove.core.C1Catalog
import io.github.aimindseye.tenseven.cosgrove.core.C1Connection
import io.github.aimindseye.tenseven.cosgrove.core.C1Result
import io.github.aimindseye.tenseven.cosgrove.core.C1Stage
import io.github.aimindseye.tenseven.cosgrove.core.ChatProtocol

/** A real catalog lookup, initiated by the owner. No synthetic inference or hidden prompts. */
object C1Diagnostics {
    fun run(settings: AssistantSettings): C1Result =
        if (C1Access.allowed(settings)) {
            C1Connection.check(settings.model, settings.apiKey.isNotEmpty()) { catalog(C1Transport.models(settings)) }
        } else {
            C1Result(C1Stage.Setup, message(CallResult.HttpError("Connection configuration not permitted")))
        }

    fun setupFailure() = C1Result(C1Stage.Setup, "Complete the provider and connection settings first.")

    internal fun catalog(result: CallResult): C1Catalog =
        when (result) {
            is CallResult.Ok -> C1Catalog.Available(ChatProtocol.models(result.body))
            is CallResult.HttpError -> C1Catalog.Rejected(message(result), result.message in setOf("401", "403"))
            else -> C1Catalog.Rejected(message(result))
        }

    internal fun message(result: CallResult): String =
        when (result) {
            CallResult.Timeout -> {
                "Connection timed out. Check the server and network, then retry."
            }

            CallResult.Unreachable -> {
                "Server unavailable. Check your network and server."
            }

            is CallResult.HttpError -> {
                when (result.message) {
                    "401", "403" -> {
                        "Authentication failed. Check the saved API key or server access."
                    }

                    "429" -> {
                        "Request limit reached. Check provider quota or retry later."
                    }

                    "TLS verification failed" -> {
                        "Secure connection failed. Check the certificate and device clock."
                    }

                    "Connection configuration not permitted" -> {
                        "Check Local only, server address and API key settings."
                    }

                    "Invalid configuration" -> {
                        "Complete the connection settings first."
                    }

                    "404" -> {
                        "API endpoint or model not found. Check your server settings."
                    }

                    "Response too large", "Incomplete response" -> {
                        "Server returned an invalid or incomplete response."
                    }

                    else -> {
                        "Server rejected the request. Check configuration and availability."
                    }
                }
            }

            is CallResult.Ok -> {
                "No valid connection result."
            }
        }
}
