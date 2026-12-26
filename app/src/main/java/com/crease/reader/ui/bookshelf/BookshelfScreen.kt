package com.crease.reader.ui.bookshelf

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.crease.reader.data.local.storage.FileFormatDetector
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.BookCollection
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.LibrarySortOrder
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.ui.theme.CreaseTheme
import com.crease.reader.ui.theme.TactileSurface
import com.crease.reader.ui.theme.tactileOffsetShadow
import java.io.File

/**
 * Bookshelf route host wired to BookshelfViewModel, SAF multi-format document picker
 * (`PDF`, `CBZ`, `EPUB`), and recursive Folder / USB-C OTG drive scanner.
 */
@Composable
fun BookshelfScreen(
    onOpenSettings: () -> Unit,
    onOpenBook: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BookshelfViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onDocumentsSelected(uris)
        }
    }

    val folderTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.onFolderTreeSelected(treeUri)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is BookshelfEffect.OpenBook -> onOpenBook(effect.bookId)
            }
        }
    }

    BookshelfContent(
        uiState = uiState,
        onOpenSettings = onOpenSettings,
        onOpenBook = onOpenBook,
        onLaunchDocumentPicker = {
            documentPickerLauncher.launch(FileFormatDetector.DOCUMENT_PICKER_MIME_TYPES)
        },
        onLaunchFolderImport = {
            folderTreeLauncher.launch(null)
        },
        onSyncWatchedFolders = viewModel::onSyncWatchedFolders,
        onSelectSortOrder = viewModel::onSelectSortOrder,
        onSelectFilter = viewModel::onSelectFilter,
        onSelectCollection = viewModel::onSelectCollection,
        onOpenManageShelves = viewModel::onOpenManageShelves,
        onDismissManageShelves = viewModel::onDismissManageShelves,
        onCreateCollection = viewModel::onCreateCollection,
        onRenameCollection = viewModel::onRenameCollection,
        onDeleteCollection = viewModel::onDeleteCollection,
        onSetBookInCollection = viewModel::onSetBookInCollection,
        onCreateAndAssignCollection = viewModel::onCreateAndAssignCollection,
        onToggleSearch = viewModel::onToggleSearch,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onConsumeMessage = viewModel::onConsumeMessage,
        onConfirmImport = viewModel::onConfirmCurrentImport,
        onSkipImport = viewModel::onSkipCurrentImport,
        onDismissAllImports = viewModel::onDismissAllPendingImports,
        onManageBook = viewModel::onOpenBookManagement,
        onDismissBookManagement = viewModel::onDismissBookManagement,
        onChangeBookMode = viewModel::onChangeBookMode,
        onRenameBook = viewModel::onRenameBook,
        onRemoveBook = viewModel::onRemoveBookFromShelf,
        modifier = modifier
    )
}

