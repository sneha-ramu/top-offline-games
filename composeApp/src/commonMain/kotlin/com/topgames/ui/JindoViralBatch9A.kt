package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.math.*
import kotlin.random.Random

// ═══════════════════════════════════════════════════════════════════════════════
// BATCH 9A — 5 JINDOBLU-STYLE VIRAL SINGLE-GAME HITS
// 1. ColorCannonBlastEngine   ("COLOR_CANNON")   — Rotating Color Ring Cannon
// 2. OneNetFishEngine         ("ONE_NET_FISH")   — Reef Net-Casting Fish Catch
// 3. SaveTheDoggyEngine       ("SAVE_THE_DOGGY") — Draw-a-Shield Bee Defense
// 4. TrapPathHexEngine        ("TRAP_PATH_HEX")  — Hexagonal Fence Fox Trap
// 5. ArcheryWindMasterEngine  ("ARCHERY_WIND")   — Bullseye Wind Drift Archery
// ═══════════════════════════════════════════════════════════════════════════════

private val B9_COLORS = listOf(
    Color(0xFFEF4444), // Red
    Color(0xFF38BDF8), // Sky
    Color(0xFFFACC15), // Gold
    Color(0xFF22C55E), // Emerald
    Color(0xFFA855F7)  // Violet
)

// ─────────────────────────────────────────────────────────────────────────────
// 1. COLOR CANNON BLAST
// ─────────────────────────────────────────────────────────────────────────────
private data class CannonOrb(val x: Float, val y: Float, val vx: Float, val vy: Float, val colorIdx: Int)
private data class RingSeg(val angleDeg: Float, val colorIdx: Int, val radiusFrac: Float, val alive: Boolean = true)

