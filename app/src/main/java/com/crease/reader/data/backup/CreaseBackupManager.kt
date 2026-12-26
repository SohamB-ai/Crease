package com.crease.reader.data.backup

import android.content.Context
import android.net.Uri
import androidx.annotation.Keep
import com.crease.reader.data.local.db.BookCollectionCrossRef
import com.crease.reader.data.local.db.BookDao
import com.crease.reader.data.local.db.BookEntity
import com.crease.reader.data.local.db.BookmarkDao
import com.crease.reader.data.local.db.BookmarkEntity
import com.crease.reader.data.local.db.CollectionDao
import com.crease.reader.data.local.db.CollectionEntity
import com.crease.reader.data.local.db.ReadingSessionDao
import com.crease.reader.data.local.db.ReadingSessionEntity
import com.crease.reader.data.local.prefs.ReaderPreferencesDataStore
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.LibrarySortOrder
import com.crease.reader.domain.model.OrientationLock
import com.crease.reader.domain.model.PageTurnStyle
import com.crease.reader.domain.model.ReaderPreferences
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.domain.repository.ContinueReadingWidgetUpdater
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Checks whether a persisted SAF URI is currently readable on this device.
 */
fun interface LocalUriReadabilityChecker {
    fun isReadable(uriString: String): Boolean
}

@Singleton
class AndroidLocalUriReadabilityChecker @Inject constructor(
    @ApplicationContext private val context: Context
) : LocalUriReadabilityChecker {
    override fun isReadable(uriString: String): Boolean {
        if (uriString.isBlank()) return false
        return runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }
}

@Keep
@Serializable
data class CreaseBackupSnapshot(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val appVersion: String = "2.0.0",
    val preferences: BackupReaderPreferences = BackupReaderPreferences(),
    val books: List<BackupBook> = emptyList(),
    val bookmarks: List<BackupBookmark> = emptyList(),
    val readingSessions: List<BackupReadingSession> = emptyList(),
    val collections: List<BackupCollection> = emptyList(),
    val bookCollectionRefs: List<BackupBookCollectionRef> = emptyList()
)

