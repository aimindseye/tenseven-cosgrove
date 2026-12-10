package io.github.aimindseye.tenseven.cosgrove.core

/**
 * Where Cosgrove's answers come from. Every one speaks the OpenAI-style chat API: Ollama and
 * other servers on the owner's network, or a hosted provider under the owner's own key (their
 * free plans have limits, and the messages go to that company). Nothing is chosen until the
 * owner chooses.
 */
enum class AssistantProvider(
    /** Whether this provider is normally configured with a self-hosted server. */
    val onOwnNetwork: Boolean,
    val needsKey: Boolean,
    /** The provider's name, as it is shown and as the privacy line names it. */
    val company: String,
) {
    Ollama(true, false, "Ollama"),
    OpenRouter(false, true, "OpenRouter"),
    Groq(false, true, "Groq"),
    Gemini(false, true, "Google"),
    Custom(true, false, ""),
    ;

    companion object {
        fun byName(name: String?): AssistantProvider? = entries.firstOrNull { it.name == name }
    }
}

/** The owner's choices in Settings. The key stays in Cosgrove's own storage, never backed up. */
data class AssistantSettings(
    val name: String = DEFAULT_NAME,
    val provider: AssistantProvider? = null,
    val address: String = "",
    val apiKey: String = "",
    val model: String = "",
    val appearance: Appearance = Appearance.Phone,
    /** The id of the chosen speech model in [SpeechModels]. */
    val speechModel: String = SpeechModels.DEFAULT.id,
    /** The id of the app prepared texts go to, in [MessagingApps]. */
    val messagingApp: String = MessagingApps.MESSAGES.id,
    /** With Messages, while Cosgrove is the assistant, Send sends at once; off, texts always open in Messages. */
    val sendAutomatically: Boolean = true,
    val localOnly: Boolean = true,
) {
    /**
     * The API base the requests go to, or why there is none yet. Ollama gets exactly one /v1; a
     * Custom server keeps the full API base path as entered (/v1, /api/v1, /openai/v1).
     */
    fun base(): ApiBase {
        val chosen = provider
        val port = if (chosen == AssistantProvider.Ollama) ServerAddress.OLLAMA_PORT else null
        val normalized = ServerAddress.normalize(address, port)
        return when {
            chosen == null -> ApiBase.Problem(SetupProblem.NoProvider)
            normalized == null -> ApiBase.Problem(SetupProblem.NoAddress)
            !ServerAddress.allowed(normalized) -> ApiBase.Problem(SetupProblem.PlainHttpOutside)
            chosen == AssistantProvider.Ollama -> ApiBase.Ready(ServerAddress.withSingleV1(normalized))
            else -> ApiBase.Ready(normalized)
        }
    }

    fun missingKey(): Boolean = provider?.needsKey == true && apiKey.isBlank()

    companion object {
        const val DEFAULT_NAME = "Cosgrove"
    }
}

/** Why Cosgrove cannot answer yet; each has its own line in Settings. */
enum class SetupProblem { NoProvider, NoAddress, PlainHttpOutside }

/** The API base, or the setup problem in the way. */
sealed interface ApiBase {
    data class Ready(
        val url: String,
    ) : ApiBase

    data class Problem(
        val problem: SetupProblem,
    ) : ApiBase
}