@Composable
fun ColorCannonBlastEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val level = store.statsFor(game).currentLevel.coerceAtLeast(1)
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val targetScore = 240 + (level - 1) * 80
    val colorCount = (3 + (level - 1) / 3).coerceIn(3, 5)

    var score by remember(level) { mutableStateOf(0) }
    var aimAngleDeg by remember(level) { mutableStateOf(-90f) }
    var currentColor by remember(level) { mutableStateOf(0) }
    var nextColor by remember(level) { mutableStateOf(1 % colorCount) }
    var orbs by remember(level) { mutableStateOf<List<CannonOrb>>(emptyList()) }
    var ringRot by remember(level) { mutableStateOf(0f) }
    var segments by remember(level) {
        mutableStateOf(
            List(12) { idx ->
                RingSeg(angleDeg = idx * 30f, colorIdx = (idx / 2) % colorCount, radiusFrac = 0.78f, alive = true)
            }
        )
    }
    var status by remember(level) { mutableStateOf("Tap anywhere to fire matching color orbs!") }
    var won by remember(level) { mutableStateOf(false) }

    fun reset(seed: Int = level) {
        val rng = Random(seed * 913 + 7)
        score = 0
        orbs = emptyList()
        ringRot = 0f
        currentColor = rng.nextInt(colorCount)
        nextColor = rng.nextInt(colorCount)
        segments = List(12) { idx ->
            RingSeg(angleDeg = idx * 30f, colorIdx = (idx / 2 + rng.nextInt(colorCount)) % colorCount, radiusFrac = 0.78f, alive = true)
        }
        status = "Match the outer ring colors to pop chains!"
        won = false
    }

    LaunchedEffect(level, won) {
        if (won) return@LaunchedEffect
        val rng = Random(level * 1337)
        while (!won) {
            delay(32L)
            ringRot = (ringRot + 1.15f + (level * 0.1f).coerceAtMost(1.2f)) % 360f
            val updatedOrbs = mutableListOf<CannonOrb>()
            var segList = segments.toMutableList()
            var hitPoints = 0

            for (orb in orbs) {
                val nx = orb.x + orb.vx
                val ny = orb.y + orb.vy
                val dist = hypot(nx, ny)
                if (dist >= 0.72f) {
                    var angle = (atan2(ny, nx) * 180.0 / PI).toFloat()
                    if (angle < 0f) angle += 360f
                    val rel = ((angle - ringRot) % 360f + 360f) % 360f
                    val hitIdx = ((rel / 30f).toInt()).coerceIn(0, segList.lastIndex)
                    val target = segList[hitIdx]
                    if (target.alive && target.colorIdx == orb.colorIdx) {
                        segList[hitIdx] = target.copy(alive = false)
                        hitPoints += 30
                        val prevIdx = (hitIdx + segList.size - 1) % segList.size
                        val nextIdx = (hitIdx + 1) % segList.size
                        if (segList[prevIdx].alive && segList[prevIdx].colorIdx == orb.colorIdx) {
                            segList[prevIdx] = segList[prevIdx].copy(alive = false)
                            hitPoints += 25
                        }
                        if (segList[nextIdx].alive && segList[nextIdx].colorIdx == orb.colorIdx) {
                            segList[nextIdx] = segList[nextIdx].copy(alive = false)
                            hitPoints += 25
                        }
                    } else if (!target.alive) {
                        hitPoints += 10
                    } else {
                        status = "Color mismatch! Match the ring segment."
                    }
                } else if (dist < 1.2f) {
                    updatedOrbs.add(orb.copy(x = nx, y = ny))
                }
            }

            if (hitPoints > 0) {
                score += hitPoints
                store.playGood(2)
                status = "Chain Pop! +$hitPoints pts"
                if (segList.none { it.alive }) {
                    segList = MutableList(12) { idx ->
                        RingSeg(angleDeg = idx * 30f, colorIdx = (idx / 2 + rng.nextInt(colorCount)) % colorCount, radiusFrac = 0.78f, alive = true)
                    }
                    score += 60
                    status = "RING CLEARED! +60 Wave Bonus!"
                }
                if (score >= targetScore) {
                    won = true
                    store.recordVaultWin(game, score, "Color Cannon Master! Scored $score pts!")
                }
            }
            orbs = updatedOrbs
            segments = segList
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "SCORE" to "$score / $targetScore",
                "RING" to "${segments.count { it.alive }} left",
                "LEVEL" to "Lv.$level"
            )
        )
        B5TierProgress(
            left = "Lv.$level • ${diff.tier.label} Cannon",
            right = "Goal $targetScore pts",
            progress = (score.toFloat() / targetScore).coerceIn(0.05f, 1f)
        )
        B5TurnPill(text = status, accent = B9_COLORS[currentColor])

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0A1024),
            border = BorderStroke(1.5.dp, Color(0xFF273659)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(won, currentColor, nextColor) {
                        detectTapGestures { pos ->
                            if (won) return@detectTapGestures
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = pos.x - cx
                            val dy = pos.y - cy
                            val rad = atan2(dy, dx)
                            aimAngleDeg = (rad * 180.0 / PI).toFloat()
                            val speed = 0.085f
                            orbs = orbs + CannonOrb(
                                x = cos(rad) * 0.14f,
                                y = sin(rad) * 0.14f,
                                vx = cos(rad) * speed,
                                vy = sin(rad) * speed,
                                colorIdx = currentColor
                            )
                            currentColor = nextColor
                            nextColor = Random.nextInt(colorCount)
                            store.playTap()
                        }
                    }
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val radius = min(size.width, size.height) * 0.42f

                drawCircle(
                    brush = com.topgames.ui.SafeBrush.radialGradient(
                        listOf(Color(0xFF1E2B52), Color(0xFF0A1024)),
                        center = Offset(cx, cy),
                        radius = radius * 1.15f
                    ),
                    radius = radius * 1.15f,
                    center = Offset(cx, cy)
                )

                drawCircle(Color.White.copy(alpha = 0.08f), radius = radius * 0.78f, center = Offset(cx, cy), style = Stroke(2f))
                drawCircle(Color.White.copy(alpha = 0.06f), radius = radius * 0.45f, center = Offset(cx, cy), style = Stroke(1.5f))

                for (seg in segments) {
                    if (!seg.alive) continue
                    val startA = seg.angleDeg + ringRot
                    val segColor = B9_COLORS[seg.colorIdx]
                    drawArc(
                        color = segColor,
                        startAngle = startA + 2f,
                        sweepAngle = 26f,
                        useCenter = false,
                        topLeft = Offset(cx - radius * seg.radiusFrac, cy - radius * seg.radiusFrac),
                        size = Size(radius * seg.radiusFrac * 2f, radius * seg.radiusFrac * 2f),
                        style = Stroke(width = 24f, cap = StrokeCap.Round)
                    )
                }

                for (orb in orbs) {
                    val ox = cx + orb.x * radius
                    val oy = cy + orb.y * radius
                    drawCircle(B9_COLORS[orb.colorIdx].copy(alpha = 0.35f), radius = 16f, center = Offset(ox, oy))
                    drawCircle(B9_COLORS[orb.colorIdx], radius = 10f, center = Offset(ox, oy))
                    drawCircle(Color.White.copy(alpha = 0.7f), radius = 3.5f, center = Offset(ox - 3f, oy - 3f))
                }

                val aimRad = aimAngleDeg * PI.toFloat() / 180f
                for (i in 1..4) {
                    val d = radius * (0.24f + i * 0.11f)
                    drawCircle(
                        color = B9_COLORS[currentColor].copy(alpha = 0.55f - i * 0.1f),
                        radius = 4f,
                        center = Offset(cx + cos(aimRad) * d, cy + sin(aimRad) * d)
                    )
                }

                val tipX = cx + cos(aimRad) * (radius * 0.24f)
                val tipY = cy + sin(aimRad) * (radius * 0.24f)
                drawLine(Color(0xFF94A3B8), Offset(cx, cy), Offset(tipX, tipY), strokeWidth = 18f, cap = StrokeCap.Round)
                drawLine(B9_COLORS[currentColor], Offset(cx, cy), Offset(tipX, tipY), strokeWidth = 10f, cap = StrokeCap.Round)
                drawCircle(Color(0xFF1E293B), radius = 30f, center = Offset(cx, cy))
                drawCircle(B9_COLORS[currentColor], radius = 19f, center = Offset(cx, cy))
                drawCircle(Color.White.copy(alpha = 0.65f), radius = 6f, center = Offset(cx - 5f, cy - 5f))
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("SWAP ORB", Icons.Rounded.SwapHoriz, Modifier.weight(1f)) {
                val tmp = currentColor
                currentColor = nextColor
                nextColor = tmp
                store.playTap()
            }
            B5PrimaryButton("NEW WAVE", Icons.Rounded.Refresh, Modifier.weight(1f)) { reset(level + Random.nextInt(1, 99)) }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. ONE NET FISH (UNDERWATER REEF CASTING)
// ─────────────────────────────────────────────────────────────────────────────
private data class ReefFish(
    val id: Int,
    val x: Float,
    val y: Float,
    val vx: Float,
    val color: Color,
    val radius: Float,
    val points: Int,
    val caught: Boolean = false
)

@Composable
fun OneNetFishEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val level = store.statsFor(game).currentLevel.coerceAtLeast(1)
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val targetPts = 160 + (level - 1) * 55
    val maxCasts = 6

    fun spawnSchool(seed: Int): List<ReefFish> {
        val rng = Random(seed * 709)
        return List(11) { i ->
            val golden = i % 4 == 0
            val speed = (if (golden) 0.014f else 0.008f + rng.nextFloat() * 0.006f) * if (i % 2 == 0) 1f else -1f
            ReefFish(
                id = i,
                x = 0.12f + rng.nextFloat() * 0.76f,
                y = 0.16f + (i % 6) * 0.11f + rng.nextFloat() * 0.04f,
                vx = speed,
                color = if (golden) Color(0xFFFACC15) else listOf(Color(0xFFFB7185), Color(0xFF38BDF8), Color(0xFF34D399), Color(0xFFC084FC))[i % 4],
                radius = if (golden) 0.046f else 0.04f,
                points = if (golden) 50 else 25
            )
        }
    }

    var fishList by remember(level) { mutableStateOf(spawnSchool(level)) }
    var score by remember(level) { mutableStateOf(0) }
    var castsLeft by remember(level) { mutableStateOf(maxCasts) }
    var netCenter by remember(level) { mutableStateOf<Offset?>(null) }
    var netRadius by remember(level) { mutableStateOf(0f) }
    var status by remember(level) { mutableStateOf("Tap the water to cast your expanding golden net!") }
    var won by remember(level) { mutableStateOf(false) }

    LaunchedEffect(level, won) {
        if (won) return@LaunchedEffect
        while (!won) {
            delay(36L)
            fishList = fishList.map { f ->
                if (f.caught) f else {
                    var nx = f.x + f.vx
                    var nvx = f.vx
                    if (nx < 0.08f) { nx = 0.08f; nvx = abs(nvx) }
                    if (nx > 0.92f) { nx = 0.92f; nvx = -abs(nvx) }
                    f.copy(x = nx, vx = nvx)
                }
            }
            if (netCenter != null) {
                if (netRadius < 0.20f) {
                    netRadius += 0.032f
                } else {
                    val c = netCenter!!
                    var gained = 0
                    var count = 0
                    fishList = fishList.map { f ->
                        if (!f.caught && hypot(f.x - c.x, f.y - c.y) <= netRadius + f.radius * 0.5f) {
                            gained += f.points
                            count++
                            f.copy(caught = true)
                        } else f
                    }
                    netCenter = null
                    netRadius = 0f
                    if (count > 0) {
                        score += gained
                        store.playGood(2)
                        status = "Caught $count fish in ONE NET! +$gained pts"
                        if (score >= targetPts) {
                            won = true
                            store.recordVaultWin(game, score, "Reef Master! Caught $score pts in golden nets!")
                        }
                    } else {
                        status = "Splash! Wait for fish to cluster, then cast!"
                    }
                    if (!won && castsLeft == 0) {
                        status = "Out of nets! Tap RECAST to try again."
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "CATCH" to "$score / $targetPts",
                "NETS" to "$castsLeft left",
                "KOI" to "50 pts"
            )
        )
        B5TierProgress(
            left = "Lv.$level • ${diff.tier.label} Reef",
            right = "Goal $targetPts pts",
            progress = (score.toFloat() / targetPts).coerceIn(0.05f, 1f)
        )
        B5TurnPill(text = status, accent = Color(0xFF38BDF8))

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF06253A),
            border = BorderStroke(1.5.dp, Color(0xFF0EA5E9).copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(won, castsLeft, netCenter) {
                        detectTapGestures { pos ->
                            if (won || castsLeft <= 0 || netCenter != null) return@detectTapGestures
                            castsLeft--
                            netCenter = Offset(pos.x / size.width, pos.y / size.height)
                            netRadius = 0.04f
                            store.playTap()
                        }
                    }
            ) {
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFF075985), Color(0xFF0C4A6E), Color(0xFF082F49))),
                    size = size
                )
                drawRect(Color(0xFFD97706).copy(alpha = 0.35f), topLeft = Offset(0f, size.height * 0.88f), size = Size(size.width, size.height * 0.12f))
                for (i in 0..5) {
                    val bx = size.width * (0.1f + i * 0.16f)
                    drawCircle(Color.White.copy(alpha = 0.12f), radius = 6f + (i % 3) * 3f, center = Offset(bx, size.height * (0.2f + (i % 4) * 0.18f)))
                }

                val minDim = min(size.width, size.height)
                for (f in fishList) {
                    if (f.caught) continue
                    val fx = f.x * size.width
                    val fy = f.y * size.height
                    val r = f.radius * minDim
                    val dir = if (f.vx >= 0f) 1f else -1f

                    val tail = Path().apply {
                        moveTo(fx - dir * r * 0.85f, fy)
                        lineTo(fx - dir * r * 1.65f, fy - r * 0.65f)
                        lineTo(fx - dir * r * 1.65f, fy + r * 0.65f)
                        close()
                    }
                    drawPath(tail, color = f.color.copy(alpha = 0.85f))
                    drawOval(
                        color = f.color,
                        topLeft = Offset(fx - r * 1.15f, fy - r * 0.68f),
                        size = Size(r * 2.3f, r * 1.36f)
                    )
                    drawCircle(Color.White, radius = r * 0.22f, center = Offset(fx + dir * r * 0.52f, fy - r * 0.16f))
                    drawCircle(Color(0xFF0F172A), radius = r * 0.11f, center = Offset(fx + dir * r * 0.56f, fy - r * 0.16f))
                }

                netCenter?.let { c ->
                    val cx = c.x * size.width
                    val cy = c.y * size.height
                    val nr = netRadius * minDim
                    drawCircle(Color(0xFFFDE047).copy(alpha = 0.16f), radius = nr, center = Offset(cx, cy))
                    drawCircle(Color(0xFFFDE047), radius = nr, center = Offset(cx, cy), style = Stroke(3.5f))
                    for (k in -2..2) {
                        val off = k * (nr * 0.35f)
                        val span = sqrt((nr * nr - off * off).coerceAtLeast(0f))
                        drawLine(Color(0xFFFDE047).copy(alpha = 0.55f), Offset(cx - span, cy + off), Offset(cx + span, cy + off), 1.5f)
                        drawLine(Color(0xFFFDE047).copy(alpha = 0.55f), Offset(cx + off, cy - span), Offset(cx + off, cy + span), 1.5f)
                    }
                }
            }
        }

        B5ToolButton("RECAST SCHOOL", Icons.Rounded.Refresh, Modifier.fillMaxWidth()) {
            fishList = spawnSchool(level + Random.nextInt(1, 50))
            score = 0
            castsLeft = maxCasts
            netCenter = null
            won = false
            status = "Fresh reef school! Tap to cast net!"
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. SAVE THE DOGGY (DRAW SHIELD VS BEES)
// ─────────────────────────────────────────────────────────────────────────────
private data class SwarmBee(val x: Float, val y: Float, val vx: Float, val vy: Float)

@Composable
fun SaveTheDoggyEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val level = store.statsFor(game).currentLevel.coerceAtLeast(1)
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val beeCount = (5 + level).coerceAtMost(12)
    val dogCenter = Offset(0.5f, 0.72f)
    val hiveCenter = Offset(0.5f, 0.16f)

    var shieldPoints by remember(level) { mutableStateOf<List<Offset>>(emptyList()) }
    var bees by remember(level) { mutableStateOf<List<SwarmBee>>(emptyList()) }
    var defending by remember(level) { mutableStateOf(false) }
    var timeLeft by remember(level) { mutableStateOf(5.0f) }
    var stung by remember(level) { mutableStateOf(false) }
    var won by remember(level) { mutableStateOf(false) }
    var status by remember(level) { mutableStateOf("Draw a golden dome around the puppy, then tap DEFEND!") }

    fun reset() {
        shieldPoints = emptyList()
        bees = emptyList()
        defending = false
        timeLeft = 5.0f
        stung = false
        won = false
        status = "Draw a protective barrier over the puppy!"
    }

    fun startDefense() {
        if (defending || won) return
        val rng = Random(level * 419 + shieldPoints.size)
        bees = List(beeCount) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            SwarmBee(
                x = hiveCenter.x + cos(a) * 0.05f,
                y = hiveCenter.y + sin(a) * 0.05f,
                vx = (rng.nextFloat() - 0.5f) * 0.02f,
                vy = 0.012f + rng.nextFloat() * 0.01f
            )
        }
        defending = true
        stung = false
        timeLeft = 5.0f
        status = "HOLD FOR 5 SECONDS! Bees incoming!"
        store.playTap()
    }

    LaunchedEffect(defending, won, stung) {
        if (!defending || won || stung) return@LaunchedEffect
        while (defending && !won && !stung) {
            delay(36L)
            timeLeft = (timeLeft - 0.036f).coerceAtLeast(0f)
            var hitDog = false
            bees = bees.map { b ->
                val dx = dogCenter.x - b.x
                val dy = dogCenter.y - b.y
                val d = hypot(dx, dy).coerceAtLeast(0.001f)
                var nvx = b.vx * 0.92f + (dx / d) * 0.0032f
                var nvy = b.vy * 0.92f + (dy / d) * 0.0032f
                var nx = b.x + nvx
                var ny = b.y + nvy

                for (pt in shieldPoints) {
                    val sd = hypot(nx - pt.x, ny - pt.y)
                    if (sd < 0.055f) {
                        val pushX = (nx - pt.x) / sd.coerceAtLeast(0.001f)
                        val pushY = (ny - pt.y) / sd.coerceAtLeast(0.001f)
                        nvx = pushX * 0.024f
                        nvy = pushY * 0.024f
                        nx = pt.x + pushX * 0.06f
                        ny = pt.y + pushY * 0.06f
                        break
                    }
                }
                if (hypot(nx - dogCenter.x, ny - dogCenter.y) < 0.085f) {
                    hitDog = true
                }
                SwarmBee(nx.coerceIn(0.04f, 0.96f), ny.coerceIn(0.04f, 0.94f), nvx, nvy)
            }
            if (hitDog) {
                stung = true
                defending = false
                status = "Ouch! A bee slipped through! Draw a tighter dome."
                store.playError()
            } else if (timeLeft <= 0f) {
                won = true
                defending = false
                status = "PUPPY SAVED! +150 pts!"
                store.recordVaultWin(game, 150 + level * 25, "Puppy Saved! Protected from all $beeCount bees!")
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "TIMER" to "${((timeLeft * 10).toInt() / 10.0)}s",
                "BEES" to "$beeCount",
                "INK" to "${(100 - (shieldPoints.size * 2).coerceAtMost(100))}%"
            )
        )
        B5TierProgress(
            left = "Lv.$level • ${diff.tier.label} Shield",
            right = "Hold 5.0s vs $beeCount Bees",
            progress = ((5.0f - timeLeft) / 5.0f).coerceIn(0.05f, 1f)
        )
        B5TurnPill(text = status, accent = if (stung) Color(0xFFEF4444) else Color(0xFFFACC15))

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF13261E),
            border = BorderStroke(1.5.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(defending, won) {
                        detectDragGestures(
                            onDragStart = { start ->
                                if (defending || won) return@detectDragGestures
                                shieldPoints = listOf(Offset(start.x / size.width, start.y / size.height))
                            },
                            onDrag = { change, _ ->
                                if (defending || won || shieldPoints.size >= 50) return@detectDragGestures
                                val pt = Offset(
                                    (change.position.x / size.width).coerceIn(0.03f, 0.97f),
                                    (change.position.y / size.height).coerceIn(0.03f, 0.97f)
                                )
                                val last = shieldPoints.lastOrNull()
                                if (last == null || hypot(pt.x - last.x, pt.y - last.y) >= 0.025f) {
                                    shieldPoints = shieldPoints + pt
                                }
                            }
                        )
                    }
            ) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF0EA5E9), Color(0xFF38BDF8), Color(0xFF86EFAC))), size = size)
                drawRect(Color(0xFF16A34A), topLeft = Offset(0f, size.height * 0.80f), size = Size(size.width, size.height * 0.20f))

                val hx = hiveCenter.x * size.width
                val hy = hiveCenter.y * size.height
                drawOval(Color(0xFFD97706), topLeft = Offset(hx - 34f, hy - 26f), size = Size(68f, 52f))
                drawOval(Color(0xFFF59E0B), topLeft = Offset(hx - 28f, hy - 18f), size = Size(56f, 36f))
                drawCircle(Color(0xFF451A03), radius = 9f, center = Offset(hx, hy + 4f))

                val dx = dogCenter.x * size.width
                val dy = dogCenter.y * size.height
                drawOval(Color(0xFF92400E), topLeft = Offset(dx - 38f, dy - 18f), size = Size(18f, 36f))
                drawOval(Color(0xFF92400E), topLeft = Offset(dx + 20f, dy - 18f), size = Size(18f, 36f))
                drawCircle(Color(0xFFFDE68A), radius = 30f, center = Offset(dx, dy))
                drawCircle(Color(0xFFD97706), radius = 30f, center = Offset(dx, dy), style = Stroke(3f))
                drawCircle(Color(0xFF1E293B), radius = 4.5f, center = Offset(dx - 10f, dy - 6f))
                drawCircle(Color(0xFF1E293B), radius = 4.5f, center = Offset(dx + 10f, dy - 6f))
                drawOval(Color(0xFF451A03), topLeft = Offset(dx - 6f, dy + 2f), size = Size(12f, 8f))

                if (shieldPoints.size >= 2) {
                    val path = Path().apply {
                        moveTo(shieldPoints.first().x * size.width, shieldPoints.first().y * size.height)
                        for (i in 1 until shieldPoints.size) {
                            lineTo(shieldPoints[i].x * size.width, shieldPoints[i].y * size.height)
                        }
                    }
                    drawPath(path, color = Color(0xFF451A03), style = Stroke(width = 16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(path, color = Color(0xFFFACC15), style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }

                for (b in bees) {
                    val bx = b.x * size.width
                    val by = b.y * size.height
                    drawCircle(Color(0xFFFACC15), radius = 9f, center = Offset(bx, by))
                    drawLine(Color(0xFF1E293B), Offset(bx - 3f, by - 7f), Offset(bx - 3f, by + 7f), 2.5f)
                    drawLine(Color(0xFF1E293B), Offset(bx + 3f, by - 7f), Offset(bx + 3f, by + 7f), 2.5f)
                    drawCircle(Color.White.copy(alpha = 0.75f), radius = 5f, center = Offset(bx - 5f, by - 8f))
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("CLEAR", Icons.Rounded.DeleteOutline, Modifier.weight(1f)) { reset() }
            B5PrimaryButton(
                label = if (defending) "DEFENDING..." else "DEFEND PUPPY!",
                icon = Icons.Rounded.Shield,
                modifier = Modifier.weight(1.5f)
            ) { startDefense() }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. TRAP PATH HEX (SURROUND THE FOX)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun TrapPathHexEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val level = store.statsFor(game).currentLevel.coerceAtLeast(1)
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val gridN = 9

    fun hexNeighbors(r: Int, c: Int): List<Pair<Int, Int>> {
        val offsets = if (r % 2 == 0) {
            listOf(-1 to -1, -1 to 0, 0 to -1, 0 to 1, 1 to -1, 1 to 0)
        } else {
            listOf(-1 to 0, -1 to 1, 0 to -1, 0 to 1, 1 to 0, 1 to 1)
        }
        return offsets.mapNotNull { (dr, dc) ->
            val nr = r + dr
            val nc = c + dc
            if (nr in 0 until gridN && nc in 0 until gridN) nr to nc else null
        }
    }

    fun initialBlocked(seed: Int): Set<Pair<Int, Int>> {
        val rng = Random(seed * 311)
        val count = (9 - (level / 3)).coerceIn(5, 9)
        val set = mutableSetOf<Pair<Int, Int>>()
        while (set.size < count) {
            val p = rng.nextInt(gridN) to rng.nextInt(gridN)
            if (p != 4 to 4) set.add(p)
        }
        return set
    }

    fun nextFoxStep(fox: Pair<Int, Int>, blocked: Set<Pair<Int, Int>>): Pair<Int, Int>? {
        val queue = ArrayDeque<Pair<Pair<Int, Int>, List<Pair<Int, Int>>>>()
        val visited = mutableSetOf(fox)
        queue.add(fox to emptyList())
        while (queue.isNotEmpty()) {
            val (cur, path) = queue.removeFirst()
            if (cur != fox && (cur.first == 0 || cur.first == gridN - 1 || cur.second == 0 || cur.second == gridN - 1)) {
                return path.firstOrNull()
            }
            for (n in hexNeighbors(cur.first, cur.second)) {
                if (n !in blocked && n !in visited) {
                    visited.add(n)
                    queue.add(n to (path + n))
                }
            }
        }
        return hexNeighbors(fox.first, fox.second).firstOrNull { it !in blocked }
    }

    var blocked by remember(level) { mutableStateOf(initialBlocked(level)) }
    var fox by remember(level) { mutableStateOf(4 to 4) }
    var fencesUsed by remember(level) { mutableStateOf(0) }
    var gameOver by remember(level) { mutableStateOf(false) }
    var status by remember(level) { mutableStateOf("Tap green hexes to place fences & trap the fox!") }

    fun reset() {
        blocked = initialBlocked(level + Random.nextInt(1, 30))
        fox = 4 to 4
        fencesUsed = 0
        gameOver = false
        status = "Surround the fox before it reaches the border!"
    }

    val openExits = hexNeighbors(fox.first, fox.second).count { it !in blocked }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "FENCES" to "$fencesUsed",
                "EXITS" to "$openExits open",
                "GRID" to "9×9 HEX"
            )
        )
        B5TierProgress(
            left = "Lv.$level • ${diff.tier.label} Trap",
            right = "Surround the Fox",
            progress = ((6 - openExits) / 6f).coerceIn(0.08f, 1f)
        )
        B5TurnPill(text = status, accent = Color(0xFF4ADE80))

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0B1F16),
            border = BorderStroke(1.5.dp, Color(0xFF22C55E).copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(blocked, fox, gameOver) {
                        detectTapGestures { tap ->
                            if (gameOver) return@detectTapGestures
                            val cellR = min(size.width / (gridN + 1.2f), size.height / (gridN * 0.92f + 1.2f)) * 0.52f
                            val startX = (size.width - (gridN + 0.5f) * cellR * 1.92f) / 2f + cellR
                            val startY = (size.height - gridN * cellR * 1.66f) / 2f + cellR

                            var bestCell: Pair<Int, Int>? = null
                            var bestDist = cellR * 1.05f
                            for (r in 0 until gridN) {
                                for (c in 0 until gridN) {
                                    val cx = startX + c * cellR * 1.92f + if (r % 2 == 1) cellR * 0.96f else 0f
                                    val cy = startY + r * cellR * 1.66f
                                    val d = hypot(tap.x - cx, tap.y - cy)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestCell = r to c
                                    }
                                }
                            }
                            val picked = bestCell ?: return@detectTapGestures
                            if (picked == fox || picked in blocked) return@detectTapGestures
                            val newBlocked = blocked + picked
                            blocked = newBlocked
                            fencesUsed++
                            store.playTap()

                            val next = nextFoxStep(fox, newBlocked)
                            if (next == null) {
                                gameOver = true
                                val pts = (240 - fencesUsed * 6).coerceAtLeast(100)
                                status = "FOX TRAPPED in $fencesUsed fences! +$pts pts"
                                store.recordVaultWin(game, pts, "Fox Trapped in $fencesUsed fences!")
                            } else {
                                fox = next
                                if (next.first == 0 || next.first == gridN - 1 || next.second == 0 || next.second == gridN - 1) {
                                    gameOver = true
                                    status = "The fox escaped! Tap NEW MEADOW to try again."
                                    store.playError()
                                }
                            }
                        }
                    }
            ) {
                val cellR = min(size.width / (gridN + 1.2f), size.height / (gridN * 0.92f + 1.2f)) * 0.52f
                val startX = (size.width - (gridN + 0.5f) * cellR * 1.92f) / 2f + cellR
                val startY = (size.height - gridN * cellR * 1.66f) / 2f + cellR

                for (r in 0 until gridN) {
                    for (c in 0 until gridN) {
                        val cx = startX + c * cellR * 1.92f + if (r % 2 == 1) cellR * 0.96f else 0f
                        val cy = startY + r * cellR * 1.66f
                        val isBlocked = (r to c) in blocked
                        val isFox = (r to c) == fox
                        val isEdge = r == 0 || r == gridN - 1 || c == 0 || c == gridN - 1

                        val fill = when {
                            isFox -> Color(0xFFFB923C)
                            isBlocked -> Color(0xFF92400E)
                            isEdge -> Color(0xFF14532D)
                            else -> Color(0xFF166534)
                        }
                        drawCircle(fill, radius = cellR * 0.88f, center = Offset(cx, cy))
                        drawCircle(
                            if (isBlocked) Color(0xFFF59E0B) else Color(0xFF4ADE80).copy(alpha = 0.35f),
                            radius = cellR * 0.88f,
                            center = Offset(cx, cy),
                            style = Stroke(2f)
                        )
                        if (isBlocked) {
                            drawLine(Color(0xFFFDE68A), Offset(cx - cellR * 0.38f, cy - cellR * 0.38f), Offset(cx + cellR * 0.38f, cy + cellR * 0.38f), 3f)
                            drawLine(Color(0xFFFDE68A), Offset(cx + cellR * 0.38f, cy - cellR * 0.38f), Offset(cx - cellR * 0.38f, cy + cellR * 0.38f), 3f)
                        }
                        if (isFox) {
                            drawCircle(Color(0xFFEA580C), radius = cellR * 0.65f, center = Offset(cx, cy))
                            drawCircle(Color.White, radius = cellR * 0.16f, center = Offset(cx - cellR * 0.22f, cy - cellR * 0.12f))
                            drawCircle(Color.White, radius = cellR * 0.16f, center = Offset(cx + cellR * 0.22f, cy - cellR * 0.12f))
                            drawCircle(Color(0xFF0F172A), radius = cellR * 0.08f, center = Offset(cx - cellR * 0.22f, cy - cellR * 0.12f))
                            drawCircle(Color(0xFF0F172A), radius = cellR * 0.08f, center = Offset(cx + cellR * 0.22f, cy - cellR * 0.12f))
                        }
                    }
                }
            }
        }

        B5PrimaryButton("NEW MEADOW", Icons.Rounded.Refresh, Modifier.fillMaxWidth()) { reset() }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 5. ARCHERY WIND MASTER (BULLSEYE RANGE)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun ArcheryWindMasterEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val level = store.statsFor(game).currentLevel.coerceAtLeast(1)
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val targetGoal = 34 + (level - 1) * 4

    var score by remember(level) { mutableStateOf(0) }
    var arrowsLeft by remember(level) { mutableStateOf(5) }
    var windX by remember(level) { mutableStateOf((Random(level * 89).nextFloat() - 0.5f) * 0.18f) }
    var phase by remember(level) { mutableStateOf(0f) }
    var hits by remember(level) { mutableStateOf<List<Offset>>(emptyList()) }
    var status by remember(level) { mutableStateOf("Time your release! Compensate for live wind drift.") }
    var won by remember(level) { mutableStateOf(false) }

    LaunchedEffect(level, won) {
        if (won) return@LaunchedEffect
        while (!won) {
            delay(24L)
            phase += 0.06f + (level * 0.006f).coerceAtMost(0.05f)
        }
    }

    val aimX = 0.5f + sin(phase) * 0.28f
    val aimY = 0.5f + cos(phase * 1.37f) * 0.22f

    fun fireArrow() {
        if (won || arrowsLeft <= 0) return
        val landX = (aimX + windX).coerceIn(0.08f, 0.92f)
        val landY = aimY.coerceIn(0.08f, 0.92f)
        val dist = hypot(landX - 0.5f, landY - 0.5f)
        val pts = when {
            dist < 0.07f -> 10
            dist < 0.14f -> 9
            dist < 0.21f -> 8
            dist < 0.28f -> 6
            dist < 0.35f -> 4
            else -> 0
        }
        hits = hits + Offset(landX, landY)
        score += pts
        arrowsLeft--
        windX = ((Random.nextFloat() - 0.5f) * (0.14f + level * 0.015f)).coerceIn(-0.22f, 0.22f)
        if (pts >= 9) store.playGood(3) else store.playTap()
        status = when {
            pts == 10 -> "BULLSEYE! +10 pts!"
            pts >= 8 -> "Great shot! +$pts pts"
            pts > 0 -> "Hit! +$pts pts"
            else -> "Miss! Watch the wind arrow."
        }
        if (score >= targetGoal) {
            won = true
            store.recordVaultWin(game, score * 6, "Bullseye Champion! Scored $score/$targetGoal!")
        } else if (arrowsLeft == 0) {
            status = "Round done: $score/$targetGoal pts. Tap NEW QUIVER!"
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val windDir = if (windX >= 0f) "→ ${(abs(windX) * 50).toInt()} mph" else "← ${(abs(windX) * 50).toInt()} mph"
        VaultStatBar(
            listOf(
                "SCORE" to "$score / $targetGoal",
                "ARROWS" to "$arrowsLeft left",
                "WIND" to windDir
            )
        )
        B5TierProgress(
            left = "Lv.$level • ${diff.tier.label} Range",
            right = "Goal $targetGoal in 5 arrows",
            progress = (score.toFloat() / targetGoal).coerceIn(0.05f, 1f)
        )
        B5TurnPill(text = status, accent = Color(0xFFFACC15))

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0F241A),
            border = BorderStroke(1.5.dp, Color(0xFF22C55E).copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(won, arrowsLeft, aimX, aimY, windX) {
                        detectTapGestures { fireArrow() }
                    }
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxR = min(size.width, size.height) * 0.42f

                drawCircle(Color.White, radius = maxR, center = Offset(cx, cy))
                drawCircle(Color(0xFF1E293B), radius = maxR * 0.80f, center = Offset(cx, cy))
                drawCircle(Color(0xFF0284C7), radius = maxR * 0.60f, center = Offset(cx, cy))
                drawCircle(Color(0xFFDC2626), radius = maxR * 0.40f, center = Offset(cx, cy))
                drawCircle(Color(0xFFFACC15), radius = maxR * 0.20f, center = Offset(cx, cy))

                for (h in hits) {
                    val hx = h.x * size.width
                    val hy = h.y * size.height
                    drawCircle(Color(0xFF0F172A), radius = 6f, center = Offset(hx, hy))
                    drawLine(Color(0xFFF97316), Offset(hx, hy), Offset(hx + 16f, hy - 18f), 3.5f, StrokeCap.Round)
                }

                val rx = aimX * size.width
                val ry = aimY * size.height
                drawCircle(Color(0xFF22C55E), radius = 16f, center = Offset(rx, ry), style = Stroke(3f))
                drawLine(Color(0xFF22C55E), Offset(rx - 22f, ry), Offset(rx + 22f, ry), 2.5f)
                drawLine(Color(0xFF22C55E), Offset(rx, ry - 22f), Offset(rx, ry + 22f), 2.5f)
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("NEW QUIVER", Icons.Rounded.Refresh, Modifier.weight(1f)) {
                score = 0
                arrowsLeft = 5
                hits = emptyList()
                won = false
                status = "Fresh 5 arrows! Aim against the wind!"
            }
            B5PrimaryButton("LOOSE ARROW!", Icons.Rounded.MyLocation, Modifier.weight(1.4f)) { fireArrow() }
        }
    }
}
