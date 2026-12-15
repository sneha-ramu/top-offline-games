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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.math.*
import kotlin.random.Random

// ═══════════════════════════════════════════════════════════════════════════════
// GRAND RELEASE AAA WAVE 10C — PLAY STORE ANCHOR OVERHAULS (#009–#012)
// #009 TrickyBrainAAAEngine    ("BRAIN_RIDDLES")   — Brain Test Interactive Scenes
// #010 CrosswalkHopAAAEngine   ("CROSSWALK")       — Crossy Road 2.5D + Trains + Chars
// #011 CrowdGateRushAAAEngine  ("CROWD_GATE")      — Mob Control Moving Gates + Champion
// #012 NeonCubeJumpAAAEngine   (CUBE_JUMP_DASH)    — Geometry Dash Pads, Portals & Ship
// ═══════════════════════════════════════════════════════════════════════════════

// ─────────────────────────────────────────────────────────────────────────────
// #009 TRICKY BRAIN RIDDLES (BRAIN TEST INTERACTIVE DRAG/TAP SCENES)
// ─────────────────────────────────────────────────────────────────────────────
private data class BrainTrickScene(
    val prompt: String,
    val hint: String,
    val dragEmoji: String,
    val targetEmoji: String,
    val decoyEmoji: String,
    val isTapTrick: Boolean = false
)

private val BRAIN_TRICK_SCENES = listOf(
    BrainTrickScene("Free the frozen Diamond!", "Drag the ☀️ Sun right onto the 🧊 Ice Cube to melt it!", "☀️", "🧊", "❄️", false),
    BrainTrickScene("Find the hidden Gold Star!", "Drag the ☁️ Cloud away to reveal what's behind it!", "☁️", "⭐", "🌧️", false),
    BrainTrickScene("Feed the hungry Kitten!", "Drag the 🐟 Fish directly to the 🐱 Kitten!", "🐟", "🐱", "🦴", false),
    BrainTrickScene("Wake up the sleepy Owl!", "Tap the 🌙 Moon 3 times to turn night into day!", "🌙", "🦉", "💤", true),
    BrainTrickScene("Open the locked Treasure!", "Drag the 🗝️ Golden Key onto the 🔒 Chest!", "🗝️", "🔒", "🪨", false),
    BrainTrickScene("Grow the tiny Seed fast!", "Drag the 💧 Raindrop onto the 🌱 Seed!", "💧", "🌱", "🔥", false)
)

