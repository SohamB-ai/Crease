package com.crease.reader.data.local.storage

import com.crease.reader.domain.model.FileFormat
import com.crease.reader.engine.archive.ZipArchiveReader
import com.crease.reader.engine.cbz.CbzEntryFilterAndSorter
import java.io.InputStream

/**
 * Resolves supported Crease container formats (`PDF`, `CBZ`, `EPUB`) from MIME type,
 * filename extension, and archive/magic-byte fallback.
 */
object FileFormatDetector {

    val DOCUMENT_PICKER_MIME_TYPES = arrayOf(
        "application/pdf",
        "application/epub+zip",
        "application/vnd.comicbook+zip",
        "application/x-cbz",
        "application/zip",
        "application/octet-stream"
    )

    fun detectFromNameAndMime(
        displayName: String?,
        mimeType: String?
    ): FileFormat? {
        val ext = displayName
            ?.trim()
            ?.substringAfterLast('.', "")
            ?.lowercase()
            .orEmpty()

        when (ext) {
            "pdf" -> return FileFormat.PDF
            "cbz" -> return FileFormat.CBZ
            "epub" -> return FileFormat.EPUB
        }

        val mime = mimeType?.trim()?.lowercase().orEmpty()
        return when {
            mime == "application/pdf" -> FileFormat.PDF
            mime == "application/epub+zip" -> FileFormat.EPUB
            mime == "application/vnd.comicbook+zip" || mime == "application/x-cbz" -> FileFormat.CBZ
            else -> null
        }
    }

    fun isSupportedCandidateNameOrMime(
        displayName: String?,
        mimeType: String?
    ): Boolean = detectFromNameAndMime(displayName, mimeType) != null

    /**
     * Fallback inspector for generic `.zip` or extensionless SAF URIs.
     */
    fun detectFromArchiveEntries(reader: ZipArchiveReader): FileFormat? {
        if (reader.findEntry("META-INF/container.xml") != null ||
            reader.entries.any { !it.isDirectory && it.name.endsWith(".opf", ignoreCase = true) }
        ) {
            return FileFormat.EPUB
        }
        if (CbzEntryFilterAndSorter.filterAndSort(reader.entries).isNotEmpty()) {
            return FileFormat.CBZ
        }
        return null
    }

    fun hasPdfMagicHeader(stream: InputStream): Boolean {
        val header = ByteArray(5)
        val read = stream.read(header)
        if (read < 4) return false
        return header[0] == '%'.code.toByte() &&
            header[1] == 'P'.code.toByte() &&
            header[2] == 'D'.code.toByte() &&
            header[3] == 'F'.code.toByte()
    }
}
