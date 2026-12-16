package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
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
import kotlinx.coroutines.delay
import kotlin.math.*
import kotlin.random.Random

// ==================== WAVE 3 ENGINE 1: BRICK ARKANOID (60fps DRAG PADDLE + ENDLESS FORMATIONS) ====================
private data class ArkanoidBrick(val col: Int, val row: Int, val hp: Int, val color: Color)

@Composable
fun BrickArkanoidEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    val startLv = store.statsFor(game).currentLevel
    var level by remember(game.id) { mutableStateOf(startLv) }
    var running by remember(game.id) { mutableStateOf(false) }
    var score by remember(game.id) { mutableStateOf(0) }
    var lives by remember(game.id) { mutableStateOf(3) }

    fun makeBricks(lv: Int): List<ArkanoidBrick> {
        val cols = 7
        val rows = (4 + (lv % 3)).coerceAtMost(6)
        val palette = listOf(accent, VaultPalette.Gold, VaultPalette.Sky, VaultPalette.Pink, VaultPalette.Emerald, VaultPalette.Coral)
        val rng = Random(game.variantIndex * 97 + lv * 31 + 13)
        val pattern = (game.variantIndex + lv) % 4
        val out = mutableListOf<ArkanoidBrick>()
        for (r in 0 until rows) for (c in 0 until cols) {
            val include = when (pattern) {
                0 -> true
                1 -> (r + c) % 2 == 0 || r == 0
                2 -> abs(c - 3) <= r + 1
                else -> c != 3 || r % 2 == 0
            }
            if (include) {
                val hp = if (r == 0 && (lv >= 2 || rng.nextInt(3) == 0)) 2 else 1
                out += ArkanoidBrick(c, r, hp, palette[(r + game.variantIndex) % palette.size])
            }
        }
        return out
    }

    var bricks by remember(game.id, level) { mutableStateOf(makeBricks(level)) }
    var paddleX by remember(game.id) { mutableStateOf(0.5f) }
    val paddleW = if (game.variantTag == "HYPER") 0.18f else if (game.variantTag == "JADE") 0.28f else 0.23f
    var ballX by remember(game.id) { mutableStateOf(0.5f) }
    var ballY by remember(game.id) { mutableStateOf(0.78f) }
    var ballVx by remember(game.id) { mutableStateOf(0.011f) }
    var ballVy by remember(game.id) { mutableStateOf(-0.013f) }

    fun resetBall() {
        ballX = paddleX; ballY = 0.80f
        val speed = (0.012f + (level * 0.0005f).coerceAtMost(0.007f))
        ballVx = speed * 0.85f * (if (Random.nextBoolean()) 1f else -1f)
        ballVy = -speed
    }

    var particles by remember(game.id, level) { mutableStateOf<List<JuiceParticle>>(emptyList()) }
    var ballTrail by remember(game.id, level) { mutableStateOf<List<Offset>>(emptyList()) }

    LaunchedEffect(running, level, game.id) {
        while (running) {
            delay(16L)
            if (particles.isNotEmpty()) particles = stepJuiceParticles(particles, gravity = 0.001f)
            var nx = ballX + ballVx
            var ny = ballY + ballVy
            var vx = ballVx
            var vy = ballVy

            if (nx < 0.03f) { nx = 0.03f; vx = abs(vx); store.playCushionThud() }
            if (nx > 0.97f) { nx = 0.97f; vx = -abs(vx); store.playCushionThud() }
            if (ny < 0.03f) { ny = 0.03f; vy = abs(vy); store.playCushionThud() }

            // Paddle collision
            if (vy > 0f && ny in 0.84f..0.89f && abs(nx - paddleX) <= paddleW * 0.56f) {
                ny = 0.84f
                val hitOffset = ((nx - paddleX) / (paddleW * 0.5f)).coerceIn(-1f, 1f)
                val spd = hypot(vx, vy).coerceIn(0.013f, 0.024f)
                vx = hitOffset * spd * 0.88f
                vy = -sqrt((spd * spd - vx * vx).coerceAtLeast(0.00008f))
                particles = (particles + spawnJuiceBurst(nx, ny, accent, count = 6, speed = 0.012f, seed = score + 3)).takeLast(70)
                store.playBilliardClack(0.65)
            }

            // Brick collision
            val bw = 1f / 7f; val bh = 0.062f; val topMargin = 0.08f
            var hitIdx = -1
            for (i in bricks.indices) {
                val b = bricks[i]
                val bx0 = b.col * bw + 0.006f; val bx1 = (b.col + 1) * bw - 0.006f
                val by0 = topMargin + b.row * bh + 0.005f; val by1 = topMargin + (b.row + 1) * bh - 0.005f
                if (nx in (bx0 - 0.025f)..(bx1 + 0.025f) && ny in (by0 - 0.025f)..(by1 + 0.025f)) {
                    hitIdx = i
                    val dx = minOf(abs(nx - bx0), abs(nx - bx1))
                    val dy = minOf(abs(ny - by0), abs(ny - by1))
                    if (dx < dy) vx = -vx else vy = -vy
                    break
                }
            }
            if (hitIdx >= 0) {
                val b = bricks[hitIdx]
                val nextBricks = bricks.toMutableList()
                if (b.hp > 1) nextBricks[hitIdx] = b.copy(hp = b.hp - 1) else nextBricks.removeAt(hitIdx)
                bricks = nextBricks
                score += 20
                particles = (particles + spawnJuiceBurst((b.col + 0.5f) * bw, topMargin + (b.row + 0.5f) * bh, b.color, count = 12, speed = 0.016f, seed = score + hitIdx * 11)).takeLast(90)
                store.playCandyCascade((score / 40) % 7)
                if (nextBricks.isEmpty()) {
                    running = false
                    store.recordVaultWin(game, score + 100, "${game.title} Lv.$level Cleared!")
                    level += 1
                    bricks = makeBricks(level)
                    resetBall()
                }
            }

            if (ny > 0.99f) {
                lives -= 1
                store.playError()
                if (lives <= 0) {
                    running = false
                    store.updateVaultBestScore(game, score)
                    store.recordVaultLoss(game, "Out of Balls! Score: $score", "Tap Launch to try again.")
                    lives = 3; score = 0; bricks = makeBricks(level)
                }
                ballTrail = emptyList()
                resetBall()
            } else {
                ballTrail = (ballTrail + Offset(nx, ny)).takeLast(9)
                ballX = nx; ballY = ny; ballVx = vx; ballVy = vy
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Level" to "Lv.$level", "Score" to "$score", "Lives" to "❤".repeat(lives.coerceAtLeast(0))))
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0A1020),
            border = BorderStroke(2.dp, accent.copy(alpha = 0.65f))
        ) {
            Canvas(
                modifier = Modifier.fillMaxSize().pointerInput(game.id) {
                    detectDragGestures { ch, _ ->
                        ch.consume()
                        paddleX = (ch.position.x / size.width).coerceIn(paddleW / 2f, 1f - paddleW / 2f)
                        if (!running) ballX = paddleX
                    }
                }
            ) {
                val w = size.width; val h = size.height
                val bw = w / 7f; val bh = h * 0.062f; val topM = h * 0.08f
                bricks.forEach { b ->
                    val bx = b.col * bw + 4f; val by = topM + b.row * bh + 3f
                    val brickW = bw - 8f; val brickH = bh - 6f
                    drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(bx + 2f, by + 3f), Size(brickW, brickH), CornerRadius(7f, 7f))
                    drawRoundRect(b.color, Offset(bx, by), Size(brickW, brickH), CornerRadius(7f, 7f))
                    // Glossy 3D top specular highlight on every brick
                    drawRoundRect(Color.White.copy(alpha = 0.36f), Offset(bx + 3f, by + 2f), Size(brickW - 6f, brickH * 0.32f), CornerRadius(4f, 4f))
                    if (b.hp > 1) {
                        drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(bx, by), Size(brickW, brickH), CornerRadius(7f, 7f), style = Stroke(2.5f))
                    }
                }
                // Glowing motion trail behind ball!
                ballTrail.forEachIndexed { idx, pt ->
                    val frac = (idx + 1).toFloat() / (ballTrail.size + 1)
                    drawCircle(accent.copy(alpha = frac * 0.40f), radius = 8.5f * frac, center = Offset(pt.x * w, pt.y * h))
                }
                // Paddle
                val pw = w * paddleW; val px = paddleX * w - pw / 2f; val py = h * 0.86f
                drawRoundRect(accent.copy(alpha = 0.3f), Offset(px - 4f, py - 3f), Size(pw + 8f, 20f), CornerRadius(12f, 12f))
                drawRoundRect(accent, Offset(px, py), Size(pw, 14f), CornerRadius(9f, 9f))
                drawRoundRect(Color.White.copy(alpha = 0.62f), Offset(px + 6f, py + 2f), Size(pw - 12f, 4f), CornerRadius(4f, 4f))
                // Ball
                drawCircle(VaultPalette.Gold.copy(alpha = 0.38f), radius = 15f, center = Offset(ballX * w, ballY * h))
                drawCircle(Color.White, radius = 9.5f, center = Offset(ballX * w, ballY * h))
                drawJuiceParticles(particles)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { if (!running) { resetBall(); running = true } else running = false },
                modifier = Modifier.weight(1.4f).height(42.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text(if (running) "Pause" else "▶ Launch Ball", fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1) }
            QuietButton(
                onClick = { running = false; score = 0; lives = 3; bricks = makeBricks(level); resetBall() },
                modifier = Modifier.weight(0.7f).height(42.dp),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Reset", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== WAVE 3 ENGINE 2: STAR BLASTER (60fps DRAG SHIP + AUTO LASER WAVES) ====================
private data class SpaceEnemy(val x: Float, val y: Float, val hp: Int, val color: Color)
private data class LaserBolt(val x: Float, val y: Float)

@Composable
fun StarBlasterEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    val level = remember(game.id) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(level, game.number) { com.topgames.core.InfiniteLevelDifficulty.forLevel(level, game.number) }
    var running by remember(game.id) { mutableStateOf(false) }
    var score by remember(game.id) { mutableStateOf(0) }
    var shipX by remember(game.id) { mutableStateOf(0.5f) }
    var won by remember(game.id) { mutableStateOf(false) }
    var blasts by remember(game.id) { mutableStateOf<List<JuiceParticle>>(emptyList()) }

    fun makeWave(lv: Int): List<SpaceEnemy> {
        val cols = 6
        val rows = when (levelProfile.tier) {
            com.topgames.core.DifficultyTier.EASY -> 3
            com.topgames.core.DifficultyTier.MEDIUM -> 4
            com.topgames.core.DifficultyTier.HARD -> 4
            com.topgames.core.DifficultyTier.MASTER -> 5
        }
        val palette = listOf(accent, VaultPalette.Coral, VaultPalette.Gold, VaultPalette.Pink)
        return buildList {
            for (r in 0 until rows) for (c in 0 until cols) {
                val hp = when {
                    levelProfile.tier == com.topgames.core.DifficultyTier.MASTER && r <= 1 -> 3
                    r == 0 && lv >= 2 -> 2
                    else -> 1
                }
                add(SpaceEnemy(0.14f + c * 0.144f, 0.08f + r * 0.078f, hp, palette[(r + game.variantIndex) % palette.size]))
            }
        }
    }

    var enemies by remember(game.id, level) { mutableStateOf(makeWave(level)) }
    var bolts by remember(game.id) { mutableStateOf<List<LaserBolt>>(emptyList()) }
    var enemyDir by remember(game.id) { mutableStateOf(1f) }

    LaunchedEffect(running, level, game.id, won) {
        var tick = 0
        while (running && !won) {
            delay(18L)
            tick++
            if (blasts.isNotEmpty()) blasts = stepJuiceParticles(blasts)
            val nextBolts = bolts.map { it.copy(y = it.y - 0.034f) }.filter { it.y > 0f }.toMutableList()
            val fireRate = if (levelProfile.tier == com.topgames.core.DifficultyTier.EASY) 10 else 11
            if (tick % fireRate == 0) {
                if (level >= 4) {
                    nextBolts += LaserBolt((shipX - 0.025f).coerceIn(0.05f, 0.95f), 0.83f)
                    nextBolts += LaserBolt((shipX + 0.025f).coerceIn(0.05f, 0.95f), 0.83f)
                } else {
                    nextBolts += LaserBolt(shipX, 0.83f)
                }
                store.playTap()
            }

            val spd = 0.0034f + levelProfile.aiStrength * 0.0046f
            var drop = false
            if (enemies.any { it.x + enemyDir * spd > 0.93f || it.x + enemyDir * spd < 0.07f }) {
                enemyDir = -enemyDir; drop = true
            }
            val curEnemies = enemies.map { it.copy(x = it.x + enemyDir * spd, y = it.y + if (drop) 0.032f else 0f) }.toMutableList()

            val survivingBolts = mutableListOf<LaserBolt>()
            for (b in nextBolts) {
                val hit = curEnemies.indexOfFirst { abs(it.x - b.x) < 0.055f && abs(it.y - b.y) < 0.045f }
                if (hit >= 0) {
                    val e = curEnemies[hit]
                    if (e.hp > 1) curEnemies[hit] = e.copy(hp = e.hp - 1) else curEnemies.removeAt(hit)
                    score += 30
                    blasts = (blasts + spawnJuiceBurst(e.x, e.y, e.color, count = 8)).takeLast(48)
                    store.playBubblePop()
                } else survivingBolts += b
            }

            bolts = survivingBolts
            enemies = curEnemies

            if (curEnemies.isEmpty()) {
                running = false
                won = true
                val reward = ((score + 160) * levelProfile.rewardMultiplier).toInt()
                store.recordVaultWin(game, reward, "${game.title} Wave $level Cleared!")
            } else if (curEnemies.any { it.y > 0.81f }) {
                running = false
                store.updateVaultBestScore(game, score)
                store.recordVaultLoss(game, "Fleet Breached! Score: $score")
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Wave" to "Lv.$level ${levelProfile.tier.label}", "Score" to "$score", "Hostiles" to "${enemies.size}"))
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF060916),
            border = BorderStroke(2.dp, accent.copy(alpha = 0.65f))
        ) {
            Canvas(
                modifier = Modifier.fillMaxSize().pointerInput(game.id) {
                    detectDragGestures { ch, _ ->
                        ch.consume()
                        shipX = (ch.position.x / size.width).coerceIn(0.08f, 0.92f)
                    }
                }
            ) {
                val w = size.width; val h = size.height
                // Deep space nebula radial lighting
                drawRect(
                    com.topgames.ui.SafeBrush.radialGradient(
                        listOf(Color(0xFF1A103D), Color(0xFF0A0D1E), Color(0xFF04060D)),
                        center = Offset(w * 0.5f, h * 0.25f),
                        radius = maxOf(w, h) * 0.85f
                    )
                )
                // Multi-depth twinkling starfield
                for (s in 0 until 42) {
                    val sx = ((s * 73 + game.variantIndex * 19) % 100) / 100f * w
                    val sy = ((s * 41 + s * 7 + 17) % 100) / 100f * h
                    val rStar = if (s % 5 == 0) 2.6f else 1.4f
                    drawCircle(Color.White.copy(alpha = if (s % 4 == 0) 0.65f else 0.28f), radius = rStar, center = Offset(sx, sy))
                }
                // 4-Layer Armored Alien Squadron
                enemies.forEach { e ->
                    val cx = e.x * w; val cy = e.y * h; val r = size.minDimension * 0.048f
                    drawCircle(e.color.copy(alpha = 0.26f), radius = r * 1.45f, center = Offset(cx, cy))
                    // Wing pods
                    drawRoundRect(
                        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.6f), e.color, Color(0xFF0F172A))),
                        Offset(cx - r * 1.05f, cy - r * 0.55f),
                        Size(r * 2.1f, r * 1.15f),
                        CornerRadius(r * 0.55f, r * 0.55f)
                    )
                    // Cockpit dome
                    drawCircle(Color(0xFF0B0E14), radius = r * 0.45f, center = Offset(cx, cy - r * 0.15f))
                    drawCircle(Color(0xFF38BDF8), radius = r * 0.26f, center = Offset(cx, cy - r * 0.15f))
                    drawCircle(Color.White.copy(alpha = 0.8f), radius = r * 0.10f, center = Offset(cx - r * 0.08f, cy - r * 0.22f))
                    if (e.hp > 1) {
                        drawCircle(VaultPalette.Gold.copy(alpha = 0.75f), radius = r * 1.2f, center = Offset(cx, cy), style = Stroke(2f))
                    }
                }
                // Twin-Glow Plasma Laser Bolts
                bolts.forEach { b ->
                    val bx = b.x * w; val by = b.y * h
                    drawLine(VaultPalette.Gold.copy(alpha = 0.42f), Offset(bx, by + 4f), Offset(bx, by - 22f), strokeWidth = 11f, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(bx, by + 2f), Offset(bx, by - 20f), strokeWidth = 4f, cap = StrokeCap.Round)
                }
                // 4-Layer Swept-Wing Twin-Thruster Starfighter
                val sx = shipX * w; val sy = h * 0.87f; val sr = size.minDimension * 0.068f
                // Twin engine glow flames
                drawCircle(Color(0xFF38BDF8).copy(alpha = 0.55f), radius = sr * 0.42f, center = Offset(sx - sr * 0.35f, sy + sr * 0.72f))
                drawCircle(Color(0xFF38BDF8).copy(alpha = 0.55f), radius = sr * 0.42f, center = Offset(sx + sr * 0.35f, sy + sr * 0.72f))
                val ship = Path().apply {
                    moveTo(sx, sy - sr * 1.15f)
                    lineTo(sx - sr * 1.05f, sy + sr * 0.72f)
                    lineTo(sx - sr * 0.32f, sy + sr * 0.45f)
                    lineTo(sx, sy + sr * 0.70f)
                    lineTo(sx + sr * 0.32f, sy + sr * 0.45f)
                    lineTo(sx + sr * 1.05f, sy + sr * 0.72f)
                    close()
                }
                drawPath(ship, Brush.verticalGradient(listOf(Color.White, accent, Color(0xFF1E293B)), startY = sy - sr, endY = sy + sr))
                drawPath(ship, Color.White.copy(alpha = 0.85f), style = Stroke(2.2f))
                // Glowing cockpit canopy
                drawOval(Color(0xFF38BDF8), Offset(sx - sr * 0.18f, sy - sr * 0.45f), Size(sr * 0.36f, sr * 0.62f))
                drawCircle(Color.White.copy(alpha = 0.85f), radius = sr * 0.08f, center = Offset(sx - sr * 0.05f, sy - sr * 0.25f))
                drawJuiceParticles(blasts)
            }
        }
        Button(
            onClick = { running = !running },
            modifier = Modifier.fillMaxWidth().height(42.dp),
            shape = RoundedCornerShape(12.dp)
        ) { Text(if (running) "Pause Flight" else "🚀 Launch Wave (Drag Ship)", fontSize = 13.sp, fontWeight = FontWeight.Black) }
    }
}

