package com.crease.reader.data.local.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.crease.reader.domain.model.FileFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Metadata queried from an Android Storage Access Framework document URI.
 */
data class SafDocumentMetadata(
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String? = null
)

/**
 * Supported document discovered during a recursive folder or USB-C OTG tree scan.
 */
data class SafDiscoveredDocument(
    val uri: Uri,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val format: FileFormat
)

/**
 * Manages persisted SAF read permissions, tree scanning, and direct document access without
 * copying user documents into app-private storage.
 */
@Singleton
class SafPermissionManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val contentResolver: ContentResolver
        get() = context.contentResolver

    /**
     * Persists read URI permission across app kills and device reboots.
     */
    fun takePersistableReadPermission(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Some transient document providers do not support persistable grants;
            // the current session read grant still remains valid.
        }
    }

    /**
     * Queries display name, byte size, and MIME type from SAF.
     */
    fun queryMetadata(uri: Uri): SafDocumentMetadata {
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Untitled"
        var sizeBytes = -1L
        val mimeType = runCatching { contentResolver.getType(uri) }.getOrNull()

        contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                    displayName = cursor.getString(nameIdx)
                }
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        if (sizeBytes < 0L) {
            sizeBytes = openReadDescriptor(uri)?.use { pfd ->
                pfd.statSize.coerceAtLeast(0L)
            } ?: 0L
        }

        return SafDocumentMetadata(
            displayName = displayName,
            sizeBytes = sizeBytes,
            mimeType = mimeType
        )
    }

    /**
     * Persists read permission on [treeUri] and recursively enumerates supported `.pdf`, `.cbz`,
     * and `.epub` documents inside the folder or mounted USB-C OTG volume.
     */
    fun scanSupportedDocumentsInTree(treeUri: Uri): List<SafDiscoveredDocument> {
        takePersistableReadPermission(treeUri)
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return emptyList()

        val discovered = mutableListOf<SafDiscoveredDocument>()
        val queue = ArrayDeque<Pair<String, Int>>()
        val visitedDirs = HashSet<String>()
        queue.addLast(rootDocId to 0)
        visitedDirs.add(rootDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )

        while (queue.isNotEmpty()) {
            val (dirDocId, depth) = queue.removeFirst()
            if (depth > MAX_TREE_SCAN_DEPTH) continue

            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
            runCatching {
                contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                    while (cursor.moveToNext()) {
                        if (idIdx < 0 || cursor.isNull(idIdx)) continue
                        val docId = cursor.getString(idIdx) ?: continue
                        val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            cursor.getString(nameIdx)
                        } else {
                            docId.substringAfterLast('/')
                        }
                        if (name.startsWith(".") || name.equals("__MACOSX", ignoreCase = true)) {
                            continue
                        }
                        val mime = if (mimeIdx >= 0 && !cursor.isNull(mimeIdx)) {
                            cursor.getString(mimeIdx)
                        } else {
                            null
                        }

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (depth + 1 <= MAX_TREE_SCAN_DEPTH && visitedDirs.add(docId)) {
                                queue.addLast(docId to (depth + 1))
                            }
                            continue
                        }

                        val detected = FileFormatDetector.detectFromNameAndMime(name, mime) ?: continue
                        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            cursor.getLong(sizeIdx).coerceAtLeast(0L)
                        } else {
                            0L
                        }
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        discovered.add(
                            SafDiscoveredDocument(
                                uri = docUri,
                                displayName = name,
                                mimeType = mime,
                                sizeBytes = size,
                                format = detected
                            )
                        )
                    }
                }
            }
        }
        return discovered
    }

    fun openInputStream(uri: Uri): InputStream? = contentResolver.openInputStream(uri)

    fun openReadDescriptor(uri: Uri): ParcelFileDescriptor? =
        contentResolver.openFileDescriptor(uri, "r")

    companion object {
        private const val MAX_TREE_SCAN_DEPTH = 12
    }
}
