package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// =====================================================================================
// HEAVY PLAY STORE FLAGSHIP ENGINES (Completing 100% of Play Store Top-Charts Genres):
//   1. Metro 3-Lane Surfer   (Subway Surfers style — 3-lane rail tracks, trains, jump & coins)
//   2. Garden Lane Defense   (Plants vs Zombies style — 5x7 lawn, Sun, Pea/Sun/Wall plants, waves)
//   3. Shadow Blade Survival (Shadow of Death / Zombie Hunter — arena action, auto-aim, XP upgrades)
//   4. Tricky Brain Riddles  (Brain Test style — visual trick puzzles, 3 hearts & Hint)
//   5. Pocket Hotel Tycoon   (My Perfect Hotel / Township — rooms, farm, upgrades & cash goals)
//   6. Pocket Pet Buddy      (My Talking Tom 2 / Toca World — pet care, mini-play, accessories)
// =====================================================================================

// =====================================================================================
// 1. METRO 3-LANE SURFER (Subway Surfers style)
// =====================================================================================

private data class PsMetroObj(val id: Int, val lane: Int, val z: Float, val kind: Int) // kind: 0=coin, 1=low barrier (jumpable), 2=subway train

@Composable
fun MetroLaneSurferEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val goalMeters = 250 + activeLevel * 60
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var lane by remember(matchKey) { mutableStateOf(1) } // 0, 1, 2
    var jumpTime by remember(matchKey) { mutableStateOf(0f) }
    var distance by remember(matchKey) { mutableStateOf(0f) }
    var coins by remember(matchKey) { mutableStateOf(0) }
    var lives by remember(matchKey) { mutableStateOf(3) }
    var objects by remember(matchKey) {
        mutableStateOf(
            listOf(
                PsMetroObj(1, 1, 0.35f, 0),
                PsMetroObj(2, 1, 0.45f, 0),
                PsMetroObj(3, 0, 0.25f, 2),
                PsMetroObj(4, 2, 0.55f, 1)
            )
        )
    }
    var nextId by remember(matchKey) { mutableStateOf(5) }
    var running by remember(matchKey) { mutableStateOf(true) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val speed = (0.52f + activeLevel * 0.055f).coerceAtMost(1.05f)

    LaunchedEffect(matchKey, running, finished) {
        if (!running || finished) return@LaunchedEffect
        val rnd = Random(activeLevel * 91 + roundIdx * 17 + 7)
        var spawnAccum = 0f
        while (running && !finished) {
            delay(16L)
            val dt = 0.016f
            distance += speed * 42f * dt
            if (jumpTime > 0f) jumpTime = (jumpTime - dt).coerceAtLeast(0f)
            spawnAccum += dt

            val next = ArrayList<PsMetroObj>(objects.size + 2)
            var hitCrash = false
            for (o in objects) {
                val nz = o.z + speed * dt
                if (nz in 0.80f..0.90f && o.lane == lane) {
                    when (o.kind) {
                        0 -> { coins += 10; store.playChipClink(); continue }
                        1 -> if (jumpTime <= 0.05f) { hitCrash = true; continue }
                        2 -> { hitCrash = true; continue }
                    }
                }
                if (nz <= 1.05f) next += o.copy(z = nz)
            }
            if (hitCrash) {
                lives = (lives - 1).coerceAtLeast(0)
                store.playError()
                if (lives <= 0 && !finished) {
                    finished = true; running = false
                    store.recordVaultLoss(game, "Train Crash!", "Ran ${distance.toInt()}m / ${goalMeters}m. Dodge trains & jump barriers!")
                }
            }
            if (spawnAccum > (0.62f - activeLevel * 0.03f).coerceAtLeast(0.28f) && !finished) {
                spawnAccum = 0f
                val l = rnd.nextInt(3)
                val k = when (rnd.nextInt(10)) {
                    in 0..4 -> 0 // coin
                    in 5..7 -> 1 // jumpable barrier
                    else -> 2    // subway train
                }
                next += PsMetroObj(nextId++, l, 0.04f, k)
            }
            objects = next

            if (distance >= goalMeters && !finished) {
                finished = true; running = false
                store.playGood()
                store.recordVaultWin(game, 340 + coins + lives * 60, "Surfed ${goalMeters}m! Coins collected: $coins")
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Run" to "${distance.toInt()}m/${goalMeters}m",
            "Coins" to "$coins",
            "Hearts" to "♥".repeat(lives) + "♡".repeat((3 - lives).coerceAtLeast(0))
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Metro",
            right = "Swipe or Tap Lanes • Jump Barriers",
            progress = (distance / goalMeters).coerceIn(0.03f, 1f)
        )

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0F172A),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // Perspective metro tunnel sky & tracks
                drawRect(Brush.verticalGradient(listOf(Color(0xFF1E1B4B), Color(0xFF0F172A), Color(0xFF1E293B))))
                val vanishX = size.width / 2f
                val vanishY = size.height * 0.08f
                val railXs = listOf(0.06f, 0.35f, 0.65f, 0.94f)
                railXs.forEach { rx ->
                    drawLine(Color(0xFF64748B), Offset(vanishX + (rx - 0.5f) * size.width * 0.32f, vanishY), Offset(rx * size.width, size.height), strokeWidth = 3f)
                }

                fun laneCenter(l: Int, z: Float): Offset {
                    val spread = 0.32f + z * 0.68f
                    val base = (l - 1) * size.width * 0.30f * spread
                    return Offset(vanishX + base, vanishY + z * (size.height - vanishY))
                }

                // Draw objects back-to-front by z
                objects.sortedBy { it.z }.forEach { o ->
                    val pt = laneCenter(o.lane, o.z)
                    val sc = 0.35f + o.z * 0.85f
                    when (o.kind) {
                        0 -> {
                            drawCircle(VaultPalette.Gold, 13f * sc, pt)
                            drawCircle(Color(0xFFFEF08A), 6f * sc, pt)
                        }
                        1 -> {
                            drawRoundRect(Color(0xFFF97316), Offset(pt.x - 34f * sc, pt.y - 12f * sc), Size(68f * sc, 20f * sc), CornerRadius(6f, 6f))
                            drawRoundRect(Color.White, Offset(pt.x - 34f * sc, pt.y - 12f * sc), Size(68f * sc, 20f * sc), CornerRadius(6f, 6f), style = Stroke(2f))
                        }
                        2 -> {
                            drawRoundRect(Color(0xFFDC2626), Offset(pt.x - 36f * sc, pt.y - 54f * sc), Size(72f * sc, 64f * sc), CornerRadius(10f, 10f))
                            drawRoundRect(Color(0xFFBAE6FD), Offset(pt.x - 26f * sc, pt.y - 44f * sc), Size(52f * sc, 22f * sc), CornerRadius(5f, 5f))
                            drawCircle(Color(0xFFFDE047), 5f * sc, Offset(pt.x - 20f * sc, pt.y - 8f * sc))
                            drawCircle(Color(0xFFFDE047), 5f * sc, Offset(pt.x + 20f * sc, pt.y - 8f * sc))
                        }
                    }
                }

                // Player Runner + Jump elevation
                val pBase = laneCenter(lane, 0.86f)
                val jumpLift = if (jumpTime > 0f) sin((jumpTime / 0.55f) * kotlin.math.PI).toFloat() * 58f else 0f
                drawCircle(Color.Black.copy(alpha = 0.35f), 20f, Offset(pBase.x, pBase.y + 14f))
                drawCircle(Color(0xFF38BDF8), 22f, Offset(pBase.x, pBase.y - jumpLift))
                drawCircle(VaultPalette.Gold, 22f, Offset(pBase.x, pBase.y - jumpLift), style = Stroke(3.5f))
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Left", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, Modifier.weight(1f), enabled = !finished) {
                lane = (lane - 1).coerceAtLeast(0); store.playTap()
            }
            B5PrimaryButton("JUMP ▲", Icons.Rounded.ArrowUpward, Modifier.weight(1.2f), enabled = !finished && jumpTime <= 0.05f) {
                jumpTime = 0.55f; store.playSwipeNote(4)
            }
            B5ToolButton("Right", Icons.AutoMirrored.Rounded.KeyboardArrowRight, Modifier.weight(1f), enabled = !finished) {
                lane = (lane + 1).coerceAtMost(2); store.playTap()
            }
        }
    }
}