// ==================== WAVE 3 ENGINE 3: ENDLESS LANE RUNNER (SWIPE LANES + COINS) ====================
private data class TrackItem(val lane: Int, val y: Float, val isCoin: Boolean)

@Composable
fun LaneRunnerEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    val laneCount = 4
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }
    var running by remember(game.id) { mutableStateOf(false) }
    var playerLane by remember(game.id) { mutableStateOf(1) }
    var score by remember(game.id) { mutableStateOf(0) }
    var items by remember(game.id) {
        mutableStateOf(listOf(TrackItem(0, 0.25f, false), TrackItem(2, 0.35f, true), TrackItem(3, 0.55f, false)))
    }
    val targetScore = 200 + level * 60

    LaunchedEffect(running, level, game.id) {
        var tick = 0
        while (running) {
            delay(18L)
            tick++
            val spd = 0.015f + (level * 0.0012f).coerceAtMost(0.012f)
            val next = items.map { it.copy(y = it.y + spd) }.filter { it.y < 1.08f }.toMutableList()
            if (tick % 22 == 0) {
                val rng = Random(game.number * 41 + level * 131 + tick * 19)
                val obsLane = rng.nextInt(laneCount)
                next += TrackItem(obsLane, -0.05f, isCoin = false)
                val coinLane = (obsLane + 1 + rng.nextInt(laneCount - 1)) % laneCount
                next += TrackItem(coinLane, -0.05f, isCoin = true)
            }
            var crashed = false
            val kept = mutableListOf<TrackItem>()
            for (it in next) {
                if (it.lane == playerLane && it.y in 0.77f..0.89f) {
                    if (it.isCoin) {
                        score += 20
                        store.playBubblePop()
                    } else crashed = true
                } else kept += it
            }
            items = kept
            if (tick % 10 == 0) score += 2
            if (crashed) {
                running = false
                store.updateVaultBestScore(game, score)
                store.recordVaultLoss(game, "Crashed! Distance Score: $score")
                items = emptyList(); score = 0
            } else if (score >= targetScore) {
                running = false
                store.recordVaultWin(game, score, "${game.title} Stage $level Complete!")
                level += 1; score = 0; items = emptyList()
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Score" to "$score / $targetScore", "Lane" to "${playerLane + 1} / $laneCount"))
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0E172A),
            border = BorderStroke(2.dp, accent.copy(alpha = 0.65f))
        ) {
            Canvas(
                modifier = Modifier.fillMaxSize()
                    .pointerInput(game.id) {
                        detectTapGestures { pt ->
                            val tappedLane = (pt.x / (size.width / laneCount)).toInt().coerceIn(0, laneCount - 1)
                            playerLane = tappedLane; store.playTap()
                        }
                    }
                    .pointerInput(game.id) {
                        var sx = 0f; var moved = false
                        detectDragGestures(
                            onDragStart = { sx = 0f; moved = false },
                            onDrag = { ch, amt ->
                                ch.consume(); sx += amt.x
                                if (!moved && abs(sx) > 28f) {
                                    moved = true
                                    playerLane = (playerLane + if (sx > 0) 1 else -1).coerceIn(0, laneCount - 1)
                                    store.playTap()
                                }
                            }
                        )
                    }
            ) {
                val w = size.width; val h = size.height; val lw = w / laneCount
                // Cyber-asphalt gradient highway
                drawRect(Brush.verticalGradient(listOf(Color(0xFF0A0F1F), Color(0xFF151E34), Color(0xFF0B0E18))))
                // Neon outer guardrails
                drawLine(accent.copy(alpha = 0.7f), Offset(6f, 0f), Offset(6f, h), strokeWidth = 4f)
                drawLine(accent.copy(alpha = 0.7f), Offset(w - 6f, 0f), Offset(w - 6f, h), strokeWidth = 4f)
                for (i in 1 until laneCount) {
                    var dashY = 0f
                    while (dashY < h) {
                        drawLine(Color.White.copy(alpha = 0.25f), Offset(i * lw, dashY), Offset(i * lw, dashY + 26f), strokeWidth = 3f, cap = StrokeCap.Round)
                        dashY += 52f
                    }
                }
                items.forEach { it ->
                    val cx = (it.lane + 0.5f) * lw; val cy = it.y * h
                    if (it.isCoin) {
                        val cr = lw * 0.24f
                        drawCircle(VaultPalette.Gold.copy(alpha = 0.32f), radius = cr * 1.45f, center = Offset(cx, cy))
                        drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFFEF08A), VaultPalette.Gold, Color(0xFFB45309)), center = Offset(cx - cr * 0.25f, cy - cr * 0.25f), radius = cr * 1.3f), radius = cr, center = Offset(cx, cy))
                        drawCircle(Color.White.copy(alpha = 0.85f), radius = cr * 0.28f, center = Offset(cx - cr * 0.28f, cy - cr * 0.28f))
                    } else {
                        val bw = lw * 0.72f; val bh = 38f
                        drawRoundRect(Color.Black.copy(alpha = 0.45f), Offset(cx - bw / 2f + 2f, cy - bh / 2f + 4f), Size(bw, bh), CornerRadius(11f, 11f))
                        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFCA5A5), VaultPalette.Coral, Color(0xFF991B1B))), Offset(cx - bw / 2f, cy - bh / 2f), Size(bw, bh), CornerRadius(11f, 11f))
                        drawRoundRect(Color.White.copy(alpha = 0.7f), Offset(cx - bw / 2f, cy - bh / 2f), Size(bw, bh), CornerRadius(11f, 11f), style = Stroke(2f))
                        drawRoundRect(VaultPalette.Gold.copy(alpha = 0.75f), Offset(cx - bw * 0.36f, cy - 4f), Size(bw * 0.72f, 8f), CornerRadius(4f, 4f))
                    }
                }
                // 4-Layer Neon Cyber-Racer with headlight cones & thruster flame
                val px = (playerLane + 0.5f) * lw; val py = h * 0.83f
                val rw = lw * 0.56f; val rh = 58f
                // Headlight beam cone
                val beam = Path().apply {
                    moveTo(px - rw * 0.35f, py - rh * 0.5f)
                    lineTo(px - rw * 0.75f, py - rh * 1.75f)
                    lineTo(px + rw * 0.75f, py - rh * 1.75f)
                    lineTo(px + rw * 0.35f, py - rh * 0.5f)
                    close()
                }
                drawPath(beam, Brush.verticalGradient(listOf(Color.Transparent, Color(0x4438BDF8)), startY = py - rh * 1.75f, endY = py - rh * 0.5f))
                // Exhaust glow
                drawCircle(VaultPalette.Gold.copy(alpha = 0.6f), radius = 14f, center = Offset(px, py + rh * 0.55f))
                drawRoundRect(Color.Black.copy(alpha = 0.5f), Offset(px - rw / 2f + 3f, py - rh / 2f + 5f), Size(rw, rh), CornerRadius(16f, 16f))
                drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.7f), accent, Color(0xFF0F172A))), Offset(px - rw / 2f, py - rh / 2f), Size(rw, rh), CornerRadius(16f, 16f))
                drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(px - rw / 2f, py - rh / 2f), Size(rw, rh), CornerRadius(16f, 16f), style = Stroke(2.2f))
                drawRoundRect(Color(0xFF0B0E14), Offset(px - rw * 0.32f, py - rh * 0.24f), Size(rw * 0.64f, rh * 0.36f), CornerRadius(8f, 8f))
            }
        }
        Button(
            onClick = { running = !running },
            modifier = Modifier.fillMaxWidth().height(42.dp),
            shape = RoundedCornerShape(12.dp)
        ) { Text(if (running) "Pause Sprint" else "▶ Start Sprint (Swipe or Tap Lanes)", fontSize = 12.5.sp, fontWeight = FontWeight.Black) }
    }
}

