package com.crease.reader.ui.guide

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.ui.theme.CreaseTheme
import com.crease.reader.ui.theme.FormatColorPair
import com.crease.reader.ui.theme.TactileSurface

/**
 * Compact, tactile editorial Pocket Guide teaching Crease reading modes, tap zones,
 * gesture controls, bookmarking, eye comfort, and offline library management.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GuideScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var previewMangaRtl by remember { mutableStateOf(false) }
    var previewOneHandedNext by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Pocket Guide",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    Box(modifier = Modifier.padding(start = 12.dp, end = 4.dp)) {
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
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                },
                windowInsets = WindowInsets.displayCutout
                    .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(
                    WindowInsets.navigationBars
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Welcome Intro Card
            TactileSurface(
                containerColor = CreaseTheme.colors.heroApricot,
                shape = RoundedCornerShape(22.dp),
                cornerRadius = 22.dp,
                shadowOffset = 3.dp,
                borderWidth = 1.5.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = CreaseTheme.colors.paperElevated,
                            border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoStories,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Text(
                            text = "How Crease Works",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Text(
                        text = "Crease reads your local PDF, CBZ, and EPUB files straight from storage without copying them or touching the internet. Everything below takes less than a minute to learn.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GuidePillBadge(label = "PDF / CBZ / EPUB", containerColor = CreaseTheme.colors.paperElevated)
                        GuidePillBadge(label = "Zero Copying", containerColor = CreaseTheme.colors.paperElevated)
                        GuidePillBadge(label = "100% Offline", containerColor = CreaseTheme.colors.paperElevated)
                    }
                }
            }

            // 1. Reading Modes
            GuideSectionCard(title = "1 · Three Reading Modes") {
                GuideModeRow(
                    modeName = "BOOK",
                    formats = "PDF · EPUB",
                    description = "Left-to-right pages with 3D tactile curl or smooth slide animation.",
                    colors = CreaseTheme.colors.formatColors(ReadingMode.BOOK)
                )
                GuideDivider()
                GuideModeRow(
                    modeName = "MANGA",
                    formats = "PDF · CBZ",
                    description = "Right-to-left paging, optional two-page spread splitter, and one-handed tap.",
                    colors = CreaseTheme.colors.formatColors(ReadingMode.MANGA)
                )
                GuideDivider()
                GuideModeRow(
                    modeName = "MANHWA",
                    formats = "PDF · CBZ",
                    description = "Seamless vertical scroll strip with automatic margin cropping.",
                    colors = CreaseTheme.colors.formatColors(ReadingMode.MANHWA)
                )
                GuideDivider()
                Text(
                    text = "Tip: Long-press any book on your shelf (or tap its menu icon) to switch its mode anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 2. Interactive Tap Zones & Gestures
            GuideSectionCard(title = "2 · Tap Zones & Gestures") {
                Text(
                    text = "Tap a zone below to see how page taps behave in Book vs. Manga mode:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GuideToggleChip(
                        label = "Book (LTR)",
                        selected = !previewMangaRtl,
                        onClick = { previewMangaRtl = false },
                        modifier = Modifier.weight(1f)
                    )
                    GuideToggleChip(
                        label = "Manga (RTL)",
                        selected = previewMangaRtl,
                        onClick = { previewMangaRtl = true },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (previewMangaRtl) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CreaseTheme.colors.mangaFormat.container)
                            .clickable { previewOneHandedNext = !previewOneHandedNext }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "One-Handed Right-Tap Next",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = CreaseTheme.colors.mangaFormat.onContainer
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (previewOneHandedNext) {
                                CreaseTheme.colors.mangaFormat.accent
                            } else {
                                CreaseTheme.colors.paperElevated
                            },
                            border = BorderStroke(1.2.dp, CreaseTheme.colors.tactileInk),
                            modifier = Modifier.size(22.dp)
                        ) {
                            if (previewOneHandedNext) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                TapZonesInteractiveDiagram(
                    isMangaRtl = previewMangaRtl,
                    oneHandedRightTapNext = previewOneHandedNext
                )

                GuideDivider()

                GuideBulletRow(
                    icon = Icons.Rounded.Swipe,
                    title = "Swipe or Curl",
                    subtitle = "Drag horizontally in Book/Manga to peel a 3D page; scroll vertically in Manhwa."
                )
                GuideBulletRow(
                    icon = Icons.Rounded.ZoomIn,
                    title = "Pinch or Double-Tap Zoom",
                    subtitle = "Zoom up to 3.5× anytime. Edge taps and page turns pause automatically while zoomed."
                )
                GuideBulletRow(
                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                    title = "Volume Buttons",
                    subtitle = "Press Volume Up / Down inside a book to flip pages or scroll smoothly."
                )
            }

            // 3. Ribbon Bookmarks & Quick-Peek
            GuideSectionCard(title = "3 · Bookmarks & Quick-Peek") {
                GuideBulletRow(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    title = "Pull Down Red Ribbon",
                    subtitle = "Swipe down from the top edge inside any book to hook the red satin ribbon bookmark onto that page."
                )
                GuideDivider()
                GuideBulletRow(
                    icon = Icons.Rounded.Bookmark,
                    title = "Bookmarks & Long-Press List",
                    subtitle = "Tap the bookmark icon in the top HUD to save a page; long-press it to browse every bookmark."
                )
                GuideDivider()
                GuideBulletRow(
                    icon = Icons.Outlined.TouchApp,
                    title = "Quick-Peek \"Snap Back\"",
                    subtitle = "Jump to another chapter with the page scrubber — a floating pill lets you snap right back to where you were."
                )
            }

            // 4. Eye Comfort & Reading Sanctuary
            GuideSectionCard(title = "4 · Eye Comfort & Sanctuary") {
                GuideBulletRow(
                    icon = Icons.Outlined.Tune,
                    title = "Paper Themes & Kelvin Warmth",
                    subtitle = "Tap the center of any page to open the HUD. Pick Warm Cream, Sepia, or OLED Charcoal and tune warmth (6500K–2700K) globally or per book."
                )
                GuideDivider()
                GuideBulletRow(
                    icon = Icons.Outlined.NightsStay,
                    title = "Auto-DND Sanctuary",
                    subtitle = "Automatically silences notifications while reading and restores your exact Do Not Disturb setting the moment you exit."
                )
            }

            // 5. Library, Watched Folders & Backup
            GuideSectionCard(title = "5 · Folders, Shelves & Backups") {
                GuideBulletRow(
                    icon = Icons.Outlined.FolderOpen,
                    title = "Watched Folders & OTG Drives",
                    subtitle = "Import a folder or USB-C drive once — Crease remembers it and lets you sync new PDF, CBZ, or EPUB additions without duplicates."
                )
                GuideDivider()
                GuideBulletRow(
                    icon = Icons.Outlined.Lock,
                    title = "JSON Library Backups",
                    subtitle = "In Settings, export a lightweight JSON snapshot of your reading progress, bookmarks, shelves, and preferences anytime."
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun TapZonesInteractiveDiagram(
    isMangaRtl: Boolean,
    oneHandedRightTapNext: Boolean
) {
    val leftLabel = when {
        !isMangaRtl -> "Prev\nPage"
        oneHandedRightTapNext -> "Prev\nPage"
        else -> "Next\nPage"
    }
    val rightLabel = when {
        !isMangaRtl -> "Next\nPage"
        oneHandedRightTapNext -> "Next\nPage"
        else -> "Prev\nPage"
    }
    val accentPair = if (isMangaRtl) {
        CreaseTheme.colors.mangaFormat
    } else {
        CreaseTheme.colors.bookFormat
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
        modifier = Modifier
            .fillMaxWidth()
            .height(116.dp)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // Left 28%
            Box(
                modifier = Modifier
                    .weight(0.28f)
                    .fillMaxHeight()
                    .background(accentPair.container.copy(alpha = 0.72f))
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = leftLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 16.sp
                    ),
                    color = accentPair.onContainer,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(CreaseTheme.colors.subtleBorder)
            )

            // Center 44%
            Box(
                modifier = Modifier
                    .weight(0.44f)
                    .fillMaxHeight()
                    .background(CreaseTheme.colors.paperElevated)
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Center Tap\nShow / Hide HUD",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 16.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(CreaseTheme.colors.subtleBorder)
            )

            // Right 28%
            Box(
                modifier = Modifier
                    .weight(0.28f)
                    .fillMaxHeight()
                    .background(accentPair.container.copy(alpha = 0.72f))
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = rightLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 16.sp
                    ),
                    color = accentPair.onContainer,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun GuideSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        TactileSurface(
            containerColor = CreaseTheme.colors.paperElevated,
            shape = RoundedCornerShape(22.dp),
            cornerRadius = 22.dp,
            shadowOffset = 3.dp,
            borderWidth = 1.5.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
    }
}

@Composable
private fun GuideModeRow(
    modeName: String,
    formats: String,
    description: String,
    colors: FormatColorPair
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = colors.container,
            border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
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
                    text = modeName,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.onContainer
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = formats,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun GuideBulletRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = CircleShape,
            color = CreaseTheme.colors.warmHighlight,
            border = BorderStroke(1.2.dp, CreaseTheme.colors.tactileInk),
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GuideToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TactileSurface(
        containerColor = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.background
        },
        shape = RoundedCornerShape(999.dp),
        cornerRadius = 20.dp,
        shadowOffset = if (selected) 2.dp else 1.dp,
        borderWidth = 1.5.dp,
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun GuidePillBadge(
    label: String,
    containerColor: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(1.2.dp, CreaseTheme.colors.tactileInk)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun GuideDivider() {
    HorizontalDivider(
        color = CreaseTheme.colors.subtleBorder,
        thickness = 1.dp
    )
}