// =====================================================================================
// 2. GARDEN LANE DEFENSE (Plants vs. Zombies style — 5x7 Lawn, Sun, 3 Plants & Waves)
// =====================================================================================

private data class PsGardenPlant(val row: Int, val col: Int, val kind: Int, val hp: Int, val cd: Float = 0f) // 0=Pea(50), 1=Sun(25), 2=Wall(40)
private data class PsGardenZombie(val id: Int, val row: Int, val x: Float, val hp: Int, val maxHp: Int)
private data class PsGardenPea(val row: Int, val x: Float)

@Composable
fun GardenLaneDefenseEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val totalZombies = 10 + activeLevel * 4
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var sun by remember(matchKey) { mutableStateOf(125) }
    var selectedPlant by remember(matchKey) { mutableStateOf(0) } // 0 Pea(50), 1 Sun(25), 2 Wall(40)
    var plants by remember(matchKey) { mutableStateOf(listOf(PsGardenPlant(2, 1, 0, 100), PsGardenPlant(1, 0, 1, 80))) }
    var zombies by remember(matchKey) { mutableStateOf(listOf(PsGardenZombie(1, 2, 6.4f, 60, 60))) }
    var peas by remember(matchKey) { mutableStateOf<List<PsGardenPea>>(emptyList()) }
    var spawned by remember(matchKey) { mutableStateOf(1) }
    var defeated by remember(matchKey) { mutableStateOf(0) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val costs = intArrayOf(50, 25, 40)

    LaunchedEffect(matchKey, finished) {
        val rnd = Random(activeLevel * 67 + roundIdx * 23 + 19)
        var sunTick = 0f
        var spawnTick = 0f
        var zId = 2
        while (!finished) {
            delay(50L)
            val dt = 0.05f
            sunTick += dt
            spawnTick += dt
            if (sunTick >= 2.6f) {
                sunTick = 0f
                val sunFlowers = plants.count { it.kind == 1 }
                sun += 15 + sunFlowers * 15
            }
            if (spawned < totalZombies && spawnTick >= (3.2f - activeLevel * 0.18f).coerceAtLeast(1.1f)) {
                spawnTick = 0f
                val row = rnd.nextInt(5)
                val hp = 50 + activeLevel * 14
                zombies = zombies + PsGardenZombie(zId++, row, 6.8f, hp, hp)
                spawned++
            }

            // Plants shoot peas if zombie in lane
            val newPeas = peas.map { it.copy(x = it.x + 3.2f * dt) }.filter { it.x <= 7.2f }.toMutableList()
            val updatedPlants = plants.map { p ->
                var cd = p.cd - dt
                if (p.kind == 0 && cd <= 0f && zombies.any { it.row == p.row && it.x > p.col }) {
                    newPeas += PsGardenPea(p.row, p.col + 0.5f)
                    cd = 1.15f
                }
                p.copy(cd = cd)
            }.toMutableList()

            // Move zombies & resolve collisions
            val survivingZ = ArrayList<PsGardenZombie>()
            for (z in zombies) {
                var curHp = z.hp
                // Check pea hits
                val iter = newPeas.iterator()
                while (iter.hasNext()) {
                    val pea = iter.next()
                    if (pea.row == z.row && abs(pea.x - z.x) < 0.35f) {
                        curHp -= 20
                        iter.remove()
                        store.playTap()
                    }
                }
                if (curHp <= 0) {
                    defeated++
                    sun += 10
                    store.playGood()
                    continue
                }
                // Check plant blocking
                val blockerIdx = updatedPlants.indexOfFirst { it.row == z.row && abs(z.x - it.col) < 0.42f }
                if (blockerIdx >= 0) {
                    val bp = updatedPlants[blockerIdx]
                    val nhp = bp.hp - 1
                    if (nhp <= 0) updatedPlants.removeAt(blockerIdx) else updatedPlants[blockerIdx] = bp.copy(hp = nhp)
                    survivingZ += z.copy(hp = curHp)
                } else {
                    val nx = z.x - (0.34f + activeLevel * 0.025f) * dt
                    if (nx <= -0.2f && !finished) {
                        finished = true
                        store.playError()
                        store.recordVaultLoss(game, "Lawn Breached!", "Defeated $defeated/$totalZombies zombies. Plant Pea Shooters & Shields!")
                    } else {
                        survivingZ += z.copy(x = nx, hp = curHp)
                    }
                }
            }
            plants = updatedPlants
            zombies = survivingZ
            peas = newPeas

            if (defeated >= totalZombies && !finished) {
                finished = true
                store.recordVaultWin(game, 380 + sun + activeLevel * 40, "Backyard Saved! Cleared all $totalZombies zombies.")
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Sun" to "☀ $sun",
            "Wave" to "$defeated/$totalZombies",
            "Plants" to "${plants.size}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Garden",
            right = "Tap Lawn to Plant Defenders",
            progress = defeated.toFloat() / totalZombies
        )

        // 5x7 Backyard Lawn Grid
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF14532D),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Box(Modifier.fillMaxSize().padding(6.dp)) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (r in 0 until 5) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (c in 0 until 7) {
                                val existing = plants.firstOrNull { it.row == r && it.col == c }
                                val even = (r + c) % 2 == 0
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (even) Color(0xFF16A34A) else Color(0xFF15803D))
                                        .clickable(enabled = !finished && existing == null) {
                                            val cost = costs[selectedPlant]
                                            if (sun >= cost) {
                                                sun -= cost
                                                val hp = if (selectedPlant == 2) 320 else 90
                                                plants = plants + PsGardenPlant(r, c, selectedPlant, hp)
                                                store.playWoodPieceThud()
                                            } else {
                                                store.playError()
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (existing != null) {
                                        val col = when (existing.kind) {
                                            0 -> Color(0xFF4ADE80)
                                            1 -> Color(0xFFFACC15)
                                            else -> Color(0xFFB45309)
                                        }
                                        val sym = when (existing.kind) { 0 -> "🌱"; 1 -> "🌻"; else -> "🛡" }
                                        Box(
                                            Modifier.size(30.dp).clip(CircleShape).background(col.copy(alpha = 0.35f))
                                                .border(1.5.dp, col, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(sym, fontSize = 15.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Overlay Canvas for moving peas & zombies
                Canvas(Modifier.fillMaxSize()) {
                    val rowH = size.height / 5f
                    val colW = size.width / 7f
                    peas.forEach { pea ->
                        drawCircle(Color(0xFF86EFAC), 7f, Offset(pea.x * colW, (pea.row + 0.5f) * rowH))
                    }
                    zombies.forEach { z ->
                        val zx = z.x * colW
                        val zy = (z.row + 0.5f) * rowH
                        drawCircle(Color(0xFF7C3AED), 15f, Offset(zx, zy))
                        drawCircle(Color(0xFFEF4444), 15f, Offset(zx, zy), style = Stroke(2.5f))
                        val hpFrac = (z.hp.toFloat() / z.maxHp).coerceIn(0f, 1f)
                        drawRect(Color.Black, Offset(zx - 14f, zy - 22f), Size(28f, 4f))
                        drawRect(Color(0xFFEF4444), Offset(zx - 14f, zy - 22f), Size(28f * hpFrac, 4f))
                    }
                }
            }
        }

        // Plant Card Selector
        B5ModePills(listOf("🌱 Pea 50", "🌻 Sun 25", "🛡 Wall 40"), selectedPlant) {
            store.playTap(); selectedPlant = it
        }
        B5PrimaryButton("Restart Lawn", Icons.Rounded.Refresh, Modifier.fillMaxWidth()) {
            store.playTap(); roundIdx++
        }
    }
}

// =====================================================================================
// 3. SHADOW BLADE SURVIVAL (Shadow of Death / Zombie Hunter style)
// =====================================================================================

private data class PsArenaEnemy(val id: Int, val x: Float, val y: Float, val hp: Int)
private data class PsArenaBolt(val x: Float, val y: Float, val vx: Float, val vy: Float)

@Composable
fun ShadowBladeSurvivalEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val targetKills = 16 + activeLevel * 5
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var hero by remember(matchKey) { mutableStateOf(Offset(0.5f, 0.55f)) }
    var hp by remember(matchKey) { mutableStateOf(100) }
    var kills by remember(matchKey) { mutableStateOf(0) }
    var powerLv by remember(matchKey) { mutableStateOf(1) }
    var enemies by remember(matchKey) {
        mutableStateOf(listOf(PsArenaEnemy(1, 0.2f, 0.15f, 2), PsArenaEnemy(2, 0.8f, 0.2f, 2)))
    }
    var bolts by remember(matchKey) { mutableStateOf<List<PsArenaBolt>>(emptyList()) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    LaunchedEffect(matchKey, finished) {
        val rnd = Random(activeLevel * 103 + roundIdx * 31 + 9)
        var frame = 0
        var eid = 3
        while (!finished) {
            delay(28L)
            frame++
            // Spawn wave
            if (frame % (24 - activeLevel.coerceAtMost(12)) == 0 && enemies.size < 14) {
                val edge = rnd.nextInt(4)
                val sx = when (edge) { 0 -> rnd.nextFloat(); 1 -> rnd.nextFloat(); 2 -> 0.04f; else -> 0.96f }
                val sy = when (edge) { 0 -> 0.04f; 1 -> 0.96f; else -> rnd.nextFloat() }
                enemies = enemies + PsArenaEnemy(eid++, sx, sy, 2 + activeLevel / 3)
            }
            // Auto-aim twin plasma blades at closest enemy
            val fireRate = (12 - powerLv * 2).coerceAtLeast(5)
            val nextBolts = bolts.map { it.copy(x = it.x + it.vx, y = it.y + it.vy) }
                .filter { it.x in 0f..1f && it.y in 0f..1f }.toMutableList()
            if (frame % fireRate == 0 && enemies.isNotEmpty()) {
                val target = enemies.minByOrNull { hypot(it.x - hero.x, it.y - hero.y) }!!
                val ang = atan2((target.y - hero.y).toDouble(), (target.x - hero.x).toDouble())
                nextBolts += PsArenaBolt(hero.x, hero.y, (cos(ang) * 0.045).toFloat(), (sin(ang) * 0.045).toFloat())
            }
            // Move enemies & resolve hits
            val nextEnemies = ArrayList<PsArenaEnemy>()
            for (e in enemies) {
                var ehp = e.hp
                val itB = nextBolts.iterator()
                while (itB.hasNext()) {
                    val b = itB.next()
                    if (hypot(b.x - e.x, b.y - e.y) < 0.06f) {
                        ehp--
                        itB.remove()
                        store.playTap()
                    }
                }
                if (ehp <= 0) {
                    kills++
                    powerLv = 1 + kills / 8
                    store.playChipClink()
                    continue
                }
                val dist = hypot(hero.x - e.x, hero.y - e.y).coerceAtLeast(0.001f)
                val spd = 0.0065f + activeLevel * 0.0007f
                val nx = e.x + ((hero.x - e.x) / dist) * spd
                val ny = e.y + ((hero.y - e.y) / dist) * spd
                if (dist < 0.065f) {
                    hp = (hp - 12).coerceAtLeast(0)
                    store.playError()
                    if (hp <= 0 && !finished) {
                        finished = true
                        store.recordVaultLoss(game, "Overwhelmed!", "Defeated $kills/$targetKills shadows. Keep moving!")
                    }
                } else {
                    nextEnemies += e.copy(x = nx, y = ny, hp = ehp)
                }
            }
            enemies = nextEnemies
            bolts = nextBolts
            if (kills >= targetKills && !finished) {
                finished = true
                store.playGood()
                store.recordVaultWin(game, 360 + hp * 3 + powerLv * 50, "Arena Cleared! Defeated all $targetKills shadows.")
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Kills" to "$kills/$targetKills",
            "HP" to "$hp%",
            "Blade" to "Lv.$powerLv"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Arena",
            right = "Drag to Move • Auto-Blade Active",
            progress = kills.toFloat() / targetKills
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(matchKey, finished) {
                    detectDragGestures { change, drag ->
                        if (!finished) {
                            change.consume()
                            hero = Offset(
                                (hero.x + drag.x / size.width).coerceIn(0.08f, 0.92f),
                                (hero.y + drag.y / size.height).coerceIn(0.08f, 0.92f)
                            )
                        }
                    }
                },
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF140A18),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF2B102E), Color(0xFF0B0612))))
                bolts.forEach { b ->
                    drawCircle(Color(0xFF38BDF8), 6f, Offset(b.x * size.width, b.y * size.height))
                }
                enemies.forEach { e ->
                    val pt = Offset(e.x * size.width, e.y * size.height)
                    drawCircle(Color(0xFFDC2626), 16f, pt)
                    drawCircle(Color(0xFFFDE047), 4f, Offset(pt.x - 5f, pt.y - 3f))
                    drawCircle(Color(0xFFFDE047), 4f, Offset(pt.x + 5f, pt.y - 3f))
                }
                val hpPt = Offset(hero.x * size.width, hero.y * size.height)
                drawCircle(VaultPalette.Gold.copy(alpha = 0.25f), 32f, hpPt)
                drawCircle(Color(0xFF38BDF8), 18f, hpPt)
                drawCircle(Color.White, 18f, hpPt, style = Stroke(3f))
            }
        }

        B5PrimaryButton("Restart Arena", Icons.Rounded.Refresh, Modifier.fillMaxWidth()) {
            store.playTap(); roundIdx++
        }
    }
}

