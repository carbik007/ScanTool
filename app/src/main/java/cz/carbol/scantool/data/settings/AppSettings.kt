package cz.carbol.scantool.data.settings

enum class AppLanguage { SYSTEM, CZECH, SLOVAK, POLISH, GERMAN, ENGLISH, SPANISH, FRENCH }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class AccentColor { GREEN, BLUE, ORANGE }
enum class TextSize { SMALL, NORMAL, LARGE }
enum class ScanWindowSize { SMALL, MEDIUM, LARGE, CUSTOM }
enum class MagnifierFilter { NORMAL, GRAYSCALE, NEGATIVE, HIGH_CONTRAST }

data class AppSettings(
    val language: AppLanguage = AppLanguage.SYSTEM,
    val scanWindowSize: ScanWindowSize = ScanWindowSize.MEDIUM,
    val customScanWindowScale: Float = 0.72f,
    val autoZoom: Boolean = true,
    val lockZoom: Boolean = true,
    val rememberTorch: Boolean = true,
    val autoOpenDetail: Boolean = true,
    val continuousScanning: Boolean = true,
    val ocrContinuousScanning: Boolean = true,
    val smartParserEnabled: Boolean = true,
    val autoOpenQrUrl: Boolean = false,
    val vibration: Boolean = true,
    val sound: Boolean = true,
    val speechRate: Float = 0.72f,
    val digitPauseMs: Int = 130,
    val enabledFormats: Set<String> = setOf("EAN_13", "EAN_8", "UPC_A", "UPC_E", "QR_CODE", "CODE_128", "CODE_39", "DATA_MATRIX"),
    val defaultMagnifierZoom: Float = 0f,
    val magnifierContrast: Float = 1f,
    val magnifierSharpness: Float = 0f,
    val magnifierBrightness: Float = 0f,
    val magnifierFilter: MagnifierFilter = MagnifierFilter.NORMAL,
    val savePhotos: Boolean = true,
    val photoQuality: Int = 92,
    val historyLimit: Int = 500,
    val autoTrimHistory: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentColor: AccentColor = AccentColor.GREEN,
    val textSize: TextSize = TextSize.NORMAL,
    val lastTorch: Boolean = false,
)
