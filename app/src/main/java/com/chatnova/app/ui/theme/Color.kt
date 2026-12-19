package com.chatnova.app.ui.theme

import androidx.compose.ui.graphics.Color

// Brand colours: deep rich red as the main colour, soft yellow as the accent, neutral surfaces.
val DeepRed = Color(0xFF9B1C1C)
val Red = Color(0xFFB91C1C)
val DeepRedDark = Color(0xFF7F1D1D)
val SoftYellow = Color(0xFFFDE68A)
val WarmYellow = Color(0xFFFBBF24)
val White = Color(0xFFFFFFFF)

// Gradient used for headers and the logo area (deep red -> red -> warm yellow).
val GradientStart = DeepRed
val GradientMid = Red
val GradientEnd = WarmYellow

// Light mode
val LightPrimary = DeepRed
val LightOnPrimaryContainer = Color(0xFF5C1010)
val LightPrimaryContainer = Color(0xFFFBE4E2)
val LightSecondary = SoftYellow
val LightOnSecondary = Color(0xFF3D2B00)
val LightOnSecondaryContainer = Color(0xFF4A3500)
val LightSecondaryContainer = Color(0xFFFEF3C7)
val LightTertiary = Color(0xFFB45309)
val LightTertiaryContainer = Color(0xFFFFF4CC)
val LightOnTertiaryContainer = Color(0xFF5A3800)
val LightBackground = Color(0xFFFFFBF8)
val LightSurface = White
val LightSurfaceVariant = Color(0xFFF2EAEA)
val LightOnSurface = Color(0xFF1F1A1A)
val LightOnSurfaceVariant = Color(0xFF4D4343)

// Dark mode
val DarkBackground = Color(0xFF151111)
val DarkSurface = Color(0xFF1E1A1A)
val DarkSurfaceVariant = Color(0xFF2D2727)
val DarkPrimary = Color(0xFFFFB4AB)
val DarkOnPrimary = Color(0xFF5C1010)
val DarkPrimaryContainer = DeepRedDark
val DarkOnPrimaryContainer = Color(0xFFFFDAD6)
val DarkSecondary = SoftYellow
val DarkOnSecondary = Color(0xFF3D2B00)
val DarkOnSecondaryContainer = Color(0xFFFEF3C7)
val DarkSecondaryContainer = Color(0xFF4A3B0A)
val DarkTertiary = WarmYellow
val DarkOnTertiary = DarkBackground
val DarkOnSurface = Color(0xFFF5EEEE)
val DarkOnSurfaceVariant = Color(0xFFD4C6C6)
