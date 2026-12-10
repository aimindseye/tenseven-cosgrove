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
import io.github.aimindseye.tenseven.cosgrove.core.PilotDiagnostic

/** Diagnostics contain only the fixed test question, never the current conversation or user persona. */
object C1Diagnostics {
    fun run(settings: AssistantSettings): C1Result =
        C1Connection.check(
            settings.model,
            settings.provider?.needsKey == true || settings.apiKey.isNotEmpty(),
            { catalog(C1Transport.models(settings)) },
            {
                val plan =
                    AskPlan.chat(
                        settings.copy(name = AssistantSettings.DEFAULT_NAME),
                        listOf(ChatTurn(true, PilotDiagnostic.QUESTION)),
                    )
                if (plan is AskPlan.Send) {
                    reply(C1Transport.chat(settings, plan.body))
                } else {
                    C1Reply.Rejected("Choose a valid model and connection.")
                }
            },
        )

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
            reply.text == PilotDiagnostic.MARKER -> C1Reply.TransportOnly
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

                    "Provider or credential not permitted by this build", "Private gateway required" -> {
                        "This build does not permit the selected provider or credential."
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