@Keep
@Serializable
data class BackupReaderPreferences(
    val globalTheme: String = ReaderTheme.WARM_CREAM.name,
    val kelvinTemperature: Int = 5000,
    val autoSunsetWarmth: Boolean = false,
    val sunsetStartHour: Int = 20,
    val sunriseEndHour: Int = 6,
    val paperGrainOpacity: Float = 0.04f,
    val pageTurnStyle: String = PageTurnStyle.CURL.name,
    val pageTurnSoundEnabled: Boolean = true,
    val pageTurnSoundVolume: Float = 0.65f,
    val hapticsEnabled: Boolean = true,
    val volumeKeyNavigation: Boolean = true,
    val oneHandedRightTapNext: Boolean = false,
    val showBottomProgressLine: Boolean = true,
    val keepScreenOn: Boolean = true,
    val orientationLock: String = OrientationLock.SYSTEM.name,
    val autoDndSanctuary: Boolean = false,
    val splitMangaSpreads: Boolean = true,
    val epubFontSizeSp: Float = 18f,
    val epubLineSpacingMultiplier: Float = 1.45f,
    val librarySortOrder: String = LibrarySortOrder.RECENTLY_READ.name,
    val hasSeenGuide: Boolean = false,
    val appUiDarkMode: Boolean? = null
) {
    fun toDomain(): ReaderPreferences {
        val defaults = ReaderPreferences()
        return ReaderPreferences(
            globalTheme = ReaderTheme.entries.firstOrNull { it.name == globalTheme }
                ?: defaults.globalTheme,
            kelvinTemperature = kelvinTemperature.coerceIn(2700, 6500),
            autoSunsetWarmth = autoSunsetWarmth,
            sunsetStartHour = sunsetStartHour.coerceIn(0, 23),
            sunriseEndHour = sunriseEndHour.coerceIn(0, 23),
            paperGrainOpacity = if (paperGrainOpacity.isNaN()) defaults.paperGrainOpacity else paperGrainOpacity.coerceIn(0f, 0.08f),
            pageTurnStyle = PageTurnStyle.entries.firstOrNull { it.name == pageTurnStyle }
                ?: defaults.pageTurnStyle,
            pageTurnSoundEnabled = pageTurnSoundEnabled,
            pageTurnSoundVolume = if (pageTurnSoundVolume.isNaN()) defaults.pageTurnSoundVolume else pageTurnSoundVolume.coerceIn(0f, 1f),
            hapticsEnabled = hapticsEnabled,
            volumeKeyNavigation = volumeKeyNavigation,
            oneHandedRightTapNext = oneHandedRightTapNext,
            showBottomProgressLine = showBottomProgressLine,
            keepScreenOn = keepScreenOn,
            orientationLock = OrientationLock.entries.firstOrNull { it.name == orientationLock }
                ?: defaults.orientationLock,
            autoDndSanctuary = autoDndSanctuary,
            splitMangaSpreads = splitMangaSpreads,
            epubFontSizeSp = if (epubFontSizeSp.isNaN()) defaults.epubFontSizeSp else epubFontSizeSp.coerceIn(13f, 28f),
            epubLineSpacingMultiplier = if (epubLineSpacingMultiplier.isNaN()) defaults.epubLineSpacingMultiplier else epubLineSpacingMultiplier.coerceIn(1.15f, 2.0f),
            librarySortOrder = LibrarySortOrder.entries.firstOrNull { it.name == librarySortOrder }
                ?: defaults.librarySortOrder,
            hasSeenGuide = hasSeenGuide,
            appUiDarkMode = appUiDarkMode
        )
    }

    companion object {
        fun fromDomain(prefs: ReaderPreferences): BackupReaderPreferences = BackupReaderPreferences(
            globalTheme = prefs.globalTheme.name,
            kelvinTemperature = prefs.kelvinTemperature,
            autoSunsetWarmth = prefs.autoSunsetWarmth,
            sunsetStartHour = prefs.sunsetStartHour,
            sunriseEndHour = prefs.sunriseEndHour,
            paperGrainOpacity = prefs.paperGrainOpacity,
            pageTurnStyle = prefs.pageTurnStyle.name,
            pageTurnSoundEnabled = prefs.pageTurnSoundEnabled,
            pageTurnSoundVolume = prefs.pageTurnSoundVolume,
            hapticsEnabled = prefs.hapticsEnabled,
            volumeKeyNavigation = prefs.volumeKeyNavigation,
            oneHandedRightTapNext = prefs.oneHandedRightTapNext,
            showBottomProgressLine = prefs.showBottomProgressLine,
            keepScreenOn = prefs.keepScreenOn,
            orientationLock = prefs.orientationLock.name,
            autoDndSanctuary = prefs.autoDndSanctuary,
            splitMangaSpreads = prefs.splitMangaSpreads,
            epubFontSizeSp = prefs.epubFontSizeSp,
            epubLineSpacingMultiplier = prefs.epubLineSpacingMultiplier,
            librarySortOrder = prefs.librarySortOrder.name,
            hasSeenGuide = prefs.hasSeenGuide,
            appUiDarkMode = prefs.appUiDarkMode
        )
    }
}

