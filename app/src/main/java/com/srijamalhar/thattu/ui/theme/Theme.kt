package com.srijamalhar.thattu.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Scheme = darkColorScheme(
    primary = Brand.Yellow,
    onPrimary = Color(0xFF1D1600),
    secondary = Brand.Teal,
    onSecondary = Color(0xFF062A26),
    background = Brand.Background,
    onBackground = Brand.Ink,
    surface = Brand.Surface,
    onSurface = Brand.Ink,
    surfaceVariant = Brand.SurfaceHigh,
    onSurfaceVariant = Brand.Muted,
    outline = Brand.Outline,
    error = Verdict.Bad,
)

@Composable
fun ThattuTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = ThattuTypography, content = content)
}
