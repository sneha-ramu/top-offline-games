package com.topgames.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.topgames.core.AmbientBedId
import com.topgames.core.EngineType
import com.topgames.core.FoleyMaterial
import com.topgames.core.GameFeelDNA
import com.topgames.core.PhysicsPreset
import com.topgames.core.SurfaceMaterial
import com.topgames.core.TopGamesStore
import com.topgames.core.WinCelebration
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

val LocalGameFeelDNA = compositionLocalOf {
    GameFeelDNA(
        gameId = "default",
        engineType = EngineType.LOGIC_PAPER,
        surfaceMaterial = SurfaceMaterial.PAPER_CHARCOAL,
        cameraTiltDeg = 0f,
        physicsPreset = PhysicsPreset.DIRECT_1TO1,
        foleyMaterial = FoleyMaterial.PENCIL_SCRATCH,
        winCelebration = WinCelebration.TILE_WAVE,
        ambientBed = AmbientBedId.QUIET_LIBRARY,
        musicStemId = "logic_lofi"
    )
}

// =================================================================================================
// LAYER 1: DYNAMIC PHYSICAL SURFACE MATERIALS, STUDIO LIGHTING & MICRO-DRAMA TENSION PULSE
// =================================================================================================

@Composable
fun GameFeelSurfaceStage(
    dna: GameFeelDNA,
    tensionLevel: Float,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val inf = rememberInfiniteTransition(label = "tensionPulse")
    val pulseWave by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (tensionLevel > 0.5f) 900 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseWave"
    )

    CompositionLocalProvider(LocalGameFeelDNA provides dna) {
        Box(modifier = modifier.fillMaxSize()) {
            // Physical Material Texture & Lighting Surface (AGSL/Skia procedural surface)
            Canvas(modifier = Modifier.fillMaxSize()) {
                when (dna.surfaceMaterial) {
                    SurfaceMaterial.WOOD_MAHOGANY -> drawWoodTableSurface(
                        baseDark = Color(0xFF1A0D08),
                        baseMid = Color(0xFF2F170F),
                        grainCol = Color(0xFF4A2416),
                        trimGold = Color(0xFFD97706)
                    )
                    SurfaceMaterial.WOOD_WALNUT -> drawWoodTableSurface(
                        baseDark = Color(0xFF18110C),
                        baseMid = Color(0xFF2B1F16),
                        grainCol = Color(0xFF423023),
                        trimGold = Color(0xFFF59E0B)
                    )
                    SurfaceMaterial.CASINO_FELT_EMERALD -> drawCasinoFeltSurface(
                        feltCenter = Color(0xFF12462E),
                        feltEdge = Color(0xFF071F14),
                        railGold = Color(0xFFF59E0B)
                    )
                    SurfaceMaterial.CASINO_FELT_ROYAL -> drawCasinoFeltSurface(
                        feltCenter = Color(0xFF132E59),
                        feltEdge = Color(0xFF08142B),
                        railGold = Color(0xFF38BDF8)
                    )
                    SurfaceMaterial.CASINO_FELT_BURGUNDY -> drawCasinoFeltSurface(
                        feltCenter = Color(0xFF4A1328),
                        feltEdge = Color(0xFF1F0712),
                        railGold = Color(0xFFFBBF24)
                    )
                    SurfaceMaterial.NEON_GLASS -> drawNeonCyberArenaSurface(pulseWave)
                    SurfaceMaterial.PAPER_CREAM -> drawEditorialPaperSurface(isWarmCream = true)
                    SurfaceMaterial.PAPER_CHARCOAL -> drawEditorialPaperSurface(isWarmCream = false)
                    SurfaceMaterial.CLAY_MATTE -> drawKyotoClaySurface()
                    SurfaceMaterial.STORYBOOK_PAPER -> drawStorybookPaperSurface()
                    SurfaceMaterial.CANDY_FROST -> drawCandyFrostSurface()
                }

                // Layer 3A: Micro-Drama Tension / Near-Miss Rim Pulse!
                if (tensionLevel > 0.05f) {
                    val alpha = (tensionLevel * (0.14f + 0.16f * pulseWave)).coerceIn(0f, 0.38f)
                    val tensionTint = when (dna.engineType) {
                        EngineType.ARCADE_ARENA, EngineType.PARTY_DUEL -> Color(0xFFF43F5E)
                        else -> Color(0xFFF59E0B)
                    }
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color.Transparent, tensionTint.copy(alpha = alpha)),
                            center = Offset(size.width * 0.5f, size.height * 0.5f),
                            radius = size.maxDimension * 0.72f
                        )
                    )
                    drawRoundRect(
                        color = tensionTint.copy(alpha = alpha * 1.4f),
                        topLeft = Offset(5f, 5f),
                        size = Size(size.width - 10f, size.height - 10f),
                        cornerRadius = CornerRadius(18f, 18f),
                        style = Stroke(width = 3.5f)
                    )
                }
            }

            content()
        }
    }
}

