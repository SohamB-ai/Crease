package com.crease.reader.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException

class PdfErrorMapperTest {

    @Test
    fun classifiesTypedPdfAccessExceptionsDirectly() {
        assertEquals(
            PdfOpenErrorKind.PASSWORD_PROTECTED,
            PdfErrorMapper.classify(
                PdfAccessException(PdfOpenErrorKind.PASSWORD_PROTECTED, "encrypted")
            )
        )
        assertEquals(
            PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
            PdfErrorMapper.classify(
                PdfAccessException(PdfOpenErrorKind.BROKEN_OR_MISSING_URI, "missing")
            )
        )
        assertEquals(
            PdfOpenErrorKind.CORRUPT_OR_EMPTY,
            PdfErrorMapper.classify(
                PdfAccessException(PdfOpenErrorKind.CORRUPT_OR_EMPTY, "corrupt")
            )
        )
    }

    @Test
    fun classifiesPlatformMissingPermissionAndDamagedExceptions() {
        assertEquals(
            PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
            PdfErrorMapper.classify(FileNotFoundException("gone"))
        )
        assertEquals(
            PdfOpenErrorKind.BROKEN_OR_MISSING_URI,
            PdfErrorMapper.classify(SecurityException("revoked"))
        )
        assertEquals(
            PdfOpenErrorKind.CORRUPT_OR_EMPTY,
            PdfErrorMapper.classify(IllegalArgumentException("bad pdf"))
        )
        assertEquals(
            PdfOpenErrorKind.CORRUPT_OR_EMPTY,
            PdfErrorMapper.classify(IOException("truncated"))
        )
    }

    @Test
    fun formatsUserFriendlyImportMessages() {
        val passwordMsg = PdfErrorMapper.importErrorMessage(
            PdfAccessException(PdfOpenErrorKind.PASSWORD_PROTECTED, "locked")
        )
        assertTrue(passwordMsg.contains("Password-protected", ignoreCase = true))

        val corruptMsg = PdfErrorMapper.importErrorMessage(IOException("bad header"))
        assertTrue(corruptMsg.contains("damaged", ignoreCase = true))
    }
}
