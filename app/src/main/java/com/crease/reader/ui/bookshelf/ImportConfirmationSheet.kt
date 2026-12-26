package com.crease.reader.ui.bookshelf

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.crease.reader.domain.model.ImportCandidate
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.ui.theme.CreaseTheme
import com.crease.reader.ui.theme.TactileSurface
import com.crease.reader.ui.theme.tactileOffsetShadow
import java.io.File
import java.util.Locale

/**
 * Tactile Import Confirmation Bottom Sheet matching Stitch `02_import_sheet`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportConfirmationSheet(
    candidate: ImportCandidate,
    queuePosition: Int,
    queueTotal: Int,
    onDismiss: () -> Unit,
    onSkip: () -> Unit,
    onConfirm: (finalTitle: String, selectedMode: ReadingMode, startReading: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editableTitle by remember(candidate.id) { mutableStateOf(candidate.suggestedTitle) }
    var selectedMode by remember(candidate.id) { mutableStateOf(candidate.detectedMode) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 48.dp, height = 6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f))
            )
        }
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
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    TactileSurface(
                        containerColor = CreaseTheme.colors.bookFormat.container,
                        shape = RoundedCornerShape(12.dp),
                        cornerRadius = 12.dp,
                        shadowOffset = 2.dp,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = CreaseTheme.colors.bookFormat.onContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column {
                        Text(
                            text = "Fresh off the press!",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (queueTotal > 1) {
                            Text(
                                text = "${candidate.fileFormat.name} $queuePosition of $queueTotal",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "${candidate.fileFormat.name} ready to add",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                TactileSurface(
                    containerColor = CreaseTheme.colors.paperElevated,
                    shape = CircleShape,
                    cornerRadius = 20.dp,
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
                            contentDescription = "Cancel PDF import",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Duplicate banner when partial SHA-256 matches an existing book
            if (candidate.isDuplicate) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = CreaseTheme.colors.bookFormat.container,
                    border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Already on shelf as \"${candidate.duplicateBookTitle ?: "existing book"}\". Saving updates it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CreaseTheme.colors.bookFormat.onContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (queueTotal > 1) {
                            TextButton(onClick = onSkip) {
                                Text(
                                    text = "Skip",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Imported PDF Preview Card
            TactileSurface(
                containerColor = CreaseTheme.colors.paperElevated,
                shape = RoundedCornerShape(20.dp),
                cornerRadius = 20.dp,
                shadowOffset = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val coverBg = CreaseTheme.colors.formatColors(selectedMode).container
                    TactileSurface(
                        containerColor = coverBg,
                        shape = RoundedCornerShape(12.dp),
                        cornerRadius = 12.dp,
                        shadowOffset = 2.dp,
                        modifier = Modifier.size(width = 76.dp, height = 108.dp)
                    ) {
                        if (candidate.coverImagePath != null) {
                            AsyncImage(
                                model = File(candidate.coverImagePath),
                                contentDescription = "Cover preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(11.dp))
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

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "BOOK TITLE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = editableTitle,
                            onValueChange = { editableTitle = it },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            textStyle = MaterialTheme.typography.labelLarge,
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.background,
                                unfocusedContainerColor = MaterialTheme.colorScheme.background,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = CreaseTheme.colors.tactileInk
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(
                            text = buildString {
                                append(candidate.fileFormat.name)
                                append(" • ")
                                append("${candidate.totalPages} pages")
                                append(" • ")
                                append(formatByteSize(candidate.fileSizeBytes))
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Smart Format Selector
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "How should we read this?",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FormatOptionTile(
                        mode = ReadingMode.BOOK,
                        title = "Book",
                        subtitle = "Left-to-Right",
                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                        selected = selectedMode == ReadingMode.BOOK,
                        isAutoDetected = candidate.detectedMode == ReadingMode.BOOK,
                        onClick = { selectedMode = ReadingMode.BOOK },
                        modifier = Modifier.weight(1f)
                    )
                    FormatOptionTile(
                        mode = ReadingMode.MANGA,
                        title = "Manga",
                        subtitle = "Right-to-Left",
                        icon = Icons.Outlined.AutoStories,
                        selected = selectedMode == ReadingMode.MANGA,
                        isAutoDetected = candidate.detectedMode == ReadingMode.MANGA,
                        onClick = { selectedMode = ReadingMode.MANGA },
                        modifier = Modifier.weight(1f)
                    )
                    FormatOptionTile(
                        mode = ReadingMode.MANHWA,
                        title = "Manhwa",
                        subtitle = "Vertical Scroll",
                        icon = Icons.Outlined.SwapVert,
                        selected = selectedMode == ReadingMode.MANHWA,
                        isAutoDetected = candidate.detectedMode == ReadingMode.MANHWA,
                        onClick = { selectedMode = ReadingMode.MANHWA },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Bottom Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { onConfirm(editableTitle, selectedMode, false) },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CreaseTheme.colors.paperElevated,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .tactileOffsetShadow(
                            shadowColor = CreaseTheme.colors.tactileInk,
                            cornerRadius = 28.dp,
                            offset = 2.dp
                        )
                ) {
                    Text(
                        text = if (queueTotal > 1 && queuePosition < queueTotal) "Save & Next" else "Save to Shelf",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = { onConfirm(editableTitle, selectedMode, true) },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .tactileOffsetShadow(
                            shadowColor = CreaseTheme.colors.tactileInk,
                            cornerRadius = 28.dp,
                            offset = 3.dp
                        )
                ) {
                    Text(
                        text = "Start Reading →",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FormatOptionTile(
    mode: ReadingMode,
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    isAutoDetected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val formatColors = CreaseTheme.colors.formatColors(mode)
    val cardColor = if (selected) formatColors.container else CreaseTheme.colors.paperElevated
    val iconBadgeColor = if (selected) formatColors.accent else formatColors.container

    Box(modifier = modifier) {
        TactileSurface(
            containerColor = cardColor,
            shape = RoundedCornerShape(16.dp),
            cornerRadius = 16.dp,
            shadowOffset = if (selected) 3.dp else 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = iconBadgeColor,
                    border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = formatColors.onContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) formatColors.onContainer else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selected) {
                        formatColors.onContainer.copy(alpha = 0.88f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isAutoDetected) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-11).dp),
                shape = RoundedCornerShape(999.dp),
                color = formatColors.accent,
                border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk)
            ) {
                Text(
                    text = "Auto-detected ✨",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = formatColors.onContainer,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

private fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "Unknown size"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb).replace(".0 MB", " MB")
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}