private fun DrawScope.drawWoodTableSurface(baseDark: Color, baseMid: Color, grainCol: Color, trimGold: Color) {
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(baseMid, baseDark, Color(0xFF0E0705)),
            center = Offset(size.width * 0.48f, size.height * 0.34f),
            radius = size.maxDimension * 0.85f
        )
    )
    // Organic wood grain streaks & subtle parquet plank joints
    val plankCount = 12
    val plankW = size.width / plankCount
    for (i in 0..plankCount) {
        val x = i * plankW
        drawLine(Color.Black.copy(alpha = 0.24f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.6f)
        drawLine(grainCol.copy(alpha = 0.26f), Offset(x + plankW * 0.35f, 0f), Offset(x + plankW * 0.42f, size.height), strokeWidth = 2.5f)
        drawLine(grainCol.copy(alpha = 0.14f), Offset(x + plankW * 0.72f, 0f), Offset(x + plankW * 0.66f, size.height), strokeWidth = 1.8f)
    }
    // Overhead warm tungsten parlor lamp glow
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(trimGold.copy(alpha = 0.13f), Color.Transparent),
            center = Offset(size.width * 0.35f, size.height * 0.16f),
            radius = size.maxDimension * 0.55f
        ),
        radius = size.maxDimension * 0.55f,
        center = Offset(size.width * 0.35f, size.height * 0.16f)
    )
    // Inlaid brass bevel table rail
    drawRoundRect(
        color = trimGold.copy(alpha = 0.26f),
        topLeft = Offset(10f, 10f),
        size = Size(size.width - 20f, size.height - 20f),
        cornerRadius = CornerRadius(20f, 20f),
        style = Stroke(width = 1.8f)
    )
}

private fun DrawScope.drawCasinoFeltSurface(feltCenter: Color, feltEdge: Color, railGold: Color) {
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(feltCenter, feltEdge),
            center = Offset(size.width * 0.5f, size.height * 0.40f),
            radius = size.maxDimension * 0.78f
        )
    )
    // Subtle woven baize diagonal crosshatch texture
    val step = 28f
    var x = -size.height
    while (x < size.width + size.height) {
        drawLine(Color.White.copy(alpha = 0.028f), Offset(x, 0f), Offset(x + size.height, size.height), strokeWidth = 1f)
        drawLine(Color.Black.copy(alpha = 0.055f), Offset(x + size.height, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    // Double gilded casino rail inlay
    drawRoundRect(
        color = railGold.copy(alpha = 0.30f),
        topLeft = Offset(10f, 10f),
        size = Size(size.width - 20f, size.height - 20f),
        cornerRadius = CornerRadius(22f, 22f),
        style = Stroke(width = 1.8f)
    )
    drawRoundRect(
        color = railGold.copy(alpha = 0.14f),
        topLeft = Offset(16f, 16f),
        size = Size(size.width - 32f, size.height - 32f),
        cornerRadius = CornerRadius(17f, 17f),
        style = Stroke(width = 1f)
    )
}

private fun DrawScope.drawNeonCyberArenaSurface(pulse: Float) {
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF06081A), Color(0xFF0B112E), Color(0xFF050714))
        )
    )
    // Perspective arena grid lines
    val horizonY = size.height * 0.62f
    val gridColor = Color(0xFF38BDF8).copy(alpha = 0.08f)
    for (i in 0..8) {
        val t = i / 8f
        val y = horizonY + t * t * (size.height - horizonY)
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.2f)
    }
    val cx = size.width * 0.5f
    for (k in -4..4) {
        drawLine(
            gridColor,
            Offset(cx + k * size.width * 0.07f, horizonY),
            Offset(cx + k * size.width * 0.28f, size.height),
            strokeWidth = 1.1f
        )
    }
    // Dual glowing cyber boundary rails (left cyan, right magenta)
    val railAlpha = 0.32f + 0.14f * pulse
    drawLine(Color(0xFF38BDF8).copy(alpha = railAlpha), Offset(4f, 64f), Offset(4f, size.height - 24f), strokeWidth = 3f)
    drawLine(Color(0xFFF43F5E).copy(alpha = railAlpha), Offset(size.width - 4f, 64f), Offset(size.width - 4f, size.height - 24f), strokeWidth = 3f)
}

