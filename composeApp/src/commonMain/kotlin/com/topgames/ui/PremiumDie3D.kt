package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Top-of-Board Recessed Emerald Felt & Brushed Gold Dice Tray.
 * Placed cleanly above the board in Ludo, Snakes & Ladders, Backgammon, and Shut the Box
 * so the die never covers board tiles and both players read every roll without snapping.
 */
@Composable
fun TopDiceTrayBar(
    playerLabel: String,
    dieValue: Int,
    rollTriggerId: Int,
    onRollClick: () -> Unit,
    onRollSettled: (Int) -> Unit = {},
    onImpactSound: () -> Unit = {},
    subtitle: String = "Tap die to roll",
    enabled: Boolean = true,
    secondDieValue: Int? = null,
    accentColor: Color = Color(0xFFF5B041),
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF111822).copy(alpha = 0.94f),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.55f)),
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = playerLabel.uppercase(),
                    color = accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.1.sp,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    color = Color(0xFFCBD5E1),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }

            // Recessed Emerald Felt Dice Well
            Box(
                modifier = Modifier
                    .background(
                        brush = com.topgames.ui.SafeBrush.radialGradient(
                            colors = listOf(Color(0xFF146345), Color(0xFF0A3626))
                        ),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PhysicsLockedPremiumDie3D(
                        targetValue = dieValue,
                        rollTriggerId = rollTriggerId,
                        enabled = enabled,
                        onRollRequest = onRollClick,
                        onRollAnimationComplete = onRollSettled,
                        onImpactSound = onImpactSound,
                        dieSize = if (secondDieValue != null) 48.dp else 54.dp
                    )
                    if (secondDieValue != null) {
                        PhysicsLockedPremiumDie3D(
                            targetValue = secondDieValue,
                            rollTriggerId = rollTriggerId,
                            enabled = enabled,
                            onRollRequest = onRollClick,
                            onRollAnimationComplete = {},
                            onImpactSound = {},
                            dieSize = 48.dp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Zero-Snap Physics-Locked 3D Ivory & Brushed-Gold Die:
 * - Cycles intermediate faces ONLY while airborne and spinning fast (0..245ms).
 * - Locks onto the exact `targetValue` BEFORE touchdown (at 245ms) so the landing bounce
 *   never flashes a wrong number or snaps at the end.
 */
@Composable
fun PhysicsLockedPremiumDie3D(
    targetValue: Int,
    rollTriggerId: Int,
    onRollRequest: () -> Unit,
    onRollAnimationComplete: (Int) -> Unit = {},
    onImpactSound: () -> Unit = {},
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    dieSize: Dp = 62.dp
) {
    val haptic = LocalHapticFeedback.current

    var displayedFace by remember { mutableIntStateOf(targetValue.coerceIn(1, 6)) }
    var isAnimating by remember { mutableIntStateOf(0) }

    val spinDeg = remember { Animatable(0f) }
    val bounceDp = remember { Animatable(0f) }
    val scaleFactor = remember { Animatable(1f) }

    LaunchedEffect(rollTriggerId) {
        if (rollTriggerId == 0) {
            displayedFace = targetValue.coerceIn(1, 6)
            return@LaunchedEffect
        }
        isAnimating = 1
        val finalFace = targetValue.coerceIn(1, 6)
        runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }

        // 1. Tumble & decelerate spin to exact 720° multiple (upright alignment, zero snap!)
        val spinJob = launch {
            spinDeg.snapTo(0f)
            spinDeg.animateTo(
                targetValue = 720f,
                animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing)
            )
        }

        // 2. Airborne arc + realistic damped table bounce
        val bounceJob = launch {
            bounceDp.animateTo(22f, tween(durationMillis = 185, easing = FastOutSlowInEasing))
            bounceDp.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.50f,
                    stiffness = Spring.StiffnessMedium
                )
            )
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
            onImpactSound()
        }

        // 3. Subtle squash-and-stretch impact pulse
        val scaleJob = launch {
            scaleFactor.animateTo(1.14f, tween(165))
            scaleFactor.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.58f, stiffness = 420f)
            )
        }

        // 4. Decelerating face tumble (0..245ms), then LOCK exact result BEFORE touchdown!
        val tumbleDelays = listOf(45L, 55L, 65L, 80L)
        for (stepDelay in tumbleDelays) {
            val nextRandom = ((displayedFace + Random.nextInt(1, 5) - 1) % 6) + 1
            displayedFace = nextRandom
            delay(stepDelay)
        }
        // Lock true rolled number BEFORE landing so touchdown is 100% consistent
        displayedFace = finalFace

        spinJob.join()
        bounceJob.join()
        scaleJob.join()

        isAnimating = 0
        onRollAnimationComplete(finalFace)
    }

    Box(
        modifier = modifier
            .size(dieSize * 1.32f)
            .clickable(
                enabled = enabled && isAnimating == 0,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (enabled && isAnimating == 0) onRollRequest()
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(dieSize * 1.32f)) {
            val cubePx = dieSize.toPx()
            val cx = size.width / 2f
            val liftPx = bounceDp.value.dp.toPx()
            val cy = (size.height / 2f) - liftPx

            // Dynamic Felt Contact Shadow
            val shadowScale = (1f - (bounceDp.value / 52f)).coerceIn(0.55f, 1f)
            drawOval(
                brush = com.topgames.ui.SafeBrush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.50f * shadowScale),
                        Color.Black.copy(alpha = 0.16f * shadowScale),
                        Color.Transparent
                    ),
                    center = Offset(cx + 3.dp.toPx(), (size.height / 2f) + cubePx * 0.40f),
                    radius = cubePx * 0.56f * shadowScale
                ),
                topLeft = Offset(
                    cx - cubePx * 0.50f * shadowScale + 3.dp.toPx(),
                    (size.height / 2f) + cubePx * 0.26f
                ),
                size = Size(cubePx * 1.00f * shadowScale, cubePx * 0.28f * shadowScale)
            )

            val rad = (spinDeg.value % 360f) * (PI.toFloat() / 180f)
            val arcX = sin(rad * 2f) * 4.5.dp.toPx() * (bounceDp.value / 22f)
            val arcY = cos(rad * 2f) * 2.5.dp.toPx() * (bounceDp.value / 22f)

            withTransform({
                translate(left = arcX, top = arcY)
                rotate(degrees = spinDeg.value, pivot = Offset(cx, cy))
                scale(scaleX = scaleFactor.value, scaleY = scaleFactor.value, pivot = Offset(cx, cy))
            }) {
                drawIsometricIvoryGoldCube(
                    center = Offset(cx, cy),
                    cubeSize = cubePx,
                    topValue = displayedFace
                )
            }
        }
    }
}

