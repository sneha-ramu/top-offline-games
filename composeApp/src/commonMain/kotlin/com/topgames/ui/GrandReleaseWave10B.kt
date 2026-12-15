package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.math.*
import kotlin.random.Random

// ═══════════════════════════════════════════════════════════════════════════════
// GRAND RELEASE AAA WAVE 10B — PLAY STORE ANCHOR OVERHAULS
// #006 PocketHotelAAAEngine     ("HOTEL_TYCOON")       — My Perfect Hotel 2.5D
// #007 HillClimbProAAAEngine    ("HILL_CLIMB")         — 4 Worlds, 4 Vehicles & Garage
// #008 RealCricket360AAAEngine  ("SUPER_OVER_CRICKET") — 3D Pitch & 360° Wagon Wheel
// ═══════════════════════════════════════════════════════════════════════════════

// ─────────────────────────────────────────────────────────────────────────────
// #006 POCKET HOTEL TYCOON 2.5D (MY PERFECT HOTEL AAA)
// ─────────────────────────────────────────────────────────────────────────────
private enum class SuiteStatus { READY, OCCUPIED, DIRTY_CASH }
private data class HotelSuite(
    val number: Int,
    val status: SuiteStatus = SuiteStatus.READY,
    val stayTicks: Int = 0,
    val cashWaiting: Int = 0,
    val tier: Int = 1
)

