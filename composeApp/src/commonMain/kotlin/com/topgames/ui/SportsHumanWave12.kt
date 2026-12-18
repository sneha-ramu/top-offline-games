package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// ═══════════════════════════════════════════════════════════════════════════════
// WAVE 12A — ARTICULATED HUMANOID SPORTS FLAGSHIP
// Kabaddi Raid Sprint ("KABADDI_RAID") — Pro Kabaddi Mat, Articulated Raider
// vs 4-Defender Defensive Chain, Baulk/Bonus Lines & 15s Cant Breath Timer!
// ═══════════════════════════════════════════════════════════════════════════════

private data class KabaddiDefender(
    val id: Int,
    val x: Float,      // 0.14f..0.86f
    val y: Float,      // 0.14f..0.64f (defending half)
    val anchorX: Float,
    val anchorY: Float,
    val tagged: Boolean = false,
    val lunging: Boolean = false,
    val skinTone: Color
)

@Composable
fun KabaddiRaidAAAEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val targetPoints = 5 + (level - 1) * 2

    fun spawnDefenders(): List<KabaddiDefender> = listOf(
        KabaddiDefender(0, 0.22f, 0.24f, 0.22f, 0.24f, skinTone = Color(0xFFD99B6C)),
        KabaddiDefender(1, 0.41f, 0.34f, 0.41f, 0.34f, skinTone = Color(0xFFC68652)),
        KabaddiDefender(2, 0.59f, 0.34f, 0.59f, 0.34f, skinTone = Color(0xFFE0AC82)),
        KabaddiDefender(3, 0.78f, 0.24f, 0.78f, 0.24f, skinTone = Color(0xFFAE7146))
    )

    var raiderX by remember(sessionKey) { mutableStateOf(0.50f) }
    var raiderY by remember(sessionKey) { mutableStateOf(0.84f) }
    var targetX by remember(sessionKey) { mutableStateOf(0.50f) }
    var targetY by remember(sessionKey) { mutableStateOf(0.84f) }
    var facingRight by remember(sessionKey) { mutableStateOf(true) }
    var raidActive by remember(sessionKey) { mutableStateOf(false) }
    var baulkCrossed by remember(sessionKey) { mutableStateOf(false) }
    var bonusCrossed by remember(sessionKey) { mutableStateOf(false) }
    var breathSec by remember(sessionKey) { mutableStateOf(15.0f) }
    var raidPoints by remember(sessionKey) { mutableStateOf(0) }
    var lives by remember(sessionKey) { mutableStateOf(3) }
    var defenders by remember(sessionKey) { mutableStateOf(spawnDefenders()) }
    var animPhase by remember(sessionKey) { mutableStateOf(0f) }
    var celebrateTicks by remember(sessionKey) { mutableStateOf(0) }
    var status by remember(sessionKey) { mutableStateOf("Drag Raider across Baulk Line, tag defenders & return!") }
    var finished by remember(sessionKey) { mutableStateOf(false) }

    val defenderSpeed = (0.0046f + (level - 1) * 0.0005f).coerceAtMost(0.0085f)

    fun resetRaiderForNextRaid() {
        raiderX = 0.50f
        raiderY = 0.84f
        targetX = 0.50f
        targetY = 0.84f
        raidActive = false
        baulkCrossed = false
        bonusCrossed = false
        breathSec = 15.0f
        defenders = spawnDefenders()
    }

    // 60fps Kabaddi physics & defender chain AI loop
    LaunchedEffect(sessionKey, finished) {
        while (!finished) {
            kotlinx.coroutines.delay(16L)
            animPhase += 0.22f
            if (celebrateTicks > 0) celebrateTicks--

            // Move Raider smoothly toward drag/button target
            val dx = targetX - raiderX
            val dy = targetY - raiderY
            val dist = hypot(dx, dy)
            if (dist > 0.005f) {
                val step = 0.022f.coerceAtMost(dist)
                raiderX = (raiderX + (dx / dist) * step).coerceIn(0.11f, 0.89f)
                raiderY = (raiderY + (dy / dist) * step).coerceIn(0.10f, 0.90f)
                if (abs(dx) > 0.004f) facingRight = dx > 0f
            }

            // Mid-line is at y = 0.72f, Baulk line at y = 0.44f, Bonus line at y = 0.20f
            if (!raidActive && raiderY < 0.70f) {
                raidActive = true
                status = "KABADDI! Cross Baulk Line, tag a defender & sprint back!"
            }
            if (raidActive && raiderY < 0.44f && !baulkCrossed) {
                baulkCrossed = true
                store.playTap()
                status = "Baulk Line crossed! Tag a defender or grab Bonus!"
            }
            if (raidActive && raiderY < 0.20f && !bonusCrossed) {
                bonusCrossed = true
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                store.playGood(2)
                status = "BONUS LINE TOUCHED (+1)! Sprint back to Mid-Line!"
            }

            if (raidActive) {
                breathSec = (breathSec - 0.016f).coerceAtLeast(0f)
                if (breathSec <= 0f) {
                    lives--
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    store.playError()
                    if (lives <= 0) {
                        finished = true
                        store.recordVaultLoss(game, "Out of Breath!", "Scored $raidPoints/$targetPoints Raid Pts.")
                    } else {
                        status = "Cant expired! Out of breath — $lives lives left."
                        resetRaiderForNextRaid()
                    }
                    continue
                }
            }

            // Update 4-Defender chain formation & tag/tackle collision
            var tackled = false
            val updatedDefenders = defenders.mapIndexed { idx, d ->
                if (d.tagged) {
                    // Tagged defender retreats to top bench
                    d.copy(y = (d.y - 0.018f).coerceAtLeast(0.06f), lunging = false)
                } else {
                    val dToRaider = hypot(raiderX - d.x, raiderY - d.y)
                    val shouldChase = raidActive && dToRaider < 0.34f && raiderY < 0.68f
                    val swayX = sin(animPhase * 0.45f + idx * 1.4f) * 0.045f
                    val goalX = if (shouldChase) raiderX else (d.anchorX + swayX).coerceIn(0.15f, 0.85f)
                    val goalY = if (shouldChase) raiderY else (d.anchorY + sin(animPhase * 0.3f + idx) * 0.025f).coerceIn(0.14f, 0.56f)
                    val ddx = goalX - d.x
                    val ddy = goalY - d.y
                    val dd = hypot(ddx, ddy).coerceAtLeast(0.001f)
                    val sp = if (shouldChase) defenderSpeed * 1.35f else defenderSpeed * 0.8f
                    val nx = (d.x + (ddx / dd) * sp).coerceIn(0.13f, 0.87f)
                    val ny = (d.y + (ddy / dd) * sp).coerceIn(0.12f, 0.66f)
                    val newDist = hypot(raiderX - nx, raiderY - ny)

                    // Touch / Tag window (0.068..0.115) vs Tackle trap (< 0.052)
                    if (raidActive && newDist < 0.050f) {
                        tackled = true
                        d.copy(x = nx, y = ny, lunging = true)
                    } else if (raidActive && newDist < 0.105f && dy > -0.01f) {
                        // Raider hand-touched defender while evading!
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        store.playGood(2)
                        status = "HAND TOUCH! Defender #${idx + 1} tagged — SPRINT HOME!"
                        d.copy(x = nx, y = ny, tagged = true, lunging = false)
                    } else {
                        d.copy(x = nx, y = ny, lunging = shouldChase && newDist < 0.17f)
                    }
                }
            }
            defenders = updatedDefenders

            if (tackled) {
                lives--
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                store.playError()
                if (lives <= 0) {
                    finished = true
                    store.recordVaultLoss(game, "SUPER TACKLED!", "Defenders pinned your Raider. Scored $raidPoints/$targetPoints pts.")
                } else {
                    status = "TACKLED BY CHAIN! Shake it off — $lives lives left."
                    resetRaiderForNextRaid()
                }
                continue
            }

            // Check safe return across Mid-Line (y >= 0.74f)
            if (raidActive && raiderY >= 0.74f) {
                val taggedNow = defenders.count { it.tagged }
                val earned = taggedNow + (if (bonusCrossed) 1 else 0)
                if (earned > 0 && baulkCrossed) {
                    raidPoints += earned
                    celebrateTicks = 45
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    store.playGood(if (earned >= 2) 4 else 3)
                    status = if (earned >= 3) "SUPER RAID! +$earned PTS!" else "SAFE RETURN! +$earned Raid Pts!"
                    if (raidPoints >= targetPoints) {
                        finished = true
                        store.recordVaultWin(game, raidPoints * 120 + lives * 100, "Pro Kabaddi Lv.$level Champion! $raidPoints Raid Pts!")
                    } else {
                        resetRaiderForNextRaid()
                    }
                } else {
                    status = if (!baulkCrossed) "Empty raid — cross the white BAULK LINE!" else "Empty raid — tag a defender before returning!"
                    resetRaiderForNextRaid()
                }
            }
        }
    }

    val taggedInRaid = defenders.count { it.tagged }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "RAID PTS" to "$raidPoints/$targetPoints",
                "CANT" to "${breathSec.toInt()}s",
                "LIVES" to "❤️".repeat(lives.coerceAtLeast(0))
            )
        )
        B5TierProgress(
            left = "🤼 Pro Kabaddi Lv.$level (${diff.tier.label})",
            right = if (taggedInRaid > 0) "TAGGED ×$taggedInRaid → HOME!" else if (baulkCrossed) "BAULK OK" else "CROSS BAULK",
            progress = (raidPoints.toFloat() / targetPoints.coerceAtLeast(1)).coerceIn(0.05f, 1f)
        )
        B5TurnPill(
            text = status,
            accent = if (taggedInRaid > 0) Color(0xFF22C55E) else Color(0xFFF97316)
        )

        // Pro Kabaddi Floodlit Arena Mat Canvas
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0C1426),
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(sessionKey, finished) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    if (!finished && size.width > 0 && size.height > 0) {
                                        targetX = (offset.x / size.width).coerceIn(0.11f, 0.89f)
                                        targetY = (offset.y / size.height).coerceIn(0.10f, 0.90f)
                                    }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    if (!finished && size.width > 0 && size.height > 0) {
                                        targetX = (change.position.x / size.width).coerceIn(0.11f, 0.89f)
                                        targetY = (change.position.y / size.height).coerceIn(0.10f, 0.90f)
                                    }
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height

                    // Stadium crowd border
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF0F172A), Color(0xFF1E293B))))

                    // Left & Right Royal Blue Lobby Strips
                    val lobbyW = w * 0.10f
                    drawRect(Color(0xFF1D4ED8), Offset(0f, h * 0.05f), Size(lobbyW, h * 0.90f))
                    drawRect(Color(0xFF1D4ED8), Offset(w - lobbyW, h * 0.05f), Size(lobbyW, h * 0.90f))

                    // Main Terracotta-Orange Pro Kabaddi Mat
                    drawRect(
                        brush = Brush.verticalGradient(listOf(Color(0xFFEA580C), Color(0xFFC2410C), Color(0xFF9A3412))),
                        topLeft = Offset(lobbyW, h * 0.05f),
                        size = Size(w - lobbyW * 2f, h * 0.90f)
                    )

                    // Safe Home Zone below Mid-Line (Emerald tint)
                    drawRect(
                        color = Color(0xFF15803D).copy(alpha = 0.52f),
                        topLeft = Offset(lobbyW, h * 0.72f),
                        size = Size(w - lobbyW * 2f, h * 0.23f)
                    )

                    // Court Perimeter Lines
                    drawRect(
                        color = Color.White.copy(alpha = 0.85f),
                        topLeft = Offset(lobbyW, h * 0.05f),
                        size = Size(w - lobbyW * 2f, h * 0.90f),
                        style = Stroke(width = 3f)
                    )

                    // Bonus Line (y = 0.20f, gold dashed)
                    drawLine(
                        color = if (bonusCrossed) Color(0xFF4ADE80) else Color(0xFFFDE047),
                        start = Offset(lobbyW, h * 0.20f),
                        end = Offset(w - lobbyW, h * 0.20f),
                        strokeWidth = 3f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                    )

                    // Baulk Line (y = 0.44f, solid white)
                    drawLine(
                        color = if (baulkCrossed) Color(0xFF4ADE80) else Color.White,
                        start = Offset(lobbyW, h * 0.44f),
                        end = Offset(w - lobbyW, h * 0.44f),
                        strokeWidth = 4f
                    )

                    // Mid-Line (y = 0.72f, bold white)
                    drawLine(
                        color = Color.White,
                        start = Offset(0f, h * 0.72f),
                        end = Offset(w, h * 0.72f),
                        strokeWidth = 5.5f
                    )

                    // Defensive chain link line between active defenders
                    val activeDefs = defenders.filterNot { it.tagged }
                    for (i in 0 until activeDefs.size - 1) {
                        val a = activeDefs[i]
                        val b = activeDefs[i + 1]
                        if (hypot(a.x - b.x, a.y - b.y) < 0.28f) {
                            drawLine(
                                color = Color(0xFF38BDF8).copy(alpha = 0.45f),
                                start = Offset(a.x * w, a.y * h - 14f),
                                end = Offset(b.x * w, b.y * h - 14f),
                                strokeWidth = 4f,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Draw 4 Articulated Defenders (Cobalt Blue & Silver kit)
                    defenders.forEachIndexed { idx, d ->
                        val alphaScale = if (d.tagged) 0.55f else 0.92f
                        drawArticulatedHuman(
                            footCenter = Offset(d.x * w, d.y * h),
                            scale = alphaScale,
                            pose = when {
                                d.tagged -> HumanPose.IDLE
                                d.lunging -> HumanPose.TACKLE_LUNGE
                                else -> HumanPose.RUN
                            },
                            animPhase = animPhase + idx * 1.1f,
                            facingRight = raiderX >= d.x,
                            appearance = HumanAppearance(
                                skinTone = d.skinTone,
                                jerseyColor = if (d.tagged) Color(0xFF64748B) else Color(0xFF1E3A8A),
                                jerseyAccent = if (d.lunging) Color(0xFFEF4444) else Color(0xFF38BDF8),
                                shortsColor = Color(0xFF0F172A)
                            )
                        )
                    }

                    // Raider breath aura ring when active
                    val rx = raiderX * w
                    val ry = raiderY * h
                    if (raidActive) {
                        drawCircle(
                            color = (if (taggedInRaid > 0) Color(0xFF4ADE80) else Color(0xFFFACC15)).copy(alpha = 0.35f),
                            radius = 24f,
                            center = Offset(rx, ry - 18f),
                            style = Stroke(width = 3f)
                        )
                    }

                    // Draw Articulated Player Raider (Saffron Orange & Gold kit)
                    val isMoving = hypot(targetX - raiderX, targetY - raiderY) > 0.01f
                    drawArticulatedHuman(
                        footCenter = Offset(rx, ry),
                        scale = 1.05f,
                        pose = when {
                            celebrateTicks > 0 -> HumanPose.CELEBRATE
                            isMoving -> HumanPose.RUN
                            else -> HumanPose.IDLE
                        },
                        animPhase = animPhase * 1.35f,
                        facingRight = facingRight,
                        appearance = HumanAppearance(
                            skinTone = Color(0xFFD99B6C),
                            jerseyColor = Color(0xFFF59E0B),
                            jerseyAccent = Color(0xFFFEF08A),
                            shortsColor = Color(0xFF1E293B)
                        )
                    )
                }

                // Crisp Court Line Labels (aligned cleanly inside terracotta court)
                Text(
                    "BONUS",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFFDE047),
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 80.dp, end = 44.dp)
                )
                Text(
                    "BAULK LINE",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(bottom = 12.dp, end = 44.dp)
                )
                Text(
                    "SAFE MID-LINE",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF86EFAC),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 108.dp, end = 44.dp)
                )
            }
        }

        // Ergonomic One-Hand Quick-Dodge Controls (works alongside direct mat drag)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            B5ToolButton("LEFT", Icons.Rounded.ArrowBack, Modifier.weight(1f), enabled = !finished) {
                targetX = (raiderX - 0.16f).coerceIn(0.11f, 0.89f); store.playTap()
            }
            B5PrimaryButton("RAID", Icons.Rounded.DirectionsRun, Modifier.weight(1.05f), enabled = !finished) {
                targetY = (raiderY - 0.18f).coerceIn(0.12f, 0.90f); store.playTap()
            }
            B5ToolButton("HOME", Icons.Rounded.Home, Modifier.weight(1f), enabled = !finished) {
                targetY = (raiderY + 0.22f).coerceIn(0.12f, 0.90f); store.playTap()
            }
            B5ToolButton("RIGHT", Icons.Rounded.ArrowForward, Modifier.weight(1f), enabled = !finished) {
                targetX = (raiderX + 0.16f).coerceIn(0.11f, 0.89f); store.playTap()
            }
        }
    }
}
