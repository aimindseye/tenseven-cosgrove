package io.github.aimindseye.tenseven.cosgrove.platform

import android.content.Context
import io.github.aimindseye.tenseven.cosgrove.core.Speech
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** The speech model in Cosgrove's own storage, outside backups: fetched on request, removable. */
class SpeechModelFiles(
    context: Context,
) {
    private val root = File(context.applicationContext.noBackupFilesDir, "speech")
    val dir = File(root, "en-us")
    private val marker = File(dir, READY)

    val ready: Boolean get() = marker.isFile

    /**
     * Downloads the model archive, checks its SHA-256 against [Speech.MODEL_SHA256] and only then unpacks it.
     * Blocking, so call it off the main thread. A mismatch deletes the download and returns false.
     */
    fun download(): Boolean {
        val partial = File(root, "en-us.part")
        val archive = File(root, "en-us.zip.part")
        partial.deleteRecursively()
        archive.delete()
        root.mkdirs()
        return try {
            fetch(archive)
            ZipInputStream(archive.inputStream().buffered()).use { zip -> unpack(zip, partial) }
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

    /** Saves the model archive to [archive] and throws unless its SHA-256 is [Speech.MODEL_SHA256]. */
    private fun fetch(archive: File) {
        val connection = URI(Speech.MODEL_URL).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = CONNECT_MS
            connection.readTimeout = READ_MS
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
            val digest = MessageDigest.getInstance("SHA-256")
            DigestInputStream(connection.inputStream, digest).use { input ->
                archive.outputStream().use { input.copyTo(it) }
            }
            if (!Speech.isModel(Speech.hex(digest.digest()))) throw IOException("checksum")
        } finally {
            connection.disconnect()
        }
    }

    fun remove() {
        root.deleteRecursively()
    }

    private fun unpack(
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

    private companion object {
        const val READY = ".ready"
        const val CONNECT_MS = 15_000
        const val READ_MS = 60_000
    }
}
