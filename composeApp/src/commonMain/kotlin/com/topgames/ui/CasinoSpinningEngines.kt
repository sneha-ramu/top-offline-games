package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// =====================================================================================
// FREE-TO-PLAY OFFLINE CASINO & SPINNING LOUNGE (100% Virtual Chips — Zero Real Money):
//   1. Royal 777 Spin Slots       (3-Reel Vegas Spinning Machine + Jackpot + Free Chips)
//   2. European Wheel Roulette    (37-Pocket Spinning Wheel + Ivory Ball + Table Bets)
//   3. Mega Fortune Spin Wheel    (12-Segment Prize Wheel + Clacker Pointer + Jackpots)
//   4. Royal Video Poker          (5-Card Draw Jacks or Better + Hold Badges + Paytable)
// =====================================================================================

private val CASINO_VELVET = Brush.radialGradient(
    listOf(Color(0xFF4A1024), Color(0xFF280713), Color(0xFF140309))
)

// =====================================================================================
// 1. ROYAL 777 SPIN SLOTS
// =====================================================================================

private data class CasinoSlotSym(val glyph: String, val name: String, val mult3: Int, val colorHex: Long)

private val SLOT_SYMS = listOf(
    CasinoSlotSym("7️⃣", "Lucky 7", 25, 0xFFEF4444),
    CasinoSlotSym("💎", "Diamond", 15, 0xFF38BDF8),
    CasinoSlotSym("🔔", "Bell", 10, 0xFFFACC15),
    CasinoSlotSym("⭐", "Star", 8, 0xFFF59E0B),
    CasinoSlotSym("🍀", "Clover", 5, 0xFF22C55E),
    CasinoSlotSym("🍒", "Cherry", 3, 0xFFEC4899)
)

