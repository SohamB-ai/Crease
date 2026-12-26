package com.crease.reader.domain.usecase

import android.net.Uri
import com.crease.reader.data.local.prefs.ReaderPreferencesDataStore
import com.crease.reader.domain.model.FolderImportSummary
import com.crease.reader.domain.repository.BookRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Aggregated result from syncing all persisted `OpenDocumentTree` watched folders.
 */
data class WatchedFolderSyncResult(
    val folderCount: Int,
    val accessibleFolders: Int,
    val summary: FolderImportSummary
)

/**
 * Scans all persisted `OpenDocumentTree` URIs via [BookRepository.importFolderTree],
 * importing newly added PDF/CBZ/EPUB files while skipping existing hashes.
 * Serialized behind a [Mutex] so launch auto-sync and manual sync never race.
 */
@Singleton
class SyncWatchedFoldersUseCase @Inject constructor(
    private val preferencesDataStore: ReaderPreferencesDataStore,
    private val bookRepository: BookRepository
) {
    private val syncMutex = Mutex()

    suspend operator fun invoke(
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): WatchedFolderSyncResult = syncMutex.withLock {
        val folderUris = preferencesDataStore.preferences.first().watchedFolderUris.toList()
        if (folderUris.isEmpty()) {
            return@withLock WatchedFolderSyncResult(
                folderCount = 0,
                accessibleFolders = 0,
                summary = FolderImportSummary(0, 0, 0, 0)
            )
        }

        var accessibleFolders = 0
        var scannedFiles = 0
        var importedBooks = 0
        var skippedDuplicates = 0
        var failedFiles = 0

        folderUris.forEach { rawUri ->
            val uri = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return@forEach
            val folderResult = bookRepository.importFolderTree(uri, onProgress)
            folderResult.onSuccess { summary ->
                accessibleFolders++
                scannedFiles += summary.scannedFiles
                importedBooks += summary.importedBooks
                skippedDuplicates += summary.skippedDuplicates
                failedFiles += summary.failedFiles
            }
        }

        WatchedFolderSyncResult(
            folderCount = folderUris.size,
            accessibleFolders = accessibleFolders,
            summary = FolderImportSummary(
                scannedFiles = scannedFiles,
                importedBooks = importedBooks,
                skippedDuplicates = skippedDuplicates,
                failedFiles = failedFiles
            )
        )
    }
}