// ==================== WAVE 3 ENGINE 4: BUBBLE POP CANNON (DRAG AIM LASER + MATCH-3 CLUSTERS) ====================
@Composable
fun BubbleCannonEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    val colors = remember(game.id) { listOf(accent, VaultPalette.Gold, VaultPalette.Sky, VaultPalette.Pink, VaultPalette.Emerald) }
    val cols = 8; val rows = 9
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    fun makeGrid(lv: Int): List<List<Int>> {
        val rng = Random(game.variantIndex * 53 + lv * 29 + 7)
        val filledRows = (4 + (lv % 2)).coerceAtMost(5)
        return List(rows) { r -> List(cols) { c -> if (r < filledRows) rng.nextInt(colors.size) else -1 } }
    }

    var grid by remember(game.id, level) { mutableStateOf(makeGrid(level)) }
    var aimAngle by remember(game.id) { mutableStateOf(-PI / 2.0) }
    var shooterColor by remember(game.id) { mutableStateOf(0) }
    var score by remember(game.id) { mutableStateOf(0) }
    var shots by remember(game.id) { mutableStateOf(0) }

    fun fireBubble() {
        val dx = cos(aimAngle).toFloat() * 0.025f
        val dy = sin(aimAngle).toFloat() * 0.025f
        var bx = 0.5f; var by = 0.88f; var vx = dx
        var landR = 0; var landC = (cols / 2)
        val cellW = 1f / cols; val cellH = 0.088f
        for (step in 0 until 85) {
            bx += vx; by += dy
            if (bx < 0.04f) { bx = 0.04f; vx = abs(vx) }
            if (bx > 0.96f) { bx = 0.96f; vx = -abs(vx) }
            val r = ((by - 0.04f) / cellH).toInt().coerceIn(0, rows - 1)
            val c = (bx / cellW).toInt().coerceIn(0, cols - 1)
            if (r == 0 || (r > 0 && grid[r - 1][c] >= 0) || grid[r][c] >= 0) {
                landR = if (grid[r][c] >= 0) (r + 1).coerceAtMost(rows - 1) else r
                landC = c
                break
            }
            landR = r; landC = c
        }
        val next = grid.map { it.toMutableList() }
        next[landR][landC] = shooterColor

        // Flood-fill matching cluster
        val visited = mutableSetOf<Pair<Int, Int>>()
        val q = ArrayDeque<Pair<Int, Int>>()
        q.add(landR to landC); visited.add(landR to landC)
        while (q.isNotEmpty()) {
            val (cr, cc) = q.removeFirst()
            for ((dr, dc) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
                val nr = cr + dr; val nc = cc + dc
                if (nr in 0 until rows && nc in 0 until cols && (nr to nc) !in visited && next[nr][nc] == shooterColor) {
                    visited.add(nr to nc); q.add(nr to nc)
                }
            }
        }
        if (visited.size >= 3) {
            visited.forEach { (r, c) -> next[r][c] = -1 }
            score += visited.size * 30
            store.playBubblePop()
        } else store.playClack()

        grid = next
        shots++
        shooterColor = Random(game.number * 37 + level * 83 + shots * 17).nextInt(colors.size)
        val remaining = next.sumOf { row -> row.count { it >= 0 } }
        if (remaining == 0) {
            store.recordVaultWin(game, score + 150, "${game.title} Sky Cleared!")
            level += 1; grid = makeGrid(level)
        } else if (next.last().any { it >= 0 }) {
            store.recordVaultLoss(game, "Bubbles Reached Cannon! Score: $score")
            grid = makeGrid(level); score = 0
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Level" to "Lv.$level", "Score" to "$score", "Left" to "${grid.sumOf { r -> r.count { it >= 0 } }}"))
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0A1328),
            border = BorderStroke(2.dp, accent.copy(alpha = 0.65f)),
            shadowElevation = 10.dp
        ) {
            Canvas(
                modifier = Modifier.fillMaxSize().pointerInput(game.id, level) {
                    detectDragGestures(
                        onDrag = { ch, _ ->
                            ch.consume()
                            val dx = ch.position.x - size.width / 2f
                            val dy = ch.position.y - size.height * 0.90f
                            aimAngle = atan2(dy.toDouble(), dx.toDouble()).coerceIn(-PI + 0.25, -0.25)
                        },
                        onDragEnd = { fireBubble() }
                    )
                }
            ) {
                val w = size.width; val h = size.height
                drawRect(Brush.verticalGradient(listOf(Color(0xFF132245), Color(0xFF0A1124), Color(0xFF070B16))))
                val cw = w / cols; val ch = h * 0.088f; val r = minOf(cw, ch) * 0.45f
                fun drawGlassBubble(cx: Float, cy: Float, rad: Float, col: Color) {
                    drawCircle(Color.Black.copy(alpha = 0.36f), radius = rad * 1.02f, center = Offset(cx + 2f, cy + 3.5f))
                    drawCircle(
                        com.topgames.ui.SafeBrush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.85f), col, col.copy(alpha = 0.72f), Color(0xFF090D18)),
                            center = Offset(cx - rad * 0.30f, cy - rad * 0.32f),
                            radius = rad * 1.38f
                        ),
                        radius = rad,
                        center = Offset(cx, cy)
                    )
                    drawCircle(Color.White.copy(alpha = 0.45f), radius = rad, center = Offset(cx, cy), style = Stroke(1.6f))
                    drawCircle(Color.White.copy(alpha = 0.82f), radius = rad * 0.24f, center = Offset(cx - rad * 0.30f, cy - rad * 0.30f))
                }
                for (row in 0 until rows) for (col in 0 until cols) {
                    val idx = grid[row][col]
                    if (idx >= 0) {
                        val cx = (col + 0.5f) * cw + if (row % 2 == 1) cw * 0.12f else 0f
                        val cy = h * 0.04f + (row + 0.5f) * ch
                        drawGlassBubble(cx, cy, r, colors[idx])
                    }
                }
                // Glowing multi-bounce laser sight
                val sx = w / 2f; val sy = h * 0.90f
                var lx = sx; var ly = sy; var vx = cos(aimAngle).toFloat() * 18f; val vy = sin(aimAngle).toFloat() * 18f
                for (step in 1..22) {
                    lx += vx; ly += vy
                    if (lx < 16f) { lx = 16f; vx = abs(vx) }
                    if (lx > w - 16f) { lx = w - 16f; vx = -abs(vx) }
                    if (ly < 24f) break
                    val a = (0.85f - step * 0.028f).coerceAtLeast(0.15f)
                    drawCircle(colors[shooterColor].copy(alpha = a * 0.5f), radius = 7f, center = Offset(lx, ly))
                    drawCircle(Color.White.copy(alpha = a), radius = 3.2f, center = Offset(lx, ly))
                }
                // Sculpted Brass/Neon Turret Base + Loaded Glass Orb
                drawCircle(colors[shooterColor].copy(alpha = 0.30f), radius = r * 1.85f, center = Offset(sx, sy))
                drawCircle(Color(0xFF1E293B), radius = r * 1.52f, center = Offset(sx, sy))
                drawCircle(VaultPalette.Gold.copy(alpha = 0.78f), radius = r * 1.52f, center = Offset(sx, sy), style = Stroke(3f))
                drawGlassBubble(sx, sy, r * 1.18f, colors[shooterColor])
            }
        }
        Button(onClick = { fireBubble() }, modifier = Modifier.fillMaxWidth().height(42.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Drag to Aim & Release (or Tap Fire)", fontSize = 12.5.sp, fontWeight = FontWeight.Black)
        }
    }
}

