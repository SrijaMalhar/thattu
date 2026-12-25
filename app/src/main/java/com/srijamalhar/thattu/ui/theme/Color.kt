package com.srijamalhar.thattu.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Which palette is showing. Snapshot state, so every screen, and every Canvas that reads a [Brand]
 * colour while drawing, repaints the moment it flips. Kept in shared preferences by [ThemeChoice].
 */
object ThemeMode {
    var light by mutableStateOf(false)
}

/** The two palettes. Dark is the original look; light is warm paper for bright sites and sunlight (spec C6). */
internal object Dark {
    val Background = Color(0xFF0B232B)
    val Surface = Color(0xFF0F2C35)
    val SurfaceHigh = Color(0xFF13404B)
    val Outline = Color(0xFF1D4A56)
    val Ink = Color(0xFFF2FBF9)
    val Muted = Color(0xFFA9C9C3)
    val Teal = Color(0xFF2BB5A3)
    val Orange = Color(0xFFF97316)
    val Heading = Color(0xFFF5B700)
}

internal object Light {
    val Background = Color(0xFFF7F3EA)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceHigh = Color(0xFFEAE3D2)
    val Outline = Color(0xFFC9BFA8)
    val Ink = Color(0xFF0B232B)
    val Muted = Color(0xFF4A625D)
    val Teal = Color(0xFF0B7568)
    val Orange = Color(0xFFC2410C)
    val Heading = Color(0xFF8A5A00)
}

object Brand {
    val Background get() = if (ThemeMode.light) Light.Background else Dark.Background
    val Surface get() = if (ThemeMode.light) Light.Surface else Dark.Surface
    val SurfaceHigh get() = if (ThemeMode.light) Light.SurfaceHigh else Dark.SurfaceHigh
    val Outline get() = if (ThemeMode.light) Light.Outline else Dark.Outline
    val Ink get() = if (ThemeMode.light) Light.Ink else Dark.Ink
    val Muted get() = if (ThemeMode.light) Light.Muted else Dark.Muted
    val Teal get() = if (ThemeMode.light) Light.Teal else Dark.Teal
    val Orange get() = if (ThemeMode.light) Light.Orange else Dark.Orange

    /** Yellow for text: deep amber on paper, where bright yellow would be unreadable. */
    val Heading get() = if (ThemeMode.light) Light.Heading else Dark.Heading

    /** Bright yellow for fills and camera overlays, the same in both palettes. */
    val Yellow = Color(0xFFF5B700)
    val OnYellow = Color(0xFF1D1600)

    /** Text on a solid red or green verdict chip, light in both palettes. */
    val OnStrong = Color(0xFFF2FBF9)

    val Tile = Color(0xFFF6ECD9)
    val Grout = Color(0xFFD9C7A6)
}

/** Colours that carry a verdict, used the same way on every screen. */
object Verdict {
    val Good = Color(0xFF22C55E)
    val Warn = Color(0xFFEAB308)
    val Bad = Color(0xFFEF4444)
    val Neutral = Color(0xFF64748B)
}
