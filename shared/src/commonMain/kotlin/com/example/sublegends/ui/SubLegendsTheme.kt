package com.example.sublegends.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SubPalette {
    val Abyss = Color(0xFF06111C)
    val DeepSlate = Color(0xFF0C1E2E)
    val Panel = Color(0xFF132A3E)
    val PanelBorder = Color(0xFF214666)
    val FogTile = Color(0xFF0A1927)
    val SonarTile = Color(0xFF0E3B43)
    val MissileTile = Color(0xFF471F1D)
    val FirerTile = Color(0xFF1D3F5E)
    val SonarGlow = Color(0xFF2DD4BF)
    val MissileGlow = Color(0xFFF97316)
    val HitRed = Color(0xFFEF4444)
    val WallHazard = Color(0xFFE11D48)
    val Player1Color = Color(0xFF38BDF8)
    val Player2Color = Color(0xFFFB923C)
    val NorthWater = Color(0xFF102E46)
    val EastWater = Color(0xFF104139)
    val SouthWater = Color(0xFF44341B)
    val WestWater = Color(0xFF352544)
    val ReadyGreen = Color(0xFF22C55E)
    val TextPrimary = Color(0xFFE2E8F0)
    val TextMuted = Color(0xFF94A3B8)
}

private val SubDarkColorScheme = darkColorScheme(
    primary = SubPalette.Player1Color,
    secondary = SubPalette.SonarGlow,
    tertiary = SubPalette.MissileGlow,
    background = SubPalette.Abyss,
    surface = SubPalette.DeepSlate,
    surfaceVariant = SubPalette.Panel,
    onPrimary = Color(0xFF041421),
    onSecondary = Color(0xFF041A18),
    onBackground = SubPalette.TextPrimary,
    onSurface = SubPalette.TextPrimary,
    onSurfaceVariant = SubPalette.TextMuted,
    error = SubPalette.HitRed,
)

@Composable
fun SubLegendsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SubDarkColorScheme,
        content = content,
    )
}
