package com.crease.reader.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crease.reader.domain.model.OrientationLock
import com.crease.reader.domain.model.PageTurnStyle
import com.crease.reader.domain.model.ReaderPreferences
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.domain.usecase.SunsetWarmthScheduler
import com.crease.reader.engine.visual.BlueLightMatrixFactory
import com.crease.reader.engine.visual.craft.PaperGrainSpec
import com.crease.reader.ui.reader.overlays.DndPolicyPermissionDialog
import com.crease.reader.ui.theme.CreaseColorTokens
import com.crease.reader.ui.theme.CreaseTheme
import com.crease.reader.ui.theme.TactileSurface
import com.crease.reader.ui.theme.tactileOffsetShadow
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

/**
 * Tactile stationery Settings screen wired to [SettingsViewModel] and [ReaderPreferences].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenGuide: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val isDndAccessGranted by viewModel.isDndAccessGranted.collectAsStateWithLifecycle()
    val showDndPermissionDialog by viewModel.showDndPermissionDialog.collectAsStateWithLifecycle()
    val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()
    val isSyncingFolders by viewModel.isSyncingFolders.collectAsStateWithLifecycle()
    val backupStatusMessage by viewModel.backupStatusMessage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.onExportBackup(uri)
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onRestoreBackup(uri)
        }
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onSettingsResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.onSettingsResumed()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    SettingsContent(
        preferences = preferences,
        isDndAccessGranted = isDndAccessGranted,
        isBackupBusy = isBackupBusy,
        isSyncingFolders = isSyncingFolders,
        backupStatusMessage = backupStatusMessage,
        onConsumeBackupMessage = viewModel::onConsumeBackupStatusMessage,
        onSyncWatchedFolders = viewModel::onSyncWatchedFolders,
        onClearWatchedFolders = viewModel::onClearWatchedFolders,
        onExportBackupClick = {
            val dateStamp = LocalDate.now().toString()
            exportBackupLauncher.launch("crease_backup_$dateStamp.json")
        },
        onRestoreBackupClick = {
            restoreBackupLauncher.launch(arrayOf("application/json", "text/plain"))
        },
        onNavigateBack = onNavigateBack,
        onOpenGuide = onOpenGuide,
        onSelectGlobalTheme = viewModel::onSelectGlobalTheme,
        onSetPageTurnStyle = viewModel::onSetPageTurnStyle,
        onSetPaperGrainOpacity = viewModel::onSetPaperGrainOpacity,
        onSetShowBottomProgressLine = viewModel::onSetShowBottomProgressLine,
        onSetAutoSunsetWarmth = viewModel::onSetAutoSunsetWarmth,
        onSetSunsetStartHour = viewModel::onSetSunsetStartHour,
        onSetSunriseEndHour = viewModel::onSetSunriseEndHour,
        onSetAutoDndSanctuary = viewModel::onSetAutoDndSanctuary,
        onSetSplitMangaSpreads = viewModel::onSetSplitMangaSpreads,
        onSetEpubFontSizeSp = viewModel::onSetEpubFontSizeSp,
        onSetEpubLineSpacingMultiplier = viewModel::onSetEpubLineSpacingMultiplier,
        onSetKeepScreenOn = viewModel::onSetKeepScreenOn,
        onSetVolumeKeyNavigation = viewModel::onSetVolumeKeyNavigation,
        onSetOneHandedRightTapNext = viewModel::onSetOneHandedRightTapNext,
        onSetPageTurnSoundEnabled = viewModel::onSetPageTurnSoundEnabled,
        onSetPageTurnSoundVolume = viewModel::onSetPageTurnSoundVolume,
        onPreviewPageTurnSound = viewModel::onPreviewPageTurnSound,
        onSetHapticsEnabled = viewModel::onSetHapticsEnabled,
        onSetOrientationLock = viewModel::onSetOrientationLock,
        modifier = modifier
    )

    if (showDndPermissionDialog) {
        DndPolicyPermissionDialog(
            onOpenSystemSettings = {
                viewModel.onOpenDndSettingsTriggered()
                runCatching {
                    val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            },
            onDismiss = viewModel::onDismissDndPermissionDialog
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsContent(
    preferences: ReaderPreferences,
    isDndAccessGranted: Boolean,
    isBackupBusy: Boolean,
    isSyncingFolders: Boolean,
    backupStatusMessage: String?,
    onConsumeBackupMessage: () -> Unit,
    onSyncWatchedFolders: () -> Unit,
    onClearWatchedFolders: () -> Unit,
    onExportBackupClick: () -> Unit,
    onRestoreBackupClick: () -> Unit,
    onNavigateBack: () -> Unit,
    onOpenGuide: () -> Unit = {},
    onSelectGlobalTheme: (ReaderTheme) -> Unit,
    onSetPageTurnStyle: (PageTurnStyle) -> Unit,
    onSetPaperGrainOpacity: (Float) -> Unit,
    onSetShowBottomProgressLine: (Boolean) -> Unit,
    onSetAutoSunsetWarmth: (Boolean) -> Unit,
    onSetSunsetStartHour: (Int) -> Unit,
    onSetSunriseEndHour: (Int) -> Unit,
    onSetAutoDndSanctuary: (Boolean) -> Unit,
    onSetSplitMangaSpreads: (Boolean) -> Unit,
    onSetEpubFontSizeSp: (Float) -> Unit,
    onSetEpubLineSpacingMultiplier: (Float) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSetVolumeKeyNavigation: (Boolean) -> Unit,
    onSetOneHandedRightTapNext: (Boolean) -> Unit,
    onSetPageTurnSoundEnabled: (Boolean) -> Unit,
    onSetPageTurnSoundVolume: (Float) -> Unit,
    onPreviewPageTurnSound: () -> Unit = {},
    onSetHapticsEnabled: (Boolean) -> Unit,
    onSetOrientationLock: (OrientationLock) -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(backupStatusMessage) {
        val msg = backupStatusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onConsumeBackupMessage()
    }
    var currentTime by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentTime = LocalTime.now()
            delay(30_000L)
        }
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Settings",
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
                                    contentDescription = "Back to Bookshelf",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                },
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            TactileSurface(
                containerColor = CreaseTheme.colors.heroApricot,
                shape = RoundedCornerShape(22.dp),
                cornerRadius = 22.dp,
                shadowOffset = 3.dp,
                borderWidth = 1.5.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClick = onOpenGuide)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = CreaseTheme.colors.paperElevated,
                        border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pocket Guide & Gestures",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Learn tap zones, 3 reading modes, ribbon bookmarks & Quick-Peek.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            SettingsSectionCard(title = "Reading Appearance") {
                Text(
                    text = "Default Eye-Comfort Theme",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Applied via hardware ColorMatrix without re-rendering pages.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SettingsThemeSwatches.forEach { swatch ->
                        SettingsThemeSwatchItem(
                            swatch = swatch,
                            selected = swatch.theme == preferences.globalTheme,
                            onClick = { onSelectGlobalTheme(swatch.theme) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                SectionDivider()

                PageTurnStyleSelector(
                    selected = preferences.pageTurnStyle,
                    onSelect = onSetPageTurnStyle
                )

                SectionDivider()

                PaperGrainSlider(
                    opacity = preferences.paperGrainOpacity,
                    onOpacityChange = onSetPaperGrainOpacity
                )

                SectionDivider()

                SettingsSwitchRow(
                    title = "Bottom Progress Hairline",
                    subtitle = "Show a subtle 2px reading progress line along the bottom edge.",
                    checked = preferences.showBottomProgressLine,
                    onCheckedChange = onSetShowBottomProgressLine
                )
            }

            SettingsSectionCard(title = "Auto Sunset Warmth") {
                SettingsSwitchRow(
                    title = "Automatic Sunset Schedule",
                    subtitle = "Smoothly warm screen color after sunset using your local clock.",
                    checked = preferences.autoSunsetWarmth,
                    onCheckedChange = onSetAutoSunsetWarmth
                )

                SectionDivider()

                HourStepperRow(
                    title = "Sunset Start Hour",
                    subtitle = "Gradual 30-minute warmth ramp begins at this hour.",
                    hour24 = preferences.sunsetStartHour,
                    enabled = preferences.autoSunsetWarmth,
                    onHourChange = onSetSunsetStartHour
                )

                SectionDivider()

                HourStepperRow(
                    title = "Sunrise End Hour",
                    subtitle = "Warmth gently fades back to daylight by this hour.",
                    hour24 = preferences.sunriseEndHour,
                    enabled = preferences.autoSunsetWarmth,
                    onHourChange = onSetSunriseEndHour
                )

                SunsetSchedulePreviewPill(
                    preferences = preferences,
                    now = currentTime
                )
            }

            SettingsSectionCard(title = "EPUB & Manga Layout") {
                SettingsSwitchRow(
                    title = "Split Manga Double Spreads",
                    subtitle = "Automatically split wide landscape spreads in Manga mode into Right-then-Left half pages.",
                    checked = preferences.splitMangaSpreads,
                    onCheckedChange = onSetSplitMangaSpreads
                )

                SectionDivider()

                val safeFontSp = preferences.epubFontSizeSp.roundToInt().coerceIn(13, 28)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "EPUB Font Size",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = CreaseTheme.colors.warmHighlight,
                            border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk)
                        ) {
                            Text(
                                text = "${safeFontSp}sp",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Slider(
                        value = preferences.epubFontSizeSp.coerceIn(13f, 28f),
                        onValueChange = { onSetEpubFontSizeSp(it.roundToInt().toFloat()) },
                        valueRange = 13f..28f,
                        steps = 14,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = CreaseTheme.colors.progressTrack
                        )
                    )
                    OutlinedButton(
                        onClick = onPreviewPageTurnSound,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Preview Page Sound",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                SectionDivider()

                val spacingOptions = listOf(1.25f to "Compact", 1.45f to "Comfort", 1.75f to "Airy")
                val nearestSpacing = spacingOptions.minByOrNull { (v, _) ->
                    kotlin.math.abs(v - preferences.epubLineSpacingMultiplier)
                }?.first ?: 1.45f
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "EPUB Line Spacing",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TactilePillRow(
                        options = spacingOptions.map { it.first },
                        selected = nearestSpacing,
                        labelFor = { value ->
                            spacingOptions.firstOrNull { it.first == value }?.second ?: "${value}x"
                        },
                        onSelect = onSetEpubLineSpacingMultiplier
                    )
                }
            }

            SettingsSectionCard(title = "Reading Sanctuary") {
                SettingsSwitchRow(
                    title = "Auto Do Not Disturb",
                    subtitle = "Automatically silence distractions inside the Reader and restore your prior DND setting on pause or exit.",
                    checked = preferences.autoDndSanctuary,
                    onCheckedChange = onSetAutoDndSanctuary
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isDndAccessGranted) {
                        CreaseTheme.colors.manhwaFormat.container
                    } else {
                        CreaseTheme.colors.bookFormat.container
                    },
                    border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NightsStay,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isDndAccessGranted) {
                                "Do Not Disturb access granted • Zero background services"
                            } else {
                                "DND policy access needed • Toggle on to grant in Settings"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            SettingsSectionCard(title = "Controls & Display") {
                SettingsSwitchRow(
                    title = "Keep Screen On",
                    subtitle = "Prevent the display from sleeping while reading.",
                    checked = preferences.keepScreenOn,
                    onCheckedChange = onSetKeepScreenOn
                )

                SectionDivider()

                SettingsSwitchRow(
                    title = "Volume Key Navigation",
                    subtitle = "Use hardware volume buttons to turn pages or scroll.",
                    checked = preferences.volumeKeyNavigation,
                    onCheckedChange = onSetVolumeKeyNavigation
                )

                SectionDivider()

                SettingsSwitchRow(
                    title = "One-Handed Manga Tap",
                    subtitle = "Tap the right zone to advance forward in RTL Manga mode.",
                    checked = preferences.oneHandedRightTapNext,
                    onCheckedChange = onSetOneHandedRightTapNext
                )

                SectionDivider()

                OrientationLockSelector(
                    selected = preferences.orientationLock,
                    onSelect = onSetOrientationLock
                )
            }

            SettingsSectionCard(title = "Tactile Feedback") {
                SettingsSwitchRow(
                    title = "Page-Turn Paper Sound",
                    subtitle = "Play subtle paper foley audio when flipping pages.",
                    checked = preferences.pageTurnSoundEnabled,
                    onCheckedChange = onSetPageTurnSoundEnabled
                )

                Spacer(modifier = Modifier.height(4.dp))

                val volumePercent = (preferences.pageTurnSoundVolume * 100f).roundToInt().coerceIn(0, 100)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Foley Volume",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (preferences.pageTurnSoundEnabled) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Text(
                            text = "$volumePercent%",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (preferences.pageTurnSoundEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Slider(
                        value = preferences.pageTurnSoundVolume,
                        onValueChange = onSetPageTurnSoundVolume,
                        valueRange = 0f..1f,
                        enabled = preferences.pageTurnSoundEnabled,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = CreaseTheme.colors.progressTrack
                        )
                    )
                    OutlinedButton(
                        onClick = onPreviewPageTurnSound,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Preview Page Sound",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                SectionDivider()

                SettingsSwitchRow(
                    title = "Tactile Haptics",
                    subtitle = "Subtle micro-tick pulse when a page turn settles.",
                    checked = preferences.hapticsEnabled,
                    onCheckedChange = onSetHapticsEnabled
                )
            }

            SettingsSectionCard(title = "Watched Folders") {
                val folderCount = preferences.watchedFolderUris.size
                Text(
                    text = if (folderCount == 0) {
                        "No watched folders added yet"
                    } else {
                        "$folderCount watched folder${if (folderCount == 1) "" else "s"} configured"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Folders or OTG drives imported from the Bookshelf are remembered here so you can pull in newly added PDF, CBZ, or EPUB files without creating duplicates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onSyncWatchedFolders,
                        enabled = !isSyncingFolders && folderCount > 0,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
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
                        if (isSyncingFolders) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Sync Watched Folders",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    if (folderCount > 0) {
                        OutlinedButton(
                            onClick = onClearWatchedFolders,
                            enabled = !isSyncingFolders,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.background,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "Clear",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            SettingsSectionCard(title = "Backup & Restore") {
                Text(
                    text = "Offline Library Snapshot",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Export or restore your library metadata, reading progress, Manhwa scroll offsets, bookmarks, shelves, and reader preferences as a local JSON file. Matching local files keep their existing SAF permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onExportBackupClick,
                        enabled = !isBackupBusy,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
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
                        if (isBackupBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.FileUpload,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Export JSON",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = onRestoreBackupClick,
                        enabled = !isBackupBusy,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FileDownload,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Restore JSON",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Offline by Design Footer Card
            TactileSurface(
                containerColor = CreaseTheme.colors.heroApricot,
                shape = RoundedCornerShape(22.dp),
                cornerRadius = 22.dp,
                shadowOffset = 3.dp,
                borderWidth = 1.5.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Surface(
                        shape = CircleShape,
                        color = CreaseTheme.colors.paperElevated,
                        border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Offline by Design",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Crease holds zero network permissions. Your PDFs, bookmarks, and reading preferences stay 100% private on your device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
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
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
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

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CreaseTheme.colors.paperElevated,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedBorderColor = CreaseTheme.colors.tactileInk,
                uncheckedThumbColor = CreaseTheme.colors.tactileInk,
                uncheckedTrackColor = CreaseTheme.colors.progressTrack,
                uncheckedBorderColor = CreaseTheme.colors.tactileInk
            )
        )
    }
}

@Composable
private fun PageTurnStyleSelector(
    selected: PageTurnStyle,
    onSelect: (PageTurnStyle) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Page Animation",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Choose 3D tactile paper curl or smooth horizontal slide for Book and Manga modes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TactilePillRow(
            options = PageTurnStyle.entries,
            selected = selected,
            labelFor = { style ->
                when (style) {
                    PageTurnStyle.CURL -> "3D Curl"
                    PageTurnStyle.SLIDE -> "Slide"
                }
            },
            onSelect = onSelect
        )
    }
}

@Composable
private fun PaperGrainSlider(
    opacity: Float,
    onOpacityChange: (Float) -> Unit
) {
    val clamped = if (opacity.isNaN()) {
        PaperGrainSpec.MIN_OPACITY
    } else {
        opacity.coerceIn(PaperGrainSpec.MIN_OPACITY, PaperGrainSpec.MAX_OPACITY)
    }
    val grainPercent = (clamped * 100f).roundToInt().coerceIn(0, 8)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Paper Grain Intensity",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = CreaseTheme.colors.warmHighlight,
                border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk)
            ) {
                Text(
                    text = "$grainPercent%",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
        Text(
            text = "Subtle woven paper texture over Book and Manga pages (0%–8%).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = clamped,
            onValueChange = onOpacityChange,
            valueRange = PaperGrainSpec.MIN_OPACITY..PaperGrainSpec.MAX_OPACITY,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = CreaseTheme.colors.progressTrack
            )
        )
    }
}

@Composable
private fun OrientationLockSelector(
    selected: OrientationLock,
    onSelect: (OrientationLock) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Reader Orientation Lock",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Lock screen rotation while reading without affecting your bookshelf.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TactilePillRow(
            options = OrientationLock.entries,
            selected = selected,
            labelFor = { lock ->
                when (lock) {
                    OrientationLock.SYSTEM -> "Auto"
                    OrientationLock.PORTRAIT -> "Portrait"
                    OrientationLock.LANDSCAPE -> "Landscape"
                }
            },
            onSelect = onSelect
        )
    }
}

@Composable
private fun <T> TactilePillRow(
    options: List<T>,
    selected: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            TactileSurface(
                containerColor = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.background
                },
                shape = RoundedCornerShape(999.dp),
                cornerRadius = 20.dp,
                shadowOffset = if (isSelected) 2.dp else 1.dp,
                borderWidth = 1.5.dp,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { onSelect(option) }
            ) {
                Text(
                    text = labelFor(option),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isSelected) {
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
    }
}

@Composable
private fun HourStepperRow(
    title: String,
    subtitle: String,
    hour24: Int,
    enabled: Boolean,
    onHourChange: (Int) -> Unit
) {
    val safeHour = hour24.coerceIn(0, 23)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.65f),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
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

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TactileStepperButton(
                icon = Icons.Rounded.Remove,
                contentDescription = "Decrease $title",
                onClick = { onHourChange((safeHour + 23) % 24) }
            )

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = CreaseTheme.colors.warmHighlight,
                border = BorderStroke(1.5.dp, CreaseTheme.colors.tactileInk)
            ) {
                Text(
                    text = formatHourLabel(safeHour),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            TactileStepperButton(
                icon = Icons.Rounded.Add,
                contentDescription = "Increase $title",
                onClick = { onHourChange((safeHour + 1) % 24) }
            )
        }
    }
}

@Composable
private fun TactileStepperButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    TactileSurface(
        containerColor = MaterialTheme.colorScheme.background,
        shape = CircleShape,
        cornerRadius = 16.dp,
        shadowOffset = 2.dp,
        borderWidth = 1.5.dp,
        modifier = Modifier.size(32.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SunsetSchedulePreviewPill(
    preferences: ReaderPreferences,
    now: LocalTime
) {
    val startHour = preferences.sunsetStartHour.coerceIn(0, 23)
    val endHour = preferences.sunriseEndHour.coerceIn(0, 23)
    val isWithinWindow = SunsetWarmthScheduler.isWithinWarmthWindow(startHour, endHour, now)
    val resolvedKelvin = SunsetWarmthScheduler.resolveEffectiveKelvin(
        baseKelvin = preferences.kelvinTemperature,
        autoSunsetWarmth = preferences.autoSunsetWarmth,
        sunsetStartHour = startHour,
        sunriseEndHour = endHour,
        now = now
    )
    val baseKelvin = preferences.kelvinTemperature.coerceIn(
        BlueLightMatrixFactory.MIN_KELVIN,
        BlueLightMatrixFactory.MAX_KELVIN
    )

    val (containerColor, icon, statusText) = when {
        !preferences.autoSunsetWarmth -> Triple(
            MaterialTheme.colorScheme.background,
            Icons.Outlined.WbSunny,
            "Schedule paused • Manual ${baseKelvin}K (Window ${formatHourLabel(startHour)} – ${formatHourLabel(endHour)})"
        )
        startHour == endHour -> Triple(
            CreaseTheme.colors.bookFormat.container,
            Icons.Outlined.WbTwilight,
            "Set different sunset & sunrise hours to enable schedule."
        )
        isWithinWindow -> Triple(
            CreaseTheme.colors.bookFormat.container,
            Icons.Outlined.WbTwilight,
            "Sunset warmth active now (${resolvedKelvin}K) until ${formatHourLabel(endHour)}"
        )
        else -> Triple(
            CreaseTheme.colors.manhwaFormat.container,
            Icons.Outlined.WbSunny,
            "Daylight ${resolvedKelvin}K • Next warmth transition at ${formatHourLabel(startHour)}"
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, CreaseTheme.colors.tactileInk),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private fun formatHourLabel(hour24: Int): String {
    val normalized = hour24.coerceIn(0, 23)
    val period = if (normalized < 12) "AM" else "PM"
    val hour12 = when {
        normalized == 0 -> 12
        normalized > 12 -> normalized - 12
        else -> normalized
    }
    return "$hour12:00 $period"
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(
        thickness = 1.dp,
        color = CreaseTheme.colors.subtleBorder
    )
}

private data class SettingsThemeSwatch(
    val theme: ReaderTheme,
    val label: String,
    val color: Color
)

private val SettingsThemeSwatches = listOf(
    SettingsThemeSwatch(ReaderTheme.ORIGINAL, "Paper", Color(0xFFFFFFFF)),
    SettingsThemeSwatch(ReaderTheme.WARM_CREAM, "Warm Cream", Color(0xFFF4ECD8)),
    SettingsThemeSwatch(ReaderTheme.SOFT_SEPIA, "Sepia", Color(0xFFEAD7B7)),
    SettingsThemeSwatch(ReaderTheme.MATTE_EINK, "E-Ink", Color(0xFFECECE8)),
    SettingsThemeSwatch(ReaderTheme.OLED_CHARCOAL, "Night", Color(0xFF141414))
)

@Composable
private fun SettingsThemeSwatchItem(
    swatch: SettingsThemeSwatch,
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