// =====================================================================================
// 4. TRICKY BRAIN RIDDLES (Brain Test style)
// =====================================================================================

private data class PsBrainRiddle(
    val question: String,
    val emojiVisual: String,
    val options: List<String>,
    val answerIdx: Int,
    val hint: String
)

private val PS_BRAIN_RIDDLES = listOf(
    PsBrainRiddle("A rooster lays an egg on a sloped roof. Which way does it roll?", "🐓 🏠 🥚", listOf("Left", "Right", "Roosters don't lay eggs!", "Straight down"), 2, "Wait… can a rooster lay eggs?"),
    PsBrainRiddle("You pass the person in 2nd place in a race. What place are you in?", "🏃 🥈 🏁", listOf("1st Place", "2nd Place", "3rd Place", "4th Place"), 1, "You took their exact spot!"),
    PsBrainRiddle("Which month of the year has 28 days?", "📅 🗓️ ❓", listOf("February only", "All 12 months!", "Leap years only", "None"), 1, "Every month has at least 28 days!"),
    PsBrainRiddle("How many apples are left if you take 3 from a basket of 5?", "🍎🍎🍎🍎🍎", listOf("2 apples", "3 apples (you took them!)", "5 apples", "0 apples"), 1, "Read carefully: YOU took 3!"),
    PsBrainRiddle("What weighs more: 1 kg of steel or 1 kg of feathers?", "⚖️ 🪶 🔩", listOf("Steel", "Feathers", "They weigh the same!", "Depends on wind"), 2, "Look at the numbers: both are 1 kg!"),
    PsBrainRiddle("A farmer has 17 sheep. All but 9 run away. How many are left?", "🐑 🌾 🏡", listOf("8 sheep", "9 sheep", "17 sheep", "0 sheep"), 1, "'All but 9' means 9 stayed!"),
    PsBrainRiddle("Before Mt. Everest was discovered, what was the tallest mountain?", "🏔️ 🌍 🔍", listOf("K2", "Kilimanjaro", "Still Mt. Everest!", "Alps"), 2, "It was still there before anyone found it!"),
    PsBrainRiddle("What gets wetter the more it dries?", "💧 ☀️ ❓", listOf("A sponge", "A towel", "The ocean", "A cloud"), 1, "You use it after a shower!")
)