@Composable
fun Royal777SlotsEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val bankGoal = 1000 + activeLevel * 350
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var bankroll by remember(matchKey) { mutableStateOf(500) }
    var betIdx by remember(matchKey) { mutableStateOf(1) } // 10, 25, 50, 100
    val bets = intArrayOf(10, 25, 50, 100)
    val bet = bets[betIdx]

    var reels by remember(matchKey) { mutableStateOf(listOf(0, 1, 0)) }
    var spinning by remember(matchKey) { mutableStateOf(false) }
    var banner by remember(matchKey) { mutableStateOf("100% Free Chips • Tap SPIN to Play!") }
    var lastWin by remember(matchKey) { mutableStateOf(0) }
    var won by remember(matchKey) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun spin() {
        if (spinning || won) return
        if (bankroll < bet) {
            store.playError()
            banner = "Low chips — tap +£250 Free Chips!"
            return
        }
        bankroll -= bet
        lastWin = 0
        spinning = true
        banner = "Spinning reels…"
        store.playDiceRattle()
        scope.launch {
            val rnd = Random(activeLevel * 131 + bankroll * 17 + System.nanoTime().toInt())
            // Staggered reel spin ticks
            repeat(12) { tick ->
                delay(55L)
                reels = listOf(
                    if (tick < 7) rnd.nextInt(SLOT_SYMS.size) else reels[0],
                    if (tick < 10) rnd.nextInt(SLOT_SYMS.size) else reels[1],
                    rnd.nextInt(SLOT_SYMS.size)
                )
                store.playTap()
            }
            val finalR = listOf(rnd.nextInt(SLOT_SYMS.size), rnd.nextInt(SLOT_SYMS.size), rnd.nextInt(SLOT_SYMS.size))
            reels = finalR
            spinning = false
            val payout = when {
                finalR[0] == finalR[1] && finalR[1] == finalR[2] -> bet * SLOT_SYMS[finalR[0]].mult3
                finalR[0] == finalR[1] || finalR[1] == finalR[2] || finalR[0] == finalR[2] -> (bet * 1.8f).toInt()
                finalR.count { it == 5 } >= 1 -> (bet * 0.5f).toInt()
                else -> 0
            }
            if (payout > 0) {
                bankroll += payout
                lastWin = payout
                banner = if (finalR.distinct().size == 1) "JACKPOT! +£$payout (${SLOT_SYMS[finalR[0]].name} ×3)!" else "NICE WIN! +£$payout"
                store.playGood(if (finalR.distinct().size == 1) 4 else 1)
                if (finalR.distinct().size == 1) store.speakPraise("Jackpot!")
                if (bankroll >= bankGoal && !won) {
                    won = true
                    store.recordVaultWin(game, bankroll, "Reached £$bankGoal VIP Bankroll!")
                }
            } else {
                banner = "Try again! Free spin anytime."
                store.playClack()
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Chips" to "£$bankroll",
            "Bet" to "£$bet",
            "Last Win" to "+£$lastWin"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} VIP Slots",
            right = "Goal £$bankGoal",
            progress = (bankroll.toFloat() / bankGoal).coerceIn(0.05f, 1f)
        )
        B5TurnPill(banner, if (lastWin > 0) VaultPalette.Emerald else VaultPalette.Gold)

        // Luxury Gold-Framed 3-Reel Slot Machine Cabinet
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF280713),
            shadowElevation = 16.dp,
            border = BorderStroke(2.6.dp, VaultPalette.Gold)
        ) {
            Column(
                Modifier.fillMaxSize().background(CASINO_VELVET).padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Paytable Header
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        SLOT_SYMS.take(4).forEach { s ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(s.glyph, fontSize = 18.sp)
                                Text("×${s.mult3}", fontSize = 10.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                            }
                        }
                    }
                }

                // 3 Spinning Ivory Reels
                Row(
                    Modifier.fillMaxWidth().height(148.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    reels.forEach { symIdx ->
                        val sym = SLOT_SYMS[symIdx]
                        Surface(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFFFFBF2),
                            shadowElevation = 10.dp,
                            border = BorderStroke(2.4.dp, VaultPalette.Gold)
                        ) {
                            Column(
                                Modifier.fillMaxSize().background(
                                    Brush.verticalGradient(listOf(Color(0xFFE2E8F0), Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFE2E8F0)))
                                ),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(sym.glyph, fontSize = 48.sp)
                                Text(sym.name, fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(sym.colorHex), maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                // Free Chip Top-Up Pill
                Surface(
                    onClick = { bankroll += 250; store.playChipClink(); banner = "+£250 Free House Chips Added!" },
                    shape = CircleShape,
                    color = VaultPalette.Emerald.copy(alpha = 0.18f),
                    border = BorderStroke(1.2.dp, VaultPalette.Emerald)
                ) {
                    Text(
                        "+£250 Free Chips (No Real Money)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = VaultPalette.Emerald,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        maxLines = 1, softWrap = false
                    )
                }
            }
        }

        // Bet selector + SPIN button
        B5ModePills(listOf("£10", "£25", "£50", "£100"), betIdx) {
            if (!spinning) { betIdx = it; store.playTap() }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton(if (spinning) "SPINNING…" else "SPIN REELS", Icons.Rounded.Casino, Modifier.weight(1.4f), enabled = !spinning && !won) {
                spin()
            }
            B5ToolButton("Reset", Icons.Rounded.Refresh, Modifier.weight(0.7f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// 2. EUROPEAN WHEEL ROULETTE
// =====================================================================================

private val ROULETTE_ORDER = intArrayOf(
    0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10,
    5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26
)
private val ROULETTE_REDS = setOf(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36)

@Composable
fun EuropeanRouletteEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val bankGoal = 1000 + activeLevel * 350
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var bankroll by remember(matchKey) { mutableStateOf(500) }
    var betChoice by remember(matchKey) { mutableStateOf(0) } // 0=RED, 1=BLACK, 2=EVEN, 3=ODD, 4=GREEN 0
    val betLabels = listOf("RED ×2", "BLACK ×2", "EVEN ×2", "ODD ×2", "0 ×35")
    val betAmount = 50

    var spinning by remember(matchKey) { mutableStateOf(false) }
    var lastNumber by remember(matchKey) { mutableStateOf<Int?>(null) }
    var banner by remember(matchKey) { mutableStateOf("Pick a bet & spin the European Wheel!") }
    var won by remember(matchKey) { mutableStateOf(false) }

    val wheelAngle = remember(matchKey) { Animatable(0f) }
    val scope = rememberCoroutineScope()

    fun spinWheel() {
        if (spinning || won) return
        if (bankroll < betAmount) {
            bankroll += 250
            store.playChipClink()
            banner = "Auto-refilled +£250 free chips!"
            return
        }
        bankroll -= betAmount
        spinning = true
        banner = "Ball spinning…"
        store.playDiceRattle()
        scope.launch {
            val rnd = Random(activeLevel * 89 + bankroll * 13 + System.nanoTime().toInt())
            val pocketIdx = rnd.nextInt(ROULETTE_ORDER.size)
            val resultNum = ROULETTE_ORDER[pocketIdx]
            val segDeg = 360f / ROULETTE_ORDER.size
            val targetDeg = wheelAngle.value + 1080f + (360f - pocketIdx * segDeg)
            wheelAngle.animateTo(targetDeg, tween(1700, easing = CubicBezierEasing(0.15f, 0.85f, 0.25f, 1f)))
            lastNumber = resultNum
            spinning = false

            val isRed = resultNum in ROULETTE_REDS
            val isWin = when (betChoice) {
                0 -> isRed
                1 -> resultNum != 0 && !isRed
                2 -> resultNum != 0 && resultNum % 2 == 0
                3 -> resultNum % 2 == 1
                else -> resultNum == 0
            }
            if (isWin) {
                val mult = if (betChoice == 4) 35 else 2
                val payout = betAmount * mult
                bankroll += payout
                banner = "Landed $resultNum (${if (resultNum == 0) "GREEN" else if (isRed) "RED" else "BLACK"}) • WON +£$payout!"
                store.playGood(2)
                if (bankroll >= bankGoal && !won) {
                    won = true
                    store.recordVaultWin(game, bankroll, "High Roller! Reached £$bankGoal at Roulette!")
                }
            } else {
                banner = "Landed $resultNum (${if (resultNum == 0) "GREEN" else if (isRed) "RED" else "BLACK"}) • Spin again!"
                store.playClack()
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Chips" to "£$bankroll",
            "Bet" to "£$betAmount",
            "Last" to (lastNumber?.toString() ?: "—")
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Roulette",
            right = "Goal £$bankGoal",
            progress = (bankroll.toFloat() / bankGoal).coerceIn(0.05f, 1f)
        )
        B5TurnPill(banner, VaultPalette.Gold)

        // Spinning 37-Pocket Wheel
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0A3A26),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.85f))
        ) {
            Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF145C3E), Color(0xFF062417)))), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(18.dp)) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val rad = minOf(size.width, size.height) / 2f
                    // Mahogany outer bowl
                    drawCircle(Color(0xFF451A03), rad, c)
                    drawCircle(VaultPalette.Gold, rad, c, style = Stroke(5f))

                    rotate(wheelAngle.value, pivot = c) {
                        val seg = 360f / ROULETTE_ORDER.size
                        ROULETTE_ORDER.forEachIndexed { idx, num ->
                            val col = when {
                                num == 0 -> Color(0xFF16A34A)
                                num in ROULETTE_REDS -> Color(0xFFDC2626)
                                else -> Color(0xFF0F172A)
                            }
                            drawArc(col, idx * seg - 90f, seg, true, Offset(c.x - rad * 0.84f, c.y - rad * 0.84f), Size(rad * 1.68f, rad * 1.68f))
                        }
                        drawCircle(Color(0xFF78350F), rad * 0.48f, c)
                        drawCircle(VaultPalette.Gold, rad * 0.48f, c, style = Stroke(3f))
                        drawCircle(VaultPalette.Gold, rad * 0.14f, c)
                    }
                    // Top pointer + orbiting ivory ball
                    drawCircle(Color.White, 8f, Offset(c.x, c.y - rad * 0.72f))
                    drawCircle(VaultPalette.Gold, 10f, Offset(c.x, c.y - rad * 0.96f))
                }
            }
        }

        // Bet Selector Pills
        B5ModePills(betLabels.take(3), if (betChoice < 3) betChoice else -1) {
            if (!spinning) { betChoice = it; store.playTap() }
        }
        B5ModePills(betLabels.drop(3), if (betChoice >= 3) betChoice - 3 else -1) {
            if (!spinning) { betChoice = it + 3; store.playTap() }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton(if (spinning) "SPINNING…" else "SPIN WHEEL", Icons.Rounded.MotionPhotosAuto, Modifier.weight(1.3f), enabled = !spinning && !won) {
                spinWheel()
            }
            B5ToolButton("+£250", Icons.Rounded.Savings, Modifier.weight(0.75f), enabled = !spinning) {
                bankroll += 250; store.playChipClink()
            }
        }
    }
}

