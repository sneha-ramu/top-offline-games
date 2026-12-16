package com.topgames.ui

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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.random.Random

// =====================================================================================
// FREE CASINO & SPINNING LOUNGE EXPANSION (6 More Distinct 100% Free-Chip Games):
//   5. Vegas 5-Reel Mega Slots   (5x3 Video Slot Grid, 3 Paylines, Wilds & Free Spins)
//   6. Plinko Prize Drop         (8-Row Peg Pyramid, Bouncing Gold Balls & Multipliers)
//   7. Lucky Crash Rocket        (Aviator-Style Rising Multiplier — Cash Out Before Crash!)
//   8. Hi-Lo Card Streak         (Higher / Lower Card Ladder with Cash-Out Multiplier)
//   9. Royal Baccarat Table      (Player vs Banker vs Tie x8 with Authentic Natural 8/9)
//  10. Golden Scratch Cards      (3x3 Foil Scratch-to-Reveal Instant Win Jackpots)
// =====================================================================================

// =====================================================================================
// 5. VEGAS 5-REEL MEGA SLOTS (5x3 Grid + Wilds + Free Spins)
// =====================================================================================

private val MEGA_SYMS = listOf("7️⃣", "💎", "👑", "🔔", "🍒", "🍀", "⭐") // index 6 = WILD

