package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Unified 120fps Hybrid Game Runtime Layer (Tier A: Pure Compose Canvas + Skia/AGSL)
 * Shared by Pocket Arcade / Top Offline Games across all 5,000 offline titles:
 *  1. Fixed-Timestep 120Hz (8.33ms) physics loop via `withFrameNanos` decoupled from UI recomposition.
 *  2. Zero-GC 240-slot pre-allocated `PooledJuiceParticle` system for sparks, confetti, dust & drops.
 *  3. True 2.5D perspective camera tilt (`rotationX`, `rotationY`, `cameraDistance`) + velocity drag tilt.
 *  4. 35–40ms Hit-Stop + decaying camera shake + Neon Impact Ripple & Board Specular Lighting shaders.
 *  5. Spring lift (`dampingRatio = 0.65f`) + native haptic feedback triggers.
 */
data class PooledJuiceParticle(
    var active: Boolean = false,
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var alpha: Float = 1f,
    var radius: Float = 6f,
    var color: Color = Color.White
)

class GameJuiceController {
    val particles = Array(240) { PooledJuiceParticle() }
    var shakeIntensity by mutableFloatStateOf(0f)
    var hitStopRemainingSec by mutableFloatStateOf(0f)
    var dragTiltX by mutableFloatStateOf(0f)
    var dragTiltY by mutableFloatStateOf(0f)
    var rippleOriginX by mutableFloatStateOf(0.5f)
    var rippleOriginY by mutableFloatStateOf(0.5f)
    var rippleProgress by mutableFloatStateOf(0f)
    var elapsedSec by mutableFloatStateOf(0f)
    var totalBurstsTriggered: Int = 0
        private set

    fun burst(origin: Offset, color: Color, count: Int = 24, speed: Float = 420f) {
        totalBurstsTriggered++
        var spawned = 0
        for (p in particles) {
            if (!p.active) {
                val angle = Random.nextFloat() * (PI * 2.0).toFloat()
                val mag = speed * (0.35f + Random.nextFloat() * 0.65f)
                p.active = true
                p.x = origin.x
                p.y = origin.y
                p.vx = cos(angle) * mag
                p.vy = sin(angle) * mag
                p.alpha = 1f
                p.radius = 4f + Random.nextFloat() * 6f
                p.color = color
                if (++spawned >= count) break
            }
        }
    }

    fun triggerImpact(
        shakePx: Float = 10f,
        hitStopSec: Float = 0.038f,
        originNormX: Float = 0.5f,
        originNormY: Float = 0.5f
    ) {
        shakeIntensity = maxOf(shakeIntensity, shakePx)
        hitStopRemainingSec = maxOf(hitStopRemainingSec, hitStopSec)
        rippleOriginX = originNormX.coerceIn(0.05f, 0.95f)
        rippleOriginY = originNormY.coerceIn(0.05f, 0.95f)
        rippleProgress = 0.01f
        triggerStudioHaptic(StudioHapticKind.THUD)
    }

    fun step(dt: Float) {
        elapsedSec += dt
        if (rippleProgress > 0f) {
            rippleProgress = (rippleProgress + dt * 2.4f).let { if (it >= 1f) 0f else it }
        }
        if (hitStopRemainingSec > 0f) {
            hitStopRemainingSec = (hitStopRemainingSec - dt).coerceAtLeast(0f)
            return
        }
        shakeIntensity = (shakeIntensity - dt * 55f).coerceAtLeast(0f)
        for (p in particles) {
            if (p.active) {
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.vy += 680f * dt // tactile gravity arc
                p.alpha -= dt * 1.9f
                if (p.alpha <= 0f) p.active = false
            }
        }
    }

    fun activeParticleCount(): Int = particles.count { it.active }
}

/**
 * Unified 120fps Fixed-Timestep 2.5D Game Stage inherited by Compose game engines.
 * Accumulates real display nanos into fixed 8.33ms (120Hz) physics sub-steps so gameplay
 * speed is deterministic on 60Hz, 90Hz, and 120Hz screens without UI recomposition stutter.
 */