@Composable
fun PocketHotelAAAEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val revenueGoal = 550 + (level - 1) * 260

    var suites by remember(sessionKey) {
        mutableStateOf(List(4) { i -> HotelSuite(number = 101 + i, status = if (i == 0) SuiteStatus.DIRTY_CASH else SuiteStatus.READY, cashWaiting = if (i == 0) 65 else 0) })
    }
    var lobbyQueue by remember(sessionKey) { mutableStateOf(3) }
    var cash by remember(sessionKey) { mutableStateOf(80) }
    var hasAutoMaid by remember(sessionKey) { mutableStateOf(false) }
    var hasConcierge by remember(sessionKey) { mutableStateOf(false) }
    var status by remember(sessionKey) { mutableStateOf("Tap CHECK-IN at Reception & collect £Cash stacks from Suites!") }
    var won by remember(sessionKey) { mutableStateOf(false) }

    fun checkWin(newCash: Int) {
        if (newCash >= revenueGoal && !won) {
            won = true
            store.recordVaultWin(game, newCash + 150, "5-Star Hotel Lv.$level Complete! Earned £$newCash!")
        }
    }

    LaunchedEffect(sessionKey, won, hasAutoMaid, hasConcierge) {
        while (!won) {
            delay(650L)
            if (lobbyQueue < 5 && Random.nextFloat() < 0.45f) lobbyQueue++
            var earnedAuto = 0
            val updated = suites.map { s ->
                when (s.status) {
                    SuiteStatus.OCCUPIED -> {
                        if (s.stayTicks <= 1) {
                            s.copy(status = SuiteStatus.DIRTY_CASH, stayTicks = 0, cashWaiting = 55 + s.tier * 25)
                        } else {
                            s.copy(stayTicks = s.stayTicks - 1)
                        }
                    }
                    SuiteStatus.DIRTY_CASH -> {
                        if (hasAutoMaid) {
                            earnedAuto += s.cashWaiting
                            s.copy(status = SuiteStatus.READY, cashWaiting = 0)
                        } else s
                    }
                    SuiteStatus.READY -> {
                        if (hasConcierge && lobbyQueue > 0) {
                            lobbyQueue--
                            s.copy(status = SuiteStatus.OCCUPIED, stayTicks = 4)
                        } else s
                    }
                }
            }
            suites = updated
            if (earnedAuto > 0) {
                cash += earnedAuto
                checkWin(cash)
            }
        }
    }

    fun checkInGuest() {
        if (won || lobbyQueue <= 0) return
        val readyIdx = suites.indexOfFirst { it.status == SuiteStatus.READY }
        if (readyIdx < 0) {
            store.playError()
            status = "All suites full or need cleaning! Tap a gold Suite."
            return
        }
        lobbyQueue--
        suites = suites.toMutableList().apply { this[readyIdx] = this[readyIdx].copy(status = SuiteStatus.OCCUPIED, stayTicks = 4) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        store.playTap()
        status = "Checked VIP guest into Suite ${suites[readyIdx].number}!"
    }

    fun tapSuite(idx: Int) {
        if (won) return
        val s = suites[idx]
        when (s.status) {
            SuiteStatus.DIRTY_CASH -> {
                val payout = s.cashWaiting
                cash += payout
                suites = suites.toMutableList().apply { this[idx] = s.copy(status = SuiteStatus.READY, cashWaiting = 0) }
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                store.playChipClink()
                status = "Collected £$payout & cleaned Suite ${s.number}!"
                checkWin(cash)
            }
            SuiteStatus.READY -> {
                if (cash >= 90) {
                    cash -= 90
                    suites = suites.toMutableList().apply { this[idx] = s.copy(tier = s.tier + 1) }
                    store.playGood(2)
                    status = "Upgraded Suite ${s.number} to ★${s.tier + 1} Luxury!"
                } else {
                    checkInGuest()
                }
            }
            SuiteStatus.OCCUPIED -> {
                status = "Suite ${s.number} guest checking out in ${s.stayTicks}s…"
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
                "CASH" to "£$cash/£$revenueGoal",
                "LOBBY" to "$lobbyQueue waiting",
                "STAFF" to "${(if (hasAutoMaid) 1 else 0) + (if (hasConcierge) 1 else 0)}/2"
            )
        )
        B5TierProgress(
            left = "🏨 Grand Hotel Lv.$level (${diff.tier.label})",
            right = "${(cash * 100 / revenueGoal.coerceAtLeast(1)).coerceAtMost(100)}% Revenue",
            progress = (cash.toFloat() / revenueGoal).coerceIn(0.05f, 1f)
        )
        B5TurnPill(text = status, accent = VaultPalette.Gold)

        // 2.5D Interactive Hotel Floorplan (4 Suites + Reception Desk)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF1A162B),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 2x2 Interactive Suites Grid
                for (r in 0..1) {
                    Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in 0..1) {
                            val idx = r * 2 + c
                            val s = suites[idx]
                            Surface(
                                onClick = { tapSuite(idx) },
                                shape = RoundedCornerShape(16.dp),
                                color = when (s.status) {
                                    SuiteStatus.DIRTY_CASH -> Color(0xFF3F2E0E)
                                    SuiteStatus.OCCUPIED -> Color(0xFF1E293B)
                                    SuiteStatus.READY -> Color(0xFF0F2F24)
                                },
                                border = BorderStroke(
                                    width = if (s.status == SuiteStatus.DIRTY_CASH) 2.2.dp else 1.2.dp,
                                    color = when (s.status) {
                                        SuiteStatus.DIRTY_CASH -> VaultPalette.Gold
                                        SuiteStatus.OCCUPIED -> Color(0xFF38BDF8)
                                        SuiteStatus.READY -> Color(0xFF22C55E)
                                    }
                                ),
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(8.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("SUITE ${s.number} ★${s.tier}", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFFCBD5E1))
                                    Text(
                                        when (s.status) {
                                            SuiteStatus.DIRTY_CASH -> "💵🧹"
                                            SuiteStatus.OCCUPIED -> "🛌"
                                            SuiteStatus.READY -> "✨🛏️"
                                        },
                                        fontSize = 26.sp
                                    )
                                    Text(
                                        when (s.status) {
                                            SuiteStatus.DIRTY_CASH -> "COLLECT £${s.cashWaiting}!"
                                            SuiteStatus.OCCUPIED -> "GUEST (${s.stayTicks}s)"
                                            SuiteStatus.READY -> "READY • UP £90"
                                        },
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Black,
                                        color = when (s.status) {
                                            SuiteStatus.DIRTY_CASH -> Color(0xFFFDE047)
                                            SuiteStatus.OCCUPIED -> Color(0xFF7DD3FC)
                                            SuiteStatus.READY -> Color(0xFF4ADE80)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Ground-Floor Reception Desk
                Surface(
                    onClick = { checkInGuest() },
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF2E1E12),
                    border = BorderStroke(1.5.dp, VaultPalette.Gold),
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🛎️ RECEPTION ($lobbyQueue Guests)", fontSize = 12.5.sp, fontWeight = FontWeight.Black, color = Color.White)
                        Surface(shape = CircleShape, color = VaultPalette.Gold) {
                            Text("CHECK IN", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color(0xFF1E1B08), modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
                        }
                    }
                }
            }
        }

        // Staff Hiring Bar
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton(
                label = if (hasAutoMaid) "MAID ACTIVE" else "AUTO-MAID £120",
                icon = Icons.Rounded.CleaningServices,
                modifier = Modifier.weight(1f),
                active = hasAutoMaid,
                enabled = !hasAutoMaid && cash >= 120
            ) {
                cash -= 120; hasAutoMaid = true; store.playGood(3); status = "Auto-Maid hired! Instant room clean & cash pickup!"
            }
            B5PrimaryButton(
                label = if (hasConcierge) "BELLHOP ON" else "BELLHOP £150",
                icon = Icons.Rounded.RoomService,
                modifier = Modifier.weight(1f),
                enabled = !hasConcierge && cash >= 150
            ) {
                cash -= 150; hasConcierge = true; store.playGood(4); status = "VIP Concierge hired! Auto Check-In active!"
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// #007 HILL CLIMB BUGGY PRO (4 WORLDS, 4 VEHICLES & GARAGE)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun HillClimbProAAAEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val distGoal = 240 + (level - 1) * 90

    val worlds = listOf("Hills", "Desert", "Arctic", "Moon")
    val vehicles = listOf("Jeep", "Moto", "Monster", "Rover")
    var worldIdx by remember(sessionKey) { mutableStateOf((level - 1) % worlds.size) }
    var vehicleIdx by remember(sessionKey) { mutableStateOf(0) }
    var engineLv by remember(sessionKey) { mutableStateOf(1) }

    var dist by remember(sessionKey) { mutableStateOf(0f) }
    var vel by remember(sessionKey) { mutableStateOf(0f) }
    var pitch by remember(sessionKey) { mutableStateOf(0f) }
    var fuel by remember(sessionKey) { mutableStateOf(100f) }
    var coins by remember(sessionKey) { mutableStateOf(40) }
    var gasHeld by remember(sessionKey) { mutableStateOf(false) }
    var brakeHeld by remember(sessionKey) { mutableStateOf(false) }
    var status by remember(sessionKey) { mutableStateOf("Tap GAS to climb hills, collect fuel & coins — try Moon 0.4G!") }
    var finished by remember(sessionKey) { mutableStateOf(false) }

    fun terrainHeight(x: Float, wIdx: Int): Float {
        val amp = when (wIdx) { 0 -> 0.14f; 1 -> 0.17f; 2 -> 0.13f; else -> 0.21f }
        return 0.68f + sin(x * 0.055f) * amp + cos(x * 0.023f) * (amp * 0.55f)
    }

    LaunchedEffect(sessionKey, worldIdx, vehicleIdx, engineLv, finished) {
        if (finished) return@LaunchedEffect
        while (!finished) {
            delay(28L)
            val gravity = if (worldIdx == 3) 0.42f else 1.0f
            val slope = (terrainHeight(dist + 2f, worldIdx) - terrainHeight(dist - 2f, worldIdx)) * 18f
            val power = (0.34f + engineLv * 0.07f + vehicleIdx * 0.05f)
            if (gasHeld && fuel > 0f) {
                vel = (vel + power).coerceAtMost(5.8f + engineLv * 0.6f)
                pitch = (pitch - 1.8f * gravity).coerceIn(-35f, 35f)
                fuel = (fuel - 0.16f).coerceAtLeast(0f)
            } else if (brakeHeld) {
                vel = (vel - 0.35f).coerceAtLeast(-2.0f)
                pitch = (pitch + 2.2f * gravity).coerceIn(-35f, 35f)
            } else {
                vel = (vel * 0.96f - slope * 0.06f * gravity).coerceIn(-2.5f, 6.5f)
                pitch *= 0.9f
            }
            dist = (dist + vel * 0.65f).coerceAtLeast(0f)
            // Automatic coin & fuel pickups along the track
            if (vel > 0.6f && dist.toInt() % 18 == 0) {
                coins += 5
            }
            if (dist.toInt() > 20 && dist.toInt() % 85 == 0 && fuel < 95f) {
                fuel = 100f
                status = "⛽ FUEL CAN GRABBED! Full Tank!"
                store.playGood(2)
            }
            if (dist >= distGoal && !finished) {
                finished = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                store.recordVaultWin(game, distGoal + coins * 3, "${worlds[worldIdx]} Cleared in ${vehicles[vehicleIdx]}!")
            } else if (fuel <= 0f && abs(vel) < 0.1f && !finished) {
                finished = true
                store.playError()
                store.recordVaultLoss(game, "Out of Fuel!", "Reached ${dist.toInt()}m / ${distGoal}m. Upgrade Engine or tap Gas smoothly!")
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        VaultStatBar(
            listOf(
                "DIST" to "${dist.toInt()}/${distGoal}m",
                "FUEL" to "${fuel.toInt()}%",
                "COINS" to "£$coins"
            )
        )
        B5TierProgress(
            left = "🏔️ ${worlds[worldIdx]} • ${vehicles[vehicleIdx]} (Eng Lv.$engineLv)",
            right = "${(dist * 100 / distGoal).toInt().coerceAtMost(100)}%",
            progress = (dist / distGoal).coerceIn(0.04f, 1f)
        )
        B5ModePills(
            options = worlds,
            selected = worldIdx,
            onSelect = { worldIdx = it; dist = 0f; vel = 0f; fuel = 100f; store.playTap() }
        )

        // 2.5D Scrolling Terrain & 2-Wheel Suspension Vehicle Canvas
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0C1A2E),
            border = BorderStroke(1.8.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val skyColors = when (worldIdx) {
                    0 -> listOf(Color(0xFF0284C7), Color(0xFF38BDF8), Color(0xFFBAE6FD))
                    1 -> listOf(Color(0xFFEA580C), Color(0xFFF59E0B), Color(0xFFFDE68A))
                    2 -> listOf(Color(0xFF1E3A8A), Color(0xFF60A5FA), Color(0xFFE0F2FE))
                    else -> listOf(Color(0xFF020617), Color(0xFF0F172A), Color(0xFF1E293B))
                }
                drawRect(Brush.verticalGradient(skyColors), size = size)

                val groundFill = when (worldIdx) {
                    0 -> Color(0xFF15803D)
                    1 -> Color(0xFFD97706)
                    2 -> Color(0xFFCBD5E1)
                    else -> Color(0xFF475569)
                }
                val hillPath = Path().apply {
                    moveTo(0f, size.height)
                    for (px in 0..size.width.toInt() step 8) {
                        val worldX = dist + (px - size.width * 0.28f) * 0.08f
                        val py = terrainHeight(worldX, worldIdx) * size.height
                        lineTo(px.toFloat(), py)
                    }
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(hillPath, color = groundFill)

                // Vehicle chassis + 2 suspension wheels
                val carX = size.width * 0.28f
                val carY = terrainHeight(dist, worldIdx) * size.height - 26f
                val bodyColor = listOf(Color(0xFFEF4444), Color(0xFF38BDF8), Color(0xFFA855F7), Color(0xFFFACC15))[vehicleIdx]
                drawRoundRect(bodyColor, Offset(carX - 34f, carY - 18f), Size(68f, 24f), CornerRadius(9f, 9f))
                drawCircle(Color(0xFFFDE68A), 10f, Offset(carX - 4f, carY - 24f)) // Driver helmet
                // Rear & front wheels
                drawCircle(Color(0xFF0F172A), 14f, Offset(carX - 22f, carY + 12f))
                drawCircle(Color(0xFF94A3B8), 6f, Offset(carX - 22f, carY + 12f))
                drawCircle(Color(0xFF0F172A), 14f, Offset(carX + 22f, carY + 12f))
                drawCircle(Color(0xFF94A3B8), 6f, Offset(carX + 22f, carY + 12f))
            }
        }

        // Garage Quick-Switch & Engine Upgrade
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("RIDE: ${vehicles[vehicleIdx]}", Icons.Rounded.DirectionsCar, Modifier.weight(1f)) {
                vehicleIdx = (vehicleIdx + 1) % vehicles.size
                store.playTap()
            }
            B5ToolButton("TUNE (£40)", Icons.Rounded.Build, Modifier.weight(1f), enabled = coins >= 40 && engineLv < 5) {
                coins -= 40; engineLv++; store.playGood(3); status = "Garage Tune! Engine upgraded to Lv.$engineLv!"
            }
        }

        // Oversized Forgiving Brake & Gas Pedals
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (brakeHeld) Color(0xFFDC2626) else Color(0xFF7F1D1D),
                border = BorderStroke(1.8.dp, Color(0xFFFCA5A5)),
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(onPress = {
                            brakeHeld = true; tryAwaitRelease(); brakeHeld = false
                        })
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("BRAKE", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color.White)
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (gasHeld) Color(0xFF16A34A) else Color(0xFF14532D),
                border = BorderStroke(1.8.dp, Color(0xFF86EFAC)),
                modifier = Modifier
                    .weight(1.3f)
                    .height(56.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(onPress = {
                            gasHeld = true; tryAwaitRelease(); gasHeld = false
                        })
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("HOLD GAS →", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color.White)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// #008 SUPER OVER CRICKET 360° (REAL CRICKET 3D-PERSPECTIVE PITCH & WAGON WHEEL)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun RealCricket360AAAEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val targetRuns = (16 + (level - 1) * 4).coerceAtMost(36)

    val shots = listOf("OFF", "STRAIGHT", "PULL", "SCOOP")
    val deliveries = listOf("FAST 146kph", "OUTSWING", "YORKER", "LEG-SPIN")

    var runs by remember(sessionKey) { mutableStateOf(0) }
    var wickets by remember(sessionKey) { mutableStateOf(0) }
    var ballsLeft by remember(sessionKey) { mutableStateOf(6) }
    var shotIdx by remember(sessionKey) { mutableStateOf(1) }
    var loftMode by remember(sessionKey) { mutableStateOf(true) }
    var deliveryIdx by remember(sessionKey) { mutableStateOf(0) }
    var bowling by remember(sessionKey) { mutableStateOf(false) }
    var ballProg by remember(sessionKey) { mutableStateOf(0f) } // 0=bowler, 0.80=crease sweet spot
    var ballFlightAngle by remember(sessionKey) { mutableStateOf<Float?>(null) }
    var overLog by remember(sessionKey) { mutableStateOf<List<String>>(emptyList()) }
    var status by remember(sessionKey) { mutableStateOf("Pick your 360° shot, tap BOWL, then SWING in the Gold Crease!") }
    var finished by remember(sessionKey) { mutableStateOf(false) }

    val speed = (0.76f + level * 0.07f).coerceAtMost(1.38f)

    fun recordBall(scored: Int, isOut: Boolean, label: String) {
        bowling = false
        ballProg = 0f
        ballsLeft = (ballsLeft - 1).coerceAtLeast(0)
        runs += scored
        if (isOut) wickets++
        overLog = overLog + label
        deliveryIdx = (deliveryIdx + 1 + Random.nextInt(3)) % deliveries.size
        status = label
        if (runs >= targetRuns && !finished) {
            finished = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            store.playGood(5)
            store.speakPraise("Massive Six! Match Won!")
            store.recordVaultWin(game, 350 + runs * 14 + ballsLeft * 40, "Super Over Won! Chased $runs/$targetRuns!")
        } else if ((wickets >= 2 || ballsLeft <= 0) && !finished) {
            finished = true
            store.playError()
            store.recordVaultLoss(game, "Innings Complete", "Scored $runs/$wickets (Target $targetRuns). Time the Gold Crease!")
        }
    }

    LaunchedEffect(sessionKey, bowling, finished) {
        if (!bowling || finished) return@LaunchedEffect
        while (bowling && !finished) {
            delay(16L)
            ballProg += speed * 0.016f
            if (ballProg >= 1.03f) {
                store.playError()
                recordBall(0, isOut = true, label = "CLEAN BOWLED! (W)")
            }
        }
    }

    fun swingOrBowl() {
        if (finished) return
        if (!bowling) {
            bowling = true
            ballProg = 0.04f
            ballFlightAngle = null
            status = "${deliveries[deliveryIdx]} incoming! Watch the Gold Crease!"
            store.playTap()
            return
        }
        val dist = abs(ballProg - 0.80f)
        val shotAngle = listOf(-42f, 0f, 42f, 135f)[shotIdx]
        when {
            dist <= 0.075f -> {
                val r = if (loftMode) 6 else 4
                ballFlightAngle = shotAngle
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                store.playGood(4)
                recordBall(r, false, if (r == 6) "💥 HUGE SIX! (${shots[shotIdx]})" else "🏏 CRACKING FOUR! (${shots[shotIdx]})")
            }
            dist <= 0.16f -> {
                ballFlightAngle = shotAngle
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                store.playGood(2)
                recordBall(2, false, "2 Runs! Good placement (${shots[shotIdx]})")
            }
            dist <= 0.25f -> {
                store.playTap()
                recordBall(1, false, "Quick Single! +1 Run")
            }
            else -> {
                store.playError()
                recordBall(0, isOut = loftMode, label = if (loftMode) "CAUGHT ON BOUNDARY! (W)" else "DOT BALL (0)")
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        VaultStatBar(
            listOf(
                "SCORE" to "$runs/$wickets",
                "TARGET" to "$targetRuns",
                "BALLS" to "$ballsLeft left"
            )
        )
        B5TierProgress(
            left = "🏏 Super Over Lv.$level • ${deliveries[deliveryIdx]}",
            right = if (overLog.isEmpty()) "0.0 ov" else overLog.takeLast(6).joinToString(" "),
            progress = (runs.toFloat() / targetRuns).coerceIn(0.05f, 1f)
        )
        B5TurnPill(text = status, accent = Color(0xFF22C55E))

        // 3D-Perspective Floodlit Cricket Stadium & Pitch Canvas
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0A3A1E),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Canvas(modifier = Modifier.fillMaxSize().clickable { swingOrBowl() }) {
                // Night stadium sky + floodlights + lush green outfield
                drawRect(Brush.verticalGradient(listOf(Color(0xFF0B132B), Color(0xFF14532D), Color(0xFF166534))), size = size)
                drawCircle(Color(0xFFFEF08A).copy(alpha = 0.25f), 46f, Offset(size.width * 0.16f, size.height * 0.10f))
                drawCircle(Color(0xFFFEF08A).copy(alpha = 0.25f), 46f, Offset(size.width * 0.84f, size.height * 0.10f))

                // 30-yard oval boundary circle
                drawOval(
                    color = Color.White.copy(alpha = 0.25f),
                    topLeft = Offset(size.width * 0.06f, size.height * 0.18f),
                    size = Size(size.width * 0.88f, size.height * 0.72f),
                    style = Stroke(3f)
                )

                // 3D Perspective Clay Pitch Trapezoid
                val pitch = Path().apply {
                    moveTo(size.width * 0.43f, size.height * 0.22f)
                    lineTo(size.width * 0.57f, size.height * 0.22f)
                    lineTo(size.width * 0.68f, size.height * 0.90f)
                    lineTo(size.width * 0.32f, size.height * 0.90f)
                    close()
                }
                drawPath(pitch, color = Color(0xFFD6B278))
                // Gold Crease Timing Zone
                val creaseY = size.height * (0.22f + 0.80f * 0.68f)
                drawRect(
                    color = Color(0xFFFACC15).copy(alpha = 0.36f),
                    topLeft = Offset(size.width * 0.35f, creaseY - 16f),
                    size = Size(size.width * 0.30f, 32f)
                )
                drawLine(Color.White, Offset(size.width * 0.34f, creaseY), Offset(size.width * 0.66f, creaseY), 3f)

                // 3 Wooden Stumps at Batter End
                val stumpY = size.height * 0.88f
                for (dx in listOf(-10f, 0f, 10f)) {
                    drawLine(Color(0xFFFDE68A), Offset(size.width / 2f + dx, stumpY), Offset(size.width / 2f + dx, stumpY - 28f), 4f, StrokeCap.Round)
                }

                // Incoming Red Leather Cricket Ball (scales with 3D perspective!)
                if (bowling) {
                    val swingX = if (deliveryIdx == 1) sin(ballProg * PI.toFloat()) * 22f else 0f
                    val bx = size.width / 2f + swingX
                    val by = size.height * (0.22f + ballProg * 0.68f)
                    val br = 6f + ballProg * 11f
                    drawCircle(Color(0xFFDC2626), br, Offset(bx, by))
                    drawCircle(Color.White.copy(alpha = 0.7f), br * 0.3f, Offset(bx - br * 0.3f, by - br * 0.3f))
                }

                // Wagon-Wheel Shot Flight Trail on Hit!
                ballFlightAngle?.let { deg ->
                    val rad = (deg - 90f) * PI.toFloat() / 180f
                    val sx = size.width / 2f
                    val sy = creaseY
                    val ex = sx + cos(rad) * (size.width * 0.44f)
                    val ey = sy + sin(rad) * (size.height * 0.44f)
                    drawLine(Color(0xFFFACC15), Offset(sx, sy), Offset(ex, ey), 5f, StrokeCap.Round)
                    drawCircle(Color(0xFFFDE047), 9f, Offset(ex, ey))
                }
            }
        }

        // 360° Wagon-Wheel Shot Selector
        B5ModePills(
            options = shots,
            selected = shotIdx,
            onSelect = { shotIdx = it; store.playTap() }
        )

        // Loft / Ground + Oversized BOWL / SWING Button
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton(
                label = if (loftMode) "LOFT (6)" else "GROUND (4)",
                icon = Icons.Rounded.SportsCricket,
                modifier = Modifier.weight(0.95f),
                active = loftMode
            ) {
                loftMode = !loftMode; store.playTap()
            }
            B5PrimaryButton(
                label = if (bowling) "SWING BAT!" else "BOWL BALL",
                icon = Icons.Rounded.Bolt,
                modifier = Modifier.weight(1.35f)
            ) {
                swingOrBowl()
            }
        }
    }
}