@Composable
fun Vegas5ReelSlotsEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val bankGoal = 1400 + activeLevel * 400
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var bankroll by remember(matchKey) { mutableStateOf(600) }
    var freeSpins by remember(matchKey) { mutableStateOf(0) }
    val bet = 50
    // 3 rows x 5 cols = 15 symbols
    var grid by remember(matchKey) { mutableStateOf(List(15) { (it * 2) % MEGA_SYMS.size }) }
    var winRows by remember(matchKey) { mutableStateOf<Set<Int>>(emptySet()) }
    var spinning by remember(matchKey) { mutableStateOf(false) }
    var banner by remember(matchKey) { mutableStateOf("⭐ = WILD • 3+ 💎 = 3 Free Spins!") }
    var won by remember(matchKey) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun spin() {
        if (spinning || won) return
        val usingFree = freeSpins > 0
        if (!usingFree) {
            if (bankroll < bet) { bankroll += 250; store.playChipClink(); banner = "+250 Free Chips!"; return }
            bankroll -= bet
        } else {
            freeSpins--
        }
        spinning = true
        winRows = emptySet()
        banner = if (usingFree) "FREE SPIN rolling…" else "Spinning 5 reels…"
        store.playChipClink()
        scope.launch {
            val rnd = Random(activeLevel * 107 + bankroll * 13 + kotlin.random.Random.nextInt())
            repeat(10) {
                delay(50L)
                grid = List(15) { rnd.nextInt(MEGA_SYMS.size) }
                store.playTap()
            }
            val finalG = List(15) { rnd.nextInt(MEGA_SYMS.size) }
            grid = finalG
            spinning = false

            var totalWin = 0
            val hitRows = HashSet<Int>()
            for (r in 0 until 3) {
                val row = (0 until 5).map { c -> finalG[r * 5 + c] }
                val base = row.firstOrNull { it != 6 } ?: 0
                var streak = 0
                for (sym in row) {
                    if (sym == base || sym == 6) streak++ else break
                }
                if (streak >= 3) {
                    hitRows += r
                    totalWin += bet * when (streak) { 5 -> 15; 4 -> 5; else -> 2 }
                }
            }
            val scatters = finalG.count { it == 1 } // 💎
            if (scatters >= 3) {
                freeSpins += 3
                totalWin += bet * 2
            }
            winRows = hitRows
            if (totalWin > 0) {
                bankroll += totalWin
                banner = if (scatters >= 3) "BONUS! +3 FREE SPINS & +$totalWin!" else "MEGA LINE WIN +$totalWin!"
                store.playGood(hitRows.size.coerceAtLeast(1))
                if (bankroll >= bankGoal && !won) {
                    won = true
                    store.recordVaultWin(game, bankroll, "Vegas 5-Reel VIP Goal $bankGoal reached!")
                }
            } else {
                banner = "Spin again! 100% Free Virtual Chips."
                store.playClack()
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Chips" to "$bankroll",
            "Free Spins" to "$freeSpins",
            "Goal" to "$bankGoal"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} 5-Reel Slots",
            right = "Bet $bet • 3 Paylines",
            progress = (bankroll.toFloat() / bankGoal).coerceIn(0.05f, 1f)
        )
        B5TurnPill(banner, if (winRows.isNotEmpty()) VaultPalette.Emerald else VaultPalette.Gold)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF1E0829),
            shadowElevation = 15.dp,
            border = BorderStroke(2.4.dp, VaultPalette.Gold)
        ) {
            Column(
                Modifier.fillMaxSize().background(
                    com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF3B0E54), Color(0xFF14051D)))
                ).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
            ) {
                for (r in 0 until 3) {
                    val isWinRow = r in winRows
                    Row(
                        Modifier.fillMaxWidth().height(78.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isWinRow) VaultPalette.Gold.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.22f))
                            .border(if (isWinRow) 2.dp else 1.dp, if (isWinRow) VaultPalette.Gold else Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (c in 0 until 5) {
                            val sym = MEGA_SYMS[grid[r * 5 + c]]
                            Surface(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                shape = RoundedCornerShape(9.dp),
                                color = Color(0xFFFFFBF2),
                                border = BorderStroke(1.2.dp, VaultPalette.Gold.copy(alpha = 0.7f))
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(sym, fontSize = 26.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton(if (freeSpins > 0) "FREE SPIN ($freeSpins)" else "SPIN 5 REELS", Icons.Rounded.Casino, Modifier.weight(1.3f), enabled = !spinning && !won) {
                spin()
            }
            B5ToolButton("+250", Icons.Rounded.Savings, Modifier.weight(0.75f), enabled = !spinning) {
                bankroll += 250; store.playChipClink()
            }
        }
    }
}

// =====================================================================================
// 6. PLINKO PRIZE DROP
// =====================================================================================

private val PLINKO_MULTS = listOf(10f, 4f, 2f, 0.5f, 0.5f, 2f, 4f, 10f)

@Composable
fun PlinkoPrizeDropEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val bankGoal = 1200 + activeLevel * 350
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var bankroll by remember(matchKey) { mutableStateOf(500) }
    val bet = 50
    var ballX by remember(matchKey) { mutableStateOf(0.5f) }
    var ballY by remember(matchKey) { mutableStateOf(0.08f) }
    var dropping by remember(matchKey) { mutableStateOf(false) }
    var lastBucket by remember(matchKey) { mutableStateOf(-1) }
    var banner by remember(matchKey) { mutableStateOf("Drop the golden ball for up to ×10!") }
    var won by remember(matchKey) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun dropBall() {
        if (dropping || won) return
        if (bankroll < bet) { bankroll += 250; store.playChipClink(); banner = "+250 Free Chips!"; return }
        bankroll -= bet
        dropping = true
        lastBucket = -1
        ballX = 0.5f
        ballY = 0.08f
        store.playTap()
        scope.launch {
            val rnd = Random(activeLevel * 71 + bankroll * 17 + kotlin.random.Random.nextInt())
            var cx = 0.5f
            for (row in 1..8) {
                delay(110L)
                val dir = if (rnd.nextBoolean()) 1 else -1
                cx = (cx + dir * 0.052f).coerceIn(0.10f, 0.90f)
                ballX = cx
                ballY = 0.08f + row * 0.092f
                store.playChipClink()
            }
            val bucket = ((cx * PLINKO_MULTS.size).toInt()).coerceIn(0, PLINKO_MULTS.lastIndex)
            lastBucket = bucket
            val mult = PLINKO_MULTS[bucket]
            val payout = (bet * mult).toInt()
            bankroll += payout
            dropping = false
            banner = "Landed ×$mult • WON +$payout!"
            if (mult >= 2f) store.playGood(if (mult >= 10f) 4 else 1) else store.playClack()
            if (bankroll >= bankGoal && !won) {
                won = true
                store.recordVaultWin(game, bankroll, "Plinko Master! Bankroll reached $bankGoal!")
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Chips" to "$bankroll",
            "Drop" to "$bet",
            "Goal" to "$bankGoal"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Plinko",
            right = "Hit Corners for ×10!",
            progress = (bankroll.toFloat() / bankGoal).coerceIn(0.05f, 1f)
        )
        B5TurnPill(banner, VaultPalette.Gold)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0E172A),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold)
        ) {
            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Canvas(Modifier.fillMaxWidth().weight(1f)) {
                    // 8-row triangular peg pyramid
                    for (r in 1..8) {
                        val pegs = r + 2
                        val y = size.height * (0.08f + r * 0.105f)
                        val span = size.width * (0.22f + r * 0.085f)
                        val startX = (size.width - span) / 2f
                        val step = span / (pegs - 1)
                        for (p in 0 until pegs) {
                            drawCircle(Color.White.copy(alpha = 0.85f), 5.5f, Offset(startX + p * step, y))
                        }
                    }
                    // Golden Plinko Ball
                    val bp = Offset(ballX * size.width, ballY * size.height)
                    drawCircle(VaultPalette.Gold, 13f, bp)
                    drawCircle(Color.White.copy(alpha = 0.6f), 5f, Offset(bp.x - 3f, bp.y - 3f))
                }

                // Bottom Multiplier Buckets
                Row(Modifier.fillMaxWidth().height(36.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    PLINKO_MULTS.forEachIndexed { idx, m ->
                        val active = lastBucket == idx
                        val col = when {
                            m >= 10f -> Color(0xFFDC2626)
                            m >= 4f -> Color(0xFFF59E0B)
                            m >= 2f -> Color(0xFF10B981)
                            else -> Color(0xFF334155)
                        }
                        Surface(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) VaultPalette.Gold else col,
                            border = BorderStroke(if (active) 2.dp else 1.dp, Color.White.copy(alpha = 0.35f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("×${if (m == 0.5f) ".5" else m.toInt()}", fontSize = 10.sp, fontWeight = FontWeight.Black, color = if (active) Color.Black else Color.White, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton(if (dropping) "DROPPING…" else "DROP BALL ($bet)", Icons.Rounded.ArrowDownward, Modifier.weight(1.3f), enabled = !dropping && !won) {
                dropBall()
            }
            B5ToolButton("+250", Icons.Rounded.Savings, Modifier.weight(0.75f), enabled = !dropping) {
                bankroll += 250; store.playChipClink()
            }
        }
    }
}

// =====================================================================================
// 7. LUCKY CRASH ROCKET (Aviator-Style Multiplier)
// =====================================================================================

@Composable
fun LuckyCrashRocketEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val bankGoal = 1300 + activeLevel * 400
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var bankroll by remember(matchKey) { mutableStateOf(500) }
    val bet = 50
    var flying by remember(matchKey) { mutableStateOf(false) }
    var mult by remember(matchKey) { mutableStateOf(1.00f) }
    var crashPoint by remember(matchKey) { mutableStateOf(2.50f) }
    var banner by remember(matchKey) { mutableStateOf("Launch Rocket & CASH OUT before crash!") }
    var won by remember(matchKey) { mutableStateOf(false) }

    LaunchedEffect(matchKey, flying, won) {
        if (!flying || won) return@LaunchedEffect
        while (flying && !won) {
            delay(40L)
            mult += 0.04f + mult * 0.015f
            if (mult >= crashPoint) {
                flying = false
                banner = "CRASHED at ${((crashPoint * 100).toInt() / 100.0)}×! Launch again!"
                store.playError()
            }
        }
    }

    fun launchOrCashOut() {
        if (won) return
        if (!flying) {
            if (bankroll < bet) { bankroll += 250; store.playChipClink(); banner = "+250 Free Chips!"; return }
            bankroll -= bet
            val rnd = Random(activeLevel * 83 + bankroll * 19 + kotlin.random.Random.nextInt())
            crashPoint = (1.25f + rnd.nextFloat() * 4.5f)
            mult = 1.00f
            flying = true
            banner = "Climbing… Tap CASH OUT anytime!"
            store.playTap()
        } else {
            flying = false
            val payout = (bet * mult).toInt()
            bankroll += payout
            banner = "CASHED OUT at ${((mult * 100).toInt() / 100.0)}× • +$payout!"
            store.playGood(2)
            if (bankroll >= bankGoal && !won) {
                won = true
                store.recordVaultWin(game, bankroll, "Rocket Ace! Reached $bankGoal!")
            }
        }
    }

    val multText = "${(mult * 100).toInt() / 100}.${((mult * 100).toInt() % 100).toString().padStart(2, '0')}×"

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Chips" to "$bankroll",
            "Bet" to "$bet",
            "Cashout" to "${(bet * mult).toInt()}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Crash Rocket",
            right = "Goal $bankGoal",
            progress = (bankroll.toFloat() / bankGoal).coerceIn(0.05f, 1f)
        )
        B5TurnPill(banner, if (flying) VaultPalette.Emerald else VaultPalette.Gold)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0A0F1E),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold)
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(18.dp)) {
                    val prog = ((mult - 1f) / 4f).coerceIn(0.05f, 0.95f)
                    val endX = size.width * prog
                    val endY = size.height * (1f - prog * 0.82f)
                    val curve = Path().apply {
                        moveTo(0f, size.height)
                        quadraticTo(endX * 0.5f, size.height, endX, endY)
                    }
                    drawPath(curve, color = if (flying) VaultPalette.Emerald else VaultPalette.Gold, style = Stroke(6f, cap = StrokeCap.Round))
                    drawCircle(if (flying) Color(0xFF38BDF8) else Color(0xFFEF4444), 14f, Offset(endX, endY))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(multText, fontSize = 52.sp, fontWeight = FontWeight.Black, color = if (flying) VaultPalette.Emerald else VaultPalette.Gold)
                    Text(if (flying) "LIVE MULTIPLIER" else "READY TO LAUNCH", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.7f))
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton(if (flying) "CASH OUT ${(bet * mult).toInt()}" else "LAUNCH ($bet)", Icons.Rounded.RocketLaunch, Modifier.weight(1.35f), enabled = !won) {
                launchOrCashOut()
            }
            B5ToolButton("+250", Icons.Rounded.Savings, Modifier.weight(0.7f), enabled = !flying) {
                bankroll += 250; store.playChipClink()
            }
        }
    }
}

