package com.topgames.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * Tactile haptic signatures for the 7-layer Real-Game-Feel pipeline.
 */
enum class StudioHapticKind {
    TICK,            // 10ms crisp tick on touch-down / card snap
    THUD,            // 24ms heavy wooden/billiard impact on magnetic settle
    SUCCESS_PATTERN  // Ascending double-pulse celebration on combo / victory
}

/**
 * Cross-platform tactile haptic trigger (Android VibrationEffect, iOS UIImpactFeedbackGenerator, Desktop no-op).
 */
expect fun triggerStudioHaptic(kind: StudioHapticKind)

/**
 * Native GPU fragment shaders:
 * - Android API 33+: Compiled AGSL RuntimeShader (RenderEffect / ShaderBrush)
 * - Android <33, Desktop, iOS: Hardware-accelerated Skia Canvas shader fallback
 */
expect fun Modifier.agslHolographicFoil(timeSec: Float, intensity: Float = 0.32f): Modifier

expect fun Modifier.agslLiquidWave(timeSec: Float, tint: Color, amplitude: Float = 0.03f): Modifier

expect fun Modifier.agslNeonRipple(
    timeSec: Float,
    originX: Float,
    originY: Float,
    color: Color,
    progress: Float
): Modifier

expect fun Modifier.agslBoardLighting(
    timeSec: Float,
    lightX: Float = 0.35f,
    lightY: Float = 0.25f,
    intensity: Float = 0.20f
): Modifier

/**
 * Shared AGSL source strings (also documented & mirrored in godot_reference/shaders/).
 */
object StudioAgslShaders {
    const val HOLOGRAPHIC_FOIL_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float uIntensity;
        uniform shader uContent;

        half4 main(float2 fragCoord) {
            half4 base = uContent.eval(fragCoord);
            float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
            float diag = (uv.x * 1.45 + uv.y * 0.85) - uTime * 0.55;
            float band = pow(max(0.0, sin(diag * 6.28318)), 6.0);
            float3 rainbow = 0.55 + 0.45 * cos(6.28318 * (diag + float3(0.0, 0.33, 0.67)));
            float sheen = band * uIntensity * base.a;
            return half4(base.rgb + half3(rainbow * sheen), base.a);
        }
    """

    const val LIQUID_WAVE_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float uAmplitude;
        uniform float4 uTint;
        uniform shader uContent;

        half4 main(float2 fragCoord) {
            float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
            float wave = sin(uv.x * 12.0 + uTime * 4.2) * uAmplitude + cos(uv.y * 9.0 - uTime * 3.1) * (uAmplitude * 0.6);
            float2 samplePos = fragCoord + float2(wave * uResolution.x * 0.12, wave * uResolution.y * 0.08);
            half4 base = uContent.eval(clamp(samplePos, float2(0.0), uResolution - float2(1.0)));
            float meniscus = smoothstep(0.0, 0.16, 1.0 - abs(uv.y - 0.14 - wave * 1.6));
            half3 glow = half3(uTint.rgb) * half(meniscus * 0.22 * base.a);
            return half4(base.rgb + glow, base.a);
        }
    """

    const val NEON_RIPPLE_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float2 uOrigin;
        uniform float uProgress;
        uniform float4 uColor;
        uniform shader uContent;

        half4 main(float2 fragCoord) {
            half4 base = uContent.eval(fragCoord);
            if (uProgress <= 0.001 || uProgress >= 0.999) return base;
            float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
            float dist = distance(uv, uOrigin);
            float radius = uProgress * 0.85;
            float ring = exp(-pow((dist - radius) * 26.0, 2.0)) * (1.0 - uProgress);
            half3 neon = half3(uColor.rgb) * half(ring * 0.65);
            return half4(base.rgb + neon, base.a);
        }
    """

    const val BOARD_LIGHTING_AGSL = """
        uniform float2 uResolution;
        uniform float uTime;
        uniform float2 uLightPos;
        uniform float uIntensity;
        uniform shader uContent;

        half4 main(float2 fragCoord) {
            half4 base = uContent.eval(fragCoord);
            float2 uv = fragCoord / max(uResolution, float2(1.0, 1.0));
            float d = distance(uv, uLightPos);
            float spec = exp(-d * d * 4.2) * uIntensity;
            float vignette = smoothstep(1.05, 0.35, distance(uv, float2(0.5, 0.5)));
            half3 lit = base.rgb * half(0.90 + 0.10 * vignette) + half3(spec * 1.0, spec * 0.96, spec * 0.88);
            return half4(lit, base.a);
        }
    """
}
