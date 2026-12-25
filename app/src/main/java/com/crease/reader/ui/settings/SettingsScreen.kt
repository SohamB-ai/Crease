package com.crease.reader.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.crease.reader.domain.model.ReaderPreferences
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.ui.theme.CreaseColorTokens
import com.crease.reader.ui.theme.CreaseTheme
import com.crease.reader.ui.theme.TactileSurface
import kotlin.math.roundToInt

/**
 * Tactile stationery Settings screen wired to [SettingsViewModel] and [ReaderPreferences].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()

    SettingsContent(
        preferences = preferences,
        onNavigateBack = onNavigateBack,
        onSelectGlobalTheme = viewModel::onSelectGlobalTheme,
        onSetShowBottomProgressLine = viewModel::onSetShowBottomProgressLine,
        onSetKeepScreenOn = viewModel::onSetKeepScreenOn,
        onSetVolumeKeyNavigation = viewModel::onSetVolumeKeyNavigation,
        onSetOneHandedRightTapNext = viewModel::onSetOneHandedRightTapNext,
        onSetPageTurnSoundEnabled = viewModel::onSetPageTurnSoundEnabled,
        onSetPageTurnSoundVolume = viewModel::onSetPageTurnSoundVolume,
        onSetHapticsEnabled = viewModel::onSetHapticsEnabled,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsContent(
    preferences: ReaderPreferences,
    onNavigateBack: () -> Unit,
    onSelectGlobalTheme: (ReaderTheme) -> Unit,
    onSetShowBottomProgressLine: (Boolean) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSetVolumeKeyNavigation: (Boolean) -> Unit,
    onSetOneHandedRightTapNext: (Boolean) -> Unit,
    onSetPageTurnSoundEnabled: (Boolean) -> Unit,
    onSetPageTurnSoundVolume: (Float) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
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
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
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

                SettingsSwitchRow(
                    title = "Bottom Progress Hairline",
                    subtitle = "Show a subtle 2px reading progress line along the bottom edge.",
                    checked = preferences.showBottomProgressLine,
                    onCheckedChange = onSetShowBottomProgressLine
                )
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
                }

                SectionDivider()

                SettingsSwitchRow(
                    title = "Tactile Haptics",
                    subtitle = "Subtle micro-tick pulse when a page turn settles.",
                    checked = preferences.hapticsEnabled,
                    onCheckedChange = onSetHapticsEnabled
                )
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
