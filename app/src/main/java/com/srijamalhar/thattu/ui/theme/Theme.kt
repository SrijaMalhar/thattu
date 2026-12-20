package com.srijamalhar.thattu.ui.theme

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkScheme = darkColorScheme(
    primary = Brand.Yellow,
    onPrimary = Brand.OnYellow,
    secondary = Dark.Teal,
    onSecondary = Color(0xFF062A26),
    background = Dark.Background,
    onBackground = Dark.Ink,
    surface = Dark.Surface,
    onSurface = Dark.Ink,
    surfaceVariant = Dark.SurfaceHigh,
    onSurfaceVariant = Dark.Muted,
    outline = Dark.Outline,
    error = Verdict.Bad,
)

private val LightScheme = lightColorScheme(
    primary = Brand.Yellow,
    onPrimary = Brand.OnYellow,
    secondary = Light.Teal,
    onSecondary = Color.White,
    background = Light.Background,
    onBackground = Light.Ink,
    surface = Light.Surface,
    onSurface = Light.Ink,
    surfaceVariant = Light.SurfaceHigh,
    onSurfaceVariant = Light.Muted,
    outline = Light.Outline,
    error = Color(0xFFB91C1C),
)

@Composable
fun ThattuTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (ThemeMode.light) LightScheme else DarkScheme, typography = ThattuTypography, content = content)
}

/** Remembers the palette between launches. */
object ThemeChoice {
    private const val PREFS = "thattu_prefs"
    private const val KEY = "light_theme"

    fun load(context: Context) {
        ThemeMode.light = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)
    }

    fun set(context: Context, light: Boolean) {
        ThemeMode.light = light
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, light).apply()
    }
}