@Composable
fun RealGameStage(
    modifier: Modifier = Modifier,
    boardTiltDegrees: Float = 14f,
    enableBoardLighting: Boolean = true,
    rippleColor: Color = Color(0xFF38BDF8),
    juice: GameJuiceController = remember { GameJuiceController() },
    onTickPhysics: (dt: Float) -> Unit,
    onTapStage: ((Offset, androidx.compose.ui.unit.IntSize) -> Unit)? = null,
    onDragMove: (delta: Offset) -> Unit = {},
    onDragRelease: () -> Unit = {},
    onRenderGame: DrawScope.() -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val liftScale = remember { Animatable(1f) }
    var frameTick by remember { mutableLongStateOf(0L) }
    val currentTick by rememberUpdatedState(onTickPhysics)

    // Fixed-timestep 120Hz accumulator loop decoupled from Compose tree recomposition
    LaunchedEffect(juice) {
        val fixedDt = 1f / 120f // 8.33ms physics step
        var accumulator = 0f
        var lastNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val rawDt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.0005f, 0.033f)
                lastNanos = now
                accumulator += rawDt
                var subSteps = 0
                while (accumulator >= fixedDt && subSteps < 4) {
                    juice.step(fixedDt)
                    if (juice.hitStopRemainingSec <= 0f) {
                        currentTick(fixedDt)
                    }
                    accumulator -= fixedDt
                    subSteps++
                }
                frameTick = now
            }
        }
    }

    val shakeX = if (juice.shakeIntensity > 0f) (Random.nextFloat() - 0.5f) * 2f * juice.shakeIntensity else 0f
    val shakeY = if (juice.shakeIntensity > 0f) (Random.nextFloat() - 0.5f) * 2f * juice.shakeIntensity else 0f

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                rotationX = boardTiltDegrees + juice.dragTiltY
                rotationY = juice.dragTiltX
                scaleX = liftScale.value
                scaleY = liftScale.value
                cameraDistance = 14f * density
            }
            .then(
                if (enableBoardLighting) Modifier.agslBoardLighting(
                    timeSec = juice.elapsedSec,
                    lightX = 0.35f + juice.dragTiltX * 0.025f,
                    lightY = 0.25f - juice.dragTiltY * 0.025f
                ) else Modifier
            )
            .agslNeonRipple(
                timeSec = juice.elapsedSec,
                originX = juice.rippleOriginX,
                originY = juice.rippleOriginY,
                color = rippleColor,
                progress = juice.rippleProgress
            )
            .then(
                if (onTapStage != null) {
                    Modifier.pointerInput(onTapStage) {
                        detectTapGestures { pos ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTapStage(pos, size)
                        }
                    }
                } else Modifier
            )
            .pointerInput(juice) {
                detectDragGestures(
                    onDragStart = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scope.launch { liftScale.animateTo(1.03f, spring(dampingRatio = 0.65f)) }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        juice.dragTiltX = (dragAmount.x * 0.12f).coerceIn(-6f, 6f)
                        juice.dragTiltY = (-dragAmount.y * 0.12f).coerceIn(-6f, 6f)
                        onDragMove(dragAmount)
                    },
                    onDragEnd = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        juice.dragTiltX = 0f
                        juice.dragTiltY = 0f
                        scope.launch {
                            liftScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                        }
                        onDragRelease()
                    },
                    onDragCancel = {
                        juice.dragTiltX = 0f
                        juice.dragTiltY = 0f
                        scope.launch { liftScale.animateTo(1f, spring(dampingRatio = 0.7f)) }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read frameTick inside Canvas draw phase only -> zero outer UI recompositions!
            @Suppress("UNUSED_EXPRESSION")
            frameTick

            translate(left = shakeX, top = shakeY) {
                onRenderGame()

                // Zero-GC pooled particle burst overlay shared across every game
                for (p in juice.particles) {
                    if (p.active) {
                        drawCircle(
                            color = p.color.copy(alpha = p.alpha.coerceIn(0f, 1f)),
                            radius = p.radius,
                            center = Offset(p.x, p.y)
                        )
                    }
                }
            }
        }
    }
}

val LocalGameJuiceController = compositionLocalOf<GameJuiceController?> { null }

