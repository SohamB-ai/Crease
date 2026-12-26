package com.crease.reader.domain.model

/**
 * Core domain representation of a local document on the bookshelf.
 */
data class Book(
    val id: String,
    val title: String,
    val author: String? = null,
    val uriString: String,
    val fileHash: String,
    val fileFormat: FileFormat = FileFormat.PDF,
    val readingMode: ReadingMode = ReadingMode.BOOK,
    val totalPages: Int = 0,
    val currentPage: Int = 0,
    val verticalScrollOffset: Float = 0f,
    val coverImagePath: String? = null,
    val isAutoCropEnabled: Boolean = true,
    val customThemeOverride: ReaderTheme? = null,
    val customKelvinOverride: Int? = null,
    val isFavorite: Boolean = false,
    val lastReadAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long
) {
    val progressFraction: Float
        get() = when {
            totalPages <= 0 -> 0f
            totalPages == 1 -> if (currentPage >= 0 && lastReadAt != null) 1f else 0f
            else -> (currentPage.toFloat() / (totalPages - 1).toFloat()).coerceIn(0f, 1f)
        }

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)
}

/**
 * Bookmark or tactile ribbon anchor for a specific page/scroll position.
 */
data class Bookmark(
    val id: String,
    val bookId: String,
    val pageNumber: Int,
    val scrollOffset: Float = 0f,
    val label: String? = null,
    val isRibbon: Boolean = false,
    val createdAt: Long
)

/**
 * Recorded reading session powering time-left estimates and reading stats.
 */
data class ReadingSession(
    val id: String,
    val bookId: String,
    val startPage: Int,
    val endPage: Int,
    val durationSeconds: Int,
    val startedAt: Long
)

/**
 * User-defined shelf collection for grouping books (used in Phase 10 UI).
 */
data class BookCollection(
    val id: String,
    val name: String,
    val colorHex: String? = null,
    val sortOrder: Int = 0,
    val createdAt: Long,
    val updatedAt: Long
)

/**
 * Global reader preferences persisted in DataStore (`crease_reader_prefs`).
 */
data class ReaderPreferences(
    val globalTheme: ReaderTheme = ReaderTheme.WARM_CREAM,
    val kelvinTemperature: Int = 5000,
    val autoSunsetWarmth: Boolean = false,
    val sunsetStartHour: Int = 20,
    val sunriseEndHour: Int = 6,
    val paperGrainOpacity: Float = 0.04f,
    val pageTurnStyle: PageTurnStyle = PageTurnStyle.CURL,
    val pageTurnSoundEnabled: Boolean = true,
    val pageTurnSoundVolume: Float = 0.65f,
    val hapticsEnabled: Boolean = true,
    val volumeKeyNavigation: Boolean = true,
    val oneHandedRightTapNext: Boolean = false,
    val showBottomProgressLine: Boolean = true,
    val keepScreenOn: Boolean = true,
    val orientationLock: OrientationLock = OrientationLock.SYSTEM,
    val autoDndSanctuary: Boolean = false,
    val splitMangaSpreads: Boolean = true,
    val epubFontSizeSp: Float = 18f,
    val epubLineSpacingMultiplier: Float = 1.45f,
    val librarySortOrder: LibrarySortOrder = LibrarySortOrder.RECENTLY_READ,
    val watchedFolderUris: Set<String> = emptySet(),
    val hasSeenGuide: Boolean = false,
    val appUiDarkMode: Boolean? = null
)

/**
 * Staged local document metadata awaiting user confirmation in the Import Sheet.
 */
data class ImportCandidate(
    val id: String,
    val uriString: String,
    val fileHash: String,
    val fileSizeBytes: Long,
    val suggestedTitle: String,
    val totalPages: Int,
    val coverImagePath: String?,
    val detectedMode: ReadingMode,
    val fileFormat: FileFormat = FileFormat.PDF,
    val author: String? = null,
    val isDuplicate: Boolean = false,
    val duplicateBookTitle: String? = null
)

/**
 * Result summary of a recursive folder or USB-C OTG drive import scan.
 */
data class FolderImportSummary(
    val scannedFiles: Int,
    val importedBooks: Int,
    val skippedDuplicates: Int,
    val failedFiles: Int
)