// =====================================================================================
// 3. MEGA FORTUNE SPIN WHEEL
// =====================================================================================

private data class FortuneSlice(val label: String, val mult: Float, val colorHex: Long)

private val FORTUNE_SLICES = listOf(
    FortuneSlice("×25", 25f, 0xFFF59E0B),
    FortuneSlice("×0", 0f, 0xFF334155),
    FortuneSlice("×2", 2f, 0xFF38BDF8),
    FortuneSlice("×5", 5f, 0xFF10B981),
    FortuneSlice("×0", 0f, 0xFF334155),
    FortuneSlice("×3", 3f, 0xFF8B5CF6),
    FortuneSlice("×10", 10f, 0xFFEC4899),
    FortuneSlice("×1.5", 1.5f, 0xFF0EA5E9),
    FortuneSlice("×0", 0f, 0xFF334155),
    FortuneSlice("×4", 4f, 0xFF22C55E),
    FortuneSlice("×2", 2f, 0xFF6366F1),
    FortuneSlice("×8", 8f, 0xFFEF4444)
)

@Composable
fun MegaFortuneWheelEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val bankGoal = 1200 + activeLevel * 400
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var bankroll by remember(matchKey) { mutableStateOf(500) }
    var betIdx by remember(matchKey) { mutableStateOf(1) }
    val bets = intArrayOf(20, 50, 100)
    val bet = bets[betIdx]
    var spinning by remember(matchKey) { mutableStateOf(false) }
    var banner by remember(matchKey) { mutableStateOf("Spin the Mega Wheel for up to ×25 Jackpot!") }
    var won by remember(matchKey) { mutableStateOf(false) }

    val angle = remember(matchKey) { Animatable(0f) }
    val scope = rememberCoroutineScope()

    fun spin() {
        if (spinning || won) return
        if (bankroll < bet) { bankroll += 250; store.playChipClink(); banner = "+£250 Free Chips!"; return }
        bankroll -= bet
        spinning = true
        banner = "Wheel spinning…"
        store.playDiceRattle()
        scope.launch {
            val rnd = Random(activeLevel * 73 + bankroll * 19 + System.nanoTime().toInt())
            val idx = rnd.nextInt(FORTUNE_SLICES.size)
            val seg = 360f / FORTUNE_SLICES.size
            val target = angle.value + 1440f + (360f - idx * seg - seg / 2f)
            angle.animateTo(target, tween(1800, easing = CubicBezierEasing(0.12f, 0.85f, 0.22f, 1f)))
            spinning = false
            val slice = FORTUNE_SLICES[idx]
            val payout = (bet * slice.mult).toInt()
            if (payout > 0) {
                bankroll += payout
                banner = "LANDED ${slice.label} • WON +£$payout!"
                store.playGood(if (slice.mult >= 10f) 4 else 1)
                if (slice.mult >= 10f) store.speakPraise("Jackpot!")
                if (bankroll >= bankGoal && !won) {
                    won = true
                    store.recordVaultWin(game, bankroll, "Mega Fortune Goal £$bankGoal Reached!")
                }
            } else {
                banner = "Landed ×0 — Spin again for free!"
                store.playClack()
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Chips" to "£$bankroll",
            "Bet" to "£$bet",
            "Max Prize" to "£${bet * 25}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Mega Wheel",
            right = "Goal £$bankGoal",
            progress = (bankroll.toFloat() / bankGoal).coerceIn(0.05f, 1f)
        )
        B5TurnPill(banner, VaultPalette.Gold)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF140B24),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold)
        ) {
            Canvas(Modifier.fillMaxSize().padding(18.dp)) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val rad = minOf(size.width, size.height) / 2f
                rotate(angle.value, pivot = c) {
                    val seg = 360f / FORTUNE_SLICES.size
                    FORTUNE_SLICES.forEachIndexed { idx, s ->
                        drawArc(Color(s.colorHex), idx * seg - 90f, seg, true, Offset(c.x - rad * 0.92f, c.y - rad * 0.92f), Size(rad * 1.84f, rad * 1.84f))
                        drawArc(VaultPalette.Gold, idx * seg - 90f, seg, true, Offset(c.x - rad * 0.92f, c.y - rad * 0.92f), Size(rad * 1.84f, rad * 1.84f), style = Stroke(2.5f))
                    }
                    drawCircle(Color(0xFF0F172A), rad * 0.22f, c)
                    drawCircle(VaultPalette.Gold, rad * 0.22f, c, style = Stroke(5f))
                }
                // Gold top pointer triangle
                val ptr = Path().apply {
                    moveTo(c.x, c.y - rad * 0.80f)
                    lineTo(c.x - 16f, c.y - rad * 1.02f)
                    lineTo(c.x + 16f, c.y - rad * 1.02f)
                    close()
                }
                drawPath(ptr, VaultPalette.Gold)
            }
        }

        B5ModePills(listOf("£20", "£50", "£100"), betIdx) {
            if (!spinning) { betIdx = it; store.playTap() }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton(if (spinning) "SPINNING…" else "SPIN FORTUNE", Icons.Rounded.Stars, Modifier.weight(1.3f), enabled = !spinning && !won) {
                spin()
            }
            B5ToolButton("+£250", Icons.Rounded.Savings, Modifier.weight(0.75f), enabled = !spinning) {
                bankroll += 250; store.playChipClink()
            }
        }
    }
}

