package com.crease.reader.data.local.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Metadata queried from an Android Storage Access Framework document URI.
 */
data class SafDocumentMetadata(
    val displayName: String,
    val sizeBytes: Long
)

/**
 * Manages persisted SAF read permissions and direct document access without copying PDFs.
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
     * Queries display name and byte size from OpenableColumns.
     */
    fun queryMetadata(uri: Uri): SafDocumentMetadata {
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Untitled.pdf"
        var sizeBytes = -1L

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
            sizeBytes = sizeBytes
        )
    }

    fun openInputStream(uri: Uri): InputStream? = contentResolver.openInputStream(uri)

    fun openReadDescriptor(uri: Uri): ParcelFileDescriptor? =
        contentResolver.openFileDescriptor(uri, "r")
}
