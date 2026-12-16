package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochMillis
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// ==================== WAVE 8 ENGINE 22: SPORTS PHYSICS LAUNCH (BOWLING / ARCHERY / CURLING / SLINGSHOT) ====================
private data class TargetPin(val x: Float, val y: Float, val knocked: Boolean = false)

@Composable
fun PhysicsLaunchEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    fun makeTargets(lv: Int): List<TargetPin> = when (game.variantTag) {
        "BOWLING" -> listOf(
            // Authentic 10-pin bowling triangle!
            TargetPin(0.50f, 0.30f),
            TargetPin(0.42f, 0.24f), TargetPin(0.58f, 0.24f),
            TargetPin(0.34f, 0.18f), TargetPin(0.50f, 0.18f), TargetPin(0.66f, 0.18f),
            TargetPin(0.26f, 0.12f), TargetPin(0.42f, 0.12f), TargetPin(0.58f, 0.12f), TargetPin(0.74f, 0.12f)
        )
        "ARCHERY", "CURLING" -> listOf(TargetPin(0.50f, 0.22f))
        else -> {
            val rng = Random(game.variantIndex * 59 + lv * 23 + 7)
            List(4) { i -> TargetPin(0.22f + i * 0.185f, 0.16f + (rng.nextFloat() * 0.16f)) }
        }
    }

    var targets by remember(game.id, level) { mutableStateOf(makeTargets(level)) }
    var ballX by remember(game.id, level) { mutableStateOf(0.50f) }
    var ballY by remember(game.id, level) { mutableStateOf(0.84f) }
    var vx by remember(game.id, level) { mutableStateOf(0f) }
    var vy by remember(game.id, level) { mutableStateOf(0f) }
    var flying by remember(game.id, level) { mutableStateOf(false) }
    var dragVec by remember(game.id, level) { mutableStateOf(Offset.Zero) }
    var shotsLeft by remember(game.id, level) { mutableStateOf(4) }
    var score by remember(game.id, level) { mutableStateOf(0) }
    var particles by remember(game.id, level) { mutableStateOf<List<JuiceParticle>>(emptyList()) }
    var ballTrail by remember(game.id, level) { mutableStateOf<List<Offset>>(emptyList()) }
    val wind = remember(game.id, level) { ((level + game.variantIndex) % 5 - 2) * 0.00018f }

    LaunchedEffect(flying, game.id, level, particles.isNotEmpty()) {
        while (flying || particles.isNotEmpty()) {
            delay(16L)
            if (particles.isNotEmpty()) particles = stepJuiceParticles(particles, gravity = 0.0008f)
            if (!flying) continue
            ballX += vx; ballY += vy
            vx += wind
            vx *= 0.992f; vy *= 0.992f
            ballTrail = (ballTrail + Offset(ballX, ballY)).takeLast(10)
            if (ballX < 0.06f) { ballX = 0.06f; vx = abs(vx) * 0.8f; store.playCushionThud() }
            if (ballX > 0.94f) { ballX = 0.94f; vx = -abs(vx) * 0.8f; store.playCushionThud() }

            var hitNow = false
            targets = targets.map { t ->
                if (!t.knocked && hypot(t.x - ballX, t.y - ballY) < 0.095f) {
                    hitNow = true; score += 45
                    particles = (particles + spawnJuiceBurst(t.x, t.y, VaultPalette.Gold, count = 12, speed = 0.016f, seed = score + 7)).takeLast(80)
                    t.copy(knocked = true)
                } else t
            }
            if (hitNow) store.playBilliardClack(0.9)

            if (ballY < 0.04f || hypot(vx, vy) < 0.0025f) {
                flying = false; ballX = 0.50f; ballY = 0.84f; vx = 0f; vy = 0f; ballTrail = emptyList()
                if (targets.all { it.knocked }) {
                    store.recordVaultWin(game, score + shotsLeft * 40, "${game.title} Stage $level Strike!")
                    level += 1
                } else if (shotsLeft <= 0) {
                    store.recordVaultLoss(game, "Out of Shots! Score: $score")
                    targets = makeTargets(level); shotsLeft = 4; score = 0
                }
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Shots" to "$shotsLeft", "Score" to "$score"))
        Text("Pull back on the launcher orb to aim your trajectory, then release to shoot!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(22.dp),
            color = if (game.variantTag == "BOWLING") Color(0xFF1F1610) else if (game.variantTag == "CURLING") Color(0xFF0C2340) else Color(0xFF0E2920),
            border = BorderStroke(2.5.dp, accent.copy(alpha = 0.7f))
        ) {
            Canvas(
                modifier = Modifier.fillMaxSize().pointerInput(game.id, level, flying, shotsLeft) {
                    detectDragGestures(
                        onDragStart = { dragVec = Offset.Zero },
                        onDrag = { ch, amt -> if (!flying) { ch.consume(); dragVec += amt } },
                        onDragEnd = {
                            if (!flying && shotsLeft > 0 && hypot(dragVec.x, dragVec.y) > 14f) {
                                vx = (-dragVec.x / size.width * 0.14f).coerceIn(-0.032f, 0.032f)
                                vy = (-dragVec.y / size.height * 0.14f).coerceIn(-0.042f, -0.012f)
                                shotsLeft--; flying = true; store.playWoodPieceThud()
                            }
                            dragVec = Offset.Zero
                        },
                        onDragCancel = { dragVec = Offset.Zero }
                    )
                }
            ) {
                val w = size.width; val h = size.height
                if (game.variantTag == "BOWLING") {
                    // Authentic polished maple hardwood lane + recessed gutters + aiming chevrons!
                    val laneLeft = w * 0.11f
                    val laneRight = w * 0.89f
                    val laneW = laneRight - laneLeft
                    drawRect(
                        brush = Brush.verticalGradient(listOf(Color(0xFFB4783A), Color(0xFFD9A05B), Color(0xFFC58943))),
                        topLeft = Offset(laneLeft, 0f),
                        size = Size(laneW, h)
                    )
                    // Fine vertical maple wood planks
                    for (p in 1..11) {
                        val px = laneLeft + (laneW / 12f) * p
                        drawLine(Color(0xFF78350F).copy(alpha = 0.24f), Offset(px, 0f), Offset(px, h), strokeWidth = 1.4f)
                    }
                    // Gutter divider neon bumper rails
                    drawLine(Color(0xFFEF4444), Offset(laneLeft, 0f), Offset(laneLeft, h), strokeWidth = 4f)
                    drawLine(Color(0xFFEF4444), Offset(laneRight, 0f), Offset(laneRight, h), strokeWidth = 4f)
                    // Foul line & aiming chevron triangles
                    drawLine(Color(0xFF991B1B), Offset(laneLeft, h * 0.74f), Offset(laneRight, h * 0.74f), strokeWidth = 3.5f)
                    for (a in -2..2) {
                        val ax = w * 0.5f + a * laneW * 0.14f
                        val ay = h * 0.56f + abs(a) * 14f
                        val arrow = Path().apply {
                            moveTo(ax, ay - 12f); lineTo(ax + 6f, ay + 4f); lineTo(ax - 6f, ay + 4f); close()
                        }
                        drawPath(arrow, Color(0xFF78350F).copy(alpha = 0.65f))
                    }
                } else if (game.variantTag == "ARCHERY" || game.variantTag == "CURLING") {
                    val tc = Offset(w * 0.5f, h * 0.22f)
                    drawCircle(VaultPalette.Sky, radius = w * 0.22f, center = tc)
                    drawCircle(Color.White, radius = w * 0.15f, center = tc)
                    drawCircle(VaultPalette.Coral, radius = w * 0.09f, center = tc)
                    drawCircle(VaultPalette.Gold, radius = w * 0.04f, center = tc)
                }
                targets.forEach { t ->
                    val pt = Offset(t.x * w, t.y * h)
                    if (!t.knocked) {
                        drawCircle(Color.Black.copy(alpha = 0.34f), radius = 15.5f, center = Offset(pt.x + 2f, pt.y + 3f))
                        drawCircle(Color.White, radius = 14.5f, center = pt)
                        drawCircle(VaultPalette.Coral, radius = 8.5f, center = pt)
                        drawCircle(Color.White.copy(alpha = 0.65f), radius = 3.8f, center = Offset(pt.x - 3.5f, pt.y - 3.5f))
                    } else {
                        drawCircle(VaultPalette.Emerald.copy(alpha = 0.35f), radius = 13f, center = pt)
                    }
                }
                // Always-visible aim guide (brighter when pulling back!)
                if (!flying) {
                    val bx = ballX * w; val by = ballY * h
                    val avx = if (hypot(dragVec.x, dragVec.y) > 10f) (-dragVec.x * 0.22f).coerceIn(-60f, 60f) else 0f
                    val avy = if (hypot(dragVec.x, dragVec.y) > 10f) (-dragVec.y * 0.22f).coerceIn(-85f, -15f) else -42f
                    val alphaMult = if (hypot(dragVec.x, dragVec.y) > 10f) 0.85f else 0.35f
                    for (k in 1..9) {
                        drawCircle(Color.White.copy(alpha = (alphaMult - k * 0.04f).coerceAtLeast(0.08f)), radius = 4f, center = Offset(bx + avx * k * 0.35f, by + avy * k * 0.35f))
                    }
                }
                ballTrail.forEachIndexed { idx, pt ->
                    val frac = (idx + 1).toFloat() / (ballTrail.size + 1)
                    drawCircle(accent.copy(alpha = frac * 0.42f), radius = 14f * frac, center = Offset(pt.x * w, pt.y * h))
                }
                val bp = Offset(ballX * w, ballY * h)
                drawCircle(Color.Black.copy(alpha = 0.36f), radius = 19f, center = Offset(bp.x + 2f, bp.y + 3f))
                drawCircle(accent, radius = 18f, center = bp)
                drawCircle(Color.White, radius = 18f, center = bp, style = Stroke(3f))
                drawCircle(Color.White.copy(alpha = 0.65f), radius = 5f, center = Offset(bp.x - 5f, bp.y - 5f))
                drawJuiceParticles(particles)
            }
        }
        QuietButton(onClick = { targets = makeTargets(level); shotsLeft = 4; score = 0; flying = false }, modifier = Modifier.fillMaxWidth().height(40.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Reset Targets", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

// ==================== WAVE 8 ENGINE 23: SPLIT-SCREEN 2P PARTY DUELS (REACT / TUG / MATH / COLOR) ====================
@Composable
fun SplitParty2PEngine(game: VaultGame, store: TopGamesStore) {
    val mode = game.variantTag
    val accent = Color(game.accentHex)
    var vsBot by remember(game.id) { mutableStateOf(true) }
    var p1Score by remember(game.id) { mutableStateOf(0) }
    var p2Score by remember(game.id) { mutableStateOf(0) }
    var tugOffset by remember(game.id) { mutableStateOf(0f) } // -1..1 (P1 pulls negative, P2 pulls positive)
    var readyGo by remember(game.id) { mutableStateOf(false) }
    var roundSeq by remember(game.id) { mutableStateOf(1) }
    var banner by remember(game.id) { mutableStateOf("First to 5 points wins the Split-Screen Cup!") }

    val promptData = remember(game.id, roundSeq) {
        val rng = Random(game.variantIndex * 43 + roundSeq * 29 + currentEpochMillis().toInt())
        val a = rng.nextInt(4, 15); val b = rng.nextInt(3, 12)
        val correct = a + b
        Triple("$a + $b = ?", correct, listOf(correct, correct + 2, (correct - 1).coerceAtLeast(1)).shuffled(rng))
    }

    LaunchedEffect(game.id, roundSeq, vsBot, mode) {
        if (mode == "TUG") {
            while (abs(tugOffset) < 1f && p1Score < 5 && p2Score < 5) {
                delay(240L)
                if (vsBot) tugOffset = (tugOffset + 0.08f).coerceAtMost(1f)
                if (tugOffset >= 1f) {
                    p2Score++; tugOffset = 0f; store.playError()
                    if (p2Score >= 5) store.recordVaultLoss(game, "Bot Won Tug of War 5–$p1Score!")
                }
            }
        } else {
            readyGo = false
            delay(Random(roundSeq * 19).nextLong(900L, 2100L))
            readyGo = true
            store.playChime(880.0)
            if (vsBot && p1Score < 5 && p2Score < 5) {
                delay(780L)
                if (readyGo) {
                    readyGo = false; p2Score++; banner = "Bot reacted faster! ($p1Score – $p2Score)"; store.playError()
                    if (p2Score >= 5) store.recordVaultLoss(game, "Bot Won Duel 5–$p1Score!")
                    else roundSeq++
                }
            }
        }
    }

    fun scoreFor(p1: Boolean) {
        if (p1Score >= 5 || p2Score >= 5) return
        if (mode == "TUG") {
            tugOffset = (tugOffset + if (p1) -0.16f else 0.16f).coerceIn(-1f, 1f)
            store.playTap()
            if (tugOffset <= -1f) {
                p1Score++; tugOffset = 0f; store.playGood()
                if (p1Score >= 5) store.recordVaultWin(game, 260, "You Won Split-Screen Tug 5–$p2Score!")
            } else if (tugOffset >= 1f) {
                p2Score++; tugOffset = 0f; store.playGood()
                if (p2Score >= 5) {
                    if (vsBot) store.recordVaultLoss(game, "Bot Won 5–$p1Score!")
                    else store.recordVaultWin(game, 260, "Player 2 Won 5–$p1Score!")
                }
            }
            return
        }
        if (!readyGo) {
            banner = "False Start! Wait for GO!"; store.playError(); return
        }
        readyGo = false
        if (p1) {
            p1Score++; banner = "Player 1 Scored! ($p1Score – $p2Score)"; store.playGood()
            if (p1Score >= 5) store.recordVaultWin(game, 260, "Player 1 Wins Split-Screen Cup!")
            else roundSeq++
        } else {
            p2Score++; banner = "Player 2 Scored! ($p1Score – $p2Score)"; store.playGood()
            if (p2Score >= 5) store.recordVaultWin(game, 260, "Player 2 Wins Split-Screen Cup!")
            else roundSeq++
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(onClick = { vsBot = true; p1Score = 0; p2Score = 0; tugOffset = 0f; roundSeq++ }, shape = CircleShape, color = if (vsBot) VaultPalette.Gold else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(33.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("vs Bot", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (vsBot) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface) }
            }
            Surface(onClick = { vsBot = false; p1Score = 0; p2Score = 0; tugOffset = 0f; roundSeq++ }, shape = CircleShape, color = if (!vsBot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).height(33.dp)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("2P Same-Screen", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (!vsBot) Color.White else MaterialTheme.colorScheme.onSurface) }
            }
        }
        VaultStatBar(listOf("P1 (Bottom)" to "$p1Score / 5", (if (vsBot) "Bot (Top)" else "P2 (Top)") to "$p2Score / 5", "Mode" to if (vsBot) "AI" else "2P"))

        // Top Player 2 Neon Arena Zone
        Surface(
            onClick = { if (!vsBot) scoreFor(false) },
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF1A0F14),
            border = BorderStroke(2.5.dp, VaultPalette.Coral.copy(alpha = if (readyGo || mode == "TUG") 0.95f else 0.55f)),
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Box(
                Modifier.fillMaxSize().background(
                    com.topgames.ui.SafeBrush.radialGradient(listOf(VaultPalette.Coral.copy(alpha = if (readyGo || mode == "TUG") 0.35f else 0.14f), Color(0xFF100A0E)))
                ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (vsBot) "BOT ARENA" else if (mode == "TUG") "TAP FAST P2! ▲" else if (readyGo) "TAP NOW P2!" else "WAIT…",
                    fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color(0xFFFCA5A5)
                )
            }
        }

        // Center Studio Status & Tug Meter
        Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFF151B26), border = BorderStroke(2.dp, if (readyGo) VaultPalette.Emerald else VaultPalette.Gold.copy(alpha = 0.65f)), shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    when {
                        mode == "TUG" -> "Tug Meter: ${((1f - tugOffset) * 50).toInt()}% P1"
                        readyGo && mode == "MATH2P" -> "GO! ${promptData.first} (${promptData.second})"
                        readyGo -> "⚡ GO! TAP NOW! ⚡"
                        else -> banner
                    },
                    fontSize = 14.5.sp, fontWeight = FontWeight.Black, color = if (readyGo) VaultPalette.Emerald else Color.White, textAlign = TextAlign.Center
                )
                if (mode == "TUG") {
                    LinearProgressIndicator(progress = { ((1f - tugOffset) / 2f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(10.dp), color = VaultPalette.Gold)
                }
            }
        }

        // Bottom Player 1 Neon Arena Zone
        Surface(
            onClick = { scoreFor(true) },
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0C1829),
            border = BorderStroke(2.5.dp, accent.copy(alpha = if (readyGo || mode == "TUG") 0.95f else 0.55f)),
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Box(
                Modifier.fillMaxSize().background(
                    com.topgames.ui.SafeBrush.radialGradient(listOf(accent.copy(alpha = if (readyGo || mode == "TUG") 0.38f else 0.16f), Color(0xFF080E18)))
                ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (mode == "TUG") "TAP FAST P1! ▼" else if (readyGo) "TAP NOW P1!" else "WAIT FOR GO…",
                    fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color(0xFFBAE6FD)
                )
            }
        }
    }
}
