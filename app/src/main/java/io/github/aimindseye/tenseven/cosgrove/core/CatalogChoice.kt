package io.github.aimindseye.tenseven.cosgrove.core

/** One discovered model is actionable immediately; retain a valid multi-model selection. */
object CatalogChoice {
    fun resolve(
        current: String,
        models: List<String>,
    ): String =
        when {
            models.isEmpty() -> current
            models.size == 1 -> models.single()
            current in models -> current
            else -> ""
        }
}
