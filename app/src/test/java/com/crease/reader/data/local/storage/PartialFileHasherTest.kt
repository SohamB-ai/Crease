package com.crease.reader.data.local.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.ByteArrayInputStream

class PartialFileHasherTest {

    private val hasher = PartialFileHasher()

    @Test
    fun producesDeterministic64CharHexDigest() {
        val bytes = "hello crease".encodeToByteArray()
        val hash1 = hasher.computePartialSha256(ByteArrayInputStream(bytes), bytes.size.toLong())
        val hash2 = hasher.computePartialSha256(ByteArrayInputStream(bytes), bytes.size.toLong())

        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)
    }

    @Test
    fun distinguishesDifferentSizesEvenWhenHeaderMatches() {
        val header = ByteArray(1024) { 0x2A }
        val hashSmall = hasher.computePartialSha256(ByteArrayInputStream(header), 1024L)
        val hashLarge = hasher.computePartialSha256(ByteArrayInputStream(header), 2048L)

        assertNotEquals(hashSmall, hashLarge)
    }

    @Test
    fun hashesOnlyFirst64KbPlusTotalSize() {
        val size = PartialFileHasher.HEADER_SAMPLE_BYTES + 4096
        val first = ByteArray(size) { 0x11 }
        val second = ByteArray(size) { 0x11 }
        second[PartialFileHasher.HEADER_SAMPLE_BYTES + 100] = 0x7F

        val hash1 = hasher.computePartialSha256(ByteArrayInputStream(first), size.toLong())
        val hash2 = hasher.computePartialSha256(ByteArrayInputStream(second), size.toLong())
        assertEquals(hash1, hash2)

        val third = first.copyOf()
        third[100] = 0x7F
        val hash3 = hasher.computePartialSha256(ByteArrayInputStream(third), size.toLong())
        assertNotEquals(hash1, hash3)
    }
}
