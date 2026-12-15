package cz.carbol.scantool

import android.os.Bundle
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cz.carbol.scantool.data.settings.SettingsViewModel
import cz.carbol.scantool.data.settings.LanguageManager
import cz.carbol.scantool.navigation.ScanToolApp
import cz.carbol.scantool.ui.theme.ScanToolTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }
    private val settingsViewModel: SettingsViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by settingsViewModel.settings.collectAsState()
            ScanToolTheme(settings = settings) {
                ScanToolApp(settingsViewModel)
            }
        }
    }
}