/**
 * Universal Unity-Grade Runtime Wrapper applied to ALL 5,000 GAMES inside VaultGameHostScreen:
 * - Overhead AGSL BoardLightingShader (wood/marble/felt specular light + vignette)
 * - Live 120fps fixed-timestep (`withFrameNanos`) 240-slot pooled particle bursts
 * - Synchronized Hit-Stop + Decaying Micro Screen-Shake + AGSL Neon Impact Ripple
 * - Zero idle CPU/battery drain when resting; wakes at 120fps on every move, capture, or victory!
 */
@Composable
fun GlobalUnityGameJuiceWrapper(
    game: com.topgames.core.VaultGame,
    store: com.topgames.core.TopGamesStore,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val juice = remember(game.id) { GameJuiceController() }
    val pulse by store.juicePulse.collectAsState()
    var lastHandledPulseId by remember(game.id) { mutableLongStateOf(pulse?.id ?: 0L) }
    var stageW by remember(game.id) { mutableFloatStateOf(393f) }
    var stageH by remember(game.id) { mutableFloatStateOf(720f) }
    var fxTick by remember(game.id) { mutableLongStateOf(0L) }
    var fxActive by remember(game.id) { mutableStateOf(false) }

    LaunchedEffect(pulse?.id) {
        val p = pulse ?: return@LaunchedEffect
        if (p.id != lastHandledPulseId) {
            lastHandledPulseId = p.id
            val origin = Offset(stageW * 0.5f, stageH * 0.45f)
            juice.burst(origin = origin, color = Color(p.colorHex), count = p.burstCount, speed = 380f)
            if (p.shakePx > 0.5f || p.hitStopSec > 0f) {
                juice.triggerImpact(
                    shakePx = p.shakePx,
                    hitStopSec = p.hitStopSec,
                    originNormX = 0.5f,
                    originNormY = 0.45f
                )
            }
            fxActive = true
        }
    }

    // Wake 120Hz withFrameNanos loop ONLY while particles, shake, or neon ripple are active (0% idle drain!)
    LaunchedEffect(game.id, fxActive) {
        if (!fxActive) return@LaunchedEffect
        val fixedDt = 1f / 120f
        var acc = 0f
        var lastNanos = withFrameNanos { it }
        while (fxActive) {
            withFrameNanos { now ->
                val rawDt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.0005f, 0.033f)
                lastNanos = now
                acc += rawDt
                var steps = 0
                while (acc >= fixedDt && steps < 4) {
                    juice.step(fixedDt)
                    acc -= fixedDt
                    steps++
                }
                fxTick = now
                if (juice.shakeIntensity <= 0.01f && juice.rippleProgress <= 0f && juice.activeParticleCount() == 0) {
                    fxActive = false
                }
            }
        }
    }

    val shakeX = if (juice.shakeIntensity > 0f) (Random.nextFloat() - 0.5f) * 2f * juice.shakeIntensity else 0f
    val shakeY = if (juice.shakeIntensity > 0f) (Random.nextFloat() - 0.5f) * 2f * juice.shakeIntensity else 0f

    CompositionLocalProvider(LocalGameJuiceController provides juice) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = shakeX
                    translationY = shakeY
                }
                .agslBoardLighting(
                    timeSec = juice.elapsedSec,
                    lightX = 0.36f,
                    lightY = 0.22f,
                    intensity = 0.14f
                )
                .agslNeonRipple(
                    timeSec = juice.elapsedSec,
                    originX = juice.rippleOriginX,
                    originY = juice.rippleOriginY,
                    color = Color(game.accentHex),
                    progress = juice.rippleProgress
                )
        ) {
            content()

            // Shared zero-GC 120fps particle burst overlay on top of EVERY game
            if (fxActive) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_EXPRESSION")
                    fxTick
                    stageW = size.width
                    stageH = size.height
                    for (p in juice.particles) {
                        if (p.active) {
                            drawCircle(
                                color = p.color.copy(alpha = p.alpha.coerceIn(0f, 1f)),
                                radius = p.radius,
                                center = Offset(p.x, p.y)
                            )
                        }
                    }
                }
            }
        }
    }
}

