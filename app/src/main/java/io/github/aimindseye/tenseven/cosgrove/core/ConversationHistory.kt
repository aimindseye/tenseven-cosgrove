package io.github.aimindseye.tenseven.cosgrove.core

/** Only completed AI exchanges, never local phone answers or failed requests, enter model history. */
class ConversationHistory {
    private var completed = emptyList<ChatTurn>()

    fun clear() {
        completed = emptyList()
    }

    fun record(
        question: String,
        answer: String,
    ) {
        if (validMessage(question) && validMessage(answer)) {
            completed = (completed + ChatTurn(true, question) + ChatTurn(false, answer)).takeLast(MAX_HISTORY)
        }
    }

    /** Keep the newest whole exchanges that fit the request limit. Never truncate the new question. */
    fun plan(
        settings: AssistantSettings,
        question: String,
    ): AskPlan? {
        if (!validMessage(question)) return null
        val next = ChatTurn(true, question)
        for (skip in 0..completed.size step PAIR_SIZE) {
            val plan = AskPlan.chat(settings, completed.drop(skip) + next)
            if (plan !is AskPlan.Send || plan.body.toByteArray(Charsets.UTF_8).size <= ChatProtocol.MAX_REQUEST_BYTES) {
                return plan
            }
        }
        return null
    }

    private fun validMessage(text: String): Boolean =
        text.isNotBlank() && text.toByteArray(Charsets.UTF_8).size <= MAX_MESSAGE_BYTES &&
            text.none { it < ' ' && it !in "\n\r\t" }

    private companion object {
        const val PAIR_SIZE = 2
        const val MAX_HISTORY = ChatProtocol.MAX_TURNS - PAIR_SIZE
        const val MAX_MESSAGE_BYTES = 4096
    }
}
