package io.github.aimindseye.tenseven.cosgrove.core

/** No chat history, contacts, calendar, microphone or user-defined persona in a diagnostic. */
object PilotDiagnostic {
    const val QUESTION = "Explain the difference between a square and a rectangle, with one example."
    const val MARKER = "R6 TENSEVEN OK - synthetic transport response; no model was invoked."
    private val privateBase = Regex("https://[a-z0-9.-]+\\.ts\\.net:8443/v1")

    fun allowed(
        base: String,
        key: String,
    ): Boolean = privateBase.matches(base) && key.isNotBlank()

    fun result(reply: String?): String =
        when {
            reply == MARKER -> MARKER
            reply.isNullOrBlank() -> "AI response test failed. Check connection and model."
            else -> "Text response received (not the synthetic pilot marker)."
        }
}
