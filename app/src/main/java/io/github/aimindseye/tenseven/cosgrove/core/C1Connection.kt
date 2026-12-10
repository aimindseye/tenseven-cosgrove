package io.github.aimindseye.tenseven.cosgrove.core

/** A user-initiated model catalog check. Never sends a chat message. */
enum class C1Stage { Setup, Connection, Authentication, Model, Response, Ready }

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
            else -> C1Status.NotTested
        }

    private fun connectionStatus(): C1Status =
        when {
            catalogPassed || stage == C1Stage.Authentication -> C1Status.Passed
            stage == C1Stage.Connection -> C1Status.Failed
            else -> C1Status.NotTested
        }

    // A catalog may be public. A successful lookup is not proof of credential validity.
    private fun authenticationStatus(): C1Status =
        when {
            stage == C1Stage.Authentication -> C1Status.Failed
            !authenticationRequired -> C1Status.NotRequired
            else -> C1Status.NotTested
        }

    private fun modelStatus(): C1Status =
        when {
            modelPassed -> C1Status.Passed
            stage == C1Stage.Model && models.isNotEmpty() -> C1Status.NeedsSelection
            stage == C1Stage.Model -> C1Status.Failed
            else -> C1Status.NotTested
        }
}

sealed interface C1Catalog {
    data class Available(
        val models: List<String>,
    ) : C1Catalog

    data class Rejected(
        val detail: String,
        val authentication: Boolean = false,
    ) : C1Catalog
}

object C1Connection {
    fun check(
        selected: String,
        authenticationRequired: Boolean,
        catalog: () -> C1Catalog,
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
                checkModel(selected, authenticationRequired, discovered.models)
            }
        }

    private fun checkModel(
        selected: String,
        authenticationRequired: Boolean,
        discovered: List<String>,
    ): C1Result {
        val models = discovered.filter { it.isNotBlank() }.distinct()
        val found = selected.isNotBlank() && selected in models
        val detail =
            when {
                found -> "Server and selected model found. Send your own message in Chat to verify AI responses."
                models.isEmpty() -> "No models returned. Check the server, or enter your model manually."
                selected.isBlank() -> "Choose or enter a model, then save your settings."
                else -> "Selected model not listed. Check it or enter another model manually."
            }
        return C1Result(
            if (found) C1Stage.Ready else C1Stage.Model,
            detail,
            models,
            true,
            found,
            authenticationRequired,
        )
    }
}
