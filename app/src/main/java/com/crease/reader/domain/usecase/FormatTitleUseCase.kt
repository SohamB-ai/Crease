package com.crease.reader.domain.usecase

import javax.inject.Inject

/**
 * Cleans raw PDF filenames into readable editorial titles.
 */
class FormatTitleUseCase @Inject constructor() {

    operator fun invoke(rawFileName: String): String {
        val withoutExtension = rawFileName
            .trim()
            .replace(DOCUMENT_EXTENSION_REGEX, "")

        if (withoutExtension.isBlank()) return "Untitled"

        val underscoresReplaced = withoutExtension
            .replace('_', ' ')
            .let { text ->
                // Convert scene/release dot-separated names (e.g. "Dune.1965.Book") into spaces,
                // while preserving standard volume/chapter abbreviations (Vol. 4, Ch. 12, No. 3)
                // and numeric decimals.
                val dotCount = text.count { it == '.' }
                if (dotCount >= 2 || (!text.contains(' ') && dotCount == 1)) {
                    text.replace(SEPARATOR_DOT_REGEX, " ")
                } else {
                    text
                }
            }

        val normalized = underscoresReplaced
            .replace(MULTI_SPACE_REGEX, " ")
            .trim(' ', '-', '.', '|')

        return normalized.ifBlank { "Untitled" }
    }

    companion object {
        private val DOCUMENT_EXTENSION_REGEX = Regex("""\.(pdf|cbz|epub)$""", RegexOption.IGNORE_CASE)
        private val SEPARATOR_DOT_REGEX = Regex(
            """(?i)(?<!\bvol)(?<!\bch)(?<!\bno)(?<!\bpt)(?<!\bep)(?<!\bdr)(?<!\bmr)(?<!\bms)(?<!\bst)(?<!\d)\.(?!\d)"""
        )
        private val MULTI_SPACE_REGEX = Regex("""\s+""")
    }
}