// ==================== WAVE 3 ENGINE 5: BALLZ NUMBERED BRICK VOLLEY ====================
private data class NumBrick(val col: Int, val row: Int, val hp: Int)
private data class VolleyBall(val x: Float, val y: Float, val vx: Float, val vy: Float)

@Composable
fun BallzBounceEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    val cols = 6; val maxRow = 7
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }
    var turn by remember(game.id, level) { mutableStateOf(1) }
    var score by remember(game.id) { mutableStateOf(0) }
    var aimAngle by remember(game.id) { mutableStateOf(-PI / 2.0) }
    var firing by remember(game.id) { mutableStateOf(false) }

    fun spawnRow(rowNum: Int, hpVal: Int): List<NumBrick> {
        val rng = Random(game.variantIndex * 67 + level * 19 + hpVal * 11)
        return (0 until cols).filter { rng.nextInt(100) < 62 }.ifEmpty { listOf(2, 3) }.map { NumBrick(it, rowNum, hpVal) }
    }

    var bricks by remember(game.id, level) { mutableStateOf(spawnRow(1, 2) + spawnRow(2, 1)) }
    var balls by remember(game.id) { mutableStateOf<List<VolleyBall>>(emptyList()) }

    LaunchedEffect(firing, game.id) {
        if (!firing) return@LaunchedEffect
        val ballCount = (2 + turn).coerceAtMost(14)
        val vx0 = cos(aimAngle).toFloat() * 0.024f
        val vy0 = sin(aimAngle).toFloat() * 0.024f
        val active = mutableListOf<VolleyBall>()
        var spawned = 0
        var tick = 0
        while (spawned < ballCount || active.isNotEmpty()) {
            delay(16L)
            tick++
            if (spawned < ballCount && tick % 4 == 1) {
                active += VolleyBall(0.5f, 0.88f, vx0, vy0)
                spawned++
            }
            val bw = 1f / cols; val bh = 0.095f; val topM = 0.06f
            val curBricks = bricks.toMutableList()
            val iter = active.listIterator()
            while (iter.hasNext()) {
                var b = iter.next()
                var nx = b.x + b.vx; var ny = b.y + b.vy; var vx = b.vx; var vy = b.vy
                if (nx < 0.03f) { nx = 0.03f; vx = abs(vx) }
                if (nx > 0.97f) { nx = 0.97f; vx = -abs(vx) }
                if (ny < 0.03f) { ny = 0.03f; vy = abs(vy) }
                val hitIdx = curBricks.indexOfFirst { br ->
                    nx in (br.col * bw)..((br.col + 1) * bw) && ny in (topM + br.row * bh)..(topM + (br.row + 1) * bh)
                }
                if (hitIdx >= 0) {
                    val br = curBricks[hitIdx]
                    if (br.hp > 1) curBricks[hitIdx] = br.copy(hp = br.hp - 1) else curBricks.removeAt(hitIdx)
                    vy = -vy; score += 10; store.playTap()
                }
                if (ny > 0.94f) iter.remove() else iter.set(VolleyBall(nx, ny, vx, vy))
            }
            bricks = curBricks
            balls = active.toList()
        }
        // Advance rows down
        val shifted = bricks.map { it.copy(row = it.row + 1) } + spawnRow(1, turn + level)
        bricks = shifted; turn++; firing = false
        if (turn >= 10) {
            store.recordVaultWin(game, score + 140, "${game.title} Lv.$level Mastered!")
            level += 1; turn = 1; bricks = spawnRow(1, 2)
        } else if (shifted.any { it.row >= maxRow }) {
            store.recordVaultLoss(game, "Blocks Reached Floor! Score: $score")
            turn = 1; score = 0; bricks = spawnRow(1, 2)
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Level" to "Lv.$level", "Volley" to "${(2 + turn).coerceAtMost(14)} Balls", "Score" to "$score"))
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0B1020),
            border = BorderStroke(2.dp, accent.copy(alpha = 0.65f)),
            shadowElevation = 10.dp
        ) {
            Canvas(
                modifier = Modifier.fillMaxSize().pointerInput(game.id, firing) {
                    detectDragGestures(
                        onDrag = { ch, _ ->
                            if (firing) return@detectDragGestures
                            ch.consume()
                            val dx = ch.position.x - size.width / 2f
                            val dy = ch.position.y - size.height * 0.88f
                            aimAngle = atan2(dy.toDouble(), dx.toDouble()).coerceIn(-PI + 0.25, -0.25)
                        },
                        onDragEnd = { if (!firing) firing = true }
                    )
                }
            ) {
                val w = size.width; val h = size.height; val bw = w / cols; val bh = h * 0.095f; val topM = h * 0.06f
                drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF19223B), Color(0xFF0A0F1D)), center = Offset(w * 0.5f, h * 0.4f), radius = maxOf(w, h) * 0.8f))
                bricks.forEach { br ->
                    val col = if (br.hp >= 6) VaultPalette.Coral else if (br.hp >= 3) VaultPalette.Gold else accent
                    val bx = br.col * bw + 4f; val by = topM + br.row * bh + 4f
                    val brickW = bw - 8f; val brickH = bh - 8f
                    // 1. Cast shadow
                    drawRoundRect(Color.Black.copy(alpha = 0.42f), Offset(bx + 2f, by + 4f), Size(brickW, brickH), CornerRadius(11f, 11f))
                    // 2. Vertical bevel gradient
                    drawRoundRect(Brush.verticalGradient(listOf(col, col.copy(alpha = 0.7f)), startY = by, endY = by + brickH), Offset(bx, by), Size(brickW, brickH), CornerRadius(11f, 11f))
                    // 3. Top gloss bar + glowing rim
                    drawRoundRect(Color.White.copy(alpha = 0.34f), Offset(bx + 4f, by + 3f), Size(brickW - 8f, brickH * 0.28f), CornerRadius(6f, 6f))
                    drawRoundRect(Color.White.copy(alpha = 0.72f), Offset(bx, by), Size(brickW, brickH), CornerRadius(11f, 11f), style = Stroke(1.8f))
                    // 4. Tactile HP pip cluster (up to 6 bright gems)
                    val pips = br.hp.coerceIn(1, 6)
                    val cx = bx + brickW / 2f; val cy = by + brickH * 0.58f
                    val spread = (pips - 1) * 7f
                    for (p in 0 until pips) {
                        drawCircle(Color.White, radius = 3.2f, center = Offset(cx - spread / 2f + p * 7f, cy))
                    }
                }
                if (!firing) {
                    val sx = w / 2f; val sy = h * 0.88f
                    for (k in 1..15) {
                        val px = sx + cos(aimAngle).toFloat() * k * 18f
                        val py = sy + sin(aimAngle).toFloat() * k * 18f
                        if (px in 12f..(w - 12f) && py > 18f) {
                            drawCircle(accent.copy(alpha = 0.45f), radius = 6.5f, center = Offset(px, py))
                            drawCircle(Color.White.copy(alpha = 0.85f), radius = 3f, center = Offset(px, py))
                        }
                    }
                    drawCircle(accent.copy(alpha = 0.4f), radius = 18f, center = Offset(sx, sy))
                    drawCircle(Color.White, radius = 10.5f, center = Offset(sx, sy))
                }
                balls.forEach { b ->
                    val bp = Offset(b.x * w, b.y * h)
                    drawCircle(accent.copy(alpha = 0.45f), radius = 14f, center = bp)
                    drawCircle(Color.White, radius = 8f, center = bp)
                }
            }
        }
        Button(onClick = { if (!firing) firing = true }, enabled = !firing, modifier = Modifier.fillMaxWidth().height(42.dp), shape = RoundedCornerShape(12.dp)) {
            Text(if (firing) "Volley Bouncing…" else "Drag Aim & Launch Volley", fontSize = 12.5.sp, fontWeight = FontWeight.Black)
        }
    }
}

