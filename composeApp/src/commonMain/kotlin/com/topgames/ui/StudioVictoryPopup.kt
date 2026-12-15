package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.graphics.vector.ImageVector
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
    val glowColor: Color,
    val pillBg: Color,
    val ribbonBg: Color,
    val headlineLabel: String
)

private fun themeForVictorySurface(material: SurfaceMaterial, kind: OutcomeKind): VictoryPopupTheme {
    if (kind == OutcomeKind.LOSS) {
        return VictoryPopupTheme(
            cardTop = Color(0xFF1F1622),
            cardBottom = Color(0xFF120D16),
            borderGold = Color(0xFFF87171),
            glowColor = Color(0xFFEF4444),
            pillBg = Color(0xFF2B1C2E),
            ribbonBg = Color(0xFF311720),
            headlineLabel = "ROUND OVER"
        )
    }
    if (kind == OutcomeKind.DRAW) {
        return VictoryPopupTheme(
            cardTop = Color(0xFF141E30),
            cardBottom = Color(0xFF0E1523),
            borderGold = Color(0xFF38BDF8),
            glowColor = Color(0xFF0EA5E9),
            pillBg = Color(0xFF1D2B42),
            ribbonBg = Color(0xFF13263D),
            headlineLabel = "DRAW MATCH!"
        )
    }
    return when (material) {
        SurfaceMaterial.CASINO_FELT_EMERALD, SurfaceMaterial.CASINO_FELT_ROYAL -> VictoryPopupTheme(
            cardTop = Color(0xFF141D2E),
            cardBottom = Color(0xFF0D1420),
            borderGold = Color(0xFFF5B041),
            glowColor = Color(0xFF10B981),
            pillBg = Color(0xFF1C273B),
            ribbonBg = Color(0xFF0E4D36),
            headlineLabel = "VICTORY!"
        )
        SurfaceMaterial.CASINO_FELT_BURGUNDY -> VictoryPopupTheme(
            cardTop = Color(0xFF32101D),
            cardBottom = Color(0xFF1D0911),
            borderGold = Color(0xFFF7C96B),
            glowColor = Color(0xFFE11D48),
            pillBg = Color(0xFF441628),
            ribbonBg = Color(0xFF56182E),
            headlineLabel = "JACKPOT WIN!"
        )
        SurfaceMaterial.WOOD_MAHOGANY, SurfaceMaterial.WOOD_WALNUT -> VictoryPopupTheme(
            cardTop = Color(0xFF281810),
            cardBottom = Color(0xFF170D08),
            borderGold = Color(0xFFF5B041),
            glowColor = Color(0xFFD97706),
            pillBg = Color(0xFF382216),
            ribbonBg = Color(0xFF472A18),
            headlineLabel = "LEVEL CLEARED!"
        )
        SurfaceMaterial.NEON_GLASS -> VictoryPopupTheme(
            cardTop = Color(0xFF101730),
            cardBottom = Color(0xFF090D1C),
            borderGold = Color(0xFF38BDF8),
            glowColor = Color(0xFF38BDF8),
            pillBg = Color(0xFF1A2547),
            ribbonBg = Color(0xFF132E4D),
            headlineLabel = "ARENA VICTORY!"
        )
        SurfaceMaterial.CANDY_FROST, SurfaceMaterial.STORYBOOK_PAPER -> VictoryPopupTheme(
            cardTop = Color(0xFF26163C),
            cardBottom = Color(0xFF170D26),
            borderGold = Color(0xFFFBBF24),
            glowColor = Color(0xFFEC4899),
            pillBg = Color(0xFF352052),
            ribbonBg = Color(0xFF4A1D5E),
            headlineLabel = "SWEET CLEAR!"
        )
        SurfaceMaterial.CLAY_MATTE -> VictoryPopupTheme(
            cardTop = Color(0xFF152424),
            cardBottom = Color(0xFF0E1819),
            borderGold = Color(0xFFF5B041),
            glowColor = Color(0xFF14B8A6),
            pillBg = Color(0xFF1F3333),
            ribbonBg = Color(0xFF163D3B),
            headlineLabel = "ZEN MASTERED!"
        )
        SurfaceMaterial.PAPER_CREAM, SurfaceMaterial.PAPER_CHARCOAL -> VictoryPopupTheme(
            cardTop = Color(0xFF161E2C),
            cardBottom = Color(0xFF0E131D),
            borderGold = Color(0xFFF5B041),
            glowColor = Color(0xFFF5B041),
            pillBg = Color(0xFF212B3D),
            ribbonBg = Color(0xFF2B2416),
            headlineLabel = "PUZZLE SOLVED!"
        )
    }
}

