package com.crease.reader.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crease.reader.data.local.prefs.ReaderPreferencesDataStore
import com.crease.reader.domain.model.OrientationLock
import com.crease.reader.domain.model.PageTurnStyle
import com.crease.reader.domain.model.ReaderPreferences
import com.crease.reader.domain.model.ReaderTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Coordinates global reader preferences persisted in [ReaderPreferencesDataStore].
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesDataStore: ReaderPreferencesDataStore
) : ViewModel() {

    val preferences: StateFlow<ReaderPreferences> = preferencesDataStore.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ReaderPreferences()
    )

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
}
