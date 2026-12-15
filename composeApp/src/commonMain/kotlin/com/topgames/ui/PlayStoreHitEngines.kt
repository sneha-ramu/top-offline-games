package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// =====================================================================================
// PLAY STORE TOP-CHARTS HIT ENGINES (5 Brand-New 60fps Flagships):
//   1. Piano Tiles Rhythm   (Magic Tiles 3 style — 4-lane neon piano rhythm)
//   2. Hill Climb Buggy     (Hill Climb Racing style — 2D suspension hill climber)
//   3. Slingshot Fortress   (Angry Birds 2 style — pull-back parabolic physics siege)
//   4. Crosswalk Hop        (Crossy Road style — endless highway & river log hopper)
//   5. Crowd Gate Rush      (Mob Control style — multiplier gate swarm cannon)
// =====================================================================================

// =====================================================================================
// 1. PIANO TILES RHYTHM
// =====================================================================================

private data class PsPianoTile(val id: Int, val lane: Int, val y: Float, val isGold: Boolean = false, val hit: Boolean = false)

@Composable
fun PianoTilesRhythmEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val targetNotes = (22 + activeLevel * 5).coerceAtMost(60)
    val baseSpeed = (0.36f + activeLevel * 0.032f).coerceAtMost(0.88f) // normalized screen-heights/sec

    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var running by remember(matchKey) { mutableStateOf(false) }
    var finished by remember(matchKey) { mutableStateOf(false) }
    var tiles by remember(matchKey) {
        mutableStateOf(
            listOf(
                PsPianoTile(1, 1, 0.12f, isGold = false),
                PsPianoTile(2, 2, 0.34f, isGold = true),
                PsPianoTile(3, 0, 0.56f, isGold = false),
                PsPianoTile(4, 3, 0.72f, isGold = false)
            )
        )
    }
    var nextId by remember(matchKey) { mutableStateOf(5) }
    var hits by remember(matchKey) { mutableStateOf(0) }
    var streak by remember(matchKey) { mutableStateOf(0) }
    var score by remember(matchKey) { mutableStateOf(0) }
    var lives by remember(matchKey) { mutableStateOf(3) }
    var flashLane by remember(matchKey) { mutableStateOf(-1) }

    LaunchedEffect(matchKey, running, finished) {
        if (!running || finished) return@LaunchedEffect
        val rnd = Random(activeLevel * 71 + roundIdx * 19 + 11)
        var lastLane = 3
        while (running && !finished) {
            delay(16L)
            val dt = 0.016f
            val speed = baseSpeed * (1f + (hits.toFloat() / targetNotes) * 0.25f)
            var missed = 0
            val moved = tiles.mapNotNull { t ->
                val ny = t.y + speed * dt
                if (ny > 1.05f) {
                    if (!t.hit) missed++
                    null
                } else t.copy(y = ny)
            }.toMutableList()

            if (missed > 0) {
                lives = (lives - missed).coerceAtLeast(0)
                streak = 0
                store.playError()
                if (lives <= 0 && !finished) {
                    finished = true
                    running = false
                    store.recordVaultLoss(game, "Tempo Dropped", "Hit $hits/$targetNotes notes. Try again!")
                }
            }

            val topY = moved.minOfOrNull { it.y } ?: 1f
            if (topY > 0.21f && !finished) {
                var lane = rnd.nextInt(4)
                if (lane == lastLane) lane = (lane + 1 + rnd.nextInt(3)) % 4
                lastLane = lane
                moved += PsPianoTile(nextId++, lane, -0.14f, isGold = nextId % 6 == 0)
            }
            tiles = moved
        }
    }

    fun tapLane(lane: Int) {
        if (finished) return
        if (!running) running = true
        flashLane = lane
        val candidate = tiles.filter { !it.hit && it.lane == lane && it.y in 0.42f..1.02f }.maxByOrNull { it.y }
        if (candidate != null) {
            tiles = tiles.map { if (it.id == candidate.id) it.copy(hit = true) else it }
            hits++
            streak++
            score += (if (candidate.isGold) 35 else 20) + streak * 2
            store.playSwipeNote(lane * 2 + (hits % 3))
            if (streak == 10) store.speakPraise("Sweet!")
            else if (streak == 20) store.speakPraise("Perfect!")
            if (hits >= targetNotes && !finished) {
                finished = true
                running = false
                store.recordVaultWin(game, score + lives * 50, "Played all $targetNotes notes with max streak $streak!")
            }
        } else {
            lives = (lives - 1).coerceAtLeast(0)
            streak = 0
            store.playError()
            if (lives <= 0 && !finished) {
                finished = true
                running = false
                store.recordVaultLoss(game, "Wrong Key!", "Hit $hits/$targetNotes notes. Watch the lane!")
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Notes" to "$hits/$targetNotes",
            "Streak" to "×$streak",
            "Hearts" to "♥".repeat(lives) + "♡".repeat((3 - lives).coerceAtLeast(0))
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Tempo",
            right = "Score $score",
            progress = hits.toFloat() / targetNotes
        )

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0A0E1A),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Box(Modifier.fillMaxSize()) {
                // 4 interactive piano lanes
                Row(Modifier.fillMaxSize()) {
                    for (lane in 0 until 4) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(
                                    if (flashLane == lane) VaultPalette.Sky.copy(alpha = 0.14f)
                                    else if (lane % 2 == 0) Color(0xFF0D1424) else Color(0xFF10192E)
                                )
                                .pointerInput(matchKey, lane) {
                                    detectTapGestures(onPress = { tapLane(lane) })
                                }
                        )
                    }
                }

                // Falling tiles & golden strike line
                Canvas(Modifier.fillMaxSize()) {
                    val laneW = size.width / 4f
                    val tileH = size.height * 0.17f
                    // Lane dividers
                    for (i in 1..3) {
                        drawLine(Color.White.copy(alpha = 0.12f), Offset(laneW * i, 0f), Offset(laneW * i, size.height), strokeWidth = 2f)
                    }
                    // Golden strike zone band
                    val strikeY = size.height * 0.82f
                    drawRect(
                        color = VaultPalette.Gold.copy(alpha = 0.14f),
                        topLeft = Offset(0f, strikeY - tileH * 0.45f),
                        size = Size(size.width, tileH * 0.9f)
                    )
                    drawLine(VaultPalette.Gold, Offset(0f, strikeY), Offset(size.width, strikeY), strokeWidth = 3f)

                    // Falling piano notes
                    tiles.forEach { t ->
                        val left = t.lane * laneW + 6f
                        val top = t.y * size.height - tileH / 2f
                        val col = when {
                            t.hit -> Color(0xFF34D399).copy(alpha = 0.35f)
                            t.isGold -> VaultPalette.Gold
                            else -> Color(0xFF1E293B)
                        }
                        drawRoundRect(
                            color = col,
                            topLeft = Offset(left, top),
                            size = Size(laneW - 12f, tileH),
                            cornerRadius = CornerRadius(14f, 14f)
                        )
                        drawRoundRect(
                            color = if (t.hit) Color(0xFF34D399) else if (t.isGold) Color.White else VaultPalette.Sky.copy(alpha = 0.85f),
                            topLeft = Offset(left, top),
                            size = Size(laneW - 12f, tileH),
                            cornerRadius = CornerRadius(14f, 14f),
                            style = Stroke(width = 3f)
                        )
                    }
                }

                if (!running && !finished) {
                    Surface(
                        onClick = { running = true; store.playTap() },
                        shape = CircleShape,
                        color = VaultPalette.Gold,
                        shadowElevation = 10.dp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)
                    ) {
                        Text(
                            "▶ TAP ANY TILE TO START",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF0B0E14),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            maxLines = 1, softWrap = false
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton(if (running) "Pause" else "Play", if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, Modifier.weight(1f), enabled = !finished) {
                running = !running; store.playTap()
            }
            B5PrimaryButton("Restart", Icons.Rounded.Refresh, Modifier.weight(1f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// 2. HILL CLIMB BUGGY
// =====================================================================================

private fun psHillHeight(x: Float, seed: Int): Float {
    val p = seed * 0.7f
    return 0.62f + 0.10f * sin(x * 0.0085f + p) + 0.055f * cos(x * 0.021f + p * 1.4f)
}

@Composable
fun HillClimbBuggyEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val goalMeters = 180 + activeLevel * 45
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var carX by remember(matchKey) { mutableStateOf(0f) }
    var velX by remember(matchKey) { mutableStateOf(0f) }
    var fuel by remember(matchKey) { mutableStateOf(100f) }
    var coins by remember(matchKey) { mutableStateOf(0) }
    var gasDown by remember(matchKey) { mutableStateOf(false) }
    var brakeDown by remember(matchKey) { mutableStateOf(false) }
    var collectedCoins by remember(matchKey) { mutableStateOf<Set<Int>>(emptySet()) }
    var collectedFuel by remember(matchKey) { mutableStateOf<Set<Int>>(emptySet()) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val meters = (carX / 12f).toInt().coerceAtLeast(0)

    LaunchedEffect(matchKey, finished) {
        while (!finished) {
            delay(16L)
            val dt = 0.016f
            val h1 = psHillHeight(carX, activeLevel)
            val h2 = psHillHeight(carX + 18f, activeLevel)
            val slope = (h2 - h1) * 14f // positive = downhill
            var acc = slope * 210f
            if (gasDown && fuel > 0f) {
                acc += 320f
                fuel = (fuel - 6.8f * dt).coerceAtLeast(0f)
            } else if (brakeDown) {
                acc -= 260f
            } else {
                fuel = (fuel - 1.6f * dt).coerceAtLeast(0f)
            }
            velX = (velX + acc * dt) * 0.985f
            velX = velX.coerceIn(-120f, 340f)
            carX = (carX + velX * dt).coerceAtLeast(0f)

            // Coin pickups every 95px
            val cIdx = (carX / 95f).toInt()
            if (cIdx >= 1 && cIdx !in collectedCoins && abs(carX - cIdx * 95f) < 34f) {
                collectedCoins = collectedCoins + cIdx
                coins += 25
                store.playChipClink()
            }
            // Fuel canisters every 420px
            val fIdx = (carX / 420f).toInt()
            if (fIdx >= 1 && fIdx !in collectedFuel && abs(carX - fIdx * 420f) < 38f) {
                collectedFuel = collectedFuel + fIdx
                fuel = 100f
                store.playGood()
            }

            if (carX / 12f >= goalMeters && !finished) {
                finished = true
                store.recordVaultWin(game, 320 + coins + fuel.toInt() * 2, "Climbed ${goalMeters}m! Coins: $coins")
            } else if (fuel <= 0f && abs(velX) < 6f && !finished) {
                finished = true
                store.recordVaultLoss(game, "Out of Fuel!", "Reached ${meters}m / ${goalMeters}m. Grab red fuel cans!")
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Dist" to "${meters}m/${goalMeters}m",
            "Fuel" to "${fuel.toInt()}%",
            "Coins" to "$coins"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Hills",
            right = "Hold GAS to Climb",
            progress = (meters.toFloat() / goalMeters).coerceIn(0.03f, 1f)
        )

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0EA5E9),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // Sunset mountain sky
                drawRect(Brush.verticalGradient(listOf(Color(0xFF1E3A8A), Color(0xFF38BDF8), Color(0xFFFDE68A))))
                val camX = carX - size.width * 0.28f

                // Rolling hill terrain
                val path = Path().apply {
                    moveTo(0f, size.height)
                    var sx = 0f
                    while (sx <= size.width + 12f) {
                        val wx = camX + sx
                        val wy = psHillHeight(wx, activeLevel) * size.height
                        lineTo(sx, wy)
                        sx += 10f
                    }
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(path, Brush.verticalGradient(listOf(Color(0xFF15803D), Color(0xFF713F12), Color(0xFF451A03))))

                // Grass crest ribbon
                var gx = 0f
                while (gx < size.width) {
                    val y1 = psHillHeight(camX + gx, activeLevel) * size.height
                    val y2 = psHillHeight(camX + gx + 12f, activeLevel) * size.height
                    drawLine(Color(0xFF4ADE80), Offset(gx, y1), Offset(gx + 12f, y2), strokeWidth = 7f, cap = StrokeCap.Round)
                    gx += 12f
                }

                // Coins & Fuel cans ahead
                val startC = ((camX / 95f).toInt()).coerceAtLeast(1)
                for (ci in startC..(startC + 8)) {
                    if (ci !in collectedCoins) {
                        val wx = ci * 95f
                        val sx = wx - camX
                        val sy = psHillHeight(wx, activeLevel) * size.height - 26f
                        if (sx in -20f..(size.width + 20f)) {
                            drawCircle(VaultPalette.Gold, radius = 12f, center = Offset(sx, sy))
                            drawCircle(Color(0xFFFEF08A), radius = 6f, center = Offset(sx - 2f, sy - 2f))
                        }
                    }
                }
                val startF = ((camX / 420f).toInt()).coerceAtLeast(1)
                for (fi in startF..(startF + 3)) {
                    if (fi !in collectedFuel) {
                        val wx = fi * 420f
                        val sx = wx - camX
                        val sy = psHillHeight(wx, activeLevel) * size.height - 32f
                        if (sx in -30f..(size.width + 30f)) {
                            drawRoundRect(Color(0xFFDC2626), Offset(sx - 13f, sy - 15f), Size(26f, 30f), CornerRadius(6f, 6f))
                            drawRoundRect(Color.White, Offset(sx - 6f, sy - 4f), Size(12f, 8f), CornerRadius(2f, 2f))
                        }
                    }
                }

                // Off-road Buggy
                val bx = carX - camX
                val by = psHillHeight(carX, activeLevel) * size.height - 24f
                // Chassis
                drawRoundRect(Color(0xFFEF4444), Offset(bx - 30f, by - 16f), Size(60f, 22f), CornerRadius(8f, 8f))
                drawRoundRect(VaultPalette.Gold, Offset(bx - 16f, by - 28f), Size(30f, 14f), CornerRadius(6f, 6f))
                // Wheels
                drawCircle(Color(0xFF0F172A), radius = 14f, center = Offset(bx - 18f, by + 10f))
                drawCircle(Color(0xFF94A3B8), radius = 6f, center = Offset(bx - 18f, by + 10f))
                drawCircle(Color(0xFF0F172A), radius = 14f, center = Offset(bx + 18f, by + 10f))
                drawCircle(Color(0xFF94A3B8), radius = 6f, center = Offset(bx + 18f, by + 10f))
            }
        }

        // Bottom-Center Brake + Gas Pedals
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (brakeDown) Color(0xFFDC2626) else Color(0xFF1E293B),
                border = BorderStroke(1.8.dp, Color(0xFFEF4444)),
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .pointerInput(matchKey) {
                        detectTapGestures(onPress = {
                            brakeDown = true
                            tryAwaitRelease()
                            brakeDown = false
                        })
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("BRAKE", fontSize = 14.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false)
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (gasDown) Color(0xFF16A34A) else Color(0xFF15803D),
                border = BorderStroke(1.8.dp, VaultPalette.Gold),
                modifier = Modifier
                    .weight(1.3f)
                    .height(54.dp)
                    .pointerInput(matchKey) {
                        detectTapGestures(onPress = {
                            gasDown = true
                            store.playTap()
                            tryAwaitRelease()
                            gasDown = false
                        })
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("GAS ▶▶", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false)
                }
            }
            B5PrimaryButton("New", Icons.Rounded.Refresh, Modifier.width(84.dp).height(54.dp)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// 3. SLINGSHOT FORTRESS
// =====================================================================================

private data class PsFortBlock(val id: Int, val x: Float, val y: Float, val w: Float, val h: Float, val isTarget: Boolean, val alive: Boolean = true)

private fun psFortressLayout(level: Int): List<PsFortBlock> {
    val out = ArrayList<PsFortBlock>()
    val cols = if (level <= 2) 2 else 3
    var id = 1
    for (c in 0 until cols) {
        val bx = 0.62f + c * 0.13f
        out += PsFortBlock(id++, bx, 0.74f, 0.09f, 0.11f, isTarget = false)
        out += PsFortBlock(id++, bx, 0.63f, 0.08f, 0.08f, isTarget = true)
        if (level >= 2 && c == 1) {
            out += PsFortBlock(id++, bx, 0.52f, 0.08f, 0.08f, isTarget = true)
        }
    }
    return out
}

@Composable
fun SlingshotFortressEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var blocks by remember(matchKey) { mutableStateOf(psFortressLayout(activeLevel)) }
    var shotsLeft by remember(matchKey) { mutableStateOf(5) }
    var pullVec by remember(matchKey) { mutableStateOf(Offset(-0.10f, 0.09f)) } // normalized pull offset
    var flying by remember(matchKey) { mutableStateOf(false) }
    var ballPos by remember(matchKey) { mutableStateOf(Offset(0.18f, 0.72f)) }
    var ballVel by remember(matchKey) { mutableStateOf(Offset.Zero) }
    var score by remember(matchKey) { mutableStateOf(0) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val targetsLeft = blocks.count { it.isTarget && it.alive }
    val totalTargets = blocks.count { it.isTarget }

    fun fireShot() {
        if (flying || finished || shotsLeft <= 0) return
        shotsLeft--
        ballPos = Offset(0.18f, 0.72f)
        ballVel = Offset((-pullVec.x * 6.8f).coerceIn(0.35f, 1.25f), (-pullVec.y * 6.8f).coerceIn(-1.25f, -0.15f))
        flying = true
        store.playChipClink()
    }

    LaunchedEffect(matchKey, flying, finished) {
        if (!flying || finished) return@LaunchedEffect
        while (flying && !finished) {
            delay(16L)
            val dt = 0.016f
            val nv = Offset(ballVel.x, ballVel.y + 1.35f * dt)
            val np = Offset(ballPos.x + nv.x * dt, ballPos.y + nv.y * dt)
            ballVel = nv
            ballPos = np

            var hitAny = false
            val nextBlocks = blocks.map { b ->
                if (b.alive && abs(np.x - b.x) < b.w * 0.65f && abs(np.y - b.y) < b.h * 0.65f) {
                    hitAny = true
                    score += if (b.isTarget) 150 else 50
                    b.copy(alive = false)
                } else b
            }
            if (hitAny) {
                blocks = nextBlocks
                store.playGood()
                ballVel = Offset(ballVel.x * 0.68f, ballVel.y * 0.68f)
                if (nextBlocks.none { it.isTarget && it.alive }) {
                    finished = true
                    flying = false
                    store.recordVaultWin(game, score + shotsLeft * 80, "Fortress toppled with $shotsLeft shots to spare!")
                    return@LaunchedEffect
                }
            }
            if (np.x > 1.05f || np.y > 0.88f) {
                flying = false
                ballPos = Offset(0.18f, 0.72f)
                if (shotsLeft <= 0 && blocks.any { it.isTarget && it.alive } && !finished) {
                    finished = true
                    store.recordVaultLoss(game, "Fortress Held!", "Adjust your arc and try again!")
                }
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Targets" to "${totalTargets - targetsLeft}/$totalTargets",
            "Shots" to "$shotsLeft",
            "Score" to "$score"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Siege",
            right = "Drag Left to Aim • Release to Fire",
            progress = (totalTargets - targetsLeft).toFloat() / totalTargets.coerceAtLeast(1)
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(matchKey, flying, finished) {
                    detectDragGestures(
                        onDrag = { change, drag ->
                            if (!flying && !finished) {
                                change.consume()
                                pullVec = Offset(
                                    (pullVec.x + drag.x / size.width).coerceIn(-0.18f, -0.04f),
                                    (pullVec.y + drag.y / size.height).coerceIn(0.02f, 0.18f)
                                )
                            }
                        },
                        onDragEnd = { fireShot() }
                    )
                },
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0F172A),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF1E3A8A), Color(0xFF38BDF8), Color(0xFFBAE6FD))))
                // Green hilltop ground
                drawRect(Color(0xFF16A34A), Offset(0f, size.height * 0.82f), Size(size.width, size.height * 0.18f))

                val anchor = Offset(size.width * 0.18f, size.height * 0.72f)
                // Wooden Y-slingshot
                drawLine(Color(0xFF78350F), Offset(anchor.x, size.height * 0.82f), anchor, strokeWidth = 10f, cap = StrokeCap.Round)
                drawLine(Color(0xFF92400E), anchor, Offset(anchor.x - 12f, anchor.y - 16f), strokeWidth = 7f, cap = StrokeCap.Round)
                drawLine(Color(0xFF92400E), anchor, Offset(anchor.x + 12f, anchor.y - 16f), strokeWidth = 7f, cap = StrokeCap.Round)

                // Dotted parabolic trajectory preview when aiming
                if (!flying && !finished) {
                    val vx = (-pullVec.x * 6.8f).coerceIn(0.35f, 1.25f)
                    val vy = (-pullVec.y * 6.8f).coerceIn(-1.25f, -0.15f)
                    for (step in 1..14) {
                        val t = step * 0.055f
                        val px = (0.18f + vx * t) * size.width
                        val py = (0.72f + vy * t + 0.5f * 1.35f * t * t) * size.height
                        if (py < size.height * 0.82f) {
                            drawCircle(Color.White.copy(alpha = 0.8f), radius = 4.5f, center = Offset(px, py))
                        }
                    }
                    val pullPt = Offset(anchor.x + pullVec.x * size.width, anchor.y + pullVec.y * size.height)
                    drawLine(Color(0xFF451A03), anchor, pullPt, strokeWidth = 5f)
                    drawCircle(Color(0xFFDC2626), radius = 15f, center = pullPt)
                    drawCircle(Color.White, radius = 4f, center = Offset(pullPt.x + 4f, pullPt.y - 4f))
                } else {
                    val pt = Offset(ballPos.x * size.width, ballPos.y * size.height)
                    drawCircle(Color(0xFFDC2626), radius = 15f, center = pt)
                }

                // Fortress blocks & crown targets
                blocks.filter { it.alive }.forEach { b ->
                    val cx = b.x * size.width; val cy = b.y * size.height
                    val bw = b.w * size.width; val bh = b.h * size.height
                    if (b.isTarget) {
                        drawCircle(VaultPalette.Gold, radius = bw * 0.55f, center = Offset(cx, cy))
                        drawCircle(Color(0xFF92400E), radius = bw * 0.55f, center = Offset(cx, cy), style = Stroke(3f))
                    } else {
                        drawRoundRect(Color(0xFFB45309), Offset(cx - bw / 2f, cy - bh / 2f), Size(bw, bh), CornerRadius(6f, 6f))
                        drawRoundRect(Color(0xFFFEF3C7).copy(alpha = 0.4f), Offset(cx - bw / 2f, cy - bh / 2f), Size(bw, bh), CornerRadius(6f, 6f), style = Stroke(2f))
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton("Launch!", Icons.Rounded.RocketLaunch, Modifier.weight(1.2f), enabled = !flying && !finished && shotsLeft > 0) {
                fireShot()
            }
            B5ToolButton("Reset", Icons.Rounded.Refresh, Modifier.weight(0.9f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// 4. CROSSWALK HOP (Crossy Road style)
// =====================================================================================

@Composable
fun CrosswalkHopEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val goalRows = 12 + activeLevel * 2
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var playerRow by remember(matchKey) { mutableStateOf(0) }
    var playerCol by remember(matchKey) { mutableStateOf(3) } // 0..6
    var tick by remember(matchKey) { mutableStateOf(0f) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    LaunchedEffect(matchKey, finished) {
        while (!finished) {
            delay(32L)
            tick += 0.032f * (1f + activeLevel * 0.12f)
            // Check traffic collision on road rows (rows % 3 != 0)
            if (playerRow in 1 until goalRows && playerRow % 3 != 0) {
                val dir = if (playerRow % 2 == 0) 1f else -1f
                val carX = ((tick * (1.8f + (playerRow % 3) * 0.4f) * dir + playerRow * 1.7f) % 7f + 7f) % 7f
                if (abs(carX - playerCol) < 0.72f) {
                    finished = true
                    store.playError()
                    store.recordVaultLoss(game, "Honk! Traffic Hit", "Crossed $playerRow/$goalRows lanes. Watch the cars!")
                }
            }
        }
    }

    fun hop(dr: Int, dc: Int) {
        if (finished) return
        val nr = (playerRow + dr).coerceIn(0, goalRows)
        val nc = (playerCol + dc).coerceIn(0, 6)
        playerRow = nr
        playerCol = nc
        store.playTap()
        if (nr >= goalRows && !finished) {
            finished = true
            store.playGood()
            store.recordVaultWin(game, 280 + goalRows * 18, "Safely crossed all $goalRows highway lanes!")
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Lane" to "$playerRow/$goalRows",
            "Tier" to diff.tier.label,
            "Lv" to "$activeLevel"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Crosswalk",
            right = "${(playerRow * 100) / goalRows}% Crossed",
            progress = playerRow.toFloat() / goalRows
        )

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF1E293B),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val visibleRows = 9
                val rowH = size.height / visibleRows
                val colW = size.width / 7f
                val baseRow = (playerRow - 2).coerceAtLeast(0)

                for (i in 0 until visibleRows) {
                    val r = baseRow + i
                    val topY = size.height - (i + 1) * rowH
                    val isFinish = r >= goalRows
                    val isSafe = r == 0 || r % 3 == 0 || isFinish
                    drawRect(
                        color = when {
                            isFinish -> VaultPalette.Gold
                            isSafe -> Color(0xFF16A34A)
                            else -> Color(0xFF334155)
                        },
                        topLeft = Offset(0f, topY),
                        size = Size(size.width, rowH)
                    )
                    if (!isSafe) {
                        // Dashed lane stripe
                        drawLine(
                            Color.White.copy(alpha = 0.35f),
                            Offset(0f, topY + rowH / 2f),
                            Offset(size.width, topY + rowH / 2f),
                            strokeWidth = 2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f))
                        )
                        // Moving cars
                        val dir = if (r % 2 == 0) 1f else -1f
                        val carCol = ((tick * (1.8f + (r % 3) * 0.4f) * dir + r * 1.7f) % 7f + 7f) % 7f
                        val cx = carCol * colW
                        val carColor = if (r % 2 == 0) Color(0xFFEF4444) else Color(0xFF38BDF8)
                        drawRoundRect(carColor, Offset(cx - colW * 0.45f, topY + rowH * 0.18f), Size(colW * 0.9f, rowH * 0.64f), CornerRadius(10f, 10f))
                    }
                    // Hero Chick
                    if (r == playerRow) {
                        val hx = (playerCol + 0.5f) * colW
                        val hy = topY + rowH / 2f
                        drawCircle(Color(0xFFFEF08A), radius = minOf(colW, rowH) * 0.36f, center = Offset(hx, hy))
                        drawCircle(Color(0xFFF97316), radius = 6f, center = Offset(hx, hy - 10f))
                    }
                }
            }
        }

        // Bottom-Center 1-Thumb Hop Controls
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Left", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, Modifier.weight(1f), enabled = !finished) { hop(0, -1) }
            B5PrimaryButton("HOP ▲", Icons.Rounded.KeyboardArrowUp, Modifier.weight(1.3f), enabled = !finished) { hop(1, 0) }
            B5ToolButton("Right", Icons.AutoMirrored.Rounded.KeyboardArrowRight, Modifier.weight(1f), enabled = !finished) { hop(0, 1) }
        }
    }
}

// =====================================================================================
// 5. CROWD GATE RUSH (Mob Control style)
// =====================================================================================

private data class PsSwarmUnit(val x: Float, val y: Float, val isBlue: Boolean, val multiplied: Boolean = false)

@Composable
fun CrowdGateRushEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val maxFortHp = 35 + activeLevel * 12
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var cannonX by remember(matchKey) { mutableStateOf(0.5f) }
    var gateX by remember(matchKey) { mutableStateOf(0.35f) }
    var fortHp by remember(matchKey) { mutableStateOf(maxFortHp) }
    var units by remember(matchKey) { mutableStateOf<List<PsSwarmUnit>>(emptyList()) }
    var firing by remember(matchKey) { mutableStateOf(true) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    LaunchedEffect(matchKey, finished) {
        var frame = 0
        while (!finished) {
            delay(28L)
            frame++
            gateX = 0.5f + 0.28f * sin(frame * 0.045f)

            val list = units.toMutableList()
            // Spawn blue squad from cannon
            if (firing && frame % 5 == 0 && list.size < 90) {
                list += PsSwarmUnit(cannonX + (Random.nextFloat() - 0.5f) * 0.04f, 0.86f, isBlue = true)
            }
            // Spawn red defender wave from enemy fortress
            if (frame % (16 - activeLevel.coerceAtMost(8)) == 0 && list.size < 90) {
                list += PsSwarmUnit(0.25f + Random.nextFloat() * 0.5f, 0.14f, isBlue = false)
            }

            val next = ArrayList<PsSwarmUnit>(list.size)
            for (u in list) {
                val ny = if (u.isBlue) u.y - 0.016f else u.y + 0.012f
                if (u.isBlue && !u.multiplied && ny in 0.48f..0.54f && abs(u.x - gateX) < 0.18f) {
                    // ×2 Multiplier Gate!
                    next += u.copy(y = ny, multiplied = true)
                    if (next.size < 95) next += u.copy(x = (u.x + 0.04f).coerceIn(0.1f, 0.9f), y = ny, multiplied = true)
                    store.playTap()
                } else if (u.isBlue && ny <= 0.12f) {
                    fortHp = (fortHp - 1).coerceAtLeast(0)
                    store.playChipClink()
                    if (fortHp <= 0 && !finished) {
                        finished = true
                        store.playGood()
                        store.recordVaultWin(game, 350 + activeLevel * 40, "Enemy fortress overwhelmed by your swarm!")
                    }
                } else if (!u.isBlue && ny >= 0.88f) {
                    finished = true
                    store.playError()
                    store.recordVaultLoss(game, "Base Breached!", "Aim through the glowing ×2 gate to grow your squad!")
                } else {
                    next += u.copy(y = ny)
                }
            }
            // Blue vs Red skirmish cancellations
            val alive = BooleanArray(next.size) { true }
            for (i in next.indices) {
                if (!alive[i] || !next[i].isBlue) continue
                for (j in next.indices) {
                    if (alive[j] && !next[j].isBlue && abs(next[i].x - next[j].x) < 0.07f && abs(next[i].y - next[j].y) < 0.05f) {
                        alive[i] = false; alive[j] = false; break
                    }
                }
            }
            units = next.filterIndexed { idx, _ -> alive[idx] }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Fortress" to "$fortHp HP",
            "Squad" to "${units.count { it.isBlue }}",
            "Rivals" to "${units.count { !it.isBlue }}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Swarm",
            right = "Drag Cannon → Hit ×2 Gate",
            progress = ((maxFortHp - fortHp).toFloat() / maxFortHp).coerceIn(0.04f, 1f)
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(matchKey, finished) {
                    detectDragGestures { change, drag ->
                        if (!finished) {
                            change.consume()
                            cannonX = (cannonX + drag.x / size.width).coerceIn(0.12f, 0.88f)
                        }
                    }
                },
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0F172A),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A))))
                // Enemy Red Fortress at top
                drawRoundRect(Color(0xFFDC2626), Offset(size.width * 0.22f, size.height * 0.03f), Size(size.width * 0.56f, size.height * 0.09f), CornerRadius(12f, 12f))
                // Moving ×2 Blue Multiplier Gate
                val gx = gateX * size.width
                val gw = size.width * 0.34f
                drawRoundRect(Color(0xFF2563EB).copy(alpha = 0.45f), Offset(gx - gw / 2f, size.height * 0.48f), Size(gw, size.height * 0.06f), CornerRadius(10f, 10f))
                drawRoundRect(VaultPalette.Sky, Offset(gx - gw / 2f, size.height * 0.48f), Size(gw, size.height * 0.06f), CornerRadius(10f, 10f), style = Stroke(3f))

                // Squad & Rival runners
                units.forEach { u ->
                    drawCircle(
                        color = if (u.isBlue) Color(0xFF38BDF8) else Color(0xFFEF4444),
                        radius = 8.5f,
                        center = Offset(u.x * size.width, u.y * size.height)
                    )
                }

                // Draggable Blue Cannon at bottom
                val cx = cannonX * size.width
                drawRoundRect(VaultPalette.Gold, Offset(cx - 24f, size.height * 0.86f), Size(48f, 28f), CornerRadius(10f, 10f))
                drawRoundRect(Color(0xFF2563EB), Offset(cx - 12f, size.height * 0.81f), Size(24f, 20f), CornerRadius(6f, 6f))
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton(if (firing) "Hold Fire" else "Auto-Fire", Icons.Rounded.Bolt, Modifier.weight(1f), active = firing) {
                firing = !firing; store.playTap()
            }
            B5PrimaryButton("Restart", Icons.Rounded.Refresh, Modifier.weight(1f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}