private fun DrawScope.drawEditorialPaperSurface(isWarmCream: Boolean) {
    if (isWarmCream) {
        // Warm Espresso-Parchment Desk + Drafting Ruled Accent (high contrast with both dark & cream puzzle cards!)
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color(0xFF231D17), Color(0xFF1A1612), Color(0xFF13100D))
            )
        )
        // Warm sunlit parchment pool in center + fine notebook drafting rules
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFF5E6C8).copy(alpha = 0.12f), Color.Transparent),
                center = Offset(size.width * 0.5f, size.height * 0.42f),
                radius = size.maxDimension * 0.62f
            ),
            radius = size.maxDimension * 0.62f,
            center = Offset(size.width * 0.5f, size.height * 0.42f)
        )
        val ruleStep = 30f
        var y = 60f
        while (y < size.height) {
            drawLine(Color(0xFFF5E6C8).copy(alpha = 0.048f), Offset(14f, y), Offset(size.width - 14f, y), strokeWidth = 1f)
            y += ruleStep
        }
        // Classic editorial crimson vertical margin line
        drawLine(Color(0xFFEF4444).copy(alpha = 0.16f), Offset(28f, 0f), Offset(28f, size.height), strokeWidth = 1.3f)
    } else {
        // OLED Charcoal Drafting Atelier with crisp micro dot-grid
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color(0xFF0D1426), Color(0xFF0A101E), Color(0xFF070B16))
            )
        )
        val step = 28f
        var y = 24f
        while (y < size.height) {
            var x = 24f
            while (x < size.width) {
                drawCircle(Color(0xFF38BDF8).copy(alpha = 0.10f), radius = 1.2f, center = Offset(x, y))
                x += step
            }
            y += step
        }
    }
}

private fun DrawScope.drawKyotoClaySurface() {
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF132624), Color(0xFF0E1D1C), Color(0xFF091313))
        )
    )
    val c = Offset(size.width * 0.5f, size.height * 0.48f)
    for (i in 1..6) {
        drawCircle(
            color = Color(0xFF5EEAD4).copy(alpha = 0.055f),
            radius = i * 68f,
            center = c,
            style = Stroke(width = 1.4f)
        )
    }
}

private fun DrawScope.drawStorybookPaperSurface() {
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF172C4B), Color(0xFF13233D), Color(0xFF121C31))
        )
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFACC15).copy(alpha = 0.18f), Color.Transparent),
            center = Offset(size.width * 0.85f, size.height * 0.12f),
            radius = size.width * 0.42f
        ),
        radius = size.width * 0.42f,
        center = Offset(size.width * 0.85f, size.height * 0.12f)
    )
}

private fun DrawScope.drawCandyFrostSurface() {
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF28123F), Color(0xFF1B0E2F), Color(0xFF120A22))
        )
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFEC4899).copy(alpha = 0.15f), Color.Transparent),
            center = Offset(size.width * 0.20f, size.height * 0.25f),
            radius = size.width * 0.52f
        ),
        radius = size.width * 0.52f,
        center = Offset(size.width * 0.20f, size.height * 0.25f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF38BDF8).copy(alpha = 0.12f), Color.Transparent),
            center = Offset(size.width * 0.82f, size.height * 0.72f),
            radius = size.width * 0.48f
        ),
        radius = size.width * 0.48f,
        center = Offset(size.width * 0.82f, size.height * 0.72f)
    )
}

