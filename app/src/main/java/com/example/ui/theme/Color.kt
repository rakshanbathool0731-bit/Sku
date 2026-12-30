package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Core Obsidian Sky Surfaces
val SkyVoid = Color(0xFF060A14)
val SkyNight = Color(0xFF0B1120)
val SkySurface = Color(0xFF10192D)
val SkySurfaceVariant = Color(0xFF16223B)
val SkySurfaceHigh = Color(0xFF1D2C4B)
val SkyOutline = Color(0xFF283B60)
val SkyOutlineSubtle = Color(0xFF1C2A46)

// Luminous Brand Accents
val SkyCyan = Color(0xFF5CE1FF)
val SkyCyanDeep = Color(0xFF005C73)
val SkyCyanContainer = Color(0xFF0A3244)
val SkyIris = Color(0xFF7C9EFF)
val SkyAurora = Color(0xFFB388FF)
val SkyMint = Color(0xFF34F5C5)
val SkyCoral = Color(0xFFFF7A8A)
val SkyAmber = Color(0xFFFFC857)
val SkyFrost = Color(0xFFE8F1FF)

// Content / Typography
val SkyTextPrimary = Color(0xFFF0F5FF)
val SkyTextSecondary = Color(0xFF9BB0D3)
val SkyTextTertiary = Color(0xFF677B9E)

// Semantic States
val SkyError = Color(0xFFFF6B7A)
val SkyErrorContainer = Color(0xFF4A1822)
val SkySuccess = Color(0xFF34E5B8)
val SkySuccessContainer = Color(0xFF0B3B31)

// Cursor Color Palette Presets
data class CursorPalette(
    val id: String,
    val label: String,
    val primary: Color,
    val secondary: Color,
    val glow: Color,
)

val CursorPalettes = listOf(
    CursorPalette(
        id = "sky_cyan",
        label = "Sky",
        primary = Color(0xFF5CE1FF),
        secondary = Color(0xFF7C9EFF),
        glow = Color(0xFF25B7FF),
    ),
    CursorPalette(
        id = "aurora_mint",
        label = "Aurora",
        primary = Color(0xFF34F5C5),
        secondary = Color(0xFF4FC3F7),
        glow = Color(0xFF00D6A0),
    ),
    CursorPalette(
        id = "cosmic_violet",
        label = "Nebula",
        primary = Color(0xFFC096FF),
        secondary = Color(0xFFFF7CE5),
        glow = Color(0xFF8C52FF),
    ),
    CursorPalette(
        id = "sunset_coral",
        label = "Horizon",
        primary = Color(0xFFFF7A8A),
        secondary = Color(0xFFFFB26B),
        glow = Color(0xFFFF4F6F),
    ),
    CursorPalette(
        id = "solar_amber",
        label = "Solar",
        primary = Color(0xFFFFD166),
        secondary = Color(0xFFFF8F4C),
        glow = Color(0xFFFFAE2B),
    ),
    CursorPalette(
        id = "frost_silver",
        label = "Frost",
        primary = Color(0xFFF2F6FF),
        secondary = Color(0xFF9EB4DB),
        glow = Color(0xFFD6E4FF),
    ),
)

fun findCursorPalette(id: String): CursorPalette =
    CursorPalettes.firstOrNull { it.id == id } ?: CursorPalettes.first()
