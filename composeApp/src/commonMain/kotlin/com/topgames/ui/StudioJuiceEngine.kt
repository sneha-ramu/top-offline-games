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
            brush = com.topgames.ui.SafeBrush.radialGradient(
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
    val outline = Color(
        red = (darkColors[cIdx].red * 0.55f).coerceIn(0f, 1f),
        green = (darkColors[cIdx].green * 0.55f).coerceIn(0f, 1f),
        blue = (darkColors[cIdx].blue * 0.55f).coerceIn(0f, 1f),
        alpha = 0.85f * alpha
    )
    val grad = com.topgames.ui.SafeBrush.radialGradient(
        colors = listOf(Color.White.copy(alpha = 0.65f * alpha), hi, lo),
        center = Offset(center.x - r * 0.30f, center.y - r * 0.34f),
        radius = r * 1.50f
    )
    val rimWidth = (r * 0.11f).coerceIn(1.4f, 2.6f)

    when (cIdx) {
        0 -> {
            // 0: Ruby Glossy Heart Candy (signature Candy Crush / Royal Match red piece!)
            val heart = Path().apply {
                moveTo(center.x, center.y + r * 0.96f)
                cubicTo(center.x - r * 1.18f, center.y + r * 0.25f, center.x - r * 1.15f, center.y - r * 0.85f, center.x - r * 0.45f, center.y - r * 0.88f)
                cubicTo(center.x - r * 0.12f, center.y - r * 0.90f, center.x, center.y - r * 0.56f, center.x, center.y - r * 0.44f)
                cubicTo(center.x, center.y - r * 0.56f, center.x + r * 0.12f, center.y - r * 0.90f, center.x + r * 0.45f, center.y - r * 0.88f)
                cubicTo(center.x + r * 1.15f, center.y - r * 0.85f, center.x + r * 1.18f, center.y + r * 0.25f, center.x, center.y + r * 0.96f)
                close()
            }
            drawPath(heart, brush = grad)
            drawPath(heart, color = outline, style = Stroke(width = rimWidth))
            // Inner glowing heart highlight
            drawOval(Color.White.copy(alpha = 0.42f * alpha), Offset(center.x - r * 0.66f, center.y - r * 0.66f), Size(r * 0.42f, r * 0.26f))
            drawCircle(Color.White.copy(alpha = 0.30f * alpha), radius = r * 0.15f, center = Offset(center.x + r * 0.42f, center.y - r * 0.48f))
        }
        1 -> {
            // 1: Tangerine Plump 5-Point Star Candy (warm citrus starburst!)
            val star = Path().apply {
                for (i in 0 until 10) {
                    val ang = (-90.0 + i * 36.0) * PI / 180.0
                    val rad = if (i % 2 == 0) r * 1.06f else r * 0.54f
                    val px = center.x + (rad * cos(ang)).toFloat()
                    val py = center.y + (rad * sin(ang)).toFloat()
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(star, brush = grad)
            drawPath(star, color = outline, style = Stroke(width = rimWidth, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            // Bright faceted inner pentagon glow
            drawCircle(Color(0xFFFFF3C4).copy(alpha = 0.45f * alpha), radius = r * 0.34f, center = center)
        }
        2 -> {
            // 2: Golden Lemon Drop Crystal (faceted bright citrus drop!)
            val drop = Path().apply {
                moveTo(center.x, center.y - r * 1.04f)
                cubicTo(center.x + r * 1.12f, center.y - r * 0.12f, center.x + r * 0.98f, center.y + r * 0.98f, center.x, center.y + r * 0.98f)
                cubicTo(center.x - r * 0.98f, center.y + r * 0.98f, center.x - r * 1.12f, center.y - r * 0.12f, center.x, center.y - r * 1.04f)
                close()
            }
            drawPath(drop, brush = grad)
            drawPath(drop, color = outline, style = Stroke(width = rimWidth))
            // Inner crystal facet reflection
            val innerFacet = Path().apply {
                moveTo(center.x, center.y - r * 0.58f)
                lineTo(center.x + r * 0.44f, center.y + r * 0.28f)
                lineTo(center.x, center.y + r * 0.58f)
                lineTo(center.x - r * 0.44f, center.y + r * 0.28f)
                close()
            }
            drawPath(innerFacet, Color.White.copy(alpha = 0.28f * alpha))
        }
        3 -> {
            // 3: Emerald Bevelled Mint Pillow Cushion (with crisp inner bevel + diagonal sugar sheen!)
            drawRoundRect(
                brush = grad,
                topLeft = Offset(center.x - r * 0.94f, center.y - r * 0.94f),
                size = Size(r * 1.88f, r * 1.88f),
                cornerRadius = CornerRadius(r * 0.52f, r * 0.52f)
            )
            drawRoundRect(
                color = outline,
                topLeft = Offset(center.x - r * 0.94f, center.y - r * 0.94f),
                size = Size(r * 1.88f, r * 1.88f),
                cornerRadius = CornerRadius(r * 0.52f, r * 0.52f),
                style = Stroke(width = rimWidth)
            )
            // Inner bevelled pillow face
            drawRoundRect(
                color = Color.White.copy(alpha = 0.26f * alpha),
                topLeft = Offset(center.x - r * 0.56f, center.y - r * 0.56f),
                size = Size(r * 1.12f, r * 1.12f),
                cornerRadius = CornerRadius(r * 0.28f, r * 0.28f),
                style = Stroke(width = rimWidth)
            )
        }
        4 -> {
            // 4: Sapphire Peppermint Swirl Lollipop (classic swirling hard candy!)
            drawCircle(brush = grad, radius = r * 0.96f, center = center)
            drawCircle(color = outline, radius = r * 0.96f, center = center, style = Stroke(width = rimWidth))
            // 4 crisp white peppermint spiral swirl arcs
            val swirlColor = Color.White.copy(alpha = 0.65f * alpha)
            for (k in 0 until 4) {
                val baseAng = k * 90.0 * PI / 180.0
                val midAng = (k * 90.0 + 38.0) * PI / 180.0
                val endAng = (k * 90.0 + 72.0) * PI / 180.0
                val sp = Path().apply {
                    moveTo(center.x, center.y)
                    quadraticTo(
                        center.x + (r * 0.54f * cos(midAng)).toFloat(),
                        center.y + (r * 0.54f * sin(midAng)).toFloat(),
                        center.x + (r * 0.80f * cos(endAng)).toFloat(),
                        center.y + (r * 0.80f * sin(endAng)).toFloat()
                    )
                }
                drawPath(sp, color = swirlColor, style = Stroke(width = (r * 0.16f).coerceIn(1.8f, 3.4f), cap = StrokeCap.Round))
            }
            drawCircle(Color.White.copy(alpha = 0.85f * alpha), radius = r * 0.18f, center = center)
        }
        else -> {
            // 5: Amethyst Royal Faceted Crown Diamond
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
            drawPath(hex, color = outline, style = Stroke(width = rimWidth))
            val innerHex = Path().apply {
                for (k in 0..5) {
                    val a = (k * 60f - 30f) * PI.toFloat() / 180f
                    val px = center.x + cos(a) * r * 0.54f
                    val py = center.y + sin(a) * r * 0.54f
                    if (k == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            drawPath(innerHex, Color.White.copy(alpha = 0.25f * alpha))
            drawPath(innerHex, Color.White.copy(alpha = 0.50f * alpha), style = Stroke(width = 1.2f))
        }
    }

    // Crisp wet sugar-glaze specular highlight on top-left of every candy!
    drawOval(
        color = Color.White.copy(alpha = 0.62f * alpha),
        topLeft = Offset(center.x - r * 0.54f, center.y - r * 0.60f),
        size = Size(r * 0.48f, r * 0.24f)
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.82f * alpha),
        radius = r * 0.11f,
        center = Offset(center.x - r * 0.48f, center.y - r * 0.52f)
    )

    // Striped Power-Up overlay (Horizontal = 1, Vertical = 2)
    if (special == 1 || special == 2) {
        val stripeCol = Color.White.copy(alpha = 0.90f * alpha)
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

// ==================== 4. 3D SCULPTED TEARDROP BOARD PAWN (LUDO & SNAKES — PLAY STORE STANDARD) ====================

fun DrawScope.draw3DBoardPawn(
    center: Offset,
    radius: Float,
    color: Color,
    highlighted: Boolean = false,
    liftPx: Float = 0f
) {
    // 1. Soft elliptical ground contact shadow directly on the square (shrinks gently while airborne)
    val shadowScale = (1f - liftPx / (radius * 4.5f)).coerceIn(0.68f, 1f)
    drawOval(
        color = Color.Black.copy(alpha = (0.36f * shadowScale).coerceIn(0.14f, 0.36f)),
        topLeft = Offset(center.x - radius * 0.92f * shadowScale, center.y + radius * 0.16f),
        size = Size(radius * 1.84f * shadowScale, radius * 0.62f * shadowScale)
    )

    // 2. Pulsing gold base halo under legal movable pawns
    if (highlighted) {
        drawOval(
            color = VaultPalette.Gold.copy(alpha = 0.36f),
            topLeft = Offset(center.x - radius * 1.38f, center.y - radius * 0.08f),
            size = Size(radius * 2.76f, radius * 1.06f)
        )
        drawOval(
            color = VaultPalette.Gold,
            topLeft = Offset(center.x - radius * 1.24f, center.y),
            size = Size(radius * 2.48f, radius * 0.92f),
            style = Stroke(width = 2.6f)
        )
    }

    // 3. Standing 3D Teardrop Pawn Body (compact height so row-0 & col-14 pawns NEVER clip board edges!)
    val footY = center.y + radius * 0.40f - liftPx
    val headCy = center.y - radius * 0.40f - liftPx
    val headR = radius * 0.78f

    val outerPath = Path().apply {
        moveTo(center.x, footY)
        cubicTo(
            center.x - headR * 0.72f, footY - headR * 0.42f,
            center.x - headR * 1.12f, headCy + headR * 0.52f,
            center.x - headR, headCy
        )
        cubicTo(
            center.x - headR, headCy - headR * 0.62f,
            center.x - headR * 0.56f, headCy - headR,
            center.x, headCy - headR
        )
        cubicTo(
            center.x + headR * 0.56f, headCy - headR,
            center.x + headR, headCy - headR * 0.62f,
            center.x + headR, headCy
        )
        cubicTo(
            center.x + headR * 1.12f, headCy + headR * 0.52f,
            center.x + headR * 0.72f, footY - headR * 0.42f,
            center.x, footY
        )
        close()
    }

    // Crisp outer dark contour + bright white ceramic shell rim (pops on EVERY square color!)
    drawPath(outerPath, Color(0xFF0F172A).copy(alpha = 0.62f), style = Stroke(width = (radius * 0.24f).coerceIn(2.2f, 4.0f)))
    drawPath(outerPath, Color(0xFFFFFDF9))

    // Inner glossy 3D shaded teardrop core
    val innerHeadR = headR * 0.80f
    val innerFootY = footY - radius * 0.18f
    val innerPath = Path().apply {
        moveTo(center.x, innerFootY)
        cubicTo(
            center.x - innerHeadR * 0.68f, innerFootY - innerHeadR * 0.42f,
            center.x - innerHeadR * 1.08f, headCy + innerHeadR * 0.48f,
            center.x - innerHeadR, headCy
        )
        cubicTo(
            center.x - innerHeadR, headCy - innerHeadR * 0.60f,
            center.x - innerHeadR * 0.54f, headCy - innerHeadR,
            center.x, headCy - innerHeadR
        )
        cubicTo(
            center.x + innerHeadR * 0.54f, headCy - innerHeadR,
            center.x + innerHeadR, headCy - innerHeadR * 0.60f,
            center.x + innerHeadR, headCy
        )
        cubicTo(
            center.x + innerHeadR * 1.08f, headCy + innerHeadR * 0.48f,
            center.x + innerHeadR * 0.68f, innerFootY - innerHeadR * 0.42f,
            center.x, innerFootY
        )
        close()
    }

    val darkerTone = Color(
        red = (color.red * 0.64f).coerceIn(0f, 1f),
        green = (color.green * 0.64f).coerceIn(0f, 1f),
        blue = (color.blue * 0.64f).coerceIn(0f, 1f),
        alpha = 1f
    )
    drawPath(
        path = innerPath,
        brush = com.topgames.ui.SafeBrush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.55f), color, darkerTone),
            center = Offset(center.x - innerHeadR * 0.30f, headCy - innerHeadR * 0.30f),
            radius = innerHeadR * 2.15f
        )
    )

    // 4. Sculpted inner pearl ring + color jewel center inside teardrop head (classic Ludo King token!)
    drawCircle(
        color = Color.White.copy(alpha = 0.94f),
        radius = innerHeadR * 0.46f,
        center = Offset(center.x, headCy)
    )
    drawCircle(
        color = color,
        radius = innerHeadR * 0.28f,
        center = Offset(center.x, headCy)
    )
    // Specular glass highlight glint on top-left crown
    drawCircle(
        color = Color.White.copy(alpha = 0.80f),
        radius = innerHeadR * 0.18f,
        center = Offset(center.x - innerHeadR * 0.34f, headCy - innerHeadR * 0.42f)
    )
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

