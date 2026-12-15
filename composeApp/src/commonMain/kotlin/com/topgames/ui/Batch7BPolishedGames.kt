package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// =====================================================================================
// BATCH #7B POLISHED GAMES (Play-Store Studio Standard):
//   #53 Pro Darts 301         (Bristle Board, Oscillating Crosshair, 301/501, AI/2P)
//   #54 Basketball Hoop Swipe (Sunset Arena, Swaying Hoop, Parabolic Arc & Swish Streak)
//   #55 Fruit Blade Slice     (Dojo Canvas, Katana Swipe Trail, Combos & 3 Hearts)
//   #58 Penalty Kick Striker  (Floodlit Goal, 5 Corners, Diving Keeper AI & Shootout)
//   #62 Mini Golf 9-Hole      (Emerald Fairway, Pull-Back Aim, Bumper Physics & 9 Holes)
// =====================================================================================

// =====================================================================================
// #53 PRO DARTS 301 — BRISTLE DARTBOARD, OSCILLATING CROSSHAIR, 301/501 & AI/2P
// =====================================================================================

private val B7B_DART_SECTORS = intArrayOf(20, 1, 18, 4, 13, 6, 10, 15, 2, 17, 3, 19, 7, 16, 8, 11, 14, 9, 12, 5)

private fun b7bScoreDart(nx: Float, ny: Float): Pair<Int, String> {
    val r = hypot(nx, ny)
    if (r <= 0.08f) return 50 to "BULL 50!"
    if (r <= 0.16f) return 25 to "OUTER 25"
    if (r > 0.88f) return 0 to "MISS"
    val deg = ((atan2(ny.toDouble(), nx.toDouble()) * 180.0 / PI) + 99.0 + 360.0) % 360.0
    val sector = B7B_DART_SECTORS[((deg / 18.0).toInt()) % 20]
    return when {
        r in 0.48f..0.58f -> (sector * 3) to "TRIPLE ${sector * 3}!"
        r in 0.78f..0.88f -> (sector * 2) to "DOUBLE ${sector * 2}!"
        else -> sector to "$sector"
    }
}

