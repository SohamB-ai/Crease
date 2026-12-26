package com.crease.reader.engine.archive

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.zip.Deflater
import java.util.zip.Inflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipArchiveReaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun ownedInflaterInputStreamEndsInflaterIdempotentlyOnClose() {
        val raw = "Crease offline reader zlib cleanup verification payload".repeat(8).toByteArray()
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(raw)
        deflater.finish()
        val compressed = ByteArray(raw.size * 2)
        val compressedLen = deflater.deflate(compressed)
        deflater.end()

        val trackingInflater = TrackingInflater(nowrap = true)
        val stream = ZipArchiveReader.OwnedInflaterInputStream(
            input = ByteArrayInputStream(compressed, 0, compressedLen),
            ownedInflater = trackingInflater
        )

        val decoded = stream.readBytes()
        assertArrayEquals(raw, decoded)

        stream.close()
        stream.close()
        assertEquals(1, trackingInflater.endCount)
    }

    @Test
    fun openClosesOwnedCloseablesWhenSeekFailsWithoutFallback() {
        val corruptFile = tempFolder.newFile("corrupt_no_fallback.cbz")
        corruptFile.writeBytes(byteArrayOf(1, 2, 3, 4))

        val fis = FileInputStream(corruptFile)
        val sentinel = TrackingCloseable()

        try {
            ZipArchiveReader.open(
                fileChannel = fis.channel,
                ownedCloseables = listOf(fis, sentinel),
                streamFallback = null
            )
            fail("Expected IOException for corrupt archive")
        } catch (_: IOException) {
            // expected
        }

        assertTrue(sentinel.closed)
    }

    @Test
    fun openClosesOwnedCloseablesWhenSequentialFallbackThrows() {
        val nonZipFile = tempFolder.newFile("bad_fallback.cbz")
        nonZipFile.writeBytes(byteArrayOf(9, 8, 7, 6))

        val fis = FileInputStream(nonZipFile)
        val sentinel = TrackingCloseable()
        val channel: FileChannel = fis.channel

        try {
            ZipArchiveReader.open(
                fileChannel = channel,
                ownedCloseables = listOf(fis, sentinel),
                streamFallback = { throw IOException("Simulated pipe failure") }
            )
            fail("Expected IOException when sequential fallback fails")
        } catch (_: IOException) {
            // expected
        }

        assertTrue(sentinel.closed)
    }

    @Test
    fun openReadsValidDeflatedArchiveAndClosesOwnedCloseablesOnReaderClose() {
        val zipFile = tempFolder.newFile("valid.cbz")
        val payload = "page_001_content".repeat(20).toByteArray()
        ZipOutputStream(zipFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("page_001.txt"))
            zos.write(payload)
            zos.closeEntry()
        }

        val fis = FileInputStream(zipFile)
        val sentinel = TrackingCloseable()
        val reader = ZipArchiveReader.open(
            fileChannel = fis.channel,
            ownedCloseables = listOf(fis, sentinel),
            streamFallback = null
        )

        reader.use {
            val entry = it.findEntry("page_001.txt")!!
            assertArrayEquals(payload, it.readEntryBytes(entry))
        }
        assertTrue(sentinel.closed)
    }

    private class TrackingInflater(nowrap: Boolean) : Inflater(nowrap) {
        var endCount = 0
        override fun end() {
            endCount++
            super.end()
        }
    }

    private class TrackingCloseable : Closeable {
        var closed = false
        override fun close() {
            closed = true
        }
    }
}
