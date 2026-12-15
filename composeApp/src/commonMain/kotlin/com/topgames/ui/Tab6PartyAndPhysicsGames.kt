package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.GameId
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.currentEpochMillis
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ==================== #51 AIR HOCKEY 2P / VS BOT (60FPS NEON RINK) ====================
@Composable
fun AirHockey2PGame(state: TopGamesUiState, store: TopGamesStore) {
    val currentLevel = remember(state.gameSessionKey) { store.statsFor(GameId.AIR_HOCKEY_2P).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(currentLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(currentLevel, gameNumber = 51) }
    val targetGoals = when (levelProfile.tier) {
        com.topgames.core.DifficultyTier.EASY -> 5
        com.topgames.core.DifficultyTier.MEDIUM, com.topgames.core.DifficultyTier.HARD -> 7
        com.topgames.core.DifficultyTier.MASTER -> 9
    }
    var vsBot by remember { mutableStateOf(true) }
    var p1Score by remember { mutableStateOf(0) }
    var p2Score by remember { mutableStateOf(0) }
    var done by remember { mutableStateOf(false) }

    // Normalized rink coords: x in 0..1, y in 0..1 (top = P2/Bot, bottom = P1/You)
    var puckX by remember { mutableStateOf(0.5f) }
    var puckY by remember { mutableStateOf(0.5f) }
    var puckVx by remember { mutableStateOf(0.008f) }
    var puckVy by remember { mutableStateOf(0.011f) }
    var p1X by remember { mutableStateOf(0.5f) }
    var p1Y by remember { mutableStateOf(0.84f) }
    var p2X by remember { mutableStateOf(0.5f) }
    var p2Y by remember { mutableStateOf(0.16f) }
    var goalFlash by remember { mutableStateOf(0) }

    fun servePuck(towardBottom: Boolean) {
        puckX = 0.5f
        puckY = if (towardBottom) 0.42f else 0.58f
        val rng = Random(currentEpochMillis().toInt() + p1Score * 17 + p2Score * 31)
        val spdBoost = 1f + levelProfile.aiStrength * 0.25f
        puckVx = (rng.nextFloat() - 0.5f) * 0.016f * spdBoost
        puckVy = (if (towardBottom) 0.012f else -0.012f) * spdBoost
    }

    fun resetHockey(bot: Boolean = vsBot) {
        vsBot = bot
        p1Score = 0
        p2Score = 0
        done = false
        p1X = 0.5f; p1Y = 0.84f
        p2X = 0.5f; p2Y = 0.16f
        servePuck(true)
        store.clearOutcome()
    }

    LaunchedEffect(done, vsBot) {
        val puckR = 0.036f
        val padR = 0.072f
        val hitDist = puckR + padR
        val botMaxSpd = 0.017f + levelProfile.aiStrength * 0.022f
        while (!done) {
            delay(16L)
            if (goalFlash > 0) goalFlash--

            // Smart AI Bot paddle tracking scaled cleanly across Easy -> Medium -> Hard -> Master!
            if (vsBot) {
                val targetX = if (puckY < 0.56f) puckX else 0.5f + (puckX - 0.5f) * 0.45f
                val targetY = if (puckY < 0.44f && puckY > 0.10f) (puckY - 0.03f).coerceIn(0.09f, 0.43f) else 0.14f
                p2X = (p2X + (targetX - p2X).coerceIn(-botMaxSpd, botMaxSpd)).coerceIn(padR, 1f - padR)
                p2Y = (p2Y + (targetY - p2Y).coerceIn(-botMaxSpd * 0.82f, botMaxSpd * 0.82f)).coerceIn(padR, 0.46f)
            }

            // Advance puck
            var nx = puckX + puckVx
            var ny = puckY + puckVy
            var nvx = puckVx * 0.996f
            var nvy = puckVy * 0.996f

            // Side wall bounce with authentic rail thud
            if (nx < puckR) { nx = puckR; nvx = abs(nvx); store.playCushionThud() }
            if (nx > 1f - puckR) { nx = 1f - puckR; nvx = -abs(nvx); store.playCushionThud() }

            // Goal check (middle 34% of top & bottom walls)
            val inGoalMouth = nx in 0.33f..0.67f
            if (ny < puckR) {
                if (inGoalMouth) {
                    p1Score++
                    goalFlash = 14
                    store.playGood()
                    if (p1Score >= targetGoals) {
                        done = true
                        val reward = ((320 + (targetGoals - p2Score).coerceAtLeast(1) * 40) * levelProfile.rewardMultiplier).roundToInt()
                        store.recordWin(GameId.AIR_HOCKEY_2P, reward, if (vsBot) "Air Hockey Lv.$currentLevel Champion!" else "Blue (P1) Wins!")
                    } else servePuck(false)
                    continue
                } else {
                    ny = puckR; nvy = abs(nvy); store.playTap()
                }
            } else if (ny > 1f - puckR) {
                if (inGoalMouth) {
                    p2Score++
                    goalFlash = 14
                    store.playError()
                    if (p2Score >= 7) {
                        done = true
                        if (vsBot) store.recordLoss(GameId.AIR_HOCKEY_2P, "AI Bot Wins Air Hockey!")
                        else store.recordWin(GameId.AIR_HOCKEY_2P, 260, "Red (P2) Wins!")
                    } else servePuck(true)
                    continue
                } else {
                    ny = 1f - puckR; nvy = -abs(nvy); store.playTap()
                }
            }

            // Elastic paddle collisions (P1 & P2)
            listOf(p1X to p1Y, p2X to p2Y).forEach { (px, py) ->
                val dx = nx - px
                val dy = ny - py
                val dist = hypot(dx, dy)
                if (dist < hitDist && dist > 0.0001f) {
                    val ux = dx / dist
                    val uy = dy / dist
                    nx = (px + ux * (hitDist + 0.004f)).coerceIn(puckR, 1f - puckR)
                    ny = (py + uy * (hitDist + 0.004f)).coerceIn(puckR, 1f - puckR)
                    val speed = max(hypot(nvx, nvy) * 1.08f, 0.023f).coerceAtMost(0.036f)
                    nvx = ux * speed
                    nvy = uy * speed
                    store.playClack()
                }
            }

            puckX = nx; puckY = ny; puckVx = nvx; puckVy = nvy
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { resetHockey(true) }, shape = CircleShape, color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("vs AI", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                }
            }
            Surface(onClick = { resetHockey(false) }, shape = CircleShape, color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("2P Split-Screen", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                }
            }
        }
        VaultStatBar(
            listOf(
                (if (vsBot) "Blue (You)" else "Blue (P1)") to "$p1Score / 7",
                (if (vsBot) "Red (AI)" else "Red (P2)") to "$p2Score / 7",
                "Mode" to if (vsBot) "AI" else "2P Touch"
            )
        )

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val h = maxHeight
            val w = minOf(maxWidth, h * 0.66f)
            val latestBot by rememberUpdatedState(vsBot)

            Surface(
                modifier = Modifier.size(w, h),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF081122),
                border = BorderStroke(3.dp, if (goalFlash > 0) VaultPalette.Gold else Color(0xFF38BDF8))
            ) {
                Box(Modifier.fillMaxSize()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                // Independent simultaneous dual-finger touch for 2P Split-Screen!
                                awaitEachGesture {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        event.changes.forEach { change ->
                                            if (change.pressed) {
                                                val nx = (change.position.x / size.width).coerceIn(0.08f, 0.92f)
                                                val ny = (change.position.y / size.height).coerceIn(0.08f, 0.92f)
                                                if (ny >= 0.5f) {
                                                    p1X = nx
                                                    p1Y = ny.coerceIn(0.54f, 0.92f)
                                                } else if (!latestBot) {
                                                    p2X = nx
                                                    p2Y = ny.coerceIn(0.08f, 0.46f)
                                                }
                                                change.consume()
                                            }
                                        }
                                        if (event.changes.none { it.pressed }) break
                                    }
                                }
                            }
                    ) {
                        val rw = size.width
                        val rh = size.height
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFF162544), Color(0xFF0B1224), Color(0xFF060A16)),
                                center = Offset(rw * 0.5f, rh * 0.5f),
                                radius = maxOf(rw, rh) * 0.72f
                            )
                        )
                        drawLine(Color(0xFF38BDF8).copy(alpha = 0.16f), Offset(0f, rh / 2f), Offset(rw, rh / 2f), strokeWidth = 10f)
                        drawLine(Color(0xFF38BDF8).copy(alpha = 0.55f), Offset(0f, rh / 2f), Offset(rw, rh / 2f), strokeWidth = 2.5f)
                        drawCircle(Color(0xFF38BDF8).copy(alpha = 0.14f), radius = rw * 0.23f, center = Offset(rw / 2f, rh / 2f), style = Stroke(8f))
                        drawCircle(Color(0xFF38BDF8).copy(alpha = 0.42f), radius = rw * 0.22f, center = Offset(rw / 2f, rh / 2f), style = Stroke(2.2f))
                        drawCircle(Color(0xFF38BDF8).copy(alpha = 0.45f), radius = 6f, center = Offset(rw / 2f, rh / 2f))
                        drawArc(Color(0xFFEF4444).copy(alpha = 0.55f), 0f, 180f, false, Offset(rw * 0.30f, -rw * 0.20f), Size(rw * 0.40f, rw * 0.40f), style = Stroke(4f))
                        drawArc(Color(0xFF38BDF8).copy(alpha = 0.55f), 180f, 180f, false, Offset(rw * 0.30f, rh - rw * 0.20f), Size(rw * 0.40f, rw * 0.40f), style = Stroke(4f))
                        drawLine(Color(0xFFEF4444).copy(alpha = 0.35f), Offset(rw * 0.32f, 4f), Offset(rw * 0.68f, 4f), strokeWidth = 14f, cap = StrokeCap.Round)
                        drawLine(Color(0xFFEF4444), Offset(rw * 0.33f, 2f), Offset(rw * 0.67f, 2f), strokeWidth = 6f, cap = StrokeCap.Round)
                        drawLine(Color(0xFF38BDF8).copy(alpha = 0.35f), Offset(rw * 0.32f, rh - 4f), Offset(rw * 0.68f, rh - 4f), strokeWidth = 14f, cap = StrokeCap.Round)
                        drawLine(Color(0xFF38BDF8), Offset(rw * 0.33f, rh - 2f), Offset(rw * 0.67f, rh - 2f), strokeWidth = 6f, cap = StrokeCap.Round)

                        fun drawMallet(center: Offset, glow: Color, bodyHi: Color, bodyLo: Color, cap: Color) {
                            val r = rw * 0.085f
                            drawCircle(Color.Black.copy(alpha = 0.45f), radius = r * 1.08f, center = Offset(center.x + 3f, center.y + 6f))
                            drawCircle(glow.copy(alpha = 0.34f), radius = r * 1.42f, center = center)
                            drawCircle(Brush.radialGradient(listOf(bodyHi, bodyLo), center = Offset(center.x - r * 0.25f, center.y - r * 0.25f), radius = r * 1.2f), radius = r, center = center)
                            drawCircle(Color.White.copy(alpha = 0.85f), radius = r, center = center, style = Stroke(2.4f))
                            drawCircle(Color.Black.copy(alpha = 0.30f), radius = r * 0.52f, center = center, style = Stroke(3f))
                            drawCircle(cap, radius = r * 0.40f, center = center)
                            drawCircle(Color.White.copy(alpha = 0.65f), radius = r * 0.16f, center = Offset(center.x - r * 0.14f, center.y - r * 0.14f))
                        }

                        drawMallet(Offset(p2X * rw, p2Y * rh), Color(0xFFEF4444), Color(0xFFF87171), Color(0xFF991B1B), Color(0xFFFECACA))
                        drawMallet(Offset(p1X * rw, p1Y * rh), Color(0xFF38BDF8), Color(0xFF7DD3FC), Color(0xFF0369A1), Color(0xFFBAE6FD))

                        // Glowing 3D Neon Puck with 6-step velocity light trail
                        val pk = Offset(puckX * rw, puckY * rh)
                        for (t in 1..6) {
                            val trailPt = Offset((puckX - puckVx * t * 1.6f) * rw, (puckY - puckVy * t * 1.6f) * rh)
                            drawCircle(VaultPalette.Gold.copy(alpha = (0.30f - t * 0.045f).coerceAtLeast(0.02f)), radius = rw * (0.044f - t * 0.004f), center = trailPt)
                        }
                        drawCircle(Color.Black.copy(alpha = 0.42f), radius = rw * 0.048f, center = Offset(pk.x + 2f, pk.y + 4f))
                        drawCircle(VaultPalette.Gold.copy(alpha = 0.48f), radius = rw * 0.078f, center = pk)
                        drawCircle(Brush.radialGradient(listOf(Color(0xFFFEF08A), VaultPalette.Gold, Color(0xFFB45309)), center = Offset(pk.x - 3f, pk.y - 3f), radius = rw * 0.055f), radius = rw * 0.046f, center = pk)
                        drawCircle(Color.White.copy(alpha = 0.90f), radius = rw * 0.046f, center = pk, style = Stroke(2f))
                        drawCircle(Color.White.copy(alpha = 0.72f), radius = rw * 0.014f, center = Offset(pk.x - 4f, pk.y - 4f))
                    }

                    // Mirrored 180° Top Scoreboard for Player 2 in 2P Split-Screen mode!
                    if (!vsBot) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xAA0B0E14),
                            border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.65f)),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .graphicsLayer { rotationZ = 180f }
                        ) {
                            Text(
                                "RED $p2Score – $p1Score BLUE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFFCA5A5),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color(0xAA0B0E14),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.65f)),
                        modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                    ) {
                        Text(
                            "BLUE $p1Score – $p2Score RED",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF7DD3FC),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        Button(onClick = { resetHockey(vsBot) }, modifier = Modifier.fillMaxWidth().height(38.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Restart Match", fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
    }
}

// ==================== #52 8-BALL POCKET POOL PRO (GAME #1 FLAGSHIP: ARAMITH 1-15 + INFINITE EASY->MASTER LEVELS + 3D ROLL) ====================
private data class PoolBall(
    val id: Int,
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val color: Color,
    val striped: Boolean = false,
    val pocketed: Boolean = false,
    val pocketAnim: Float = 0f, // 0f = on felt; >0f..1f = shrinking 1.0f -> 0.55f into leather drop pocket
    val dropPx: Float = 0f,
    val dropPy: Float = 0f,
    val rollX: Float = 0f,      // Visual 3D sphere roll phase for authentic spinning numbers/stripes
    val rollY: Float = 0f
)

@Composable
fun Pool8BallGame(state: TopGamesUiState, store: TopGamesStore) {
    val textMeasurer = rememberTextMeasurer()
    val sessionKey = state.gameSessionKey
    val currentLevel = remember(sessionKey) { store.statsFor(GameId.POOL_8_BALL).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(currentLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(currentLevel, gameNumber = 52) }
    val parShots = (20 + levelProfile.parAllowanceDelta).coerceIn(12, 26)

    fun buildLevelRack(lv: Int): List<PoolBall> {
        val aramithColors = listOf(
            Color(0xFFF4B400), // 1 / 9  Yellow
            Color(0xFF1A73E8), // 2 / 10 Royal Blue
            Color(0xFFD93025), // 3 / 11 Crimson Red
            Color(0xFF7B1FA2), // 4 / 12 Deep Purple
            Color(0xFFF57C00), // 5 / 13 Vibrant Orange
            Color(0xFF188038), // 6 / 14 Emerald Green
            Color(0xFF7F1D1D)  // 7 / 15 Maroon
        )
        val specs = listOf(
            Triple(1, aramithColors[0], false),
            Triple(9, aramithColors[0], true), Triple(2, aramithColors[1], false),
            Triple(3, aramithColors[2], false), Triple(8, Color(0xFF111318), false), Triple(10, aramithColors[1], true),
            Triple(11, aramithColors[2], true), Triple(4, aramithColors[3], false), Triple(12, aramithColors[3], true), Triple(5, aramithColors[4], false),
            Triple(6, aramithColors[5], false), Triple(13, aramithColors[4], true), Triple(7, aramithColors[6], false), Triple(14, aramithColors[5], true), Triple(15, aramithColors[6], true)
        )
        val out = mutableListOf<PoolBall>()
        val rng = Random(lv * 7919 + 52)
        // Cue ball starts centered on Lv.1, then slightly offset on higher levels for varied break angles!
        val cueStartX = if (lv == 1) 0.50f else (0.38f + rng.nextFloat() * 0.24f)
        out += PoolBall(0, cueStartX, 0.76f, 0f, 0f, Color(0xFFF8F9FA), false)

        when ((lv - 1) % 4) {
            0 -> {
                // Classic 15-Ball Championship Triangle Rack (Lv. 1, 5, 9, 13...)
                val spacingX = 0.088f
                val spacingY = 0.048f
                var idx = 0
                for (row in 0..4) {
                    val count = row + 1
                    val startX = 0.50f - (count - 1) * spacingX / 2f
                    val y = 0.34f - row * spacingY
                    for (k in 0 until count) {
                        val (num, col, stripe) = specs[idx++]
                        out += PoolBall(num, startX + k * spacingX, y, 0f, 0f, col, stripe)
                    }
                }
            }
            1 -> {
                // Tactical Diamond Formation (Lv. 2, 6, 10, 14...) — 9-ball diamond + 6 precision corner targets
                val diamondCoords = listOf(
                    0.50f to 0.42f,
                    0.43f to 0.36f, 0.57f to 0.36f,
                    0.36f to 0.30f, 0.50f to 0.30f, 0.64f to 0.30f,
                    0.43f to 0.24f, 0.57f to 0.24f,
                    0.50f to 0.18f,
                    // 6 crisp precision bank/pocket setups along table lanes
                    0.22f to 0.20f, 0.78f to 0.20f,
                    0.20f to 0.50f, 0.80f to 0.50f,
                    0.28f to 0.64f, 0.72f to 0.64f
                )
                specs.forEachIndexed { idx, (num, col, stripe) ->
                    val (bx, by) = diamondCoords[idx]
                    out += PoolBall(num, bx, by, 0f, 0f, col, stripe)
                }
            }
            2 -> {
                // Twin Cluster Pro Challenge (Lv. 3, 7, 11, 15...)
                val clusters = listOf(
                    0.32f to 0.34f, 0.26f to 0.28f, 0.38f to 0.28f, 0.22f to 0.22f, 0.32f to 0.22f, 0.42f to 0.22f,
                    0.50f to 0.38f, // 8-ball center guard
                    0.68f to 0.34f, 0.62f to 0.28f, 0.74f to 0.28f, 0.58f to 0.22f, 0.68f to 0.22f, 0.78f to 0.22f,
                    0.30f to 0.54f, 0.70f to 0.54f
                )
                specs.forEachIndexed { idx, (num, col, stripe) ->
                    val (bx, by) = clusters[idx]
                    out += PoolBall(num, bx, by, 0f, 0f, col, stripe)
                }
            }
            else -> {
                // Endless Master Seeded Spread Table (Lv. 4, 8, 12, 16... -> infinity!)
                val placed = mutableListOf(cueStartX to 0.76f)
                specs.forEach { (num, col, stripe) ->
                    var bx = 0.50f; var by = 0.32f
                    for (attempt in 0..40) {
                        val cx = 0.18f + rng.nextFloat() * 0.64f
                        val cy = 0.14f + rng.nextFloat() * 0.48f
                        if (placed.none { (px, py) -> hypot(cx - px, (cy - py) / 0.60f) < 0.095f }) {
                            bx = cx; by = cy; break
                        }
                    }
                    placed += bx to by
                    out += PoolBall(num, bx, by, 0f, 0f, col, stripe)
                }
            }
        }
        return out
    }

    var balls by remember(currentLevel, sessionKey) { mutableStateOf(buildLevelRack(currentLevel)) }
    var shots by remember(currentLevel, sessionKey) { mutableStateOf(0) }
    var won by remember(currentLevel, sessionKey) { mutableStateOf(false) }
    var aimAngle by remember(currentLevel, sessionKey) { mutableStateOf((-PI / 2.0).toFloat()) }
    var pullPower by remember(currentLevel, sessionKey) { mutableStateOf(0f) }
    var cueThrustPx by remember(currentLevel, sessionKey) { mutableStateOf(0f) }
    var particles by remember(currentLevel, sessionKey) { mutableStateOf<List<JuiceParticle>>(emptyList()) }
    var lastStatus by remember(currentLevel, sessionKey) {
        mutableStateOf("Lv.$currentLevel (${levelProfile.tier.label}) • Aim & pull right meter • Par $parShots shots")
    }

    // 6 Sleek Pockets seated cleanly into the Mahogany corner & side rail jaws
    val pockets = remember {
        listOf(
            Triple(0.074f, 0.048f, true), Triple(0.926f, 0.048f, true),
            Triple(0.058f, 0.500f, false), Triple(0.942f, 0.500f, false),
            Triple(0.074f, 0.952f, true), Triple(0.926f, 0.952f, true)
        )
    }
    val anyMoving = remember(balls) {
        balls.any { (!it.pocketed && hypot(it.vx, it.vy) > 0.0004f) || (it.pocketed && it.pocketAnim in 0.001f..0.999f) }
    }

    fun fireShot(power01: Float) {
        if (anyMoving || won || power01 < 0.06f) {
            pullPower = 0f
            return
        }
        val p = power01.coerceIn(0.08f, 1f)
        val speed = 0.015f + p * 0.039f
        val ux = cos(aimAngle)
        val uy = sin(aimAngle)
        pullPower = 0f
        cueThrustPx = 14f * p
        val cueBall = balls.first()
        particles = (particles + spawnJuiceBurst(cueBall.x, cueBall.y, Color(0xFFBAE6FD), count = 6, speed = 0.010f, seed = shots * 19 + 7)).takeLast(64)
        balls = balls.map { b ->
            if (b.id == 0) b.copy(vx = ux * speed, vy = uy * speed) else b
        }
        shots++
        lastStatus = if (p > 0.72f) "POWER BREAK!" else "Clean stroke — Shot $shots / $parShots Par"
        store.playBilliardClack((p * 0.65).toDouble())
    }

    // 4x Sub-stepped 60fps Rigid-Body Billiard Physics + 3D Roll + Pocket Drop-In Loop
    LaunchedEffect(anyMoving, won, particles.isNotEmpty(), currentLevel, sessionKey) {
        val rad = 0.041f
        val aspect = 0.60f
        var hitStopPending = false
        while ((balls.any { (!it.pocketed && hypot(it.vx, it.vy) > 0.0004f) || (it.pocketed && it.pocketAnim in 0.001f..0.999f) } && !won) || particles.isNotEmpty() || cueThrustPx > 0.2f) {
            if (hitStopPending) {
                delay(28L) // Crisp 28ms impact hit-stop on hard break!
                hitStopPending = false
            } else {
                delay(16L)
            }
            if (cueThrustPx > 0.2f) cueThrustPx *= 0.72f else cueThrustPx = 0f
            if (particles.isNotEmpty()) particles = stepJuiceParticles(particles, gravity = 0f)
            if (!balls.any { (!it.pocketed && hypot(it.vx, it.vy) > 0.0004f) || (it.pocketed && it.pocketAnim in 0.001f..0.999f) } || won) continue

            val list = balls.toMutableList()
            var clackedThisFrame = false
            var maxImpact = 0f
            var cushionedThisFrame = false

            for (i in list.indices) {
                val b = list[i]
                if (b.pocketed && b.pocketAnim < 1f) {
                    val nextAnim = (b.pocketAnim + 0.085f).coerceAtMost(1f)
                    list[i] = b.copy(
                        x = b.x + (b.dropPx - b.x) * 0.28f,
                        y = b.y + (b.dropPy - b.y) * 0.28f,
                        pocketAnim = nextAnim
                    )
                }
            }

            repeat(4) {
                for (i in list.indices) {
                    val b = list[i]
                    if (b.pocketed) continue
                    val stepDx = b.vx * 0.25f
                    val stepDy = b.vy * 0.25f * aspect
                    var nx = b.x + stepDx
                    var ny = b.y + stepDy
                    var nvx = b.vx * 0.9950f
                    var nvy = b.vy * 0.9950f
                    if (hypot(nvx, nvy) < 0.00038f) { nvx = 0f; nvy = 0f }

                    // Update 3D visual sphere roll phase proportional to travel distance
                    val nRollX = (b.rollX + stepDx * 14f) % (2f * PI.toFloat())
                    val nRollY = (b.rollY + stepDy * 18f) % (2f * PI.toFloat())

                    // Level-scaled pocket forgiveness (generous on Easy, tight on Hard/Master)
                    val hitPocket = pockets.firstOrNull { (px, py, isCorner) ->
                        val baseR = if (isCorner) 0.072f else 0.062f
                        hypot(nx - px, (ny - py) / aspect) < (baseR * levelProfile.pocketForgiveness)
                    }
                    if (hitPocket != null) {
                        if (b.id == 0) {
                            nx = 0.50f; ny = 0.76f; nvx = 0f; nvy = 0f
                            lastStatus = "Scratch! Cue ball spotted back behind the kitchen line."
                            store.playCushionThud()
                        } else {
                            list[i] = b.copy(
                                pocketed = true,
                                pocketAnim = 0.02f,
                                dropPx = hitPocket.first,
                                dropPy = hitPocket.second,
                                vx = 0f,
                                vy = 0f
                            )
                            lastStatus = "Pocketed #${b.id} Ball!"
                            particles = (particles + spawnJuiceBurst(hitPocket.first, hitPocket.second, VaultPalette.Gold, count = 10, speed = 0.013f, seed = b.id * 37)).takeLast(64)
                            store.playPocketDrop()
                            continue
                        }
                    }

                    val minX = 0.118f; val maxX = 0.882f
                    val minY = 0.080f; val maxY = 0.920f
                    if (nx < minX) { nx = minX; nvx = abs(nvx) * 0.84f; cushionedThisFrame = true }
                    if (nx > maxX) { nx = maxX; nvx = -abs(nvx) * 0.84f; cushionedThisFrame = true }
                    if (ny < minY) { ny = minY; nvy = abs(nvy) * 0.84f; cushionedThisFrame = true }
                    if (ny > maxY) { ny = maxY; nvy = -abs(nvy) * 0.84f; cushionedThisFrame = true }
                    list[i] = b.copy(x = nx, y = ny, vx = nvx, vy = nvy, rollX = nRollX, rollY = nRollY)
                }

                for (i in 0 until list.size) {
                    for (j in i + 1 until list.size) {
                        val a = list[i]; val b = list[j]
                        if (a.pocketed || b.pocketed) continue
                        val dx = b.x - a.x
                        val dy = (b.y - a.y) / aspect
                        val d = hypot(dx, dy)
                        val minD = rad * 2f
                        if (d < minD && d > 0.0001f) {
                            val nx = dx / d; val ny = dy / d
                            val overlap = (minD - d) * 0.52f
                            val rvx = b.vx - a.vx; val rvy = b.vy - a.vy
                            val velAlong = rvx * nx + rvy * ny
                            var avx = a.vx; var avy = a.vy; var bvx = b.vx; var bvy = b.vy
                            if (velAlong < 0f) {
                                val imp = velAlong * 0.96f
                                avx += imp * nx; avy += imp * ny
                                bvx -= imp * nx; bvy -= imp * ny
                                clackedThisFrame = true
                                maxImpact = max(maxImpact, abs(velAlong))
                            }
                            list[i] = a.copy(x = a.x - nx * overlap, y = a.y - ny * overlap * aspect, vx = avx, vy = avy)
                            list[j] = b.copy(x = b.x + nx * overlap, y = b.y + ny * overlap * aspect, vx = bvx, vy = bvy)
                        }
                    }
                }
            }

            if (clackedThisFrame) {
                store.playBilliardClack((maxImpact * 35.0).coerceIn(0.35, 1.0))
                if (maxImpact > 0.032f) hitStopPending = true
            } else if (cushionedThisFrame) {
                store.playCushionThud()
            }

            balls = list
            if (list.drop(1).all { it.pocketed && it.pocketAnim >= 1f } && !won) {
                won = true
                val parBonus = ((parShots - shots).coerceAtLeast(0) * 45)
                val finalScore = ((500 + parBonus) * levelProfile.rewardMultiplier).roundToInt()
                store.recordWin(GameId.POOL_8_BALL, finalScore, "Table Lv.$currentLevel (${levelProfile.tier.label}) Cleared in $shots Shots!")
            }
        }
    }

    val sunkCount = balls.drop(1).count { it.pocketed }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Pocketed" to "$sunkCount / 15",
                "Shots / Par" to "$shots / $parShots",
                "Tier" to "Lv.$currentLevel ${levelProfile.tier.label}"
            )
        )
        Text(
            lastStatus,
            fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, maxLines = 1
        )

        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Main Tournament Mahogany & Championship Emerald Baize Table
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                val h = maxHeight
                val w = minOf(maxWidth, h * 0.60f)
                val latestMoving by rememberUpdatedState(anyMoving)
                val latestWon by rememberUpdatedState(won)
                val latestCue by rememberUpdatedState(balls.first())

                Surface(
                    modifier = Modifier.size(w, h),
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF2B130B),
                    shadowElevation = 12.dp
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(currentLevel, sessionKey) {
                                detectDragGestures(
                                    onDragStart = { pos ->
                                        if (latestMoving || latestWon) return@detectDragGestures
                                        val cx = latestCue.x * size.width
                                        val cy = latestCue.y * size.height
                                        aimAngle = atan2(pos.y - cy, pos.x - cx)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        if (latestMoving || latestWon) return@detectDragGestures
                                        val cx = latestCue.x * size.width
                                        val cy = latestCue.y * size.height
                                        aimAngle = atan2(change.position.y - cy, change.position.x - cx)
                                    }
                                )
                            }
                            .pointerInput(currentLevel, sessionKey) {
                                detectTapGestures { pos ->
                                    if (latestMoving || latestWon) return@detectTapGestures
                                    val cx = latestCue.x * size.width
                                    val cy = latestCue.y * size.height
                                    aimAngle = atan2(pos.y - cy, pos.x - cx)
                                    store.playTap()
                                }
                            }
                    ) {
                        val tw = size.width
                        val th = size.height
                        val railW = tw * 0.082f
                        val railH = th * 0.056f
                        val ballR = tw * 0.041f

                        // 1. Thick Beveled Mahogany Wood Rails (#3E1F14 -> #5C2E1E) with Flush Brushed-Gold Corner Castings
                        val outerRadiusPx = 22.dp.toPx()
                        val tableOuterClip = Path().apply {
                            addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, tw, th, outerRadiusPx, outerRadiusPx))
                        }
                        clipPath(tableOuterClip) {
                            drawRect(
                                brush = Brush.linearGradient(
                                    listOf(Color(0xFF5E2F1E), Color(0xFF3E1F14), Color(0xFF54291A), Color(0xFF33170E)),
                                    start = Offset.Zero,
                                    end = Offset(tw, th)
                                )
                            )

                            // Sleek Flush Brushed-Gold Corner Pocket Brackets (clipped cleanly to table corner contour!)
                            val brassBrush = Brush.linearGradient(
                                listOf(Color(0xFFFDE68A), Color(0xFFE5A235), Color(0xFF9A5B13))
                            )
                            val castLen = tw * 0.118f
                            listOf(
                                Offset(0f, 0f) to Size(castLen, castLen),
                                Offset(tw - castLen, 0f) to Size(castLen, castLen),
                                Offset(0f, th - castLen) to Size(castLen, castLen),
                                Offset(tw - castLen, th - castLen) to Size(castLen, castLen)
                            ).forEach { (tl, sz) ->
                                drawRoundRect(
                                    brush = brassBrush,
                                    topLeft = tl,
                                    size = sz,
                                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                                )
                            }
                            // Slim Flush Side-Pocket Brass Collar Plates
                            val sidePlateW = railW * 0.52f
                            val sidePlateH = th * 0.064f
                            drawRoundRect(brassBrush, Offset(0f, th * 0.50f - sidePlateH / 2f), Size(sidePlateW, sidePlateH), CornerRadius(4f, 4f))
                            drawRoundRect(brassBrush, Offset(tw - sidePlateW, th * 0.50f - sidePlateH / 2f), Size(sidePlateW, sidePlateH), CornerRadius(4f, 4f))
                        }

                        // Subtle Bevel Rim Highlight Along Outer Mahogany Frame
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.16f),
                            topLeft = Offset(1.2f, 1.2f),
                            size = Size(tw - 2.4f, th - 2.4f),
                            cornerRadius = CornerRadius(21.dp.toPx(), 21.dp.toPx()),
                            style = Stroke(1.6f)
                        )

                        // 2. Inner Emerald Cushion Lip & Championship Baize Bed
                        val bedLeft = railW
                        val bedTop = railH
                        val bedW = tw - railW * 2f
                        val bedH = th - railH * 2f
                        drawRoundRect(Color(0xFF062A14), Offset(bedLeft - 3.5f, bedTop - 3.5f), Size(bedW + 7f, bedH + 7f), CornerRadius(10f, 10f))
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                listOf(Color(0xFF179248), Color(0xFF0E6833), Color(0xFF084220)),
                                center = Offset(tw * 0.50f, th * 0.46f),
                                radius = th * 0.68f
                            ),
                            topLeft = Offset(bedLeft, bedTop),
                            size = Size(bedW, bedH),
                            cornerRadius = CornerRadius(8f, 8f)
                        )
                        drawRoundRect(Color.Black.copy(alpha = 0.34f), Offset(bedLeft, bedTop), Size(bedW, bedH), CornerRadius(8f, 8f), style = Stroke(4f))

                        drawLine(Color.White.copy(alpha = 0.24f), Offset(bedLeft + 4f, th * 0.76f), Offset(tw - bedLeft - 4f, th * 0.76f), strokeWidth = 1.6f)
                        drawCircle(Color.White.copy(alpha = 0.36f), radius = 3.2f, center = Offset(tw * 0.50f, th * 0.34f))

                        // 3. Inlaid Mother-of-Pearl White Diamond Rail Sights ON THE MAHOGANY RAILS
                        fun drawDiamondSight(cx: Float, cy: Float, r: Float = 3.2f) {
                            val dp = Path().apply {
                                moveTo(cx, cy - r); lineTo(cx + r * 0.72f, cy); lineTo(cx, cy + r); lineTo(cx - r * 0.72f, cy); close()
                            }
                            drawPath(dp, Color(0xFFF8FAFC).copy(alpha = 0.90f))
                            drawPath(dp, Color(0xFF94A3B8).copy(alpha = 0.60f), style = Stroke(0.8f))
                        }
                        drawDiamondSight(tw * 0.50f, railH * 0.50f, 3.4f)
                        drawDiamondSight(tw * 0.50f, th - railH * 0.50f, 3.4f)
                        listOf(0.22f, 0.36f, 0.78f).forEach { frac ->
                            drawDiamondSight(railW * 0.50f, th * frac, 3.2f)
                            drawDiamondSight(tw - railW * 0.50f, th * frac, 3.2f)
                        }

                        // 4. 6 Sleek Proportionate Recessed Leather Drop Pockets Carved Into the Rails
                        pockets.forEach { (px, py, isCorner) ->
                            val pc = Offset(px * tw, py * th)
                            val pr = tw * (if (isCorner) 0.050f else 0.044f)
                            // Dark leather collar lip + subtle warm bronze bevel ring
                            drawCircle(Color(0xFF241108), radius = pr * 1.14f, center = pc)
                            drawCircle(Color(0xFFD99B38).copy(alpha = 0.55f), radius = pr * 1.14f, center = pc, style = Stroke(1.3f))
                            // Deep recessed pocket cup with interior depth gradient
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(Color(0xFF020305), Color(0xFF0A0D12), Color(0xFF1A100A)),
                                    center = Offset(pc.x + pr * 0.10f, pc.y + pr * 0.10f),
                                    radius = pr
                                ),
                                radius = pr,
                                center = pc
                            )
                            drawCircle(Color.Black.copy(alpha = 0.75f), radius = pr * 0.86f, center = pc, style = Stroke(1.4f))
                        }

                        // 5. Level-Scaled Ghost-Ball Aim Line (100% Easy -> 52% Hard -> 32% Master) + Tapered Maple/Ebony Cue Stick
                        val cue = balls.first()
                        if (!anyMoving && !won) {
                            val cuePt = Offset(cue.x * tw, cue.y * th)
                            val ux = cos(aimAngle)
                            val uy = sin(aimAngle)

                            var bestT = min(
                                if (ux > 0.001f) (tw * 0.882f - cuePt.x) / ux else if (ux < -0.001f) (tw * 0.118f - cuePt.x) / ux else 9999f,
                                if (uy > 0.001f) (th * 0.920f - cuePt.y) / uy else if (uy < -0.001f) (th * 0.080f - cuePt.y) / uy else 9999f
                            ).coerceAtLeast(ballR)
                            var hitBall: PoolBall? = null
                            val hitR = ballR * 2f
                            balls.drop(1).forEach { ob ->
                                if (ob.pocketed) return@forEach
                                val ox = ob.x * tw - cuePt.x
                                val oy = ob.y * th - cuePt.y
                                val proj = ox * ux + oy * uy
                                if (proj > 0f) {
                                    val perp2 = ox * ox + oy * oy - proj * proj
                                    if (perp2 < hitR * hitR) {
                                        val thit = proj - sqrt((hitR * hitR - perp2).coerceAtLeast(0f))
                                        if (thit > 1f && thit < bestT) {
                                            bestT = thit
                                            hitBall = ob
                                        }
                                    }
                                }
                            }

                            val visibleAimT = bestT * levelProfile.aimGuideScale
                            val aimEndPt = Offset(cuePt.x + ux * visibleAimT, cuePt.y + uy * visibleAimT)
                            val ghostPt = Offset(cuePt.x + ux * bestT, cuePt.y + uy * bestT)

                            drawLine(
                                color = Color.White.copy(alpha = 0.88f),
                                start = cuePt,
                                end = aimEndPt,
                                strokeWidth = 2.2f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 7f))
                            )
                            // Ghost-ball circle & deflection ray scale cleanly with Easy -> Hard -> Master tier!
                            if (levelProfile.aimGuideScale >= 0.72f) {
                                drawCircle(Color.White.copy(alpha = 0.18f), radius = ballR, center = ghostPt)
                                drawCircle(Color.White.copy(alpha = 0.90f), radius = ballR, center = ghostPt, style = Stroke(1.8f))
                                hitBall?.let { ob ->
                                    val obPt = Offset(ob.x * tw, ob.y * th)
                                    val ddx = obPt.x - ghostPt.x
                                    val ddy = obPt.y - ghostPt.y
                                    val dlen = hypot(ddx, ddy).coerceAtLeast(1f)
                                    val dux = ddx / dlen; val duy = ddy / dlen
                                    val rayLen = tw * 0.34f * levelProfile.aimGuideScale
                                    drawLine(
                                        color = VaultPalette.Gold.copy(alpha = 0.94f),
                                        start = obPt,
                                        end = Offset(obPt.x + dux * rayLen, obPt.y + duy * rayLen),
                                        strokeWidth = 2.8f,
                                        cap = StrokeCap.Round
                                    )
                                }
                            }

                            // Tapered Maple & Ebony Cue Stick with Soft Felt Shadow & Strike Thrust
                            val pullbackPx = (ballR * 1.48f + pullPower * tw * 0.28f - cueThrustPx).coerceAtLeast(ballR * 0.95f)
                            val tipStart = Offset(cuePt.x - ux * pullbackPx, cuePt.y - uy * pullbackPx)
                            val ferruleEnd = Offset(tipStart.x - ux * 9f, tipStart.y - uy * 9f)
                            val shaftEnd = Offset(tipStart.x - ux * (tw * 0.36f), tipStart.y - uy * (tw * 0.36f))
                            val buttEnd = Offset(tipStart.x - ux * (tw * 0.70f), tipStart.y - uy * (tw * 0.70f))

                            drawLine(Color.Black.copy(alpha = 0.36f), Offset(tipStart.x + 3.5f, tipStart.y + 5f), Offset(buttEnd.x + 3.5f, buttEnd.y + 5f), strokeWidth = 9.5f, cap = StrokeCap.Round)
                            drawLine(Color(0xFF1A1412), shaftEnd, buttEnd, strokeWidth = 10.5f, cap = StrokeCap.Round)
                            drawLine(Color(0xFF5C2E1E), shaftEnd, Offset(shaftEnd.x - ux * (tw * 0.14f), shaftEnd.y - uy * (tw * 0.14f)), strokeWidth = 9.5f, cap = StrokeCap.Round)
                            drawLine(VaultPalette.Gold, Offset(shaftEnd.x + ux * 3.5f, shaftEnd.y + uy * 3.5f), Offset(shaftEnd.x - ux * 5.5f, shaftEnd.y - uy * 5.5f), strokeWidth = 9.5f)
                            drawLine(Color(0xFFF3D5A5), ferruleEnd, shaftEnd, strokeWidth = 6.2f, cap = StrokeCap.Round)
                            drawLine(Color(0xFFF8F9FA), tipStart, ferruleEnd, strokeWidth = 5.6f, cap = StrokeCap.Round)
                            drawCircle(Color(0xFF0EA5E9), radius = 3.2f, center = tipStart)
                        }

                        // 6. All 16 Exact Aramith Phenolic Resin Balls (Rock-Steady Centered 1-15 Medallions, Clean Clipped Stripes & Smooth Spin Sheen)
                        val shadowDx = 2.6.dp.toPx()
                        val shadowDy = 3.4.dp.toPx()
                        balls.forEach { b ->
                            if (b.pocketed && b.pocketAnim >= 1f) return@forEach
                            val scale = if (b.pocketed) (1.0f - b.pocketAnim * 0.45f).coerceIn(0.55f, 1.0f) else 1.0f
                            val alpha = if (b.pocketed) (1.0f - b.pocketAnim * 0.85f).coerceIn(0.15f, 1.0f) else 1.0f
                            val r = ballR * scale
                            val pt = Offset(b.x * tw, b.y * th)
                            val rollSpeed = hypot(b.vx, b.vy)
                            val spinFactor = (rollSpeed / 0.012f).coerceIn(0f, 1f)

                            if (!b.pocketed) {
                                drawCircle(Color.Black.copy(alpha = 0.42f), radius = r * 1.03f, center = Offset(pt.x + shadowDx, pt.y + shadowDy))
                            }

                            val ballClip = Path().apply { addOval(Rect(center = pt, radius = r)) }
                            clipPath(ballClip) {
                                if (b.striped) {
                                    // Pure glossy ivory sphere base
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            listOf(Color(0xFFFFFFFF), Color(0xFFF8F9FA), Color(0xFFCFD6E0)),
                                            center = Offset(pt.x - r * 0.28f, pt.y - r * 0.28f),
                                            radius = r * 1.45f
                                        ),
                                        radius = r,
                                        center = pt,
                                        alpha = alpha
                                    )
                                    // Centered horizontal equatorial stripe band (never wobbles or clips!)
                                    val bandH = r * 1.00f
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            listOf(b.color, b.color, Color(0xFF090D16).copy(alpha = 0.42f)),
                                            startY = pt.y - bandH / 2f,
                                            endY = pt.y + bandH / 2f
                                        ),
                                        topLeft = Offset(pt.x - r, pt.y - bandH / 2f),
                                        size = Size(r * 2f, bandH),
                                        alpha = alpha
                                    )
                                    // Subtle 3D spherical rim shadow over both ivory poles and stripe band
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            listOf(Color.Transparent, Color.Transparent, Color(0xFF05070C).copy(alpha = 0.34f)),
                                            center = Offset(pt.x - r * 0.22f, pt.y - r * 0.22f),
                                            radius = r * 1.24f
                                        ),
                                        radius = r,
                                        center = pt,
                                        alpha = alpha
                                    )
                                } else {
                                    val baseHighlight = if (b.id == 0) Color.White else Color.White.copy(alpha = 0.34f)
                                    val baseDark = if (b.id == 0) Color(0xFFCBD5E1) else Color(0xFF05070C).copy(alpha = 0.50f)
                                    drawCircle(color = b.color.copy(alpha = alpha), radius = r, center = pt)
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            listOf(baseHighlight, Color.Transparent, baseDark),
                                            center = Offset(pt.x - r * 0.32f, pt.y - r * 0.32f),
                                            radius = r * 1.38f
                                        ),
                                        radius = r,
                                        center = pt,
                                        alpha = alpha
                                    )
                                }

                                // Smooth rolling specular glint while moving (gives tactile spin feel without ever shifting numbers!)
                                if (spinFactor > 0.04f) {
                                    val glintAngle = ((b.rollX + b.rollY) * 57.3f) % 360f
                                    drawArc(
                                        color = Color.White.copy(alpha = 0.28f * spinFactor * alpha),
                                        startAngle = glintAngle,
                                        sweepAngle = 72f,
                                        useCenter = false,
                                        topLeft = Offset(pt.x - r * 0.72f, pt.y - r * 0.72f),
                                        size = Size(r * 1.44f, r * 1.44f),
                                        style = Stroke(width = (r * 0.14f).coerceAtLeast(1.2f), cap = StrokeCap.Round)
                                    )
                                }

                                if (b.id > 0) {
                                    // Crisp centered white circular medallion + razor-sharp 1-15 number (never offset or snapping!)
                                    val discR = r * 0.44f
                                    drawCircle(Color(0xFFFDFEFE).copy(alpha = alpha), radius = discR, center = pt)
                                    drawCircle(Color(0xFF0F172A).copy(alpha = 0.16f * alpha), radius = discR, center = pt, style = Stroke(0.8f))
                                    val numFontSp = (r * 0.64f / density).coerceIn(6.0f, 11.5f).sp
                                    val measured = textMeasurer.measure(
                                        text = b.id.toString(),
                                        style = TextStyle(
                                            color = Color(0xFF0F172A).copy(alpha = alpha),
                                            fontSize = numFontSp,
                                            fontWeight = FontWeight.Black,
                                            textAlign = TextAlign.Center
                                        )
                                    )
                                    drawText(
                                        textLayoutResult = measured,
                                        topLeft = Offset(pt.x - measured.size.width / 2f, pt.y - measured.size.height / 2f)
                                    )
                                }

                                // Top-Left Curved Specular Highlight Arc
                                drawArc(
                                    color = Color.White.copy(alpha = 0.55f * alpha),
                                    startAngle = 205f,
                                    sweepAngle = 62f,
                                    useCenter = false,
                                    topLeft = Offset(pt.x - r * 0.78f, pt.y - r * 0.78f),
                                    size = Size(r * 1.56f, r * 1.56f),
                                    style = Stroke(width = (r * 0.16f).coerceAtLeast(1.4f), cap = StrokeCap.Round)
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.62f * alpha),
                                    radius = r * 0.15f,
                                    center = Offset(pt.x - r * 0.36f, pt.y - r * 0.38f)
                                )
                            }

                            drawCircle(Color.Black.copy(alpha = 0.25f * alpha), radius = r, center = pt, style = Stroke(0.9f))
                        }

                        drawJuiceParticles(particles)
                    }
                }
            }

            // Dedicated Right-Side Tactile Power Pull-Back Meter
            val latestMovingBar by rememberUpdatedState(anyMoving)
            val latestWonBar by rememberUpdatedState(won)
            val latestFireBar by rememberUpdatedState(::fireShot)
            Surface(
                modifier = Modifier
                    .width(44.dp)
                    .fillMaxHeight(0.76f)
                    .pointerInput(currentLevel, sessionKey) {
                        detectDragGestures(
                            onDragStart = { if (!latestMovingBar && !latestWonBar) pullPower = 0.12f },
                            onDrag = { ch, amt ->
                                ch.consume()
                                if (!latestMovingBar && !latestWonBar) {
                                    pullPower = (pullPower + amt.y / (size.height * 0.75f)).coerceIn(0f, 1f)
                                }
                            },
                            onDragEnd = { latestFireBar(pullPower) },
                            onDragCancel = { pullPower = 0f }
                        )
                    },
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF151B26),
                border = BorderStroke(1.5.dp, if (pullPower > 0.05f) VaultPalette.Gold else VaultPalette.Gold.copy(alpha = 0.32f))
            ) {
                Box(Modifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.TopCenter) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(listOf(VaultPalette.Emerald, VaultPalette.Gold, VaultPalette.Coral)),
                            topLeft = Offset(size.width * 0.28f, 8f),
                            size = Size(size.width * 0.44f, size.height - 16f),
                            cornerRadius = CornerRadius(10f, 10f),
                            alpha = 0.28f
                        )
                        val fillH = ((size.height - 16f) * pullPower).coerceAtLeast(10f)
                        drawRoundRect(
                            brush = Brush.verticalGradient(listOf(VaultPalette.Emerald, VaultPalette.Gold, VaultPalette.Coral)),
                            topLeft = Offset(size.width * 0.28f, 8f),
                            size = Size(size.width * 0.44f, fillH),
                            cornerRadius = CornerRadius(10f, 10f)
                        )
                        val knobY = 14f + (size.height - 28f) * pullPower
                        drawRoundRect(Color(0xFFF3D5A5), Offset(2f, knobY - 9f), Size(size.width - 4f, 18f), CornerRadius(8f, 8f))
                        drawRoundRect(Color(0xFF451A03), Offset(2f, knobY - 9f), Size(size.width - 4f, 18f), CornerRadius(8f, 8f), style = Stroke(2f))
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { fireShot(if (shots == 0) 0.92f else 0.72f) },
                enabled = !anyMoving && !won,
                modifier = Modifier.weight(1.25f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14))
            ) { Text(if (shots == 0) "Power Break" else "Shoot Cue", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1) }
            OutlinedButton(
                onClick = { balls = buildLevelRack(currentLevel); shots = 0; won = false; pullPower = 0f; aimAngle = (-PI / 2.0).toFloat(); store.clearOutcome(); store.playTap() },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.45f))
            ) { Text("Re-Rack Lv.$currentLevel", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
        }
    }
}

