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

/**
 * Screen orientation lock preference while inside the Reader.
 */
enum class OrientationLock {
    SYSTEM,
    PORTRAIT,
    LANDSCAPE
}

/**
 * Page turn animation style used by paged reading modes (Book & Manga).
 */
enum class PageTurnStyle {
    CURL,
    SLIDE
}

/**
 * Library sort ordering options on the Bookshelf.
 */
enum class LibrarySortOrder(val label: String) {
    RECENTLY_READ("Recently Read"),
    TITLE_ASC("Title A–Z"),
    RECENTLY_ADDED("Recently Added")
}
