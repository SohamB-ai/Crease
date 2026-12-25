package com.crease.reader.ui.reader.overlays

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.ui.theme.CreaseColorTokens
import com.crease.reader.ui.theme.CreaseTheme
import com.crease.reader.ui.theme.FormatColorPair
import com.crease.reader.ui.theme.TactileSurface
import kotlin.math.roundToInt

/**
 * Floating tactile pill top bar for the minimal Reader HUD (`03_reader_hud`).
 */
@Composable
fun ReaderTopHudBar(
    title: String,
    isBookmarked: Boolean,
    onNavigateBack: () -> Unit,
    onToggleBookmark: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swallowInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        TactileSurface(
            containerColor = MaterialTheme.colorScheme.background,
            shape = CircleShape,
            cornerRadius = 32.dp,
            shadowOffset = 3.dp,
            borderWidth = 1.5.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = swallowInteraction,
                    indication = null,
                    onClick = {}
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TactileSurface(
                    containerColor = CreaseTheme.colors.paperElevated,
                    shape = CircleShape,
                    cornerRadius = 20.dp,
                    shadowOffset = 2.dp,
                    borderWidth = 1.5.dp,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .clickable(onClick = onNavigateBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Bookshelf",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Text(
                    text = title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                TactileSurface(
                    containerColor = if (isBookmarked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        CreaseTheme.colors.paperElevated
                    },
                    shape = CircleShape,
                    cornerRadius = 20.dp,
                    shadowOffset = 2.dp,
                    borderWidth = 1.5.dp,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .clickable(onClick = onToggleBookmark),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) {
                                Icons.Rounded.Bookmark
                            } else {
                                Icons.Rounded.BookmarkBorder
                            },
                            contentDescription = if (isBookmarked) {
                                "Remove bookmark"
                            } else {
                                "Bookmark page"
                            },
                            tint = if (isBookmarked) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Playful tactile bottom control sheet for the minimal Reader HUD (`03_reader_hud`).
 * Includes live page scrubber with floating Tangerine bubble, 5 Eye Comfort swatches,
 * and 2x2 quick-toggle pill chips.
 */
@Composable
fun ReaderBottomControlSheet(
    currentPage: Int,
    pageCount: Int,
    activeTheme: ReaderTheme,
    autoCropEnabled: Boolean,
    pageTurnSoundEnabled: Boolean,
    hapticsEnabled: Boolean,
    activeMode: ReadingMode,
    onScrubToPage: (Int) -> Unit,
    onSelectTheme: (ReaderTheme) -> Unit,
    onToggleAutoCrop: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleHaptics: () -> Unit,
    onCycleMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val swallowInteraction = remember { MutableInteractionSource() }
    val maxPageIndex = (pageCount - 1).coerceAtLeast(0)
    val clampedCurrentPage = if (pageCount <= 0) 0 else currentPage.coerceIn(0, maxPageIndex)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var scrubPage by remember { mutableIntStateOf(clampedCurrentPage) }
    var lastDispatchedPage by remember { mutableIntStateOf(clampedCurrentPage) }

    LaunchedEffect(clampedCurrentPage) {
        if (!isScrubbing) {
            scrubPage = clampedCurrentPage
            lastDispatchedPage = clampedCurrentPage
        }
    }

    val displayPage = if (isScrubbing) scrubPage else clampedCurrentPage
    val displayFraction = when {
        pageCount <= 0 -> 0f
        maxPageIndex == 0 -> 1f
        isScrubbing -> scrubFraction.coerceIn(0f, 1f)
        else -> (displayPage.toFloat() / maxPageIndex.toFloat()).coerceIn(0f, 1f)
    }
    val percent = if (pageCount <= 0) {
        0
    } else {
        (((displayPage + 1).toFloat() / pageCount.toFloat()) * 100f)
            .roundToInt()
            .coerceIn(0, 100)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        TactileSurface(
            containerColor = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(26.dp),
            cornerRadius = 26.dp,
            shadowOffset = 4.dp,
            borderWidth = 1.5.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = swallowInteraction,
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top section: Page label + chunky scrubber with floating Tangerine bubble
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val pageSummary = if (pageCount <= 0) {
                        "Page 0 of 0 • 0%"
                    } else {
                        "Page ${displayPage + 1} of $pageCount • $percent%"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pageSummary,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    TactilePageScrubber(
                        displayPage = displayPage,
                        pageCount = pageCount,
                        fraction = displayFraction,
                        onScrubFractionChange = { newFraction ->
                            if (pageCount <= 0) return@TactilePageScrubber
                            isScrubbing = true
                            scrubFraction = newFraction.coerceIn(0f, 1f)
                            val targetPage = if (maxPageIndex == 0) {
                                0
                            } else {
                                (scrubFraction * maxPageIndex).roundToInt().coerceIn(0, maxPageIndex)
                            }
                            scrubPage = targetPage
                            if (targetPage != lastDispatchedPage) {
                                lastDispatchedPage = targetPage
                                onScrubToPage(targetPage)
                            }
                        },
                        onScrubFinished = {
                            isScrubbing = false
                        }
                    )
                }

                // Middle section: 5 Eye Comfort tactile swatches
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Eye Comfort",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        EyeComfortSwatches.forEach { swatch ->
                            EyeComfortSwatchItem(
                                swatch = swatch,
                                selected = swatch.theme == activeTheme,
                                onClick = { onSelectTheme(swatch.theme) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Bottom 2x2 quick-toggle pill chips
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickTogglePillChip(
                            label = "Auto-Crop",
                            icon = Icons.Rounded.Crop,
                            active = autoCropEnabled,
                            colors = CreaseTheme.colors.manhwaFormat,
                            onClick = onToggleAutoCrop,
                            modifier = Modifier.weight(1f)
                        )
                        QuickTogglePillChip(
                            label = "Page Sound",
                            icon = if (pageTurnSoundEnabled) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            active = pageTurnSoundEnabled,
                            colors = CreaseTheme.colors.periwinkleFormat,
                            onClick = onToggleSound,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickTogglePillChip(
                            label = "Haptics",
                            icon = Icons.Rounded.Vibration,
                            active = hapticsEnabled,
                            colors = CreaseTheme.colors.bookFormat,
                            onClick = onToggleHaptics,
                            modifier = Modifier.weight(1f)
                        )
                        QuickTogglePillChip(
                            label = modeChipLabel(activeMode),
                            icon = modeChipIcon(activeMode),
                            active = true,
                            colors = CreaseTheme.colors.mangaFormat,
                            onClick = onCycleMode,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Always-visible 2.dp bottom progress hairline pinned to the reader canvas edge.
 * Uses muted warm-charcoal tones when [activeTheme] is [ReaderTheme.OLED_CHARCOAL].
 */
@Composable
fun ReaderProgressHairline(
    progressFraction: Float,
    activeTheme: ReaderTheme,
    modifier: Modifier = Modifier
) {
    val clampedProgress = progressFraction.coerceIn(0f, 1f)
    val isNight = activeTheme == ReaderTheme.OLED_CHARCOAL
    val trackColor = if (isNight) {
        Color(0xFF24211E)
    } else {
        CreaseTheme.colors.progressTrack.copy(alpha = 0.8f)
    }
    val fillColor = if (isNight) {
        Color(0xFF706052)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
    ) {
        drawRect(color = trackColor)
        if (clampedProgress > 0f) {
            drawRect(
                color = fillColor,
                topLeft = Offset.Zero,
                size = Size(width = size.width * clampedProgress, height = size.height)
            )
        }
    }
}

@Composable
private fun TactilePageScrubber(
    displayPage: Int,
    pageCount: Int,
    fraction: Float,
    onScrubFractionChange: (Float) -> Unit,
    onScrubFinished: () -> Unit
) {
    val density = LocalDensity.current
    val thumbDiameter = 26.dp
    val thumbRadiusPx = with(density) { (thumbDiameter / 2).toPx() }
    var bubbleWidthPx by remember { mutableIntStateOf(0) }

    val borderInk = CreaseTheme.colors.tactileInk
    val trackBg = CreaseTheme.colors.progressTrack
    val trackFill = MaterialTheme.colorScheme.primary
    val maxIndex = (pageCount - 1).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = displayPage.toFloat(),
                    range = 0f..maxIndex.toFloat(),
                    steps = (maxIndex - 1).coerceAtLeast(0)
                )
                setProgress { targetValue ->
                    if (maxIndex <= 0) {
                        false
                    } else {
                        val targetFraction = (targetValue / maxIndex.toFloat()).coerceIn(0f, 1f)
                        onScrubFractionChange(targetFraction)
                        onScrubFinished()
                        true
                    }
                }
            }
    ) {
        val totalWidthPx = constraints.maxWidth.toFloat()
        val usableWidthPx = (totalWidthPx - thumbRadiusPx * 2f).coerceAtLeast(1f)
        val thumbCenterX = thumbRadiusPx + fraction.coerceIn(0f, 1f) * usableWidthPx
        val maxBubbleOffset = (constraints.maxWidth - bubbleWidthPx).coerceAtLeast(0)
        val bubbleOffsetX = (thumbCenterX - bubbleWidthPx / 2f)
            .roundToInt()
            .coerceIn(0, maxBubbleOffset)

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Floating Tangerine page-number bubble tracking the thumb
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
            ) {
                TactileSurface(
                    containerColor = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                    cornerRadius = 15.dp,
                    shadowOffset = 2.dp,
                    borderWidth = 1.5.dp,
                    modifier = Modifier
                        .offset { IntOffset(x = bubbleOffsetX, y = 0) }
                        .defaultMinSize(minWidth = 36.dp)
                        .onSizeChanged { bubbleWidthPx = it.width }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (pageCount <= 0) "0" else "${displayPage + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1
                        )
                    }
                }
            }

            // Chunky tactile track + thumb
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
                    .pointerInput(pageCount) {
                        if (pageCount <= 1) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val downFraction = ((down.position.x - thumbRadiusPx) / usableWidthPx)
                                .coerceIn(0f, 1f)
                            onScrubFractionChange(downFraction)

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                if (change.positionChange() != Offset.Zero) {
                                    change.consume()
                                    val moveFraction =
                                        ((change.position.x - thumbRadiusPx) / usableWidthPx)
                                            .coerceIn(0f, 1f)
                                    onScrubFractionChange(moveFraction)
                                }
                            }
                            onScrubFinished()
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                // Track
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(trackBg)
                        .border(1.5.dp, borderInk, CircleShape)
                ) {
                    val fillFraction = (thumbCenterX / totalWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fillFraction)
                            .fillMaxHeight()
                            .background(trackFill)
                    )
                }

                // Chunky thumb
                TactileSurface(
                    containerColor = CreaseTheme.colors.paperElevated,
                    shape = CircleShape,
                    cornerRadius = 13.dp,
                    shadowOffset = 2.dp,
                    borderWidth = 1.5.dp,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (thumbCenterX - thumbRadiusPx).roundToInt(),
                                y = 0
                            )
                        }
                        .size(thumbDiameter)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
        }
    }
}

private data class EyeComfortSwatch(
    val theme: ReaderTheme,
    val label: String,
    val color: Color
)

private val EyeComfortSwatches = listOf(
    EyeComfortSwatch(ReaderTheme.ORIGINAL, "Paper", Color(0xFFFFFFFF)),
    EyeComfortSwatch(ReaderTheme.WARM_CREAM, "Warm Cream", Color(0xFFF4ECD8)),
    EyeComfortSwatch(ReaderTheme.SOFT_SEPIA, "Sepia", Color(0xFFEAD7B7)),
    EyeComfortSwatch(ReaderTheme.MATTE_EINK, "E-Ink", Color(0xFFECECE8)),
    EyeComfortSwatch(ReaderTheme.OLED_CHARCOAL, "Night", Color(0xFF141414))
)

@Composable
private fun EyeComfortSwatchItem(
    swatch: EyeComfortSwatch,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .then(
                    if (selected) {
                        Modifier.border(
                            width = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape
                        )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            TactileSurface(
                containerColor = swatch.color,
                shape = CircleShape,
                cornerRadius = 20.dp,
                shadowOffset = 2.dp,
                borderWidth = 1.5.dp,
                modifier = Modifier.size(40.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .clickable(onClick = onClick),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "${swatch.label} active",
                            tint = if (swatch.theme == ReaderTheme.OLED_CHARCOAL) {
                                Color(0xFFF4ECD8)
                            } else {
                                CreaseColorTokens.InkCharcoal
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Text(
            text = swatch.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 10.5.sp,
                lineHeight = 13.sp
            ),
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

@Composable
private fun QuickTogglePillChip(
    label: String,
    icon: ImageVector,
    active: Boolean,
    colors: FormatColorPair,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (active) colors.container else CreaseTheme.colors.paperElevated
    val badgeColor = if (active) colors.accent else CreaseTheme.colors.progressTrack
    val badgeIconTint = if (active) {
        if (colors.accent.luminance() > 0.35f) {
            CreaseColorTokens.InkCharcoal
        } else {
            Color.White
        }
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    TactileSurface(
        containerColor = containerColor,
        shape = CircleShape,
        cornerRadius = 24.dp,
        shadowOffset = if (active) 3.dp else 2.dp,
        borderWidth = 1.5.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = badgeColor,
                border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk),
                modifier = Modifier.size(26.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = badgeIconTint,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = if (active) {
                    colors.onContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun modeChipLabel(mode: ReadingMode): String = when (mode) {
    ReadingMode.BOOK -> "Mode: Book"
    ReadingMode.MANGA -> "Mode: Manga"
    ReadingMode.MANHWA -> "Mode: Manhwa"
}

private fun modeChipIcon(mode: ReadingMode): ImageVector = when (mode) {
    ReadingMode.BOOK -> Icons.AutoMirrored.Outlined.MenuBook
    ReadingMode.MANGA -> Icons.Outlined.AutoStories
    ReadingMode.MANHWA -> Icons.Outlined.SwapVert
}

@Preview(showBackground = true)
@Composable
private fun MinimalHudOverlayPreview() {
    CreaseTheme(darkTheme = false) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF4ECD8))
        ) {
            ReaderTopHudBar(
                title = "The Name of the Wind",
                isBookmarked = true,
                onNavigateBack = {},
                onToggleBookmark = {},
                modifier = Modifier.align(Alignment.TopCenter)
            )

            ReaderBottomControlSheet(
                currentPage = 83,
                pageCount = 312,
                activeTheme = ReaderTheme.WARM_CREAM,
                autoCropEnabled = true,
                pageTurnSoundEnabled = true,
                hapticsEnabled = false,
                activeMode = ReadingMode.BOOK,
                onScrubToPage = {},
                onSelectTheme = {},
                onToggleAutoCrop = {},
                onToggleSound = {},
                onToggleHaptics = {},
                onCycleMode = {},
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            ReaderProgressHairline(
                progressFraction = 84f / 312f,
                activeTheme = ReaderTheme.WARM_CREAM,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}
