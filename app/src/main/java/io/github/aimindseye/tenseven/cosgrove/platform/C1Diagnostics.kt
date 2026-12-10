package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.AskPlan
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.C1Catalog
import io.github.aimindseye.tenseven.cosgrove.core.C1Connection
import io.github.aimindseye.tenseven.cosgrove.core.C1Reply
import io.github.aimindseye.tenseven.cosgrove.core.C1Result
import io.github.aimindseye.tenseven.cosgrove.core.C1Stage
import io.github.aimindseye.tenseven.cosgrove.core.ChatProtocol
import io.github.aimindseye.tenseven.cosgrove.core.ChatReply
import io.github.aimindseye.tenseven.cosgrove.core.ChatTurn

/** Discovery sends no prompt. A response test sends only text explicitly entered by the owner. */
object C1Diagnostics {
    fun run(
        settings: AssistantSettings,
        message: String = "",
    ): C1Result =
        C1Connection.check(
            settings.model,
            settings.provider?.needsKey == true || settings.apiKey.isNotEmpty(),
            { catalog(C1Transport.models(settings)) },
            message.trim().takeIf { it.isNotEmpty() }?.let { text ->
                { reply(response(settings, text)) }
            },
        )

    fun response(
        settings: AssistantSettings,
        message: String,
    ): CallResult =
        if (message.isBlank() || settings.model.isBlank() || AskPlan.target(settings) is AskPlan.Blocked) {
            CallResult.HttpError("Invalid configuration")
        } else {
            val body = ChatProtocol.chatBody(settings.model, "", listOf(ChatTurn(true, message.trim())))
            C1Transport.chat(settings, body)
        }

    fun setupFailure() = C1Result(C1Stage.Setup, "Complete the provider and connection settings first.")

    internal fun catalog(result: CallResult): C1Catalog =
        when (result) {
            is CallResult.Ok -> C1Catalog.Available(ChatProtocol.models(result.body))
            is CallResult.HttpError -> C1Catalog.Rejected(message(result), result.message in setOf("401", "403"))
            else -> C1Catalog.Rejected(message(result))
        }

    internal fun reply(result: CallResult): C1Reply {
        if (result !is CallResult.Ok) {
            val denied = result is CallResult.HttpError && result.message in setOf("401", "403")
            return C1Reply.Rejected(message(result), denied)
        }
        val reply = ChatProtocol.reply(result.body) as? ChatReply.Text
        return when {
            reply == null || reply.text.isBlank() -> C1Reply.Rejected("No valid text response was received.")
            else -> C1Reply.Text
        }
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

                    "Connection policy denied", "Local network required" -> {
                        "Check the local-only policy, server address and API key."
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
                "No valid diagnostic result."
            }
        }
}
