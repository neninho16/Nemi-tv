package com.nemi.tv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object NemiColors {
    val Bg = Color(0xFF0B0D14)
    val Surface = Color(0xFF151826)
    val Cyan = Color(0xFF00E5FF)
    val Purple = Color(0xFF8A2BE2)
    val Text = Color(0xFFF2F5FA)
    val Muted = Color(0xFF8B93A7)
    val Accent = Brush.linearGradient(listOf(Cyan, Purple))
}

@Composable
fun NemiTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = NemiColors.Cyan, secondary = NemiColors.Purple,
        background = NemiColors.Bg, surface = NemiColors.Surface,
        onBackground = NemiColors.Text, onSurface = NemiColors.Text
    ),
    content = content
)
