package com.topgames.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.sin

actual fun triggerStudioHaptic(kind: StudioHapticKind) {
    // Desktop hardware does not expose tactile vibration motors; audio foley provides feedback.
}

actual fun Modifier.agslHolographicFoil(timeSec: Float, intensity: Float): Modifier = this.drawWithContent {
    drawContent()
    val shift = ((timeSec * 0.42f) % 1.6f) - 0.3f
    val x0 = size.width * shift
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                Color(0xFF38BDF8).copy(alpha = intensity * 0.42f),
                Color(0xFFF472B6).copy(alpha = intensity * 0.52f),
                Color(0xFFFDE047).copy(alpha = intensity * 0.42f),
                Color.Transparent
            ),
            start = Offset(x0 - size.width * 0.3f, 0f),
            end = Offset(x0 + size.width * 0.45f, size.height)
        )
    )
}

actual fun Modifier.agslLiquidWave(timeSec: Float, tint: Color, amplitude: Float): Modifier = this.drawWithContent {
    drawContent()
    val shimmer = (sin(timeSec * 3.8f * PI.toFloat() * 0.3f) * 0.5f + 0.5f)
    drawRect(
        brush = Brush.verticalGradient(
            listOf(
                tint.copy(alpha = 0.14f * shimmer),
                Color.Transparent,
                tint.copy(alpha = 0.08f)
            )
        )
    )
}

actual fun Modifier.agslNeonRipple(
    timeSec: Float,
    originX: Float,
    originY: Float,
    color: Color,
    progress: Float
): Modifier {
    if (progress <= 0.001f || progress >= 0.999f) return this
    return this.drawWithContent {
        drawContent()
        val radius = maxOf(size.width, size.height) * progress * 0.85f
        drawCircle(
            color = color.copy(alpha = (1f - progress) * 0.55f),
            radius = radius,
            center = Offset(size.width * originX, size.height * originY),
            style = Stroke(width = (1f - progress) * 14f + 2f)
        )
    }
}

actual fun Modifier.agslBoardLighting(
    timeSec: Float,
    lightX: Float,
    lightY: Float,
    intensity: Float
): Modifier = this.drawWithContent {
    drawContent()
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFFBEB).copy(alpha = intensity * 0.62f), Color.Transparent),
            center = Offset(size.width * lightX, size.height * lightY),
            radius = maxOf(size.width, size.height) * 0.68f
        )
    )
}