@Composable
fun ProDartsGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 53) }
    var targetStart by remember(state.gameSessionKey) { mutableStateOf(301) }
    var vsBot by remember(state.gameSessionKey) { mutableStateOf(true) }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx-$targetStart-$vsBot"

    var p1Left by remember(matchKey) { mutableStateOf(targetStart) }
    var p2Left by remember(matchKey) { mutableStateOf(targetStart) }
    var p1Turn by remember(matchKey) { mutableStateOf(true) }
    var dartsLeft by remember(matchKey) { mutableStateOf(3) }
    var lastCallout by remember(matchKey) { mutableStateOf("Tap THROW when crosshair aligns!") }
    var pins by remember(matchKey) { mutableStateOf<List<Offset>>(emptyList()) }
    var phase by remember(matchKey) { mutableStateOf(0f) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val speed = 1.8f + activeLevel * 0.25f

    LaunchedEffect(matchKey, finished) {
        while (!finished) {
            delay(16L)
            phase += 0.016f * speed
        }
    }

    val aimX = sin(phase * 1.35f) * 0.65f
    val aimY = cos(phase * 1.95f) * 0.65f

    fun applyHit(nx: Float, ny: Float, forP1: Boolean) {
        if (finished) return
        val (pts, label) = b7bScoreDart(nx, ny)
        pins = (pins + Offset(nx, ny)).takeLast(3)
        val cur = if (forP1) p1Left else p2Left
        val next = cur - pts
        if (next < 0) {
            lastCallout = "BUST! ($label)"
            store.playError()
            dartsLeft = 0
        } else {
            if (forP1) p1Left = next else p2Left = next
            lastCallout = "${if (forP1) "You" else if (vsBot) "AI" else "P2"}: $label"
            if (pts >= 40) store.playGood() else store.playWoodPieceThud()
            if (next == 0) {
                finished = true
                if (forP1) store.recordVaultWin(state.activeVaultGame, 340 + activeLevel * 30, "Checked out $targetStart with $label!")
                else if (vsBot) store.recordVaultLoss(state.activeVaultGame, "AI Checked Out!", "AI finished $targetStart first.")
                else store.recordVaultWin(state.activeVaultGame, 320, "Player 2 checked out $targetStart!")
                return
            }
            dartsLeft--
        }
        if (dartsLeft <= 0 && !finished) {
            p1Turn = !forP1
            dartsLeft = 3
            pins = emptyList()
        }
    }

    // Visible AI Turn
    LaunchedEffect(matchKey, p1Turn, dartsLeft, finished) {
        if (vsBot && !p1Turn && !finished) {
            delay(500)
            val rnd = Random(activeLevel * 97 + p2Left * 13 + dartsLeft)
            val spread = (0.48f - activeLevel * 0.04f).coerceIn(0.14f, 0.48f)
            applyHit((rnd.nextFloat() * 2f - 1f) * spread, (rnd.nextFloat() * 2f - 1f) * spread, forP1 = false)
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        B5ModePills(listOf("301 Quick", "501 Pro"), if (targetStart == 301) 0 else 1) {
            store.playTap(); targetStart = if (it == 0) 301 else 501
        }
        B5ModePills(listOf("vs AI (${diff.tier.label})", "2P Pass & Play"), if (vsBot) 0 else 1) {
            store.playTap(); vsBot = (it == 0)
        }
        VaultStatBar(listOf(
            "You" to "$p1Left",
            (if (vsBot) "AI" else "P2") to "$p2Left",
            "Darts" to "🎯".repeat(dartsLeft)
        ))
        B5TurnPill(lastCallout, if (p1Turn) VaultPalette.Gold else VaultPalette.Coral)

        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0E1726),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Canvas(Modifier.fillMaxSize().padding(14.dp)) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val rad = minOf(size.width, size.height) / 2f
                drawCircle(Color(0xFF111827), rad, c)
                // 20 bristle sectors
                for (i in 0 until 20) {
                    val startA = i * 18f - 99f
                    val even = i % 2 == 0
                    drawArc(if (even) Color(0xFF111827) else Color(0xFFF5E6C8), startA, 18f, true, Offset(c.x - rad * 0.88f, c.y - rad * 0.88f), Size(rad * 1.76f, rad * 1.76f))
                    // Double ring
                    drawArc(if (even) Color(0xFFDC2626) else Color(0xFF16A34A), startA, 18f, false, Offset(c.x - rad * 0.83f, c.y - rad * 0.83f), Size(rad * 1.66f, rad * 1.66f), style = Stroke(rad * 0.1f))
                    // Triple ring
                    drawArc(if (even) Color(0xFFDC2626) else Color(0xFF16A34A), startA, 18f, false, Offset(c.x - rad * 0.53f, c.y - rad * 0.53f), Size(rad * 1.06f, rad * 1.06f), style = Stroke(rad * 0.1f))
                }
                drawCircle(Color(0xFF16A34A), rad * 0.16f, c)
                drawCircle(Color(0xFFDC2626), rad * 0.08f, c)
                drawCircle(VaultPalette.Gold, rad * 0.88f, c, style = Stroke(3f))

                // Landed dart pins
                pins.forEach { p ->
                    val pt = Offset(c.x + p.x * rad, c.y + p.y * rad)
                    drawCircle(Color.Black, 7f, pt)
                    drawCircle(VaultPalette.Gold, 4.5f, pt)
                }

                // Live oscillating crosshair
                if (!finished && (!vsBot || p1Turn)) {
                    val tx = c.x + aimX * rad
                    val ty = c.y + aimY * rad
                    drawCircle(VaultPalette.Sky, 16f, Offset(tx, ty), style = Stroke(3f))
                    drawLine(VaultPalette.Sky, Offset(tx - 22f, ty), Offset(tx + 22f, ty), strokeWidth = 2.5f)
                    drawLine(VaultPalette.Sky, Offset(tx, ty - 22f), Offset(tx, ty + 22f), strokeWidth = 2.5f)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton("THROW DART", Icons.Rounded.GpsFixed, Modifier.weight(1.3f), enabled = !finished && (!vsBot || p1Turn)) {
                applyHit(aimX, aimY, forP1 = p1Turn)
            }
            B5ToolButton("New", Icons.Rounded.Refresh, Modifier.weight(0.8f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// #54 BASKETBALL HOOP SWIPE — SUNSET ARENA, SWAYING HOOP & SWISH STREAK
// =====================================================================================

@Composable
fun BasketballSwipeGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 54) }
    val targetMakes = (6 + activeLevel * 2).coerceAtMost(18)
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var makes by remember(matchKey) { mutableStateOf(0) }
    var streak by remember(matchKey) { mutableStateOf(0) }
    var shotsLeft by remember(matchKey) { mutableStateOf(targetMakes + 6) }
    var hoopX by remember(matchKey) { mutableStateOf(0.5f) }
    var aimX by remember(matchKey) { mutableStateOf(0.5f) }
    var flying by remember(matchKey) { mutableStateOf(false) }
    var ballPos by remember(matchKey) { mutableStateOf(Offset(0.5f, 0.84f)) }
    var ballVel by remember(matchKey) { mutableStateOf(Offset.Zero) }
    var score by remember(matchKey) { mutableStateOf(0) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    // Hoop sways smoothly on Lv.2+
    LaunchedEffect(matchKey, finished) {
        var t = 0f
        while (!finished) {
            delay(16L)
            t += 0.016f
            if (activeLevel >= 2) {
                hoopX = 0.5f + 0.24f * sin(t * (0.9f + activeLevel * 0.14f))
            }
            if (flying) {
                val nv = Offset(ballVel.x, ballVel.y + 2.2f * 0.016f)
                val np = Offset(ballPos.x + nv.x * 0.016f, ballPos.y + nv.y * 0.016f)
                ballVel = nv
                ballPos = np
                // Check hoop basket collision while descending
                if (nv.y > 0f && abs(np.y - 0.30f) < 0.045f && abs(np.x - hoopX) < 0.095f) {
                    makes++
                    streak++
                    score += 50 * streak
                    flying = false
                    ballPos = Offset(0.5f, 0.84f)
                    store.playGood(streak)
                    if (streak == 3) store.speakPraise("Swish!")
                    if (makes >= targetMakes && !finished) {
                        finished = true
                        store.recordVaultWin(state.activeVaultGame, score + shotsLeft * 40, "Sank $targetMakes/$targetMakes baskets! Max streak ×$streak")
                    }
                } else if (np.y > 0.92f || np.x < 0f || np.x > 1f) {
                    flying = false
                    streak = 0
                    ballPos = Offset(0.5f, 0.84f)
                    store.playError()
                    if (shotsLeft <= 0 && makes < targetMakes && !finished) {
                        finished = true
                        store.recordVaultLoss(state.activeVaultGame, "Buzzer!", "Sank $makes/$targetMakes hoops. Try again!")
                    }
                }
            }
        }
    }

    fun shoot() {
        if (flying || finished || shotsLeft <= 0) return
        shotsLeft--
        ballPos = Offset(0.5f, 0.84f)
        ballVel = Offset((aimX - 0.5f) * 1.45f, -1.78f)
        flying = true
        store.playTap()
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Hoops" to "$makes/$targetMakes",
            "Streak" to "🔥$streak",
            "Balls" to "$shotsLeft"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Court",
            right = "Score $score",
            progress = makes.toFloat() / targetMakes
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(matchKey, finished) {
                    detectDragGestures(
                        onDrag = { change, drag ->
                            if (!flying && !finished) {
                                change.consume()
                                aimX = (aimX + drag.x / size.width).coerceIn(0.18f, 0.82f)
                            }
                        },
                        onDragEnd = { shoot() }
                    )
                },
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF1E1B4B),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF312E81), Color(0xFFEA580C), Color(0xFF7C2D12))))
                val hx = hoopX * size.width
                val hy = size.height * 0.28f
                // Backboard & rim
                drawRoundRect(Color.White.copy(alpha = 0.9f), Offset(hx - 54f, hy - 58f), Size(108f, 68f), CornerRadius(8f, 8f))
                drawRoundRect(Color(0xFFDC2626), Offset(hx - 22f, hy - 34f), Size(44f, 32f), CornerRadius(4f, 4f), style = Stroke(4f))
                drawLine(Color(0xFFF97316), Offset(hx - 34f, hy + 8f), Offset(hx + 34f, hy + 8f), strokeWidth = 8f, cap = StrokeCap.Round)
                // Net lines
                for (i in -2..2) {
                    drawLine(Color.White.copy(alpha = 0.75f), Offset(hx + i * 13f, hy + 10f), Offset(hx + i * 8f, hy + 46f), strokeWidth = 2.5f)
                }

                // Aim preview arc
                if (!flying && !finished) {
                    val vx = (aimX - 0.5f) * 1.45f
                    val vy = -1.78f
                    for (s in 1..10) {
                        val t = s * 0.055f
                        val px = (0.5f + vx * t) * size.width
                        val py = (0.84f + vy * t + 0.5f * 2.2f * t * t) * size.height
                        drawCircle(Color.White.copy(alpha = 0.7f), 4f, Offset(px, py))
                    }
                }

                // Basketball
                val bp = Offset(ballPos.x * size.width, ballPos.y * size.height)
                val br = if (flying) 22f else 26f
                drawCircle(Color(0xFFF97316), br, bp)
                drawCircle(Color(0xFF7C2D12), br, bp, style = Stroke(3f))
                drawLine(Color(0xFF7C2D12), Offset(bp.x - br, bp.y), Offset(bp.x + br, bp.y), strokeWidth = 2.5f)
                drawLine(Color(0xFF7C2D12), Offset(bp.x, bp.y - br), Offset(bp.x, bp.y + br), strokeWidth = 2.5f)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton("SHOOT!", Icons.Rounded.SportsBasketball, Modifier.weight(1.3f), enabled = !flying && !finished && shotsLeft > 0) {
                shoot()
            }
            B5ToolButton("New", Icons.Rounded.Refresh, Modifier.weight(0.8f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// #55 FRUIT BLADE SLICE — DOJO CANVAS, KATANA SWIPE TRAIL, COMBOS & 3 HEARTS
// =====================================================================================

private data class B7BFruit(val id: Int, val x: Float, val y: Float, val vx: Float, val vy: Float, val colorHex: Long, val isBomb: Boolean = false, val sliced: Boolean = false)

@Composable
fun FruitSliceGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 55) }
    val targetSlices = (14 + activeLevel * 4).coerceAtMost(40)
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    val fruitColors = listOf(0xFFEF4444, 0xFF22C55E, 0xFFFACC15, 0xFFF97316, 0xFFA855F7)
    var fruits by remember(matchKey) {
        mutableStateOf(
            listOf(
                B7BFruit(1, 0.30f, 0.45f, 0.08f, -0.2f, 0xFFEF4444),
                B7BFruit(2, 0.55f, 0.36f, -0.05f, -0.1f, 0xFF22C55E),
                B7BFruit(3, 0.72f, 0.52f, -0.09f, -0.25f, 0xFFFACC15)
            )
        )
    }
    var nextId by remember(matchKey) { mutableStateOf(4) }
    var trail by remember(matchKey) { mutableStateOf<List<Offset>>(emptyList()) }
    var slicedCount by remember(matchKey) { mutableStateOf(0) }
    var lives by remember(matchKey) { mutableStateOf(3) }
    var score by remember(matchKey) { mutableStateOf(0) }
    var running by remember(matchKey) { mutableStateOf(false) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    LaunchedEffect(matchKey, running, finished) {
        if (!running || finished) return@LaunchedEffect
        val rnd = Random(activeLevel * 53 + roundIdx * 17 + 55)
        var spawnTimer = 0f
        while (running && !finished) {
            delay(16L)
            val dt = 0.016f
            spawnTimer += dt
            var missed = 0
            val next = fruits.mapNotNull { f ->
                val ny = f.y + f.vy * dt
                val nx = f.x + f.vx * dt
                val nvy = f.vy + 1.15f * dt
                if (ny > 1.08f) {
                    if (!f.sliced && !f.isBomb) missed++
                    null
                } else f.copy(x = nx, y = ny, vy = nvy)
            }.toMutableList()
            if (missed > 0) {
                lives = (lives - missed).coerceAtLeast(0)
                store.playError()
                if (lives <= 0 && !finished) {
                    finished = true; running = false
                    store.recordVaultLoss(state.activeVaultGame, "Dropped Fruit!", "Sliced $slicedCount/$targetSlices fruits.")
                }
            }
            if (spawnTimer > (1.05f - activeLevel * 0.06f).coerceAtLeast(0.45f) && !finished) {
                spawnTimer = 0f
                val isBomb = rnd.nextFloat() < 0.16f
                next += B7BFruit(
                    id = nextId++,
                    x = 0.18f + rnd.nextFloat() * 0.64f,
                    y = 0.96f,
                    vx = (rnd.nextFloat() - 0.5f) * 0.42f,
                    vy = -(1.12f + rnd.nextFloat() * 0.25f),
                    colorHex = if (isBomb) 0xFF0F172A else fruitColors[rnd.nextInt(fruitColors.size)],
                    isBomb = isBomb
                )
            }
            fruits = next
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Sliced" to "$slicedCount/$targetSlices",
            "Hearts" to "♥".repeat(lives) + "♡".repeat((3 - lives).coerceAtLeast(0)),
            "Score" to "$score"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Dojo",
            right = "Swipe Fruit • Dodge Bombs",
            progress = slicedCount.toFloat() / targetSlices
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(matchKey, finished) {
                    detectDragGestures(
                        onDragStart = { pos ->
                            if (!running && !finished) running = true
                            trail = listOf(pos)
                        },
                        onDrag = { change, _ ->
                            if (finished) return@detectDragGestures
                            change.consume()
                            val pt = change.position
                            trail = (trail + pt).takeLast(12)
                            val nx = pt.x / size.width
                            val ny = pt.y / size.height
                            var hitBomb = false
                            var hits = 0
                            fruits = fruits.map { f ->
                                if (!f.sliced && hypot(f.x - nx, f.y - ny) < 0.095f) {
                                    if (f.isBomb) hitBomb = true else hits++
                                    f.copy(sliced = true)
                                } else f
                            }
                            if (hitBomb && !finished) {
                                finished = true; running = false
                                store.playError()
                                store.recordVaultLoss(state.activeVaultGame, "BOOM! Sliced a Bomb", "Watch out for dark spiked bombs!")
                            } else if (hits > 0) {
                                slicedCount += hits
                                score += hits * 30
                                store.playSwipeNote(slicedCount % 7)
                                if (slicedCount >= targetSlices && !finished) {
                                    finished = true; running = false
                                    store.recordVaultWin(state.activeVaultGame, score + lives * 60, "Dojo Master! Sliced all $targetSlices fruits!")
                                }
                            }
                        },
                        onDragEnd = { trail = emptyList() }
                    )
                },
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF3E2216),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF5C3422), Color(0xFF3A1F14), Color(0xFF24120B))))
                    // Wooden plank lines
                    for (i in 1..5) {
                        val y = size.height * i / 6f
                        drawLine(Color.Black.copy(alpha = 0.2f), Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
                    }
                    // Fruits & Bombs
                    fruits.forEach { f ->
                        val c = Offset(f.x * size.width, f.y * size.height)
                        if (f.sliced) {
                            drawCircle(Color(f.colorHex).copy(alpha = 0.35f), 16f, Offset(c.x - 14f, c.y))
                            drawCircle(Color(f.colorHex).copy(alpha = 0.35f), 16f, Offset(c.x + 14f, c.y))
                        } else if (f.isBomb) {
                            drawCircle(Color(0xFF0F172A), 26f, c)
                            drawCircle(Color(0xFFEF4444), 26f, c, style = Stroke(3f))
                            drawCircle(Color(0xFFFACC15), 7f, Offset(c.x, c.y - 28f))
                        } else {
                            drawCircle(Color(f.colorHex), 28f, c)
                            drawCircle(Color.White.copy(alpha = 0.35f), 9f, Offset(c.x - 8f, c.y - 8f))
                        }
                    }
                    // Katana neon trail
                    for (i in 1 until trail.size) {
                        drawLine(Color(0xFF38BDF8), trail[i - 1], trail[i], strokeWidth = (i * 1.2f).coerceAtLeast(3f), cap = StrokeCap.Round)
                    }
                }
                if (!running && !finished) {
                    Surface(
                        onClick = { running = true; store.playTap() },
                        shape = CircleShape,
                        color = VaultPalette.Gold,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)
                    ) {
                        Text("▶ SWIPE TO START SLICING", fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color(0xFF0B0E14), modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp), maxLines = 1, softWrap = false)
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
// #58 PENALTY KICK STRIKER — FLOODLIT STADIUM GOAL, 5 CORNERS & DIVING KEEPER AI
// =====================================================================================

