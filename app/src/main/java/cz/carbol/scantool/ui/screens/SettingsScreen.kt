package cz.carbol.scantool.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.app.Activity
import androidx.compose.ui.res.stringResource
import cz.carbol.scantool.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.carbol.scantool.BuildConfig
import cz.carbol.scantool.data.history.HistoryExport
import cz.carbol.scantool.data.history.HistoryViewModel
import cz.carbol.scantool.data.settings.*
import cz.carbol.scantool.ui.components.ScanToolHeader
import cz.carbol.scantool.ui.performScanVibration
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun SettingsScreen(settingsViewModel: SettingsViewModel, historyViewModel: HistoryViewModel) {
    val context = LocalContext.current
    val s by settingsViewModel.settings.collectAsState()
    val history by historyViewModel.items.collectAsState()
    var expanded by remember { mutableStateOf("") }
    var pendingExport by remember { mutableStateOf("csv") }
    val sectionScanning = stringResource(R.string.settings_scanning)
    val sectionMagnifier = stringResource(R.string.settings_magnifier)
    val sectionOcr = stringResource(R.string.settings_ocr)
    val sectionHistory = stringResource(R.string.settings_history)
    val sectionLanguage = stringResource(R.string.settings_language_section)
    val sectionAppearance = stringResource(R.string.settings_appearance_section)
    val sectionBackup = stringResource(R.string.settings_backup_diagnostics)
    val sectionDonate = stringResource(R.string.settings_donate_section)
    val sectionAbout = stringResource(R.string.settings_about)

    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        context.contentResolver.openOutputStream(uri)?.use { out ->
            if (pendingExport == "xlsx") HistoryExport.writeXlsx(history, out) else out.write(HistoryExport.csv(history).toByteArray())
        }
        Toast.makeText(context, context.getString(R.string.settings_export_saved), Toast.LENGTH_SHORT).show()
    }
    val importCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { historyViewModel.importCsv(it.readText()) }
    }
    val backupSettings = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        context.contentResolver.openOutputStream(uri)?.use { it.write(settingsToJson(s).toByteArray()) }
    }
    val restoreSettings = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader -> parseSettings(reader.readText())?.let { restored -> settingsViewModel.replace(restored) } }
    }

    Column(Modifier.fillMaxSize()) {
        ScanToolHeader(stringResource(R.string.settings_title), stringResource(R.string.settings_auto_save))
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            item { Section(sectionScanning, Icons.Rounded.QrCodeScanner, expanded) { expanded = if (expanded == sectionScanning) "" else sectionScanning } }
            if (expanded == sectionScanning) item {
                SettingsPanel {
                    ChoiceRow(stringResource(R.string.settings_scan_window_size), ScanWindowSize.entries, s.scanWindowSize) { settingsViewModel.update { x -> x.copy(scanWindowSize = it) } }
                    if (s.scanWindowSize == ScanWindowSize.CUSTOM) SliderRow(stringResource(R.string.settings_custom_window_size), s.customScanWindowScale, .35f..0.95f) { settingsViewModel.update { x -> x.copy(customScanWindowScale = it) } }
                    ToggleRow(stringResource(R.string.settings_auto_zoom), s.autoZoom) { settingsViewModel.update { x -> x.copy(autoZoom = it) } }
                    ToggleRow(stringResource(R.string.settings_lock_zoom), s.lockZoom) { settingsViewModel.update { x -> x.copy(lockZoom = it) } }
                    ToggleRow(stringResource(R.string.settings_remember_torch), s.rememberTorch) { settingsViewModel.update { x -> x.copy(rememberTorch = it) } }
                    ToggleRow(stringResource(R.string.settings_auto_open_detail), s.autoOpenDetail) { settingsViewModel.update { x -> x.copy(autoOpenDetail = it) } }
                    ToggleRow(stringResource(R.string.settings_continuous_scan), s.continuousScanning) { settingsViewModel.update { x -> x.copy(continuousScanning = it) } }
                    ToggleRow(stringResource(R.string.settings_auto_open_qr), s.autoOpenQrUrl) { settingsViewModel.update { x -> x.copy(autoOpenQrUrl = it) } }
                    ToggleRow(stringResource(R.string.settings_vibration), s.vibration) { settingsViewModel.update { x -> x.copy(vibration = it) } }
                    ToggleRow(stringResource(R.string.settings_sound), s.sound) { settingsViewModel.update { x -> x.copy(sound = it) } }
                    SliderRow(stringResource(R.string.settings_speech_rate), s.speechRate, .35f..1.4f) { settingsViewModel.update { x -> x.copy(speechRate = it) } }
                    SliderRow(stringResource(R.string.settings_digit_pause), s.digitPauseMs.toFloat(), 0f..500f) { settingsViewModel.update { x -> x.copy(digitPauseMs = it.toInt()) } }
                    Text(stringResource(R.string.settings_code_types), style = MaterialTheme.typography.titleSmall)
                    listOf("EAN_13","EAN_8","UPC_A","UPC_E","QR_CODE","CODE_128","CODE_39","DATA_MATRIX").forEach { f ->
                        ToggleRow(f.replace('_','-'), f in s.enabledFormats) { enabled -> settingsViewModel.update { x -> x.copy(enabledFormats = if (enabled) x.enabledFormats + f else x.enabledFormats - f) } }
                    }
                    Button(onClick = { testFeedback(context, s.vibration, s.sound) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_test_feedback)) }
                }
            }

            item { Section(sectionMagnifier, Icons.Rounded.Search, expanded) { expanded = if (expanded == sectionMagnifier) "" else sectionMagnifier } }
            if (expanded == sectionMagnifier) item {
                SettingsPanel {
                    SliderRow(stringResource(R.string.settings_default_zoom), s.defaultMagnifierZoom, 0f..1f) { settingsViewModel.update { x -> x.copy(defaultMagnifierZoom = it) } }
                    SliderRow(stringResource(R.string.settings_contrast), s.magnifierContrast, .5f..2f) { settingsViewModel.update { x -> x.copy(magnifierContrast = it) } }
                    SliderRow(stringResource(R.string.settings_sharpness), s.magnifierSharpness, 0f..1f) { settingsViewModel.update { x -> x.copy(magnifierSharpness = it) } }
                    SliderRow(stringResource(R.string.settings_brightness), s.magnifierBrightness, -.5f..5f) { settingsViewModel.update { x -> x.copy(magnifierBrightness = it) } }
                    ChoiceRow(stringResource(R.string.settings_color_filter), MagnifierFilter.entries, s.magnifierFilter) { settingsViewModel.update { x -> x.copy(magnifierFilter = it) } }
                    ToggleRow(stringResource(R.string.settings_save_photos), s.savePhotos) { settingsViewModel.update { x -> x.copy(savePhotos = it) } }
                    SliderRow(stringResource(R.string.settings_photo_quality), s.photoQuality.toFloat(), 50f..100f) { settingsViewModel.update { x -> x.copy(photoQuality = it.toInt()) } }
                }
            }

            item { Section(sectionOcr, Icons.Rounded.TextFields, expanded) { expanded = if (expanded == sectionOcr) "" else sectionOcr } }
            if (expanded == sectionOcr) item {
                SettingsPanel {
                    ToggleRow(stringResource(R.string.settings_ocr_continuous_scan), s.ocrContinuousScanning) {
                        settingsViewModel.update { x -> x.copy(ocrContinuousScanning = it) }
                    }
                    Text(
                        stringResource(R.string.settings_ocr_continuous_scan_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ToggleRow(stringResource(R.string.settings_smart_parser), s.smartParserEnabled) {
                        settingsViewModel.update { x -> x.copy(smartParserEnabled = it) }
                    }
                    Text(
                        stringResource(R.string.settings_smart_parser_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item { Section(sectionHistory, Icons.Rounded.History, expanded) { expanded = if (expanded == sectionHistory) "" else sectionHistory } }
            if (expanded == sectionHistory) item {
                SettingsPanel {
                    ChoiceRow(stringResource(R.string.settings_history_limit), listOf(100,500,1000,0), s.historyLimit) { settingsViewModel.update { x -> x.copy(historyLimit = it) } }
                    ToggleRow(stringResource(R.string.settings_auto_trim), s.autoTrimHistory) { settingsViewModel.update { x -> x.copy(autoTrimHistory = it) } }
                    Button(onClick = { pendingExport="csv"; createDocument.launch("ScanTool_historie.csv") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_export_csv)) }
                    Button(onClick = { pendingExport="xlsx"; createDocument.launch("ScanTool_historie.xlsx") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_export_xlsx)) }
                    OutlinedButton(onClick = { importCsv.launch(arrayOf("text/csv","text/plain")) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_import_history)) }
                    OutlinedButton(onClick = { historyViewModel.clear() }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.history_clear)) }
                }
            }

            item {
                Section(
                    title = sectionLanguage,
                    icon = Icons.Rounded.Language,
                    expanded = expanded,
                    subtitle = languageDisplayName(s.language),
                    onClick = { expanded = if (expanded == sectionLanguage) "" else sectionLanguage },
                )
            }
            if (expanded == sectionLanguage) item {
                LanguageSettingsPanel(selected = s.language) { language ->
                    if (language != s.language) {
                        LanguageManager.persist(context, language)
                        settingsViewModel.update { x -> x.copy(language = language) }
                        (context as? Activity)?.recreate()
                    }
                }
            }

            item { Section(sectionAppearance, Icons.Rounded.Palette, expanded) { expanded = if (expanded == sectionAppearance) "" else sectionAppearance } }
            if (expanded == sectionAppearance) item {
                SettingsPanel {
                    ChoiceRow(stringResource(R.string.settings_theme), ThemeMode.entries, s.themeMode) { settingsViewModel.update { x -> x.copy(themeMode = it) } }
                    ChoiceRow(stringResource(R.string.settings_accent_color), AccentColor.entries, s.accentColor) { settingsViewModel.update { x -> x.copy(accentColor = it) } }
                    ChoiceRow(stringResource(R.string.settings_text_size), TextSize.entries, s.textSize) { settingsViewModel.update { x -> x.copy(textSize = it) } }
                }
            }

            item { Section(sectionBackup, Icons.Rounded.Build, expanded) { expanded = if (expanded == sectionBackup) "" else sectionBackup } }
            if (expanded == sectionBackup) item {
                SettingsPanel {
                    Button(onClick = { backupSettings.launch("ScanTool_nastaveni.json") }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_backup)) }
                    OutlinedButton(onClick = { restoreSettings.launch(arrayOf("application/json","text/plain")) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_restore)) }
                    Text(stringResource(R.string.settings_camera_diagnostics), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.settings_android_version, Build.VERSION.RELEASE, Build.VERSION.SDK_INT))
                    Text(stringResource(R.string.settings_device, Build.MANUFACTURER, Build.MODEL))
                    Text(stringResource(R.string.settings_current_zoom, s.defaultMagnifierZoom))
                    Text(stringResource(R.string.settings_camera_runtime_info))
                    OutlinedButton(onClick = { settingsViewModel.reset() }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_reset)) }
                }
            }

            item { Section(sectionDonate, Icons.Rounded.Favorite, expanded) { expanded = if (expanded == sectionDonate) "" else sectionDonate } }
            if (expanded == sectionDonate) item {
                SettingsPanel {
                    Text(stringResource(R.string.settings_donate_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.settings_donate_description))
                    Button(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PAYPAL_DONATE_URL))
                            runCatching { context.startActivity(intent) }
                                .onFailure {
                                    Toast.makeText(context, context.getString(R.string.settings_donate_unavailable), Toast.LENGTH_SHORT).show()
                                }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Favorite, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_donate_button))
                    }
                    Text(
                        stringResource(R.string.settings_donate_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item { Section(sectionAbout, Icons.Rounded.Info, expanded) { expanded = if (expanded == sectionAbout) "" else sectionAbout } }
            if (expanded == sectionAbout) item {
                SettingsPanel {
                    Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.settings_author))
                    Text(stringResource(R.string.settings_technical))
                    Text(stringResource(R.string.settings_license))
                    Text(stringResource(R.string.settings_changes))
                    Text(stringResource(R.string.settings_github_updates))
                    Button(onClick = {
                        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                        intent.putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.settings_feedback_subject))
                        runCatching { context.startActivity(intent) }
                    }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.settings_feedback)) }
                    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
                    OutlinedButton(onClick = { uriHandler.openUri("https://github.com/carbik007/ScanTool/releases/latest") }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.settings_github_releases))
                    }
                }
            }
        }
    }
}

