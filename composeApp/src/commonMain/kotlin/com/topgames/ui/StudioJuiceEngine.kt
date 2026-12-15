package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Shared 60fps AAA Studio Juice Engine powering real animations & 3D tactile depth
 * across all games in Top Offline Games:
 *  - Real3DTumblingDie: true 3D perspective-projected cube with dynamic lighting,
 *    parabolic gravity bounce arc, ground shadow, and glossy recessed pips.
 *  - JuiceParticle / JuicePopup: 60fps burst particles & floating combo score popups.
 *  - Sculpted 3D Canvas renderers: 3D glossy candies (with Striped/Wrapped/Color-Bomb FX),
 *    3D beveled blocks/tiles, and 3D teardrop Ludo/Snakes pawns with elevation shadow.
 */

// ==================== 1. PHOTOREALISTIC GLOSSY IVORY 3D CASINO DIE ====================

private fun pipCoordsForFace(value: Int): List<Pair<Float, Float>> = when (value.coerceIn(1, 6)) {
    1 -> listOf(0f to 0f)
    2 -> listOf(-0.46f to -0.46f, 0.46f to 0.46f)
    3 -> listOf(-0.48f to -0.48f, 0f to 0f, 0.48f to 0.48f)
    4 -> listOf(-0.46f to -0.46f, 0.46f to -0.46f, -0.46f to 0.46f, 0.46f to 0.46f)
    5 -> listOf(-0.48f to -0.48f, 0.48f to -0.48f, 0f to 0f, -0.48f to 0.48f, 0.48f to 0.48f)
    else -> listOf(
        -0.46f to -0.50f, 0.46f to -0.50f,
        -0.46f to 0f, 0.46f to 0f,
        -0.46f to 0.50f, 0.46f to 0.50f
    )
}

@Composable
fun Real3DTumblingDie(
    value: Int,
    rolling: Boolean,
    rollSeq: Int,
    accent: Color,
    enabled: Boolean,
    size: Dp = 74.dp,
    onRoll: () -> Unit
) {
    PhysicsLockedPremiumDie3D(
        targetValue = value,
        rollTriggerId = rollSeq,
        enabled = enabled && !rolling,
        onRollRequest = onRoll,
        dieSize = (size * 0.78f).coerceAtLeast(42.dp)
    )
}

// ==================== 2. 60FPS PARTICLE BURST & FLOATING SCORE POPUP ENGINE ====================

data class JuiceParticle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val color: Color,
    val radius: Float,
    val life: Float = 1f
)

fun spawnJuiceBurst(
    cx: Float,
    cy: Float,
    color: Color,
    count: Int = 14,
    speed: Float = 0.016f,
    seed: Int = 1
): List<JuiceParticle> {
    val rng = Random(seed)
    return List(count) { idx ->
        val ang = (idx.toFloat() / count) * 2f * PI.toFloat() + rng.nextFloat() * 0.45f
        val spd = speed * (0.45f + rng.nextFloat() * 0.9f)
        JuiceParticle(
            x = cx,
            y = cy,
            vx = cos(ang) * spd,
            vy = sin(ang) * spd - speed * 0.35f,
            color = if (idx % 3 == 0) Color.White else color,
            radius = 4f + rng.nextFloat() * 5.5f,
            life = 1f
        )
    }
}

fun stepJuiceParticles(list: List<JuiceParticle>, gravity: Float = 0.0009f): List<JuiceParticle> =
    list.mapNotNull { p ->
        val nextLife = p.life - 0.042f
        if (nextLife <= 0f) null
        else p.copy(
            x = p.x + p.vx,
            y = p.y + p.vy,
            vy = p.vy + gravity,
            life = nextLife
        )
    }

fun DrawScope.drawJuiceParticles(particles: List<JuiceParticle>) {
    particles.forEach { p ->
        val px = p.x * size.width
        val py = p.y * size.height
        val r = p.radius * p.life
        if (r > 0.6f) {
            drawCircle(p.color.copy(alpha = p.life.coerceIn(0f, 1f)), radius = r, center = Offset(px, py))
        }
    }
}

