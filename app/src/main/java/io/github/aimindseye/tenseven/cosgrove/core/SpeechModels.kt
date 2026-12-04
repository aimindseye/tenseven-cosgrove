package io.github.aimindseye.tenseven.cosgrove.core

/** Which recognizer runs a speech model. */
enum class SpeechEngine { Vosk, Sherpa }

/**
 * A speech model the owner can download. [sha256] is the hash of the archive at [url]; a download that does not
 * match it (and [bytes], when known) is thrown away and never unpacked. [languages] are the two-letter codes it
 * understands. Models are downloaded on request and never shipped in the APK.
 */
data class SpeechModel(
    val id: String,
    val name: String,
    val engine: SpeechEngine,
    val url: String,
    val sha256: String,
    val megabytes: Int,
    val languages: List<String>,
    val licence: String,
    /** The folder under the app's speech storage. */
    val folder: String = id,
    val bytes: Long? = null,
)

object SpeechModels {
    /** Vosk's small English model (Apache-2.0): small, streams words as you speak, English only. */
    val VOSK_SMALL =
        SpeechModel(
            id = "vosk-small-en",
            name = "Vosk small English",
            engine = SpeechEngine.Vosk,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
            sha256 = "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498",
            megabytes = 40,
            languages = listOf("en"),
            licence = "Apache-2.0",
            folder = "en-us",
        )

    /** NVIDIA Canary 180M Flash as a sherpa-onnx int8 archive: English, German, Spanish and French with punctuation. */
    val CANARY_180M =
        SpeechModel(
            id = "canary-180m",
            name = "Canary 180M Flash",
            engine = SpeechEngine.Sherpa,
            url =
                "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
                    "sherpa-onnx-nemo-canary-180m-flash-en-es-de-fr-int8.tar.bz2",
            sha256 = "7a38ed8b13f014ad632b09ff8d22e0c6f1359dd046af9235d281dfae841b9ab9",
            megabytes = 154,
            languages = listOf("en", "de", "es", "fr"),
            licence = "CC BY 4.0",
            bytes = 153_692_328L,
        )

    val ALL: List<SpeechModel> = listOf(VOSK_SMALL, CANARY_180M)

    val DEFAULT: SpeechModel = VOSK_SMALL

    /** The model with [id], or the default when it is unknown. */
    fun byId(id: String?): SpeechModel = ALL.firstOrNull { it.id == id } ?: DEFAULT

    /** The phone's language when [model] understands it, otherwise English. */
    fun languageFor(
        model: SpeechModel,
        phoneLanguage: String,
    ): String = if (phoneLanguage in model.languages) phoneLanguage else "en"

    /** True when a finished download is the archive [model] expects: same hash, and same size if the size is known. */
    fun accepts(
        model: SpeechModel,
        bytes: Long,
        sha256Hex: String,
    ): Boolean = sha256Hex.equals(model.sha256, ignoreCase = true) && (model.bytes == null || model.bytes == bytes)
}

/** Hold-to-talk, whichever engine is behind it. The microphone is open only between [start] and [stop]. */
interface Talk {
    /** Call on the main thread once the model is downloaded and the microphone allowed. */
    fun start()

    fun stop()

    /** Leaves the microphone and frees the model, for when the screen goes away or the model changes. */
    fun close()
}
