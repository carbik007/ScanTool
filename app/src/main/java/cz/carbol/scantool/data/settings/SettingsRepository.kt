package cz.carbol.scantool.data.settings

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore("scantool_settings")

class SettingsRepository(private val context: Context) {
    private object K {
        val language = stringPreferencesKey("language")
        val scanWindow = stringPreferencesKey("scan_window")
        val autoZoom = booleanPreferencesKey("auto_zoom")
        val lockZoom = booleanPreferencesKey("lock_zoom")
        val rememberTorch = booleanPreferencesKey("remember_torch")
        val autoOpenDetail = booleanPreferencesKey("auto_open_detail")
        val customScanWindowScale = floatPreferencesKey("custom_scan_window_scale")
        val continuousScanning = booleanPreferencesKey("continuous_scanning")
        val ocrContinuousScanning = booleanPreferencesKey("ocr_continuous_scanning")
        val smartParserEnabled = booleanPreferencesKey("smart_parser_enabled")
        val autoOpenQrUrl = booleanPreferencesKey("auto_open_qr_url")
        val speechRate = floatPreferencesKey("speech_rate")
        val digitPauseMs = intPreferencesKey("digit_pause_ms")
        val vibration = booleanPreferencesKey("vibration")
        val sound = booleanPreferencesKey("sound")
        val enabledFormats = stringSetPreferencesKey("enabled_formats")
        val defaultMagnifierZoom = floatPreferencesKey("magnifier_zoom")
        val magnifierContrast = floatPreferencesKey("magnifier_contrast")
        val magnifierSharpness = floatPreferencesKey("magnifier_sharpness")
        val magnifierBrightness = floatPreferencesKey("magnifier_brightness")
        val magnifierFilter = stringPreferencesKey("magnifier_filter")
        val savePhotos = booleanPreferencesKey("save_photos")
        val photoQuality = intPreferencesKey("photo_quality")
        val historyLimit = intPreferencesKey("history_limit")
        val autoTrimHistory = booleanPreferencesKey("auto_trim_history")
        val themeMode = stringPreferencesKey("theme_mode")
        val accentColor = stringPreferencesKey("accent_color")
        val textSize = stringPreferencesKey("text_size")
        val lastTorch = booleanPreferencesKey("last_torch")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { p ->
        AppSettings(
            language = enumValueOrDefault(p[K.language], AppLanguage.SYSTEM),
            scanWindowSize = enumValueOrDefault(p[K.scanWindow], ScanWindowSize.MEDIUM),
            customScanWindowScale = p[K.customScanWindowScale] ?: 0.72f,
            autoZoom = p[K.autoZoom] ?: true,
            lockZoom = p[K.lockZoom] ?: true,
            rememberTorch = p[K.rememberTorch] ?: true,
            autoOpenDetail = p[K.autoOpenDetail] ?: true,
            continuousScanning = p[K.continuousScanning] ?: true,
            ocrContinuousScanning = p[K.ocrContinuousScanning] ?: true,
            smartParserEnabled = p[K.smartParserEnabled] ?: true,
            autoOpenQrUrl = p[K.autoOpenQrUrl] ?: false,
            vibration = p[K.vibration] ?: true,
            sound = p[K.sound] ?: true,
            speechRate = p[K.speechRate] ?: 0.72f,
            digitPauseMs = p[K.digitPauseMs] ?: 130,
            enabledFormats = p[K.enabledFormats] ?: AppSettings().enabledFormats,
            defaultMagnifierZoom = p[K.defaultMagnifierZoom] ?: 0f,
            magnifierContrast = p[K.magnifierContrast] ?: 1f,
            magnifierSharpness = p[K.magnifierSharpness] ?: 0f,
            magnifierBrightness = p[K.magnifierBrightness] ?: 0f,
            magnifierFilter = enumValueOrDefault(p[K.magnifierFilter], MagnifierFilter.NORMAL),
            savePhotos = p[K.savePhotos] ?: true,
            photoQuality = p[K.photoQuality] ?: 92,
            historyLimit = p[K.historyLimit] ?: 500,
            autoTrimHistory = p[K.autoTrimHistory] ?: true,
            themeMode = enumValueOrDefault(p[K.themeMode], ThemeMode.SYSTEM),
            accentColor = enumValueOrDefault(p[K.accentColor], AccentColor.GREEN),
            textSize = enumValueOrDefault(p[K.textSize], TextSize.NORMAL),
            lastTorch = p[K.lastTorch] ?: false,
        )
    }

    suspend fun update(s: AppSettings) = context.settingsDataStore.edit { p ->
        p[K.language] = s.language.name
        p[K.scanWindow] = s.scanWindowSize.name
        p[K.customScanWindowScale] = s.customScanWindowScale
        p[K.autoZoom] = s.autoZoom
        p[K.lockZoom] = s.lockZoom
        p[K.rememberTorch] = s.rememberTorch
        p[K.autoOpenDetail] = s.autoOpenDetail
        p[K.continuousScanning] = s.continuousScanning
        p[K.ocrContinuousScanning] = s.ocrContinuousScanning
        p[K.smartParserEnabled] = s.smartParserEnabled
        p[K.autoOpenQrUrl] = s.autoOpenQrUrl
        p[K.vibration] = s.vibration
        p[K.sound] = s.sound
        p[K.speechRate] = s.speechRate
        p[K.digitPauseMs] = s.digitPauseMs
        p[K.enabledFormats] = s.enabledFormats
        p[K.defaultMagnifierZoom] = s.defaultMagnifierZoom
        p[K.magnifierContrast] = s.magnifierContrast
        p[K.magnifierSharpness] = s.magnifierSharpness
        p[K.magnifierBrightness] = s.magnifierBrightness
        p[K.magnifierFilter] = s.magnifierFilter.name
        p[K.savePhotos] = s.savePhotos
        p[K.photoQuality] = s.photoQuality
        p[K.historyLimit] = s.historyLimit
        p[K.autoTrimHistory] = s.autoTrimHistory
        p[K.themeMode] = s.themeMode.name
        p[K.accentColor] = s.accentColor.name
        p[K.textSize] = s.textSize.name
        p[K.lastTorch] = s.lastTorch
    }

    suspend fun reset() = context.settingsDataStore.edit { it.clear() }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(value: String?, fallback: T): T =
        runCatching { enumValueOf<T>(value.orEmpty()) }.getOrDefault(fallback)
}