@Keep
@Serializable
data class BackupBook(
    val id: String,
    val title: String,
    val author: String? = null,
    val uriString: String,
    val fileHash: String,
    val fileFormat: String = FileFormat.PDF.name,
    val readingMode: String = ReadingMode.BOOK.name,
    val totalPages: Int = 0,
    val currentPage: Int = 0,
    val verticalScrollOffset: Float = 0f,
    val isAutoCropEnabled: Boolean = true,
    val customThemeOverride: String? = null,
    val customKelvinOverride: Int? = null,
    val isFavorite: Boolean = false,
    val lastReadAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long
) {
    fun resolvedFormat(): FileFormat =
        FileFormat.entries.firstOrNull { it.name == fileFormat } ?: FileFormat.PDF

    fun resolvedMode(): ReadingMode =
        ReadingMode.entries.firstOrNull { it.name == readingMode } ?: ReadingMode.BOOK

    fun resolvedThemeOverride(): ReaderTheme? =
        customThemeOverride?.let { raw -> ReaderTheme.entries.firstOrNull { it.name == raw } }

    companion object {
        fun fromEntity(entity: BookEntity): BackupBook = BackupBook(
            id = entity.id,
            title = entity.title,
            author = entity.author,
            uriString = entity.uriString,
            fileHash = entity.fileHash,
            fileFormat = entity.fileFormat.name,
            readingMode = entity.readingMode.name,
            totalPages = entity.totalPages,
            currentPage = entity.currentPage,
            verticalScrollOffset = entity.verticalScrollOffset,
            isAutoCropEnabled = entity.isAutoCropEnabled,
            customThemeOverride = entity.customThemeOverride?.name,
            customKelvinOverride = entity.customKelvinOverride,
            isFavorite = entity.isFavorite,
            lastReadAt = entity.lastReadAt,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt
        )
    }
}

@Keep
@Serializable
data class BackupBookmark(
    val id: String,
    val bookId: String,
    val pageNumber: Int,
    val scrollOffset: Float = 0f,
    val label: String? = null,
    val isRibbon: Boolean = false,
    val createdAt: Long
) {
    companion object {
        fun fromEntity(entity: BookmarkEntity): BackupBookmark = BackupBookmark(
            id = entity.id,
            bookId = entity.bookId,
            pageNumber = entity.pageNumber,
            scrollOffset = entity.scrollOffset,
            label = entity.label,
            isRibbon = entity.isRibbon,
            createdAt = entity.createdAt
        )
    }
}

@Keep
@Serializable
data class BackupReadingSession(
    val id: String,
    val bookId: String,
    val startPage: Int,
    val endPage: Int,
    val durationSeconds: Int,
    val startedAt: Long
) {
    companion object {
        fun fromEntity(entity: ReadingSessionEntity): BackupReadingSession = BackupReadingSession(
            id = entity.id,
            bookId = entity.bookId,
            startPage = entity.startPage,
            endPage = entity.endPage,
            durationSeconds = entity.durationSeconds,
            startedAt = entity.startedAt
        )
    }
}

@Keep
@Serializable
data class BackupCollection(
    val id: String,
    val name: String,
    val colorHex: String? = null,
    val sortOrder: Int = 0,
    val createdAt: Long,
    val updatedAt: Long
) {
    companion object {
        fun fromEntity(entity: CollectionEntity): BackupCollection = BackupCollection(
            id = entity.id,
            name = entity.name,
            colorHex = entity.colorHex,
            sortOrder = entity.sortOrder,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt
        )
    }
}

@Keep
@Serializable
data class BackupBookCollectionRef(
    val bookId: String,
    val collectionId: String,
    val addedAt: Long
) {
    companion object {
        fun fromEntity(entity: BookCollectionCrossRef): BackupBookCollectionRef = BackupBookCollectionRef(
            bookId = entity.bookId,
            collectionId = entity.collectionId,
            addedAt = entity.addedAt
        )
    }
}

data class BackupExportSummary(
    val bookCount: Int,
    val bookmarkCount: Int,
    val collectionCount: Int
)

data class BackupRestoreSummary(
    val booksMerged: Int,
    val booksAdded: Int,
    val bookmarksRestored: Int,
    val collectionsRestored: Int
)

/**
 * Exports and restores Crease library metadata, reading progress, vertical scroll offsets,
 * bookmarks, collections, and [ReaderPreferences] as a single formatted JSON file via SAF.
 *
 * On restore, matches existing device books by `file_hash` and merges progress/overrides without
 * overwriting valid local SAF URIs.
 */