// ==================== WAVE 3 ENGINE 6: MAZE PELLET CHASE (SWIPE 4-WAY + PATROL BOTS) ====================
@Composable
fun MazeChaseEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    val dim = 9
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    fun makeWalls(lv: Int): Set<Pair<Int, Int>> {
        val base = mutableSetOf(
            1 to 1, 1 to 2, 1 to 6, 1 to 7,
            3 to 1, 3 to 3, 3 to 5, 3 to 7,
            5 to 1, 5 to 3, 5 to 5, 5 to 7,
            7 to 1, 7 to 2, 7 to 6, 7 to 7
        )
        if ((lv + game.variantIndex) % 2 == 1) { base.remove(3 to 3); base.add(4 to 4) }
        return base
    }

    val walls = remember(game.id, level) { makeWalls(level) }
    var player by remember(game.id, level) { mutableStateOf(4 to 0) }
    var dir by remember(game.id, level) { mutableStateOf(0 to 1) }
    var ghosts by remember(game.id, level) { mutableStateOf(listOf(0 to 8, 8 to 8)) }
    var pellets by remember(game.id, level) {
        mutableStateOf(buildSet {
            for (r in 0 until dim) for (c in 0 until dim) if ((r to c) !in walls && (r to c) != (4 to 0)) add(r to c)
        })
    }
    var running by remember(game.id) { mutableStateOf(false) }
    var score by remember(game.id) { mutableStateOf(0) }

    LaunchedEffect(running, level, game.id) {
        var tick = 0
        while (running) {
            delay((215L - level * 8L).coerceAtLeast(115L))
            tick++
            val nr = (player.first + dir.first).coerceIn(0, dim - 1)
            val nc = (player.second + dir.second).coerceIn(0, dim - 1)
            if ((nr to nc) !in walls) {
                player = nr to nc
                if (player in pellets) {
                    pellets = pellets - player
                    score += 15
                    store.playTap()
                }
            }
            if (tick % 2 == 0) {
                val rng = Random(game.number * 53 + level * 71 + tick * 23)
                ghosts = ghosts.map { g ->
                    val opts = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
                        .map { (dr, dc) -> (g.first + dr) to (g.second + dc) }
                        .filter { (r, c) -> r in 0 until dim && c in 0 until dim && (r to c) !in walls }
                    if (opts.isEmpty()) g
                    else if (rng.nextInt(100) < 60) opts.minBy { abs(it.first - player.first) + abs(it.second - player.second) }
                    else opts[rng.nextInt(opts.size)]
                }
            }
            if (player in ghosts) {
                running = false
                store.updateVaultBestScore(game, score)
                store.recordVaultLoss(game, "Caught in Maze! Score: $score")
                player = 4 to 0; ghosts = listOf(0 to 8, 8 to 8)
            } else if (pellets.isEmpty()) {
                running = false
                store.recordVaultWin(game, score + 150, "${game.title} Maze Lv.$level Cleared!")
                level += 1
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Maze" to "Lv.$level", "Score" to "$score", "Pellets" to "${pellets.size}"))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 390.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF070B18),
                border = BorderStroke(2.dp, accent.copy(alpha = 0.7f))
            ) {
                Canvas(
                    modifier = Modifier.fillMaxSize().pointerInput(game.id) {
                        var sx = 0f; var sy = 0f; var fired = false
                        detectDragGestures(
                            onDragStart = { sx = 0f; sy = 0f; fired = false },
                            onDrag = { ch, amt ->
                                ch.consume(); sx += amt.x; sy += amt.y
                                if (!fired && (abs(sx) > 22f || abs(sy) > 22f)) {
                                    fired = true
                                    dir = if (abs(sx) > abs(sy)) (0 to if (sx > 0) 1 else -1) else ((if (sy > 0) 1 else -1) to 0)
                                    if (!running) running = true
                                }
                            }
                        )
                    }
                ) {
                    val cell = size.width / dim
                    walls.forEach { (r, c) ->
                        drawRoundRect(accent.copy(alpha = 0.35f), Offset(c * cell + 2f, r * cell + 2f), Size(cell - 4f, cell - 4f), CornerRadius(6f, 6f))
                        drawRoundRect(accent, Offset(c * cell + 2f, r * cell + 2f), Size(cell - 4f, cell - 4f), CornerRadius(6f, 6f), style = Stroke(2f))
                    }
                    pellets.forEach { (r, c) ->
                        drawCircle(VaultPalette.Gold, radius = cell * 0.14f, center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell))
                    }
                    ghosts.forEachIndexed { idx, (r, c) ->
                        val col = if (idx == 0) VaultPalette.Coral else VaultPalette.Pink
                        drawCircle(col, radius = cell * 0.36f, center = Offset((c + 0.5f) * cell, (r + 0.5f) * cell))
                        drawCircle(Color.White, radius = cell * 0.09f, center = Offset((c + 0.38f) * cell, (r + 0.44f) * cell))
                        drawCircle(Color.White, radius = cell * 0.09f, center = Offset((c + 0.62f) * cell, (r + 0.44f) * cell))
                    }
                    drawCircle(VaultPalette.Gold, radius = cell * 0.38f, center = Offset((player.second + 0.5f) * cell, (player.first + 0.5f) * cell))
                }
            }
        }
        Button(onClick = { running = !running }, modifier = Modifier.fillMaxWidth().height(42.dp), shape = RoundedCornerShape(12.dp)) {
            Text(if (running) "Pause Maze" else "▶ Start Maze (Swipe Any Direction)", fontSize = 12.5.sp, fontWeight = FontWeight.Black)
        }
    }
}