// =================================================================================================
// LAYER 2: AUTHENTIC PHYSICS & INPUT SIGNATURES (WEIGHTED SNAP, FLICK MOMENTUM, BEZIER POUR, SWIPE)
// =================================================================================================

/**
 * Layer 2A — Weighted Board Piece Modifier (`MAGNETIC_SNAP`):
 * Lifting a piece elevates it 12dp with a spring overshoot (`dampingRatio = 0.65f`),
 * scales up 1.08×, and adds realistic tabletop shadow elevation.
 */
fun Modifier.weightedBoardPiece(
    lifted: Boolean,
    dampingRatio: Float = 0.65f
): Modifier = composed {
    val liftDp by animateDpAsState(
        targetValue = if (lifted) (-12).dp else 0.dp,
        animationSpec = spring(dampingRatio = dampingRatio, stiffness = Spring.StiffnessMediumLow),
        label = "weightedLift"
    )
    val scale by animateFloatAsState(
        targetValue = if (lifted) 1.08f else 1f,
        animationSpec = spring(dampingRatio = dampingRatio, stiffness = Spring.StiffnessMediumLow),
        label = "weightedScale"
    )
    val shadowPx by animateFloatAsState(
        targetValue = if (lifted) 18f else 2f,
        animationSpec = spring(dampingRatio = dampingRatio),
        label = "weightedShadow"
    )
    this.graphicsLayer {
        translationY = liftDp.toPx()
        scaleX = scale
        scaleY = scale
        shadowElevation = shadowPx
    }
}

/**
 * Layer 2B — Flick & Momentum Physics Engine (`FLICK_MOMENTUM`):
 * Tracks velocity vector (px/sec), surface friction (μ), angular spin decay,
 * and elastic wall/bumper restitution (e) for Carrom, Pool, Air Hockey & Finger Soccer.
 */
data class FlickBodyState(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val angleDeg: Float = 0f,
    val angularVelDeg: Float = 0f
)

object FlickVelocityPhysics {
    fun step(
        body: FlickBodyState,
        dtSec: Float,
        minX: Float,
        maxX: Float,
        minY: Float,
        maxY: Float,
        preset: PhysicsPreset = PhysicsPreset.FLICK_MOMENTUM
    ): Pair<FlickBodyState, Boolean> {
        var nx = body.x + body.vx * dtSec
        var ny = body.y + body.vy * dtSec
        var nvx = body.vx
        var nvy = body.vy
        var bounced = false

        if (nx < minX) { nx = minX; nvx = abs(nvx) * preset.restitution; bounced = true }
        else if (nx > maxX) { nx = maxX; nvx = -abs(nvx) * preset.restitution; bounced = true }

        if (ny < minY) { ny = minY; nvy = abs(nvy) * preset.restitution; bounced = true }
        else if (ny > maxY) { ny = maxY; nvy = -abs(nvy) * preset.restitution; bounced = true }

        val frameFriction = preset.friction
        nvx *= frameFriction
        nvy *= frameFriction
        val nextAngVel = body.angularVelDeg * frameFriction
        if (abs(nvx) < 2f) nvx = 0f
        if (abs(nvy) < 2f) nvy = 0f

        return FlickBodyState(
            x = nx,
            y = ny,
            vx = nvx,
            vy = nvy,
            angleDeg = (body.angleDeg + nextAngVel * dtSec) % 360f,
            angularVelDeg = nextAngVel
        ) to bounced
    }
}

/**
 * Layer 2C — Fluid Bézier Pour Curve (`FLUID_POUR`):
 * Computes smooth parabolic/cubic Bézier liquid trajectories & sine-wave surface ripples.
 */
object FluidBezierSampler {
    fun samplePourPoint(start: Offset, control: Offset, end: Offset, t: Float): Offset {
        val u = (1f - t).coerceIn(0f, 1f)
        val tt = t.coerceIn(0f, 1f)
        return Offset(
            x = u * u * start.x + 2f * u * tt * control.x + tt * tt * end.x,
            y = u * u * start.y + 2f * u * tt * control.y + tt * tt * end.y
        )
    }

    fun surfaceRippleY(baseY: Float, normX: Float, phaseRad: Float, amplitudePx: Float): Float =
        baseY + sin(phaseRad + normX * PI.toFloat() * 2f) * amplitudePx
}

