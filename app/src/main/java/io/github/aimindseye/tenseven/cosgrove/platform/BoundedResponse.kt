package io.github.aimindseye.tenseven.cosgrove.platform

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Read a complete HTTP entity, not the TLS connection's lifetime. */
object BoundedResponse {
    const val MAX_BYTES = 131_072
    private const val BUFFER_BYTES = 8_192

    fun read(
        stream: InputStream,
        declaredLength: Long,
    ): CallResult =
        if (declaredLength > MAX_BYTES) {
            CallResult.HttpError("Response too large")
        } else {
            readEntity(stream, declaredLength)
        }

    private fun readEntity(
        stream: InputStream,
        declaredLength: Long,
    ): CallResult {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_BYTES)
        val limit = if (declaredLength < 0) MAX_BYTES + 1 else declaredLength.toInt()
        while (output.size() < limit) {
            val count = stream.read(buffer, 0, minOf(buffer.size, limit - output.size()))
            if (count <= 0) break
            output.write(buffer, 0, count)
        }
        return when {
            output.size() > MAX_BYTES -> {
                CallResult.HttpError("Response too large")
            }

            declaredLength >= 0 && output.size().toLong() != declaredLength -> {
                CallResult.HttpError("Incomplete response")
            }

            else -> {
                CallResult.Ok(output.toString(Charsets.UTF_8.name()))
            }
        }
    }
}
