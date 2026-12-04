package io.github.aimindseye.tenseven.cosgrove.platform

import android.content.Context
import io.github.aimindseye.tenseven.cosgrove.core.Speech
import io.github.aimindseye.tenseven.cosgrove.core.SpeechEngine
import io.github.aimindseye.tenseven.cosgrove.core.SpeechModel
import io.github.aimindseye.tenseven.cosgrove.core.SpeechModels
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** One speech model in Cosgrove's own storage, outside backups: fetched on request, removable. */
class SpeechModelFiles(
    context: Context,
    val model: SpeechModel,
) {
    private val root = File(context.applicationContext.noBackupFilesDir, "speech")
    val dir = File(root, model.folder)
    private val marker = File(dir, READY)

    val ready: Boolean get() = marker.isFile

    /**
     * Downloads the model archive, checks its SHA-256 (and size, when known) against the catalogue and only then
     * unpacks it. Blocking, so call it off the main thread. A mismatch deletes the download and returns false.
     */
    fun download(): Boolean {
        val partial = File(root, "${model.folder}.part")
        val archive = File(root, "${model.folder}.archive.part")
        partial.deleteRecursively()
        archive.delete()
        root.mkdirs()
        return try {
            fetch(archive)
            when (model.engine) {
                SpeechEngine.Vosk -> ZipInputStream(archive.inputStream().buffered()).use { unpackZip(it, partial) }
                SpeechEngine.Sherpa -> unpackTar(archive, partial)
            }
            dir.deleteRecursively()
            if (!partial.renameTo(dir)) throw IOException("rename")
            marker.writeText("")
            true
        } catch (_: IOException) {
            partial.deleteRecursively()
            false
        } finally {
            archive.delete()
        }
    }

    /** Saves the model archive to [archive] and throws unless it is the archive the catalogue expects. */
    private fun fetch(archive: File) {
        val connection = URI(model.url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = CONNECT_MS
            connection.readTimeout = READ_MS
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
            val digest = MessageDigest.getInstance("SHA-256")
            DigestInputStream(connection.inputStream, digest).use { input ->
                archive.outputStream().use { input.copyTo(it) }
            }
            val hash = Speech.hex(digest.digest())
            if (!SpeechModels.accepts(model, archive.length(), hash)) throw IOException("checksum")
        } finally {
            connection.disconnect()
        }
    }

    fun remove() {
        dir.deleteRecursively()
    }

    private fun unpackZip(
        zip: ZipInputStream,
        into: File,
    ) {
        generateSequence { zip.nextEntry }.forEach { entry ->
            val target = Speech.entryPath(entry.name)?.let { File(into, it) }
            when {
                target == null -> {
                    Unit
                }

                entry.isDirectory -> {
                    target.mkdirs()
                }

                else -> {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zip.copyTo(it) }
                }
            }
        }
    }

    /** Keeps only the sherpa-onnx model files by name, flat, so no path in the archive can leave the folder. */
    private fun unpackTar(
        archive: File,
        into: File,
    ) {
        into.mkdirs()
        TarArchiveInputStream(BZip2CompressorInputStream(archive.inputStream().buffered())).use { tar ->
            generateSequence { tar.nextEntry }.forEach { copyIfModelFile(tar, it, into) }
        }
        if (SHERPA_FILES.any { !File(into, it).isFile }) throw IOException("files")
    }

    private fun copyIfModelFile(
        tar: TarArchiveInputStream,
        entry: TarArchiveEntry,
        into: File,
    ) {
        // The file name written is our own constant, never text from the archive.
        val wanted = SHERPA_FILES.firstOrNull { it == entry.name.substringAfterLast('/') }
        if (!entry.isDirectory && wanted != null) {
            File(into, wanted).outputStream().use { tar.copyTo(it) }
        }
    }

    companion object {
        /** What a sherpa-onnx Canary archive needs, by file name. */
        const val ENCODER = "encoder.int8.onnx"
        const val DECODER = "decoder.int8.onnx"
        const val TOKENS = "tokens.txt"
        private val SHERPA_FILES = setOf(ENCODER, DECODER, TOKENS)
        private const val READY = ".ready"
        private const val CONNECT_MS = 15_000
        private const val READ_MS = 60_000
    }
}
