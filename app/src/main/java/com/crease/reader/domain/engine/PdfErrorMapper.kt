package com.crease.reader.domain.engine

import java.io.FileNotFoundException
import java.io.IOException

/**
 * Categorized PDF open/import failure reasons so the UI can distinguish
 * broken SAF links from encrypted/password-protected or damaged PDFs.
 */
enum class PdfOpenErrorKind {
    BROKEN_OR_MISSING_URI,
    PASSWORD_PROTECTED,
    CORRUPT_OR_EMPTY
}

/**
 * Typed exception raised by [com.crease.reader.engine.pdf.PdfDocumentEngine] and
 * [com.crease.reader.data.local.storage.CoverCacheManager].
 */
class PdfAccessException(
    val kind: PdfOpenErrorKind,
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)

/**
 * Maps PDF open/import failures to categorized error kinds and user-friendly copy.
 */
object PdfErrorMapper {

    fun classify(throwable: Throwable): PdfOpenErrorKind {
        return when (throwable) {
            is PdfAccessException -> throwable.kind
            is FileNotFoundException -> PdfOpenErrorKind.BROKEN_OR_MISSING_URI
            is SecurityException -> PdfOpenErrorKind.BROKEN_OR_MISSING_URI
            is IllegalArgumentException -> PdfOpenErrorKind.CORRUPT_OR_EMPTY
            is IOException -> {
                val msg = throwable.message.orEmpty()
                if (msg.contains("password", ignoreCase = true) ||
                    msg.contains("encrypted", ignoreCase = true)
                ) {
                    PdfOpenErrorKind.PASSWORD_PROTECTED
                } else {
                    PdfOpenErrorKind.CORRUPT_OR_EMPTY
                }
            }
            else -> PdfOpenErrorKind.CORRUPT_OR_EMPTY
        }
    }

    fun importErrorMessage(throwable: Throwable): String {
        return when (classify(throwable)) {
            PdfOpenErrorKind.PASSWORD_PROTECTED ->
                "Password-protected PDFs aren't supported in v1 yet."
            PdfOpenErrorKind.CORRUPT_OR_EMPTY ->
                "Couldn't open this PDF — the file may be damaged."
            PdfOpenErrorKind.BROKEN_OR_MISSING_URI ->
                "Couldn't access this PDF. Please check permissions and try again."
        }
    }

    fun readerErrorMessage(kind: PdfOpenErrorKind): String {
        return when (kind) {
            PdfOpenErrorKind.BROKEN_OR_MISSING_URI ->
                "This PDF may have been moved, renamed, or deleted, or its file permission expired."
            PdfOpenErrorKind.PASSWORD_PROTECTED ->
                "Password-protected PDFs aren't supported in v1 yet."
            PdfOpenErrorKind.CORRUPT_OR_EMPTY ->
                "Couldn't open this PDF — the file appears damaged or has no readable pages."
        }
    }
}
