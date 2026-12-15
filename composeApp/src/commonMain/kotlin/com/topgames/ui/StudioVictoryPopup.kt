package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class VictoryPopupTheme(
    val cardTop: Color,
    val cardBottom: Color,
    val borderGold: Color,
    val borderGoldLight: Color,
    val glowColor: Color,
    val plaqueBg: Color,
    val headlineLabel: String
)

private fun themeForVictorySurface(material: SurfaceMaterial, kind: OutcomeKind): VictoryPopupTheme {
    if (kind == OutcomeKind.LOSS) {
        return VictoryPopupTheme(
            cardTop = Color(0xFF211624),
            cardBottom = Color(0xFF120C16),
            borderGold = Color(0xFFF87171),
            borderGoldLight = Color(0xFFFCA5A5),
            glowColor = Color(0xFFEF4444),
            plaqueBg = Color(0xFF2D1720),
            headlineLabel = "ROUND OVER"
        )
    }
    if (kind == OutcomeKind.DRAW) {
        return VictoryPopupTheme(
            cardTop = Color(0xFF152033),
            cardBottom = Color(0xFF0D1422),
            borderGold = Color(0xFF38BDF8),
            borderGoldLight = Color(0xFF7DD3FC),
            glowColor = Color(0xFF0EA5E9),
            plaqueBg = Color(0xFF13263E),
            headlineLabel = "DRAW MATCH!"
        )
    }
    return when (material) {
        SurfaceMaterial.CASINO_FELT_EMERALD, SurfaceMaterial.CASINO_FELT_ROYAL -> VictoryPopupTheme(
            cardTop = Color(0xFF182231),
            cardBottom = Color(0xFF0E141F),
            borderGold = Color(0xFFE5B454),
            borderGoldLight = Color(0xFFFDE69E),
            glowColor = Color(0xFFF5B041),
            plaqueBg = Color(0xFF1B2027),
            headlineLabel = "LEVEL CLEARED!"
        )
        SurfaceMaterial.CASINO_FELT_BURGUNDY -> VictoryPopupTheme(
            cardTop = Color(0xFF2E121D),
            cardBottom = Color(0xFF190910),
            borderGold = Color(0xFFEFC164),
            borderGoldLight = Color(0xFFFEF0B5),
            glowColor = Color(0xFFF5B041),
            plaqueBg = Color(0xFF3A1624),
            headlineLabel = "JACKPOT WIN!"
        )
        SurfaceMaterial.WOOD_MAHOGANY, SurfaceMaterial.WOOD_WALNUT -> VictoryPopupTheme(
            cardTop = Color(0xFF261811),
            cardBottom = Color(0xFF150D09),
            borderGold = Color(0xFFE8B758),
            borderGoldLight = Color(0xFFFDE69E),
            glowColor = Color(0xFFF59E0B),
            plaqueBg = Color(0xFF2E1D13),
            headlineLabel = "LEVEL CLEARED!"
        )
        SurfaceMaterial.NEON_GLASS -> VictoryPopupTheme(
            cardTop = Color(0xFF141D36),
            cardBottom = Color(0xFF0B1020),
            borderGold = Color(0xFFE8B758),
            borderGoldLight = Color(0xFFFDE69E),
            glowColor = Color(0xFF38BDF8),
            plaqueBg = Color(0xFF18233C),
            headlineLabel = "LEVEL CLEARED!"
        )
        SurfaceMaterial.CANDY_FROST, SurfaceMaterial.STORYBOOK_PAPER -> VictoryPopupTheme(
            cardTop = Color(0xFF24173A),
            cardBottom = Color(0xFF140D24),
            borderGold = Color(0xFFF2C263),
            borderGoldLight = Color(0xFFFEF0B5),
            glowColor = Color(0xFFF59E0B),
            plaqueBg = Color(0xFF2C1B47),
            headlineLabel = "SWEET CLEAR!"
        )
        SurfaceMaterial.CLAY_MATTE -> VictoryPopupTheme(
            cardTop = Color(0xFF162526),
            cardBottom = Color(0xFF0D1719),
            borderGold = Color(0xFFE8B758),
            borderGoldLight = Color(0xFFFDE69E),
            glowColor = Color(0xFF14B8A6),
            plaqueBg = Color(0xFF192E30),
            headlineLabel = "LEVEL CLEARED!"
        )
        SurfaceMaterial.PAPER_CREAM, SurfaceMaterial.PAPER_CHARCOAL -> VictoryPopupTheme(
            cardTop = Color(0xFF18202E),
            cardBottom = Color(0xFF0E141E),
            borderGold = Color(0xFFE8B758),
            borderGoldLight = Color(0xFFFDE69E),
            glowColor = Color(0xFFF5B041),
            plaqueBg = Color(0xFF1D2533),
            headlineLabel = "PUZZLE SOLVED!"
        )
    }
}

