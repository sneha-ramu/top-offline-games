package com.topgames.ui

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.topgames.core.AndroidVaultContext
import kotlin.math.PI
import kotlin.math.sin

actual fun triggerStudioHaptic(kind: StudioHapticKind) {
    val ctx = AndroidVaultContext.appContext ?: return
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator == null || !vibrator.hasVibrator()) return
        when (kind) {
            StudioHapticKind.TICK -> {
                vibrator.vibrate(VibrationEffect.createOneShot(10L, 95))
            }
            StudioHapticKind.THUD -> {
                vibrator.vibrate(VibrationEffect.createOneShot(24L, 185))
            }
            StudioHapticKind.SUCCESS_PATTERN -> {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0L, 18L, 42L, 32L),
                        intArrayOf(0, 140, 0, 220),
                        -1
                    )
                )
            }
        }
    }
}

actual fun Modifier.agslHolographicFoil(timeSec: Float, intensity: Float): Modifier {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return this.graphicsLayer {
            runCatching {
                val shader = RuntimeShader(StudioAgslShaders.HOLOGRAPHIC_FOIL_AGSL)
                shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                shader.setFloatUniform("uTime", timeSec)
                shader.setFloatUniform("uIntensity", intensity)
                renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "uContent").asComposeRenderEffect()
            }
        }
    }
    return this.drawWithContent {
        drawContent()
        val shift = ((timeSec * 0.42f) % 1.6f) - 0.3f
        val x0 = size.width * shift
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFF38BDF8).copy(alpha = intensity * 0.45f),
                    Color(0xFFF472B6).copy(alpha = intensity * 0.55f),
                    Color(0xFFFDE047).copy(alpha = intensity * 0.45f),
                    Color.Transparent
                ),
                start = Offset(x0 - size.width * 0.3f, 0f),
                end = Offset(x0 + size.width * 0.45f, size.height)
            )
        )
    }
}

actual fun Modifier.agslLiquidWave(timeSec: Float, tint: Color, amplitude: Float): Modifier {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return this.graphicsLayer {
            runCatching {
                val shader = RuntimeShader(StudioAgslShaders.LIQUID_WAVE_AGSL)
                shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                shader.setFloatUniform("uTime", timeSec)
                shader.setFloatUniform("uAmplitude", amplitude)
                shader.setFloatUniform("uTint", tint.red, tint.green, tint.blue, tint.alpha)
                renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "uContent").asComposeRenderEffect()
            }
        }
    }
    return this.drawWithContent {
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
}

actual fun Modifier.agslNeonRipple(
    timeSec: Float,
    originX: Float,
    originY: Float,
    color: Color,
    progress: Float
): Modifier {
    if (progress <= 0.001f || progress >= 0.999f) return this
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return this.graphicsLayer {
            runCatching {
                val shader = RuntimeShader(StudioAgslShaders.NEON_RIPPLE_AGSL)
                shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                shader.setFloatUniform("uTime", timeSec)
                shader.setFloatUniform("uOrigin", originX, originY)
                shader.setFloatUniform("uProgress", progress)
                shader.setFloatUniform("uColor", color.red, color.green, color.blue, color.alpha)
                renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "uContent").asComposeRenderEffect()
            }
        }
    }
    return this.drawWithContent {
        drawContent()
        val radius = maxOf(size.width, size.height) * progress * 0.85f
        drawCircle(
            color = color.copy(alpha = (1f - progress) * 0.55f),
            radius = radius,
            center = Offset(size.width * originX, size.height * originY),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = (1f - progress) * 14f + 2f)
        )
    }
}

actual fun Modifier.agslBoardLighting(
    timeSec: Float,
    lightX: Float,
    lightY: Float,
    intensity: Float
): Modifier {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return this.graphicsLayer {
            runCatching {
                val shader = RuntimeShader(StudioAgslShaders.BOARD_LIGHTING_AGSL)
                shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                shader.setFloatUniform("uTime", timeSec)
                shader.setFloatUniform("uLightPos", lightX, lightY)
                shader.setFloatUniform("uIntensity", intensity)
                renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "uContent").asComposeRenderEffect()
            }
        }
    }
    return this.drawWithContent {
        drawContent()
        val lx = size.width * lightX
        val ly = size.height * lightY
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFFBEB).copy(alpha = intensity * 0.65f), Color.Transparent),
                center = Offset(lx, ly),
                radius = maxOf(size.width, size.height) * 0.68f
            )
        )
    }
}