// ==================== #53 PRO DARTS 301 (OSCILLATING CROSSHAIR + VS BOT / 2P) ====================
@Composable
fun ProDartsGame(state: TopGamesUiState, store: TopGamesStore) {
    var vsBot by remember { mutableStateOf(true) }
    var p1Score by remember { mutableStateOf(301) }
    var p2Score by remember { mutableStateOf(301) }
    var p1Turn by remember { mutableStateOf(true) }
    var phase by remember { mutableStateOf(0) } // 0 = Sweep X, 1 = Sweep Y
    var sweepX by remember { mutableStateOf(0.5f) }
    var sweepY by remember { mutableStateOf(0.5f) }
    var darts by remember { mutableStateOf<List<Pair<Offset, Color>>>(emptyList()) }
    var lastHit by remember { mutableStateOf("Tap Lock X when the vertical beam hits center!") }
    var done by remember { mutableStateOf(false) }

    fun scoreDart(nx: Float, ny: Float): Pair<Int, String> {
        val dx = nx - 0.5f; val dy = ny - 0.5f
        val d = hypot(dx, dy)
        val sectors = listOf(6, 13, 4, 18, 1, 20, 5, 12, 9, 14, 11, 8, 16, 7, 19, 3, 17, 2, 15, 10)
        val angle = ((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI) + 360.0 + 9.0) % 360.0
        val base = sectors[(angle / 18.0).toInt().coerceIn(0, 19)]
        return when {
            d < 0.045f -> 50 to "🎯 BULLSEYE! 50 pts"
            d < 0.095f -> 25 to "Outer Bull! 25 pts"
            d in 0.22f..0.28f -> (base * 3) to "TRIPLE $base (${base * 3} pts)!"
            d in 0.39f..0.45f -> (base * 2) to "DOUBLE $base (${base * 2} pts)!"
            d <= 0.45f -> base to "Hit $base pts"
            else -> 0 to "Missed board (0)"
        }
    }

    LaunchedEffect(phase, done, p1Turn, vsBot) {
        var dir = 1f
        while (!done && (p1Turn || !vsBot)) {
            delay(16L)
            if (phase == 0) {
                sweepX += dir * 0.024f
                if (sweepX > 0.90f) { sweepX = 0.90f; dir = -1f }
                if (sweepX < 0.10f) { sweepX = 0.10f; dir = 1f }
            } else {
                sweepY += dir * 0.024f
                if (sweepY > 0.90f) { sweepY = 0.90f; dir = -1f }
                if (sweepY < 0.10f) { sweepY = 0.10f; dir = 1f }
            }
        }
    }

    LaunchedEffect(p1Turn, vsBot, done) {
        if (vsBot && !p1Turn && !done) {
            delay(550L)
            val rng = Random(currentEpochMillis().toInt() + p2Score * 17)
            val bx = 0.5f + (rng.nextFloat() - 0.5f) * 0.26f
            val by = 0.5f + (rng.nextFloat() - 0.5f) * 0.26f
            val (pts, label) = scoreDart(bx, by)
            darts = (darts + (Offset(bx, by) to VaultPalette.Coral)).takeLast(6)
            val next = (p2Score - pts).coerceAtLeast(0)
            p2Score = next
            lastHit = "Bot threw: $label"
            store.playClack()
            if (next == 0) {
                done = true
                store.recordLoss(GameId.PRO_DARTS, "Bot Checked Out 301!")
            } else {
                p1Turn = true
                phase = 0
            }
        }
    }

    fun resetDarts(bot: Boolean = vsBot) {
        vsBot = bot; p1Score = 301; p2Score = 301; p1Turn = true; phase = 0
        darts = emptyList(); done = false; lastHit = "Tap Lock X when the vertical beam hits center!"
        store.clearOutcome()
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { resetDarts(true) }, shape = CircleShape, color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("vs Bot", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false) }
            }
            Surface(onClick = { resetDarts(false) }, shape = CircleShape, color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("2P Pass & Play", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false) }
            }
        }
        VaultStatBar(listOf((if (vsBot) "You" else "P1") to "$p1Score", (if (vsBot) "Bot" else "P2") to "$p2Score", "Turn" to if (p1Turn) "P1" else if (vsBot) "Bot" else "P2"))
        Text(lastHit, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 350.dp)
            Canvas(
                modifier = Modifier
                    .size(side)
                    .pointerInput(Unit) {
                        detectTapGestures {
                            if (done || (vsBot && !p1Turn)) return@detectTapGestures
                            if (phase == 0) {
                                phase = 1
                                lastHit = "Locked X! Now tap Throw Dart on Y!"
                                store.playTap()
                            } else {
                                val (pts, label) = scoreDart(sweepX, sweepY)
                                val col = if (p1Turn) VaultPalette.Sky else VaultPalette.Gold
                                darts = (darts + (Offset(sweepX, sweepY) to col)).takeLast(6)
                                if (p1Turn) {
                                    p1Score = (p1Score - pts).coerceAtLeast(0)
                                    lastHit = label
                                    if (pts >= 25) store.playGood() else store.playClack()
                                    if (p1Score == 0) {
                                        done = true
                                        store.recordWin(GameId.PRO_DARTS, 280, "301 Dart Champion!")
                                    } else { p1Turn = false; phase = 0 }
                                } else {
                                    p2Score = (p2Score - pts).coerceAtLeast(0)
                                    lastHit = "P2: $label"
                                    if (pts >= 25) store.playGood() else store.playClack()
                                    if (p2Score == 0) {
                                        done = true
                                        store.recordWin(GameId.PRO_DARTS, 280, "Player 2 Wins Darts!")
                                    } else { p1Turn = true; phase = 0 }
                                }
                            }
                        }
                    }
            ) {
                val cx = size.width / 2f; val cy = size.height / 2f
                val maxR = size.minDimension * 0.46f
                // Outer black frame
                drawCircle(Color(0xFF0F172A), radius = maxR * 1.07f, center = Offset(cx, cy))
                // 20 alternating slices
                for (i in 0 until 20) {
                    val startA = i * 18f - 9f
                    val even = i % 2 == 0
                    drawArc(if (even) Color(0xFF111827) else Color(0xFFFEF3C7), startA, 18f, true, Offset(cx - maxR, cy - maxR), Size(maxR * 2, maxR * 2))
                    // Double ring
                    drawArc(if (even) Color(0xFFDC2626) else Color(0xFF16A34A), startA, 18f, false, Offset(cx - maxR * 0.94f, cy - maxR * 0.94f), Size(maxR * 1.88f, maxR * 1.88f), style = Stroke(maxR * 0.12f))
                    // Triple ring
                    drawArc(if (even) Color(0xFFDC2626) else Color(0xFF16A34A), startA, 18f, false, Offset(cx - maxR * 0.56f, cy - maxR * 0.56f), Size(maxR * 1.12f, maxR * 1.12f), style = Stroke(maxR * 0.12f))
                }
                // Bullseye rings
                drawCircle(Color(0xFF16A34A), radius = maxR * 0.21f, center = Offset(cx, cy))
                drawCircle(Color(0xFFDC2626), radius = maxR * 0.10f, center = Offset(cx, cy))

                // Landed darts
                darts.forEach { (pt, col) ->
                    val p = Offset(pt.x * size.width, pt.y * size.height)
                    drawCircle(Color.White, radius = 9f, center = p)
                    drawCircle(col, radius = 6f, center = p)
                }

                // Active oscillating aim beams
                if (!done && (p1Turn || !vsBot)) {
                    val gx = sweepX * size.width
                    val gy = sweepY * size.height
                    drawLine(VaultPalette.Gold.copy(alpha = 0.85f), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 3f)
                    if (phase == 1) {
                        drawLine(VaultPalette.Sky.copy(alpha = 0.9f), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 3f)
                        drawCircle(Color.White, radius = 10f, center = Offset(gx, gy), style = Stroke(3f))
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (done || (vsBot && !p1Turn)) return@Button
                    if (phase == 0) { phase = 1; store.playTap() }
                    else {
                        val (pts, label) = scoreDart(sweepX, sweepY)
                        val col = if (p1Turn) VaultPalette.Sky else VaultPalette.Gold
                        darts = (darts + (Offset(sweepX, sweepY) to col)).takeLast(6)
                        if (p1Turn) {
                            p1Score = (p1Score - pts).coerceAtLeast(0); lastHit = label
                            if (p1Score == 0) { done = true; store.recordWin(GameId.PRO_DARTS, 280, "301 Dart Champion!") }
                            else { p1Turn = false; phase = 0 }
                        } else {
                            p2Score = (p2Score - pts).coerceAtLeast(0); lastHit = "P2: $label"
                            if (p2Score == 0) { done = true; store.recordWin(GameId.PRO_DARTS, 280, "Player 2 Wins!") }
                            else { p1Turn = true; phase = 0 }
                        }
                        if (pts >= 25) store.playGood() else store.playClack()
                    }
                },
                enabled = !done && (p1Turn || !vsBot),
                modifier = Modifier.weight(1.5f).height(42.dp), shape = RoundedCornerShape(12.dp)
            ) { Text(if (phase == 0) "Lock Horizontal X" else "🎯 Throw Dart!", fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
            OutlinedButton(onClick = { resetDarts(vsBot) }, modifier = Modifier.weight(0.9f).height(42.dp), shape = RoundedCornerShape(12.dp)) {
                Text("Reset", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ==================== #54 BASKETBALL HOOP SWIPE (PARABOLIC ARC PHYSICS) ====================
@Composable
fun BasketballSwipeGame(state: TopGamesUiState, store: TopGamesStore) {
    var score by remember { mutableStateOf(0) }
    var streak by remember { mutableStateOf(0) }
    var hoopX by remember { mutableStateOf(0.5f) }
    var hoopDir by remember { mutableStateOf(1f) }
    var ballX by remember { mutableStateOf(0.5f) }
    var ballY by remember { mutableStateOf(0.84f) }
    var ballVx by remember { mutableStateOf(0f) }
    var ballVy by remember { mutableStateOf(0f) }
    var flying by remember { mutableStateOf(false) }
    var scoredThisShot by remember { mutableStateOf(false) }
    var swishText by remember { mutableStateOf("Swipe UP from the basketball toward the hoop!") }

    LaunchedEffect(Unit) {
        while (true) {
            delay(16L)
            // Gentle moving backboard after 3 baskets!
            if (score >= 3) {
                hoopX += hoopDir * (0.004f + (score * 0.0003f).coerceAtMost(0.006f))
                if (hoopX > 0.76f) { hoopX = 0.76f; hoopDir = -1f }
                if (hoopX < 0.24f) { hoopX = 0.24f; hoopDir = 1f }
            }
            if (flying) {
                val prevY = ballY
                ballX += ballVx
                ballY += ballVy
                ballVy += 0.00145f // Gravity

                // Check hoop swish when ball descends through rim plane (y = 0.28)
                if (!scoredThisShot && ballVy > 0f && prevY <= 0.29f && ballY >= 0.27f && abs(ballX - hoopX) < 0.115f) {
                    scoredThisShot = true
                    streak++
                    val pts = if (streak >= 3) 3 else 2
                    score += pts
                    swishText = if (streak >= 3) "🔥 SWISH! +$pts pts (${streak}x Streak!)" else "🏀 SWISH! +$pts pts"
                    store.playBubblePop()
                    store.updateBestScore(GameId.BASKETBALL_SWIPE, score)
                    if (score >= 15 && score - pts < 15) {
                        store.recordWin(GameId.BASKETBALL_SWIPE, score * 12, "Hot-Hand Hoop Master!")
                    }
                }

                // Reset ball after shot finishes
                if (ballY > 1.05f || ballX < -0.15f || ballX > 1.15f) {
                    if (!scoredThisShot) {
                        streak = 0
                        swishText = "Rim out! Adjust your swipe angle & speed."
                        store.playError()
                    }
                    flying = false
                    scoredThisShot = false
                    ballX = 0.5f; ballY = 0.84f; ballVx = 0f; ballVy = 0f
                }
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Points" to "$score", "Streak" to "${streak}🔥", "Best" to "${maxOf(score, store.statsFor(GameId.BASKETBALL_SWIPE).bestScore)}"))
        Text(swishText, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = VaultPalette.Gold, textAlign = TextAlign.Center)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val h = maxHeight
            val w = minOf(maxWidth, h * 0.72f)
            val latestFlying by rememberUpdatedState(flying)

            Surface(
                modifier = Modifier.size(w, h),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF1A1F35),
                border = BorderStroke(2.dp, Color(0xFFF97316).copy(alpha = 0.6f))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            var startPt = Offset.Zero
                            var endPt = Offset.Zero
                            detectDragGestures(
                                onDragStart = { startPt = it; endPt = it },
                                onDrag = { change, _ -> change.consume(); endPt = change.position },
                                onDragEnd = {
                                    if (latestFlying) return@detectDragGestures
                                    val dx = (endPt.x - startPt.x) / size.width
                                    val dy = (endPt.y - startPt.y) / size.height
                                    if (dy < -0.04f) {
                                        ballVx = (dx * 0.085f).coerceIn(-0.025f, 0.025f)
                                        ballVy = (dy * 0.145f).coerceIn(-0.048f, -0.028f)
                                        flying = true
                                        scoredThisShot = false
                                        store.playTap()
                                    }
                                }
                            )
                        }
                ) {
                    val cw = size.width; val ch = size.height
                    // Warm court floor bottom band
                    drawRect(Color(0xFF92400E).copy(alpha = 0.35f), Offset(0f, ch * 0.72f), Size(cw, ch * 0.28f))
                    // Glass Backboard
                    val hx = hoopX * cw; val hy = ch * 0.28f
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.15f),
                        topLeft = Offset(hx - cw * 0.18f, hy - ch * 0.14f),
                        size = Size(cw * 0.36f, ch * 0.17f),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.85f),
                        topLeft = Offset(hx - cw * 0.18f, hy - ch * 0.14f),
                        size = Size(cw * 0.36f, ch * 0.17f),
                        cornerRadius = CornerRadius(10f, 10f),
                        style = Stroke(3.5f)
                    )
                    // Inner shooter's square
                    drawRect(Color(0xFFF97316), Offset(hx - cw * 0.07f, hy - ch * 0.06f), Size(cw * 0.14f, ch * 0.06f), style = Stroke(2.5f))
                    // Woven white net
                    for (i in -3..3) {
                        drawLine(Color.White.copy(alpha = 0.72f), Offset(hx + i * cw * 0.032f, hy), Offset(hx + i * cw * 0.022f, hy + ch * 0.10f), strokeWidth = 2f)
                    }
                    // Orange Rim
                    drawLine(Color(0xFFF97316), Offset(hx - cw * 0.115f, hy), Offset(hx + cw * 0.115f, hy), strokeWidth = 7f, cap = StrokeCap.Round)

                    // Perspective-scaled Basketball
                    val scale = (0.62f + ballY * 0.45f).coerceIn(0.60f, 1.08f)
                    val br = cw * 0.095f * scale
                    val bp = Offset(ballX * cw, ballY * ch)
                    drawCircle(Color(0xFFEA580C), radius = br, center = bp)
                    drawCircle(Color(0xFF7C2D12), radius = br, center = bp, style = Stroke(2.5f))
                    drawLine(Color(0xFF431407), Offset(bp.x - br, bp.y), Offset(bp.x + br, bp.y), strokeWidth = 2f)
                    drawLine(Color(0xFF431407), Offset(bp.x, bp.y - br), Offset(bp.x, bp.y + br), strokeWidth = 2f)
                    drawCircle(Color(0xFFFDBA74).copy(alpha = 0.55f), radius = br * 0.28f, center = Offset(bp.x - br * 0.28f, bp.y - br * 0.28f))
                }
            }
        }
    }
}

