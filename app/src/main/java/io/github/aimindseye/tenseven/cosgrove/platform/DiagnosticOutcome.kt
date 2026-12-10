package io.github.aimindseye.tenseven.cosgrove.platform

import io.github.aimindseye.tenseven.cosgrove.core.ChatProtocol
import io.github.aimindseye.tenseven.cosgrove.core.ChatReply

/** Never display an untrusted response body or a credential in diagnostic UI. */
object DiagnosticOutcome {
    private val statusCode = Regex("[1-5][0-9]{2}")

    fun message(result: CallResult): String =
        when (result) {
            is CallResult.Ok -> response(result.body)
            is CallResult.HttpError -> http(result.message)
            CallResult.Timeout -> "AI response timed out. Check server availability."
            CallResult.Unreachable -> "AI response transport failed. Check your network and server availability."
        }

    private fun response(body: String): String {
        val reply = ChatProtocol.reply(body) as? ChatReply.Text
        return when {
            reply == null -> "HTTP 200: invalid AI response format."
            reply.text.isBlank() -> "HTTP 200: empty AI response."
            else -> "Text response received from your configured server."
        }
    }

    private fun http(message: String): String =
        when (message) {
            "401", "403" -> {
                "HTTP $message: authentication or access denied."
            }

            "400", "404", "422" -> {
                "HTTP $message: server request or model rejected."
            }

            "429" -> {
                "HTTP 429: server request limit reached."
            }

            "Invalid configuration" -> {
                "Complete the connection settings and choose a model."
            }

            "Connection policy denied", "Local network required" -> {
                "Check the local-only policy, server address and API key."
            }

            "TLS verification failed" -> {
                "TLS verification failed. Check server certificate and clock."
            }

            "Response too large" -> {
                "AI response exceeded the diagnostic size limit."
            }

            "Incomplete response" -> {
                "AI response ended before the declared length."
            }

            else -> {
                if (statusCode.matches(message)) {
                    "HTTP $message: server response rejected."
                } else {
                    "AI response transport failed."
                }
            }
        }
}