// =====================================================================================
// 8. HI-LO CARD STREAK
// =====================================================================================

@Composable
fun HiLoCardStreakEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val bankGoal = 1100 + activeLevel * 350
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var bankroll by remember(matchKey) { mutableStateOf(500) }
    val bet = 50
    var deck by remember(matchKey) { mutableStateOf(fullShuffledDeck(activeLevel * 53 + roundIdx * 23 + 77)) }
    var cardIdx by remember(matchKey) { mutableStateOf(0) }
    var streak by remember(matchKey) { mutableStateOf(0) }
    var banner by remember(matchKey) { mutableStateOf("Will the next card be HIGHER or LOWER?") }
    var won by remember(matchKey) { mutableStateOf(false) }

    val currentCard = deck[cardIdx % deck.size]
    val mults = listOf(1f, 1.5f, 2.5f, 4f, 7f, 12f)
    val curMult = mults[streak.coerceAtMost(mults.lastIndex)]
    val pot = (bet * curMult).toInt()

    fun guess(higher: Boolean) {
        if (won) return
        if (streak == 0) {
            if (bankroll < bet) { bankroll += 250; store.playChipClink(); banner = "+250 Free Chips!"; return }
            bankroll -= bet
        }
        val nextIdx = (cardIdx + 1) % deck.size
        val nextCard = deck[nextIdx]
        val curVal = if (currentCard.rank == 1) 14 else currentCard.rank
        val nxtVal = if (nextCard.rank == 1) 14 else nextCard.rank
        cardIdx = nextIdx
        val correct = if (higher) nxtVal >= curVal else nxtVal <= curVal
        if (correct) {
            streak++
            banner = "CORRECT! Streak $streak • Pot ${(bet * mults[streak.coerceAtMost(mults.lastIndex)]).toInt()}"
            store.playGood(streak)
        } else {
            streak = 0
            banner = "Missed! It was ${nextCard.label}${nextCard.suit.symbol}. Guess again!"
            store.playError()
        }
    }

    fun cashOut() {
        if (streak <= 0 || won) return
        bankroll += pot
        banner = "COLLECTED +$pot! Start next streak!"
        streak = 0
        store.playChipClink()
        if (bankroll >= bankGoal && !won) {
            won = true
            store.recordVaultWin(game, bankroll, "Hi-Lo Master! Bankroll $bankroll!")
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Chips" to "$bankroll",
            "Streak" to "$streak",
            "Pot" to "$pot"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Hi-Lo",
            right = "Goal $bankGoal",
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
                Modifier.fillMaxSize().background(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF145C3E), Color(0xFF062417)))).padding(16.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MiniCardChip(
                    card = currentCard,
                    selected = true,
                    modifier = Modifier.size(width = 112.dp, height = 158.dp)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    B5PrimaryButton("HIGHER ▲", Icons.Rounded.ArrowUpward, Modifier.weight(1f), enabled = !won) { guess(true) }
                    B5PrimaryButton("LOWER ▼", Icons.Rounded.ArrowDownward, Modifier.weight(1f), enabled = !won) { guess(false) }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Collect $pot", Icons.Rounded.Savings, Modifier.weight(1.2f), active = streak > 0, enabled = streak > 0 && !won) { cashOut() }
            B5ToolButton("+250", Icons.Rounded.AddCircle, Modifier.weight(0.8f)) { bankroll += 250; store.playChipClink() }
        }
    }
}

