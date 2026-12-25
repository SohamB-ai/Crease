package com.crease.reader.engine.cbz

import com.crease.reader.data.local.storage.FileFormatDetector
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.engine.archive.ZipArchiveReader
import com.crease.reader.engine.archive.ZipEntryMeta
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CbzDocumentEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun naturalSortingPlacesPage2BeforePage10AndHandlesNestedChapters() {
        val rawNames = listOf(
            "ch10/page_10.jpg",
            "ch2/page_10.jpg",
            "ch2/page_2.jpg",
            "ch2/page_1.jpg",
            "ch1/page_100.png",
            "ch1/page_20.png",
            "ch1/page_3.png"
        )
        val entries = rawNames.map { dummyEntry(it) }
        val sorted = CbzEntryFilterAndSorter.filterAndSort(entries).map { it.name }

        assertEquals(
            listOf(
                "ch1/page_3.png",
                "ch1/page_20.png",
                "ch1/page_100.png",
                "ch2/page_1.jpg",
                "ch2/page_2.jpg",
                "ch2/page_10.jpg",
                "ch10/page_10.jpg"
            ),
            sorted
        )
    }

    @Test
    fun ignoresMacOsMetadataHiddenFilesDirectoriesAndNonImages() {
        val entries = listOf(
            dummyEntry("__MACOSX/._page_1.jpg"),
            dummyEntry("__MACOSX/chapter1/page_2.jpg"),
            dummyEntry(".DS_Store"),
            dummyEntry("chapter1/.DS_Store"),
            dummyEntry("chapter1/._page_1.jpg"),
            dummyEntry("Thumbs.db"),
            dummyEntry("ComicInfo.xml"),
            dummyEntry("chapter1/"),
            dummyEntry(".hidden_folder/page_1.jpg"),
            dummyEntry("chapter1/page_2.webp"),
            dummyEntry("chapter1/page_10.jpg"),
            dummyEntry("chapter1/page_1.jpeg")
        )

        val filtered = CbzEntryFilterAndSorter.filterAndSort(entries).map { it.name }
        assertEquals(
            listOf(
                "chapter1/page_1.jpeg",
                "chapter1/page_2.webp",
                "chapter1/page_10.jpg"
            ),
            filtered
        )
    }

    @Test
    fun zipArchiveReaderReadsStoredAndDeflatedCbzEntriesWithoutExtractingToDisk() {
        val cbzFile = tempFolder.newFile("manga_vol1.cbz")
        val page1Bytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4, 5)
        val page2Bytes = ByteArray(1024) { (it % 97).toByte() }

        ZipOutputStream(cbzFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("__MACOSX/._page_1.jpg"))
            zos.write(byteArrayOf(0, 1))
            zos.closeEntry()

            val stored = ZipEntry("page_1.jpg").apply {
                method = ZipEntry.STORED
                size = page1Bytes.size.toLong()
                compressedSize = page1Bytes.size.toLong()
                crc = CRC32().apply { update(page1Bytes) }.value
            }
            zos.putNextEntry(stored)
            zos.write(page1Bytes)
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("page_10.jpg"))
            zos.write(page2Bytes)
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("page_2.png"))
            zos.write(page2Bytes)
            zos.closeEntry()
        }

        ZipArchiveReader.open(cbzFile).use { reader ->
            assertEquals(FileFormat.CBZ, FileFormatDetector.detectFromArchiveEntries(reader))
            val sorted = CbzEntryFilterAndSorter.filterAndSort(reader.entries)
            assertEquals(listOf("page_1.jpg", "page_2.png", "page_10.jpg"), sorted.map { it.name })

            val readPage1 = reader.readEntryBytes(sorted[0])
            val readPage2 = reader.readEntryBytes(sorted[1])
            assertArrayEquals(page1Bytes, readPage1)
            assertArrayEquals(page2Bytes, readPage2)
        }
    }

    @Test
    fun sampleSizeCalculatorDownsamplesLargePagesSafely() {
        assertEquals(1, CbzSampleSizeCalculator.calculateInSampleSize(1080, 1600, targetWidthPx = 1080))
        assertEquals(2, CbzSampleSizeCalculator.calculateInSampleSize(2400, 3400, targetWidthPx = 1080))
        assertEquals(4, CbzSampleSizeCalculator.calculateInSampleSize(4800, 6800, targetWidthPx = 1080))
        assertFalse(CbzEntryFilterAndSorter.isSupportedComicImagePath("chapter1/notes.txt"))
        assertTrue(CbzEntryFilterAndSorter.isSupportedComicImagePath("chapter1/002.WEBP"))
    }

    private fun dummyEntry(name: String): ZipEntryMeta = ZipEntryMeta(
        name = name,
        compressionMethod = 8,
        compressedSize = 100L,
        uncompressedSize = 200L,
        localHeaderOffset = 0L,
        flags = 0
    )
}
