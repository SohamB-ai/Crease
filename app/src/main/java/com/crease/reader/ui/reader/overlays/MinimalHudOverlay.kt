package com.crease.reader.ui.reader.overlays

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.ScreenLockLandscape
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FormatLineSpacing
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crease.reader.domain.model.FileFormat
import com.crease.reader.domain.model.OrientationLock
import com.crease.reader.domain.model.PageTurnStyle
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.model.ReadingMode
import com.crease.reader.engine.epub.EpubLayoutSpec
import com.crease.reader.engine.visual.BlueLightMatrixFactory
import com.crease.reader.ui.theme.CreaseColorTokens
import com.crease.reader.ui.theme.BricolageGrotesque
import com.crease.reader.ui.theme.CreaseDarkColorScheme
import com.crease.reader.ui.theme.CreaseExtendedColors
import com.crease.reader.ui.theme.CreaseLightColorScheme
import com.crease.reader.ui.theme.CreaseTheme
import com.crease.reader.ui.theme.CreaseTypography
import com.crease.reader.ui.theme.DarkCreaseExtendedColors
import com.crease.reader.ui.theme.FormatColorPair
import com.crease.reader.ui.theme.LightCreaseExtendedColors
import com.crease.reader.ui.theme.LocalCreaseColors
import com.crease.reader.ui.theme.TactileSurface
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val OledHudSurfaceColor = Color(0xFF1C1B1A)
private val OledHudElevatedColor = Color(0xFF282624)
private val OledHudInkColor = Color(0xFFE8E2D8)
private val OledHudMutedInkColor = Color(0xFFB5ABA0)

private val OledHudColorScheme = CreaseDarkColorScheme.copy(
    background = OledHudSurfaceColor,
    surface = OledHudSurfaceColor,
    onBackground = OledHudInkColor,
    onSurface = OledHudInkColor,
    onSurfaceVariant = OledHudMutedInkColor,
    outline = OledHudInkColor
)

private val OledHudExtendedColors: CreaseExtendedColors = DarkCreaseExtendedColors.copy(
    paperElevated = OledHudElevatedColor,
    tactileInk = OledHudInkColor,
    subtleBorder = Color(0xFF47413B),
    progressTrack = Color(0xFF332F2B),
    warmHighlight = Color(0xFF3B3154),
    heroApricot = Color(0xFF2B233D),
    bookFormat = DarkCreaseExtendedColors.bookFormat.copy(onContainer = OledHudInkColor),
    mangaFormat = DarkCreaseExtendedColors.mangaFormat.copy(onContainer = OledHudInkColor),
    manhwaFormat = DarkCreaseExtendedColors.manhwaFormat.copy(onContainer = OledHudInkColor),
    periwinkleFormat = DarkCreaseExtendedColors.periwinkleFormat.copy(onContainer = OledHudInkColor)
)

@Composable
private fun ReaderHudThemeWrapper(
    activeTheme: ReaderTheme,
    content: @Composable () -> Unit
) {
    val isNight = activeTheme == ReaderTheme.OLED_CHARCOAL
    val scheme = if (isNight) OledHudColorScheme else CreaseLightColorScheme
    val extended = if (isNight) OledHudExtendedColors else LightCreaseExtendedColors

    CompositionLocalProvider(LocalCreaseColors provides extended) {
        MaterialTheme(
            colorScheme = scheme,
            typography = CreaseTypography,
            content = content
        )
    }
}