@Composable private fun Section(title:String, icon: androidx.compose.ui.graphics.vector.ImageVector, expanded:String, subtitle:String?=null, onClick:()->Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick=onClick), shape=RoundedCornerShape(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment=Alignment.CenterVertically) {
            Icon(icon,null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title,style=MaterialTheme.typography.titleMedium)
                subtitle?.let { Text(it,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Icon(if(expanded==title) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,null)
        }
    }
}
@Composable private fun SettingsPanel(content:@Composable ColumnScope.()->Unit) { Card(Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp)){ Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content) } }
@Composable private fun ToggleRow(title:String, checked:Boolean, onChange:(Boolean)->Unit){ Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){ Text(title,Modifier.weight(1f)); Switch(checked,onChange) } }
@Composable private fun SliderRow(title:String,value:Float,range:ClosedFloatingPointRange<Float>,onChange:(Float)->Unit){ Column{ Text("$title: ${"%.1f".format(value)}"); Slider(value,onChange,valueRange=range) } }
@Composable
private fun LanguageSettingsPanel(selected: AppLanguage, onSelect: (AppLanguage) -> Unit) {
    val flags = mapOf(
        AppLanguage.SYSTEM to "🌐",
        AppLanguage.CZECH to "🇨🇿",
        AppLanguage.SLOVAK to "🇸🇰",
        AppLanguage.POLISH to "🇵🇱",
        AppLanguage.GERMAN to "🇩🇪",
        AppLanguage.ENGLISH to "🇬🇧",
        AppLanguage.SPANISH to "🇪🇸",
        AppLanguage.FRENCH to "🇫🇷",
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            AppLanguage.entries.forEachIndexed { index, language ->
                val isSelected = language == selected
                Row(
                    Modifier.fillMaxWidth()
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = .55f) else Color.Transparent,
                            RoundedCornerShape(14.dp),
                        )
                        .clickable { onSelect(language) }
                        .padding(horizontal = 12.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(flags.getValue(language), fontSize = 25.sp, modifier = Modifier.width(46.dp))
                    Text(
                        languageDisplayName(language),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    )
                    if (isSelected) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = stringResource(R.string.language_selected),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (index < AppLanguage.entries.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 58.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .55f),
                    )
                }
            }
            Text(
                stringResource(R.string.settings_language_description),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun languageDisplayName(language: AppLanguage): String = when (language) {
    AppLanguage.SYSTEM -> stringResource(R.string.language_system)
    AppLanguage.CZECH -> "Čeština"
    AppLanguage.SLOVAK -> "Slovenčina"
    AppLanguage.POLISH -> "Polski"
    AppLanguage.GERMAN -> "Deutsch"
    AppLanguage.ENGLISH -> "English"
    AppLanguage.SPANISH -> "Español"
    AppLanguage.FRENCH -> "Français"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(
    title: String,
    values: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            values.forEach { value ->
                val label = when (value) {
                    is Int -> if (value == 0) stringResource(R.string.settings_unlimited) else value.toString()
                    ThemeMode.SYSTEM -> stringResource(R.string.choice_system)
                    ThemeMode.LIGHT -> stringResource(R.string.choice_light)
                    ThemeMode.DARK -> stringResource(R.string.choice_dark)
                    AccentColor.GREEN -> stringResource(R.string.choice_green)
                    AccentColor.BLUE -> stringResource(R.string.choice_blue)
                    AccentColor.ORANGE -> stringResource(R.string.choice_orange)
                    TextSize.SMALL -> stringResource(R.string.choice_small)
                    TextSize.NORMAL -> stringResource(R.string.choice_normal)
                    TextSize.LARGE -> stringResource(R.string.choice_large)
                    ScanWindowSize.SMALL -> stringResource(R.string.choice_small)
                    ScanWindowSize.MEDIUM -> stringResource(R.string.choice_medium)
                    ScanWindowSize.LARGE -> stringResource(R.string.choice_large)
                    ScanWindowSize.CUSTOM -> stringResource(R.string.choice_custom)
                    MagnifierFilter.NORMAL -> stringResource(R.string.choice_normal)
                    MagnifierFilter.GRAYSCALE -> stringResource(R.string.choice_grayscale)
                    MagnifierFilter.NEGATIVE -> stringResource(R.string.choice_negative)
                    MagnifierFilter.HIGH_CONTRAST -> stringResource(R.string.choice_high_contrast)
                    is Enum<*> -> value.name.replace('_', ' ')
                    else -> value.toString().replace('_', ' ')
                }
                FilterChip(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    label = { Text(label) },
                )
            }
        }
    }
}

