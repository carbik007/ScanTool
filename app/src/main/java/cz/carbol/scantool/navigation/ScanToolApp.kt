package cz.carbol.scantool.navigation

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import cz.carbol.scantool.data.history.HistoryViewModel
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cz.carbol.scantool.R
import cz.carbol.scantool.ui.screens.HistoryScreen
import cz.carbol.scantool.ui.screens.MagnifierScreen
import cz.carbol.scantool.ui.screens.OcrScreen
import cz.carbol.scantool.ui.screens.ScannerScreen
import cz.carbol.scantool.ui.screens.SettingsScreen
import cz.carbol.scantool.data.settings.SettingsViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private enum class Destination(val label: Int, val icon: ImageVector) {
    Magnifier(R.string.nav_magnifier, Icons.Rounded.Search),
    Scanner(R.string.nav_scanner, Icons.Rounded.QrCodeScanner),
    Ocr(R.string.nav_ocr, Icons.Rounded.TextFields),
    History(R.string.nav_history, Icons.Rounded.History),
    Settings(R.string.nav_settings, Icons.Rounded.Settings),
}

@Composable
fun ScanToolApp(settingsViewModel: SettingsViewModel) {
    val historyViewModel: HistoryViewModel = viewModel()
    var destination by remember { mutableStateOf(Destination.Magnifier) }
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    var sharedCameraZoom by remember { mutableFloatStateOf(settings.defaultMagnifierZoom) }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (!isLandscape) NavigationBar {
                Destination.entries.forEach { item ->
                    NavigationBarItem(
                        selected = destination == item,
                        onClick = { destination = item },
                        icon = { Icon(item.icon, contentDescription = stringResource(item.label)) },
                        label = { Text(stringResource(item.label), maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.onPrimary,
                            selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                            indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Row(Modifier.fillMaxSize().padding(padding)) {
            if (isLandscape) {
                Surface(
                    modifier = Modifier.fillMaxHeight().width(102.dp),
                    color = androidx.compose.material3.MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                    Destination.entries.forEach { item ->
                        NavigationRailItem(
                            modifier = Modifier.fillMaxWidth(),
                            selected = destination == item,
                            onClick = { destination = item },
                            icon = { Icon(item.icon, contentDescription = stringResource(item.label)) },
                            label = { Text(stringResource(item.label), maxLines = 1) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = androidx.compose.material3.MaterialTheme.colorScheme.onPrimary,
                                selectedTextColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                indicatorColor = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxSize()) {
                key(destination) {
                    when (destination) {
                        Destination.Magnifier -> MagnifierScreen(
                            settings = settings,
                            sharedZoom = sharedCameraZoom,
                            onSharedZoomChange = { sharedCameraZoom = it },
                            onSettingsChange = settingsViewModel::update,
                        )
                        Destination.Scanner -> ScannerScreen(
                            settings = settings,
                            sharedZoom = sharedCameraZoom,
                            onSharedZoomChange = { sharedCameraZoom = it },
                            onSettingsChange = settingsViewModel::update,
                            onScanCommitted = { value, format -> historyViewModel.add(value, format, settings.historyLimit, settings.autoTrimHistory) },
                        )
                        Destination.Ocr -> OcrScreen(
                            settings = settings,
                            sharedZoom = sharedCameraZoom,
                            onSharedZoomChange = { sharedCameraZoom = it },
                            onSaveToHistory = { text ->
                                historyViewModel.add(text, "OCR", settings.historyLimit, settings.autoTrimHistory)
                            },
                        )
                        Destination.History -> HistoryScreen(historyViewModel)
                        Destination.Settings -> SettingsScreen(settingsViewModel, historyViewModel)
                    }
                }
            }
        }
    }
}
