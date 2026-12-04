package io.github.aimindseye.tenseven.cosgrove.platform

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineCanaryModelConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import io.github.aimindseye.tenseven.cosgrove.core.SpeechModels
import io.github.aimindseye.tenseven.cosgrove.core.Talk
import java.io.File
import java.util.Locale
import java.util.concurrent.ExecutorService

/**
 * Hold-to-talk with a sherpa-onnx model (Canary). The microphone is open only between [start] and [stop]; the sound
 * is collected in memory, recognized on this phone after the owner lets go, and then forgotten. Nothing is recorded to
 * storage and no sound leaves the phone. [onHeard] gets the words (empty when nothing was understood) on the main
 * thread.
 */
class SherpaTalk(
    private val files: SpeechModelFiles,
    private val worker: ExecutorService,
    private val onHeard: (String) -> Unit,
) : Talk {
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var holding = false

    // Only the worker thread touches these two.
    private var recognizer: OfflineRecognizer? = null
    private var loadedLanguage: String? = null

    override fun start() {
        if (holding) return
        holding = true
        val language = SpeechModels.languageFor(files.model, Locale.getDefault().language)
        // The model takes a moment to load, so it loads while the owner speaks.
        worker.execute { runCatching { load(language) } }
        Thread({ record(language) }, "Cosgrove microphone").start()
    }

    override fun stop() {
        holding = false
    }

    override fun close() {
        holding = false
        worker.execute { release() }
    }

    /** Collects the microphone until [stop] (or [MAX_SECONDS]), then hands the sound to the worker. */
    @SuppressLint("MissingPermission") // The activity checks RECORD_AUDIO before it calls start().
    private fun record(language: String) {
        val samples = FloatArray(SAMPLE_RATE * MAX_SECONDS)
        var size = 0
        val buffer = ShortArray(SAMPLE_RATE / FRAMES_PER_SECOND)
        val minimum =
            AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
        val record =
            runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minimum, buffer.size * 2 * 2),
                )
            }.getOrNull()
        if (record != null && record.state == AudioRecord.STATE_INITIALIZED) {
            size = collect(record, buffer, samples)
        }
        record?.release()
        holding = false
        val heard = samples.copyOf(size)
        worker.execute { finish(heard, language) }
    }

    private fun collect(
        record: AudioRecord,
        buffer: ShortArray,
        samples: FloatArray,
    ): Int {
        var size = 0
        try {
            record.startRecording()
            while (holding && size < samples.size) {
                val count = record.read(buffer, 0, minOf(buffer.size, samples.size - size))
                if (count <= 0) break
                for (i in 0 until count) samples[size++] = buffer[i] / PCM_SCALE
            }
        } finally {
            record.stop()
        }
        return size
    }

    private fun finish(
        heard: FloatArray,
        language: String,
    ) {
        val text = if (heard.size < MIN_SAMPLES) "" else decode(heard, language)
        main.post { onHeard(text) }
    }

    private fun decode(
        heard: FloatArray,
        language: String,
    ): String =
        runCatching {
            val engine = load(language)
            val stream = engine.createStream()
            try {
                stream.acceptWaveform(heard, SAMPLE_RATE)
                engine.decode(stream)
                engine.getResult(stream).text.trim()
            } finally {
                stream.release()
            }
        }.getOrDefault("")

    private fun load(language: String): OfflineRecognizer {
        val current = recognizer
        if (current != null && loadedLanguage == language) return current
        release()

        fun path(name: String) = File(files.dir, name).absolutePath
        val model =
            OfflineModelConfig(
                canary =
                    OfflineCanaryModelConfig(
                        encoder = path(SpeechModelFiles.ENCODER),
                        decoder = path(SpeechModelFiles.DECODER),
                        srcLang = language,
                        tgtLang = language,
                        usePnc = true,
                    ),
                tokens = path(SpeechModelFiles.TOKENS),
                numThreads = THREADS,
            )
        val config =
            OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = FEATURE_DIM),
                modelConfig = model,
            )
        return OfflineRecognizer(config = config).also {
            recognizer = it
            loadedLanguage = language
        }
    }

    private fun release() {
        recognizer?.release()
        recognizer = null
        loadedLanguage = null
    }

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val FRAMES_PER_SECOND = 20
        const val MAX_SECONDS = 60
        const val MIN_SAMPLES = SAMPLE_RATE / 4
        const val PCM_SCALE = 32768f
        const val THREADS = 4
        const val FEATURE_DIM = 128
    }
}