private fun testFeedback(context: android.content.Context, vibration: Boolean, sound: Boolean) {
    if (vibration) performScanVibration(context, strong = true)
    if (sound) {
        android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 70).apply {
            startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 150)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ release() }, 220L)
        }
    }
}

private fun settingsToJson(s:AppSettings)=AppSettings::class.java.declaredFields.filter{!java.lang.reflect.Modifier.isStatic(it.modifiers)}.joinToString(prefix="{",postfix="}"){it.isAccessible=true; "\"${it.name}\":\"${it.get(s)}\""}
private fun parseSettings(text: String): AppSettings? = runCatching {
    fun value(key: String): String? {
        val pattern = "\"" + Regex.escape(key) + "\":\"([^\"]*)"
        return Regex(pattern).find(text)?.groupValues?.getOrNull(1)
    }

    AppSettings(
        language = value("language")?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.SYSTEM,
        autoZoom = value("autoZoom")?.toBooleanStrictOrNull() ?: true,
        lockZoom = value("lockZoom")?.toBooleanStrictOrNull() ?: true,
        rememberTorch = value("rememberTorch")?.toBooleanStrictOrNull() ?: true,
        vibration = value("vibration")?.toBooleanStrictOrNull() ?: true,
        sound = value("sound")?.toBooleanStrictOrNull() ?: true,
        themeMode = value("themeMode")
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM,
        accentColor = value("accentColor")
            ?.let { runCatching { AccentColor.valueOf(it) }.getOrNull() }
            ?: AccentColor.GREEN,
        textSize = value("textSize")
            ?.let { runCatching { TextSize.valueOf(it) }.getOrNull() }
            ?: TextSize.NORMAL,
        historyLimit = value("historyLimit")?.toIntOrNull() ?: 500,
        ocrContinuousScanning = value("ocrContinuousScanning")?.toBooleanStrictOrNull() ?: true,
        smartParserEnabled = value("smartParserEnabled")?.toBooleanStrictOrNull() ?: true,
    )
}.getOrNull()

private const val PAYPAL_DONATE_URL = "https://www.paypal.com/donate?hosted_button_id=JNVXC647V7PP8"
