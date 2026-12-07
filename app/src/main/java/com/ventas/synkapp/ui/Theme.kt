package com.ventas.synkapp.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SynkColors = lightColorScheme(
    primary = Color(0xFF00695C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB2DFDB),
    onPrimaryContainer = Color(0xFF00201C),
    secondary = Color(0xFF4A6360),
    tertiary = Color(0xFF456179)
)

@Composable
fun SynkTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SynkColors, content = content)
}
