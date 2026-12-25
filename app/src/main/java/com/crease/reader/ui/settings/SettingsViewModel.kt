package com.crease.reader.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crease.reader.data.local.prefs.ReaderPreferencesDataStore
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
}