/**
 * Layer 2D — Continuous Swipe-Paint Musical Ladder (`SWIPE_PAINT`):
 * Plays ascending pentatonic musical notes (C5 -> D5 -> E5 -> G5 -> A5 -> C6)
 * as the player drags continuously across Word Search, Nonograms, or Letter Wheel tiles.
 */
class SwipePaintAudioLadder(private val store: TopGamesStore) {
    private var stepIndex = 0
    fun reset() { stepIndex = 0 }
    fun onTileConnected() {
        store.playSwipeNote(stepIndex)
        stepIndex = (stepIndex + 1).coerceAtMost(11)
    }
}

// =================================================================================================
// LAYER 3B: 5 SIGNATURE GENRE WIN CELEBRATIONS (CARD CASCADE, NEON BURST, CROWN DROP, TILE WAVE, CONFETTI)
// =================================================================================================

@Composable
fun SignatureWinCelebrationCanvas(
    celebration: WinCelebration,
    progress: Float,
    seed: Long,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        when (celebration) {
            WinCelebration.CARD_CASCADE -> drawCardWaterfallCascade(progress, seed)
            WinCelebration.NEON_EXPLOSION -> drawNeonShockwaveBurst(progress, seed)
            WinCelebration.CROWN_DROP_2P -> drawChampionCrownDrop(progress, seed)
            WinCelebration.TILE_WAVE -> drawSequentialTileWave(progress)
            WinCelebration.GOLDEN_CONFETTI -> drawGoldenStudioConfetti(progress, seed)
        }
    }
}

private fun DrawScope.drawCardWaterfallCascade(progress: Float, seed: Long) {
    // Classic 52-card Solitaire bouncing waterfall cascade!
    val rng = Random(seed.toInt() * 31 + 7)
    val cardCount = 26
    val cardW = (size.width * 0.13f).coerceIn(42f, 64f)
    val cardH = cardW * 1.38f
    val floorY = size.height - cardH * 0.65f
    val suits = listOf(Color(0xFFEF4444), Color(0xFF0F172A), Color(0xFFEF4444), Color(0xFF0F172A))

    for (i in 0 until cardCount) {
        val launchT = i * 0.025f
        val localT = ((progress - launchT) * 1.45f).coerceIn(0f, 1.5f)
        if (localT <= 0f) continue

        val startX = size.width * (0.16f + (i % 4) * 0.22f)
        val startY = size.height * 0.18f
        val dirX = if (i % 2 == 0) 1f else -1f
        val vx = dirX * (90f + rng.nextFloat() * 165f)
        val vy0 = -(70f + rng.nextFloat() * 140f)
        val g = 780f

        // Compute bouncing trajectory with 2 floor bounces (restitution = 0.72)
        val cx = startX + vx * localT
        var cy = startY + vy0 * localT + 0.5f * g * localT * localT
        if (cy > floorY) {
            val overshoot = cy - floorY
            val bounceWave = abs(sin(overshoot * 0.011f))
            cy = floorY - bounceWave * (size.height * 0.28f * (1f - (localT * 0.45f).coerceIn(0f, 0.85f)))
        }
        val suitCol = suits[i % 4]
        val rotDeg = dirX * localT * 42f

        // Draw trailing card echo + crisp sculpted foreground card
        for (ghost in 1 downTo 0) {
            val gx = cx - vx * ghost * 0.032f
            val gy = cy - ghost * 5f
            val alpha = if (ghost == 0) 0.96f else 0.34f
            rotate(rotDeg, pivot = Offset(gx, gy)) {
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.28f * alpha),
                    topLeft = Offset(gx - cardW / 2f + 4f, gy - cardH / 2f + 6f),
                    size = Size(cardW, cardH),
                    cornerRadius = CornerRadius(8f, 8f)
                )
                drawRoundRect(
                    color = Color(0xFFFAF8F5).copy(alpha = alpha),
                    topLeft = Offset(gx - cardW / 2f, gy - cardH / 2f),
                    size = Size(cardW, cardH),
                    cornerRadius = CornerRadius(8f, 8f)
                )
                drawRoundRect(
                    color = Color(0xFFE2E8F0).copy(alpha = alpha),
                    topLeft = Offset(gx - cardW / 2f, gy - cardH / 2f),
                    size = Size(cardW, cardH),
                    cornerRadius = CornerRadius(8f, 8f),
                    style = Stroke(width = 1.6f)
                )
                // Center suit emblem (diamond / spade pip)
                val pipR = cardW * 0.22f
                if (i % 2 == 0) {
                    val diamond = Path().apply {
                        moveTo(gx, gy - pipR * 1.25f)
                        lineTo(gx + pipR, gy)
                        lineTo(gx, gy + pipR * 1.25f)
                        lineTo(gx - pipR, gy)
                        close()
                    }
                    drawPath(diamond, suitCol.copy(alpha = alpha))
                } else {
                    drawCircle(suitCol.copy(alpha = alpha), radius = pipR * 0.85f, center = Offset(gx, gy))
                }
                // Corner mini pips
                drawCircle(suitCol.copy(alpha = alpha), radius = 3.2f, center = Offset(gx - cardW * 0.32f, gy - cardH * 0.34f))
                drawCircle(suitCol.copy(alpha = alpha), radius = 3.2f, center = Offset(gx + cardW * 0.32f, gy + cardH * 0.34f))
            }
        }
    }
}