@Composable
fun TrickyBrainRiddlesEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    val qCount = 3
    var qIdx by remember(matchKey) { mutableStateOf(0) }
    var lives by remember(matchKey) { mutableStateOf(3) }
    var showHint by remember(matchKey) { mutableStateOf(false) }
    var hintsLeft by remember(matchKey) { mutableStateOf(3) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val riddle = PS_BRAIN_RIDDLES[((activeLevel - 1) * qCount + qIdx) % PS_BRAIN_RIDDLES.size]

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Riddle" to "${qIdx + 1}/$qCount",
            "Hearts" to "♥".repeat(lives) + "♡".repeat((3 - lives).coerceAtLeast(0)),
            "IQ" to "${110 + activeLevel * 5}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label}",
            right = "Think Outside the Box!",
            progress = (qIdx.toFloat() / qCount).coerceIn(0.08f, 1f)
        )

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFFFAF6EE),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Column(
                Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(riddle.emojiVisual, fontSize = 42.sp)
                Text(
                    riddle.question,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF0F172A),
                    textAlign = TextAlign.Center,
                    lineHeight = 23.sp
                )
                if (showHint) {
                    Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFFEF3C7), border = BorderStroke(1.dp, VaultPalette.Gold)) {
                        Text(
                            "💡 ${riddle.hint}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF92400E),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    riddle.options.forEachIndexed { idx, opt ->
                        Surface(
                            onClick = {
                                if (finished) return@Surface
                                if (idx == riddle.answerIdx) {
                                    store.playGood(qIdx + 1)
                                    showHint = false
                                    if (qIdx + 1 >= qCount) {
                                        finished = true
                                        store.recordVaultWin(game, 300 + lives * 50, "Genius! Solved all $qCount tricky riddles!")
                                    } else {
                                        qIdx++
                                    }
                                } else {
                                    lives--
                                    store.playError()
                                    if (lives <= 0 && !finished) {
                                        finished = true
                                        store.recordVaultLoss(game, "Tricked!", "Read every word carefully and try again!")
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF1E293B),
                            border = BorderStroke(1.2.dp, VaultPalette.Gold.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Box(Modifier.fillMaxSize().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                Text(opt, fontSize = 13.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && !showHint && !finished) {
                showHint = true; hintsLeft--; store.playTap()
            }
            B5PrimaryButton("Restart", Icons.Rounded.Refresh, Modifier.weight(1f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// 5. POCKET HOTEL TYCOON (My Perfect Hotel / Township style)
// =====================================================================================

private data class PsTycoonRoom(val name: String, val icon: String, val level: Int, val baseIncome: Int, val upgradeCost: Int)

@Composable
fun PocketHotelTycoonEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val cashGoal = 600 + activeLevel * 450
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var cash by remember(matchKey) { mutableStateOf(120) }
    var guestsServed by remember(matchKey) { mutableStateOf(0) }
    var rooms by remember(matchKey) {
        mutableStateOf(
            listOf(
                PsTycoonRoom("Lobby Suite", "🛏️", 1, 18, 80),
                PsTycoonRoom("Bistro Cafe", "☕", 1, 24, 110),
                PsTycoonRoom("Farm Garden", "🌻", 1, 30, 150),
                PsTycoonRoom("Rooftop Pool", "🏊", 0, 55, 220)
            )
        )
    }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val incomePerSec = rooms.sumOf { it.level * it.baseIncome }

    // Passive resort income every second
    LaunchedEffect(matchKey, finished) {
        while (!finished) {
            delay(1000L)
            val gain = rooms.sumOf { it.level * it.baseIncome }
            if (gain > 0) {
                cash += gain
                if (cash >= cashGoal && !finished) {
                    finished = true
                    store.playGood()
                    store.recordVaultWin(game, 350 + guestsServed * 10, "5-Star Resort! Reached \$$cashGoal revenue!")
                }
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Cash" to "\$$cash",
            "Rate" to "\$$incomePerSec/s",
            "Goal" to "\$$cashGoal"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Resort",
            right = "${((cash * 100) / cashGoal).coerceAtMost(100)}% Target",
            progress = (cash.toFloat() / cashGoal).coerceIn(0.04f, 1f)
        )

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF132238),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rooms.forEachIndexed { idx, room ->
                    val canUpgrade = cash >= room.upgradeCost && !finished
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF1E293B),
                        border = BorderStroke(1.2.dp, if (room.level > 0) VaultPalette.Gold.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    ) {
                        Row(
                            Modifier.fillMaxSize().padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(room.icon, fontSize = 28.sp)
                                Column {
                                    Text("${room.name} (Lv.${room.level})", fontSize = 13.5.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false)
                                    Text(
                                        if (room.level > 0) "+\$${room.level * room.baseIncome}/sec" else "Locked • Tap Upgrade",
                                        fontSize = 11.sp, fontWeight = FontWeight.Bold, color = VaultPalette.Emerald, maxLines = 1, softWrap = false
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    if (canUpgrade) {
                                        cash -= room.upgradeCost
                                        rooms = rooms.mapIndexed { i, r ->
                                            if (i == idx) r.copy(level = r.level + 1, upgradeCost = (r.upgradeCost * 1.55f).toInt()) else r
                                        }
                                        store.playChipClink()
                                    }
                                },
                                enabled = canUpgrade,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("\$${room.upgradeCost}", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton("Serve Guest (+\$${25 + activeLevel * 5})", Icons.Rounded.RoomService, Modifier.weight(1.4f), enabled = !finished) {
                cash += 25 + activeLevel * 5
                guestsServed++
                store.playChipClink()
                if (cash >= cashGoal && !finished) {
                    finished = true
                    store.playGood()
                    store.recordVaultWin(game, 380 + guestsServed * 10, "5-Star Hotel Goal Reached!")
                }
            }
            B5ToolButton("New", Icons.Rounded.Refresh, Modifier.weight(0.65f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// 6. POCKET PET BUDDY (My Talking Tom 2 / Toca World style)
// =====================================================================================

@Composable
fun PocketPetBuddyEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var hunger by remember(matchKey) { mutableStateOf(55) }
    var funStat by remember(matchKey) { mutableStateOf(50) }
    var clean by remember(matchKey) { mutableStateOf(60) }
    var hatIdx by remember(matchKey) { mutableStateOf(0) } // 0=Crown, 1=Cap, 2=Bow
    var moodText by remember(matchKey) { mutableStateOf("Tap Feed, Play & Wash to reach 100% Joy!") }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val joy = (hunger + funStat + clean) / 3

    fun checkJoy() {
        if (hunger >= 100 && funStat >= 100 && clean >= 100 && !finished) {
            finished = true
            store.playGood()
            store.speakPraise("Awesome!")
            store.recordVaultWin(game, 320 + activeLevel * 30, "Buddy is 100% Happy & Leveled Up!")
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Food" to "$hunger%",
            "Fun" to "$funStat%",
            "Clean" to "$clean%"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • Buddy Joy ($joy%)",
            right = "Fill All 3 to 100%",
            progress = joy / 100f
        )
        B5TurnPill(moodText, VaultPalette.Gold)

        // Cozy Pet Room Canvas
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF1E293B),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFFBAE6FD), Color(0xFFFDE68A))))
                    // Cozy rug
                    drawOval(Color(0xFFF43F5E).copy(alpha = 0.35f), Offset(size.width * 0.18f, size.height * 0.72f), Size(size.width * 0.64f, size.height * 0.18f))
                    val cx = size.width / 2f; val cy = size.height * 0.56f
                    // Cute cat/puppy ears
                    drawCircle(Color(0xFFF59E0B), 30f, Offset(cx - 56f, cy - 66f))
                    drawCircle(Color(0xFFF59E0B), 30f, Offset(cx + 56f, cy - 66f))
                    drawCircle(Color(0xFFFCA5A5), 16f, Offset(cx - 56f, cy - 66f))
                    drawCircle(Color(0xFFFCA5A5), 16f, Offset(cx + 56f, cy - 66f))
                    // Body & head
                    drawCircle(Color(0xFFF59E0B), 78f, Offset(cx, cy))
                    drawCircle(Color(0xFFFEF3C7), 44f, Offset(cx, cy + 20f))
                    // Eyes & happy smile
                    drawCircle(Color(0xFF0F172A), 10f, Offset(cx - 26f, cy - 12f))
                    drawCircle(Color(0xFF0F172A), 10f, Offset(cx + 26f, cy - 12f))
                    drawCircle(Color.White, 4f, Offset(cx - 29f, cy - 15f))
                    drawCircle(Color.White, 4f, Offset(cx + 23f, cy - 15f))
                    drawCircle(Color(0xFFEC4899), 8f, Offset(cx, cy + 6f))
                    drawArc(Color(0xFF0F172A), 20f, 140f, false, Offset(cx - 22f, cy + 8f), Size(44f, 24f), style = Stroke(4f, cap = StrokeCap.Round))
                    // Hat accessory
                    val hatCol = when (hatIdx) { 0 -> VaultPalette.Gold; 1 -> Color(0xFF2563EB); else -> Color(0xFFEC4899) }
                    drawRoundRect(hatCol, Offset(cx - 32f, cy - 104f), Size(64f, 28f), CornerRadius(10f, 10f))
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            B5ToolButton("Feed", Icons.Rounded.Fastfood, Modifier.weight(1f), enabled = !finished) {
                hunger = (hunger + 20).coerceAtMost(100)
                moodText = "Yum! Tasty snack!"
                store.playBubblePop(1)
                checkJoy()
            }
            B5ToolButton("Play", Icons.Rounded.SportsEsports, Modifier.weight(1f), enabled = !finished) {
                funStat = (funStat + 20).coerceAtMost(100)
                moodText = "Wheee! Playtime!"
                store.playSwipeNote(3)
                checkJoy()
            }
            B5ToolButton("Wash", Icons.Rounded.Bathtub, Modifier.weight(1f), enabled = !finished) {
                clean = (clean + 20).coerceAtMost(100)
                moodText = "Sparkling clean!"
                store.playBubblePop(3)
                checkJoy()
            }
            B5ToolButton("Hat", Icons.Rounded.Checkroom, Modifier.weight(0.85f), enabled = !finished) {
                hatIdx = (hatIdx + 1) % 3
                moodText = "Looking stylish!"
                store.playTap()
            }
        }
    }
}