// ==================== #55 FRUIT BLADE SLICE (CONTINUOUS KATANA TRAIL) ====================
private data class FlyingFruit(
    val id: Int, val x: Float, val y: Float, val vx: Float, val vy: Float,
    val color: Color, val isBomb: Boolean, val sliced: Boolean = false
)

@Composable
fun FruitSliceGame(state: TopGamesUiState, store: TopGamesStore) {
    var running by remember { mutableStateOf(false) }
    var score by remember { mutableStateOf(0) }
    var lives by remember { mutableStateOf(3) }
    var fruits by remember { mutableStateOf<List<FlyingFruit>>(emptyList()) }
    var bladeTrail by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var nextId by remember { mutableStateOf(1) }
    var status by remember { mutableStateOf("Tap Start, then swipe your finger to slice flying fruit — dodge black bombs!") }

    val fruitColors = remember { listOf(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFF22C55E), Color(0xFFFACC15), Color(0xFFEC4899)) }

    fun startFruit() {
        score = 0; lives = 3; fruits = emptyList(); bladeTrail = emptyList(); running = true
        status = "Slice fruit with smooth swipes! Watch out for bombs!"
        store.clearOutcome()
    }

    LaunchedEffect(running) {
        var tick = 0
        while (running) {
            delay(18L)
            tick++
            if (tick % 36 == 1) {
                val rng = Random(currentEpochMillis().toInt() + nextId * 23)
                val count = if (score > 120) 2 else 1
                val spawned = List(count) {
                    val isBomb = rng.nextInt(100) < 18
                    val sx = 0.16f + rng.nextFloat() * 0.68f
                    val vx = ((0.5f - sx) * 0.026f) + (rng.nextFloat() - 0.5f) * 0.01f
                    FlyingFruit(
                        id = nextId++,
                        x = sx,
                        y = 1.02f,
                        vx = vx,
                        vy = -(0.032f + rng.nextFloat() * 0.012f),
                        color = if (isBomb) Color(0xFF1F2937) else fruitColors[rng.nextInt(fruitColors.size)],
                        isBomb = isBomb
                    )
                }
                fruits = fruits + spawned
            }

            var missed = 0
            val nextList = mutableListOf<FlyingFruit>()
            fruits.forEach { f ->
                val ny = f.y + f.vy
                val nx = f.x + f.vx
                val nvy = f.vy + 0.00105f
                if (ny > 1.15f) {
                    if (!f.sliced && !f.isBomb) missed++
                } else {
                    nextList += f.copy(x = nx, y = ny, vy = nvy)
                }
            }
            fruits = nextList
            if (missed > 0) {
                lives = (lives - missed).coerceAtLeast(0)
                if (lives == 0) {
                    running = false
                    status = "Dropped 3 fruits! Final Score: $score"
                    store.updateBestScore(GameId.FRUIT_SLICE, score)
                    store.recordLoss(GameId.FRUIT_SLICE, "Game Over! Score: $score")
                }
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Score" to "$score", "Lives" to "❤".repeat(lives).ifEmpty { "0" }, "Best" to "${maxOf(score, store.statsFor(GameId.FRUIT_SLICE).bestScore)}"))
        Text(status, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            val latestRun by rememberUpdatedState(running)
            val latestFruits by rememberUpdatedState(fruits)

            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF271811),
                border = BorderStroke(2.5.dp, Color(0xFF92400E))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset -> bladeTrail = listOf(offset) },
                                onDragEnd = { bladeTrail = emptyList() },
                                onDragCancel = { bladeTrail = emptyList() },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val pt = change.position
                                    bladeTrail = (bladeTrail + pt).takeLast(14)
                                    if (!latestRun) return@detectDragGestures
                                    val nx = pt.x / size.width
                                    val ny = pt.y / size.height
                                    var hitBomb = false
                                    var gained = 0
                                    val updated = latestFruits.map { f ->
                                        if (!f.sliced && hypot(f.x - nx, f.y - ny) < 0.095f) {
                                            if (f.isBomb) hitBomb = true else gained += 10
                                            f.copy(sliced = true)
                                        } else f
                                    }
                                    if (hitBomb) {
                                        running = false
                                        fruits = updated
                                        status = "💥 Sliced a Bomb! Final Score: $score"
                                        store.updateBestScore(GameId.FRUIT_SLICE, score)
                                        store.recordLoss(GameId.FRUIT_SLICE, "Boom! Sliced a Bomb!")
                                    } else if (gained > 0) {
                                        fruits = updated
                                        score += gained
                                        store.playBubblePop()
                                        if (score >= 150 && score - gained < 150) {
                                            store.recordWin(GameId.FRUIT_SLICE, score, "Fruit Blade Master!")
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    // Warm dojo plank lines
                    for (i in 1..5) {
                        val y = size.height * i / 6f
                        drawLine(Color(0xFF451A03).copy(alpha = 0.55f), Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
                    }

                    // Inviting dojo showcase fruits + luminous katana slash arc before Start is tapped
                    if (!running && fruits.isEmpty()) {
                        val cx = size.width / 2f; val cy = size.height * 0.46f
                        val r = size.minDimension * 0.115f
                        // Watermelon
                        drawCircle(Color(0xFF15803D), radius = r * 1.18f, center = Offset(cx, cy))
                        drawCircle(Color(0xFFEF4444), radius = r * 0.94f, center = Offset(cx, cy))
                        drawCircle(Color(0xFF1F2937), radius = r * 0.10f, center = Offset(cx - r * 0.3f, cy - r * 0.2f))
                        drawCircle(Color(0xFF1F2937), radius = r * 0.10f, center = Offset(cx + r * 0.28f, cy + r * 0.25f))
                        // Orange & Lime flanking
                        drawCircle(Color(0xFFF97316), radius = r * 0.84f, center = Offset(cx - r * 1.75f, cy + r * 1.1f))
                        drawCircle(Color(0xFFFDBA74), radius = r * 0.24f, center = Offset(cx - r * 1.95f, cy + r * 0.9f))
                        drawCircle(Color(0xFF22C55E), radius = r * 0.78f, center = Offset(cx + r * 1.75f, cy - r * 0.95f))
                        drawCircle(Color(0xFFBBF7D0), radius = r * 0.22f, center = Offset(cx + r * 1.55f, cy - r * 1.12f))
                        // Luminous diagonal katana trail
                        drawLine(VaultPalette.Sky.copy(alpha = 0.42f), Offset(cx - r * 2.2f, cy + r * 1.8f), Offset(cx + r * 2.2f, cy - r * 1.7f), strokeWidth = 14f, cap = StrokeCap.Round)
                        drawLine(Color.White.copy(alpha = 0.92f), Offset(cx - r * 2.2f, cy + r * 1.8f), Offset(cx + r * 2.2f, cy - r * 1.7f), strokeWidth = 4.5f, cap = StrokeCap.Round)
                    }

                    // Fruits & Bombs
                    fruits.forEach { f ->
                        val cx = f.x * size.width; val cy = f.y * size.height
                        val r = size.minDimension * 0.072f
                        if (f.isBomb) {
                            drawCircle(Color(0xFF111827), radius = r, center = Offset(cx, cy))
                            drawCircle(Color(0xFFEF4444), radius = r, center = Offset(cx, cy), style = Stroke(3.5f))
                            drawCircle(VaultPalette.Gold, radius = r * 0.25f, center = Offset(cx, cy - r * 0.9f))
                        } else if (f.sliced) {
                            // Split halves flying apart!
                            drawArc(f.color, 180f, 180f, true, Offset(cx - r * 1.2f, cy - r), Size(r * 2f, r * 2f))
                            drawArc(f.color.copy(alpha = 0.85f), 0f, 180f, true, Offset(cx - r * 0.7f, cy - r * 0.8f), Size(r * 2f, r * 2f))
                        } else {
                            drawCircle(f.color, radius = r, center = Offset(cx, cy))
                            drawCircle(Color.White.copy(alpha = 0.45f), radius = r * 0.28f, center = Offset(cx - r * 0.28f, cy - r * 0.28f))
                            drawCircle(Color(0xFF4ADE80), radius = r * 0.18f, center = Offset(cx, cy - r * 0.9f))
                        }
                    }

                    // Glowing Katana Blade Trail
                    if (bladeTrail.size >= 2) {
                        val path = Path().apply {
                            bladeTrail.forEachIndexed { idx, pt -> if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y) }
                        }
                        drawPath(path, VaultPalette.Sky.copy(alpha = 0.4f), style = Stroke(18f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(path, Color.White, style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }
        }

        Button(
            onClick = { startFruit() },
            modifier = Modifier.fillMaxWidth().height(42.dp), shape = RoundedCornerShape(12.dp)
        ) { Text(if (running) "Restart Dojo" else "⚔ Start Slicing!", fontSize = 13.sp, fontWeight = FontWeight.Black) }
    }
}

// ==================== #56 TANK BATTLE 2P / VS BOT (RICOCHET SHELLS) ====================
private data class TankShell(val x: Float, val y: Float, val vx: Float, val vy: Float, val owner: Int, val bounces: Int = 0)

@Composable
fun TankBattle2PGame(state: TopGamesUiState, store: TopGamesStore) {
    var vsBot by remember { mutableStateOf(true) }
    var p1Hp by remember { mutableStateOf(5) }
    var p2Hp by remember { mutableStateOf(5) }
    var p1X by remember { mutableStateOf(0.5f) }
    var p1Angle by remember { mutableStateOf(-90f) }
    var p2X by remember { mutableStateOf(0.5f) }
    var p2Angle by remember { mutableStateOf(90f) }
    var shells by remember { mutableStateOf<List<TankShell>>(emptyList()) }
    var done by remember { mutableStateOf(false) }

    fun fire(owner: Int) {
        if (done) return
        val x = if (owner == 1) p1X else p2X
        val y = if (owner == 1) 0.84f else 0.16f
        val rad = (if (owner == 1) p1Angle else p2Angle) * PI / 180.0
        val spd = 0.025f
        shells = (shells + TankShell(x + cos(rad).toFloat() * 0.06f, y + sin(rad).toFloat() * 0.06f, cos(rad).toFloat() * spd, sin(rad).toFloat() * spd, owner)).takeLast(10)
        store.playClack()
    }

    fun resetTanks(bot: Boolean = vsBot) {
        vsBot = bot; p1Hp = 5; p2Hp = 5; p1X = 0.5f; p2X = 0.5f; p1Angle = -90f; p2Angle = 90f; shells = emptyList(); done = false
        store.clearOutcome()
    }

    LaunchedEffect(done, vsBot) {
        var tick = 0
        while (!done) {
            delay(18L)
            tick++
            if (vsBot) {
                p2X = (0.5f + sin(tick * 0.032f) * 0.34f).coerceIn(0.12f, 0.88f)
                p2Angle = (atan2((0.84f - 0.16f).toDouble(), (p1X - p2X).toDouble()) * 180.0 / PI).toFloat()
                if (tick % 58 == 0) fire(2)
            }
            val nextShells = mutableListOf<TankShell>()
            shells.forEach { sh ->
                var nx = sh.x + sh.vx
                var ny = sh.y + sh.vy
                var nvx = sh.vx; var nvy = sh.vy; var nb = sh.bounces
                if (nx < 0.04f || nx > 0.96f) { nvx = -nvx; nb++; store.playTap() }
                if (ny < 0.04f || ny > 0.96f) { nvy = -nvy; nb++ }
                // Center bunker obstacle bounce
                if (nx in 0.32f..0.68f && ny in 0.45f..0.55f) { nvy = -nvy; nb++; store.playTap() }

                val hitP1 = sh.owner == 2 && hypot(nx - p1X, ny - 0.86f) < 0.075f
                val hitP2 = sh.owner == 1 && hypot(nx - p2X, ny - 0.14f) < 0.075f
                when {
                    hitP1 -> {
                        p1Hp = (p1Hp - 1).coerceAtLeast(0)
                        store.playError()
                        if (p1Hp == 0) {
                            done = true
                            if (vsBot) store.recordLoss(GameId.TANK_BATTLE_2P, "AI Tank Destroyed You!")
                            else store.recordWin(GameId.TANK_BATTLE_2P, 240, "Red Tank (P2) Wins!")
                        }
                    }
                    hitP2 -> {
                        p2Hp = (p2Hp - 1).coerceAtLeast(0)
                        store.playGood()
                        if (p2Hp == 0) {
                            done = true
                            store.recordWin(GameId.TANK_BATTLE_2P, 260, if (vsBot) "Tank Battle Victory!" else "Emerald Tank (P1) Wins!")
                        }
                    }
                    nb <= 2 -> nextShells += sh.copy(x = nx, y = ny, vx = nvx, vy = nvy, bounces = nb)
                }
            }
            shells = nextShells
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { resetTanks(true) }, shape = CircleShape, color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("vs AI Tank", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false) }
            }
            Surface(onClick = { resetTanks(false) }, shape = CircleShape, color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("2P Split-Screen", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false) }
            }
        }
        VaultStatBar(listOf("Green HP" to "🛡".repeat(p1Hp).ifEmpty { "0" }, "Red HP" to "🛡".repeat(p2Hp).ifEmpty { "0" }, "Ricochet" to "2x Wall"))

        if (!vsBot) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { p2X = (p2X - 0.1f).coerceAtLeast(0.12f); p2Angle = (p2Angle + 15f).coerceAtMost(145f) }, modifier = Modifier.weight(1f).height(36.dp), contentPadding = PaddingValues(0.dp)) { Text("◀ P2", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                Button(onClick = { fire(2) }, modifier = Modifier.weight(1.3f).height(36.dp), colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Coral), contentPadding = PaddingValues(0.dp)) { Text("🔥 P2 Fire", fontSize = 11.5.sp, fontWeight = FontWeight.Black) }
                OutlinedButton(onClick = { p2X = (p2X + 0.1f).coerceAtMost(0.88f); p2Angle = (p2Angle - 15f).coerceAtLeast(35f) }, modifier = Modifier.weight(1f).height(36.dp), contentPadding = PaddingValues(0.dp)) { Text("P2 ▶", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF1E293B),
                border = BorderStroke(2.dp, Color(0xFF475569))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val nx = (change.position.x / size.width).coerceIn(0.12f, 0.88f)
                                val ny = change.position.y / size.height
                                if (ny >= 0.5f) {
                                    p1X = nx
                                    p1Angle = (-90f + (nx - 0.5f) * -65f).coerceIn(-140f, -40f)
                                } else if (!vsBot) {
                                    p2X = nx
                                    p2Angle = (90f + (nx - 0.5f) * 65f).coerceIn(40f, 140f)
                                }
                            }
                        }
                ) {
                    val w = size.width; val h = size.height
                    // Center concrete barrier
                    drawRoundRect(Color(0xFF64748B), Offset(w * 0.32f, h * 0.46f), Size(w * 0.36f, h * 0.08f), CornerRadius(8f, 8f))
                    // Draw Tanks
                    fun drawTank(x: Float, y: Float, angleDeg: Float, col: Color) {
                        val cx = x * w; val cy = y * h
                        drawRoundRect(col.copy(alpha = 0.85f), Offset(cx - 24f, cy - 18f), Size(48f, 36f), CornerRadius(9f, 9f))
                        drawCircle(col, radius = 14f, center = Offset(cx, cy))
                        val rad = angleDeg * PI / 180.0
                        drawLine(Color.White, Offset(cx, cy), Offset(cx + cos(rad).toFloat() * 30f, cy + sin(rad).toFloat() * 30f), strokeWidth = 6f, cap = StrokeCap.Round)
                    }
                    drawTank(p2X, 0.14f, p2Angle, VaultPalette.Coral)
                    drawTank(p1X, 0.86f, p1Angle, VaultPalette.Emerald)
                    // Draw ricochet shells
                    shells.forEach { sh ->
                        drawCircle(if (sh.owner == 1) VaultPalette.Gold else Color(0xFFFCA5A5), radius = 7f, center = Offset(sh.x * w, sh.y * h))
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { p1X = (p1X - 0.1f).coerceAtLeast(0.12f); p1Angle = (p1Angle - 15f).coerceAtLeast(-145f) }, modifier = Modifier.weight(1f).height(42.dp), contentPadding = PaddingValues(0.dp)) { Text("◀ Left", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Button(onClick = { fire(1) }, modifier = Modifier.weight(1.4f).height(42.dp), colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Emerald), contentPadding = PaddingValues(0.dp)) { Text("🔥 Fire Shell", fontSize = 12.5.sp, fontWeight = FontWeight.Black) }
            OutlinedButton(onClick = { p1X = (p1X + 0.1f).coerceAtMost(0.88f); p1Angle = (p1Angle + 15f).coerceAtMost(-35f) }, modifier = Modifier.weight(1f).height(42.dp), contentPadding = PaddingValues(0.dp)) { Text("Right ▶", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #57 SUMO RING DUEL (2P / VS BOT BUMPER PUSH) ====================
@Composable
fun SumoRingPushGame(state: TopGamesUiState, store: TopGamesStore) {
    var vsBot by remember { mutableStateOf(true) }
    var p1Y by remember { mutableStateOf(0.64f) }
    var p2Y by remember { mutableStateOf(0.36f) }
    var p1Wins by remember { mutableStateOf(0) }
    var p2Wins by remember { mutableStateOf(0) }
    var shockwave by remember { mutableStateOf(0f) }
    var done by remember { mutableStateOf(false) }

    fun pushSumo(player: Int) {
        if (done) return
        if (player == 1) {
            p1Y -= 0.048f
            if (abs(p1Y - p2Y) < 0.18f) { p2Y -= 0.052f; shockwave = 1f; store.playClack() }
            else store.playTap()
        } else {
            p2Y += 0.048f
            if (abs(p1Y - p2Y) < 0.18f) { p1Y += 0.052f; shockwave = 1f; store.playClack() }
            else store.playTap()
        }
        if (p2Y < 0.14f) {
            p1Wins++; p1Y = 0.64f; p2Y = 0.36f; store.playGood()
            if (p1Wins >= 3) { done = true; store.recordWin(GameId.SUMO_RING_2P, 220, if (vsBot) "Grand Sumo Yokozuna!" else "Blue (P1) Wins Sumo!") }
        } else if (p1Y > 0.86f) {
            p2Wins++; p1Y = 0.64f; p2Y = 0.36f; store.playError()
            if (p2Wins >= 3) {
                done = true
                if (vsBot) store.recordLoss(GameId.SUMO_RING_2P, "AI Sumo Pushed You Out!")
                else store.recordWin(GameId.SUMO_RING_2P, 220, "Red (P2) Wins Sumo!")
            }
        }
    }

    LaunchedEffect(vsBot, done) {
        while (!done) {
            delay(50L)
            if (shockwave > 0f) shockwave = (shockwave - 0.15f).coerceAtLeast(0f)
            if (vsBot && Random.nextInt(100) < 26) pushSumo(2)
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 500.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { vsBot = true; p1Wins = 0; p2Wins = 0; p1Y = 0.64f; p2Y = 0.36f; done = false; store.clearOutcome() }, shape = CircleShape, color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("vs AI Sumo", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface) }
            }
            Surface(onClick = { vsBot = false; p1Wins = 0; p2Wins = 0; p1Y = 0.64f; p2Y = 0.36f; done = false; store.clearOutcome() }, shape = CircleShape, color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(34.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("2P Split-Screen", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface) }
            }
        }
        VaultStatBar(listOf("Blue (P1)" to "$p1Wins / 3", "Red (${if (vsBot) "Bot" else "P2"})" to "$p2Wins / 3"))

        if (!vsBot) {
            Button(onClick = { pushSumo(2) }, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Coral)) {
                Text("🔴 P2 TAP FAST TO PUSH!", fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 330.dp)
            Canvas(Modifier.size(side)) {
                val cx = size.width / 2f; val cy = size.height / 2f; val ringR = size.minDimension * 0.44f
                // Sand Dohyo Ring
                drawCircle(Color(0xFFE7CA94), radius = ringR, center = Offset(cx, cy))
                drawCircle(Color(0xFF92400E), radius = ringR, center = Offset(cx, cy), style = Stroke(8f))
                if (shockwave > 0f) {
                    drawCircle(VaultPalette.Gold.copy(alpha = shockwave * 0.7f), radius = ringR * (0.25f + (1f - shockwave) * 0.45f), center = Offset(cx, (p1Y + p2Y) * 0.5f * size.height), style = Stroke(6f))
                }
                // Sumo Wrestlers
                drawCircle(VaultPalette.Coral, radius = ringR * 0.22f, center = Offset(cx, p2Y * size.height))
                drawCircle(Color.White, radius = ringR * 0.22f, center = Offset(cx, p2Y * size.height), style = Stroke(3.5f))
                drawCircle(VaultPalette.Sky, radius = ringR * 0.22f, center = Offset(cx, p1Y * size.height))
                drawCircle(Color.White, radius = ringR * 0.22f, center = Offset(cx, p1Y * size.height), style = Stroke(3.5f))
            }
        }

        Button(
            onClick = { if (done) { p1Wins = 0; p2Wins = 0; p1Y = 0.64f; p2Y = 0.36f; done = false; store.clearOutcome() } else pushSumo(1) },
            modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Sky)
        ) { Text(if (done) "Rematch Sumo!" else "🔵 TAP FAST TO PUSH!", fontSize = 15.sp, fontWeight = FontWeight.Black) }
    }
}

// ==================== #58 PENALTY KICK STRIKER (SWIPE CURVE + ANIMATED STRIKER LEG + DIVING KEEPER) ====================
@Composable
fun PenaltyKickGame(state: TopGamesUiState, store: TopGamesStore) {
    var kickNum by remember { mutableStateOf(1) }
    var goals by remember { mutableStateOf(0) }
    var ballX by remember { mutableStateOf(0.50f) }
    var ballY by remember { mutableStateOf(0.80f) }
    var ballSpin by remember { mutableStateOf(0f) }
    var keeperX by remember { mutableStateOf(0.50f) }
    var keeperTilt by remember { mutableStateOf(0f) }
    var targetX by remember { mutableStateOf(0.50f) }
    var targetY by remember { mutableStateOf(0.24f) }
    var curveAmount by remember { mutableStateOf(0f) }
    var keeperDive by remember { mutableStateOf(0.50f) }
    var kicking by remember { mutableStateOf(false) }
    var legSwing by remember { mutableStateOf(0f) } // -1f windup -> +1.2f follow-through kick
    var swipePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var done by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("Swipe UP & curve from the ball — watch your striker kick!") }

    LaunchedEffect(kicking) {
        if (!kicking) return@LaunchedEffect
        // Phase 1: Striker backswing -> rapid leg strike into ball!
        for (w in 1..6) {
            legSwing = -w / 6f
            delay(18L)
        }
        for (s in 1..5) {
            legSwing = -1f + s * 0.44f
            delay(16L)
        }
        store.playClack()

        // Phase 2: Ball flight with realistic Magnus curve & diving goalkeeper
        val steps = 24
        val sx = 0.50f; val sy = 0.80f
        val kStart = keeperX
        for (i in 1..steps) {
            delay(16L)
            val t = i.toFloat() / steps
            val bend = sin(t * PI).toFloat() * curveAmount
            ballX = (sx + (targetX - sx) * t + bend).coerceIn(0.06f, 0.94f)
            ballY = sy + (targetY - sy) * t - sin(t * PI).toFloat() * 0.085f
            ballSpin += 18f + abs(curveAmount) * 40f
            keeperX = kStart + (keeperDive - kStart) * t
            keeperTilt = ((keeperDive - 0.5f) * 145f * t).coerceIn(-68f, 68f)
            if (i > 6) legSwing *= 0.86f
        }
        val onTarget = targetX in 0.16f..0.84f && targetY in 0.14f..0.38f
        val saved = abs(targetX - keeperDive) < 0.125f
        if (onTarget && !saved) {
            goals++; msg = "GOOOAL! Unstoppable curled strike into the corner!"
            store.playGood()
        } else if (saved) {
            msg = "Keeper dove full-stretch and parried it!"
            store.playError()
        } else {
            msg = "Just wide of the post — adjust your curve!"
            store.playError()
        }
        delay(680L)
        if (kickNum >= 5) {
            done = true
            if (goals >= 3) store.recordWin(GameId.PENALTY_KICK, goals * 65, "Shootout Winner ($goals/5)!")
            else store.recordLoss(GameId.PENALTY_KICK, "Keeper Won Shootout ($goals/5)!")
        } else {
            kickNum++; ballX = 0.50f; ballY = 0.80f; keeperX = 0.50f; keeperTilt = 0f; legSwing = 0f; curveAmount = 0f
        }
        kicking = false
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Kick" to "$kickNum / 5", "Goals" to "$goals", "Target" to "3+ to Win"))
        Text(msg, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = VaultPalette.Gold, textAlign = TextAlign.Center, maxLines = 1)

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val latestKick by rememberUpdatedState(kicking)
            val latestDone by rememberUpdatedState(done)
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF14532D),
                border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
                shadowElevation = 8.dp
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            val pts = mutableListOf<Offset>()
                            detectDragGestures(
                                onDragStart = {
                                    pts.clear()
                                    pts += it
                                    swipePoints = pts.toList()
                                },
                                onDrag = { ch, _ ->
                                    ch.consume()
                                    pts += ch.position
                                    swipePoints = pts.takeLast(18)
                                },
                                onDragEnd = {
                                    val captured = pts.toList()
                                    swipePoints = emptyList()
                                    if (latestKick || latestDone || captured.size < 2) return@detectDragGestures
                                    val s = captured.first(); val e = captured.last()
                                    val mid = captured[captured.size / 2]
                                    val dx = (e.x - s.x) / size.width
                                    val dy = (e.y - s.y) / size.height
                                    // Compute curve from mid-point deviation off straight swipe line
                                    val straightMidX = (s.x + e.x) * 0.5f
                                    val bend = ((mid.x - straightMidX) / size.width * 1.3f).coerceIn(-0.14f, 0.14f)
                                    if (dy < -0.04f) {
                                        targetX = (0.50f + dx * 1.48f).coerceIn(0.11f, 0.89f)
                                        targetY = (0.35f + dy * 0.42f).coerceIn(0.16f, 0.36f)
                                        curveAmount = bend
                                        val rng = Random(currentEpochMillis().toInt() + kickNum * 19)
                                        keeperDive = listOf(0.24f, 0.50f, 0.76f)[rng.nextInt(3)]
                                        kicking = true
                                    }
                                },
                                onDragCancel = { swipePoints = emptyList() }
                            )
                        }
                ) {
                    val w = size.width; val h = size.height
                    // Stadium night sky + floodlight glow
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF070B14), Color(0xFF141E30))), Offset.Zero, Size(w, h * 0.38f))
                    drawCircle(VaultPalette.Gold.copy(alpha = 0.22f), radius = w * 0.28f, center = Offset(w * 0.16f, h * 0.06f))
                    drawCircle(VaultPalette.Gold.copy(alpha = 0.22f), radius = w * 0.28f, center = Offset(w * 0.84f, h * 0.06f))

                    // Mowed pitch stripes
                    for (s in 0..5) {
                        val sy = h * (0.38f + s * 0.105f)
                        drawRect(if (s % 2 == 0) Color(0xFF166534) else Color(0xFF14532D), Offset(0f, sy), Size(w, h * 0.11f))
                    }

                    // Goal net mesh & crisp aluminum frame
                    val gx = w * 0.14f; val gy = h * 0.14f; val gw = w * 0.72f; val gh = h * 0.24f
                    drawRect(Color.White.copy(alpha = 0.10f), Offset(gx, gy), Size(gw, gh))
                    for (nx in 1..11) {
                        val lx = gx + gw * nx / 12f
                        drawLine(Color.White.copy(alpha = 0.22f), Offset(lx, gy), Offset(lx, gy + gh), 1.2f)
                    }
                    for (ny in 1..4) {
                        val ly = gy + gh * ny / 5f
                        drawLine(Color.White.copy(alpha = 0.22f), Offset(gx, ly), Offset(gx + gw, ly), 1.2f)
                    }
                    drawRect(Color(0xFFF8FAFC), Offset(gx, gy), Size(gw, gh), style = Stroke(6.5f))

                    // Penalty box & spot
                    drawRect(Color.White.copy(alpha = 0.45f), Offset(w * 0.10f, h * 0.38f), Size(w * 0.80f, h * 0.44f), style = Stroke(3f))
                    drawCircle(Color.White.copy(alpha = 0.75f), radius = 4.5f, center = Offset(w * 0.50f, h * 0.80f))

                    // Animated Diving Goalkeeper with Gloves
                    val kx = keeperX * w; val ky = h * 0.32f
                    val diveRad = keeperTilt * PI.toFloat() / 180f
                    val armDx = cos(diveRad) * 38f; val armDy = sin(diveRad) * 26f
                    drawOval(Color.Black.copy(alpha = 0.35f), Offset(kx - 28f, h * 0.365f), Size(56f, 12f))
                    // Jersey & gloves
                    drawLine(Color(0xFFF5B041), Offset(kx - armDx, ky - 6f - armDy), Offset(kx + armDx, ky - 6f + armDy), strokeWidth = 10f, cap = StrokeCap.Round)
                    drawCircle(Color.White, radius = 8f, center = Offset(kx - armDx, ky - 6f - armDy))
                    drawCircle(Color.White, radius = 8f, center = Offset(kx + armDx, ky - 6f + armDy))
                    drawRoundRect(Color(0xFFF59E0B), Offset(kx - 18f, ky - 20f), Size(36f, 38f), CornerRadius(10f, 10f))
                    drawCircle(Color(0xFFFDE68A), radius = 12f, center = Offset(kx, ky - 30f))

                    // Glowing finger swipe curve trail preview
                    if (swipePoints.size >= 2) {
                        val sp = Path().apply {
                            moveTo(swipePoints.first().x, swipePoints.first().y)
                            swipePoints.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        drawPath(sp, VaultPalette.Gold.copy(alpha = 0.45f), style = Stroke(14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(sp, Color.White, style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }

                    // 3D Paneled Soccer Ball with Depth Shadow
                    val br = (12f + ballY * 22f)
                    val bp = Offset(ballX * w, ballY * h)
                    drawOval(Color.Black.copy(alpha = 0.38f), Offset(bp.x - br * 0.85f, bp.y + br * 0.72f), Size(br * 1.7f, br * 0.48f))
                    drawCircle(
                        Brush.radialGradient(listOf(Color.White, Color(0xFFE2E8F0), Color(0xFF94A3B8)), center = Offset(bp.x - br * 0.3f, bp.y - br * 0.3f), radius = br * 1.3f),
                        radius = br, center = bp
                    )
                    val pentRad = ballSpin * PI.toFloat() / 180f
                    drawCircle(Color(0xFF111827), radius = br * 0.34f, center = bp)
                    for (k in 0..4) {
                        val a = pentRad + k * 2f * PI.toFloat() / 5f
                        drawCircle(Color(0xFF1E293B), radius = br * 0.18f, center = Offset(bp.x + cos(a) * br * 0.76f, bp.y + sin(a) * br * 0.76f))
                    }
                    drawCircle(Color(0xFF0F172A), radius = br, center = bp, style = Stroke(1.8f))

                    // Animated Striker Behind Penalty Spot with Swinging Kicking Leg!
                    val stX = w * 0.34f; val stY = h * 0.88f
                    drawOval(Color.Black.copy(alpha = 0.34f), Offset(stX - 24f, stY + 20f), Size(48f, 12f))
                    // Planted left leg
                    drawLine(Color(0xFF0F172A), Offset(stX - 8f, stY - 8f), Offset(stX - 10f, stY + 22f), strokeWidth = 10f, cap = StrokeCap.Round)
                    drawCircle(Color(0xFFF5B041), radius = 6.5f, center = Offset(stX - 10f, stY + 24f))
                    // Dynamic swinging right kicking leg + boot!
                    val kickFootX = stX + 10f + legSwing * 44f
                    val kickFootY = stY + 20f - abs(legSwing) * 18f - (if (legSwing > 0f) legSwing * 14f else 0f)
                    drawLine(Color(0xFF1E293B), Offset(stX + 6f, stY - 8f), Offset(kickFootX, kickFootY), strokeWidth = 11f, cap = StrokeCap.Round)
                    drawRoundRect(Color(0xFFEF4444), Offset(kickFootX - 8f, kickFootY - 6f), Size(20f, 11f), CornerRadius(5f, 5f))
                    // Striker Jersey Torso & Head
                    drawRoundRect(Color(0xFF2563EB), Offset(stX - 16f, stY - 46f), Size(32f, 40f), CornerRadius(10f, 10f))
                    drawCircle(Color(0xFFFDE68A), radius = 11f, center = Offset(stX, stY - 56f))
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (!kicking && !done) {
                        val rng = Random(currentEpochMillis().toInt() + kickNum * 31)
                        targetX = listOf(0.24f, 0.76f, 0.32f, 0.68f)[rng.nextInt(4)]
                        targetY = 0.21f
                        curveAmount = if (targetX < 0.5f) -0.08f else 0.08f
                        keeperDive = listOf(0.24f, 0.50f, 0.76f)[rng.nextInt(3)]
                        kicking = true
                    }
                },
                enabled = !kicking && !done,
                modifier = Modifier.weight(1.2f).height(40.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14))
            ) { Text("Curled Strike", fontSize = 12.sp, fontWeight = FontWeight.Black) }
            OutlinedButton(
                onClick = { kickNum = 1; goals = 0; ballX = 0.50f; ballY = 0.80f; keeperX = 0.50f; keeperTilt = 0f; legSwing = 0f; done = false; kicking = false; msg = "Swipe UP & curve from the ball!"; store.clearOutcome() },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text("New Shootout", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #59 CARROM BOARD FLICK (1P SOLO • vs AI • 2P PASS • 4P CLUB) ====================
private data class CarromDisc(val id: Int, val x: Float, val y: Float, val vx: Float, val vy: Float, val color: Color, val isQueen: Boolean = false, val pocketed: Boolean = false)

@Composable
fun CarromFlickGame(state: TopGamesUiState, store: TopGamesStore) {
    val currentLevel = remember(state.gameSessionKey) { store.statsFor(GameId.CARROM_FLICK).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(currentLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(currentLevel, gameNumber = 59) }

    // 4 Carrom Seats around the board: 0=South (Bottom), 1=West (Left), 2=North (Top), 3=East (Right)
    val seatNames = remember { listOf("South", "West", "North", "East") }
    val seatColors = remember { listOf(VaultPalette.Gold, Color(0xFF38BDF8), Color(0xFFF43F5E), Color(0xFF10B981)) }

    // Mode: 0 = 1P Solo, 1 = vs AI (2P), 2 = 2P Pass, 3 = 4P Club
    var mode by remember(state.gameSessionKey) { mutableStateOf(3) } // Default to showcase 4P Club (You vs 3 AI)!
    var fourPlayerPass by remember(state.gameSessionKey) { mutableStateOf(false) } // false = You vs 3 AI, true = 4P Pass & Play

    val activeSeats = remember(mode) {
        when (mode) {
            0 -> listOf(0)
            1, 2 -> listOf(0, 2)
            else -> listOf(0, 1, 2, 3)
        }
    }

    fun strikerHomeCoords(seat: Int, pos: Float): Pair<Float, Float> {
        val p = pos.coerceIn(0.22f, 0.78f)
        return when (seat) {
            0 -> p to 0.80f   // South (Bottom)
            1 -> 0.20f to p   // West (Left)
            2 -> p to 0.20f   // North (Top)
            else -> 0.80f to p // East (Right)
        }
    }

    fun defaultAimVec(seat: Int): Pair<Float, Float> = when (seat) {
        0 -> 0f to -1f
        1 -> 1f to 0f
        2 -> 0f to 1f
        else -> -1f to 0f
    }

    fun isAiSeat(seat: Int): Boolean = when (mode) {
        1 -> seat != 0
        3 -> !fourPlayerPass && seat != 0
        else -> false
    }

    fun seatShortLabel(seat: Int): String = when (mode) {
        0 -> "You"
        1 -> if (seat == 0) "You" else "AI"
        2 -> if (seat == 0) "P1" else "P2"
        else -> if (!fourPlayerPass) (if (seat == 0) "You" else "${seatNames[seat].take(1)} AI") else "P${seat + 1}"
    }

    fun initCarrom(lv: Int = currentLevel, startSeat: Int = 0): List<CarromDisc> {
        val (sx, sy) = strikerHomeCoords(startSeat, 0.5f)
        val list = mutableListOf(
            CarromDisc(0, sx, sy, 0f, 0f, seatColors[startSeat]), // Seat-Colored Acrylic Striker
            CarromDisc(1, 0.5f, 0.50f, 0f, 0f, Color(0xFFDC2626), isQueen = true) // Red Queen (+3)
        )
        val innerCount = 6
        for (i in 0 until innerCount) {
            val ang = i * 60.0 * PI / 180.0
            list += CarromDisc(i + 2, 0.5f + cos(ang).toFloat() * 0.082f, 0.5f + sin(ang).toFloat() * 0.082f, 0f, 0f, if (i % 2 == 0) Color(0xFFFFFBEB) else Color(0xFF1E293B))
        }
        // Higher levels add outer championship coin rings (11 coins on Lv.2+, 13 coins on Lv.4+)
        if (lv >= 2) {
            val outerCount = if (lv >= 4) 6 else 4
            for (k in 0 until outerCount) {
                val ang = (k * (360.0 / outerCount) + 30.0) * PI / 180.0
                list += CarromDisc(
                    8 + k,
                    0.5f + cos(ang).toFloat() * 0.162f,
                    0.5f + sin(ang).toFloat() * 0.162f,
                    0f, 0f,
                    if (k % 2 == 0) Color(0xFF1E293B) else Color(0xFFFFFBEB)
                )
            }
        }
        return list
    }

    var discs by remember(state.gameSessionKey) { mutableStateOf(initCarrom(currentLevel, 0)) }
    val totalCoins = remember(state.gameSessionKey) { discs.size - 1 }
    var turnIdx by remember(state.gameSessionKey) { mutableStateOf(0) }
    val activeSeat = activeSeats[turnIdx % activeSeats.size]
    val aiTurn = isAiSeat(activeSeat)

    var seatScores by remember(state.gameSessionKey) { mutableStateOf(listOf(0, 0, 0, 0)) }
    var strikerPos by remember(state.gameSessionKey) { mutableStateOf(0.5f) }
    var shots by remember(state.gameSessionKey) { mutableStateOf(0) }
    var won by remember(state.gameSessionKey) { mutableStateOf(false) }
    var statusText by remember(state.gameSessionKey) { mutableStateOf("4P Club • Drag back from striker to flick!") }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragCur by remember { mutableStateOf<Offset?>(null) }
    var aiAimTarget by remember(state.gameSessionKey) { mutableStateOf<Pair<Float, Float>?>(null) }

    val pockets = remember { listOf(0.056f to 0.056f, 0.944f to 0.056f, 0.056f to 0.944f, 0.944f to 0.944f) }
    val moving = remember(discs) { discs.any { !it.pocketed && hypot(it.vx, it.vy) > 0.0006f } }

    fun resetCarromMatch(newMode: Int = mode, newPass: Boolean = fourPlayerPass) {
        mode = newMode
        fourPlayerPass = newPass
        turnIdx = 0
        strikerPos = 0.5f
        seatScores = listOf(0, 0, 0, 0)
        shots = 0
        won = false
        aiAimTarget = null
        dragStart = null; dragCur = null
        discs = initCarrom(currentLevel, 0)
        statusText = when (newMode) {
            0 -> "Solo Lv.$currentLevel • Pocket all coins & Red Queen (+3)!"
            1 -> "1v1 vs AI • Your turn on South baseline!"
            2 -> "2P Pass & Play • P1 South vs P2 North!"
            else -> if (newPass) "4P Pass & Play • South → West → North → East!" else "4P Club (vs 3 AI) • Your turn on South rail!"
        }
        store.clearOutcome()
        store.playTap()
    }

    // Physics simulation + authentic Carrom turn / Queen / bonus-shot resolution
    LaunchedEffect(moving, won) {
        if (!moving || won) return@LaunchedEffect
        val rad = 0.036f
        val pocketCaptureR = (0.068f * levelProfile.pocketForgiveness).coerceIn(0.056f, 0.076f)
        val shooterSeat = activeSeats[turnIdx % activeSeats.size]
        var pocketedThisTurn = 0
        var pointsThisTurn = 0
        var fouledThisTurn = false

        while (discs.any { !it.pocketed && hypot(it.vx, it.vy) > 0.0006f } && !won) {
            delay(16L)
            val list = discs.toMutableList()
            for (i in list.indices) {
                val d = list[i]; if (d.pocketed) continue
                var nx = d.x + d.vx; var ny = d.y + d.vy
                var nvx = d.vx * 0.972f; var nvy = d.vy * 0.972f
                if (hypot(nvx, nvy) < 0.0005f) { nvx = 0f; nvy = 0f }
                if (pockets.any { (px, py) -> hypot(nx - px, ny - py) < pocketCaptureR }) {
                    if (d.id == 0) {
                        val (rx, ry) = strikerHomeCoords(shooterSeat, 0.5f)
                        nx = rx; ny = ry; nvx = 0f; nvy = 0f
                        fouledThisTurn = true
                        store.playError()
                    } else {
                        list[i] = d.copy(pocketed = true, vx = 0f, vy = 0f)
                        pocketedThisTurn++
                        pointsThisTurn += if (d.isQueen) 3 else 1
                        store.playPocketDrop()
                        continue
                    }
                }
                if (nx < 0.07f) { nx = 0.07f; nvx = abs(nvx) * 0.86f; store.playCushionThud() }
                if (nx > 0.93f) { nx = 0.93f; nvx = -abs(nvx) * 0.86f; store.playCushionThud() }
                if (ny < 0.07f) { ny = 0.07f; nvy = abs(nvy) * 0.86f; store.playCushionThud() }
                if (ny > 0.93f) { ny = 0.93f; nvy = -abs(nvy) * 0.86f; store.playCushionThud() }
                list[i] = d.copy(x = nx, y = ny, vx = nvx, vy = nvy)
            }
            for (i in 0 until list.size) for (j in i + 1 until list.size) {
                val a = list[i]; val b = list[j]
                if (a.pocketed || b.pocketed) continue
                val dx = b.x - a.x; val dy = b.y - a.y; val dist = hypot(dx, dy)
                if (dist < rad * 2f && dist > 0.0001f) {
                    val nx = dx / dist; val ny = dy / dist
                    val ov = (rad * 2f - dist) * 0.52f
                    val va = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny
                    var avx = a.vx; var avy = a.vy; var bvx = b.vx; var bvy = b.vy
                    if (va < 0f) {
                        val imp = va * 0.93f
                        avx += imp * nx; avy += imp * ny; bvx -= imp * nx; bvy -= imp * ny
                        store.playBilliardClack((abs(va) * 24.0).coerceIn(0.45, 0.95))
                    }
                    list[i] = a.copy(x = a.x - nx * ov, y = a.y - ny * ov, vx = avx, vy = avy)
                    list[j] = b.copy(x = b.x + nx * ov, y = b.y + ny * ov, vx = bvx, vy = bvy)
                }
            }
            discs = list
        }

        // Update scoreboard for the shooter
        val updatedScores = seatScores.toMutableList()
        if (pointsThisTurn > 0) updatedScores[shooterSeat] = updatedScores[shooterSeat] + pointsThisTurn
        if (fouledThisTurn) updatedScores[shooterSeat] = (updatedScores[shooterSeat] - 1).coerceAtLeast(0)
        seatScores = updatedScores

        // Check board cleared!
        if (discs.drop(1).all { it.pocketed } && !won) {
            won = true
            val bestSeat = activeSeats.maxByOrNull { updatedScores[it] } ?: 0
            val bestScore = updatedScores[bestSeat]
            val userWon = mode == 0 || mode == 2 || (mode == 3 && fourPlayerPass) || updatedScores[0] >= bestScore
            val rewardScore = (((360 + updatedScores[0] * 35 - shots * 6).coerceAtLeast(160)) * levelProfile.rewardMultiplier).roundToInt()
            if (userWon) {
                val winTitle = when {
                    mode == 0 -> "Carrom Lv.$currentLevel (${levelProfile.tier.label}) Cleared!"
                    mode == 2 || (mode == 3 && fourPlayerPass) -> "${seatShortLabel(bestSeat)} (${seatNames[bestSeat]}) Wins Carrom ($bestScore pts)!"
                    else -> "You Won Carrom Lv.$currentLevel (${updatedScores[0]} pts)!"
                }
                statusText = winTitle
                store.recordWin(GameId.CARROM_FLICK, rewardScore, winTitle)
            } else {
                val aiWinMsg = "${seatNames[bestSeat]} AI Won ($bestScore – ${updatedScores[0]})!"
                statusText = aiWinMsg
                store.recordLoss(GameId.CARROM_FLICK, aiWinMsg, "Tap Try Again to reclaim the Carrom table!")
            }
            return@LaunchedEffect
        }

        // Advance turn clockwise unless player scored cleanly without fouling!
        val keepTurn = mode == 0 || (pocketedThisTurn > 0 && !fouledThisTurn)
        if (!keepTurn) {
            turnIdx = (turnIdx + 1) % activeSeats.size
        }
        val nextSeat = activeSeats[turnIdx % activeSeats.size]
        strikerPos = 0.5f
        val (nx, ny) = strikerHomeCoords(nextSeat, 0.5f)
        discs = discs.map { if (it.id == 0) it.copy(x = nx, y = ny, vx = 0f, vy = 0f, color = seatColors[nextSeat]) else it }
        statusText = when {
            fouledThisTurn -> "Striker foul (-1)! ${seatShortLabel(nextSeat)} (${seatNames[nextSeat]}) to shoot."
            pocketedThisTurn > 0 -> "+$pointsThisTurn pts! Bonus shot for ${seatShortLabel(nextSeat)}!"
            else -> "${seatShortLabel(nextSeat)} (${seatNames[nextSeat]} rail) — slide & flick!"
        }
    }

    // Smart Animated AI Striker for North / West / East AI seats!
    LaunchedEffect(activeSeat, moving, won, mode, fourPlayerPass) {
        if (won || moving || !isAiSeat(activeSeat)) return@LaunchedEffect
        statusText = "${seatNames[activeSeat]} AI lining up shot…"
        delay(420L)
        if (won || moving) return@LaunchedEffect

        val remaining = discs.drop(1).filter { !it.pocketed }
        val targetCoin = remaining.firstOrNull { it.isQueen } ?: remaining.minByOrNull { c ->
            pockets.minOf { (px, py) -> hypot(c.x - px, c.y - py) }
        } ?: return@LaunchedEffect

        // Pick smart baseline slider spot aligned toward target coin
        val rng = Random(levelProfile.seed + shots * 41 + activeSeat * 13)
        val idealPos = when (activeSeat) {
            0, 2 -> targetCoin.x.coerceIn(0.24f, 0.76f)
            else -> targetCoin.y.coerceIn(0.24f, 0.76f)
        }
        val jitter = ((rng.nextFloat() - 0.5f) * 0.14f)
        val chosenPos = (idealPos + jitter).coerceIn(0.22f, 0.78f)
        strikerPos = chosenPos
        val (sx, sy) = strikerHomeCoords(activeSeat, chosenPos)
        discs = discs.map { if (it.id == 0) it.copy(x = sx, y = sy, color = seatColors[activeSeat]) else it }

        // Compute aim vector toward coin with slight tier-scaled human-like spread
        val rawDx = targetCoin.x - sx
        val rawDy = targetCoin.y - sy
        val dist = hypot(rawDx, rawDy).coerceAtLeast(0.05f)
        val spreadRad = ((1.0 - levelProfile.aiStrength) * 0.16).toFloat() * (rng.nextFloat() * 2f - 1f)
        val baseAngle = kotlin.math.atan2(rawDy.toDouble(), rawDx.toDouble()).toFloat() + spreadRad
        val power = (0.036f + rng.nextFloat() * 0.016f).coerceIn(0.032f, 0.052f)
        val vx = cos(baseAngle) * power
        val vy = sin(baseAngle) * power

        // Briefly preview AI aim line so player watches the bot aim cleanly
        aiAimTarget = (sx + cos(baseAngle) * 0.28f) to (sy + sin(baseAngle) * 0.28f)
        delay(280L)
        aiAimTarget = null
        if (won) return@LaunchedEffect

        discs = discs.map { if (it.id == 0) it.copy(vx = vx, vy = vy) else it }
        shots++
        store.playBilliardClack(0.76)
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 4 Clean Mode Selector Pills: 1P Solo | vs AI | 2P Pass | 4P Club
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf("1P Solo", "vs AI", "2P Pass", "4P Club").forEachIndexed { idx, lbl ->
                val sel = mode == idx
                Surface(
                    onClick = { resetCarromMatch(idx, fourPlayerPass) },
                    shape = CircleShape,
                    color = if (sel) VaultPalette.Gold else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (sel) VaultPalette.Gold else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.weight(1f).height(31.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            lbl,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = if (sel) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Dynamic Multi-Seat Scoreboard (Shows 1P stats OR 2P scores OR all 4 Seats!)
        VaultStatBar(
            when (mode) {
                0 -> listOf(
                    "Coins" to "${discs.drop(1).count { it.pocketed }}/$totalCoins",
                    "Score" to "${seatScores[0]}",
                    "Shots" to "$shots"
                )
                1, 2 -> listOf(
                    "${seatShortLabel(0)} (S)" to "${seatScores[0]}",
                    "${seatShortLabel(2)} (N)" to "${seatScores[2]}",
                    "Left" to "${discs.drop(1).count { !it.pocketed }}"
                )
                else -> activeSeats.map { s ->
                    seatShortLabel(s) to "${seatScores[s]}"
                }
            }
        )

        // Compact Active Seat Banner (+ 4P AI / 4P Pass 1-tap toggle!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = CircleShape,
                color = Color(0xFF111822).copy(alpha = 0.88f),
                border = BorderStroke(1.2.dp, seatColors[activeSeat].copy(alpha = 0.72f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(seatColors[activeSeat]))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        statusText,
                        fontSize = 10.8.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE2E8F0),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (mode == 3) {
                Surface(
                    onClick = { resetCarromMatch(3, !fourPlayerPass) },
                    shape = CircleShape,
                    color = if (fourPlayerPass) Color(0xFF10B981).copy(alpha = 0.22f) else VaultPalette.Gold.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, if (fourPlayerPass) Color(0xFF10B981) else VaultPalette.Gold),
                    modifier = Modifier.height(28.dp)
                ) {
                    Box(Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (fourPlayerPass) "4P Pass" else "vs 3 AI",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Black,
                            color = if (fourPlayerPass) Color(0xFF34D399) else VaultPalette.Gold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 376.dp)
            val latestMoving by rememberUpdatedState(moving)
            val latestAiTurn by rememberUpdatedState(aiTurn)
            val latestWon by rememberUpdatedState(won)

            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF5C2D0C),
                border = BorderStroke(5.dp, Color(0xFF3E1C06)),
                shadowElevation = 12.dp
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                        .pointerInput(state.gameSessionKey) {
                            detectDragGestures(
                                onDragStart = { if (!latestMoving && !latestWon && !latestAiTurn) { dragStart = it; dragCur = it } },
                                onDrag = { ch, _ -> ch.consume(); if (dragStart != null) dragCur = ch.position },
                                onDragEnd = {
                                    val s = dragStart; val e = dragCur; dragStart = null; dragCur = null
                                    if (s != null && e != null && !latestMoving && !latestWon && !latestAiTurn) {
                                        val dx = (s.x - e.x) / size.width; val dy = (s.y - e.y) / size.height
                                        if (hypot(dx, dy) > 0.02f) {
                                            discs = discs.map { if (it.id == 0) it.copy(vx = dx * 0.11f, vy = dy * 0.11f) else it }
                                            shots++; store.playBilliardClack(0.72)
                                        }
                                    }
                                },
                                onDragCancel = { dragStart = null; dragCur = null }
                            )
                        }
                ) {
                    val w = size.width; val h = size.height
                    // Polished blonde birch/maple playing surface with warm overhead studio light
                    drawRoundRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFF9EBD2), Color(0xFFECD5B0), Color(0xFFD9BC8C)),
                            center = Offset(w * 0.5f, h * 0.45f),
                            radius = maxOf(w, h) * 0.72f
                        ),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                    // Ornate Tournament Carrom Center Rose & Compass Star
                    val center = Offset(w * 0.5f, h * 0.5f)
                    drawCircle(Color(0xFFB91C1C).copy(alpha = 0.45f), radius = w * 0.145f, center = center, style = Stroke(2.5f))
                    drawCircle(Color(0xFF78350F).copy(alpha = 0.35f), radius = w * 0.125f, center = center, style = Stroke(1.5f))
                    drawCircle(Color(0xFFB91C1C).copy(alpha = 0.30f), radius = w * 0.038f, center = center)
                    for (k in 0..7) {
                        val ang = k * (PI / 4.0)
                        drawLine(
                            Color(0xFFB91C1C).copy(alpha = 0.38f),
                            Offset(center.x + (cos(ang) * w * 0.04f).toFloat(), center.y + (sin(ang) * w * 0.04f).toFloat()),
                            Offset(center.x + (cos(ang) * w * 0.12f).toFloat(), center.y + (sin(ang) * w * 0.12f).toFloat()),
                            strokeWidth = 2f
                        )
                    }
                    // 4 Diagonal Pocket Arrows
                    listOf(0.18f to 0.18f, 0.82f to 0.18f, 0.18f to 0.82f, 0.82f to 0.82f).forEach { (ax, ay) ->
                        drawLine(Color(0xFF451A03).copy(alpha = 0.55f), Offset(w * 0.5f + (ax - 0.5f) * w * 0.44f, h * 0.5f + (ay - 0.5f) * h * 0.44f), Offset(ax * w, ay * h), strokeWidth = 2f)
                    }

                    // ALL 4 AUTHENTIC TOURNAMENT CARROM BASELINES (South, North, West, East) + Active Rail Glow!
                    // South (Seat 0) & North (Seat 2) Horizontal Baselines
                    listOf(0 to 0.80f, 2 to 0.20f).forEach { (seat, by) ->
                        val isActive = seat == activeSeat
                        if (isActive) {
                            drawRoundRect(
                                color = seatColors[seat].copy(alpha = 0.26f),
                                topLeft = Offset(w * 0.19f, h * by - 9f),
                                size = Size(w * 0.62f, 18f),
                                cornerRadius = CornerRadius(9f, 9f)
                            )
                        }
                        val railCol = if (isActive) seatColors[seat] else Color(0xFF451A03)
                        drawLine(railCol, Offset(w * 0.20f, h * by - 5f), Offset(w * 0.80f, h * by - 5f), strokeWidth = if (isActive) 2.5f else 2.0f)
                        drawLine(railCol, Offset(w * 0.20f, h * by + 5f), Offset(w * 0.80f, h * by + 5f), strokeWidth = if (isActive) 1.8f else 1.3f)
                        drawCircle(Color(0xFFDC2626), radius = 6.5f, center = Offset(w * 0.20f, h * by))
                        drawCircle(Color(0xFFDC2626), radius = 6.5f, center = Offset(w * 0.80f, h * by))
                    }
                    // West (Seat 1) & East (Seat 3) Vertical Baselines
                    listOf(1 to 0.20f, 3 to 0.80f).forEach { (seat, bx) ->
                        val isActive = seat == activeSeat
                        if (isActive) {
                            drawRoundRect(
                                color = seatColors[seat].copy(alpha = 0.26f),
                                topLeft = Offset(w * bx - 9f, h * 0.19f),
                                size = Size(18f, h * 0.62f),
                                cornerRadius = CornerRadius(9f, 9f)
                            )
                        }
                        val railCol = if (isActive) seatColors[seat] else Color(0xFF451A03)
                        drawLine(railCol, Offset(w * bx - 5f, h * 0.20f), Offset(w * bx - 5f, h * 0.80f), strokeWidth = if (isActive) 2.5f else 2.0f)
                        drawLine(railCol, Offset(w * bx + 5f, h * 0.20f), Offset(w * bx + 5f, h * 0.80f), strokeWidth = if (isActive) 1.8f else 1.3f)
                        drawCircle(Color(0xFFDC2626), radius = 6.5f, center = Offset(w * bx, h * 0.20f))
                        drawCircle(Color(0xFFDC2626), radius = 6.5f, center = Offset(w * bx, h * 0.80f))
                    }

                    // 4 Sleek Flush Recessed Corner Pockets with Brushed Bronze Rim
                    pockets.forEach { (px, py) ->
                        val pc = Offset(px * w, py * h)
                        val pr = w * 0.054f
                        drawCircle(Color(0xFF2C1407), radius = pr * 1.12f, center = pc)
                        drawCircle(Color(0xFFD99B38).copy(alpha = 0.58f), radius = pr * 1.12f, center = pc, style = Stroke(1.4f))
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xFF030508), Color(0xFF0B0F17), Color(0xFF1F120A)),
                                center = Offset(pc.x + pr * 0.10f, pc.y + pr * 0.10f),
                                radius = pr
                            ),
                            radius = pr,
                            center = pc
                        )
                    }

                    // Aiming guide ray (for Human drag OR AI preview!)
                    val s = dragStart; val e = dragCur
                    val st = discs.first()
                    val pt = Offset(st.x * w, st.y * h)
                    if (!moving && !won) {
                        val aiTgt = aiAimTarget
                        if (aiTgt != null) {
                            drawLine(
                                color = seatColors[activeSeat].copy(alpha = 0.85f),
                                start = pt,
                                end = Offset(aiTgt.first * w, aiTgt.second * h),
                                strokeWidth = 3.0f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f))
                            )
                        } else if (!aiTurn) {
                            val rStriker = w * 0.050f
                            val rCoin = w * 0.039f
                            val combinedR = rStriker + rCoin
                            val (defX, defY) = defaultAimVec(activeSeat)
                            val vx = if (s != null && e != null) (s.x - e.x) else defX * w * 0.30f
                            val vy = if (s != null && e != null) (s.y - e.y) else defY * h * 0.30f
                            val len = hypot(vx, vy).coerceAtLeast(1f)
                            val ux = vx / len; val uy = vy / len
                            val minB = w * 0.07f + rStriker
                            val maxB = w * 0.93f - rStriker
                            val tx = if (ux > 0.001f) (maxB - pt.x) / ux else if (ux < -0.001f) (minB - pt.x) / ux else 9999f
                            val ty = if (uy > 0.001f) (maxB - pt.y) / uy else if (uy < -0.001f) (minB - pt.y) / uy else 9999f
                            val maxReach = (if (s != null && e != null) w * 1.15f else w * 0.36f) * levelProfile.aimGuideScale
                            val tWall = minOf(tx, ty, maxReach).coerceAtLeast(rStriker + 4f)

                            // Exact ray-circle collision against all active Carrom coins (matches 8-Ball Pocket Pool!)
                            var bestT = Float.MAX_VALUE
                            var hitCoin: CarromDisc? = null
                            discs.forEach { coin ->
                                if (coin.id == 0 || coin.pocketed) return@forEach
                                val cx = coin.x * w
                                val cy = coin.y * h
                                val ocX = cx - pt.x
                                val ocY = cy - pt.y
                                val proj = ocX * ux + ocY * uy
                                if (proj <= 0f) return@forEach
                                val perpSq = (ocX * ocX + ocY * ocY) - proj * proj
                                val rSq = combinedR * combinedR
                                if (perpSq < rSq) {
                                    val tHit = proj - kotlin.math.sqrt(rSq - perpSq)
                                    if (tHit > rStriker * 0.4f && tHit < bestT) {
                                        bestT = tHit
                                        hitCoin = coin
                                    }
                                }
                            }

                            val rayStart = Offset(pt.x + ux * rStriker, pt.y + uy * rStriker)
                            val aimColor = if (s != null) seatColors[activeSeat] else seatColors[activeSeat].copy(alpha = 0.72f)
                            val targetCoin = hitCoin

                            if (targetCoin != null && bestT <= tWall) {
                                // Stop cleanly at the ghost-striker impact center OUTSIDE the coin!
                                val ghostCenter = Offset(pt.x + ux * bestT, pt.y + uy * bestT)
                                if (bestT > rStriker + 2f) {
                                    drawLine(
                                        color = aimColor,
                                        start = rayStart,
                                        end = ghostCenter,
                                        strokeWidth = if (s != null) 3.2f else 2.2f,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f))
                                    )
                                }
                                // Ghost striker contact circle (8-Ball Pool style)
                                drawCircle(
                                    color = Color.White.copy(alpha = if (s != null) 0.22f else 0.12f),
                                    radius = rStriker,
                                    center = ghostCenter
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = if (s != null) 0.90f else 0.62f),
                                    radius = rStriker,
                                    center = ghostCenter,
                                    style = Stroke(width = if (s != null) 2.2f else 1.5f)
                                )
                                // Predicted coin deflection line starting strictly OUTSIDE the hit coin
                                val coinPos = Offset(targetCoin.x * w, targetCoin.y * h)
                                val dnx = coinPos.x - ghostCenter.x
                                val dny = coinPos.y - ghostCenter.y
                                val dnLen = hypot(dnx, dny).coerceAtLeast(1f)
                                val nx = dnx / dnLen
                                val ny = dny / dnLen
                                val deflLen = (if (s != null) w * 0.26f else w * 0.14f) * levelProfile.aimGuideScale
                                val coinEdgeStart = Offset(coinPos.x + nx * rCoin, coinPos.y + ny * rCoin)
                                val coinWallMin = w * 0.06f
                                val coinWallMax = w * 0.94f
                                val coinEnd = Offset(
                                    (coinEdgeStart.x + nx * deflLen).coerceIn(coinWallMin, coinWallMax),
                                    (coinEdgeStart.y + ny * deflLen).coerceIn(coinWallMin, coinWallMax)
                                )
                                drawLine(
                                    color = Color.White.copy(alpha = if (s != null) 0.94f else 0.68f),
                                    start = coinEdgeStart,
                                    end = coinEnd,
                                    strokeWidth = if (s != null) 3.0f else 2.0f,
                                    cap = StrokeCap.Round
                                )
                                // Short striker tangent deflection indicator when aiming actively
                                if (s != null && levelProfile.aimGuideScale >= 0.72f) {
                                    var txVec = -ny
                                    var tyVec = nx
                                    if (txVec * ux + tyVec * uy < 0f) {
                                        txVec = -txVec
                                        tyVec = -tyVec
                                    }
                                    val dotTan = kotlin.math.abs(txVec * ux + tyVec * uy)
                                    if (dotTan > 0.18f) {
                                        val sTick = w * 0.10f * dotTan * levelProfile.aimGuideScale
                                        drawLine(
                                            color = aimColor.copy(alpha = 0.75f),
                                            start = ghostCenter,
                                            end = Offset(
                                                (ghostCenter.x + txVec * sTick).coerceIn(minB, maxB),
                                                (ghostCenter.y + tyVec * sTick).coerceIn(minB, maxB)
                                            ),
                                            strokeWidth = 2.0f,
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))
                                        )
                                    }
                                }
                            } else {
                                // Open path to rail — draw clean ray to wall + single bank reflection
                                val hit = Offset(pt.x + ux * tWall, pt.y + uy * tWall)
                                drawLine(
                                    color = aimColor,
                                    start = rayStart,
                                    end = hit,
                                    strokeWidth = if (s != null) 3.2f else 2.2f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f))
                                )
                                if (s != null && levelProfile.aimGuideScale >= 0.72f && tWall < maxReach - 2f) {
                                    val rux = if (tx <= ty) -ux else ux
                                    val ruy = if (ty < tx) -uy else uy
                                    val reflLen = (w * 0.22f) * levelProfile.aimGuideScale
                                    drawLine(
                                        VaultPalette.Gold.copy(alpha = 0.85f),
                                        hit,
                                        Offset((hit.x + rux * reflLen).coerceIn(minB, maxB), (hit.y + ruy * reflLen).coerceIn(minB, maxB)),
                                        strokeWidth = 2.4f,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 7f))
                                    )
                                }
                            }
                        }
                    }

                    // 3-Layer 3D Beveled Carrom Coins & Seat-Colored Acrylic Striker
                    discs.forEach { d ->
                        if (d.pocketed) return@forEach
                        val r = if (d.id == 0) w * 0.050f else w * 0.039f
                        val c = Offset(d.x * w, d.y * h)
                        // Layer 1: Soft drop shadow
                        drawCircle(Color.Black.copy(alpha = 0.36f), radius = r * 1.06f, center = Offset(c.x + 2.5f, c.y + 3.5f))
                        // Layer 2: Multi-stop 3D bevel radial gradient
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.48f), d.color, Color(0xFF090D16).copy(alpha = 0.30f)),
                                center = Offset(c.x - r * 0.25f, c.y - r * 0.25f),
                                radius = r * 1.35f
                            ),
                            radius = r,
                            center = c
                        )
                        // Layer 3: Concentric lathe groove + top specular rim highlight
                        drawCircle(if (d.id == 0) VaultPalette.Gold else Color(0xFF451A03), radius = r, center = c, style = Stroke(if (d.id == 0) 2.6f else 1.8f))
                        drawCircle(Color.White.copy(alpha = if (d.id == 0) 0.65f else 0.34f), radius = r * 0.64f, center = c, style = Stroke(1.6f))
                        drawCircle(Color.White.copy(alpha = 0.62f), radius = r * 0.22f, center = Offset(c.x - r * 0.28f, c.y - r * 0.28f))
                    }
                }
            }
        }

        // Baseline Striker Position Slider (Slides along South/North OR West/East active rail!) + Reset
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                seatNames[activeSeat].take(1) + " Rail",
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                color = seatColors[activeSeat],
                maxLines = 1,
                softWrap = false
            )
            Slider(
                value = strikerPos,
                onValueChange = { v ->
                    if (!moving && !aiTurn && !won) {
                        strikerPos = v
                        val (sx, sy) = strikerHomeCoords(activeSeat, v)
                        discs = discs.map { if (it.id == 0) it.copy(x = sx, y = sy) else it }
                    }
                },
                enabled = !moving && !aiTurn && !won,
                valueRange = 0.22f..0.78f,
                colors = SliderDefaults.colors(
                    thumbColor = seatColors[activeSeat],
                    activeTrackColor = seatColors[activeSeat],
                    inactiveTrackColor = seatColors[activeSeat].copy(alpha = 0.24f)
                ),
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { resetCarromMatch(mode, fourPlayerPass) },
                modifier = Modifier.height(34.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
            ) { Text("Reset", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #60 FLAPPY GLIDE (ONE-TAP 60FPS ARCADE) ====================
private data class GlidePipe(val x: Float, val gapY: Float, val passed: Boolean = false)

@Composable
fun FlappyGlideGame(state: TopGamesUiState, store: TopGamesStore) {
    var running by remember { mutableStateOf(false) }
    var dead by remember { mutableStateOf(false) }
    var birdY by remember { mutableStateOf(0.45f) }
    var birdVy by remember { mutableStateOf(0f) }
    var pipes by remember { mutableStateOf(listOf(GlidePipe(0.85f, 0.42f), GlidePipe(1.40f, 0.56f))) }
    var score by remember { mutableStateOf(0) }

    fun flap() {
        if (dead) {
            birdY = 0.45f; birdVy = -0.017f; score = 0; dead = false; running = true
            pipes = listOf(GlidePipe(0.90f, 0.44f), GlidePipe(1.45f, 0.55f))
            store.clearOutcome()
        } else {
            if (!running) running = true
            birdVy = -0.017f
        }
        store.playTap()
    }

    LaunchedEffect(running) {
        while (running && !dead) {
            delay(16L)
            birdVy += 0.00095f
            birdY += birdVy
            var hit = birdY < 0.04f || birdY > 0.94f
            val updated = pipes.map { p ->
                val nx = p.x - 0.0095f
                var passed = p.passed
                if (!passed && nx < 0.26f) {
                    passed = true
                    score++
                    store.playBubblePop()
                    store.updateBestScore(GameId.FLAPPY_GLIDE, score)
                    if (score == 10) store.recordWin(GameId.FLAPPY_GLIDE, 200, "Sky Glider Ace! Keep Going!")
                }
                if (nx in 0.18f..0.34f && abs(birdY - p.gapY) > 0.135f) hit = true
                if (nx < -0.14f) {
                    val rng = Random(currentEpochMillis().toInt() + score * 41)
                    GlidePipe(1.12f, 0.26f + rng.nextFloat() * 0.44f, false)
                } else p.copy(x = nx, passed = passed)
            }
            pipes = updated
            if (hit) {
                dead = true; running = false
                store.recordLoss(GameId.FLAPPY_GLIDE, "Crashed! Score: $score")
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Pipes" to "$score", "Best" to "${maxOf(score, store.statsFor(GameId.FLAPPY_GLIDE).bestScore)}", "Control" to "Tap Anywhere"))
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0C2340),
            border = BorderStroke(2.dp, VaultPalette.Sky)
        ) {
            Canvas(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { flap() } }) {
                val w = size.width; val h = size.height
                drawRect(Brush.verticalGradient(listOf(Color(0xFF0C4A6E), Color(0xFF1E3A8A))))
                // Pillars
                pipes.forEach { p ->
                    val px = p.x * w; val pw = w * 0.14f
                    val gapTop = (p.gapY - 0.15f) * h
                    val gapBot = (p.gapY + 0.15f) * h
                    drawRoundRect(Color(0xFF10B981), Offset(px - pw / 2f, -10f), Size(pw, gapTop + 10f), CornerRadius(10f, 10f))
                    drawRoundRect(Color(0xFF10B981), Offset(px - pw / 2f, gapBot), Size(pw, h - gapBot + 10f), CornerRadius(10f, 10f))
                }
                // Ground strip
                drawRect(Color(0xFF15803D), Offset(0f, h * 0.94f), Size(w, h * 0.06f))
                // Golden Glider Bird
                val bx = w * 0.26f; val by = birdY * h
                drawCircle(VaultPalette.Gold, radius = w * 0.052f, center = Offset(bx, by))
                drawCircle(Color.White, radius = w * 0.018f, center = Offset(bx + w * 0.02f, by - w * 0.012f))
                drawCircle(Color.Black, radius = w * 0.009f, center = Offset(bx + w * 0.024f, by - w * 0.012f))
                drawOval(Color(0xFFFEF08A), Offset(bx - w * 0.045f, by + (if (birdVy < 0f) -6f else 4f)), Size(w * 0.05f, w * 0.028f))
            }
        }
    }
}

// ==================== #61 2248 NUMBER LINK (CONTINUOUS 8-WAY DRAG CHAIN) ====================
@Composable
fun Link2248Game(state: TopGamesUiState, store: TopGamesStore) {
    val rows = 5; val cols = 5
    fun randomGrid(seed: Int): List<List<Int>> {
        val rng = Random(seed * 67 + 11)
        val vals = listOf(2, 2, 4, 4, 8, 16)
        return List(rows) { List(cols) { vals[rng.nextInt(vals.size)] } }
    }

    var seed by remember { mutableStateOf(1) }
    var grid by remember(seed) { mutableStateOf(randomGrid(seed)) }
    var chain by remember(seed) { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    var score by remember(seed) { mutableStateOf(0) }
    var maxTile by remember(seed) { mutableStateOf(16) }

    fun tileColor(v: Int): Color = when (v) {
        2 -> Color(0xFF3B82F6); 4 -> Color(0xFF10B981); 8 -> Color(0xFFF59E0B)
        16 -> Color(0xFFEC4899); 32 -> Color(0xFF8B5CF6); 64 -> Color(0xFFEF4444)
        128 -> Color(0xFF06B6D4); 256 -> Color(0xFFD97706); else -> Color(0xFF6366F1)
    }

    fun nextPowerOf2(sum: Int): Int {
        var p = 2
        while (p < sum) p *= 2
        return p
    }

    val liveSum = remember(chain, grid) {
        if (chain.size < 2) 0 else nextPowerOf2(chain.sumOf { (r, c) -> grid[r][c] })
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Score" to "$score", "Max Tile" to "$maxTile", "Chain" to if (liveSum > 0) "→ $liveSum" else "Drag"))
        Text(
            "Drag across matching numbers (including diagonals!) like 2 → 2 → 4 → 8 to merge!",
            fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
        )

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 360.dp)
            val latestGrid by rememberUpdatedState(grid)
            val latestChain by rememberUpdatedState(chain)

            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .pointerInput(seed) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val c = ((offset.x / size.width) * cols).toInt().coerceIn(0, cols - 1)
                                    val r = ((offset.y / size.height) * rows).toInt().coerceIn(0, rows - 1)
                                    chain = listOf(r to c)
                                    store.playTap()
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val cur = latestChain
                                    val last = cur.lastOrNull() ?: return@detectDragGestures
                                    val c = ((change.position.x / size.width) * cols).toInt().coerceIn(0, cols - 1)
                                    val r = ((change.position.y / size.height) * rows).toInt().coerceIn(0, rows - 1)
                                    val cell = r to c
                                    if (cell == last) return@detectDragGestures
                                    // Backtrack
                                    if (cur.size >= 2 && cur[cur.size - 2] == cell) {
                                        chain = cur.dropLast(1); store.playTap(); return@detectDragGestures
                                    }
                                    if (cell in cur) return@detectDragGestures
                                    val adjacent = abs(last.first - r) <= 1 && abs(last.second - c) <= 1
                                    val lastVal = latestGrid[last.first][last.second]
                                    val nextVal = latestGrid[r][c]
                                    val allowed = if (cur.size == 1) nextVal == lastVal else (nextVal == lastVal || nextVal == lastVal * 2)
                                    if (adjacent && allowed) {
                                        chain = cur + cell
                                        store.playTap()
                                    }
                                },
                                onDragEnd = {
                                    val cur = latestChain
                                    if (cur.size >= 2) {
                                        val fused = nextPowerOf2(cur.sumOf { (r, c) -> latestGrid[r][c] })
                                        val endCell = cur.last()
                                        val cleared = cur.dropLast(1).toSet()
                                        val rng = Random(currentEpochMillis().toInt() + score)
                                        val refill = listOf(2, 2, 4, 8, 16)
                                        val mut = latestGrid.map { it.toMutableList() }
                                        mut[endCell.first][endCell.second] = fused
                                        cleared.forEach { (r, c) -> mut[r][c] = 0 }
                                        // Gravity drop down each column
                                        for (col in 0 until cols) {
                                            val kept = (rows - 1 downTo 0).map { mut[it][col] }.filter { it > 0 }
                                            for (row in rows - 1 downTo 0) {
                                                val idx = (rows - 1) - row
                                                mut[row][col] = if (idx < kept.size) kept[idx] else refill[rng.nextInt(refill.size)]
                                            }
                                        }
                                        grid = mut.map { it.toList() }
                                        score += fused
                                        if (fused > maxTile) maxTile = fused
                                        store.playBubblePop()
                                        store.updateBestScore(GameId.LINK_2248, score)
                                        if (fused >= 256) store.recordWin(GameId.LINK_2248, score, "Reached $fused Tile!")
                                    }
                                    chain = emptyList()
                                },
                                onDragCancel = { chain = emptyList() }
                            )
                        }
                ) {
                    // Glowing chain connector line behind tiles
                    Canvas(Modifier.fillMaxSize()) {
                        if (chain.size >= 2) {
                            val cw = size.width / cols; val ch = size.height / rows
                            val path = Path().apply {
                                chain.forEachIndexed { i, (r, c) ->
                                    val p = Offset((c + 0.5f) * cw, (r + 0.5f) * ch)
                                    if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                                }
                            }
                            drawPath(path, VaultPalette.Gold, style = Stroke(14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (r in 0 until rows) {
                            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (c in 0 until cols) {
                                    val v = grid[r][c]
                                    val inChain = (r to c) in chain
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(tileColor(v))
                                            .border(if (inChain) 3.dp else 1.dp, if (inChain) Color.White else Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("$v", fontSize = if (v >= 1000) 14.sp else 18.sp, fontWeight = FontWeight.Black, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Button(onClick = { seed++; store.playTap() }, modifier = Modifier.fillMaxWidth().height(38.dp), shape = RoundedCornerShape(12.dp)) {
            Text("New 2248 Grid", fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
    }
}

// ==================== #62 MINI GOLF 9-HOLE (PULL-BACK PUTT PHYSICS) ====================
private data class GolfHole(val par: Int, val tee: Offset, val cup: Offset, val wall: Pair<Offset, Size>)

@Composable
fun MiniGolf9HoleGame(state: TopGamesUiState, store: TopGamesStore) {
    val holes = remember {
        listOf(
            GolfHole(2, Offset(0.50f, 0.84f), Offset(0.50f, 0.16f), Offset(0.22f, 0.46f) to Size(0.34f, 0.06f)),
            GolfHole(3, Offset(0.24f, 0.84f), Offset(0.76f, 0.16f), Offset(0.45f, 0.34f) to Size(0.08f, 0.34f)),
            GolfHole(3, Offset(0.76f, 0.84f), Offset(0.24f, 0.16f), Offset(0.25f, 0.48f) to Size(0.50f, 0.06f)),
            GolfHole(2, Offset(0.50f, 0.86f), Offset(0.24f, 0.16f), Offset(0.42f, 0.38f) to Size(0.42f, 0.06f)),
            GolfHole(3, Offset(0.22f, 0.84f), Offset(0.50f, 0.14f), Offset(0.16f, 0.42f) to Size(0.44f, 0.06f)),
            GolfHole(3, Offset(0.78f, 0.84f), Offset(0.78f, 0.16f), Offset(0.44f, 0.46f) to Size(0.48f, 0.06f)),
            GolfHole(2, Offset(0.50f, 0.85f), Offset(0.76f, 0.16f), Offset(0.14f, 0.46f) to Size(0.44f, 0.06f)),
            GolfHole(3, Offset(0.26f, 0.85f), Offset(0.74f, 0.18f), Offset(0.32f, 0.50f) to Size(0.36f, 0.06f)),
            GolfHole(3, Offset(0.50f, 0.86f), Offset(0.50f, 0.14f), Offset(0.32f, 0.46f) to Size(0.36f, 0.08f))
        )
    }
    var holeIdx by remember { mutableStateOf(0) }
    val hole = holes[holeIdx % holes.size]
    var bx by remember(holeIdx) { mutableStateOf(hole.tee.x) }
    var by by remember(holeIdx) { mutableStateOf(hole.tee.y) }
    var vx by remember(holeIdx) { mutableStateOf(0f) }
    var vy by remember(holeIdx) { mutableStateOf(0f) }
    var strokes by remember(holeIdx) { mutableStateOf(0) }
    var totalStrokes by remember { mutableStateOf(0) }
    var sunk by remember(holeIdx) { mutableStateOf(false) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragCur by remember { mutableStateOf<Offset?>(null) }

    val rolling = hypot(vx, vy) > 0.0005f

    LaunchedEffect(rolling, holeIdx) {
        val (wPos, wSz) = hole.wall
        while (hypot(vx, vy) > 0.0005f && !sunk) {
            delay(16L)
            var nx = bx + vx; var ny = by + vy
            var nvx = vx * 0.974f; var nvy = vy * 0.974f
            if (hypot(nvx, nvy) < 0.00045f) { nvx = 0f; nvy = 0f }
            if (nx < 0.06f) { nx = 0.06f; nvx = abs(nvx) * 0.85f; store.playTap() }
            if (nx > 0.94f) { nx = 0.94f; nvx = -abs(nvx) * 0.85f; store.playTap() }
            if (ny < 0.06f) { ny = 0.06f; nvy = abs(nvy) * 0.85f; store.playTap() }
            if (ny > 0.94f) { ny = 0.94f; nvy = -abs(nvy) * 0.85f; store.playTap() }

            // Wooden obstacle block bounce
            if (nx in (wPos.x - 0.03f)..(wPos.x + wSz.width + 0.03f) && ny in (wPos.y - 0.03f)..(wPos.y + wSz.height + 0.03f)) {
                val fromVert = by < wPos.y || by > wPos.y + wSz.height
                if (fromVert) nvy = -nvy * 0.85f else nvx = -nvx * 0.85f
                nx = bx + nvx; ny = by + nvy
                store.playClack()
            }

            bx = nx; by = ny; vx = nvx; vy = nvy
            if (hypot(bx - hole.cup.x, by - hole.cup.y) < 0.055f && hypot(vx, vy) < 0.028f) {
                sunk = true; vx = 0f; vy = 0f; bx = hole.cup.x; by = hole.cup.y
                store.playGood()
                if (holeIdx == holes.lastIndex) {
                    store.recordWin(GameId.MINI_GOLF_9, (340 - totalStrokes * 8).coerceAtLeast(100), "9-Hole Course Complete ($totalStrokes strokes)!")
                }
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Hole" to "${holeIdx + 1} / 9", "Par" to "${hole.par}", "Strokes" to "$strokes"))
        Text(
            if (sunk) (if (strokes == 1) "⛳ HOLE IN ONE!" else "⛳ Sunk in $strokes strokes!")
            else "Pull back anywhere on the green to aim your putt and release!",
            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sunk) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
        )

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val h = maxHeight
            val w = minOf(maxWidth, h * 0.68f)
            val latestRoll by rememberUpdatedState(rolling)
            val latestSunk by rememberUpdatedState(sunk)

            Surface(
                modifier = Modifier.size(w, h),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF15803D),
                border = BorderStroke(4.dp, Color(0xFF92400E))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(holeIdx) {
                            detectDragGestures(
                                onDragStart = { if (!latestRoll && !latestSunk) { dragStart = it; dragCur = it } },
                                onDrag = { ch, _ -> ch.consume(); if (dragStart != null) dragCur = ch.position },
                                onDragEnd = {
                                    val s = dragStart; val e = dragCur; dragStart = null; dragCur = null
                                    if (s != null && e != null && !latestRoll && !latestSunk) {
                                        val dx = (s.x - e.x) / size.width; val dy = (s.y - e.y) / size.height
                                        if (hypot(dx, dy) > 0.02f) {
                                            vx = (dx * 0.085f).coerceIn(-0.032f, 0.032f)
                                            vy = (dy * 0.085f).coerceIn(-0.032f, 0.032f)
                                            strokes++; totalStrokes++
                                            store.playClack()
                                        }
                                    }
                                },
                                onDragCancel = { dragStart = null; dragCur = null }
                            )
                        }
                ) {
                    val gw = size.width; val gh = size.height
                    // Mowed lawn stripes
                    for (i in 0 until 8) {
                        if (i % 2 == 0) drawRect(Color(0xFF16A34A).copy(alpha = 0.35f), Offset(0f, i * gh / 8f), Size(gw, gh / 8f))
                    }
                    // Wooden bunker obstacle
                    val (wp, ws) = hole.wall
                    drawRoundRect(Color(0xFF92400E), Offset(wp.x * gw, wp.y * gh), Size(ws.width * gw, ws.height * gh), CornerRadius(8f, 8f))
                    drawRoundRect(Color(0xFFD97706), Offset(wp.x * gw, wp.y * gh), Size(ws.width * gw, ws.height * gh), CornerRadius(8f, 8f), style = Stroke(2.5f))

                    // Cup & Red Flag
                    val cupPt = Offset(hole.cup.x * gw, hole.cup.y * gh)
                    drawCircle(Color(0xFF0F172A), radius = gw * 0.046f, center = cupPt)
                    drawLine(Color.White, cupPt, Offset(cupPt.x, cupPt.y - 36f), strokeWidth = 3f)
                    drawPath(Path().apply { moveTo(cupPt.x, cupPt.y - 36f); lineTo(cupPt.x + 22f, cupPt.y - 28f); lineTo(cupPt.x, cupPt.y - 20f); close() }, VaultPalette.Coral)

                    // Aim dotted line
                    val s = dragStart; val e = dragCur
                    val ballPt = Offset(bx * gw, by * gh)
                    if (s != null && e != null && !rolling) {
                        drawLine(Color.White.copy(alpha = 0.85f), ballPt, Offset(ballPt.x + (s.x - e.x) * 1.4f, ballPt.y + (s.y - e.y) * 1.4f), strokeWidth = 3.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                    }
                    // White dimpled Golf Ball
                    drawCircle(Color.Black.copy(alpha = 0.25f), radius = gw * 0.032f, center = Offset(ballPt.x + 2f, ballPt.y + 3f))
                    drawCircle(Color.White, radius = gw * 0.032f, center = ballPt)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { bx = hole.tee.x; by = hole.tee.y; vx = 0f; vy = 0f; strokes = 0; sunk = false },
                modifier = Modifier.weight(1f).height(38.dp), shape = RoundedCornerShape(12.dp)
            ) { Text("Replay Hole", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { holeIdx = (holeIdx + 1) % holes.size; store.playTap() },
                modifier = Modifier.weight(1.2f).height(38.dp), shape = RoundedCornerShape(12.dp)
            ) { Text(if (sunk) "Next Hole →" else "Skip Hole →", fontSize = 12.sp, fontWeight = FontWeight.Black) }
        }
    }
}