// =====================================================================================
// 9. ROYAL BACCARAT TABLE
// =====================================================================================

private fun baccPoints(cards: List<PlayingCard>): Int = cards.sumOf { if (it.rank >= 10) 0 else it.rank } % 10

@Composable
fun RoyalBaccaratEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val bankGoal = 1200 + activeLevel * 350
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var bankroll by remember(matchKey) { mutableStateOf(500) }
    val bet = 50
    var side by remember(matchKey) { mutableStateOf(0) } // 0=PLAYER x2, 1=BANKER x2, 2=TIE x8
    var playerCards by remember(matchKey) { mutableStateOf(listOf(PlayingCard(9, CardSuit.HEARTS), PlayingCard(12, CardSuit.SPADES))) }
    var bankerCards by remember(matchKey) { mutableStateOf(listOf(PlayingCard(7, CardSuit.DIAMONDS), PlayingCard(1, CardSuit.CLUBS))) }
    var banner by remember(matchKey) { mutableStateOf("Bet Player, Banker, or Tie (×8) & DEAL!") }
    var won by remember(matchKey) { mutableStateOf(false) }

    fun deal() {
        if (won) return
        if (bankroll < bet) { bankroll += 250; store.playChipClink(); banner = "+250 Free Chips!"; return }
        bankroll -= bet
        val d = fullShuffledDeck(activeLevel * 89 + bankroll * 13 + kotlin.random.Random.nextInt())
        val p = d.take(2).toMutableList()
        val b = d.subList(2, 4).toMutableList()
        var pPts = baccPoints(p)
        var bPts = baccPoints(b)
        if (pPts < 8 && bPts < 8) {
            if (pPts <= 5) p += d[4]
            if (bPts <= 5) b += d[5]
            pPts = baccPoints(p); bPts = baccPoints(b)
        }
        playerCards = p; bankerCards = b
        val winnerSide = when { pPts > bPts -> 0; bPts > pPts -> 1; else -> 2 }
        if (winnerSide == side) {
            val mult = if (side == 2) 8 else 2
            val payout = bet * mult
            bankroll += payout
            banner = "Player $pPts vs Banker $bPts • WON +$payout!"
            store.playGood(if (side == 2) 4 else 1)
            if (bankroll >= bankGoal && !won) {
                won = true
                store.recordVaultWin(game, bankroll, "Baccarat VIP! Reached $bankGoal!")
            }
        } else {
            banner = "Player $pPts vs Banker $bPts • Try next hand!"
            store.playClack()
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Chips" to "$bankroll",
            "Player" to "${baccPoints(playerCards)}",
            "Banker" to "${baccPoints(bankerCards)}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Baccarat",
            right = "Goal $bankGoal",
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
                Modifier.fillMaxSize().background(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF145C3E), Color(0xFF062417)))).padding(14.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("BANKER (${baccPoints(bankerCards)})", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = VaultPalette.Coral)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    bankerCards.forEach { MiniCardChip(card = it, modifier = Modifier.size(width = 68.dp, height = 94.dp)) }
                }
                Text("PLAYER (${baccPoints(playerCards)})", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = VaultPalette.Sky)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    playerCards.forEach { MiniCardChip(card = it, modifier = Modifier.size(width = 68.dp, height = 94.dp)) }
                }
            }
        }

        B5ModePills(listOf("PLAYER ×2", "BANKER ×2", "TIE ×8"), side) {
            side = it; store.playTap()
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton("DEAL HAND ($bet)", Icons.Rounded.Style, Modifier.weight(1.3f), enabled = !won) { deal() }
            B5ToolButton("+250", Icons.Rounded.Savings, Modifier.weight(0.75f)) { bankroll += 250; store.playChipClink() }
        }
    }
}

