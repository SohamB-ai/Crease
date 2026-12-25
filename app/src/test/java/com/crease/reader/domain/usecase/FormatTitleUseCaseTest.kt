package com.crease.reader.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTitleUseCaseTest {

    private val useCase = FormatTitleUseCase()

    @Test
    fun stripsPdfExtensionCaseInsensitively() {
        assertEquals("Vagabond Vol. 4", useCase("Vagabond_Vol._4.PDF"))
        assertEquals("Dune", useCase("Dune.pdf"))
    }

    @Test
    fun replacesDotSeparatorsWhilePreservingVolumeAbbreviations() {
        assertEquals("The Name of the Wind", useCase("The.Name.of.the.Wind.pdf"))
        assertEquals("Solo Leveling Ch. 1-12", useCase("Solo_Leveling_Ch._1-12.pdf"))
    }

    @Test
    fun normalizesWhitespaceAndTrailingSeparators() {
        assertEquals("Witch Hat Atelier Vol. 2", useCase("  Witch__Hat___Atelier  Vol. 2 - .pdf"))
    }

    @Test
    fun fallsBackToUntitledWhenBlank() {
        assertEquals("Untitled", useCase("   .pdf"))
        assertEquals("Untitled", useCase(""))
    }
}
