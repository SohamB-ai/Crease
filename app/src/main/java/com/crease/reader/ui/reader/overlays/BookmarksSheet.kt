package com.crease.reader.ui.reader.overlays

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.crease.reader.domain.model.Bookmark
import com.crease.reader.ui.theme.CreaseColorTokens
import com.crease.reader.ui.theme.CreaseTheme
import com.crease.reader.ui.theme.TactileSurface
import com.crease.reader.ui.theme.tactileOffsetShadow
import kotlin.math.roundToInt

/**
 * Stitch-styled Bookmarks Sheet showing the active crimson ribbon and all saved bookmarks
 * for the active book, with 1-tap jump and deletion.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksSheet(
    bookmarks: List<Bookmark>,
    currentPage: Int,
    pageCount: Int,
    isCurrentPageBookmarked: Boolean,
    isCurrentPageRibbon: Boolean,
    onDismiss: () -> Unit,
    onJumpToBookmark: (Bookmark) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onToggleCurrentPageBookmark: () -> Unit,
    onToggleCurrentPageRibbon: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sortedBookmarks = bookmarks.sortedWith(
        compareByDescending<Bookmark> { it.isRibbon }.thenBy { it.pageNumber }
    )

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Bookmarks",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = CircleShape,
                        color = CreaseTheme.colors.warmHighlight,
                        border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk)
                    ) {
                        Text(
                            text = "${bookmarks.size}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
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
                            contentDescription = "Close bookmarks",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Quick actions for current page
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onToggleCurrentPageBookmark,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCurrentPageBookmarked) {
                            CreaseTheme.colors.paperElevated
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = if (isCurrentPageBookmarked) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .tactileOffsetShadow(
                            shadowColor = CreaseTheme.colors.tactileInk,
                            cornerRadius = 24.dp,
                            offset = 2.dp
                        )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isCurrentPageBookmarked) {
                            "Remove Page ${currentPage + 1}"
                        } else {
                            "Bookmark Page ${currentPage + 1}"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onToggleCurrentPageRibbon,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isCurrentPageRibbon) {
                            CreaseColorTokens.RibbonRed
                        } else {
                            CreaseTheme.colors.paperElevated
                        },
                        contentColor = if (isCurrentPageRibbon) {
                            Color.White
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = if (isCurrentPageRibbon) "Drop Ribbon ✓" else "Move Ribbon",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }

            if (sortedBookmarks.isEmpty()) {
                TactileSurface(
                    containerColor = CreaseTheme.colors.paperElevated,
                    shape = RoundedCornerShape(20.dp),
                    cornerRadius = 20.dp,
                    shadowOffset = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkBorder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "No bookmarks yet",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Pull down from the top-right corner of any page to drop a crimson ribbon, or tap the bookmark button above.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = sortedBookmarks,
                        key = { it.id }
                    ) { bookmark ->
                        BookmarkListItem(
                            bookmark = bookmark,
                            pageCount = pageCount,
                            isCurrentPage = bookmark.pageNumber == currentPage,
                            onJump = { onJumpToBookmark(bookmark) },
                            onDelete = { onDeleteBookmark(bookmark.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarkListItem(
    bookmark: Bookmark,
    pageCount: Int,
    isCurrentPage: Boolean,
    onJump: () -> Unit,
    onDelete: () -> Unit
) {
    val percent = if (pageCount > 0) {
        (((bookmark.pageNumber + 1).toFloat() / pageCount.toFloat()) * 100f)
            .roundToInt()
            .coerceIn(0, 100)
    } else {
        0
    }
    val containerColor = when {
        bookmark.isRibbon -> CreaseTheme.colors.heroApricot
        isCurrentPage -> CreaseTheme.colors.bookFormat.container
        else -> CreaseTheme.colors.paperElevated
    }

    TactileSurface(
        containerColor = containerColor,
        shape = RoundedCornerShape(18.dp),
        cornerRadius = 18.dp,
        shadowOffset = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onJump)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (bookmark.isRibbon) {
                    CreaseColorTokens.RibbonRed
                } else {
                    CreaseTheme.colors.periwinkleFormat.container
                },
                border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                modifier = Modifier.size(36.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = null,
                        tint = if (bookmark.isRibbon) {
                            Color.White
                        } else {
                            CreaseTheme.colors.periwinkleFormat.onContainer
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Page ${bookmark.pageNumber + 1}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (bookmark.isRibbon) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = CreaseColorTokens.RibbonRed,
                            border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk)
                        ) {
                            Text(
                                text = "Ribbon",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (isCurrentPage) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = CreaseTheme.colors.manhwaFormat.container,
                            border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk)
                        ) {
                            Text(
                                text = "Here",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = CreaseTheme.colors.manhwaFormat.onContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Text(
                    text = buildString {
                        if (pageCount > 0) append("$percent% through book")
                        if (!bookmark.label.isNullOrBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append(bookmark.label)
                        }
                    }.ifBlank { "Tap to jump to page" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = CircleShape,
                color = CreaseTheme.colors.paperElevated,
                border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk),
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDelete)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete bookmark on page ${bookmark.pageNumber + 1}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}
