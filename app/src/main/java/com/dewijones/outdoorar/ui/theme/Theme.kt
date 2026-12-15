package com.dewijones.outdoorar.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val OutdoorArColorScheme =
    darkColorScheme(
        primary = Color(0xFF56D8C2),
        onPrimary = Color(0xFF04221D),
        secondary = Color(0xFFFFB74D),
        onSecondary = Color(0xFF281800),
        tertiary = Color(0xFF64B5F6),
        background = Color(0xFF0A1419),
        surface = Color(0xFF101F27),
        onBackground = Color(0xFFECF4F6),
        onSurface = Color(0xFFECF4F6),
    )

@Composable
fun OutdoorArTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OutdoorArColorScheme,
        content = content,
    )
}