@Singleton
class CreaseBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bookDao: BookDao,
    private val bookmarkDao: BookmarkDao,
    private val readingSessionDao: ReadingSessionDao,
    private val collectionDao: CollectionDao,
    private val preferencesDataStore: ReaderPreferencesDataStore,
    private val uriReadabilityChecker: LocalUriReadabilityChecker,
    private val widgetUpdater: ContinueReadingWidgetUpdater
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportToUri(uri: Uri): Result<BackupExportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val (snapshot, jsonText) = buildSnapshotAndJson()
            val out = context.contentResolver.openOutputStream(uri, "wt")
                ?: context.contentResolver.openOutputStream(uri)
                ?: throw IOException("Unable to open backup destination URI")
            out.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write(jsonText)
            }
            BackupExportSummary(
                bookCount = snapshot.books.size,
                bookmarkCount = snapshot.bookmarks.size,
                collectionCount = snapshot.collections.size
            )
        }
    }

    suspend fun exportJsonString(): String = withContext(Dispatchers.IO) {
        buildSnapshotAndJson().second
    }

    suspend fun restoreFromUri(uri: Uri): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val rawJson = context.contentResolver.openInputStream(uri)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?: throw IOException("Unable to open backup file")
            restoreFromJsonString(rawJson)
        }
    }

    suspend fun restoreFromJsonString(rawJson: String): BackupRestoreSummary =
        withContext(Dispatchers.IO) {
            val snapshot = json.decodeFromString(CreaseBackupSnapshot.serializer(), rawJson)
            if (snapshot.schemaVersion < 1) {
                throw IllegalArgumentException("Unsupported backup schema version ${snapshot.schemaVersion}")
            }

            // 1. Restore preferences (preserve device-local SAF watched folder URIs)
            val restoredPrefs = snapshot.preferences.toDomain()
            preferencesDataStore.updatePreferences { existing ->
                restoredPrefs.copy(watchedFolderUris = existing.watchedFolderUris)
            }

            // 2. Merge books cleanly while protecting valid local SAF URIs on file_hash match
            val backupBookIdToTargetId = HashMap<String, String>(snapshot.books.size)
            var booksMerged = 0
            var booksAdded = 0

            for (backupBook in snapshot.books) {
                val existingByHash = if (backupBook.fileHash.isNotBlank()) {
                    bookDao.findByFileHash(backupBook.fileHash)
                } else {
                    null
                }
                val existing = existingByHash
                    ?: bookDao.findByUri(backupBook.uriString)
                    ?: bookDao.getBookById(backupBook.id)

                if (existing != null) {
                    backupBookIdToTargetId[backupBook.id] = existing.id
                    val existingUriValid = uriReadabilityChecker.isReadable(existing.uriString)
                    val backupUriValid = uriReadabilityChecker.isReadable(backupBook.uriString)
                    val preservedUri = if (existingUriValid || !backupUriValid) {
                        existing.uriString
                    } else {
                        backupBook.uriString
                    }

                    val existingLastRead = existing.lastReadAt ?: Long.MIN_VALUE
                    val backupLastRead = backupBook.lastReadAt ?: Long.MIN_VALUE
                    val applyBackupProgress = existing.lastReadAt == null || backupLastRead >= existingLastRead

                    val coverPath = existing.coverImagePath?.takeIf { File(it).exists() }
                    val merged = existing.copy(
                        title = backupBook.title.ifBlank { existing.title },
                        author = backupBook.author ?: existing.author,
                        uriString = preservedUri,
                        fileFormat = backupBook.resolvedFormat(),
                        readingMode = if (applyBackupProgress) backupBook.resolvedMode() else existing.readingMode,
                        totalPages = maxOf(existing.totalPages, backupBook.totalPages),
                        currentPage = if (applyBackupProgress) {
                            backupBook.currentPage.coerceAtLeast(0)
                        } else {
                            existing.currentPage
                        },
                        verticalScrollOffset = if (applyBackupProgress) {
                            backupBook.verticalScrollOffset.coerceIn(0f, 1f)
                        } else {
                            existing.verticalScrollOffset
                        },
                        coverImagePath = coverPath,
                        isAutoCropEnabled = backupBook.isAutoCropEnabled,
                        customThemeOverride = backupBook.resolvedThemeOverride() ?: existing.customThemeOverride,
                        customKelvinOverride = backupBook.customKelvinOverride ?: existing.customKelvinOverride,
                        isFavorite = existing.isFavorite || backupBook.isFavorite,
                        lastReadAt = maxNullableTimestamp(existing.lastReadAt, backupBook.lastReadAt),
                        updatedAt = maxOf(existing.updatedAt, backupBook.updatedAt)
                    )
                    bookDao.upsertBook(merged)
                    booksMerged++
                } else {
                    val newId = backupBook.id.ifBlank { UUID.randomUUID().toString() }
                    backupBookIdToTargetId[backupBook.id] = newId
                    bookDao.upsertBook(
                        BookEntity(
                            id = newId,
                            title = backupBook.title.ifBlank { "Untitled" },
                            author = backupBook.author,
                            uriString = backupBook.uriString,
                            fileHash = backupBook.fileHash,
                            fileFormat = backupBook.resolvedFormat(),
                            readingMode = backupBook.resolvedMode(),
                            totalPages = backupBook.totalPages.coerceAtLeast(0),
                            currentPage = backupBook.currentPage.coerceAtLeast(0),
                            verticalScrollOffset = backupBook.verticalScrollOffset.coerceIn(0f, 1f),
                            coverImagePath = null,
                            isAutoCropEnabled = backupBook.isAutoCropEnabled,
                            customThemeOverride = backupBook.resolvedThemeOverride(),
                            customKelvinOverride = backupBook.customKelvinOverride,
                            isFavorite = backupBook.isFavorite,
                            lastReadAt = backupBook.lastReadAt,
                            createdAt = backupBook.createdAt,
                            updatedAt = backupBook.updatedAt
                        )
                    )
                    booksAdded++
                }
            }

            // 3. Merge bookmarks & active ribbon per book
            var bookmarksRestored = 0
            for (bookmark in snapshot.bookmarks) {
                val targetBookId = backupBookIdToTargetId[bookmark.bookId]
                    ?: if (bookDao.getBookById(bookmark.bookId) != null) bookmark.bookId else continue
                val safePage = bookmark.pageNumber.coerceAtLeast(0)
                val safeOffset = bookmark.scrollOffset.coerceIn(0f, 1f)

                if (bookmark.isRibbon) {
                    val existingRibbon = bookmarkDao.getRibbonForBook(targetBookId)
                    if (existingRibbon == null || bookmark.createdAt >= existingRibbon.createdAt) {
                        bookmarkDao.deleteRibbonForBook(targetBookId)
                        bookmarkDao.deleteBookmarksForPage(targetBookId, safePage)
                        bookmarkDao.upsertBookmark(
                            BookmarkEntity(
                                id = bookmark.id.ifBlank { UUID.randomUUID().toString() },
                                bookId = targetBookId,
                                pageNumber = safePage,
                                scrollOffset = safeOffset,
                                label = bookmark.label,
                                isRibbon = true,
                                createdAt = bookmark.createdAt
                            )
                        )
                        bookmarksRestored++
                    }
                } else {
                    val existingOnPage = bookmarkDao.findBookmarkForPage(targetBookId, safePage)
                    if (existingOnPage == null) {
                        bookmarkDao.upsertBookmark(
                            BookmarkEntity(
                                id = bookmark.id.ifBlank { UUID.randomUUID().toString() },
                                bookId = targetBookId,
                                pageNumber = safePage,
                                scrollOffset = safeOffset,
                                label = bookmark.label,
                                isRibbon = false,
                                createdAt = bookmark.createdAt
                            )
                        )
                        bookmarksRestored++
                    }
                }
            }

            // 4. Merge reading sessions
            for (session in snapshot.readingSessions) {
                val targetBookId = backupBookIdToTargetId[session.bookId]
                    ?: if (bookDao.getBookById(session.bookId) != null) session.bookId else continue
                readingSessionDao.insertSession(
                    ReadingSessionEntity(
                        id = session.id.ifBlank { UUID.randomUUID().toString() },
                        bookId = targetBookId,
                        startPage = session.startPage.coerceAtLeast(0),
                        endPage = session.endPage.coerceAtLeast(0),
                        durationSeconds = session.durationSeconds.coerceAtLeast(0),
                        startedAt = session.startedAt
                    )
                )
            }

            // 5. Merge collections & cross-references
            val existingCollections = collectionDao.getAllCollectionsOnce()
            val backupCollectionIdToTargetId = HashMap<String, String>(snapshot.collections.size)
            var collectionsRestored = 0

            for (collection in snapshot.collections) {
                val existing = existingCollections.firstOrNull { it.id == collection.id }
                    ?: existingCollections.firstOrNull { it.name.equals(collection.name, ignoreCase = true) }

                if (existing != null) {
                    backupCollectionIdToTargetId[collection.id] = existing.id
                } else {
                    val targetId = collection.id.ifBlank { UUID.randomUUID().toString() }
                    backupCollectionIdToTargetId[collection.id] = targetId
                    collectionDao.upsertCollection(
                        CollectionEntity(
                            id = targetId,
                            name = collection.name.ifBlank { "Untitled Shelf" },
                            colorHex = collection.colorHex,
                            sortOrder = collection.sortOrder,
                            createdAt = collection.createdAt,
                            updatedAt = collection.updatedAt
                        )
                    )
                    collectionsRestored++
                }
            }

            for (ref in snapshot.bookCollectionRefs) {
                val targetBookId = backupBookIdToTargetId[ref.bookId]
                    ?: if (bookDao.getBookById(ref.bookId) != null) ref.bookId else continue
                val targetCollectionId = backupCollectionIdToTargetId[ref.collectionId]
                    ?: if (collectionDao.getCollectionById(ref.collectionId) != null) ref.collectionId else continue
                collectionDao.addBookToCollection(
                    BookCollectionCrossRef(
                        bookId = targetBookId,
                        collectionId = targetCollectionId,
                        addedAt = ref.addedAt
                    )
                )
            }

            widgetUpdater.notifyLibraryChanged()
            BackupRestoreSummary(
                booksMerged = booksMerged,
                booksAdded = booksAdded,
                bookmarksRestored = bookmarksRestored,
                collectionsRestored = collectionsRestored
            )
        }

    private suspend fun buildSnapshotAndJson(): Pair<CreaseBackupSnapshot, String> {
        val prefs = preferencesDataStore.preferences.first()
        val books = bookDao.getAllBooksOnce().map { BackupBook.fromEntity(it) }
        val bookmarks = bookmarkDao.getAllBookmarksOnce().map { BackupBookmark.fromEntity(it) }
        val sessions = readingSessionDao.getAllSessionsOnce().map { BackupReadingSession.fromEntity(it) }
        val collections = collectionDao.getAllCollectionsOnce().map { BackupCollection.fromEntity(it) }
        val refs = collectionDao.getAllCrossRefsOnce().map { BackupBookCollectionRef.fromEntity(it) }

        val snapshot = CreaseBackupSnapshot(
            schemaVersion = 1,
            exportedAtEpochMs = System.currentTimeMillis(),
            appVersion = "2.0.0",
            preferences = BackupReaderPreferences.fromDomain(prefs),
            books = books,
            bookmarks = bookmarks,
            readingSessions = sessions,
            collections = collections,
            bookCollectionRefs = refs
        )
        val encoded = json.encodeToString(CreaseBackupSnapshot.serializer(), snapshot)
        return snapshot to encoded
    }

    private fun maxNullableTimestamp(a: Long?, b: Long?): Long? = when {
        a == null -> b
        b == null -> a
        else -> maxOf(a, b)
    }
}
