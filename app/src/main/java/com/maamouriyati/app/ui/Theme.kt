package com.maamouriyati.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Scheme = lightColorScheme(
    primary = Color(0xFF0B4A2E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD7EADF),
    onPrimaryContainer = Color(0xFF04271A),
    secondary = Color(0xFF8C6D1F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF7EBCB),
    onSecondaryContainer = Color(0xFF2C2200),
    tertiary = Color(0xFF3D6373),
    background = Color(0xFFFDFBF6),
    onBackground = Color(0xFF1A1C19),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1C19),
    surfaceVariant = Color(0xFFEDEFE9),
    onSurfaceVariant = Color(0xFF44483F),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    outline = Color(0xFFC6CAC1)
)

@Composable
fun MaamTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
