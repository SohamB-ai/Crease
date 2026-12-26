package com.crease.reader.data.local.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.crease.reader.domain.model.LibrarySortOrder
import com.crease.reader.domain.model.OrientationLock
import com.crease.reader.domain.model.PageTurnStyle
import com.crease.reader.domain.model.ReaderPreferences
import com.crease.reader.domain.model.ReaderTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Preferences DataStore backing `crease_reader_prefs` for global reader settings.
 */
@Singleton
class ReaderPreferencesDataStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val GLOBAL_THEME = stringPreferencesKey("global_theme")
        val KELVIN_TEMPERATURE = intPreferencesKey("kelvin_temperature")
        val AUTO_SUNSET_WARMTH = booleanPreferencesKey("auto_sunset_warmth")
        val SUNSET_START_HOUR = intPreferencesKey("sunset_start_hour")
        val SUNRISE_END_HOUR = intPreferencesKey("sunrise_end_hour")
        val PAPER_GRAIN_OPACITY = floatPreferencesKey("paper_grain_opacity")
        val PAGE_TURN_STYLE = stringPreferencesKey("page_turn_style")
        val PAGE_TURN_SOUND_ENABLED = booleanPreferencesKey("page_turn_sound_enabled")
        val PAGE_TURN_SOUND_VOLUME = floatPreferencesKey("page_turn_sound_volume")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val VOLUME_KEY_NAVIGATION = booleanPreferencesKey("volume_key_navigation")
        val ONE_HANDED_RIGHT_TAP_NEXT = booleanPreferencesKey("one_handed_right_tap_next")
        val SHOW_BOTTOM_PROGRESS_LINE = booleanPreferencesKey("show_bottom_progress_line")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val ORIENTATION_LOCK = stringPreferencesKey("orientation_lock")
        val AUTO_DND_SANCTUARY = booleanPreferencesKey("auto_dnd_sanctuary")
        val SPLIT_MANGA_SPREADS = booleanPreferencesKey("split_manga_spreads")
        val EPUB_FONT_SIZE_SP = floatPreferencesKey("epub_font_size_sp")
        val EPUB_LINE_SPACING_MULTIPLIER = floatPreferencesKey("epub_line_spacing_multiplier")
        val LIBRARY_SORT_ORDER = stringPreferencesKey("library_sort_order")
        val WATCHED_FOLDER_URIS = stringSetPreferencesKey("watched_folder_uris")
        val HAS_SEEN_GUIDE = booleanPreferencesKey("has_seen_guide")
        val APP_UI_DARK_MODE = booleanPreferencesKey("app_ui_dark_mode")
    }

    val preferences: Flow<ReaderPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val defaults = ReaderPreferences()
            ReaderPreferences(
                globalTheme = prefs[Keys.GLOBAL_THEME]
                    ?.let { raw -> ReaderTheme.entries.firstOrNull { it.name == raw } }
                    ?: defaults.globalTheme,
                kelvinTemperature = (prefs[Keys.KELVIN_TEMPERATURE] ?: defaults.kelvinTemperature)
                    .coerceIn(2700, 6500),
                autoSunsetWarmth = prefs[Keys.AUTO_SUNSET_WARMTH] ?: defaults.autoSunsetWarmth,
                sunsetStartHour = (prefs[Keys.SUNSET_START_HOUR] ?: defaults.sunsetStartHour)
                    .coerceIn(0, 23),
                sunriseEndHour = (prefs[Keys.SUNRISE_END_HOUR] ?: defaults.sunriseEndHour)
                    .coerceIn(0, 23),
                paperGrainOpacity = clampPaperGrainOpacity(
                    prefs[Keys.PAPER_GRAIN_OPACITY] ?: defaults.paperGrainOpacity
                ),
                pageTurnStyle = prefs[Keys.PAGE_TURN_STYLE]
                    ?.let { raw -> PageTurnStyle.entries.firstOrNull { it.name == raw } }
                    ?: defaults.pageTurnStyle,
                pageTurnSoundEnabled = prefs[Keys.PAGE_TURN_SOUND_ENABLED] ?: defaults.pageTurnSoundEnabled,
                pageTurnSoundVolume = (prefs[Keys.PAGE_TURN_SOUND_VOLUME] ?: defaults.pageTurnSoundVolume)
                    .coerceIn(0f, 1f),
                hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: defaults.hapticsEnabled,
                volumeKeyNavigation = prefs[Keys.VOLUME_KEY_NAVIGATION] ?: defaults.volumeKeyNavigation,
                oneHandedRightTapNext = prefs[Keys.ONE_HANDED_RIGHT_TAP_NEXT] ?: defaults.oneHandedRightTapNext,
                showBottomProgressLine = prefs[Keys.SHOW_BOTTOM_PROGRESS_LINE] ?: defaults.showBottomProgressLine,
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: defaults.keepScreenOn,
                orientationLock = prefs[Keys.ORIENTATION_LOCK]
                    ?.let { raw -> OrientationLock.entries.firstOrNull { it.name == raw } }
                    ?: defaults.orientationLock,
                autoDndSanctuary = prefs[Keys.AUTO_DND_SANCTUARY] ?: defaults.autoDndSanctuary,
                splitMangaSpreads = prefs[Keys.SPLIT_MANGA_SPREADS] ?: defaults.splitMangaSpreads,
                epubFontSizeSp = clampEpubFontSize(
                    prefs[Keys.EPUB_FONT_SIZE_SP] ?: defaults.epubFontSizeSp
                ),
                epubLineSpacingMultiplier = clampEpubLineSpacing(
                    prefs[Keys.EPUB_LINE_SPACING_MULTIPLIER] ?: defaults.epubLineSpacingMultiplier
                ),
                librarySortOrder = prefs[Keys.LIBRARY_SORT_ORDER]
                    ?.let { raw -> LibrarySortOrder.entries.firstOrNull { it.name == raw } }
                    ?: defaults.librarySortOrder,
                watchedFolderUris = prefs[Keys.WATCHED_FOLDER_URIS] ?: defaults.watchedFolderUris,
                hasSeenGuide = prefs[Keys.HAS_SEEN_GUIDE] ?: defaults.hasSeenGuide,
                appUiDarkMode = prefs[Keys.APP_UI_DARK_MODE]
            )
        }

    suspend fun updatePreferences(transform: (ReaderPreferences) -> ReaderPreferences) {
        dataStore.edit { mutablePrefs ->
            val defaults = ReaderPreferences()
            val current = ReaderPreferences(
                globalTheme = mutablePrefs[Keys.GLOBAL_THEME]
                    ?.let { raw -> ReaderTheme.entries.firstOrNull { it.name == raw } }
                    ?: defaults.globalTheme,
                kelvinTemperature = (mutablePrefs[Keys.KELVIN_TEMPERATURE] ?: defaults.kelvinTemperature)
                    .coerceIn(2700, 6500),
                autoSunsetWarmth = mutablePrefs[Keys.AUTO_SUNSET_WARMTH] ?: defaults.autoSunsetWarmth,
                sunsetStartHour = (mutablePrefs[Keys.SUNSET_START_HOUR] ?: defaults.sunsetStartHour)
                    .coerceIn(0, 23),
                sunriseEndHour = (mutablePrefs[Keys.SUNRISE_END_HOUR] ?: defaults.sunriseEndHour)
                    .coerceIn(0, 23),
                paperGrainOpacity = clampPaperGrainOpacity(
                    mutablePrefs[Keys.PAPER_GRAIN_OPACITY] ?: defaults.paperGrainOpacity
                ),
                pageTurnStyle = mutablePrefs[Keys.PAGE_TURN_STYLE]
                    ?.let { raw -> PageTurnStyle.entries.firstOrNull { it.name == raw } }
                    ?: defaults.pageTurnStyle,
                pageTurnSoundEnabled = mutablePrefs[Keys.PAGE_TURN_SOUND_ENABLED] ?: defaults.pageTurnSoundEnabled,
                pageTurnSoundVolume = (mutablePrefs[Keys.PAGE_TURN_SOUND_VOLUME] ?: defaults.pageTurnSoundVolume)
                    .coerceIn(0f, 1f),
                hapticsEnabled = mutablePrefs[Keys.HAPTICS_ENABLED] ?: defaults.hapticsEnabled,
                volumeKeyNavigation = mutablePrefs[Keys.VOLUME_KEY_NAVIGATION] ?: defaults.volumeKeyNavigation,
                oneHandedRightTapNext = mutablePrefs[Keys.ONE_HANDED_RIGHT_TAP_NEXT] ?: defaults.oneHandedRightTapNext,
                showBottomProgressLine = mutablePrefs[Keys.SHOW_BOTTOM_PROGRESS_LINE] ?: defaults.showBottomProgressLine,
                keepScreenOn = mutablePrefs[Keys.KEEP_SCREEN_ON] ?: defaults.keepScreenOn,
                orientationLock = mutablePrefs[Keys.ORIENTATION_LOCK]
                    ?.let { raw -> OrientationLock.entries.firstOrNull { it.name == raw } }
                    ?: defaults.orientationLock,
                autoDndSanctuary = mutablePrefs[Keys.AUTO_DND_SANCTUARY] ?: defaults.autoDndSanctuary,
                splitMangaSpreads = mutablePrefs[Keys.SPLIT_MANGA_SPREADS] ?: defaults.splitMangaSpreads,
                epubFontSizeSp = clampEpubFontSize(
                    mutablePrefs[Keys.EPUB_FONT_SIZE_SP] ?: defaults.epubFontSizeSp
                ),
                epubLineSpacingMultiplier = clampEpubLineSpacing(
                    mutablePrefs[Keys.EPUB_LINE_SPACING_MULTIPLIER] ?: defaults.epubLineSpacingMultiplier
                ),
                librarySortOrder = mutablePrefs[Keys.LIBRARY_SORT_ORDER]
                    ?.let { raw -> LibrarySortOrder.entries.firstOrNull { it.name == raw } }
                    ?: defaults.librarySortOrder,
                watchedFolderUris = mutablePrefs[Keys.WATCHED_FOLDER_URIS] ?: defaults.watchedFolderUris,
                hasSeenGuide = mutablePrefs[Keys.HAS_SEEN_GUIDE] ?: defaults.hasSeenGuide,
                appUiDarkMode = mutablePrefs[Keys.APP_UI_DARK_MODE]
            )
            val updated = transform(current)
            mutablePrefs[Keys.GLOBAL_THEME] = updated.globalTheme.name
            mutablePrefs[Keys.KELVIN_TEMPERATURE] = updated.kelvinTemperature.coerceIn(2700, 6500)
            mutablePrefs[Keys.AUTO_SUNSET_WARMTH] = updated.autoSunsetWarmth
            mutablePrefs[Keys.SUNSET_START_HOUR] = updated.sunsetStartHour.coerceIn(0, 23)
            mutablePrefs[Keys.SUNRISE_END_HOUR] = updated.sunriseEndHour.coerceIn(0, 23)
            mutablePrefs[Keys.PAPER_GRAIN_OPACITY] = clampPaperGrainOpacity(updated.paperGrainOpacity)
            mutablePrefs[Keys.PAGE_TURN_STYLE] = updated.pageTurnStyle.name
            mutablePrefs[Keys.PAGE_TURN_SOUND_ENABLED] = updated.pageTurnSoundEnabled
            mutablePrefs[Keys.PAGE_TURN_SOUND_VOLUME] = updated.pageTurnSoundVolume.coerceIn(0f, 1f)
            mutablePrefs[Keys.HAPTICS_ENABLED] = updated.hapticsEnabled
            mutablePrefs[Keys.VOLUME_KEY_NAVIGATION] = updated.volumeKeyNavigation
            mutablePrefs[Keys.ONE_HANDED_RIGHT_TAP_NEXT] = updated.oneHandedRightTapNext
            mutablePrefs[Keys.SHOW_BOTTOM_PROGRESS_LINE] = updated.showBottomProgressLine
            mutablePrefs[Keys.KEEP_SCREEN_ON] = updated.keepScreenOn
            mutablePrefs[Keys.ORIENTATION_LOCK] = updated.orientationLock.name
            mutablePrefs[Keys.AUTO_DND_SANCTUARY] = updated.autoDndSanctuary
            mutablePrefs[Keys.SPLIT_MANGA_SPREADS] = updated.splitMangaSpreads
            mutablePrefs[Keys.EPUB_FONT_SIZE_SP] = clampEpubFontSize(updated.epubFontSizeSp)
            mutablePrefs[Keys.EPUB_LINE_SPACING_MULTIPLIER] = clampEpubLineSpacing(updated.epubLineSpacingMultiplier)
            mutablePrefs[Keys.LIBRARY_SORT_ORDER] = updated.librarySortOrder.name
            mutablePrefs[Keys.WATCHED_FOLDER_URIS] = updated.watchedFolderUris
            mutablePrefs[Keys.HAS_SEEN_GUIDE] = updated.hasSeenGuide
            if (updated.appUiDarkMode == null) {
                mutablePrefs.remove(Keys.APP_UI_DARK_MODE)
            } else {
                mutablePrefs[Keys.APP_UI_DARK_MODE] = updated.appUiDarkMode
            }
        }
    }

    suspend fun setGlobalTheme(theme: ReaderTheme) {
        dataStore.edit { it[Keys.GLOBAL_THEME] = theme.name }
    }

    suspend fun setKelvinTemperature(kelvin: Int) {
        dataStore.edit { it[Keys.KELVIN_TEMPERATURE] = kelvin.coerceIn(2700, 6500) }
    }

    suspend fun setAutoSunsetWarmth(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_SUNSET_WARMTH] = enabled }
    }

    suspend fun setSunsetStartHour(hour: Int) {
        dataStore.edit { it[Keys.SUNSET_START_HOUR] = hour.coerceIn(0, 23) }
    }

    suspend fun setSunriseEndHour(hour: Int) {
        dataStore.edit { it[Keys.SUNRISE_END_HOUR] = hour.coerceIn(0, 23) }
    }

    suspend fun setPageTurnSoundEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.PAGE_TURN_SOUND_ENABLED] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setVolumeKeyNavigation(enabled: Boolean) {
        dataStore.edit { it[Keys.VOLUME_KEY_NAVIGATION] = enabled }
    }

    suspend fun setOneHandedRightTapNext(enabled: Boolean) {
        dataStore.edit { it[Keys.ONE_HANDED_RIGHT_TAP_NEXT] = enabled }
    }

    suspend fun setShowBottomProgressLine(enabled: Boolean) {
        dataStore.edit { it[Keys.SHOW_BOTTOM_PROGRESS_LINE] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        dataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setOrientationLock(lock: OrientationLock) {
        dataStore.edit { it[Keys.ORIENTATION_LOCK] = lock.name }
    }

    suspend fun setPageTurnStyle(style: PageTurnStyle) {
        dataStore.edit { it[Keys.PAGE_TURN_STYLE] = style.name }
    }

    suspend fun setPaperGrainOpacity(opacity: Float) {
        dataStore.edit { it[Keys.PAPER_GRAIN_OPACITY] = clampPaperGrainOpacity(opacity) }
    }

    suspend fun setAutoDndSanctuary(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_DND_SANCTUARY] = enabled }
    }

    suspend fun setSplitMangaSpreads(enabled: Boolean) {
        dataStore.edit { it[Keys.SPLIT_MANGA_SPREADS] = enabled }
    }

    suspend fun setEpubFontSizeSp(fontSizeSp: Float) {
        dataStore.edit { it[Keys.EPUB_FONT_SIZE_SP] = clampEpubFontSize(fontSizeSp) }
    }

    suspend fun setEpubLineSpacingMultiplier(multiplier: Float) {
        dataStore.edit { it[Keys.EPUB_LINE_SPACING_MULTIPLIER] = clampEpubLineSpacing(multiplier) }
    }

    suspend fun setLibrarySortOrder(order: LibrarySortOrder) {
        dataStore.edit { it[Keys.LIBRARY_SORT_ORDER] = order.name }
    }

    suspend fun addWatchedFolderUri(uriString: String) {
        if (uriString.isBlank()) return
        dataStore.edit { prefs ->
            val current = prefs[Keys.WATCHED_FOLDER_URIS] ?: emptySet()
            prefs[Keys.WATCHED_FOLDER_URIS] = current + uriString
        }
    }

    suspend fun removeWatchedFolderUri(uriString: String) {
        dataStore.edit { prefs ->
            val current = prefs[Keys.WATCHED_FOLDER_URIS] ?: emptySet()
            prefs[Keys.WATCHED_FOLDER_URIS] = current - uriString
        }
    }

    suspend fun clearWatchedFolderUris() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.WATCHED_FOLDER_URIS)
        }
    }

    suspend fun setHasSeenGuide(seen: Boolean) {
        dataStore.edit { it[Keys.HAS_SEEN_GUIDE] = seen }
    }

    suspend fun setAppUiDarkMode(darkMode: Boolean?) {
        dataStore.edit { prefs ->
            if (darkMode == null) {
                prefs.remove(Keys.APP_UI_DARK_MODE)
            } else {
                prefs[Keys.APP_UI_DARK_MODE] = darkMode
            }
        }
    }

    private fun clampPaperGrainOpacity(opacity: Float): Float =
        if (opacity.isNaN()) 0f else opacity.coerceIn(0f, 0.08f)

    private fun clampEpubFontSize(sizeSp: Float): Float =
        if (sizeSp.isNaN()) 18f else sizeSp.coerceIn(13f, 28f)

    private fun clampEpubLineSpacing(multiplier: Float): Float =
        if (multiplier.isNaN()) 1.45f else multiplier.coerceIn(1.15f, 2.0f)
}