@Composable
internal fun BookshelfContent(
    uiState: BookshelfUiState,
    onOpenSettings: () -> Unit,
    onOpenBook: (String) -> Unit,
    onLaunchDocumentPicker: () -> Unit,
    onLaunchFolderImport: () -> Unit = {},
    onSyncWatchedFolders: () -> Unit = {},
    onSelectSortOrder: (LibrarySortOrder) -> Unit = {},
    onSelectFilter: (BookshelfFilter) -> Unit,
    onSelectCollection: (String) -> Unit = {},
    onOpenManageShelves: () -> Unit = {},
    onDismissManageShelves: () -> Unit = {},
    onCreateCollection: (String, String?) -> Unit = { _, _ -> },
    onRenameCollection: (String, String) -> Unit = { _, _ -> },
    onDeleteCollection: (String) -> Unit = {},
    onSetBookInCollection: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onCreateAndAssignCollection: (String, String) -> Unit = { _, _ -> },
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onConsumeMessage: () -> Unit,
    onConfirmImport: (String, ReadingMode, Boolean) -> Unit,
    onSkipImport: () -> Unit,
    onDismissAllImports: () -> Unit,
    onManageBook: (Book) -> Unit = {},
    onDismissBookManagement: () -> Unit = {},
    onChangeBookMode: (String, ReadingMode) -> Unit = { _, _ -> },
    onRenameBook: (String, String) -> Unit = { _, _ -> },
    onRemoveBook: (Book) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val isPopulated = uiState.allBooks.isNotEmpty()

    LaunchedEffect(uiState.userMessage) {
        val message = uiState.userMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        onConsumeMessage()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            CreaseMasthead(
                showSearchButton = isPopulated,
                showSyncFoldersButton = uiState.watchedFolderCount > 0,
                onImportFolderClick = onLaunchFolderImport,
                onSyncFoldersClick = onSyncWatchedFolders,
                onToggleSearch = onToggleSearch,
                onOpenSettings = onOpenSettings
            )
        },
        floatingActionButton = {
            if (isPopulated) {
                AddBookTactileFab(onClick = onLaunchDocumentPicker)
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!isPopulated) {
                EmptyBookshelfState(
                    onImportClick = onLaunchDocumentPicker,
                    onImportFolderClick = onLaunchFolderImport,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                PopulatedBookshelfContent(
                    uiState = uiState,
                    onOpenBook = onOpenBook,
                    onManageBook = onManageBook,
                    onSelectFilter = onSelectFilter,
                    onSelectSortOrder = onSelectSortOrder,
                    onSelectCollection = onSelectCollection,
                    onOpenManageShelves = onOpenManageShelves,
                    onSearchQueryChange = onSearchQueryChange,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (uiState.isImporting) {
                ImportingStatusBanner(
                    labelOverride = uiState.importingLabel,
                    completed = uiState.importCompletedCount,
                    total = uiState.importTotalCount,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                )
            }
        }
    }

    val pendingCandidate = uiState.currentImportCandidate
    if (pendingCandidate != null) {
        ImportConfirmationSheet(
            candidate = pendingCandidate,
            queuePosition = uiState.currentQueuePosition,
            queueTotal = uiState.initialQueueSize.coerceAtLeast(uiState.pendingQueue.size),
            onDismiss = onDismissAllImports,
            onSkip = onSkipImport,
            onConfirm = onConfirmImport
        )
    }

    val managedBook = uiState.managedBook
    if (managedBook != null) {
        BookManagementSheet(
            book = managedBook,
            collections = uiState.collections,
            assignedCollectionIds = uiState.collectionIdsForBook(managedBook.id),
            onToggleCollectionAssignment = { collectionId, assigned ->
                onSetBookInCollection(managedBook.id, collectionId, assigned)
            },
            onCreateAndAssignCollection = { name ->
                onCreateAndAssignCollection(managedBook.id, name)
            },
            onDismiss = onDismissBookManagement,
            onChangeMode = { mode -> onChangeBookMode(managedBook.id, mode) },
            onRenameTitle = { newTitle -> onRenameBook(managedBook.id, newTitle) },
            onConfirmRemove = { onRemoveBook(managedBook) }
        )
    }

    if (uiState.showManageShelvesSheet) {
        ManageShelvesSheet(
            collections = uiState.collections,
            bookCountForCollection = uiState::bookCountInCollection,
            onDismiss = onDismissManageShelves,
            onCreateShelf = onCreateCollection,
            onRenameShelf = onRenameCollection,
            onDeleteShelf = onDeleteCollection
        )
    }
}

@Composable
private fun CreaseMasthead(
    showSearchButton: Boolean,
    showSyncFoldersButton: Boolean,
    onImportFolderClick: () -> Unit,
    onSyncFoldersClick: () -> Unit,
    onToggleSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.statusBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TactileSurface(
                containerColor = CreaseTheme.colors.bookFormat.accent,
                shape = RoundedCornerShape(12.dp),
                cornerRadius = 12.dp,
                shadowOffset = 2.dp,
                modifier = Modifier.size(36.dp)
            ) {
                FoldedPageBrandGlyph(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(7.dp)
                )
            }

            Text(
                text = "Crease",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showSyncFoldersButton) {
                CircularHeaderIconButton(
                    icon = Icons.Outlined.Sync,
                    contentDescription = "Sync watched folders",
                    onClick = onSyncFoldersClick
                )
            }
            CircularHeaderIconButton(
                icon = Icons.Outlined.CreateNewFolder,
                contentDescription = "Import Folder / OTG Drive",
                onClick = onImportFolderClick
            )
            if (showSearchButton) {
                CircularHeaderIconButton(
                    icon = Icons.Outlined.Search,
                    contentDescription = "Search local library",
                    onClick = onToggleSearch
                )
            }
            CircularHeaderIconButton(
                icon = Icons.Outlined.Tune,
                contentDescription = "Reader settings",
                onClick = onOpenSettings
            )
        }
    }
}