@Composable
fun TrickyBrainAAAEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }

    var stageIdx by remember(sessionKey) { mutableStateOf(0) } // 3 clever interactive scenes per level!
    val scene = BRAIN_TRICK_SCENES[(level - 1 + stageIdx) % BRAIN_TRICK_SCENES.size]

    var dragPos by remember(sessionKey, stageIdx) { mutableStateOf(Offset(0.24f, 0.30f)) }
    val targetPos = Offset(0.72f, 0.62f)
    var tapsOnTrick by remember(sessionKey, stageIdx) { mutableStateOf(0) }
    var showHint by remember(sessionKey, stageIdx) { mutableStateOf(false) }
    var status by remember(sessionKey, stageIdx) { mutableStateOf(scene.prompt) }
    var won by remember(sessionKey) { mutableStateOf(false) }

    fun solveStage() {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        store.playGood(4)
        if (stageIdx >= 2) {
            won = true
            store.recordVaultWin(game, 260 + level * 40, "IQ Genius! Solved all 3 Tricky Puzzles on Lv.$level!")
        } else {
            stageIdx++
            status = "BRILLIANT! Next trick puzzle…"
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "PUZZLE" to "${stageIdx + 1} / 3",
                "IQ SCORE" to "${110 + level * 8 + stageIdx * 5}",
                "MODE" to if (scene.isTapTrick) "TAP TRICK" else "DRAG TRICK"
            )
        )
        B5TierProgress(
            left = "🧠 Brain Test Lv.$level (${diff.tier.label})",
            right = "Stage ${stageIdx + 1} of 3",
            progress = ((stageIdx + 1) / 3f).coerceIn(0.1f, 1f)
        )
        B5TurnPill(text = if (showHint) "💡 ${scene.hint}" else status, accent = Color(0xFFA855F7))

        // Interactive Drag-and-Tap Visual Scene Card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF15122B),
            border = BorderStroke(2.dp, Color(0xFFA855F7).copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                // Scene Prompt Header inside card
                Text(
                    scene.prompt,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp, start = 16.dp, end = 16.dp)
                )

                // Target Object (stationary)
                Box(
                    modifier = Modifier
                        .offset(x = maxWidth * targetPos.x - 36.dp, y = maxHeight * targetPos.y - 36.dp)
                        .size(72.dp)
                        .background(Color(0xFF251E47), CircleShape)
                        .clickable {
                            if (scene.isTapTrick) {
                                store.playError()
                                status = "Not the ${scene.targetEmoji}! Look at the sky object!"
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(scene.targetEmoji, fontSize = 36.sp)
                }

                // Decoy Object
                Box(
                    modifier = Modifier
                        .offset(x = maxWidth * 0.24f - 30.dp, y = maxHeight * 0.72f - 30.dp)
                        .size(60.dp)
                        .background(Color(0xFF1E1B3A), CircleShape)
                        .clickable {
                            store.playError()
                            status = "Haha, ${scene.decoyEmoji} is a decoy! Think laterally!"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(scene.decoyEmoji, fontSize = 28.sp)
                }

                // Interactive Draggable / Tappable Hero Object
                Box(
                    modifier = Modifier
                        .offset(x = maxWidth * dragPos.x - 38.dp, y = maxHeight * dragPos.y - 38.dp)
                        .size(76.dp)
                        .background(Color(0xFF3B2266), CircleShape)
                        .pointerInput(stageIdx, won) {
                            if (scene.isTapTrick) {
                                detectTapGestures {
                                    if (won) return@detectTapGestures
                                    tapsOnTrick++
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    store.playTap()
                                    if (tapsOnTrick >= 3) solveStage()
                                    else status = "Keep tapping ${scene.dragEmoji}! ($tapsOnTrick / 3)"
                                }
                            } else {
                                detectDragGestures(
                                    onDrag = { change, amt ->
                                        change.consume()
                                        if (won) return@detectDragGestures
                                        val nx = (dragPos.x + amt.x / wPx).coerceIn(0.10f, 0.90f)
                                        val ny = (dragPos.y + amt.y / hPx).coerceIn(0.18f, 0.88f)
                                        dragPos = Offset(nx, ny)
                                        val isCloudReveal = scene.dragEmoji == "☁️"
                                        if (isCloudReveal && hypot(nx - 0.24f, ny - 0.30f) > 0.26f) {
                                            solveStage()
                                        } else if (!isCloudReveal && hypot(nx - targetPos.x, ny - targetPos.y) < 0.16f) {
                                            solveStage()
                                        }
                                    }
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(scene.dragEmoji, fontSize = 38.sp)
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("HINT 💡", Icons.Rounded.Lightbulb, Modifier.weight(1f), active = showHint) {
                showHint = true
                store.playTap()
            }
            B5PrimaryButton("RESET SCENE", Icons.Rounded.Refresh, Modifier.weight(1f)) {
                dragPos = Offset(0.24f, 0.30f)
                tapsOnTrick = 0
                showHint = false
                status = scene.prompt
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// #010 CROSSWALK HOP 2.5D (CROSSY ROAD + EXPRESS TRAINS + RIVERS + CHARS)
// ─────────────────────────────────────────────────────────────────────────────
private data class CrossyHazard(val laneRow: Int, val x: Float, val width: Float, val speed: Float, val isLog: Boolean, val isTrain: Boolean, val color: Color)

@Composable
fun CrosswalkHopAAAEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val totalRows = 9 // Row 8 = Start Grass, Row 0 = Finish Checkered Row

    val chars = listOf("🐥", "🐸", "🦊", "🤖")
    var charIdx by remember(sessionKey) { mutableStateOf(0) }
    var playerRow by remember(sessionKey) { mutableStateOf(8) }
    var playerCol by remember(sessionKey) { mutableStateOf(3) } // 0..6
    var coins by remember(sessionKey) { mutableStateOf(0) }
    var trainWarn by remember(sessionKey) { mutableStateOf(false) }
    var status by remember(sessionKey) { mutableStateOf("Hop across highways, Express Train tracks & river logs!") }
    var finished by remember(sessionKey) { mutableStateOf(false) }

    val speedScale = 1f + (level - 1) * 0.12f
    var hazards by remember(sessionKey) {
        mutableStateOf(
            listOf(
                CrossyHazard(7, 0.15f, 0.18f, 0.011f * speedScale, false, false, Color(0xFFEF4444)),
                CrossyHazard(7, 0.65f, 0.18f, 0.011f * speedScale, false, false, Color(0xFFF59E0B)),
                CrossyHazard(6, 0.30f, 0.22f, -0.014f * speedScale, false, false, Color(0xFF38BDF8)),
                CrossyHazard(5, 0.10f, 0.32f, 0.009f * speedScale, true, false, Color(0xFF92400E)), // River log
                CrossyHazard(5, 0.62f, 0.30f, 0.009f * speedScale, true, false, Color(0xFF92400E)),
                CrossyHazard(3, -0.4f, 0.55f, 0.036f * speedScale, false, true, Color(0xFFFACC15)), // Express Train!
                CrossyHazard(2, 0.20f, 0.18f, -0.013f * speedScale, false, false, Color(0xFFA855F7)),
                CrossyHazard(1, 0.45f, 0.20f, 0.015f * speedScale, false, false, Color(0xFF22C55E))
            )
        )
    }

    LaunchedEffect(sessionKey, finished) {
        if (finished) return@LaunchedEffect
        while (!finished) {
            delay(30L)
            hazards = hazards.map { h ->
                var nx = h.x + h.speed
                if (h.isTrain) {
                    if (nx > 1.8f) nx = -1.2f
                    trainWarn = nx in -0.55f..0.05f
                } else {
                    if (nx > 1.15f) nx = -h.width - 0.1f
                    if (nx < -h.width - 0.15f) nx = 1.1f
                }
                h.copy(x = nx)
            }
            val px = (playerCol + 0.5f) / 7f
            val rowHazards = hazards.filter { it.laneRow == playerRow }
            if (playerRow == 5) {
                // River lane: must stand on a log!
                val onLog = rowHazards.any { px in (it.x - 0.04f)..(it.x + it.width + 0.04f) }
                if (!onLog) {
                    finished = true
                    store.playError()
                    store.recordVaultLoss(game, "Splash!", "Fell in the river! Hop onto floating logs.")
                }
            } else {
                val hit = rowHazards.any { px in (it.x - 0.03f)..(it.x + it.width + 0.03f) }
                if (hit) {
                    finished = true
                    store.playError()
                    store.recordVaultLoss(game, "Traffic Crash!", "Watch for flashing Express Train lights!")
                }
            }
        }
    }

    fun hop(dr: Int, dc: Int) {
        if (finished) return
        val nr = (playerRow + dr).coerceIn(0, 8)
        val nc = (playerCol + dc).coerceIn(0, 6)
        playerRow = nr
        playerCol = nc
        if (dr < 0) coins += 10
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        store.playTap()
        if (nr == 0) {
            finished = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            store.recordVaultWin(game, 220 + coins + level * 35, "Crosswalk Lv.$level Cleared with ${chars[charIdx]}!")
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        VaultStatBar(
            listOf(
                "ROW" to "${8 - playerRow} / 8",
                "COINS" to "£$coins",
                "CHAR" to chars[charIdx]
            )
        )
        B5TierProgress(
            left = "🚦 Crossy 2.5D Lv.$level (${diff.tier.label})",
            right = if (trainWarn) "🚨 TRAIN COMING!" else "Track Clear",
            progress = ((8 - playerRow) / 8f).coerceIn(0.05f, 1f)
        )

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0F172A),
            border = BorderStroke(1.8.dp, if (trainWarn) Color(0xFFEF4444) else Color(0xFF22C55E).copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val laneH = size.height / totalRows
                for (r in 0 until totalRows) {
                    val y = r * laneH
                    val laneBg = when (r) {
                        0 -> Color(0xFF15803D) // Finish grass
                        4, 8 -> Color(0xFF166534) // Safe grass
                        5 -> Color(0xFF0284C7) // River
                        3 -> Color(0xFF3F3F46) // Train rail track
                        else -> Color(0xFF1E293B) // Asphalt highway
                    }
                    drawRect(laneBg, Offset(0f, y), Size(size.width, laneH))
                    if (r == 3) {
                        drawLine(Color(0xFF94A3B8), Offset(0f, y + laneH * 0.3f), Offset(size.width, y + laneH * 0.3f), 3f)
                        drawLine(Color(0xFF94A3B8), Offset(0f, y + laneH * 0.7f), Offset(size.width, y + laneH * 0.7f), 3f)
                        if (trainWarn) {
                            drawCircle(Color(0xFFEF4444), 8f, Offset(18f, y + laneH * 0.5f))
                        }
                    } else if (r in listOf(1, 2, 6, 7)) {
                        drawLine(Color.White.copy(alpha = 0.22f), Offset(0f, y + laneH * 0.5f), Offset(size.width, y + laneH * 0.5f), 2f)
                    }
                }

                // Hazards (Cars, Logs, Express Train)
                for (h in hazards) {
                    val y = h.laneRow * laneH + laneH * 0.16f
                    val hh = laneH * 0.68f
                    drawRoundRect(h.color, Offset(h.x * size.width, y), Size(h.width * size.width, hh), CornerRadius(10f, 10f))
                }

                // Player Voxel Character
                val px = (playerCol + 0.5f) / 7f * size.width
                val py = (playerRow + 0.5f) * laneH
                drawCircle(Color(0xFFFACC15), laneH * 0.34f, Offset(px, py))
                drawCircle(Color.White, laneH * 0.34f, Offset(px, py), style = Stroke(3f))
            }
        }

        // Character Switcher + Crisp Thumb D-Pad
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("◀ LEFT", Icons.Rounded.ArrowBack, Modifier.weight(1f)) { hop(0, -1) }
            B5PrimaryButton("▲ HOP UP", Icons.Rounded.ArrowUpward, Modifier.weight(1.3f)) { hop(-1, 0) }
            B5ToolButton("RIGHT ▶", Icons.Rounded.ArrowForward, Modifier.weight(1f)) { hop(0, 1) }
        }
        B5ModePills(options = listOf("🐥 Chick", "🐸 Frog", "🦊 Fox", "🤖 Bot"), selected = charIdx, onSelect = { charIdx = it; store.playTap() })
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// #011 CROWD GATE RUSH (MOB CONTROL MOVING GATES & GIANT CHAMPION)
// ─────────────────────────────────────────────────────────────────────────────
private data class MobRunner(val x: Float, val y: Float, val isGiant: Boolean = false)

@Composable
fun CrowdGateRushAAAEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val baseMaxHp = 50 + (level - 1) * 20

    var cannonX by remember(sessionKey) { mutableStateOf(0.5f) }
    var gatePhase by remember(sessionKey) { mutableStateOf(0f) }
    var baseHp by remember(sessionKey) { mutableStateOf(baseMaxHp) }
    var champCharge by remember(sessionKey) { mutableStateOf(0) } // 100 = GIANT READY!
    var runners by remember(sessionKey) { mutableStateOf<List<MobRunner>>(emptyList()) }
    var status by remember(sessionKey) { mutableStateOf("Drag cannon to aim through ×2/+8 moving gates & shatter the Red Base!") }
    var won by remember(sessionKey) { mutableStateOf(false) }

    val gateX = 0.5f + sin(gatePhase) * 0.24f

    LaunchedEffect(sessionKey, won) {
        if (won) return@LaunchedEffect
        while (!won) {
            delay(36L)
            gatePhase += 0.06f + (level * 0.005f).coerceAtMost(0.05f)
            val next = mutableListOf<MobRunner>()
            var dmg = 0
            for (r in runners) {
                val ny = r.y - if (r.isGiant) 0.022f else 0.032f
                // Pass through moving ×2 Gate at y ≈ 0.52
                if (r.y >= 0.52f && ny < 0.52f && abs(r.x - gateX) < 0.18f && next.size < 45) {
                    next += r.copy(x = (r.x - 0.04f).coerceIn(0.08f, 0.92f), y = ny)
                    next += r.copy(x = (r.x + 0.04f).coerceIn(0.08f, 0.92f), y = ny)
                } else if (ny <= 0.14f) {
                    dmg += if (r.isGiant) 12 else 2
                } else {
                    next += r.copy(y = ny)
                }
            }
            runners = next
            if (dmg > 0) {
                baseHp = (baseHp - dmg).coerceAtLeast(0)
                store.playTap()
                if (baseHp <= 0 && !won) {
                    won = true
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    store.recordVaultWin(game, 260 + level * 45, "Red Fortress Shattered! Mob Control Lv.$level Won!")
                }
            }
        }
    }

    fun fireSquad(giant: Boolean = false) {
        if (won) return
        if (giant) {
            if (champCharge < 100) return
            champCharge = 0
            runners = (runners + MobRunner(cannonX, 0.84f, isGiant = true)).takeLast(48)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            store.playGood(4)
            status = "⚡ GIANT CHAMPION DEPLOYED! (12× Damage!)"
        } else {
            runners = (runners + List(3) { i -> MobRunner((cannonX + (i - 1) * 0.04f).coerceIn(0.08f, 0.92f), 0.84f) }).takeLast(48)
            champCharge = (champCharge + 15).coerceAtMost(100)
            store.playTap()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "BASE HP" to "$baseHp / $baseMaxHp",
                "SQUAD" to "${runners.size}",
                "CHAMP" to "$champCharge%"
            )
        )
        B5TierProgress(
            left = "⚔️ Mob Control Lv.$level (${diff.tier.label})",
            right = "${((baseMaxHp - baseHp) * 100 / baseMaxHp.coerceAtLeast(1))}% Breached",
            progress = ((baseMaxHp - baseHp).toFloat() / baseMaxHp.coerceAtLeast(1)).coerceIn(0.05f, 1f)
        )
        B5TurnPill(text = status, accent = Color(0xFF38BDF8))

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0E172A),
            border = BorderStroke(1.8.dp, Color(0xFF6366F1).copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(won) {
                        detectDragGestures { ch, _ ->
                            ch.consume()
                            cannonX = (ch.position.x / size.width).coerceIn(0.12f, 0.88f)
                        }
                    }
            ) {
                // Enemy Red Fortress at top
                drawRoundRect(Color(0xFFDC2626), Offset(size.width * 0.20f, 16f), Size(size.width * 0.60f, size.height * 0.12f), CornerRadius(14f, 14f))

                // Moving Blue ×2 Multiplier Gate
                val gx = gateX * size.width
                val gy = size.height * 0.50f
                drawRoundRect(Color(0xFF0284C7).copy(alpha = 0.35f), Offset(gx - 68f, gy - 18f), Size(136f, 36f), CornerRadius(10f, 10f))
                drawRoundRect(Color(0xFF38BDF8), Offset(gx - 68f, gy - 18f), Size(136f, 36f), CornerRadius(10f, 10f), style = Stroke(3f))

                // Blue Squad Runners & Giants
                for (r in runners) {
                    val rad = if (r.isGiant) 15f else 7f
                    drawCircle(if (r.isGiant) Color(0xFFFACC15) else Color(0xFF38BDF8), rad, Offset(r.x * size.width, r.y * size.height))
                }

                // Draggable Blue Squad Cannon at bottom
                val cx = cannonX * size.width
                val cy = size.height * 0.88f
                drawRoundRect(Color(0xFF2563EB), Offset(cx - 26f, cy - 22f), Size(52f, 44f), CornerRadius(12f, 12f))
                drawRoundRect(Color(0xFF93C5FD), Offset(cx - 10f, cy - 34f), Size(20f, 22f), CornerRadius(6f, 6f))
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton("FIRE SQUAD", Icons.Rounded.Groups, Modifier.weight(1.2f)) { fireSquad(false) }
            B5ToolButton("GIANT ($champCharge%)", Icons.Rounded.FlashOn, Modifier.weight(1f), active = champCharge >= 100, enabled = champCharge >= 100) {
                fireSquad(true)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// #012 NEON CUBE JUMP (GEOMETRY DASH LITE — JUMP PADS, PORTALS & SHIP MODE)
// ─────────────────────────────────────────────────────────────────────────────
private data class NeonDashHazard(val x: Float, val kind: Int) // 0=Spike, 1=Yellow Jump Pad, 2=Ship Portal

@Composable
fun NeonCubeJumpAAAEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val trackLen = 180f + (level - 1) * 45f

    var dist by remember(sessionKey) { mutableStateOf(0f) }
    var cubeY by remember(sessionKey) { mutableStateOf(0f) } // 0 = ground, >0 = air height
    var velY by remember(sessionKey) { mutableStateOf(0f) }
    var rotDeg by remember(sessionKey) { mutableStateOf(0f) }
    var shipMode by remember(sessionKey) { mutableStateOf(false) }
    var attempts by remember(sessionKey) { mutableStateOf(1) }
    var status by remember(sessionKey) { mutableStateOf("Tap anywhere to vault spikes! Hit Yellow Pads & Ship Portals!") }
    var won by remember(sessionKey) { mutableStateOf(false) }

    val obstacles = remember(level) {
        val list = mutableListOf<NeonDashHazard>()
        var x = 22f
        var idx = 0
        while (x < trackLen - 14f) {
            val kind = when {
                idx == 5 -> 2 // Ship Portal mid-track!
                idx % 4 == 2 -> 1 // Yellow High-Bounce Jump Pad!
                else -> 0 // Laser Spike
            }
            list += NeonDashHazard(x, kind)
            x += (15f - (level * 0.4f).coerceAtMost(4f))
            idx++
        }
        list
    }

    LaunchedEffect(sessionKey, won) {
        if (won) return@LaunchedEffect
        while (!won) {
            delay(20L)
            val speed = 0.56f + (level * 0.04f).coerceAtMost(0.35f)
            dist += speed
            velY -= if (shipMode) 0.018f else 0.036f
            cubeY = (cubeY + velY).coerceIn(0f, 0.72f)
            if (cubeY <= 0f) {
                velY = 0f
                rotDeg = (round(rotDeg / 90f) * 90f) % 360f
            } else {
                rotDeg = (rotDeg + if (shipMode) 2f else 9f) % 360f
            }

            // Check obstacle collisions near cubeX (dist)
            for (ob in obstacles) {
                if (abs(ob.x - dist) < 1.3f) {
                    when (ob.kind) {
                        1 -> if (cubeY < 0.14f) {
                            velY = 0.46f
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            store.playGood(2)
                            status = "⚡ YELLOW JUMP PAD BOOST!"
                        }
                        2 -> if (!shipMode) {
                            shipMode = true
                            store.playGood(3)
                            status = "🚀 SHIP FLY PORTAL ACTIVATED! Tap to fly!"
                        }
                        0 -> if (cubeY < 0.15f) {
                            // Instant Geometry Dash quick-respawn (zero loading delay!)
                            dist = 0f; cubeY = 0f; velY = 0f; shipMode = false; attempts++
                            store.playError()
                            status = "Attempt #$attempts — Keep the rhythm!"
                        }
                    }
                }
            }

            if (dist >= trackLen && !won) {
                won = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                store.recordVaultWin(game, 300 + level * 50, "Neon Dash Lv.$level Cleared on Attempt #$attempts!")
            }
        }
    }

    fun jumpOrBoost() {
        if (won) return
        if (shipMode) {
            velY = 0.24f
            store.playTap()
        } else if (cubeY <= 0.02f) {
            velY = 0.34f
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            store.playTap()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "PROGRESS" to "${((dist / trackLen) * 100).toInt().coerceAtMost(100)}%",
                "ATTEMPT" to "#$attempts",
                "MODE" to if (shipMode) "🚀 SHIP" else "🟦 CUBE"
            )
        )
        B5TierProgress(
            left = "⚡ Neon Dash Lv.$level (${diff.tier.label})",
            right = if (shipMode) "Ship Fly Mode" else "Cube Rhythm Mode",
            progress = (dist / trackLen).coerceIn(0.04f, 1f)
        )
        B5TurnPill(text = status, accent = Color(0xFF38BDF8))

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF090D1F),
            border = BorderStroke(2.dp, Color(0xFF38BDF8).copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(won, shipMode) {
                        detectTapGestures { jumpOrBoost() }
                    }
            ) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF090D1F), Color(0xFF171038))), size = size)
                val groundY = size.height * 0.78f
                drawLine(Color(0xFF38BDF8), Offset(0f, groundY), Offset(size.width, groundY), 4f)
                drawRect(Color(0xFF1E1B4B), Offset(0f, groundY), Size(size.width, size.height - groundY))

                val pxPerUnit = size.width / 26f
                val cubeScreenX = size.width * 0.24f

                // Draw obstacles in viewport
                for (ob in obstacles) {
                    val sx = cubeScreenX + (ob.x - dist) * pxPerUnit
                    if (sx < -40f || sx > size.width + 40f) continue
                    when (ob.kind) {
                        0 -> {
                            val tri = Path().apply {
                                moveTo(sx, groundY - 34f)
                                lineTo(sx - 18f, groundY)
                                lineTo(sx + 18f, groundY)
                                close()
                            }
                            drawPath(tri, Color(0xFFEF4444))
                            drawPath(tri, Color(0xFFFCA5A5), style = Stroke(2.5f))
                        }
                        1 -> {
                            drawArc(Color(0xFFFACC15), 180f, 180f, true, Offset(sx - 20f, groundY - 14f), Size(40f, 28f))
                        }
                        2 -> {
                            drawOval(Color(0xFFA855F7).copy(alpha = 0.35f), Offset(sx - 18f, groundY - 110f), Size(36f, 110f))
                            drawOval(Color(0xFFD8B4FE), Offset(sx - 18f, groundY - 110f), Size(36f, 110f), style = Stroke(3.5f))
                        }
                    }
                }

                // Rotating Neon Cube / Ship
                val cy = groundY - 18f - cubeY * (size.height * 0.56f)
                rotate(rotDeg, pivot = Offset(cubeScreenX, cy)) {
                    drawRoundRect(
                        color = if (shipMode) Color(0xFFA855F7) else Color(0xFF38BDF8),
                        topLeft = Offset(cubeScreenX - 18f, cy - 18f),
                        size = Size(36f, 36f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(cubeScreenX - 18f, cy - 18f),
                        size = Size(36f, 36f),
                        cornerRadius = CornerRadius(6f, 6f),
                        style = Stroke(3f)
                    )
                }
            }
        }

        B5PrimaryButton(
            label = if (shipMode) "🚀 TAP TO FLY!" else "⚡ TAP TO JUMP!",
            icon = Icons.Rounded.KeyboardDoubleArrowUp,
            modifier = Modifier.fillMaxWidth()
        ) { jumpOrBoost() }
    }
}
