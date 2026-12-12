package com.lena.study.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Lena 暖纸酒红标志配色
val PaperBgLight = Color(0xFFF6F1EA)
val PaperPanelLight = Color(0xFFFBF8F3)
val InkLight = Color(0xFF231D22)
val MutedLight = Color(0xFF6B5F66)
val WineLight = Color(0xFF7B2D43)
val WineSoftLight = Color(0xFFF3E2E7)
val OkLight = Color(0xFF1F7A4D)
val WarnLight = Color(0xFF966200)
val BadLight = Color(0xFFB33245)
val WxBgLight = Color(0xFFEDEDED)
val WxBubbleSelfLight = Color(0xFF95EC69)
val WxGreenLight = Color(0xFF07C160)

val PaperBgDark = Color(0xFF0E0D12)
val PaperPanelDark = Color(0xFF17141E)
val InkDark = Color(0xFFF1ECE7)
val MutedDark = Color(0xFFA99DA6)
val WineDark = Color(0xFFE07B95)
val WineSoftDark = Color(0xFF331D26)
val OkDark = Color(0xFF4FD08B)
val WarnDark = Color(0xFFE8B44C)
val BadDark = Color(0xFFF06C7D)
val WxBgDark = Color(0xFF111111)
val WxBubbleSelfDark = Color(0xFF2B6F4A)
val WxGreenDark = Color(0xFF38C27A)

private val LightColors = lightColorScheme(
    primary = WineLight,
    onPrimary = Color.White,
    primaryContainer = WineSoftLight,
    onPrimaryContainer = WineLight,
    secondary = OkLight,
    onSecondary = Color.White,
    background = PaperBgLight,
    onBackground = InkLight,
    surface = PaperPanelLight,
    onSurface = InkLight,
    surfaceVariant = Color(0xFFEDE5DC),
    onSurfaceVariant = MutedLight,
    outline = Color(0xFFDCD2C8),
    error = BadLight,
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = WineDark,
    onPrimary = Color(0xFF250B14),
    primaryContainer = WineSoftDark,
    onPrimaryContainer = Color(0xFFF7D7E0),
    secondary = OkDark,
    onSecondary = Color(0xFF072113),
    background = PaperBgDark,
    onBackground = InkDark,
    surface = PaperPanelDark,
    onSurface = InkDark,
    surfaceVariant = Color(0xFF221E2C),
    onSurfaceVariant = MutedDark,
    outline = Color(0xFF352F42),
    error = BadDark,
    onError = Color(0xFF2D0B12),
)

@Composable
fun LenaTheme(
    themeMode: String,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content,
    )
}
