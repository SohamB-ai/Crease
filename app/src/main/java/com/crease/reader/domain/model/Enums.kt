package com.crease.reader.domain.model

/**
 * Supported format-specific reading behaviors.
 */
enum class ReadingMode {
    BOOK,
    MANGA,
    MANHWA
}

/**
 * Supported local document container formats (PDF in v1; CBZ/EPUB in v2).
 */
enum class FileFormat {
    PDF,
    CBZ,
    EPUB
}

/**
 * Eye-comfort color filter presets for active reading.
 */
enum class ReaderTheme {
    ORIGINAL,
    WARM_CREAM,
    SOFT_SEPIA,
    MATTE_EINK,
    OLED_CHARCOAL
}