private fun DrawScope.drawNeonShockwaveBurst(progress: Float, seed: Long) {
    val center = Offset(size.width * 0.5f, size.height * 0.44f)
    val maxR = size.maxDimension * 0.65f
    val rings = listOf(Color(0xFF38BDF8), Color(0xFFF43F5E), Color(0xFFFACC15))
    rings.forEachIndexed { idx, col ->
        val p = ((progress - idx * 0.08f) * 1.35f).coerceIn(0f, 1f)
        if (p > 0f && p < 1f) {
            drawCircle(
                color = col.copy(alpha = (1f - p) * 0.82f),
                radius = p * maxR,
                center = center,
                style = Stroke(width = (10f * (1f - p)).coerceAtLeast(1.5f))
            )
        }
    }
    val rng = Random(seed.toInt() * 43 + 11)
    for (i in 0 until 44) {
        val ang = rng.nextFloat() * (2f * PI.toFloat())
        val spd = 140f + rng.nextFloat() * 340f
        val dist = spd * progress
        val col = rings[i % rings.size]
        val alpha = (1f - progress * 0.9f).coerceIn(0f, 1f)
        val tip = Offset(center.x + cos(ang) * dist, center.y + sin(ang) * dist)
        val tail = Offset(center.x + cos(ang) * (dist - 22f).coerceAtLeast(0f), center.y + sin(ang) * (dist - 22f).coerceAtLeast(0f))
        drawLine(col.copy(alpha = alpha), tail, tip, strokeWidth = 4f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawChampionCrownDrop(progress: Float, seed: Long) {
    // Dramatic golden champion crown descending cleanly into upper arena + radial rays & sparks!
    val cx = size.width * 0.5f
    val targetY = size.height * 0.32f
    val dropP = (progress * 2.2f).coerceIn(0f, 1f)
    val bounceY = targetY - (1f - dropP) * 140f - sin(dropP * PI.toFloat()) * 18f

    // Radiant golden spotlight beams behind crown
    val rayAlpha = (0.38f * (1f - progress * 0.4f)).coerceIn(0f, 0.45f)
    for (i in 0 until 12) {
        val ang = (i * 30f + progress * 45f) * (PI.toFloat() / 180f)
        val end = Offset(cx + cos(ang) * 170f, bounceY + sin(ang) * 170f)
        drawLine(VaultPalette.Gold.copy(alpha = rayAlpha), Offset(cx, bounceY), end, strokeWidth = 5f, cap = StrokeCap.Round)
    }

    // 3D Sculpted Gold Crown silhouette
    val cw = 92f
    val ch = 58f
    val crownPath = Path().apply {
        moveTo(cx - cw * 0.48f, bounceY + ch * 0.36f)
        lineTo(cx - cw * 0.54f, bounceY - ch * 0.28f)
        lineTo(cx - cw * 0.22f, bounceY + ch * 0.02f)
        lineTo(cx, bounceY - ch * 0.48f)
        lineTo(cx + cw * 0.22f, bounceY + ch * 0.02f)
        lineTo(cx + cw * 0.54f, bounceY - ch * 0.28f)
        lineTo(cx + cw * 0.48f, bounceY + ch * 0.36f)
        close()
    }
    drawPath(
        crownPath,
        brush = Brush.verticalGradient(listOf(Color(0xFFFEF08A), Color(0xFFF59E0B), Color(0xFFB45309)))
    )
    drawPath(crownPath, color = Color.White.copy(alpha = 0.75f), style = Stroke(width = 2.4f))
    // Crown jewels
    drawCircle(Color(0xFFEF4444), radius = 6f, center = Offset(cx, bounceY + ch * 0.12f))
    drawCircle(Color(0xFF38BDF8), radius = 4.5f, center = Offset(cx - cw * 0.26f, bounceY + ch * 0.14f))
    drawCircle(Color(0xFF10B981), radius = 4.5f, center = Offset(cx + cw * 0.26f, bounceY + ch * 0.14f))

    // Celebration sparks around crown
    drawNeonShockwaveBurst((progress * 0.85f).coerceIn(0f, 1f), seed + 99L)
}

private fun DrawScope.drawSequentialTileWave(progress: Float) {
    // Sequential diagonal wave ripple across 6×9 luminous puzzle tiles from top-left to bottom-right!
    val cols = 6
    val rows = 9
    val cellW = size.width / cols
    val cellH = size.height / rows
    val maxDiag = (cols + rows - 2).toFloat()
    val waveHead = progress * 1.45f
    val palette = listOf(Color(0xFF38BDF8), Color(0xFF10B981), Color(0xFFFACC15), Color(0xFFA855F7))

    for (r in 0 until rows) {
        for (c in 0 until cols) {
            val diagNorm = (r + c) / maxDiag
            val dist = abs(waveHead - diagNorm)
            if (dist < 0.28f) {
                val intensity = (1f - dist / 0.28f) * (1f - progress * 0.55f).coerceIn(0.2f, 1f)
                val col = palette[(r + c) % palette.size]
                val pad = 6f + (1f - intensity) * 8f
                drawRoundRect(
                    color = col.copy(alpha = intensity * 0.42f),
                    topLeft = Offset(c * cellW + pad, r * cellH + pad),
                    size = Size((cellW - pad * 2f).coerceAtLeast(4f), (cellH - pad * 2f).coerceAtLeast(4f)),
                    cornerRadius = CornerRadius(12f, 12f)
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = intensity * 0.65f),
                    topLeft = Offset(c * cellW + pad, r * cellH + pad),
                    size = Size((cellW - pad * 2f).coerceAtLeast(4f), (cellH - pad * 2f).coerceAtLeast(4f)),
                    cornerRadius = CornerRadius(12f, 12f),
                    style = Stroke(width = 2f)
                )
            }
        }
    }
}

private fun DrawScope.drawGoldenStudioConfetti(progress: Float, seed: Long) {
    val rng = Random(seed.toInt() * 79 + 13)
    val colors = listOf(
        VaultPalette.Gold, VaultPalette.Emerald, VaultPalette.Pink,
        VaultPalette.Sky, VaultPalette.Indigo, VaultPalette.Violet, Color.White
    )
    for (i in 0 until 68) {
        val side = i % 2
        val startX = if (side == 0) size.width * 0.08f else size.width * 0.92f
        val startY = size.height * 0.95f
        val vx = (if (side == 0) 1f else -1f) * (0.22f + rng.nextFloat() * 0.56f) * size.width
        val vy = -(0.88f + rng.nextFloat() * 0.52f) * size.height
        val g = 1.15f * size.height
        val x = startX + vx * progress
        val y = startY + vy * progress + 0.5f * g * progress * progress
        val alpha = (1f - (progress - 0.65f).coerceAtLeast(0f) * 2.8f).coerceIn(0f, 1f)
        val sz = 7f + rng.nextFloat() * 8f
        val col = colors[i % colors.size]
        rotate(progress * (180f + (i % 5) * 90f), pivot = Offset(x, y)) {
            drawRoundRect(
                color = col.copy(alpha = alpha),
                topLeft = Offset(x - sz / 2f, y - sz * 0.35f),
                size = Size(sz, sz * 0.7f),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }
    }
}