private fun formatWithCommas(value: Int): String {
    val s = value.toString()
    if (s.length <= 3) return s
    val sb = StringBuilder()
    var rem = s.length % 3
    if (rem == 0) rem = 3
    sb.append(s.substring(0, rem))
    var i = rem
    while (i < s.length) {
        sb.append(',').append(s.substring(i, i + 3))
        i += 3
    }
    return sb.toString()
}

/**
 * Luxury Art-Deco 3-Star **StudioVictoryPopup** shared across all 5,000 games (`G0001–G5000`).
 * Features a spacious dark-obsidian double-gold Art-Deco frame, 3 large sculpted 3D golden stars
 * inside the card with twinkling sparkles, metallic gold headline, ornate notched coin plaque,
 * side-by-side brushed-gold `Next Level →` & dark glass `Replay` buttons, and a native OS
 * `Challenge a Friend` Share Sheet trigger.
 */
@Composable
fun StudioVictoryPopup(
    game: VaultGame,
    dna: GameFeelDNA,
    outcome: GameOutcomeBanner,
    streakDays: Int = 1,
    onPlayAgain: () -> Unit = {},
    onNextLevel: () -> Unit = {},
    onChallenge: () -> Unit = {},
    onDismiss: () -> Unit = {},
    onGoHome: () -> Unit = onDismiss,
    onStarChime: (Int) -> Unit = {}
) {
    val progress = remember(outcome.id) { Animatable(0f) }
    val cardScale = remember(outcome.id) { Animatable(0.84f) }
    val starsRevealed = remember(outcome.id) { mutableIntStateOf(if (outcome.kind == OutcomeKind.WIN) 3 else 0) }
    val theme = remember(dna.surfaceMaterial, outcome.kind) { themeForVictorySurface(dna.surfaceMaterial, outcome.kind) }

    LaunchedEffect(outcome.id) {
        progress.snapTo(0f)
        cardScale.snapTo(0.84f)
        if (outcome.kind == OutcomeKind.WIN) {
            starsRevealed.intValue = 0
            cardScale.animateTo(1f, animationSpec = spring(dampingRatio = 0.66f, stiffness = 360f))
            // Sequential 3-star luxury reveal (135ms stagger with ascending studio marimba chimes)
            for (s in 1..3) {
                starsRevealed.intValue = s
                onStarChime(s - 1)
                delay(135L)
            }
            progress.animateTo(1f, animationSpec = tween(durationMillis = 2200, easing = FastOutSlowInEasing))
        } else {
            cardScale.animateTo(1f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f))
            progress.animateTo(1f, animationSpec = tween(durationMillis = 1800, easing = LinearEasing))
        }
    }

    val t = progress.value
    val scaleVal = if (t == 0f && cardScale.value == 0.84f) 1f else cardScale.value
    val shownStars = if (outcome.kind == OutcomeKind.WIN) starsRevealed.intValue.coerceAtLeast(if (t == 0f) 3 else 0) else 0

    // Full-screen dimmed backdrop — tapping anywhere outside the card cleanly dismisses/resumes!
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        // Luxury metallic gold confetti foils + warm champagne firework bursts around card edges
        if (outcome.kind == OutcomeKind.WIN) {
            LuxuryGoldFireworksAndConfettiCanvas(
                progress = t.coerceAtLeast(0.28f),
                seed = outcome.id,
                goldColor = theme.borderGold,
                goldLight = theme.borderGoldLight
            )
        }

        // Spacious Art-Deco Luxury Victory Card (~88% phone width, safely below top HUD)
        Box(
            modifier = Modifier
                .padding(top = 44.dp, bottom = 24.dp)
                .fillMaxWidth(0.88f)
                .widthIn(max = 430.dp)
                .graphicsLayer {
                    scaleX = scaleVal
                    scaleY = scaleVal
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = theme.cardBottom,
                border = BorderStroke(1.6.dp, theme.borderGold.copy(alpha = 0.85f)),
                shadowElevation = 28.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(theme.cardTop, Color(0xFF121A27), theme.cardBottom)
                            )
                        )
                ) {
                    // Ornate Art-Deco Double Gold Border with Curved Concave Corner Ornaments + Warm Top Glow
                    Canvas(Modifier.matchParentSize()) {
                        val w = size.width
                        val h = size.height
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(theme.borderGold.copy(alpha = 0.22f), theme.glowColor.copy(alpha = 0.08f), Color.Transparent),
                                center = Offset(w * 0.50f, h * 0.26f),
                                radius = w * 0.62f
                            ),
                            radius = w * 0.62f,
                            center = Offset(w * 0.50f, h * 0.26f)
                        )
                        drawArtDecoNotchedFrame(
                            inset = 10.dp.toPx(),
                            notch = 13.dp.toPx(),
                            color = theme.borderGold.copy(alpha = 0.68f),
                            strokeWidth = 1.25.dp.toPx()
                        )
                        drawArtDecoNotchedFrame(
                            inset = 14.dp.toPx(),
                            notch = 11.dp.toPx(),
                            color = theme.borderGold.copy(alpha = 0.28f),
                            strokeWidth = 0.85.dp.toPx()
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // 1. 3 Large Sculpted 3D Faceted Golden Stars INSIDE the Card (Exact Luxury Mockup Proportions!)
                        if (outcome.kind == OutcomeKind.WIN) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(94.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    LuxuryStar3D(
                                        sizeDp = 62.dp,
                                        lit = shownStars >= 1,
                                        modifier = Modifier.offset(y = (-2).dp),
                                        sparkleRight = false
                                    )
                                    LuxuryStar3D(
                                        sizeDp = 86.dp,
                                        lit = shownStars >= 2,
                                        modifier = Modifier.offset(y = (-10).dp),
                                        sparkleRight = true
                                    )
                                    LuxuryStar3D(
                                        sizeDp = 62.dp,
                                        lit = shownStars >= 3,
                                        modifier = Modifier.offset(y = (-2).dp),
                                        sparkleRight = false
                                    )
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = theme.borderGold.copy(alpha = 0.16f),
                                border = BorderStroke(1.5.dp, theme.borderGold),
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        if (outcome.kind == OutcomeKind.LOSS) Icons.Rounded.SentimentDissatisfied else Icons.Rounded.Handshake,
                                        contentDescription = null,
                                        tint = theme.borderGold,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }

                        // 2. Bold Metallic-Gold Headline + Crisp Single-Line Score / Level Summary
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = theme.headlineLabel,
                                fontSize = 27.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.4.sp,
                                color = theme.borderGoldLight,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                            val summaryLine = if (outcome.kind == OutcomeKind.WIN) {
                                "SCORE: ${formatWithCommas(outcome.scoreEarned)}  •  LV.${outcome.levelCleared} CLEARED"
                            } else {
                                outcome.subtitle.uppercase()
                            }
                            Text(
                                text = summaryLine,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.7.sp,
                                color = Color(0xFFF8FAFC),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // 3. Ornate Notched Gold Coin Ribbon Plaque (Just like the mockup!)
                        if (outcome.kind == OutcomeKind.WIN) {
                            OrnateGoldCoinPlaque(
                                coins = outcome.coinsEarned,
                                borderColor = theme.borderGold,
                                bgColor = theme.plaqueBg
                            )
                        }

                        // 4. Side-by-Side Primary Action Row: Brushed-Gold [Next Level ->] + Dark Glass [Replay]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (outcome.kind == OutcomeKind.WIN) {
                                Surface(
                                    onClick = onNextLevel,
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.Transparent,
                                    shadowElevation = 10.dp,
                                    border = BorderStroke(1.2.dp, Color(0xFFFFF3C4)),
                                    modifier = Modifier
                                        .weight(1.22f)
                                        .height(50.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        Color(0xFFFFE58F),
                                                        Color(0xFFF3BA4A),
                                                        Color(0xFFD69528)
                                                    )
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                "Next Level",
                                                fontSize = 15.5.sp,
                                                fontWeight = FontWeight.Black,
                                                color = Color(0xFF141008),
                                                maxLines = 1
                                            )
                                            Icon(
                                                Icons.AutoMirrored.Rounded.ArrowForward,
                                                contentDescription = null,
                                                tint = Color(0xFF141008),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    onClick = onPlayAgain,
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF1F2937).copy(alpha = 0.88f),
                                    border = BorderStroke(1.2.dp, Color(0xFF64748B).copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .weight(0.88f)
                                        .height(50.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Replay,
                                            contentDescription = null,
                                            tint = Color(0xFFE2E8F0),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "Replay",
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFF1F5F9),
                                            maxLines = 1
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    onClick = onPlayAgain,
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.Transparent,
                                    shadowElevation = 10.dp,
                                    border = BorderStroke(1.2.dp, Color(0xFFFFF3C4)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color(0xFFFFE58F), Color(0xFFF3BA4A), Color(0xFFD69528))
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Rounded.Replay, null, tint = Color(0xFF141008), modifier = Modifier.size(19.dp))
                                            Text("Try Again", fontSize = 15.5.sp, fontWeight = FontWeight.Black, color = Color(0xFF141008))
                                        }
                                    }
                                }
                            }
                        }

                        // 5. Footer Utility Row: [← Home] + [Challenge / Share Score]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = onGoHome,
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF1F2937).copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, Color(0xFF64748B).copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .weight(0.75f)
                                    .height(42.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Home,
                                        contentDescription = "Back to Games",
                                        tint = Color(0xFFE2E8F0),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        "Home",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFE2E8F0),
                                        maxLines = 1
                                    )
                                }
                            }
                            Surface(
                                onClick = onChallenge,
                                shape = RoundedCornerShape(12.dp),
                                color = theme.borderGold.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, theme.borderGold.copy(alpha = 0.50f)),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .height(42.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Share,
                                        contentDescription = "Share challenge",
                                        tint = theme.borderGoldLight,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "Challenge Friend",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = theme.borderGoldLight,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Crisp Top-Right Circular Gold-Rimmed X Close Button (never traps user!)
                    Surface(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                        color = Color(0xCC0F172A),
                        border = BorderStroke(1.2.dp, theme.borderGold.copy(alpha = 0.65f)),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = theme.borderGoldLight,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Draws a crisp Art-Deco luxury border with curved concave corner notches matching `image.png`.
 */
private fun DrawScope.drawArtDecoNotchedFrame(
    inset: Float,
    notch: Float,
    color: Color,
    strokeWidth: Float
) {
    val l = inset
    val t = inset
    val r = size.width - inset
    val b = size.height - inset
    val path = Path().apply {
        moveTo(l + notch, t)
        lineTo(r - notch, t)
        quadraticTo(r - notch, t + notch, r, t + notch)
        lineTo(r, b - notch)
        quadraticTo(r - notch, b - notch, r - notch, b)
        lineTo(l + notch, b)
        quadraticTo(l + notch, b - notch, l, b - notch)
        lineTo(l, t + notch)
        quadraticTo(l + notch, t + notch, l + notch, t)
        close()
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

/**
 * Ornate notched gold plaque displaying stacked 3D gold coins + reward amount (`+250 COINS`).
 */
@Composable
private fun OrnateGoldCoinPlaque(
    coins: Int,
    borderColor: Color,
    bgColor: Color
) {
    Box(
        modifier = Modifier
            .height(44.dp)
            .widthIn(min = 190.dp, max = 240.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val n = 9.dp.toPx()
            val plaquePath = Path().apply {
                moveTo(n, 0f)
                lineTo(w - n, 0f)
                quadraticTo(w - n, n, w, n)
                lineTo(w, h - n)
                quadraticTo(w - n, h - n, w - n, h)
                lineTo(n, h)
                quadraticTo(n, h - n, 0f, h - n)
                lineTo(0f, n)
                quadraticTo(n, n, n, 0f)
                close()
            }
            drawPath(
                path = plaquePath,
                brush = Brush.verticalGradient(listOf(bgColor.copy(alpha = 0.96f), Color(0xFF0E131C)))
            )
            drawPath(
                path = plaquePath,
                color = borderColor,
                style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round)
            )
            // Inner delicate double trim
            val ins = 3.5.dp.toPx()
            val n2 = 7.dp.toPx()
            val innerPath = Path().apply {
                moveTo(ins + n2, ins)
                lineTo(w - ins - n2, ins)
                quadraticTo(w - ins - n2, ins + n2, w - ins, ins + n2)
                lineTo(w - ins, h - ins - n2)
                quadraticTo(w - ins - n2, h - ins - n2, w - ins - n2, h - ins)
                lineTo(ins + n2, h - ins)
                quadraticTo(ins + n2, h - ins - n2, ins, h - ins - n2)
                lineTo(ins, ins + n2)
                quadraticTo(ins + n2, ins + n2, ins + n2, ins)
                close()
            }
            drawPath(innerPath, borderColor.copy(alpha = 0.36f), style = Stroke(width = 0.8.dp.toPx()))
        }

        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Stacked 3D Gold Coins Emblem
            Canvas(Modifier.size(26.dp, 22.dp)) {
                val cw = size.width
                val ch = size.height
                // Back coin stack (left)
                for (k in 0..2) {
                    val cy = ch * 0.78f - k * 3.8f
                    drawOval(
                        color = Color(0xFFB45309),
                        topLeft = Offset(cw * 0.08f, cy - 2.6f),
                        size = Size(cw * 0.50f, 6.2f)
                    )
                    drawOval(
                        brush = Brush.linearGradient(listOf(Color(0xFFFEF08A), Color(0xFFF5B041))),
                        topLeft = Offset(cw * 0.08f, cy - 4.0f),
                        size = Size(cw * 0.50f, 5.4f)
                    )
                }
                // Front coin stack (right)
                for (k in 0..1) {
                    val cy = ch * 0.86f - k * 3.8f
                    drawOval(
                        color = Color(0xFF92400E),
                        topLeft = Offset(cw * 0.42f, cy - 2.6f),
                        size = Size(cw * 0.52f, 6.2f)
                    )
                    drawOval(
                        brush = Brush.linearGradient(listOf(Color(0xFFFFFBEB), Color(0xFFF5B041))),
                        topLeft = Offset(cw * 0.42f, cy - 4.0f),
                        size = Size(cw * 0.52f, 5.4f)
                    )
                }
            }
            Text(
                text = "+${formatWithCommas(coins)} COINS",
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.6.sp,
                color = Color(0xFFFDE69E),
                maxLines = 1
            )
        }
    }
}

/**
 * Large 3D Sculpted Faceted Golden Star with warm aura glow and 4-point twinkling sparkles.
 */
@Composable
private fun LuxuryStar3D(
    sizeDp: Dp,
    lit: Boolean,
    modifier: Modifier = Modifier,
    sparkleRight: Boolean = false
) {
    val popScale = remember { Animatable(if (lit) 1f else 0.35f) }
    LaunchedEffect(lit) {
        if (lit) {
            popScale.animateTo(1f, animationSpec = spring(dampingRatio = 0.52f, stiffness = 420f))
        }
    }
    Canvas(
        modifier = modifier
            .size(sizeDp)
            .graphicsLayer {
                scaleX = popScale.value
                scaleY = popScale.value
            }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = size.minDimension * 0.44f
        val innerR = outerR * 0.44f

        if (lit) {
            // Soft golden halo glow behind sculpted star
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFFDE68A).copy(alpha = 0.42f), Color(0xFFF59E0B).copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = outerR * 1.32f
                ),
                radius = outerR * 1.32f,
                center = Offset(cx, cy)
            )
        }

        // Cast shadow beneath star
        drawStarPolygon(
            cx = cx,
            cy = cy + outerR * 0.11f,
            outerR = outerR * 1.02f,
            innerR = innerR * 1.02f,
            color = Color.Black.copy(alpha = 0.42f)
        )

        // Base sculpted 5-point star silhouette
        val ptsOuter = Array(5) { i ->
            val a = (-90.0 + i * 72.0) * PI / 180.0
            Offset(cx + (cos(a) * outerR).toFloat(), cy + (sin(a) * outerR).toFloat())
        }
        val ptsInner = Array(5) { i ->
            val a = (-54.0 + i * 72.0) * PI / 180.0
            Offset(cx + (cos(a) * innerR).toFloat(), cy + (sin(a) * innerR).toFloat())
        }
        val center = Offset(cx, cy)

        // 10 beveled 3D facets alternating bright gold and warm shadowed bronze!
        for (i in 0 until 5) {
            val prevInner = ptsInner[(i + 4) % 5]
            val tip = ptsOuter[i]
            val nextInner = ptsInner[i]

            val lightFacet = Path().apply {
                moveTo(center.x, center.y)
                lineTo(prevInner.x, prevInner.y)
                lineTo(tip.x, tip.y)
                close()
            }
            val darkFacet = Path().apply {
                moveTo(center.x, center.y)
                lineTo(tip.x, tip.y)
                lineTo(nextInner.x, nextInner.y)
                close()
            }
            val lightCol = if (lit) {
                if (i == 0 || i == 4) Color(0xFFFFF5B8) else Color(0xFFFCD34D)
            } else Color(0xFF475569)
            val darkCol = if (lit) {
                if (i == 1 || i == 2) Color(0xFFB87414) else Color(0xFFD9901E)
            } else Color(0xFF1E293B)

            drawPath(lightFacet, lightCol)
            drawPath(darkFacet, darkCol)
        }

        // Crisp champagne specular outline
        val outlinePath = Path().apply {
            for (i in 0 until 10) {
                val p = if (i % 2 == 0) ptsOuter[i / 2] else ptsInner[i / 2]
                if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
            close()
        }
        drawPath(
            path = outlinePath,
            color = if (lit) Color(0xFFFFFBEB).copy(alpha = 0.78f) else Color(0xFF64748B),
            style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round)
        )

        // 4-point diamond twinkling sparkles just like `image.png`
        if (lit) {
            if (sparkleRight) {
                drawSparkle4Point(Offset(cx + outerR * 0.78f, cy - outerR * 0.72f), outerR * 0.28f)
                drawSparkle4Point(Offset(cx - outerR * 0.74f, cy - outerR * 0.44f), outerR * 0.16f)
            } else {
                drawSparkle4Point(Offset(cx - outerR * 0.78f, cy + outerR * 0.62f), outerR * 0.22f)
            }
        }
    }
}

