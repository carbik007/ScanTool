package cz.carbol.scantool

import android.os.Bundle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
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
                StartupUpdateCheck()
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun StartupUpdateCheck() {
    var checked by rememberSaveable { mutableStateOf(false) }
    var available by rememberSaveable { mutableStateOf<String?>(null) }
    val uriHandler = LocalUriHandler.current
    LaunchedEffect(Unit) {
        if (!checked) {
            available = latestUpdate(BuildConfig.VERSION_NAME)
            checked = true
        }
    }
    available?.let { tag ->
        AlertDialog(
            onDismissRequest = { available = null },
            title = { Text(stringResource(R.string.update_available_title)) },
            text = { Text(stringResource(R.string.update_available_message, tag.removePrefix("v"))) },
            confirmButton = {
                TextButton(onClick = {
                    available = null
                    try {
                        uriHandler.openUri("https://github.com/carbik007/ScanTool/releases/download/$tag/ScanTool-${tag.removePrefix("v")}.apk")
                    } catch (_: IllegalArgumentException) {
                        // No browser available.
                    }
                }) { Text(stringResource(R.string.update_open_release)) }
            },
            dismissButton = {
                TextButton(onClick = { available = null }) { Text(stringResource(R.string.update_later)) }
            }
        )
    }
}

private suspend fun latestUpdate(installed: String): String? = withContext(Dispatchers.IO) {
    try {
        val connection = URL("https://api.github.com/repos/carbik007/ScanTool/releases/latest")
            .openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 4000
            connection.readTimeout = 4000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val release = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            val tag = release.optString("tag_name")
            if (release.optBoolean("draft") || release.optBoolean("prerelease") ||
                !isNewerScanToolVersion(tag, installed)) return@withContext null
            val assets = release.optJSONArray("assets") ?: return@withContext null
            val apk = "ScanTool-${tag.removePrefix("v")}.apk"
            tag.takeIf { (0 until assets.length()).any { i ->
                assets.optJSONObject(i)?.optString("name") == apk
            } }
        } finally {
            connection.disconnect()
        }
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        null
    }
}

internal fun isNewerScanToolVersion(tag: String, installed: String): Boolean {
    val pattern = Regex("""[0-9]{1,9}\.[0-9]{1,9}\.[0-9]{1,9}""")
    val candidate = tag.removePrefix("v")
    if (!pattern.matches(candidate) || !pattern.matches(installed)) return false
    val newer = candidate.split('.').map { it.toInt() }
    val current = installed.split('.').map { it.toInt() }
    for (i in 0..2) {
        if (newer[i] != current[i]) return newer[i] > current[i]
    }
    return false
}