// =====================================================================================
// 10. GOLDEN SCRATCH CARDS (3x3 Instant-Win Foil)
// =====================================================================================

private val SCRATCH_SYMS = listOf("💎", "👑", "7️⃣", "🍀", "⭐", "🔔")

@Composable
fun GoldenScratchCardsEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val bankGoal = 1100 + activeLevel * 350
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var bankroll by remember(matchKey) { mutableStateOf(500) }
    val cardCost = 50
    var ticketNum by remember(matchKey) { mutableStateOf(1) }
    var symbols by remember(matchKey, ticketNum) {
        val rnd = Random(activeLevel * 97 + ticketNum * 41 + roundIdx * 13)
        mutableStateOf(List(9) { SCRATCH_SYMS[rnd.nextInt(SCRATCH_SYMS.size)] })
    }
    var scratched by remember(matchKey, ticketNum) { mutableStateOf(List(9) { false }) }
    var ticketDone by remember(matchKey, ticketNum) { mutableStateOf(false) }
    var banner by remember(matchKey) { mutableStateOf("Tap golden foil tiles! Match 3 symbols to win!") }
    var won by remember(matchKey) { mutableStateOf(false) }

    fun evaluateIfDone(nextScratched: List<Boolean>) {
        if (nextScratched.all { it } && !ticketDone) {
            ticketDone = true
            val counts = symbols.groupingBy { it }.eachCount()
            val best = counts.maxByOrNull { it.value }
            if (best != null && best.value >= 3) {
                val mult = when (best.value) { 5 -> 15; 4 -> 6; else -> 3 }
                val payout = cardCost * mult
                bankroll += payout
                banner = "MATCHED ${best.value}× ${best.key} • WON +$payout!"
                store.playGood(2)
                if (bankroll >= bankGoal && !won) {
                    won = true
                    store.recordVaultWin(game, bankroll, "Golden Scratch Winner! Bankroll $bankroll!")
                }
            } else {
                banner = "No 3-match — Tap New Card!"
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
            "Chips" to "$bankroll",
            "Ticket" to "#$ticketNum",
            "Goal" to "$bankGoal"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Scratch Card",
            right = "Match 3 Identical Symbols",
            progress = (bankroll.toFloat() / bankGoal).coerceIn(0.05f, 1f)
        )
        B5TurnPill(banner, VaultPalette.Gold)

        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF280713),
            shadowElevation = 15.dp,
            border = BorderStroke(2.4.dp, VaultPalette.Gold)
        ) {
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0 until 3) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in 0 until 3) {
                            val idx = r * 3 + c
                            val revealed = scratched[idx]
                            Surface(
                                onClick = {
                                    if (!revealed && !won) {
                                        val next = scratched.mapIndexed { i, v -> if (i == idx) true else v }
                                        scratched = next
                                        store.playChipClink()
                                        evaluateIfDone(next)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (revealed) Color(0xFFFFFBF2) else VaultPalette.Gold,
                                border = BorderStroke(2.dp, if (revealed) VaultPalette.Gold else Color(0xFFFEF08A)),
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (revealed) {
                                        Text(symbols[idx], fontSize = 38.sp)
                                    } else {
                                        Icon(Icons.Rounded.AutoAwesome, null, tint = Color(0xFF78350F), modifier = Modifier.size(30.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Scratch All", Icons.Rounded.AutoFixHigh, Modifier.weight(1f), enabled = !ticketDone && !won) {
                val all = List(9) { true }
                scratched = all
                store.playChipClink()
                evaluateIfDone(all)
            }
            B5PrimaryButton("New Card ($cardCost)", Icons.Rounded.ConfirmationNumber, Modifier.weight(1.2f), enabled = !won) {
                if (bankroll < cardCost) bankroll += 250
                bankroll -= cardCost
                ticketNum++
                banner = "Fresh Golden Ticket #$ticketNum — Scratch to win!"
                store.playTap()
            }
        }
    }
}