private fun DrawScope.drawSparkle4Point(center: Offset, r: Float) {
    val p = Path().apply {
        moveTo(center.x, center.y - r)
        quadraticTo(center.x, center.y, center.x + r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + r)
        quadraticTo(center.x, center.y, center.x - r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - r)
        close()
    }
    drawPath(p, Color(0xFFFFFBEB))
}

private fun DrawScope.drawStarPolygon(
    cx: Float,
    cy: Float,
    outerR: Float,
    innerR: Float,
    color: Color
) {
    val path = Path().apply {
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerR else innerR
            val a = (-90.0 + i * 36.0) * PI / 180.0
            val px = cx + (cos(a) * r).toFloat()
            val py = cy + (sin(a) * r).toFloat()
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
    drawPath(path = path, color = color)
}

/**
 * Warm golden firework bursts + falling champagne metallic confetti foil strips matching `image.png`.
 */
@Composable
private fun LuxuryGoldFireworksAndConfettiCanvas(
    progress: Float,
    seed: Long,
    goldColor: Color,
    goldLight: Color
) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val burstFade = (1f - progress * 0.55f).coerceIn(0.35f, 1f)

        // Two subtle champagne firework starbursts framing upper-right and mid-left of the card
        val bursts = listOf(
            Triple(Offset(w * 0.78f, h * 0.22f), w * 0.14f, 14),
            Triple(Offset(w * 0.12f, h * 0.36f), w * 0.11f, 12)
        )
        bursts.forEachIndexed { bi, (origin, radius, rays) ->
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(goldLight.copy(alpha = 0.28f * burstFade), Color.Transparent),
                    center = origin,
                    radius = radius
                ),
                radius = radius,
                center = origin
            )
            for (i in 0 until rays) {
                val ang = (i.toFloat() / rays) * (2f * PI.toFloat()) + bi * 0.25f
                val inner = radius * 0.18f
                val outer = radius * (0.68f + ((i * 37 + bi * 13) % 5) * 0.08f) * (0.65f + progress * 0.35f)
                drawLine(
                    color = goldLight.copy(alpha = 0.62f * burstFade),
                    start = Offset(origin.x + cos(ang) * inner, origin.y + sin(ang) * inner),
                    end = Offset(origin.x + cos(ang) * outer, origin.y + sin(ang) * outer),
                    strokeWidth = 1.6f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Falling rectangular metallic gold foil confetti strips distributed cleanly around the full frame
        val confettiCount = 26
        for (i in 0 until confettiCount) {
            val mix1 = ((seed + 11L) * 2654435761L + (i + 1L) * 1013904223L)
            val mix2 = ((seed + 29L) * 2246822519L + (i + 7L) * 3266489917L)
            val h1 = ((mix1 ushr 16) and 0xFFFFL).toFloat() / 65535f
            val h2 = ((mix2 ushr 16) and 0xFFFFL).toFloat() / 65535f
            val x = w * (0.04f + h1 * 0.92f) + sin((progress * 4f + i) * 1.4f) * 8f
            val y = ((h * (0.08f + h2 * 0.84f) + progress * h * 0.14f) % (h * 0.90f)) + h * 0.06f
            // Keep confetti gracefully framing the card edges (never overlapping top bar or card center)
            if (x in (w * 0.12f)..(w * 0.88f) && y in (h * 0.24f)..(h * 0.78f)) continue
            val cw = 7f + (i % 4) * 2.5f
            val ch = 4f + (i % 3) * 1.5f
            val col = if (i % 2 == 0) goldLight else goldColor
            drawRoundRect(
                color = col.copy(alpha = 0.78f * burstFade),
                topLeft = Offset(x, y),
                size = Size(cw, ch),
                cornerRadius = CornerRadius(1.5f, 1.5f)
            )
        }
    }
}
