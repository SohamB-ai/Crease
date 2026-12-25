package com.crease.reader.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.ui.theme.CreaseTheme
import com.crease.reader.ui.theme.TactileSurface

/**
 * Reader screen wired to the Phase 3 [ReaderPlaceholderViewModel] verification hook.
 * Displays the rendered PDF page in a paper-toned viewport with temporary Prev/Next/Auto-Crop
 * controls prior to Phase 4 reading modes and Phase 5 HUD/theme shaders.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    bookId: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ReaderPlaceholderViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ReaderTopBar(
                title = uiState.book?.title ?: "Reader",
                readingMode = uiState.book?.readingMode,
                onNavigateBack = onNavigateBack
            )
        },
        bottomBar = {
            Phase3VerificationBar(
                uiState = uiState,
                onPreviousPage = viewModel::onPreviousPage,
                onNextPage = viewModel::onNextPage,
                onToggleAutoCrop = viewModel::onToggleAutoCrop
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .onSizeChanged { size ->
                    viewModel.onViewportWidthChanged(size.width)
                }
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                uiState.errorMessage != null -> {
                    ReaderErrorCard(
                        bookId = bookId,
                        message = uiState.errorMessage.orEmpty(),
                        canRetry = uiState.book != null,
                        onRetry = viewModel::onRetry,
                        onNavigateBack = onNavigateBack
                    )
                }

                uiState.renderedBitmap != null -> {
                    val bitmap = uiState.renderedBitmap!!
                    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, CreaseTheme.colors.subtleBorder),
                        shadowElevation = 2.dp
                    ) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = "Page ${uiState.currentPage + 1} of ${uiState.pageCount}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    if (uiState.isPageRendering) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp),
                            shape = CircleShape,
                            color = CreaseTheme.colors.paperElevated,
                            border = BorderStroke(1.dp, CreaseTheme.colors.subtleBorder)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                else -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp
                        )
                        Text(
                            text = if (uiState.isBookLoading) {
                                "Loading book…"
                            } else {
                                "Rendering page…"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderTopBar(
    title: String,
    readingMode: ReadingMode?,
    onNavigateBack: () -> Unit
) {
    Column {
        TopAppBar(
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (readingMode != null) {
                        ReadingModeBadge(mode = readingMode)
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back to Bookshelf"
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                titleContentColor = MaterialTheme.colorScheme.onBackground,
                navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
        HorizontalDivider(
            thickness = 1.dp,
            color = CreaseTheme.colors.subtleBorder
        )
    }
}

@Composable
private fun ReadingModeBadge(mode: ReadingMode) {
    val formatColors = CreaseTheme.colors.formatColors(mode)
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = formatColors.container,
        border = BorderStroke(1.25.dp, CreaseTheme.colors.tactileInk)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = formatColors.accent,
                border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk),
                modifier = Modifier.size(7.dp)
            ) {}
            Text(
                text = mode.name,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = formatColors.onContainer,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun Phase3VerificationBar(
    uiState: ReaderUiState,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    onToggleAutoCrop: () -> Unit
) {
    Surface(
        color = CreaseTheme.colors.paperElevated,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(
                thickness = 1.dp,
                color = CreaseTheme.colors.subtleBorder
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(
                        onClick = onPreviousPage,
                        enabled = uiState.canGoPrevious,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (uiState.canGoPrevious) {
                                CreaseTheme.colors.tactileInk
                            } else {
                                CreaseTheme.colors.subtleBorder
                            }
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.NavigateBefore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "Prev")
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val pageLabel = if (uiState.pageCount > 0) {
                            "Page ${uiState.currentPage + 1} / ${uiState.pageCount}"
                        } else {
                            "Page – / –"
                        }
                        Text(
                            text = pageLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val renderMs = uiState.lastRenderTimeMs
                        val activeBook = uiState.book
                        if (renderMs != null && activeBook != null) {
                            val configLabel = if (activeBook.readingMode == ReadingMode.MANHWA) {
                                "RGB_565"
                            } else {
                                "ARGB_8888"
                            }
                            Text(
                                text = "$renderMs ms • $configLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = CreaseTheme.colors.inkMuted
                            )
                        }
                    }

                    Button(
                        onClick = onNextPage,
                        enabled = uiState.canGoNext,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(text = "Next")
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.NavigateNext,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Phase 3 Verification",
                        style = MaterialTheme.typography.labelSmall,
                        color = CreaseTheme.colors.inkMuted
                    )

                    Surface(
                        onClick = onToggleAutoCrop,
                        enabled = uiState.canToggleAutoCrop,
                        shape = RoundedCornerShape(999.dp),
                        color = if (uiState.autoCropEnabled) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (!uiState.canToggleAutoCrop) {
                                CreaseTheme.colors.subtleBorder
                            } else if (uiState.autoCropEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                CreaseTheme.colors.tactileInk
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Crop,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (uiState.autoCropEnabled) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Text(
                                text = if (uiState.autoCropEnabled) "Auto-Crop: On" else "Auto-Crop: Off",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (uiState.autoCropEnabled) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderErrorCard(
    bookId: String,
    message: String,
    canRetry: Boolean,
    onRetry: () -> Unit,
    onNavigateBack: () -> Unit
) {
    TactileSurface(
        containerColor = CreaseTheme.colors.paperElevated,
        shape = RoundedCornerShape(20.dp),
        cornerRadius = 20.dp,
        shadowOffset = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = "Could not open document",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = message.ifBlank { "Book ID: $bookId" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onNavigateBack,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = "Back")
                }
                if (canRetry) {
                    Button(
                        onClick = onRetry,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Retry")
                    }
                }
            }
        }
    }
}