/**
 * Centered Play Store-Grade **StudioVictoryPopup** shared across all 5,000 games (`G0001–G5000`).
 * Automatically morphs its luxury dark palette & glowing accents to match each game's `GameFeelDNA`
 * while displaying arched 3D beveled gold stars, performance breakdown pills, reward ribbon,
 * and brushed-gold `Next Level →` + `Replay` buttons.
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
    onStarChime: (Int) -> Unit = {}
) {
    val progress = remember(outcome.id) { Animatable(0f) }
    val cardScale = remember(outcome.id) { Animatable(0.82f) }
    val starsRevealed = remember(outcome.id) { mutableIntStateOf(if (outcome.kind == OutcomeKind.WIN) 5 else 0) }
    val theme = remember(dna.surfaceMaterial, outcome.kind) { themeForVictorySurface(dna.surfaceMaterial, outcome.kind) }

    LaunchedEffect(outcome.id) {
        progress.snapTo(0f)
        cardScale.snapTo(0.82f)
        if (outcome.kind == OutcomeKind.WIN) {
            starsRevealed.intValue = 0
            cardScale.animateTo(1f, animationSpec = spring(dampingRatio = 0.65f, stiffness = 380f))
            // Sequential 5-star arched reveal (120ms stagger with ascending marimba chimes!)
            for (s in 1..5) {
                starsRevealed.intValue = s
                onStarChime(s - 1)
                delay(120L)
            }
            progress.animateTo(1f, animationSpec = tween(durationMillis = 2200, easing = FastOutSlowInEasing))
        } else {
            cardScale.animateTo(1f, animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f))
            progress.animateTo(1f, animationSpec = tween(durationMillis = 1800, easing = LinearEasing))
        }
    }

    val t = progress.value
    val scaleVal = if (t == 0f && cardScale.value == 0.82f) 1f else cardScale.value
    val shownStars = if (outcome.kind == OutcomeKind.WIN) starsRevealed.intValue.coerceAtLeast(if (t == 0f) 5 else 0) else 0

    // Full-screen dimmed table backdrop pausing board input
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.54f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {} // Pause board input behind popup
            ),
        contentAlignment = Alignment.Center
    ) {
        // Subtle luxury golden confetti ribbons behind centered Victory Card (never overlaps top HUD with cartoon graphics)
        if (outcome.kind == OutcomeKind.WIN) {
            val cleanCelebration = if (outcome.winCelebration == WinCelebration.CROWN_DROP_2P) {
                WinCelebration.GOLDEN_CONFETTI
            } else outcome.winCelebration
            SignatureWinCelebrationCanvas(
                celebration = cleanCelebration,
                progress = t.coerceAtLeast(0.18f),
                seed = outcome.id
            )
        }

        // Centered Victory Card (~86% phone width, safely padded below top HUD bar so it never clips title/level!)
        Box(
            modifier = Modifier
                .padding(top = 62.dp, bottom = 24.dp)
                .fillMaxWidth(0.86f)
                .widthIn(max = 420.dp)
                .graphicsLayer {
                    scaleX = scaleVal
                    scaleY = scaleVal
                },
            contentAlignment = Alignment.TopCenter
        ) {
            // Main Luxury Dark-Gold Framed Card (offset down 24.dp so 5 arched 3D stars protrude cleanly above top border!)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (outcome.kind == OutcomeKind.WIN) 26.dp else 0.dp),
                shape = RoundedCornerShape(24.dp),
                color = theme.cardBottom,
                border = BorderStroke(2.dp, theme.borderGold),
                shadowElevation = 24.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(theme.cardTop, theme.cardBottom)))
                ) {
                    // Subtle warm sunburst radiance behind headline + ornate inner hairline gold frame
                    Canvas(Modifier.matchParentSize()) {
                        val w = size.width; val h = size.height
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(theme.borderGold.copy(alpha = 0.24f), theme.glowColor.copy(alpha = 0.10f), Color.Transparent),
                                center = Offset(w * 0.50f, h * 0.20f),
                                radius = w * 0.68f
                            ),
                            radius = w * 0.68f,
                            center = Offset(w * 0.50f, h * 0.20f)
                        )
                        // Ornate inner double-gold hairline trim (Option 1 craftsmanship)
                        drawRoundRect(
                            color = theme.borderGold.copy(alpha = 0.34f),
                            topLeft = Offset(10.dp.toPx(), 10.dp.toPx()),
                            size = Size(w - 20.dp.toPx(), h - 20.dp.toPx()),
                            cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
                            style = Stroke(1.dp.toPx())
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                top = if (outcome.kind == OutcomeKind.WIN) 34.dp else 22.dp,
                                start = 18.dp,
                                end = 18.dp,
                                bottom = 18.dp
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Bold Metallic-Gold Headline
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = theme.headlineLabel,
                                fontSize = 27.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.6.sp,
                                color = theme.borderGold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (outcome.kind == OutcomeKind.WIN) {
                                    "${game.title.uppercase()} LV.${outcome.levelCleared} COMPLETE • ${outcome.scoreEarned} PTS"
                                } else {
                                    outcome.title.uppercase()
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                                color = Color(0xFFE2E8F0),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (outcome.kind == OutcomeKind.WIN) {
                            // 3-Pill Performance Breakdown Row (Option 2: LEVEL | STREAK | ACCURACY/PTS)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VictoryStatPill(
                                    icon = Icons.Rounded.EmojiEvents,
                                    label = "SCORE",
                                    value = "${outcome.scoreEarned}",
                                    accent = theme.borderGold,
                                    bg = theme.pillBg,
                                    modifier = Modifier.weight(1f)
                                )
                                VictoryStatPill(
                                    icon = Icons.Rounded.LocalFireDepartment,
                                    label = "STREAK",
                                    value = "${streakDays.coerceAtLeast(1)}x",
                                    accent = Color(0xFFFB923C),
                                    bg = theme.pillBg,
                                    modifier = Modifier.weight(1f)
                                )
                                VictoryStatPill(
                                    icon = Icons.Rounded.Stars,
                                    label = "LEVEL",
                                    value = "LV.${outcome.levelCleared}",
                                    accent = VaultPalette.Emerald,
                                    bg = theme.pillBg,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Gold-Bordered Reward Ribbon Badge (Option 1: +COINS)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = theme.ribbonBg.copy(alpha = 0.82f),
                                border = BorderStroke(1.3.dp, theme.borderGold.copy(alpha = 0.85f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.MonetizationOn, null, tint = theme.borderGold, modifier = Modifier.size(16.dp))
                                    Text(
                                        "+${outcome.coinsEarned} COINS  •  LV.${outcome.levelCleared + 1} READY",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.6.sp,
                                        color = Color(0xFFFFF8E1),
                                        maxLines = 1
                                    )
                                }
                            }
                        } else {
                            Text(
                                outcome.subtitle,
                                fontSize = 12.5.sp,
                                color = Color(0xFFCBD5E1),
                                textAlign = TextAlign.Center
                            )
                        }

                        // Primary Brushed-Gold CTA ("Next Level ->") + Dark-Slate "Replay" + Challenge Share
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color(0xFFFDE68A), Color(0xFFF5B041), Color(0xFFD49228))
                                        )
                                    )
                                    .border(1.2.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                                    .clickable {
                                        if (outcome.kind == OutcomeKind.WIN) onNextLevel() else onPlayAgain()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        if (outcome.kind == OutcomeKind.WIN) "Next Level" else "Play Again",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF0B0E14)
                                    )
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = Color(0xFF0B0E14),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onPlayAgain,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.2.dp, Color(0xFF334155)),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF151C2B)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.weight(1f).height(40.dp)
                                ) {
                                    Icon(Icons.Rounded.Replay, null, tint = Color(0xFFE2E8F0), modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Replay", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE2E8F0))
                                }
                                OutlinedButton(
                                    onClick = onChallenge,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.2.dp, theme.borderGold.copy(alpha = 0.45f)),
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFF151C2B)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.weight(1f).height(40.dp)
                                ) {
                                    Icon(Icons.Rounded.Share, null, tint = theme.borderGold, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Challenge", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = theme.borderGold)
                                }
                            }
                        }
                    }
                }
            }

            // Protruding 5-Star Arched 3D Beveled Gold Crown above top border!
            if (outcome.kind == OutcomeKind.WIN) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Bottom
                ) {
                    val starSpecs = listOf(
                        34.dp to 14.dp,
                        42.dp to 6.dp,
                        54.dp to 0.dp,
                        42.dp to 6.dp,
                        34.dp to 14.dp
                    )
                    starSpecs.forEachIndexed { idx, (sz, topDrop) ->
                        val earned = idx < shownStars
                        Box(
                            modifier = Modifier
                                .padding(top = topDrop)
                                .size(sz)
                                .graphicsLayer {
                                    val sc = if (earned) 1f else 0.35f
                                    scaleX = sc; scaleY = sc
                                    alpha = if (earned) 1f else 0.25f
                                }
                        ) {
                            Canvas(Modifier.fillMaxSize()) {
                                draw3DBeveledGoldStar(center = Offset(size.width / 2f, size.height / 2f), outerR = size.minDimension * 0.48f)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VictoryStatPill(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bg.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(16.dp))
            Column {
                Text(label, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8), letterSpacing = 0.5.sp, maxLines = 1)
                Text(value, fontSize = 12.5.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1)
            }
        }
    }
}

private fun DrawScope.draw3DBeveledGoldStar(center: Offset, outerR: Float) {
    val innerR = outerR * 0.44f
    val starPath = Path().apply {
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerR else innerR
            val a = (-90.0 + i * 36.0) * PI / 180.0
            val x = center.x + (cos(a) * r).toFloat()
            val y = center.y + (sin(a) * r).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    // Warm outer halo + cast drop shadow
    drawCircle(Color(0xFFF5B041).copy(alpha = 0.32f), radius = outerR * 1.15f, center = center)
    val shadowPath = Path().apply {
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outerR else innerR
            val a = (-90.0 + i * 36.0) * PI / 180.0
            val x = center.x + 2f + (cos(a) * r).toFloat()
            val y = center.y + 4f + (sin(a) * r).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    drawPath(shadowPath, Color.Black.copy(alpha = 0.45f))

    // Rich 3D metallic gold star fill
    drawPath(
        path = starPath,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFFFFBEB), Color(0xFFFDE047), Color(0xFFF5B041), Color(0xFFB45309)),
            start = Offset(center.x - outerR, center.y - outerR),
            end = Offset(center.x + outerR, center.y + outerR)
        )
    )
    // Specular rim & inner facet lines
    drawPath(starPath, Color(0xFFFFF8DC).copy(alpha = 0.85f), style = Stroke(width = 1.6f, cap = StrokeCap.Round))
    for (k in 0 until 5) {
        val a = (-90.0 + k * 72.0) * PI / 180.0
        val tip = Offset(center.x + (cos(a) * outerR * 0.90f).toFloat(), center.y + (sin(a) * outerR * 0.90f).toFloat())
        drawLine(Color.White.copy(alpha = 0.42f), center, tip, strokeWidth = 1.2f)
    }
}