// =====================================================================================
// 4. ROYAL VIDEO POKER (5-Card Draw Jacks or Better)
// =====================================================================================

private fun evaluateVideoPoker(hand: List<PlayingCard>): Pair<String, Int> {
    if (hand.size != 5) return "—" to 0
    val ranks = hand.map { if (it.rank == 1) 14 else it.rank }.sorted()
    val counts = ranks.groupingBy { it }.eachCount()
    val freq = counts.values.sortedDescending()
    val flush = hand.map { it.suit }.distinct().size == 1
    val straight = (ranks.zipWithNext().all { (a, b) -> b == a + 1 }) || ranks == listOf(2, 3, 4, 5, 14)
    return when {
        flush && ranks == listOf(10, 11, 12, 13, 14) -> "ROYAL FLUSH!" to 250
        flush && straight -> "STRAIGHT FLUSH!" to 50
        freq == listOf(4, 1) -> "FOUR OF A KIND!" to 25
        freq == listOf(3, 2) -> "FULL HOUSE!" to 9
        flush -> "FLUSH!" to 6
        straight -> "STRAIGHT!" to 4
        freq == listOf(3, 1, 1) -> "THREE OF A KIND" to 3
        freq == listOf(2, 2, 1) -> "TWO PAIR" to 2
        counts.any { (r, c) -> c == 2 && r >= 11 } -> "JACKS OR BETTER" to 1
        else -> "No Pair" to 0
    }
}

