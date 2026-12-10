package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class JaniAccentPreset(
    val id: String,
    val label: String,
    val primary: Color,
    val secondary: Color,
    val hexPrimary: String,
    val hexSecondary: String
) {
    CYAN_GOLD("cyan_gold", "Jarvis Cyan & Gold", HoloCyan, HoloGold, "#00E5FF", "#FFB300"),
    GOLD_CORE("gold_core", "Solar Gold & Cyan", HoloGold, HoloCyan, "#FFB300", "#00E5FF"),
    EMERALD_CYBER("emerald", "Matrix Emerald", HoloEmerald, HoloCyan, "#00E676", "#00E5FF"),
    CRIMSON_OVERDRIVE("crimson", "Crimson Overdrive", HoloCrimson, HoloGold, "#FF3D57", "#FFB300"),
    VIOLET_NEURAL("violet", "Quantum Violet", HoloViolet, HoloCyan, "#B388FF", "#00E5FF");

    companion object {
        fun fromId(id: String): JaniAccentPreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: CYAN_GOLD
    }
}

@Composable
fun JaniTheme(
    accentPreset: JaniAccentPreset = JaniAccentPreset.CYAN_GOLD,
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = accentPreset.primary,
        onPrimary = HoloVoidBlack,
        primaryContainer = accentPreset.primary.copy(alpha = 0.18f),
        onPrimaryContainer = HoloTextPrimary,
        secondary = accentPreset.secondary,
        onSecondary = HoloVoidBlack,
        secondaryContainer = accentPreset.secondary.copy(alpha = 0.16f),
        onSecondaryContainer = HoloGoldSoft,
        tertiary = HoloElectricBlue,
        onTertiary = HoloTextPrimary,
        background = HoloVoidBlack,
        onBackground = HoloTextPrimary,
        surface = HoloSurface,
        onSurface = HoloTextPrimary,
        surfaceVariant = HoloSurfaceVariant,
        onSurfaceVariant = HoloTextSecondary,
        outline = accentPreset.primary.copy(alpha = 0.42f),
        outlineVariant = HoloSurfaceElevated,
        error = HoloError,
        onError = HoloVoidBlack
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = JaniTypography,
        content = content
    )
}