// ==================== 3. SCULPTED 3D GLOSSY CANDIES (FOR CANDY POP CRUSH) ====================

/**
 * Draws 6 distinct 3D sculpted glossy candies with drop shadows, radial gradient shading,
 * specular glass highlights, and special power-up overlays:
 *  - special == 1: Horizontal Striped Candy (clears full row!)
 *  - special == 2: Vertical Striped Candy (clears full column!)
 *  - special == 3: Wrapped Bomb Candy (3x3 blast!)
 *  - special == 4: Color Swirl Bomb (zaps entire color!)
 */
fun DrawScope.drawSculptedCandy(
    type: Int,
    special: Int,
    center: Offset,
    cellSize: Float,
    scale: Float = 1f,
    alpha: Float = 1f
) {
    val r = cellSize * 0.38f * scale
    if (r <= 1f || alpha <= 0.01f) return

    // Soft ambient shadow beneath every candy
    drawCircle(
        color = Color.Black.copy(alpha = 0.30f * alpha),
        radius = r * 0.96f,
        center = Offset(center.x + 1.5f, center.y + r * 0.18f)
    )

    // Color Swirl Bomb (Match-5!)
    if (special == 4) {
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFF5C3317), Color(0xFF2B1406)),
                center = Offset(center.x - r * 0.22f, center.y - r * 0.22f),
                radius = r * 1.4f
            ),
            radius = r * 1.04f,
            center = center,
            alpha = alpha
        )
        val sprinkles = listOf(Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFF38BDF8), Color(0xFF22C55E), Color(0xFFEC4899), Color(0xFFA855F7))
        for (k in 0 until 12) {
            val ang = k * (2f * PI.toFloat() / 12f)
            val rad = if (k % 2 == 0) r * 0.56f else r * 0.30f
            drawCircle(
                color = sprinkles[k % sprinkles.size].copy(alpha = alpha),
                radius = r * 0.16f,
                center = Offset(center.x + cos(ang) * rad, center.y + sin(ang) * rad)
            )
        }
        drawCircle(Color.White.copy(alpha = 0.55f * alpha), radius = r * 0.22f, center = Offset(center.x - r * 0.3f, center.y - r * 0.3f))
        return
    }

    // Wrapped Candy outer glowing foil packet (Match L/T!)
    if (special == 3) {
        drawRoundRect(
            color = Color.White.copy(alpha = 0.28f * alpha),
            topLeft = Offset(center.x - r * 1.15f, center.y - r * 1.15f),
            size = Size(r * 2.30f, r * 2.30f),
            cornerRadius = CornerRadius(r * 0.45f, r * 0.45f)
        )
        drawRoundRect(
            color = VaultPalette.Gold.copy(alpha = 0.9f * alpha),
            topLeft = Offset(center.x - r * 1.12f, center.y - r * 1.12f),
            size = Size(r * 2.24f, r * 2.24f),
            cornerRadius = CornerRadius(r * 0.45f, r * 0.45f),
            style = Stroke(width = 2.6f)
        )
    }

    val lightColors = listOf(
        Color(0xFFFF6B81), // 0 Red Jelly Bean
        Color(0xFFFFB142), // 1 Orange Lozenge
        Color(0xFFFFE66D), // 2 Lemon Drop
        Color(0xFF34D399), // 3 Emerald Pillow Mint
        Color(0xFF60A5FA), // 4 Sapphire Lollipop
        Color(0xFFC084FC)  // 5 Grape Jewel
    )
    val darkColors = listOf(
        Color(0xFFB91C1C),
        Color(0xFFC2410C),
        Color(0xFFCA8A04),
        Color(0xFF047857),
        Color(0xFF1D4ED8),
        Color(0xFF6B21A8)
    )
    val cIdx = ((type % 6) + 6) % 6
    val hi = lightColors[cIdx].copy(alpha = alpha)
    val lo = darkColors[cIdx].copy(alpha = alpha)
    val grad = Brush.radialGradient(
        colors = listOf(hi, lo),
        center = Offset(center.x - r * 0.30f, center.y - r * 0.30f),
        radius = r * 1.45f
    )

    when (cIdx) {
        0 -> {
            // Red Glossy Jelly Bean / Heart-Pill
            drawOval(
                brush = grad,
                topLeft = Offset(center.x - r * 1.02f, center.y - r * 0.84f),
                size = Size(r * 2.04f, r * 1.68f)
            )
        }
        1 -> {
            // Orange Tilted Lozenge Drop
            val path = Path().apply {
                moveTo(center.x, center.y - r * 1.08f)
                quadraticTo(center.x + r * 1.08f, center.y - r * 0.1f, center.x, center.y + r * 1.08f)
                quadraticTo(center.x - r * 1.08f, center.y + r * 0.1f, center.x, center.y - r * 1.08f)
                close()
            }
            drawPath(path, brush = grad)
        }
        2 -> {
            // Yellow Citrus Lemon Drop
            val path = Path().apply {
                moveTo(center.x, center.y - r * 1.05f)
                cubicTo(center.x + r * 1.15f, center.y - r * 0.25f, center.x + r * 1.0f, center.y + r * 0.95f, center.x, center.y + r * 1.02f)
                cubicTo(center.x - r * 1.0f, center.y + r * 0.95f, center.x - r * 1.15f, center.y - r * 0.25f, center.x, center.y - r * 1.05f)
                close()
            }
            drawPath(path, brush = grad)
        }
        3 -> {
            // Green Emerald Pillow Cushion Mint
            drawRoundRect(
                brush = grad,
                topLeft = Offset(center.x - r * 0.92f, center.y - r * 0.92f),
                size = Size(r * 1.84f, r * 1.84f),
                cornerRadius = CornerRadius(r * 0.55f, r * 0.55f)
            )
        }
        4 -> {
            // Blue Sapphire Spherical Lollipop
            drawCircle(brush = grad, radius = r * 0.96f, center = center)
            drawCircle(Color.White.copy(alpha = 0.25f * alpha), radius = r * 0.62f, center = center, style = Stroke(2.2f))
        }
        else -> {
            // Purple Faceted Hexagon Jewel Candy
            val hex = Path().apply {
                for (k in 0..5) {
                    val a = (k * 60f - 30f) * PI.toFloat() / 180f
                    val px = center.x + cos(a) * r * 1.02f
                    val py = center.y + sin(a) * r * 1.02f
                    if (k == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(hex, brush = grad)
        }
    }

    // Crisp glossy specular crescent highlight on top-left of every candy!
    drawOval(
        color = Color.White.copy(alpha = 0.58f * alpha),
        topLeft = Offset(center.x - r * 0.58f, center.y - r * 0.62f),
        size = Size(r * 0.58f, r * 0.30f)
    )

    // Striped Power-Up overlay (Horizontal = 1, Vertical = 2)
    if (special == 1 || special == 2) {
        val stripeCol = Color.White.copy(alpha = 0.88f * alpha)
        for (off in listOf(-0.42f, 0f, 0.42f)) {
            if (special == 1) {
                drawLine(
                    stripeCol,
                    Offset(center.x - r * 0.72f, center.y + r * off),
                    Offset(center.x + r * 0.72f, center.y + r * off),
                    strokeWidth = r * 0.18f,
                    cap = StrokeCap.Round
                )
            } else {
                drawLine(
                    stripeCol,
                    Offset(center.x + r * off, center.y - r * 0.72f),
                    Offset(center.x + r * off, center.y + r * 0.72f),
                    strokeWidth = r * 0.18f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

// ==================== 4. 3D TEARDROP BOARD PAWN (LUDO & SNAKES) ====================

fun DrawScope.draw3DBoardPawn(
    center: Offset,
    radius: Float,
    color: Color,
    highlighted: Boolean = false,
    liftPx: Float = 0f
) {
    // Ground contact shadow stays on the board while pawn arcs upward!
    drawOval(
        color = Color.Black.copy(alpha = (0.38f - liftPx * 0.006f).coerceIn(0.14f, 0.38f)),
        topLeft = Offset(center.x - radius * 0.95f, center.y + radius * 0.35f),
        size = Size(radius * 1.90f, radius * 0.65f)
    )
    val c = Offset(center.x, center.y - liftPx)
    if (highlighted) {
        drawCircle(VaultPalette.Gold.copy(alpha = 0.45f), radius = radius * 1.48f, center = c)
        drawCircle(VaultPalette.Gold, radius = radius * 1.28f, center = c, style = Stroke(2.6f))
    }
    // White ceramic base collar
    drawCircle(Color.White, radius = radius * 1.05f, center = c)
    // 3D shaded glossy dome
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.85f), color, color.copy(alpha = 0.72f)),
            center = Offset(c.x - radius * 0.32f, c.y - radius * 0.32f),
            radius = radius * 1.25f
        ),
        radius = radius * 0.86f,
        center = c
    )
    // Specular crown glint
    drawCircle(Color.White.copy(alpha = 0.72f), radius = radius * 0.25f, center = Offset(c.x - radius * 0.30f, c.y - radius * 0.32f))
}

// ==================== 5. 2.5D / 3D TABLETOP PERSPECTIVE CAMERA RIG ====================

/**
 * Tilts classic boards (Chess, Ludo, Carrom, Air Hockey, Solitaire) at a crisp 2.5D/3D
 * tabletop viewing angle (default 14 deg) with hardware perspective foreshortening.
 */
fun Modifier.tabletopPerspectiveTilt(
    tiltDegrees: Float = 14f,
    cameraDepth: Float = 16f
): Modifier = this.graphicsLayer {
    rotationX = tiltDegrees
    cameraDistance = cameraDepth * density
}

// ==================== 6. HIT-STOP (40ms) + DECAYING MICRO SCREEN-SHAKE ====================

class StudioImpactController {
    var shakeOffsetX by mutableStateOf(0f)
        private set
    var shakeOffsetY by mutableStateOf(0f)
        private set
    var isHitStopped by mutableStateOf(false)
        private set
    var rippleOriginX by mutableStateOf(0.5f)
        private set
    var rippleOriginY by mutableStateOf(0.5f)
        private set
    var rippleProgress by mutableStateOf(0f)
        private set
    var impactSeq by mutableStateOf(0)
        private set
    private var requestedAmp = 5f
    private var requestedHitStopMs = 40L

    fun triggerImpact(
        amplitudePx: Float = 5.5f,
        hitStopMs: Long = 40L,
        originNormX: Float = 0.5f,
        originNormY: Float = 0.5f,
        haptic: StudioHapticKind = StudioHapticKind.THUD
    ) {
        requestedAmp = amplitudePx
        requestedHitStopMs = hitStopMs
        rippleOriginX = originNormX.coerceIn(0.05f, 0.95f)
        rippleOriginY = originNormY.coerceIn(0.05f, 0.95f)
        triggerStudioHaptic(haptic)
        impactSeq++
    }

    internal suspend fun runLatestImpact() {
        if (impactSeq == 0) return
        val amp = requestedAmp
        val stopMs = requestedHitStopMs
        if (stopMs > 0L) {
            isHitStopped = true
            delay(stopMs)
            isHitStopped = false
        }
        val steps = 14
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val decay = (1f - t) * (1f - t)
            val angle = i * 2.399f
            shakeOffsetX = cos(angle) * amp * decay
            shakeOffsetY = sin(angle) * amp * decay
            rippleProgress = t
            delay(16L)
        }
        shakeOffsetX = 0f
        shakeOffsetY = 0f
        rippleProgress = 0f
    }
}

@Composable
fun rememberStudioImpactController(): StudioImpactController {
    val controller = remember { StudioImpactController() }
    LaunchedEffect(controller.impactSeq) {
        if (controller.impactSeq > 0) {
            controller.runLatestImpact()
        }
    }
    return controller
}

fun Modifier.applyStudioImpact(
    controller: StudioImpactController,
    rippleColor: Color = Color(0xFF38BDF8),
    timeSec: Float = 0f
): Modifier = this
    .graphicsLayer {
        translationX = controller.shakeOffsetX
        translationY = controller.shakeOffsetY
    }
    .agslNeonRipple(
        timeSec = timeSec,
        originX = controller.rippleOriginX,
        originY = controller.rippleOriginY,
        color = rippleColor,
        progress = controller.rippleProgress
    )

// ==================== 7. MULTI-STAGE GESTURE & SPRING PHYSICS CONTROLLER ====================

/**
 * True overshoot easeOutBack curve for magnetic snap-to-cell settles.
 */
val EaseOutBackEasing = Easing { x ->
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val xm1 = x - 1f
    1f + c3 * xm1 * xm1 * xm1 + c1 * xm1 * xm1
}

/**
 * Full 4-stage tactile piece drag modifier:
 * 1. Touch Down -> scale up 1.08x, Z-elevation shadow lift, 10ms haptic TICK
 * 2. Drag       -> velocity-coupled rotation tilt (±8 deg)
 * 3. Release    -> magnetic snap with easeOutBack overshoot spring + THUD haptic
 */
fun Modifier.tactileLiftDrag(
    enabled: Boolean = true,
    liftScale: Float = 1.08f,
    maxVelocityTiltDeg: Float = 8f,
    onDragMoved: (Offset) -> Unit = {},
    onSnapReleased: (Offset) -> Unit = {}
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val scaleAnim = remember { Animatable(1f) }
    val tiltAnim = remember { Animatable(0f) }
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    var isLifted by remember { mutableStateOf(false) }

    this
        .graphicsLayer {
            scaleX = scaleAnim.value
            scaleY = scaleAnim.value
            rotationZ = tiltAnim.value
            translationX = offsetX.value
            translationY = offsetY.value
            shadowElevation = if (isLifted) 22f else 4f
        }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectDragGestures(
                onDragStart = {
                    isLifted = true
                    triggerStudioHaptic(StudioHapticKind.TICK)
                    scope.launch { scaleAnim.animateTo(liftScale, tween(95, easing = FastOutSlowInEasing)) }
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    val nx = offsetX.value + dragAmount.x
                    val ny = offsetY.value + dragAmount.y
                    val targetTilt = (dragAmount.x * 0.42f).coerceIn(-maxVelocityTiltDeg, maxVelocityTiltDeg)
                    scope.launch {
                        offsetX.snapTo(nx)
                        offsetY.snapTo(ny)
                        tiltAnim.snapTo(targetTilt)
                    }
                    onDragMoved(Offset(nx, ny))
                },
                onDragEnd = {
                    val releasePos = Offset(offsetX.value, offsetY.value)
                    isLifted = false
                    triggerStudioHaptic(StudioHapticKind.THUD)
                    onSnapReleased(releasePos)
                    scope.launch {
                        launch { scaleAnim.animateTo(1f, tween(210, easing = EaseOutBackEasing)) }
                        launch { tiltAnim.animateTo(0f, tween(210, easing = EaseOutBackEasing)) }
                        launch { offsetX.animateTo(0f, tween(220, easing = EaseOutBackEasing)) }
                        launch { offsetY.animateTo(0f, tween(220, easing = EaseOutBackEasing)) }
                    }
                },
                onDragCancel = {
                    isLifted = false
                    scope.launch {
                        launch { scaleAnim.animateTo(1f, tween(180)) }
                        launch { tiltAnim.animateTo(0f, tween(180)) }
                        launch { offsetX.animateTo(0f, tween(180)) }
                        launch { offsetY.animateTo(0f, tween(180)) }
                    }
                }
            )
        }
}

