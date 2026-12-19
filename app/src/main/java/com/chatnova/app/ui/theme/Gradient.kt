package com.chatnova.app.ui.theme

import androidx.compose.ui.graphics.Brush

/**
 * Reusable ChatNova gradient (deep red -> red -> warm yellow).
 * Use it as a background brush for headers, or for the logo area: Modifier.background(ChatNovaGradient).
 * Put light text or white icons on it only; the yellow end is too light for white text.
 */
val ChatNovaGradient: Brush = Brush.linearGradient(
    colors = listOf(GradientStart, GradientMid, GradientEnd),
)