@Composable
fun PenaltyKickGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 58) }
    val targetGoals = 3
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var kickNum by remember(matchKey) { mutableStateOf(0) }
    var goals by remember(matchKey) { mutableStateOf(0) }
    var saves by remember(matchKey) { mutableStateOf(0) }
    var selectedZone by remember(matchKey) { mutableStateOf(0) } // 0..4: TL, TC, TR, BL, BR
    var keeperZone by remember(matchKey) { mutableStateOf(1) }
    var callout by remember(matchKey) { mutableStateOf("Pick a target corner & STRIKE!") }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val zonePos = listOf(
        Offset(0.24f, 0.30f), Offset(0.50f, 0.27f), Offset(0.76f, 0.30f),
        Offset(0.26f, 0.46f), Offset(0.74f, 0.46f)
    )

    fun strike() {
        if (finished || kickNum >= 5) return
        val rnd = Random(activeLevel * 83 + kickNum * 29 + selectedZone * 7 + roundIdx)
        val aiSmartChance = (0.18f + activeLevel * 0.04f).coerceAtMost(0.45f)
        val dive = if (rnd.nextFloat() < aiSmartChance) selectedZone else rnd.nextInt(5)
        keeperZone = dive
        kickNum++
        if (dive == selectedZone) {
            saves++
            callout = "SAVED! Keeper dove right to it!"
            store.playError()
        } else {
            goals++
            callout = "GOOOAL! Top bins! ($goals/$kickNum)"
            store.playGood(goals)
            if (goals == 3) store.speakPraise("Goal!")
        }
        if (kickNum >= 5 && !finished) {
            finished = true
            if (goals >= targetGoals) {
                store.recordVaultWin(state.activeVaultGame, 260 + goals * 70, "Shootout Winner! Scored $goals/5 penalties.")
            } else {
                store.recordVaultLoss(state.activeVaultGame, "Keeper Won!", "Scored $goals/5 (need $targetGoals to advance).")
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Goals" to "$goals/$targetGoals",
            "Kicks" to "$kickNum/5",
            "Saved" to "$saves"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Keeper",
            right = "Score $targetGoals/5 to Win",
            progress = goals.toFloat() / targetGoals
        )
        B5TurnPill(callout, if (callout.startsWith("GOOOAL")) VaultPalette.Emerald else VaultPalette.Gold)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF064E3B),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) {
                    // Stadium night sky + lush pitch
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF0F172A), Color(0xFF1E3A8A))), size = Size(size.width, size.height * 0.52f))
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF15803D), Color(0xFF166534))), Offset(0f, size.height * 0.52f), Size(size.width, size.height * 0.48f))
                    // Goal frame
                    val gx = size.width * 0.14f; val gy = size.height * 0.20f
                    val gw = size.width * 0.72f; val gh = size.height * 0.34f
                    drawRect(Color.White.copy(alpha = 0.12f), Offset(gx, gy), Size(gw, gh))
                    drawRect(Color.White, Offset(gx, gy), Size(gw, gh), style = Stroke(8f))
                    // Goalkeeper silhouette
                    val kp = zonePos[keeperZone]
                    val kx = kp.x * size.width; val ky = kp.y * size.height + 16f
                    drawCircle(Color(0xFFFACC15), 14f, Offset(kx, ky - 20f))
                    drawRoundRect(Color(0xFFEF4444), Offset(kx - 18f, ky - 6f), Size(36f, 38f), CornerRadius(8f, 8f))
                    // Soccer ball on penalty spot
                    val bx = size.width * 0.5f; val by = size.height * 0.82f
                    drawCircle(Color.White, 22f, Offset(bx, by))
                    drawCircle(Color(0xFF0F172A), 22f, Offset(bx, by), style = Stroke(3f))
                    drawCircle(Color(0xFF0F172A), 7f, Offset(bx, by))
                }
                // 5 clickable target corners inside the goal
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    zonePos.forEachIndexed { idx, p ->
                        val isSel = selectedZone == idx
                        Surface(
                            onClick = { if (!finished) { selectedZone = idx; store.playTap() } },
                            shape = CircleShape,
                            color = if (isSel) VaultPalette.Gold else Color.White.copy(alpha = 0.25f),
                            border = BorderStroke(2.dp, if (isSel) Color.White else VaultPalette.Gold),
                            modifier = Modifier
                                .offset(x = maxWidth * p.x - 20.dp, y = maxHeight * p.y - 20.dp)
                                .size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.GpsFixed, null, tint = if (isSel) Color(0xFF0B0E14) else Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton("STRIKE!", Icons.Rounded.SportsSoccer, Modifier.weight(1.3f), enabled = !finished && kickNum < 5) {
                strike()
            }
            B5ToolButton("New", Icons.Rounded.Refresh, Modifier.weight(0.8f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// #62 MINI GOLF 9-HOLE — EMERALD FAIRWAY, PULL-BACK AIM & BUMPER PHYSICS
// =====================================================================================

private data class B7BGolfHole(val name: String, val par: Int, val tee: Offset, val cup: Offset, val walls: List<Pair<Offset, Size>>)

private val B7B_GOLF_HOLES = listOf(
    B7BGolfHole("Opening Green", 2, Offset(0.50f, 0.82f), Offset(0.50f, 0.18f), listOf(Offset(0.28f, 0.48f) to Size(0.24f, 0.05f))),
    B7BGolfHole("Twin Bumpers", 3, Offset(0.25f, 0.82f), Offset(0.75f, 0.18f), listOf(Offset(0.15f, 0.56f) to Size(0.45f, 0.05f), Offset(0.40f, 0.34f) to Size(0.45f, 0.05f))),
    B7BGolfHole("Center Island", 3, Offset(0.50f, 0.84f), Offset(0.50f, 0.16f), listOf(Offset(0.32f, 0.42f) to Size(0.36f, 0.16f))),
    B7BGolfHole("Dogleg Right", 3, Offset(0.22f, 0.82f), Offset(0.78f, 0.20f), listOf(Offset(0.46f, 0.46f) to Size(0.54f, 0.06f))),
    B7BGolfHole("Pinball Gate", 3, Offset(0.50f, 0.84f), Offset(0.50f, 0.16f), listOf(Offset(0.05f, 0.46f) to Size(0.34f, 0.05f), Offset(0.61f, 0.46f) to Size(0.34f, 0.05f)))
)

@Composable
fun MiniGolf9HoleGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 62) }
    val hole = remember(activeLevel) { B7B_GOLF_HOLES[(activeLevel - 1) % B7B_GOLF_HOLES.size] }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var ball by remember(matchKey) { mutableStateOf(hole.tee) }
    var vel by remember(matchKey) { mutableStateOf(Offset.Zero) }
    var aimVec by remember(matchKey) { mutableStateOf(Offset(0f, -0.14f)) }
    var rolling by remember(matchKey) { mutableStateOf(false) }
    var strokes by remember(matchKey) { mutableStateOf(0) }
    var won by remember(matchKey) { mutableStateOf(false) }

    fun putt() {
        if (rolling || won) return
        strokes++
        vel = Offset((aimVec.x * 5.2f).coerceIn(-0.95f, 0.95f), (aimVec.y * 5.2f).coerceIn(-0.95f, 0.95f))
        rolling = true
        store.playWoodPieceThud()
    }

    LaunchedEffect(matchKey, rolling, won) {
        if (!rolling || won) return@LaunchedEffect
        while (rolling && !won) {
            delay(16L)
            val dt = 0.016f
            var nx = ball.x + vel.x * dt
            var ny = ball.y + vel.y * dt
            var vx = vel.x * 0.975f
            var vy = vel.y * 0.975f
            if (nx < 0.06f) { nx = 0.06f; vx = abs(vx) * 0.85f; store.playClack() }
            if (nx > 0.94f) { nx = 0.94f; vx = -abs(vx) * 0.85f; store.playClack() }
            if (ny < 0.06f) { ny = 0.06f; vy = abs(vy) * 0.85f; store.playClack() }
            if (ny > 0.94f) { ny = 0.94f; vy = -abs(vy) * 0.85f; store.playClack() }

            // Bumper wall bounces
            for ((tl, sz) in hole.walls) {
                if (nx in (tl.x - 0.03f)..(tl.x + sz.width + 0.03f) && ny in (tl.y - 0.03f)..(tl.y + sz.height + 0.03f)) {
                    vy = -vy * 0.85f
                    ny = if (ball.y < tl.y) tl.y - 0.035f else tl.y + sz.height + 0.035f
                    store.playClack()
                }
            }
            ball = Offset(nx, ny)
            vel = Offset(vx, vy)
            if (hypot(nx - hole.cup.x, ny - hole.cup.y) < 0.055f) {
                rolling = false; won = true
                store.playGood()
                val label = when {
                    strokes == 1 -> "HOLE IN ONE!"
                    strokes <= hole.par -> "Birdie / Par!"
                    else -> "Sunk in $strokes strokes!"
                }
                store.recordVaultWin(state.activeVaultGame, (420 - strokes * 40).coerceAtLeast(180), "$label (${hole.name})")
                return@LaunchedEffect
            }
            if (hypot(vx, vy) < 0.025f) {
                rolling = false
                vel = Offset.Zero
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Hole" to "#$activeLevel",
            "Strokes" to "$strokes",
            "Par" to "${hole.par}"
        ))
        B5TierProgress(
            left = "${hole.name} • ${diff.tier.label}",
            right = "Drag to Aim • Release to Putt",
            progress = (1f - hypot(ball.x - hole.cup.x, ball.y - hole.cup.y)).coerceIn(0.05f, 1f)
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(matchKey, rolling, won) {
                    detectDragGestures(
                        onDrag = { change, drag ->
                            if (!rolling && !won) {
                                change.consume()
                                aimVec = Offset(
                                    (aimVec.x - drag.x / size.width).coerceIn(-0.22f, 0.22f),
                                    (aimVec.y - drag.y / size.height).coerceIn(-0.22f, 0.22f)
                                )
                            }
                        },
                        onDragEnd = { putt() }
                    )
                },
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF065F46),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF15803D), Color(0xFF16A34A), Color(0xFF15803D))))
                // Mowed fairway stripes
                for (i in 0 until 10 step 2) {
                    drawRect(Color.White.copy(alpha = 0.05f), Offset(0f, size.height * i / 10f), Size(size.width, size.height / 10f))
                }
                // Mahogany bumpers
                hole.walls.forEach { (tl, sz) ->
                    drawRoundRect(
                        Color(0xFF78350F),
                        Offset(tl.x * size.width, tl.y * size.height),
                        Size(sz.width * size.width, sz.height * size.height),
                        CornerRadius(10f, 10f)
                    )
                    drawRoundRect(
                        VaultPalette.Gold.copy(alpha = 0.7f),
                        Offset(tl.x * size.width, tl.y * size.height),
                        Size(sz.width * size.width, sz.height * size.height),
                        CornerRadius(10f, 10f),
                        style = Stroke(2.5f)
                    )
                }
                // Cup & Flag
                val cup = Offset(hole.cup.x * size.width, hole.cup.y * size.height)
                drawCircle(Color(0xFF0F172A), 17f, cup)
                drawCircle(Color.White.copy(alpha = 0.5f), 17f, cup, style = Stroke(2f))
                drawLine(VaultPalette.Gold, cup, Offset(cup.x, cup.y - 42f), strokeWidth = 3f)
                drawRoundRect(Color(0xFFEF4444), Offset(cup.x, cup.y - 42f), Size(22f, 14f), CornerRadius(3f, 3f))

                // Dotted aim line starting cleanly OUTSIDE the ball
                val bp = Offset(ball.x * size.width, ball.y * size.height)
                if (!rolling && !won) {
                    val len = hypot(aimVec.x, aimVec.y).coerceAtLeast(0.01f)
                    val ux = aimVec.x / len; val uy = aimVec.y / len
                    val start = Offset(bp.x + ux * 18f, bp.y + uy * 18f)
                    val end = Offset(bp.x + aimVec.x * size.width * 1.4f, bp.y + aimVec.y * size.height * 1.4f)
                    drawLine(
                        Color.White.copy(alpha = 0.85f), start, end,
                        strokeWidth = 3.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                    )
                }
                // Golf Ball
                drawCircle(Color.White, 12f, bp)
                drawCircle(Color(0xFFCBD5E1), 12f, bp, style = Stroke(2f))
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton("PUTT", Icons.Rounded.GolfCourse, Modifier.weight(1.3f), enabled = !rolling && !won) {
                putt()
            }
            B5ToolButton("Reset", Icons.Rounded.Refresh, Modifier.weight(0.8f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}