/**
 * Floating tactile pill top bar for the minimal Reader HUD (`03_reader_hud`).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReaderTopHudBar(
    title: String,
    isBookmarked: Boolean,
    onNavigateBack: () -> Unit,
    onToggleBookmark: () -> Unit,
    modifier: Modifier = Modifier,
    activeTheme: ReaderTheme = ReaderTheme.WARM_CREAM,
    isRibbonOnCurrentPage: Boolean = false,
    isSanctuaryEnabled: Boolean = false,
    isSanctuaryActive: Boolean = false,
    onToggleSanctuary: () -> Unit = {},
    onOpenBookmarksSheet: () -> Unit = {},
    onOpenGuide: () -> Unit = {}
) {
    val swallowInteraction = remember { MutableInteractionSource() }

    ReaderHudThemeWrapper(activeTheme = activeTheme) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.statusBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                .clickable(onClick = onOpenGuide),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                contentDescription = "Open Pocket Guide",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    val sanctuaryLit = isSanctuaryEnabled && isSanctuaryActive
                    TactileSurface(
                        containerColor = when {
                            sanctuaryLit -> CreaseTheme.colors.periwinkleFormat.accent
                            isSanctuaryEnabled -> CreaseTheme.colors.periwinkleFormat.container
                            else -> CreaseTheme.colors.paperElevated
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
                                .clickable(onClick = onToggleSanctuary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (sanctuaryLit || isSanctuaryEnabled) {
                                    Icons.Rounded.NightsStay
                                } else {
                                    Icons.Outlined.NightsStay
                                },
                                contentDescription = if (sanctuaryLit) {
                                    "Reading Sanctuary active. Tap to disable."
                                } else {
                                    "Toggle Reading Sanctuary DND"
                                },
                                tint = when {
                                    sanctuaryLit -> Color.White
                                    isSanctuaryEnabled -> CreaseTheme.colors.periwinkleFormat.onContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    TactileSurface(
                        containerColor = when {
                            isRibbonOnCurrentPage -> CreaseColorTokens.RibbonRed
                            isBookmarked -> MaterialTheme.colorScheme.primary
                            else -> CreaseTheme.colors.paperElevated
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
                                .combinedClickable(
                                    onClick = onToggleBookmark,
                                    onLongClick = onOpenBookmarksSheet
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isBookmarked || isRibbonOnCurrentPage) {
                                    Icons.Rounded.Bookmark
                                } else {
                                    Icons.Rounded.BookmarkBorder
                                },
                                contentDescription = if (isBookmarked || isRibbonOnCurrentPage) {
                                    "Remove bookmark. Long press for all bookmarks."
                                } else {
                                    "Bookmark page. Long press for all bookmarks."
                                },
                                tint = when {
                                    isRibbonOnCurrentPage -> Color.White
                                    isBookmarked -> MaterialTheme.colorScheme.onPrimary
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Playful tactile bottom control sheet for the minimal Reader HUD (`03_reader_hud`).
 * Includes live page scrubber with floating Tangerine bubble, Eye Comfort swatches,
 * continuous Kelvin warmth slider, per-book override toggle, and quick-toggle pill chips.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    modifier: Modifier = Modifier,
    estimatedTimeLeft: String? = null,
    orientationLock: OrientationLock = OrientationLock.SYSTEM,
    pageTurnStyle: PageTurnStyle = PageTurnStyle.CURL,
    onCycleOrientationLock: () -> Unit = {},
    onTogglePageTurnStyle: () -> Unit = {},
    activeKelvin: Int = BlueLightMatrixFactory.NEUTRAL_KELVIN,
    isUsingBookOverride: Boolean = false,
    isSunsetScheduleActive: Boolean = false,
    onSetKelvinTemperature: (Int) -> Unit = {},
    onToggleBookOverride: () -> Unit = {},
    onResetBookAppearanceOverride: () -> Unit = {},
    bookmarkCount: Int = 0,
    onOpenBookmarksSheet: () -> Unit = {},
    onScrubStart: () -> Unit = {},
    onScrubFinished: () -> Unit = {},
    activeFileFormat: FileFormat = FileFormat.PDF,
    splitMangaSpreads: Boolean = true,
    onToggleSplitMangaSpreads: () -> Unit = {},
    epubFontSizeSp: Float = EpubLayoutSpec.DEFAULT_FONT_SIZE_SP,
    epubLineSpacingMultiplier: Float = EpubLayoutSpec.DEFAULT_LINE_SPACING,
    onAdjustEpubFontSize: (Float) -> Unit = {},
    onCycleEpubLineSpacing: () -> Unit = {},
    onLoadScrubberThumbnail: (suspend (Int) -> Bitmap?)? = null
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

    ReaderHudThemeWrapper(activeTheme = activeTheme) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.navigationBars
                        .union(WindowInsets.displayCutout)
                        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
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
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                // Top section: Page label + chunky scrubber with floating Tangerine bubble
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val etaSuffix = estimatedTimeLeft?.let { " • $it" }.orEmpty()
                    val pageSummary = if (pageCount <= 0) {
                        "Page 0 of 0 • 0%"
                    } else {
                        "Page ${displayPage + 1} of $pageCount • $percent%$etaSuffix"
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
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )

                        Surface(
                            shape = CircleShape,
                            color = if (bookmarkCount > 0) {
                                CreaseTheme.colors.heroApricot
                            } else {
                                CreaseTheme.colors.paperElevated
                            },
                            border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk)
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onOpenBookmarksSheet)
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmarks,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (bookmarkCount > 0) {
                                        "Bookmarks ($bookmarkCount)"
                                    } else {
                                        "Bookmarks"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    TactilePageScrubber(
                        displayPage = displayPage,
                        pageCount = pageCount,
                        fraction = displayFraction,
                        isScrubbing = isScrubbing,
                        onLoadThumbnail = onLoadScrubberThumbnail,
                        onScrubFractionChange = { newFraction ->
                            if (pageCount <= 0) return@TactilePageScrubber
                            if (!isScrubbing) {
                                onScrubStart()
                            }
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
                            onScrubFinished()
                        }
                    )
                }

                // Middle section: Eye Comfort header + 5 swatches + Blue-Light Warmth Slider
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val clampedKelvin = activeKelvin.coerceIn(
                        BlueLightMatrixFactory.MIN_KELVIN,
                        BlueLightMatrixFactory.MAX_KELVIN
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FlowRow(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Eye Comfort",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Surface(
                                shape = CircleShape,
                                color = CreaseTheme.colors.warmHighlight,
                                border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk)
                            ) {
                                Text(
                                    text = "${clampedKelvin}K",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = BricolageGrotesque,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }

                            if (isSunsetScheduleActive) {
                                Surface(
                                    shape = CircleShape,
                                    color = CreaseTheme.colors.bookFormat.container,
                                    border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.WbTwilight,
                                            contentDescription = null,
                                            tint = CreaseTheme.colors.bookFormat.onContainer,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = "Sunset",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = BricolageGrotesque,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp
                                            ),
                                            color = CreaseTheme.colors.bookFormat.onContainer,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isUsingBookOverride) {
                                    CreaseTheme.colors.periwinkleFormat.container
                                } else {
                                    CreaseTheme.colors.paperElevated
                                },
                                border = BorderStroke(
                                    width = if (isUsingBookOverride) 1.5.dp else 1.dp,
                                    color = if (isUsingBookOverride) {
                                        CreaseTheme.colors.tactileInk
                                    } else {
                                        CreaseTheme.colors.subtleBorder
                                    }
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(onClick = onToggleBookOverride)
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isUsingBookOverride) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = CreaseTheme.colors.periwinkleFormat.onContainer,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                    Text(
                                        text = "This Book Only",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = BricolageGrotesque,
                                            fontWeight = if (isUsingBookOverride) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.SemiBold
                                            },
                                            fontSize = 10.5.sp
                                        ),
                                        color = if (isUsingBookOverride) {
                                            CreaseTheme.colors.periwinkleFormat.onContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1
                                    )
                                }
                            }

                            if (isUsingBookOverride) {
                                Surface(
                                    shape = CircleShape,
                                    color = CreaseTheme.colors.paperElevated,
                                    border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk),
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .clickable(onClick = onResetBookAppearanceOverride),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.RestartAlt,
                                            contentDescription = "Reset to global appearance",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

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

                    KelvinWarmthSlider(
                        activeKelvin = clampedKelvin,
                        onKelvinChange = onSetKelvinTemperature
                    )
                }

                // Bottom quick-toggle pill chips
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (activeFileFormat == FileFormat.EPUB) {
                        EpubTypographyQuickBar(
                            fontSizeSp = epubFontSizeSp,
                            lineSpacingMultiplier = epubLineSpacingMultiplier,
                            onAdjustFontSize = onAdjustEpubFontSize,
                            onCycleLineSpacing = onCycleEpubLineSpacing
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (activeFileFormat == FileFormat.EPUB) {
                            QuickTogglePillChip(
                                label = pageTurnChipLabel(pageTurnStyle),
                                icon = pageTurnChipIcon(pageTurnStyle),
                                active = pageTurnStyle == PageTurnStyle.CURL,
                                colors = CreaseTheme.colors.manhwaFormat,
                                onClick = onTogglePageTurnStyle,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            QuickTogglePillChip(
                                label = "Auto-Crop",
                                icon = Icons.Rounded.Crop,
                                active = autoCropEnabled,
                                colors = CreaseTheme.colors.manhwaFormat,
                                onClick = onToggleAutoCrop,
                                modifier = Modifier.weight(1f)
                            )
                        }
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
                        if (activeFileFormat == FileFormat.EPUB) {
                            QuickTogglePillChip(
                                label = orientationChipLabel(orientationLock),
                                icon = orientationChipIcon(orientationLock),
                                active = orientationLock != OrientationLock.SYSTEM,
                                colors = CreaseTheme.colors.mangaFormat,
                                onClick = onCycleOrientationLock,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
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

                    if (activeFileFormat != FileFormat.EPUB) {
                        if (activeMode != ReadingMode.MANHWA) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                QuickTogglePillChip(
                                    label = orientationChipLabel(orientationLock),
                                    icon = orientationChipIcon(orientationLock),
                                    active = orientationLock != OrientationLock.SYSTEM,
                                    colors = CreaseTheme.colors.bookFormat,
                                    onClick = onCycleOrientationLock,
                                    modifier = Modifier.weight(1f)
                                )
                                QuickTogglePillChip(
                                    label = pageTurnChipLabel(pageTurnStyle),
                                    icon = pageTurnChipIcon(pageTurnStyle),
                                    active = pageTurnStyle == PageTurnStyle.CURL,
                                    colors = CreaseTheme.colors.periwinkleFormat,
                                    onClick = onTogglePageTurnStyle,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (activeMode == ReadingMode.MANGA) {
                                QuickTogglePillChip(
                                    label = if (splitMangaSpreads) "Split Spreads: On" else "Split Spreads: Off",
                                    icon = Icons.Outlined.ViewWeek,
                                    active = splitMangaSpreads,
                                    colors = CreaseTheme.colors.mangaFormat,
                                    onClick = onToggleSplitMangaSpreads,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            QuickTogglePillChip(
                                label = orientationChipLabel(orientationLock),
                                icon = orientationChipIcon(orientationLock),
                                active = orientationLock != OrientationLock.SYSTEM,
                                colors = CreaseTheme.colors.bookFormat,
                                onClick = onCycleOrientationLock,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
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
        Color(0xFFA792DB)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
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
    isScrubbing: Boolean,
    onLoadThumbnail: (suspend (Int) -> Bitmap?)?,
    onScrubFractionChange: (Float) -> Unit,
    onScrubFinished: () -> Unit
) {
    val density = LocalDensity.current
    val thumbDiameter = 26.dp
    val thumbRadiusPx = with(density) { (thumbDiameter / 2).toPx() }
    var bubbleWidthPx by remember { mutableIntStateOf(0) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(isScrubbing, displayPage, onLoadThumbnail) {
        if (!isScrubbing || onLoadThumbnail == null || pageCount <= 0) {
            if (!isScrubbing) {
                previewBitmap = null
            }
            return@LaunchedEffect
        }
        delay(45L)
        val loaded = runCatching { onLoadThumbnail(displayPage) }.getOrNull()
        if (loaded != null && !loaded.isRecycled) {
            previewBitmap = loaded
        }
    }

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
            val activePreview = previewBitmap?.takeIf { !it.isRecycled }
            if (isScrubbing && onLoadThumbnail != null && activePreview != null) {
                // Live rounded thumbnail preview card + page number badge anchored above thumb
                Box(modifier = Modifier.fillMaxWidth()) {
                    TactileSurface(
                        containerColor = CreaseTheme.colors.paperElevated,
                        shape = RoundedCornerShape(12.dp),
                        cornerRadius = 12.dp,
                        shadowOffset = 3.dp,
                        borderWidth = 1.5.dp,
                        modifier = Modifier
                            .offset { IntOffset(x = bubbleOffsetX, y = 0) }
                            .onSizeChanged { bubbleWidthPx = it.width }
                    ) {
                        Column(
                            modifier = Modifier.padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val imageBitmap = remember(activePreview) { activePreview.asImageBitmap() }
                            Image(
                                bitmap = imageBitmap,
                                contentDescription = "Preview of page ${displayPage + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 64.dp, height = 88.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, borderInk, RoundedCornerShape(8.dp))
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                border = BorderStroke(1.dp, borderInk)
                            ) {
                                Text(
                                    text = "${displayPage + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            } else {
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

@Composable
private fun KelvinWarmthSlider(
    activeKelvin: Int,
    onKelvinChange: (Int) -> Unit
) {
    val minKelvin = BlueLightMatrixFactory.MIN_KELVIN
    val maxKelvin = BlueLightMatrixFactory.MAX_KELVIN
    val kelvinSpan = (maxKelvin - minKelvin).coerceAtLeast(1)
    val clampedKelvin = activeKelvin.coerceIn(minKelvin, maxKelvin)
    // Left = 6500K (0f), Center = ~4600K (0.5f), Right = 2700K (1f)
    val fraction = ((maxKelvin - clampedKelvin).toFloat() / kelvinSpan.toFloat()).coerceIn(0f, 1f)

    val coolBlue = Color(0xFF91CEEE)
    val warmCream = Color(0xFFFFF2D4)
    val sunsetAmber = Color(0xFFFF8A3D)
    val trackBrush = remember(coolBlue, warmCream, sunsetAmber) {
        Brush.horizontalGradient(listOf(coolBlue, warmCream, sunsetAmber))
    }

    val density = LocalDensity.current
    val thumbDiameter = 22.dp
    val thumbRadiusPx = with(density) { (thumbDiameter / 2).toPx() }
    val latestOnKelvinChange by rememberUpdatedState(onKelvinChange)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(fraction) }

    LaunchedEffect(fraction, isDragging) {
        if (!isDragging) {
            dragFraction = fraction
        }
    }

    val displayFraction = if (isDragging) dragFraction.coerceIn(0f, 1f) else fraction
    val displayKelvin = if (isDragging) {
        (maxKelvin - (displayFraction * kelvinSpan)).roundToInt().coerceIn(minKelvin, maxKelvin)
    } else {
        clampedKelvin
    }
    val displayDotColor = remember(displayFraction) {
        if (displayFraction <= 0.5f) {
            lerp(coolBlue, warmCream, (displayFraction * 2f).coerceIn(0f, 1f))
        } else {
            lerp(warmCream, sunsetAmber, ((displayFraction - 0.5f) * 2f).coerceIn(0f, 1f))
        }
    }

    fun fractionToKelvin(t: Float): Int =
        (maxKelvin - (t.coerceIn(0f, 1f) * kelvinSpan)).roundToInt().coerceIn(minKelvin, maxKelvin)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.WbSunny,
            contentDescription = "Cool daylight 6500K",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .semantics {
                    stateDescription = "${displayKelvin}K"
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = displayKelvin.toFloat(),
                        range = minKelvin.toFloat()..maxKelvin.toFloat()
                    )
                    setProgress { targetValue ->
                        val targetKelvin = targetValue.roundToInt().coerceIn(minKelvin, maxKelvin)
                        dragFraction = ((maxKelvin - targetKelvin).toFloat() / kelvinSpan.toFloat())
                            .coerceIn(0f, 1f)
                        latestOnKelvinChange(targetKelvin)
                        true
                    }
                }
        ) {
            val totalWidthPx = constraints.maxWidth.toFloat()
            val usableWidthPx = (totalWidthPx - thumbRadiusPx * 2f).coerceAtLeast(1f)
            val thumbCenterX = thumbRadiusPx + displayFraction * usableWidthPx

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(thumbRadiusPx, minKelvin, maxKelvin) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val activeUsableWidth =
                                (size.width.toFloat() - thumbRadiusPx * 2f).coerceAtLeast(1f)
                            isDragging = true
                            try {
                                val downFraction = ((down.position.x - thumbRadiusPx) / activeUsableWidth)
                                    .coerceIn(0f, 1f)
                                dragFraction = downFraction
                                var lastDispatchedKelvin = fractionToKelvin(downFraction)
                                latestOnKelvinChange(lastDispatchedKelvin)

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
                                            ((change.position.x - thumbRadiusPx) / activeUsableWidth)
                                                .coerceIn(0f, 1f)
                                        dragFraction = moveFraction
                                        val nextKelvin = fractionToKelvin(moveFraction)
                                        if (nextKelvin != lastDispatchedKelvin) {
                                            lastDispatchedKelvin = nextKelvin
                                            latestOnKelvinChange(nextKelvin)
                                        }
                                    }
                                }
                            } finally {
                                isDragging = false
                            }
                        }
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(CircleShape)
                        .background(trackBrush)
                        .border(1.5.dp, CreaseTheme.colors.tactileInk, CircleShape)
                )

                TactileSurface(
                    containerColor = CreaseTheme.colors.paperElevated,
                    shape = CircleShape,
                    cornerRadius = 11.dp,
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
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(displayDotColor)
                                .border(1.dp, CreaseTheme.colors.tactileInk, CircleShape)
                        )
                    }
                }
            }
        }

        Icon(
            imageVector = Icons.Outlined.LocalFireDepartment,
            contentDescription = "Warm amber 2700K",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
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

@Composable
private fun EpubTypographyQuickBar(
    fontSizeSp: Float,
    lineSpacingMultiplier: Float,
    onAdjustFontSize: (Float) -> Unit,
    onCycleLineSpacing: () -> Unit
) {
    val safeSize = fontSizeSp.roundToInt().coerceIn(13, 28)
    val spacingLabel = when {
        lineSpacingMultiplier <= 1.28f -> "Tight"
        lineSpacingMultiplier >= 1.62f -> "Relaxed"
        else -> "Normal"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TactileSurface(
            containerColor = CreaseTheme.colors.paperElevated,
            shape = CircleShape,
            cornerRadius = 24.dp,
            shadowOffset = 2.dp,
            borderWidth = 1.5.dp,
            modifier = Modifier.weight(1.35f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = CircleShape,
                    color = CreaseTheme.colors.warmHighlight,
                    border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk),
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { onAdjustFontSize((safeSize - 1).toFloat()) }
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Decrease font size",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Text(
                    text = "${safeSize}sp",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    shape = CircleShape,
                    color = CreaseTheme.colors.warmHighlight,
                    border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk),
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { onAdjustFontSize((safeSize + 1).toFloat()) }
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Increase font size",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        QuickTogglePillChip(
            label = "Lines: $spacingLabel",
            icon = Icons.Rounded.FormatLineSpacing,
            active = true,
            colors = CreaseTheme.colors.bookFormat,
            onClick = onCycleLineSpacing,
            modifier = Modifier.weight(1f)
        )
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

private fun orientationChipLabel(lock: OrientationLock): String = when (lock) {
    OrientationLock.SYSTEM -> "Auto Rotate"
    OrientationLock.PORTRAIT -> "Portrait Lock"
    OrientationLock.LANDSCAPE -> "Landscape"
}

private fun orientationChipIcon(lock: OrientationLock): ImageVector = when (lock) {
    OrientationLock.SYSTEM -> Icons.Outlined.ScreenRotation
    OrientationLock.PORTRAIT -> Icons.Outlined.ScreenLockPortrait
    OrientationLock.LANDSCAPE -> Icons.Outlined.ScreenLockLandscape
}

private fun pageTurnChipLabel(style: PageTurnStyle): String = when (style) {
    PageTurnStyle.CURL -> "3D Curl"
    PageTurnStyle.SLIDE -> "Slide"
}

private fun pageTurnChipIcon(style: PageTurnStyle): ImageVector = when (style) {
    PageTurnStyle.CURL -> Icons.Outlined.Layers
    PageTurnStyle.SLIDE -> Icons.Outlined.ViewCarousel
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