@Composable
private fun CircularHeaderIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    TactileSurface(
        containerColor = CreaseTheme.colors.paperElevated,
        shape = CircleShape,
        cornerRadius = 20.dp,
        shadowOffset = 2.dp,
        modifier = Modifier
            .size(40.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PopulatedBookshelfContent(
    uiState: BookshelfUiState,
    onOpenBook: (String) -> Unit,
    onManageBook: (Book) -> Unit,
    onSelectFilter: (BookshelfFilter) -> Unit,
    onSelectSortOrder: (LibrarySortOrder) -> Unit,
    onSelectCollection: (String) -> Unit,
    onOpenManageShelves: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.imePadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 104.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (uiState.isSearchVisible) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    placeholder = { Text("Search your shelf…") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search",
                                modifier = Modifier.clickable { onSearchQueryChange("") }
                            )
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CreaseTheme.colors.paperElevated,
                        unfocusedContainerColor = CreaseTheme.colors.paperElevated,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = CreaseTheme.colors.tactileInk
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        val heroBook = uiState.continueReadingBook
        if (heroBook != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ContinueReadingHeroSection(
                    book = heroBook,
                    estimatedTimeLeft = uiState.continueReadingTimeLeft,
                    onKeepReading = { onOpenBook(heroBook.id) },
                    onLongPress = { onManageBook(heroBook) }
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterPillsRow(
                    totalCount = uiState.allBooks.size,
                    selectedFilter = uiState.selectedFilter,
                    isCollectionActive = uiState.selectedCollectionId != null,
                    onSelectFilter = onSelectFilter
                )

                ShelvesPillsRow(
                    collections = uiState.collections,
                    selectedCollectionId = uiState.selectedCollectionId,
                    bookCountForCollection = uiState::bookCountInCollection,
                    onSelectCollection = onSelectCollection,
                    onOpenManageShelves = onOpenManageShelves
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            val activeShelfName = uiState.selectedCollectionId?.let { id ->
                uiState.collections.firstOrNull { it.id == id }?.name
            }
            var sortMenuExpanded by remember { mutableStateOf(false) }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeShelfName ?: "Your Shelf",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${uiState.filteredBooks.size} ${if (uiState.filteredBooks.size == 1) "book" else "books"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box {
                    TactileSurface(
                        containerColor = CreaseTheme.colors.paperElevated,
                        shape = RoundedCornerShape(999.dp),
                        cornerRadius = 20.dp,
                        shadowOffset = 1.5.dp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { sortMenuExpanded = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Sort,
                                contentDescription = "Sort library",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = uiState.sortOrder.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                        containerColor = CreaseTheme.colors.paperElevated
                    ) {
                        LibrarySortOrder.entries.forEach { order ->
                            val isSelected = order == uiState.sortOrder
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = order.label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                },
                                leadingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    sortMenuExpanded = false
                                    onSelectSortOrder(order)
                                }
                            )
                        }
                    }
                }
            }
        }

        if (uiState.filteredBooks.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                TactileSurface(
                    containerColor = CreaseTheme.colors.paperElevated,
                    shape = RoundedCornerShape(20.dp),
                    cornerRadius = 20.dp,
                    shadowOffset = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (uiState.selectedCollectionId != null) {
                            "No books on this shelf yet. Long-press any book to add it here."
                        } else {
                            "No matching books in this filter."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                    )
                }
            }
        } else {
            items(
                items = uiState.filteredBooks,
                key = { it.id }
            ) { book ->
                ShelfBookCard(
                    book = book,
                    onClick = { onOpenBook(book.id) },
                    onManageClick = { onManageBook(book) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueReadingHeroSection(
    book: Book,
    estimatedTimeLeft: String?,
    onKeepReading: () -> Unit,
    onLongPress: () -> Unit
) {
    val formatColors = CreaseTheme.colors.formatColors(book.readingMode)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Continue Reading",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Offline ready",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        TactileSurface(
            containerColor = CreaseTheme.colors.heroApricot,
            shape = RoundedCornerShape(24.dp),
            cornerRadius = 24.dp,
            shadowOffset = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onKeepReading,
                    onLongClick = onLongPress
                )
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                // Subtle Folded Paper-Corner Accent
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(26.dp)
                        .background(
                            color = MaterialTheme.colorScheme.background,
                            shape = RoundedCornerShape(bottomStart = 8.dp)
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Tilted cover + dangling red ribbon bookmark
                    Box(modifier = Modifier.padding(top = 4.dp)) {
                        TactileSurface(
                            containerColor = CreaseTheme.colors.paperElevated,
                            shape = RoundedCornerShape(14.dp),
                            cornerRadius = 14.dp,
                            shadowOffset = 2.dp,
                            modifier = Modifier
                                .size(width = 96.dp, height = 142.dp)
                                .rotate(-2f)
                        ) {
                            BookCoverImage(
                                coverImagePath = book.coverImagePath,
                                contentDescription = "${book.title} cover",
                                fallbackColor = formatColors.container
                            )
                        }

                        // Red Ribbon Bookmark Tab
                        RibbonBookmarkTag(
                            ribbonColor = CreaseTheme.colors.ribbonRed,
                            inkColor = CreaseTheme.colors.tactileInk,
                            modifier = Modifier
                                .offset(x = 14.dp, y = (-6).dp)
                                .size(width = 14.dp, height = 24.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FormatBadgePill(mode = book.readingMode)
                            if (book.fileFormat != FileFormat.PDF) {
                                ContainerFormatPill(format = book.fileFormat)
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = book.title,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatProgressSubtitle(book, estimatedTimeLeft),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Chunky Progress Bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(11.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(CreaseTheme.colors.paperElevated)
                        ) {
                            val fillFraction = book.progressFraction
                            if (fillFraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fillFraction.coerceAtLeast(0.06f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(formatColors.accent)
                                )
                            }
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Transparent,
                                border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk)
                            ) {}
                        }

                        Button(
                            onClick = onKeepReading,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier.tactileOffsetShadow(
                                shadowColor = CreaseTheme.colors.tactileInk,
                                cornerRadius = 24.dp,
                                offset = 2.dp
                            )
                        ) {
                            Text(
                                text = "Keep Reading →",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterPillsRow(
    totalCount: Int,
    selectedFilter: BookshelfFilter,
    isCollectionActive: Boolean,
    onSelectFilter: (BookshelfFilter) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BookshelfFilter.entries.forEach { filter ->
            val selected = !isCollectionActive && filter == selectedFilter
            val bgColor = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                CreaseTheme.colors.paperElevated
            }
            val textColor = if (selected) {
                MaterialTheme.colorScheme.background
            } else {
                MaterialTheme.colorScheme.onSurface
            }
            val dotColor = when (filter) {
                BookshelfFilter.ALL -> null
                BookshelfFilter.BOOK -> CreaseTheme.colors.bookFormat.accent
                BookshelfFilter.MANGA -> CreaseTheme.colors.mangaFormat.accent
                BookshelfFilter.MANHWA -> CreaseTheme.colors.manhwaFormat.accent
            }

            TactileSurface(
                containerColor = bgColor,
                shape = RoundedCornerShape(999.dp),
                cornerRadius = 24.dp,
                shadowOffset = 2.dp,
                modifier = Modifier.clickable { onSelectFilter(filter) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (dotColor != null) {
                        Surface(
                            shape = CircleShape,
                            color = dotColor,
                            border = BorderStroke(1.2.dp, CreaseTheme.colors.tactileInk),
                            modifier = Modifier.size(10.dp)
                        ) {}
                    }
                    val label = if (filter == BookshelfFilter.ALL) "All ($totalCount)" else filter.label
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = textColor
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelvesPillsRow(
    collections: List<BookCollection>,
    selectedCollectionId: String?,
    bookCountForCollection: (String) -> Int,
    onSelectCollection: (String) -> Unit,
    onOpenManageShelves: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        collections.forEach { shelf ->
            val selected = shelf.id == selectedCollectionId
            val count = bookCountForCollection(shelf.id)
            val dotColor = parseShelfColorOrDefault(shelf.colorHex, MaterialTheme.colorScheme.primary)
            val bgColor = if (selected) {
                CreaseTheme.colors.heroApricot
            } else {
                CreaseTheme.colors.paperElevated
            }

            TactileSurface(
                containerColor = bgColor,
                shape = RoundedCornerShape(999.dp),
                cornerRadius = 24.dp,
                shadowOffset = if (selected) 2.5.dp else 1.5.dp,
                modifier = Modifier.combinedClickable(
                    onClick = { onSelectCollection(shelf.id) },
                    onLongClick = onOpenManageShelves
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = dotColor,
                        border = BorderStroke(1.2.dp, CreaseTheme.colors.tactileInk),
                        modifier = Modifier.size(9.dp)
                    ) {}
                    Text(
                        text = "${shelf.name} ($count)",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        TactileSurface(
            containerColor = CreaseTheme.colors.paperElevated,
            shape = RoundedCornerShape(999.dp),
            cornerRadius = 24.dp,
            shadowOffset = 1.5.dp,
            modifier = Modifier.clickable(onClick = onOpenManageShelves)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bookmarks,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (collections.isEmpty()) "+ New Shelf" else "Shelves",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfBookCard(
    book: Book,
    onClick: () -> Unit,
    onManageClick: () -> Unit
) {
    val formatColors = CreaseTheme.colors.formatColors(book.readingMode)
    TactileSurface(
        containerColor = CreaseTheme.colors.paperElevated,
        shape = RoundedCornerShape(20.dp),
        cornerRadius = 20.dp,
        shadowOffset = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onManageClick
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(formatColors.container)
            ) {
                BookCoverImage(
                    coverImagePath = book.coverImagePath,
                    contentDescription = "${book.title} cover",
                    fallbackColor = formatColors.container
                )

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk)
                ) {}

                FormatBadgePill(
                    mode = book.readingMode,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )

                if (book.fileFormat != FileFormat.PDF) {
                    ContainerFormatPill(
                        format = book.fileFormat,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = CreaseTheme.colors.paperElevated.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onManageClick)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Manage ${book.title}",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${book.progressPercent}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (book.lastReadAt == null) "${book.totalPages}p" else "p. ${book.currentPage + 1}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(CreaseTheme.colors.progressTrack)
                ) {
                    if (book.progressFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(book.progressFraction.coerceAtLeast(0.06f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(formatColors.accent)
                        )
                    }
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk)
                    ) {}
                }
            }
        }
    }
}

@Composable
private fun BookCoverImage(
    coverImagePath: String?,
    contentDescription: String,
    fallbackColor: Color
) {
    if (coverImagePath != null) {
        AsyncImage(
            model = File(coverImagePath),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(fallbackColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoStories,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun FormatBadgePill(
    mode: ReadingMode,
    modifier: Modifier = Modifier
) {
    val formatColors = CreaseTheme.colors.formatColors(mode)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = formatColors.container,
        border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = formatColors.accent,
                border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk),
                modifier = Modifier.size(8.dp)
            ) {}
            Text(
                text = mode.name,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = formatColors.onContainer
            )
        }
    }
}

@Composable
private fun ContainerFormatPill(
    format: FileFormat,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = CreaseTheme.colors.paperElevated.copy(alpha = 0.94f),
        border = BorderStroke(1.2.dp, CreaseTheme.colors.tactileInk)
    ) {
        Text(
            text = format.name,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun AddBookTactileFab(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        modifier = Modifier.tactileOffsetShadow(
            shadowColor = CreaseTheme.colors.tactileInk,
            cornerRadius = 28.dp,
            offset = 3.dp
        )
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = null,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Add Book",
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun ImportingStatusBanner(
    labelOverride: String?,
    completed: Int,
    total: Int,
    modifier: Modifier = Modifier
) {
    TactileSurface(
        containerColor = CreaseTheme.colors.bookFormat.container,
        shape = RoundedCornerShape(999.dp),
        cornerRadius = 24.dp,
        shadowOffset = 2.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = CreaseTheme.colors.tactileInk
            )
            Text(
                text = when {
                    !labelOverride.isNullOrBlank() -> labelOverride
                    total > 1 -> "Extracting covers ($completed/$total)…"
                    else -> "Inspecting file & extracting cover…"
                },
                style = MaterialTheme.typography.labelMedium,
                color = CreaseTheme.colors.bookFormat.onContainer
            )
        }
    }
}

/**
 * Empty Bookshelf screen matching Stitch `04_empty_bookshelf`.
 */
@Composable
private fun EmptyBookshelfState(
    onImportClick: () -> Unit,
    onImportFolderClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        StackedBooksEmptyIllustration(
            modifier = Modifier.size(width = 250.dp, height = 210.dp)
        )

        Spacer(modifier = Modifier.height(20.dp))

        Column(
            modifier = Modifier.widthIn(max = 310.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Your shelf is waiting for a story.",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Drop in your PDF, CBZ, or EPUB books — novels, manga, or manhwa. Offline, warm on the eyes, and ready to flip.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        Button(
            onClick = onImportClick,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            modifier = Modifier.tactileOffsetShadow(
                shadowColor = CreaseTheme.colors.tactileInk,
                cornerRadius = 28.dp,
                offset = 3.dp
            )
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Import PDF, CBZ, or EPUB",
                style = MaterialTheme.typography.labelLarge
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = onImportFolderClick,
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = CreaseTheme.colors.paperElevated,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Import Folder / OTG Drive",
                style = MaterialTheme.typography.labelLarge
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            FeatureCueChip(label = "3 Reading Modes", mode = ReadingMode.MANGA)
            FeatureCueChip(label = "Blue-Light Safe", mode = ReadingMode.BOOK)
            FeatureCueChip(label = "100% Offline", mode = ReadingMode.MANHWA)
        }
    }
}

@Composable
private fun FeatureCueChip(
    label: String,
    mode: ReadingMode
) {
    val colors = CreaseTheme.colors.formatColors(mode)
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = colors.container,
        border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = colors.accent,
                border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk),
                modifier = Modifier.size(8.dp)
            ) {}
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onContainer,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FoldedPageBrandGlyph(modifier: Modifier = Modifier) {
    val ink = CreaseTheme.colors.tactileInk
    val paper = MaterialTheme.colorScheme.background
    val fold = MaterialTheme.colorScheme.primary

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val page = Path().apply {
            moveTo(w * 0.14f, h * 0.08f)
            lineTo(w * 0.62f, h * 0.08f)
            lineTo(w * 0.88f, h * 0.34f)
            lineTo(w * 0.88f, h * 0.92f)
            lineTo(w * 0.14f, h * 0.92f)
            close()
        }
        drawPath(page, color = paper)
        drawPath(page, color = ink, style = Stroke(width = 3.2f, join = StrokeJoin.Round))

        val corner = Path().apply {
            moveTo(w * 0.62f, h * 0.08f)
            lineTo(w * 0.62f, h * 0.34f)
            lineTo(w * 0.88f, h * 0.34f)
            close()
        }
        drawPath(corner, color = fold)
        drawPath(corner, color = ink, style = Stroke(width = 2.8f, join = StrokeJoin.Round))

        drawLine(
            color = ink,
            start = Offset(w * 0.30f, h * 0.54f),
            end = Offset(w * 0.72f, h * 0.54f),
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = ink,
            start = Offset(w * 0.30f, h * 0.72f),
            end = Offset(w * 0.58f, h * 0.72f),
            strokeWidth = 3f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun RibbonBookmarkTag(
    ribbonColor: Color,
    inkColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, h)
            lineTo(w * 0.5f, h * 0.78f)
            lineTo(0f, h)
            close()
        }
        drawPath(path, color = ribbonColor)
        drawPath(path, color = inkColor, style = Stroke(width = 2.4f, join = StrokeJoin.Round))
    }
}

@Composable
private fun StackedBooksEmptyIllustration(modifier: Modifier = Modifier) {
    val apricot = CreaseTheme.colors.heroApricot
    val ink = CreaseTheme.colors.tactileInk
    val manhwaAccent = CreaseTheme.colors.manhwaFormat.accent
    val manhwaBg = CreaseTheme.colors.manhwaFormat.container
    val mangaAccent = CreaseTheme.colors.mangaFormat.accent
    val mangaBg = CreaseTheme.colors.mangaFormat.container
    val bookAccent = CreaseTheme.colors.bookFormat.accent
    val bookBg = CreaseTheme.colors.bookFormat.container
    val pageWhite = CreaseTheme.colors.paperElevated
    val mutedInk = MaterialTheme.colorScheme.onSurfaceVariant
    val primary = MaterialTheme.colorScheme.primary

    Canvas(modifier = modifier) {
        val sx = size.width / 260f
        val sy = size.height / 220f

        // Apricot dashed backdrop blob
        drawOval(
            color = apricot,
            topLeft = Offset(26f * sx, 44f * sy),
            size = Size(208f * sx, 156f * sy)
        )
        drawOval(
            color = ink,
            topLeft = Offset(26f * sx, 44f * sy),
            size = Size(208f * sx, 156f * sy),
            style = Stroke(
                width = 2f * sx,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )
        )

        // Ground shadow
        drawOval(
            color = ink.copy(alpha = 0.14f),
            topLeft = Offset(44f * sx, 183f * sy),
            size = Size(172f * sx, 18f * sy)
        )

        // Bottom Book: Mint Manhwa Volume
        rotate(degrees = -2f, pivot = Offset(130f * sx, 168f * sy)) {
            drawRoundRect(
                color = manhwaAccent,
                topLeft = Offset(44f * sx, 152f * sy),
                size = Size(164f * sx, 32f * sy),
                cornerRadius = CornerRadius(12f, 12f)
            )
            drawRoundRect(
                color = ink,
                topLeft = Offset(44f * sx, 152f * sy),
                size = Size(164f * sx, 32f * sy),
                cornerRadius = CornerRadius(12f, 12f),
                style = Stroke(width = 2.4f * sx)
            )
            drawRoundRect(
                color = manhwaBg,
                topLeft = Offset(52f * sx, 158f * sy),
                size = Size(144f * sx, 20f * sy),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawLine(
                color = ink,
                start = Offset(68f * sx, 168f * sy),
                end = Offset(128f * sx, 168f * sy),
                strokeWidth = 2.4f * sx,
                cap = StrokeCap.Round
            )
        }

        // Middle Book: Berry Manga Volume
        rotate(degrees = 2.5f, pivot = Offset(130f * sx, 132f * sy)) {
            drawRoundRect(
                color = mangaAccent,
                topLeft = Offset(56f * sx, 116f * sy),
                size = Size(148f * sx, 32f * sy),
                cornerRadius = CornerRadius(12f, 12f)
            )
            drawRoundRect(
                color = ink,
                topLeft = Offset(56f * sx, 116f * sy),
                size = Size(148f * sx, 32f * sy),
                cornerRadius = CornerRadius(12f, 12f),
                style = Stroke(width = 2.4f * sx)
            )
            drawRoundRect(
                color = mangaBg,
                topLeft = Offset(64f * sx, 122f * sy),
                size = Size(24f * sx, 20f * sy),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawRoundRect(
                color = pageWhite,
                topLeft = Offset(96f * sx, 124f * sy),
                size = Size(96f * sx, 16f * sy),
                cornerRadius = CornerRadius(6f, 6f)
            )
        }

        // Top Book: Marigold Novel
        rotate(degrees = -3f, pivot = Offset(125f * sx, 96f * sy)) {
            drawRoundRect(
                color = bookAccent,
                topLeft = Offset(48f * sx, 80f * sy),
                size = Size(142f * sx, 32f * sy),
                cornerRadius = CornerRadius(12f, 12f)
            )
            drawRoundRect(
                color = ink,
                topLeft = Offset(48f * sx, 80f * sy),
                size = Size(142f * sx, 32f * sy),
                cornerRadius = CornerRadius(12f, 12f),
                style = Stroke(width = 2.4f * sx)
            )
            drawRoundRect(
                color = bookBg,
                topLeft = Offset(58f * sx, 86f * sy),
                size = Size(122f * sx, 20f * sy),
                cornerRadius = CornerRadius(6f, 6f)
            )
            drawCircle(
                color = primary,
                radius = 4.5f * sx,
                center = Offset(76f * sx, 96f * sy)
            )
            drawLine(
                color = ink,
                start = Offset(88f * sx, 96f * sy),
                end = Offset(154f * sx, 96f * sy),
                strokeWidth = 2.4f * sx,
                cap = StrokeCap.Round
            )
        }

        // Curled paper page on top
        rotate(degrees = 5f, pivot = Offset(125f * sx, 56f * sy)) {
            val pagePath = Path().apply {
                moveTo(88f * sx, 34f * sy)
                lineTo(142f * sx, 34f * sy)
                lineTo(162f * sx, 54f * sy)
                lineTo(162f * sx, 84f * sy)
                lineTo(88f * sx, 84f * sy)
                close()
            }
            drawPath(pagePath, color = pageWhite)
            drawPath(pagePath, color = ink, style = Stroke(width = 2.4f * sx, join = StrokeJoin.Round))

            val fold = Path().apply {
                moveTo(142f * sx, 34f * sy)
                lineTo(142f * sx, 54f * sy)
                lineTo(162f * sx, 54f * sy)
                close()
            }
            drawPath(fold, color = apricot)
            drawPath(fold, color = ink, style = Stroke(width = 2f * sx, join = StrokeJoin.Round))

            drawLine(
                color = ink,
                start = Offset(100f * sx, 56f * sy),
                end = Offset(132f * sx, 56f * sy),
                strokeWidth = 2.2f * sx,
                cap = StrokeCap.Round
            )
            drawLine(
                color = mutedInk,
                start = Offset(100f * sx, 68f * sy),
                end = Offset(148f * sx, 68f * sy),
                strokeWidth = 2.2f * sx,
                cap = StrokeCap.Round
            )
        }

        // Tangerine Bookmark Ribbon
        rotate(degrees = 8f, pivot = Offset(170f * sx, 68f * sy)) {
            val ribbon = Path().apply {
                moveTo(154f * sx, 42f * sy)
                lineTo(186f * sx, 42f * sy)
                lineTo(186f * sx, 94f * sy)
                lineTo(170f * sx, 83f * sy)
                lineTo(154f * sx, 94f * sy)
                close()
            }
            drawPath(ribbon, color = primary)
            drawPath(ribbon, color = ink, style = Stroke(width = 2.4f * sx, join = StrokeJoin.Round))
            drawCircle(color = ink, radius = 2.2f * sx, center = Offset(164.5f * sx, 60f * sy))
            drawCircle(color = ink, radius = 2.2f * sx, center = Offset(175.5f * sx, 60f * sy))
        }

        // Playful dots
        drawCircle(color = mangaAccent, radius = 5f * sx, center = Offset(212f * sx, 78f * sy))
        drawCircle(color = manhwaAccent, radius = 3.5f * sx, center = Offset(222f * sx, 112f * sy))
    }
}

private fun formatProgressSubtitle(book: Book, estimatedTimeLeft: String?): String {
    val base = if (book.lastReadAt == null && book.currentPage == 0) {
        "${book.totalPages} pages"
    } else {
        "Page ${book.currentPage + 1} of ${book.totalPages}"
    }
    return if (estimatedTimeLeft != null) {
        "$base • $estimatedTimeLeft"
    } else {
        "$base • Ready to start"
    }
}

@Preview(showBackground = true, name = "Empty Bookshelf")
@Composable
private fun EmptyBookshelfPreview() {
    CreaseTheme(darkTheme = false) {
        BookshelfContent(
            uiState = BookshelfUiState(),
            onOpenSettings = {},
            onOpenBook = {},
            onLaunchDocumentPicker = {},
            onSelectFilter = {},
            onToggleSearch = {},
            onSearchQueryChange = {},
            onConsumeMessage = {},
            onConfirmImport = { _, _, _ -> },
            onSkipImport = {},
            onDismissAllImports = {}
        )
    }
}

@Preview(showBackground = true, name = "Populated Bookshelf")
@Composable
private fun PopulatedBookshelfPreview() {
    val sampleBooks = listOf(
        Book(
            id = "1",
            title = "Vagabond Vol. 4",
            uriString = "content://sample/1",
            fileHash = "abc",
            readingMode = ReadingMode.MANGA,
            totalPages = 312,
            currentPage = 83,
            lastReadAt = 1_700_000_000_000L,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L
        ),
        Book(
            id = "2",
            title = "Before the Coffee Gets Cold",
            uriString = "content://sample/2",
            fileHash = "def",
            readingMode = ReadingMode.BOOK,
            totalPages = 224,
            currentPage = 141,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L
        ),
        Book(
            id = "3",
            title = "Omniscient Reader",
            uriString = "content://sample/3",
            fileHash = "ghi",
            readingMode = ReadingMode.MANHWA,
            totalPages = 190,
            currentPage = 78,
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L
        )
    )
    CreaseTheme(darkTheme = false) {
        BookshelfContent(
            uiState = BookshelfUiState(
                allBooks = sampleBooks,
                filteredBooks = sampleBooks,
                continueReadingBook = sampleBooks.first()
            ),
            onOpenSettings = {},
            onOpenBook = {},
            onLaunchDocumentPicker = {},
            onSelectFilter = {},
            onToggleSearch = {},
            onSearchQueryChange = {},
            onConsumeMessage = {},
            onConfirmImport = { _, _, _ -> },
            onSkipImport = {},
            onDismissAllImports = {}
        )
    }
}