@Composable
fun RoyalVideoPokerEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val bankGoal = 1000 + activeLevel * 350
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var bankroll by remember(matchKey) { mutableStateOf(500) }
    val bet = 50
    var deck by remember(matchKey) { mutableStateOf(fullShuffledDeck(activeLevel * 53 + roundIdx * 19 + 99)) }
    var hand by remember(matchKey) { mutableStateOf(deck.take(5)) }
    var held by remember(matchKey) { mutableStateOf(List(5) { false }) }
    var awaitingDraw by remember(matchKey) { mutableStateOf(true) }
    var banner by remember(matchKey) { mutableStateOf("Tap cards to HOLD, then tap DRAW!") }
    var won by remember(matchKey) { mutableStateOf(false) }

    fun dealOrDraw() {
        if (won) return
        if (awaitingDraw) {
            var drawIdx = 5
            val finalHand = hand.mapIndexed { i, c -> if (held[i]) c else deck[drawIdx++] }
            hand = finalHand
            awaitingDraw = false
            val (name, mult) = evaluateVideoPoker(finalHand)
            if (mult > 0) {
                val payout = bet * mult
                bankroll += payout
                banner = "$name • WON +£$payout!"
                store.playGood(if (mult >= 6) 3 else 1)
                if (bankroll >= bankGoal && !won) {
                    won = true
                    store.recordVaultWin(game, bankroll, "Video Poker Champion! Bankroll £$bankroll")
                }
            } else {
                banner = "No Pair — Tap DEAL for next hand!"
                store.playClack()
            }
        } else {
            if (bankroll < bet) { bankroll += 250; store.playChipClink(); banner = "+£250 Free Chips!"; return }
            bankroll -= bet
            val fresh = fullShuffledDeck(activeLevel * 97 + bankroll * 7 + System.nanoTime().toInt())
            deck = fresh
            hand = fresh.take(5)
            held = List(5) { false }
            awaitingDraw = true
            banner = "Tap cards to HOLD, then tap DRAW!"
            store.playWoodPieceThud()
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Chips" to "£$bankroll",
            "Bet" to "£$bet",
            "Goal" to "£$bankGoal"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Video Poker",
            right = "Jacks or Better",
            progress = (bankroll.toFloat() / bankGoal).coerceIn(0.05f, 1f)
        )
        B5TurnPill(banner, VaultPalette.Gold)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0A3A26),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold)
        ) {
            Column(
                Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF145C3E), Color(0xFF062417)))).padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Compact Payout Table
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(
                            "Royal Flush" to "×250" to ("Full House" to "×9"),
                            "Straight Flush" to "×50" to ("Flush / Straight" to "×6 / ×4"),
                            "4 of a Kind" to "×25" to ("3 Kind / 2 Pair / J+" to "×3 / ×2 / ×1")
                        ).forEach { (left, right) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${left.first}: ${left.second}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VaultPalette.Gold, maxLines = 1, softWrap = false)
                                Text("${right.first}: ${right.second}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE2E8F0), maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                // 5 Interactive Poker Cards with HOLD badges
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    hand.forEachIndexed { idx, card ->
                        val isHeld = held[idx]
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (isHeld) VaultPalette.Gold else Color.Transparent,
                                modifier = Modifier.height(20.dp)
                            ) {
                                Box(Modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                                    Text(if (isHeld) "HOLD" else "", fontSize = 9.sp, fontWeight = FontWeight.Black, color = Color(0xFF0B0E14))
                                }
                            }
                            MiniCardChip(
                                card = card,
                                selected = isHeld,
                                onClick = {
                                    if (awaitingDraw && !won) {
                                        held = held.mapIndexed { i, v -> if (i == idx) !v else v }
                                        store.playTap()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(98.dp)
                            )
                        }
                    }
                }

                Text("100% Free Virtual Chips • Offline Play", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.65f))
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton(if (awaitingDraw) "DRAW CARDS" else "DEAL NEW HAND", Icons.Rounded.Style, Modifier.weight(1.3f), enabled = !won) {
                dealOrDraw()
            }
            B5ToolButton("+£250", Icons.Rounded.Savings, Modifier.weight(0.75f)) {
                bankroll += 250; store.playChipClink()
            }
        }
    }
}
