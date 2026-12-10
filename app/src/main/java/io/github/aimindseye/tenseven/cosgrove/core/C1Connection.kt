package io.github.aimindseye.tenseven.cosgrove.core

/** One catalog request, then at most one explicitly requested response. Never retry or fall back. */
enum class C1Stage { Setup, Connection, Authentication, Model, CatalogReady, Response, Ready }

enum class C1Status { NotTested, Passed, Failed, NotRequired, NeedsSelection }

data class C1Result(
    val stage: C1Stage,
    val detail: String,
    val models: List<String> = emptyList(),
    val catalogPassed: Boolean = false,
    val modelPassed: Boolean = false,
    val authenticationRequired: Boolean = true,
) {
    val ready: Boolean get() = stage == C1Stage.Ready

    fun status(step: C1Stage): C1Status =
        when (step) {
            C1Stage.Connection -> connectionStatus()
            C1Stage.Authentication -> authenticationStatus()
            C1Stage.Model -> modelStatus()
            C1Stage.Response -> responseStatus()
            else -> C1Status.NotTested
        }

    private fun connectionStatus(): C1Status =
        when {
            catalogPassed || stage == C1Stage.Authentication -> C1Status.Passed
            stage == C1Stage.Connection -> C1Status.Failed
            else -> C1Status.NotTested
        }

    // Some providers expose model lists without authenticating. Only a successful response
    // can establish that the selected configuration was accepted end to end.
    private fun authenticationStatus(): C1Status =
        when {
            stage == C1Stage.Authentication -> C1Status.Failed
            !authenticationRequired -> C1Status.NotRequired
            ready -> C1Status.Passed
            else -> C1Status.NotTested
        }

    private fun modelStatus(): C1Status =
        when {
            modelPassed -> C1Status.Passed
            stage == C1Stage.Model && models.isNotEmpty() -> C1Status.NeedsSelection
            stage == C1Stage.Model -> C1Status.Failed
            else -> C1Status.NotTested
        }

    private fun responseStatus(): C1Status =
        when {
            ready -> C1Status.Passed
            stage == C1Stage.Response || (stage == C1Stage.Authentication && modelPassed) -> C1Status.Failed
            else -> C1Status.NotTested
        }
}

/** Only fixed classifications cross the diagnostic boundary, never HTTP bodies or credentials. */
sealed interface C1Catalog {
    data class Available(
        val models: List<String>,
    ) : C1Catalog

    data class Rejected(
        val detail: String,
        val authentication: Boolean = false,
    ) : C1Catalog
}

sealed interface C1Reply {
    data object Text : C1Reply

    data class Rejected(
        val detail: String,
        val authentication: Boolean = false,
    ) : C1Reply
}

object C1Connection {
    fun check(
        selected: String,
        authenticationRequired: Boolean,
        catalog: () -> C1Catalog,
        response: (() -> C1Reply)? = null,
    ): C1Result =
        when (val discovered = catalog()) {
            is C1Catalog.Rejected -> {
                C1Result(
                    if (discovered.authentication) C1Stage.Authentication else C1Stage.Connection,
                    discovered.detail,
                    authenticationRequired = authenticationRequired,
                )
            }

            is C1Catalog.Available -> {
                checkModel(selected, authenticationRequired, discovered.models, response)
            }
        }

    private fun checkModel(
        selected: String,
        authenticationRequired: Boolean,
        discovered: List<String>,
        response: (() -> C1Reply)?,
    ): C1Result {
        val models = discovered.filter { it.isNotBlank() }.distinct()
        return if (selected.isNotBlank() && selected in models) {
            if (response == null) {
                C1Result(
                    C1Stage.CatalogReady,
                    "Model available. Enter a message to test the AI response.",
                    models,
                    true,
                    true,
                    authenticationRequired,
                )
            } else {
                responseResult(response(), models, authenticationRequired)
            }
        } else {
            val detail =
                when {
                    models.isEmpty() -> "No models were returned. Check your server or provider."
                    selected.isBlank() -> "Choose a model, then save and test again."
                    else -> "Selected model is not available. Choose a discovered model."
                }
            C1Result(C1Stage.Model, detail, models, true, authenticationRequired = authenticationRequired)
        }
    }

    private fun responseResult(
        reply: C1Reply,
        models: List<String>,
        authenticationRequired: Boolean,
    ): C1Result {
        val detail =
            when (reply) {
                C1Reply.Text -> "Text response received from your configured server."
                is C1Reply.Rejected -> reply.detail
            }
        return C1Result(
            when {
                reply == C1Reply.Text -> C1Stage.Ready
                reply is C1Reply.Rejected && reply.authentication -> C1Stage.Authentication
                else -> C1Stage.Response
            },
            detail,
            models,
            true,
            true,
            authenticationRequired,
        )
    }
}
