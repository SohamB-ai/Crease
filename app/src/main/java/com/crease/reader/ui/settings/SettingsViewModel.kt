package com.crease.reader.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crease.reader.data.local.prefs.ReaderPreferencesDataStore
import com.crease.reader.domain.model.OrientationLock
import com.crease.reader.domain.model.PageTurnStyle
import com.crease.reader.domain.model.ReaderPreferences
import com.crease.reader.domain.model.ReaderTheme
import com.crease.reader.engine.tactile.DndSanctuaryManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Coordinates global reader preferences persisted in [ReaderPreferencesDataStore].
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesDataStore: ReaderPreferencesDataStore,
    private val dndSanctuaryManager: DndSanctuaryManager
) : ViewModel() {

    val preferences: StateFlow<ReaderPreferences> = preferencesDataStore.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ReaderPreferences()
    )

    private val _isDndAccessGranted = MutableStateFlow(dndSanctuaryManager.isPolicyAccessGranted())
    val isDndAccessGranted: StateFlow<Boolean> = _isDndAccessGranted.asStateFlow()

    private val _showDndPermissionDialog = MutableStateFlow(false)
    val showDndPermissionDialog: StateFlow<Boolean> = _showDndPermissionDialog.asStateFlow()

    private var pendingAutoDndEnable: Boolean = false

    fun onSettingsResumed() {
        val granted = dndSanctuaryManager.isPolicyAccessGranted()
        _isDndAccessGranted.value = granted
        if (pendingAutoDndEnable) {
            pendingAutoDndEnable = false
            if (granted) {
                viewModelScope.launch {
                    preferencesDataStore.setAutoDndSanctuary(true)
                }
            }
        }
    }

    fun onSetAutoDndSanctuary(enabled: Boolean) {
        if (!enabled) {
            pendingAutoDndEnable = false
            _showDndPermissionDialog.update { false }
            viewModelScope.launch {
                preferencesDataStore.setAutoDndSanctuary(false)
            }
            return
        }

        val granted = dndSanctuaryManager.isPolicyAccessGranted()
        _isDndAccessGranted.value = granted
        if (granted) {
            pendingAutoDndEnable = false
            viewModelScope.launch {
                preferencesDataStore.setAutoDndSanctuary(true)
            }
        } else {
            pendingAutoDndEnable = true
            _showDndPermissionDialog.update { true }
        }
    }

    fun onOpenDndSettingsTriggered() {
        _showDndPermissionDialog.update { false }
    }

    fun onDismissDndPermissionDialog() {
        pendingAutoDndEnable = false
        _showDndPermissionDialog.update { false }
    }

    fun onSelectGlobalTheme(theme: ReaderTheme) {
        viewModelScope.launch {
            preferencesDataStore.setGlobalTheme(theme)
        }
    }

    fun onSetKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setKeepScreenOn(enabled)
        }
    }

    fun onSetVolumeKeyNavigation(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setVolumeKeyNavigation(enabled)
        }
    }

    fun onSetOneHandedRightTapNext(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setOneHandedRightTapNext(enabled)
        }
    }

    fun onSetShowBottomProgressLine(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setShowBottomProgressLine(enabled)
        }
    }

    fun onSetPageTurnSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setPageTurnSoundEnabled(enabled)
        }
    }

    fun onSetPageTurnSoundVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        viewModelScope.launch {
            preferencesDataStore.updatePreferences { prefs ->
                prefs.copy(pageTurnSoundVolume = clamped)
            }
        }
    }

    fun onSetHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setHapticsEnabled(enabled)
        }
    }

    fun onSetOrientationLock(lock: OrientationLock) {
        viewModelScope.launch {
            preferencesDataStore.setOrientationLock(lock)
        }
    }

    fun onSetPageTurnStyle(style: PageTurnStyle) {
        viewModelScope.launch {
            preferencesDataStore.setPageTurnStyle(style)
        }
    }

    fun onSetPaperGrainOpacity(opacity: Float) {
        val clamped = if (opacity.isNaN()) 0f else opacity.coerceIn(0f, 0.08f)
        viewModelScope.launch {
            preferencesDataStore.setPaperGrainOpacity(clamped)
        }
    }

    fun onSetAutoSunsetWarmth(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setAutoSunsetWarmth(enabled)
        }
    }

    fun onSetSunsetStartHour(hour: Int) {
        viewModelScope.launch {
            preferencesDataStore.setSunsetStartHour(hour.coerceIn(0, 23))
        }
    }

    fun onSetSunriseEndHour(hour: Int) {
        viewModelScope.launch {
            preferencesDataStore.setSunriseEndHour(hour.coerceIn(0, 23))
        }
    }

    fun onSetSplitMangaSpreads(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setSplitMangaSpreads(enabled)
        }
    }

    fun onSetEpubFontSizeSp(fontSizeSp: Float) {
        viewModelScope.launch {
            preferencesDataStore.setEpubFontSizeSp(fontSizeSp)
        }
    }

    fun onSetEpubLineSpacingMultiplier(multiplier: Float) {
        viewModelScope.launch {
            preferencesDataStore.setEpubLineSpacingMultiplier(multiplier)
        }
    }
}
