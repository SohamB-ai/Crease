package com.crease.reader.ui.bookshelf

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.crease.reader.domain.model.Book
import com.crease.reader.domain.model.BookCollection
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.ui.theme.CreaseTheme
import com.crease.reader.ui.theme.TactileSurface
import com.crease.reader.ui.theme.tactileOffsetShadow
import java.io.File

/**
 * Stitch-styled Bookshelf book management sheet for changing reading mode, assigning shelves,
 * renaming title, or safely removing a book from the shelf (without modifying the source file).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookManagementSheet(
    book: Book,
    collections: List<BookCollection> = emptyList(),
    assignedCollectionIds: Set<String> = emptySet(),
    onToggleCollectionAssignment: (collectionId: String, assigned: Boolean) -> Unit = { _, _ -> },
    onCreateAndAssignCollection: (name: String) -> Unit = {},
    onDismiss: () -> Unit,
    onChangeMode: (ReadingMode) -> Unit,
    onRenameTitle: (String) -> Unit,
    onConfirmRemove: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editedTitle by remember(book.id) { mutableStateOf(book.title) }
    var showRemoveConfirmation by remember(book.id) { mutableStateOf(false) }
    var showQuickCreateShelf by remember(book.id) { mutableStateOf(false) }
    var quickShelfName by remember(book.id) { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val formatColors = CreaseTheme.colors.formatColors(book.readingMode)
                    TactileSurface(
                        containerColor = formatColors.container,
                        shape = RoundedCornerShape(10.dp),
                        cornerRadius = 10.dp,
                        shadowOffset = 2.dp,
                        modifier = Modifier.size(width = 44.dp, height = 62.dp)
                    ) {
                        if (book.coverImagePath != null) {
                            AsyncImage(
                                model = File(book.coverImagePath),
                                contentDescription = "${book.title} cover",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(9.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoStories,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!book.author.isNullOrBlank()) {
                            Text(
                                text = book.author,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${book.fileFormat.name} • ${book.totalPages} pages • Page ${book.currentPage + 1}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                TactileSurface(
                    containerColor = CreaseTheme.colors.paperElevated,
                    shape = CircleShape,
                    cornerRadius = 18.dp,
                    shadowOffset = 2.dp,
                    modifier = Modifier
                        .size(36.dp)
                        .clickable(onClick = onDismiss)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Change Reading Mode (for PDF & CBZ; EPUB is always reflowable Book)
            if (book.fileFormat != FileFormat.EPUB) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Reading Mode",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReadingMode.entries.forEach { mode ->
                            val selected = mode == book.readingMode
                            val formatColors = CreaseTheme.colors.formatColors(mode)
                            TactileSurface(
                                containerColor = if (selected) formatColors.container else CreaseTheme.colors.paperElevated,
                                shape = RoundedCornerShape(14.dp),
                                cornerRadius = 14.dp,
                                shadowOffset = if (selected) 3.dp else 1.5.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onChangeMode(mode) }
                            ) {
                                Text(
                                    text = when (mode) {
                                        ReadingMode.BOOK -> "Book · LTR"
                                        ReadingMode.MANGA -> "Manga · RTL"
                                        ReadingMode.MANHWA -> "Manhwa"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) formatColors.onContainer else MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Assign to Shelves / Collections
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Shelves",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    collections.forEach { shelf ->
                        val assigned = shelf.id in assignedCollectionIds
                        val dotColor = parseShelfColorOrDefault(
                            shelf.colorHex,
                            MaterialTheme.colorScheme.primary
                        )
                        TactileSurface(
                            containerColor = if (assigned) {
                                CreaseTheme.colors.heroApricot
                            } else {
                                CreaseTheme.colors.paperElevated
                            },
                            shape = RoundedCornerShape(999.dp),
                            cornerRadius = 20.dp,
                            shadowOffset = if (assigned) 2.5.dp else 1.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onToggleCollectionAssignment(shelf.id, !assigned) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (assigned) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = dotColor,
                                        border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk),
                                        modifier = Modifier.size(10.dp)
                                    ) {}
                                }
                                Text(
                                    text = shelf.name,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (assigned) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    TactileSurface(
                        containerColor = CreaseTheme.colors.paperElevated,
                        shape = RoundedCornerShape(999.dp),
                        cornerRadius = 20.dp,
                        shadowOffset = 1.5.dp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showQuickCreateShelf = !showQuickCreateShelf }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "New Shelf",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (showQuickCreateShelf) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = quickShelfName,
                            onValueChange = { quickShelfName = it },
                            placeholder = { Text("Shelf name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val trimmed = quickShelfName.trim()
                                if (trimmed.isNotEmpty()) {
                                    onCreateAndAssignCollection(trimmed)
                                    quickShelfName = ""
                                    showQuickCreateShelf = false
                                }
                            },
                            enabled = quickShelfName.trim().isNotEmpty(),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk)
                        ) {
                            Text("Add")
                        }
                    }
                }
            }

            // Rename Title
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Rename Title",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = editedTitle,
                        onValueChange = { editedTitle = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CreaseTheme.colors.paperElevated,
                            unfocusedContainerColor = CreaseTheme.colors.paperElevated,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = CreaseTheme.colors.tactileInk
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    val canSaveTitle = editedTitle.trim().isNotEmpty() && editedTitle.trim() != book.title
                    Button(
                        onClick = { onRenameTitle(editedTitle) },
                        enabled = canSaveTitle,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Remove from Shelf with confirmation
            if (!showRemoveConfirmation) {
                OutlinedButton(
                    onClick = { showRemoveConfirmation = true },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Remove from Shelf",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Remove \"${book.title}\" from shelf?",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "This removes library metadata, cached cover, and crop cache only. Your original ${book.fileFormat.name} file on device storage will not be deleted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showRemoveConfirmation = false },
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = CreaseTheme.colors.paperElevated,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = onConfirmRemove,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .tactileOffsetShadow(
                                        shadowColor = CreaseTheme.colors.tactileInk,
                                        cornerRadius = 24.dp,
                                        offset = 2.dp
                                    )
                            ) {
                                Text("Remove")
                            }
                        }
                    }
                }
            }
        }
    }
}
