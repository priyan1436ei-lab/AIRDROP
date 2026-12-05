package com.example.airdropandroid.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val AirDropBlue = Color(0xFF0A84FF)
val AirDropBlueSoft = Color(0xFF409CFF)
val AirDropGreen = Color(0xFF30D158)
val AirDropRed = Color(0xFFFF453A)
val AirDropBackground = Color(0xFF05070B)
val AirDropSurface = Color(0xFF12151C)
val AirDropSurfaceElevated = Color(0xFF1C202A)
val AirDropOutline = Color(0xFF2C313F)
val AirDropTextPrimary = Color(0xFFF5F7FA)
val AirDropTextSecondary = Color(0xFF939AA8)

private val AirDropDarkColorScheme = darkColorScheme(
    primary = AirDropBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0D2847),
    onPrimaryContainer = AirDropBlueSoft,
    secondary = AirDropGreen,
    onSecondary = Color(0xFF04210C),
    secondaryContainer = Color(0xFF0F2E1A),
    onSecondaryContainer = AirDropGreen,
    error = AirDropRed,
    onError = Color.White,
    errorContainer = Color(0xFF3B1514),
    onErrorContainer = Color(0xFFFFB4AB),
    background = AirDropBackground,
    onBackground = AirDropTextPrimary,
    surface = AirDropSurface,
    onSurface = AirDropTextPrimary,
    surfaceVariant = AirDropSurfaceElevated,
    onSurfaceVariant = AirDropTextSecondary,
    outline = AirDropOutline
)

private val AirDropTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun AirDropTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AirDropDarkColorScheme,
        typography = AirDropTypography,
        content = content
    )
}
