package com.crease.reader.engine.epub

import com.crease.reader.data.local.storage.FileFormatDetector
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.engine.archive.ZipArchiveReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubParserAndPaginatorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun parsesContainerOpfSpineOrderCoverAndXhtmlChapters() {
        val epubFile = tempFolder.newFile("sample_novel.epub")
        ZipOutputStream(epubFile.outputStream()).use { zos ->
            writeZipText(
                zos,
                "META-INF/container.xml",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent()
            )

            writeZipText(
                zos,
                "OEBPS/content.opf",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:title>The Paper Garden</dc:title>
                    <dc:creator>H. Murakami</dc:creator>
                  </metadata>
                  <manifest>
                    <item id="cover-img" href="images/cover.png" media-type="image/png" properties="cover-image"/>
                    <item id="ch2" href="text/chapter2.xhtml" media-type="application/xhtml+xml"/>
                    <item id="ch1" href="text/chapter1.xhtml" media-type="application/xhtml+xml"/>
                    <item id="colophon" href="text/colophon.xhtml" media-type="application/xhtml+xml"/>
                  </manifest>
                  <spine>
                    <itemref idref="ch1"/>
                    <itemref idref="ch2"/>
                    <itemref idref="colophon" linear="no"/>
                  </spine>
                </package>
                """.trimIndent()
            )

            writeZipText(
                zos,
                "OEBPS/text/chapter1.xhtml",
                """
                <html xmlns="http://www.w3.org/1999/xhtml">
                  <head><title>Ignored Head</title><style>body { color: black; }</style></head>
                  <body>
                    <h1>Chapter One &mdash; Dawn</h1>
                    <p>Morning light &ldquo;filtered&rdquo; through the shoji screen&#8230;</p>
                    <blockquote>Quiet words lingered in the room.</blockquote>
                    <hr/>
                    <p>Tea cooled beside the manuscript.</p>
                  </body>
                </html>
                """.trimIndent()
            )

            writeZipText(
                zos,
                "OEBPS/text/chapter2.xhtml",
                """
                <html xmlns="http://www.w3.org/1999/xhtml">
                  <body>
                    <h2>Chapter Two</h2>
                    <p>${"Sentence in chapter two. ".repeat(40)}</p>
                  </body>
                </html>
                """.trimIndent()
            )

            writeZipText(
                zos,
                "OEBPS/text/colophon.xhtml",
                "<html><body><p>Endnotes</p></body></html>"
            )

            zos.putNextEntry(ZipEntry("OEBPS/images/cover.png"))
            zos.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
            zos.closeEntry()
        }

        ZipArchiveReader.open(epubFile).use { reader ->
            assertEquals(FileFormat.EPUB, FileFormatDetector.detectFromArchiveEntries(reader))
            val parsed = EpubParser.parse(reader)

            assertEquals("The Paper Garden", parsed.title)
            assertEquals("H. Murakami", parsed.author)
            assertEquals("OEBPS/images/cover.png", parsed.coverEntryPath)

            // Non-linear colophon skipped; spine order ch1 -> ch2 respected regardless of manifest order
            assertEquals(2, parsed.chapters.size)
            assertEquals("Chapter One \u2014 Dawn", parsed.chapters[0].title)
            assertEquals("Chapter Two", parsed.chapters[1].title)

            val ch1Blocks = parsed.chapters[0].blocks
            assertTrue(ch1Blocks[0] is EpubBlock.Heading)
            assertEquals(
                "Morning light \u201Cfiltered\u201D through the shoji screen\u2026",
                (ch1Blocks[1] as EpubBlock.Paragraph).text
            )
            assertTrue((ch1Blocks[2] as EpubBlock.Paragraph).isQuote)
            assertEquals(EpubBlock.SceneBreak, ch1Blocks[3])

            // Larger font / spacing increases page count
            val compactPages = EpubTextPaginator.paginate(
                chapters = parsed.chapters,
                viewportWidthDp = 360f,
                viewportHeightDp = 640f,
                fontSizeSp = 15f,
                lineSpacingMultiplier = 1.25f
            )
            val largePages = EpubTextPaginator.paginate(
                chapters = parsed.chapters,
                viewportWidthDp = 360f,
                viewportHeightDp = 640f,
                fontSizeSp = 24f,
                lineSpacingMultiplier = 1.75f
            )
            assertTrue(compactPages.isNotEmpty())
            assertTrue(largePages.size > compactPages.size)
        }
    }

    @Test
    fun normalizesRelativeArchivePathsSafely() {
        assertEquals(
            "OEBPS/images/cover.jpg",
            EpubParser.normalizeArchivePath("OEBPS/text", "../images/cover.jpg#section1")
        )
        assertEquals(
            "content.opf",
            EpubParser.normalizeArchivePath("", "content.opf")
        )
    }

    private fun writeZipText(zos: ZipOutputStream, entryName: String, content: String) {
        zos.putNextEntry(ZipEntry(entryName))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }
}
