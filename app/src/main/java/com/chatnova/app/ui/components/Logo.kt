package com.chatnova.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chatnova.app.ui.theme.ChatNovaGradient

/** ChatNova mark: a red-to-yellow chat bubble with three dots. Drawn in code, no image file. */
@Composable
fun ChatNovaLogo(logoSize: Dp = 96.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(logoSize)) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            brush = ChatNovaGradient,
            cornerRadius = CornerRadius(w * 0.28f, w * 0.28f),
            size = size,
        )
        val dotRadius = w * 0.07f
        val y = h * 0.46f
        listOf(0.30f, 0.50f, 0.70f).forEach { x ->
            drawCircle(color = Color.White, radius = dotRadius, center = Offset(w * x, y))
        }
    }
}
