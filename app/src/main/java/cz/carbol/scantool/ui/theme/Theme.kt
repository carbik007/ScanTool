package cz.carbol.scantool.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import cz.carbol.scantool.data.settings.AccentColor
import cz.carbol.scantool.data.settings.AppSettings
import cz.carbol.scantool.data.settings.ThemeMode
import cz.carbol.scantool.data.settings.TextSize

@Composable
fun ScanToolTheme(settings: AppSettings = AppSettings(), content: @Composable () -> Unit) {
    val dark = when(settings.themeMode){ ThemeMode.DARK->true; ThemeMode.LIGHT->false; ThemeMode.SYSTEM->isSystemInDarkTheme() }
    val primary = when(settings.accentColor){ AccentColor.GREEN->Color(0xFF72E85B); AccentColor.BLUE->Color(0xFF55A8FF); AccentColor.ORANGE->Color(0xFFFFA64D) }
    val scheme = if(dark) darkColorScheme(primary=primary,onPrimary=Color.Black,background=Color(0xFF080B0D),surface=Color(0xFF111619),surfaceVariant=Color(0xFF1A2226),onBackground=Color(0xFFF1F5F2),onSurface=Color(0xFFF1F5F2)) else lightColorScheme(primary=primary.copy(red=(primary.red*.72f)),onPrimary=Color.White,background=Color(0xFFF4F7F5),surface=Color.White,surfaceVariant=Color(0xFFE7ECE9),onBackground=Color(0xFF111512),onSurface=Color(0xFF111512))
    val scale=when(settings.textSize){TextSize.SMALL->.90f;TextSize.NORMAL->1f;TextSize.LARGE->1.14f}
    val typography=Typography.copy(bodyLarge=Typography.bodyLarge.copy(fontSize=Typography.bodyLarge.fontSize*scale),bodyMedium=Typography.bodyMedium.copy(fontSize=Typography.bodyMedium.fontSize*scale),titleMedium=Typography.titleMedium.copy(fontSize=Typography.titleMedium.fontSize*scale),labelLarge=Typography.labelLarge.copy(fontSize=Typography.labelLarge.fontSize*scale))
    MaterialTheme(colorScheme=scheme,typography=typography,content=content)
}