internal fun DrawScope.drawIsometricIvoryGoldCube(
    center: Offset,
    cubeSize: Float,
    topValue: Int
) {
    val half = cubeSize * 0.43f
    val wallDepth = cubeSize * 0.16f
    val corner = cubeSize * 0.16f

    val ivoryLight = Color(0xFFFFFDF8)
    val ivoryMid = Color(0xFFF3EAD8)
    val ivoryShade = Color(0xFFD6C7AE)
    val ivoryWall = Color(0xFFB5A282)
    val goldBright = Color(0xFFF7C96B)
    val goldMid = Color(0xFFD49B35)
    val goldDark = Color(0xFF7A5110)

    val outerTopLeft = Offset(center.x - half, center.y - half - wallDepth * 0.35f)
    val outerSize = Size(half * 2f, half * 2f + wallDepth)

    // Outer Brushed Gold Frame
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(goldBright, goldMid, goldDark),
            start = outerTopLeft,
            end = Offset(outerTopLeft.x + outerSize.width, outerTopLeft.y + outerSize.height)
        ),
        topLeft = outerTopLeft,
        size = outerSize,
        cornerRadius = CornerRadius(corner, corner)
    )

    // 3D Lower Side Wall Thickness
    val inset = 2.6.dp.toPx()
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(ivoryShade, ivoryWall),
            startY = outerTopLeft.y + half * 1.65f,
            endY = outerTopLeft.y + outerSize.height - inset
        ),
        topLeft = Offset(outerTopLeft.x + inset, outerTopLeft.y + half * 1.65f),
        size = Size(outerSize.width - inset * 2f, wallDepth * 0.85f),
        cornerRadius = CornerRadius(corner * 0.65f, corner * 0.65f)
    )

    // Top Ivory Face
    val faceTopLeft = Offset(outerTopLeft.x + inset, outerTopLeft.y + inset)
    val faceSize = Size(half * 2f - inset * 2f, half * 2f - inset * 2f)

    drawRoundRect(
        brush = com.topgames.ui.SafeBrush.radialGradient(
            colors = listOf(ivoryLight, ivoryMid, ivoryShade),
            center = Offset(faceTopLeft.x + faceSize.width * 0.30f, faceTopLeft.y + faceSize.height * 0.25f),
            radius = faceSize.width * 0.95f
        ),
        topLeft = faceTopLeft,
        size = faceSize,
        cornerRadius = CornerRadius(corner * 0.80f, corner * 0.80f)
    )

    // Top Specular Rim
    drawRoundRect(
        color = Color.White.copy(alpha = 0.68f),
        topLeft = faceTopLeft,
        size = faceSize,
        cornerRadius = CornerRadius(corner * 0.80f, corner * 0.80f),
        style = Stroke(width = 1.1.dp.toPx())
    )

    // Recessed Glossy Pips (Crimson for 1 & 6, Obsidian for 2-5)
    val faceCenter = Offset(
        faceTopLeft.x + faceSize.width / 2f,
        faceTopLeft.y + faceSize.height / 2f
    )
    val spread = faceSize.width * 0.27f
    val pipRadius = if (topValue == 1) faceSize.width * 0.14f else faceSize.width * 0.095f
    val isCrimson = (topValue == 1 || topValue == 6)

    val offsets = when (topValue) {
        1 -> listOf(Offset.Zero)
        2 -> listOf(Offset(-spread, -spread), Offset(spread, spread))
        3 -> listOf(Offset(-spread, -spread), Offset.Zero, Offset(spread, spread))
        4 -> listOf(
            Offset(-spread, -spread), Offset(spread, -spread),
            Offset(-spread, spread), Offset(spread, spread)
        )
        5 -> listOf(
            Offset(-spread, -spread), Offset(spread, -spread),
            Offset.Zero,
            Offset(-spread, spread), Offset(spread, spread)
        )
        else -> listOf(
            Offset(-spread, -spread), Offset(spread, -spread),
            Offset(-spread, 0f), Offset(spread, 0f),
            Offset(-spread, spread), Offset(spread, spread)
        )
    }

    offsets.forEach { rel ->
        val p = faceCenter + rel
        // Gold Socket Ring
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(goldDark, goldBright),
                start = Offset(p.x - pipRadius, p.y - pipRadius),
                end = Offset(p.x + pipRadius, p.y + pipRadius)
            ),
            radius = pipRadius + 1.2.dp.toPx(),
            center = p
        )
        // Recessed Enamel Center
        drawCircle(
            brush = com.topgames.ui.SafeBrush.radialGradient(
                colors = if (isCrimson) {
                    listOf(Color(0xFF6E0D0D), Color(0xFFC62828), Color(0xFFE53935))
                } else {
                    listOf(Color(0xFF090B10), Color(0xFF1C222D), Color(0xFF2E3646))
                },
                center = Offset(p.x + pipRadius * 0.25f, p.y + pipRadius * 0.25f),
                radius = pipRadius * 1.15f
            ),
            radius = pipRadius,
            center = p
        )
        // Specular Gleam
        drawCircle(
            color = Color.White.copy(alpha = 0.45f),
            radius = pipRadius * 0.26f,
            center = Offset(p.x - pipRadius * 0.30f, p.y - pipRadius * 0.30f)
        )
    }
}
