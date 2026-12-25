package com.crease.reader.data.local.storage

import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Computes a fast partial SHA-256 fingerprint from the first 64 KB of a file plus its total byte size.
 */
@Singleton
class PartialFileHasher @Inject constructor() {

    fun computePartialSha256(
        inputStream: InputStream,
        totalSizeBytes: Long
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        var remaining = HEADER_SAMPLE_BYTES

        while (remaining > 0) {
            val toRead = minOf(buffer.size, remaining)
            val bytesRead = inputStream.read(buffer, 0, toRead)
            if (bytesRead <= 0) break
            digest.update(buffer, 0, bytesRead)
            remaining -= bytesRead
        }

        val sizeBytes = ByteBuffer.allocate(java.lang.Long.BYTES)
            .putLong(totalSizeBytes.coerceAtLeast(0L))
            .array()
        digest.update(sizeBytes)

        return digest.digest().joinToString(separator = "") { byte ->
            "%02x".format(byte)
        }
    }

    companion object {
        const val HEADER_SAMPLE_BYTES = 64 * 1024
    }
}
