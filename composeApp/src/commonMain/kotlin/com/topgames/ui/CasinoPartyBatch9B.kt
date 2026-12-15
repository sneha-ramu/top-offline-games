package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.math.pow
import kotlin.random.Random

// ═══════════════════════════════════════════════════════════════════════════════
// BATCH 9B — 4 FREE CASINO SECTOR HITS + 1 JINDOBLU 2P PARTY HIT
// Wired directly to the shared Free Virtual Chips balance (state.config.casinoChips)
// 1. TexasHoldemPokerEngine   ("TEXAS_HOLDEM")  — 2 Hole + 5 Community Cards vs AI
// 2. CasinoMinesGridEngine    ("CASINO_MINES")  — 5x5 Gem/Bomb Multiplier Cashout
// 3. LimboMultiplierEngine    ("LIMBO_MULT")    — Target Multiplier Roll
// 4. DragonTigerCasinoEngine  ("DRAGON_TIGER")  — Fast Crimson & Gold 1-Card Duel
// 5. PartyTugOfWarEngine      ("TUG_OF_WAR")    — 2P / vs AI Rope-Pull Arena
// ═══════════════════════════════════════════════════════════════════════════════

@Composable
private fun SharedChipBar(state: TopGamesUiState, store: TopGamesStore, bet: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF1F1B0E),
            border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.5f)),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("FREE CHIPS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VaultPalette.Gold)
                Text("£${state.config.casinoChips}", fontSize = 14.sp, fontWeight = FontWeight.Black, color = Color(0xFFFDE047))
            }
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF102A24),
            border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
            modifier = Modifier.clickable {
                if (state.config.totalScorePoints >= 100) {
                    store.convertPointsToChips(100, 500)
                } else {
                    store.claimFreeHouseChips(250)
                }
            }
        ) {
            Text(
                if (state.config.totalScorePoints >= 100) "100 pts → +£500" else "+£250 Free",
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFF34D399),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF1E293B),
            border = BorderStroke(1.dp, Color(0xFF334155))
        ) {
            Text(
                "BET £$bet",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp)
            )
        }
    }
}

private fun evalHoldemScore(cards: List<PlayingCard>): Pair<Int, String> {
    if (cards.isEmpty()) return 0 to "High Card"
    val ranks = cards.map { if (it.rank == 1) 14 else it.rank }.sortedDescending()
    val byRank = ranks.groupingBy { it }.eachCount()
    val bySuit = cards.groupingBy { it.suit }.eachCount()
    val isFlush = bySuit.values.any { it >= 5 }
    val uniq = ranks.distinct().sortedDescending()
    var straightHigh = 0
    for (i in 0..uniq.size - 5) {
        if (uniq[i] - uniq[i + 4] == 4) {
            straightHigh = uniq[i]
            break
        }
    }
    val groups = byRank.entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenByDescending { it.key })
    val topCount = groups.firstOrNull()?.value ?: 1
    val secondCount = groups.getOrNull(1)?.value ?: 0
    val kicker = groups.firstOrNull()?.key ?: 0
    return when {
        isFlush && straightHigh > 0 -> (8000 + straightHigh) to "Straight Flush"
        topCount == 4 -> (7000 + kicker) to "Four of a Kind"
        topCount == 3 && secondCount >= 2 -> (6000 + kicker) to "Full House"
        isFlush -> (5000 + ranks.first()) to "Flush"
        straightHigh > 0 -> (4000 + straightHigh) to "Straight"
        topCount == 3 -> (3000 + kicker) to "Three of a Kind"
        topCount == 2 && secondCount == 2 -> (2000 + kicker * 15 + groups[1].key) to "Two Pair"
        topCount == 2 -> (1000 + kicker) to "One Pair"
        else -> ranks.first() to "High Card"
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 1. TEXAS HOLD'EM POKER CLUB
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun TexasHoldemPokerEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val level = store.statsFor(game).currentLevel.coerceAtLeast(1)
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val targetWins = 2 + (level / 3)
    var wins by remember(level) { mutableStateOf(0) }
    var stage by remember(level) { mutableStateOf(0) }
    var deck by remember(level) { mutableStateOf<List<PlayingCard>>(fullShuffledDeck(level * 91 + 1)) }
    var playerHole by remember(level) { mutableStateOf<List<PlayingCard>>(deck.take(2)) }
    var botHole by remember(level) { mutableStateOf<List<PlayingCard>>(deck.drop(2).take(2)) }
    var board by remember(level) { mutableStateOf<List<PlayingCard>>(deck.drop(4).take(5)) }
    var pot by remember(level) { mutableStateOf(100) }
    var status by remember(level) { mutableStateOf("Pre-Flop • Check/Call or Raise to see the Flop!") }

    fun dealNewHand() {
        val d = fullShuffledDeck(Random.nextInt(1, 99999))
        deck = d
        playerHole = d.take(2)
        botHole = d.drop(2).take(2)
        board = d.drop(4).take(5)
        stage = 0
        pot = 100
        if (state.config.casinoChips >= 50) store.adjustCasinoChips(-50)
        status = "Fresh hand! Ante £50 in pot. Check/Call or Raise!"
        store.playTap()
    }

    val visibleBoard = when (stage) {
        0 -> emptyList()
        1 -> board.take(3)
        2 -> board.take(4)
        else -> board
    }

    fun advanceStreet(raiseAmt: Int) {
        if (stage >= 4) {
            dealNewHand()
            return
        }
        if (raiseAmt > 0 && state.config.casinoChips >= raiseAmt) {
            store.adjustCasinoChips(-raiseAmt)
            pot += raiseAmt * 2
        }
        stage++
        store.playTap()
        when (stage) {
            1 -> status = "The Flop is dealt! Pot: £$pot"
            2 -> status = "The Turn card lands! Pot: £$pot"
            3 -> status = "The River is out! Final bet before Showdown."
            4 -> {
                val pEval = evalHoldemScore(playerHole + board)
                val bEval = evalHoldemScore(botHole + board)
                if (pEval.first >= bEval.first) {
                    store.adjustCasinoChips(pot)
                    wins++
                    store.playChipClink()
                    status = "YOU WIN £$pot! ${pEval.second} beats ${bEval.second}"
                    if (wins >= targetWins) {
                        store.recordVaultWin(game, 200 + pot, "Hold'em Champion! Won $wins pots!")
                    }
                } else {
                    store.playError()
                    status = "Dealer wins (£$pot) with ${bEval.second} vs ${pEval.second}"
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SharedChipBar(state = state, store = store, bet = pot / 2)
        B5TierProgress(
            left = "Lv.$level • ${diff.tier.label} Hold'em",
            right = "Pots $wins / $targetWins",
            progress = (wins.toFloat() / targetWins).coerceIn(0.05f, 1f)
        )
        B5TurnPill(text = status, accent = VaultPalette.Gold)

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0A3A2A),
            border = BorderStroke(3.dp, Color(0xFF78350F)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("HOUSE PRO AI", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFF86EFAC))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        botHole.forEach { card ->
                            MiniCardChip(card = card.copy(faceUp = stage == 4), modifier = Modifier.size(54.dp, 76.dp))
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF06251B),
                        border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.6f))
                    ) {
                        Text(
                            "POT: £$pot • ${listOf("PRE-FLOP", "FLOP", "TURN", "RIVER", "SHOWDOWN")[stage]}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = VaultPalette.Gold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        for (i in 0 until 5) {
                            val c = visibleBoard.getOrNull(i)
                            if (c != null) {
                                MiniCardChip(card = c.copy(faceUp = true), modifier = Modifier.size(50.dp, 70.dp))
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF062C20),
                                    border = BorderStroke(1.dp, Color(0xFF15803D).copy(alpha = 0.4f)),
                                    modifier = Modifier.size(50.dp, 70.dp)
                                ) {}
                            }
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val liveRank = evalHoldemScore(playerHole + visibleBoard).second
                    Text("YOUR HAND • $liveRank", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color(0xFFFDE047))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        playerHole.forEach { card ->
                            MiniCardChip(card = card.copy(faceUp = true), selected = true, modifier = Modifier.size(64.dp, 90.dp))
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("FOLD", Icons.Rounded.Close, Modifier.weight(0.85f)) { dealNewHand() }
            B5PrimaryButton(if (stage >= 4) "NEXT" else "CHECK", Icons.Rounded.Check, Modifier.weight(1.1f)) { advanceStreet(0) }
            B5PrimaryButton("RAISE", Icons.Rounded.AddCircle, Modifier.weight(1.05f)) { advanceStreet(50) }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. CASINO MINES GRID (5x5 GEM MULTIPLIER)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun CasinoMinesGridEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val level = store.statsFor(game).currentLevel.coerceAtLeast(1)
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val mineCount = (3 + (level / 4)).coerceIn(3, 6)
    val bet = 50

    fun rollMines(seed: Int): Set<Int> {
        val rng = Random(seed)
        val set = mutableSetOf<Int>()
        while (set.size < mineCount) set.add(rng.nextInt(25))
        return set
    }

    var mines by remember(level) { mutableStateOf(rollMines(level * 401)) }
    var revealed by remember(level) { mutableStateOf<Set<Int>>(emptySet()) }
    var activeRound by remember(level) { mutableStateOf(true) }
    var busted by remember(level) { mutableStateOf(false) }
    var cashedCount by remember(level) { mutableStateOf(0) }
    var status by remember(level) { mutableStateOf("Tap tiles for emerald gems! Cash out before hitting a bomb.") }

    val mult = (1.0 + revealed.size * (0.28 + mineCount * 0.06)).let { (it * 100).toInt() / 100.0 }
    val currentWin = (bet * mult).toInt()

    fun startFresh() {
        if (state.config.casinoChips >= bet) store.adjustCasinoChips(-bet)
        mines = rollMines(Random.nextInt(1, 99999))
        revealed = emptySet()
        activeRound = true
        busted = false
        status = "Stake £$bet placed • $mineCount bombs hidden. Pick a tile!"
        store.playTap()
    }

    fun cashOut() {
        if (!activeRound || revealed.isEmpty()) return
        activeRound = false
        store.adjustCasinoChips(currentWin)
        store.playChipClink()
        cashedCount++
        status = "CASHED OUT £$currentWin (${mult}×)!"
        if (cashedCount >= 2 || mult >= 2.2) {
            store.recordVaultWin(game, currentWin, "Mines Cashout! Won £$currentWin at ${mult}×!")
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SharedChipBar(state = state, store = store, bet = bet)
        VaultStatBar(
            listOf(
                "MULT" to "${mult}×",
                "PAYOUT" to "£$currentWin",
                "BOMBS" to "$mineCount"
            )
        )
        B5TierProgress(
            left = "Lv.$level • ${diff.tier.label} Mines",
            right = "Cashout $cashedCount / 2",
            progress = (cashedCount / 2f).coerceIn(0.05f, 1f)
        )
        B5TurnPill(text = status, accent = if (busted) Color(0xFFEF4444) else Color(0xFF10B981))

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0B1325),
            border = BorderStroke(1.5.dp, Color(0xFF273659)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
            ) {
                for (r in 0 until 5) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (c in 0 until 5) {
                            val idx = r * 5 + c
                            val isRev = idx in revealed
                            val isMine = idx in mines
                            val showMine = isMine && (!activeRound || busted)
                            Surface(
                                onClick = {
                                    if (!activeRound || isRev) return@Surface
                                    if (isMine) {
                                        busted = true
                                        activeRound = false
                                        store.playError()
                                        status = "BOOM! Hit a bomb. Tap NEW BOARD to play again."
                                    } else {
                                        revealed = revealed + idx
                                        store.playGood(2)
                                        status = "Emerald Gem! Cashout: £${(bet * (1.0 + revealed.size * (0.28 + mineCount * 0.06))).toInt()}"
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = when {
                                    showMine -> Color(0xFF7F1D1D)
                                    isRev -> Color(0xFF065F46)
                                    else -> Color(0xFF1E293B)
                                },
                                border = BorderStroke(
                                    1.2.dp,
                                    when {
                                        showMine -> Color(0xFFEF4444)
                                        isRev -> Color(0xFF34D399)
                                        else -> Color(0xFF334155)
                                    }
                                ),
                                modifier = Modifier.weight(1f).aspectRatio(1f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        when {
                                            showMine -> "💣"
                                            isRev -> "💎"
                                            else -> "?"
                                        },
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (!isRev && !showMine) Color(0xFF64748B) else Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("NEW BOARD", Icons.Rounded.Refresh, Modifier.weight(1f)) { startFresh() }
            B5PrimaryButton(
                label = if (activeRound && revealed.isNotEmpty()) "CASH £$currentWin" else "PICK A TILE",
                icon = Icons.Rounded.Savings,
                modifier = Modifier.weight(1.4f)
            ) { cashOut() }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. LIMBO TARGET MULTIPLIER
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun LimboMultiplierEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val level = store.statsFor(game).currentLevel.coerceAtLeast(1)
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val bet = 50
    val targets = listOf(1.5, 2.0, 5.0, 10.0)
    var targetIdx by remember(level) { mutableStateOf(1) }
    var rolledMult by remember(level) { mutableStateOf(1.00) }
    var rolling by remember(level) { mutableStateOf(false) }
    var lastWon by remember(level) { mutableStateOf<Boolean?>(null) }
    var hits by remember(level) { mutableStateOf(0) }
    var status by remember(level) { mutableStateOf("Pick your target multiplier and tap ROLL LIMBO!") }

    val target = targets[targetIdx]

    LaunchedEffect(rolling) {
        if (!rolling) return@LaunchedEffect
        val u = Random.nextDouble().coerceIn(0.02, 0.99)
        val finalMult = ((0.98 / u).coerceIn(1.00, 35.0) * 100).toInt() / 100.0
        for (step in 1..14) {
            delay(32L)
            val frac = step / 14.0
            rolledMult = (((1.0 + (finalMult - 1.0) * frac.pow(1.4)) * 100).toInt() / 100.0)
        }
        rolledMult = finalMult
        rolling = false
        if (finalMult >= target) {
            val winAmt = (bet * target).toInt()
            store.adjustCasinoChips(winAmt)
            store.playChipClink()
            lastWon = true
            hits++
            status = "BOOM! Rolled ${finalMult}× ≥ ${target}× • Won £$winAmt!"
            if (hits >= 2) {
                store.recordVaultWin(game, winAmt, "Limbo Master! Hit ${finalMult}× for £$winAmt!")
            }
        } else {
            lastWon = false
            store.playError()
            status = "Landed at ${finalMult}× (needed ${target}×). Roll again!"
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SharedChipBar(state = state, store = store, bet = bet)
        B5TierProgress(
            left = "Lv.$level • ${diff.tier.label} Limbo",
            right = "Targets Hit $hits / 2",
            progress = (hits / 2f).coerceIn(0.05f, 1f)
        )
        B5TurnPill(text = status, accent = when (lastWon) { true -> Color(0xFF22C55E); false -> Color(0xFFEF4444); null -> Color(0xFFA855F7) })

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF100A24),
            border = BorderStroke(
                2.dp,
                when (lastWon) {
                    true -> Color(0xFF22C55E)
                    false -> Color(0xFFEF4444)
                    null -> Color(0xFFA855F7).copy(alpha = 0.6f)
                }
            ),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("LIVE RESULT", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color(0xFF94A3B8), letterSpacing = 1.4.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "${rolledMult}×",
                    fontSize = 62.sp,
                    fontWeight = FontWeight.Black,
                    color = when (lastWon) {
                        true -> Color(0xFF4ADE80)
                        false -> Color(0xFFF87171)
                        null -> Color(0xFFFDE047)
                    }
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "TARGET: ${target}×  •  WIN £${(bet * target).toInt()}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFE2E8F0)
                )
            }
        }

        B5ModePills(
            options = listOf("1.5×", "2.0×", "5.0×", "10.0×"),
            selected = targetIdx,
            onSelect = { if (!rolling) targetIdx = it }
        )

        B5PrimaryButton(
            label = if (rolling) "ROLLING..." else "ROLL LIMBO (£$bet)",
            icon = Icons.Rounded.RocketLaunch,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (!rolling) {
                if (state.config.casinoChips >= bet) store.adjustCasinoChips(-bet)
                lastWon = null
                rolling = true
                store.playTap()
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. DRAGON TIGER CASINO (1-CARD SHOWDOWN)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun DragonTigerCasinoEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val level = store.statsFor(game).currentLevel.coerceAtLeast(1)
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    val bet = 50
    var pick by remember(level) { mutableStateOf(0) }
    var dragonCard by remember(level) { mutableStateOf<PlayingCard?>(null) }
    var tigerCard by remember(level) { mutableStateOf<PlayingCard?>(null) }
    var wins by remember(level) { mutableStateOf(0) }
    var status by remember(level) { mutableStateOf("Pick DRAGON (×2), TIGER (×2), or TIE (×8) & Deal!") }

    fun cardPower(c: PlayingCard): Int = if (c.rank == 1) 14 else c.rank

    fun deal() {
        val d = fullShuffledDeck(Random.nextInt(1, 99999))
        val dc = d[0]
        val tc = d[1]
        dragonCard = dc
        tigerCard = tc
        if (state.config.casinoChips >= bet) store.adjustCasinoChips(-bet)
        val dp = cardPower(dc)
        val tp = cardPower(tc)
        val outcome = when {
            dp > tp -> 0
            tp > dp -> 2
            else -> 1
        }
        if (outcome == pick) {
            val mult = if (outcome == 1) 8 else 2
            val payout = bet * mult
            store.adjustCasinoChips(payout)
            store.playChipClink()
            wins++
            val name = listOf("DRAGON", "TIE", "TIGER")[outcome]
            status = "$name WINS! You won £$payout (${mult}×)!"
            if (wins >= 3) {
                store.recordVaultWin(game, payout + 100, "Dragon Tiger Champion! Won 3 duels!")
            }
        } else {
            store.playError()
            val name = listOf("DRAGON", "TIE", "TIGER")[outcome]
            status = "$name took the round. Pick again!"
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SharedChipBar(state = state, store = store, bet = bet)
        B5TierProgress(
            left = "Lv.$level • ${diff.tier.label} Showdown",
            right = "Duels Won $wins / 3",
            progress = (wins / 3f).coerceIn(0.05f, 1f)
        )
        B5TurnPill(text = status, accent = VaultPalette.Gold)

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF3F0D12),
            border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("🐉 DRAGON", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color(0xFFFCA5A5))
                    if (dragonCard != null) {
                        MiniCardChip(card = dragonCard!!.copy(faceUp = true), selected = pick == 0, modifier = Modifier.size(72.dp, 102.dp))
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF28080B),
                            border = BorderStroke(1.5.dp, VaultPalette.Gold.copy(alpha = 0.5f)),
                            modifier = Modifier.size(72.dp, 102.dp)
                        ) { Box(contentAlignment = Alignment.Center) { Text("?", fontSize = 26.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold) } }
                    }
                }

                Text("VS", fontSize = 22.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("🐯 TIGER", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color(0xFFFDE047))
                    if (tigerCard != null) {
                        MiniCardChip(card = tigerCard!!.copy(faceUp = true), selected = pick == 2, modifier = Modifier.size(72.dp, 102.dp))
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF28080B),
                            border = BorderStroke(1.5.dp, VaultPalette.Gold.copy(alpha = 0.5f)),
                            modifier = Modifier.size(72.dp, 102.dp)
                        ) { Box(contentAlignment = Alignment.Center) { Text("?", fontSize = 26.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold) } }
                    }
                }
            }
        }

        B5ModePills(
            options = listOf("DRAGON ×2", "TIE ×8", "TIGER ×2"),
            selected = pick,
            onSelect = { pick = it }
        )

        B5PrimaryButton("DEAL SHOWDOWN (£$bet)", Icons.Rounded.Casino, Modifier.fillMaxWidth()) { deal() }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 5. PARTY TUG OF WAR (2P / VS AI ROPE PULL)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun PartyTugOfWarEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val level = store.statsFor(game).currentLevel.coerceAtLeast(1)
    val diff = remember(level) { InfiniteLevelDifficulty.forLevel(level, gameNumber = game.number) }
    var modeIdx by remember(level) { mutableStateOf(0) }
    var ropePos by remember(level) { mutableStateOf(0f) }
    var p1Score by remember(level) { mutableStateOf(0) }
    var p2Score by remember(level) { mutableStateOf(0) }
    var roundOver by remember(level) { mutableStateOf(false) }
    var status by remember(level) { mutableStateOf("Tap PULL rapidly to yank the ribbon over your line!") }

    fun resetRound() {
        ropePos = 0f
        roundOver = false
        status = if (modeIdx == 0) "Mash BLUE PULL to overpower the AI!" else "2-Player Duel! Red (Top) vs Blue (Bottom)!"
    }

    LaunchedEffect(modeIdx, level, roundOver) {
        if (modeIdx != 0 || roundOver) return@LaunchedEffect
        val aiInterval = (240L - level * 14L).coerceAtLeast(105L)
        while (modeIdx == 0 && !roundOver) {
            delay(aiInterval)
            ropePos = (ropePos - 0.085f).coerceIn(-1f, 1f)
            if (ropePos <= -1f) {
                roundOver = true
                p2Score++
                store.playError()
                status = "AI pulled it across! Tap NEXT PULL to overpower it!"
            }
        }
    }

    fun pullP1() {
        if (roundOver) return
        ropePos = (ropePos + 0.11f).coerceIn(-1f, 1f)
        store.playTap()
        if (ropePos >= 1f) {
            roundOver = true
            p1Score++
            store.playGood(3)
            status = "BLUE WINS THE PULL! ($p1Score - $p2Score)"
            if (p1Score >= 2) {
                store.recordVaultWin(game, 180 + level * 20, "Tug of War Champion! Won $p1Score-$p2Score!")
            }
        }
    }

    fun pullP2() {
        if (roundOver || modeIdx == 0) return
        ropePos = (ropePos - 0.11f).coerceIn(-1f, 1f)
        store.playTap()
        if (ropePos <= -1f) {
            roundOver = true
            p2Score++
            store.playGood(3)
            status = "RED WINS THE PULL! ($p1Score - $p2Score)"
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        B5TierProgress(
            left = "Lv.$level • ${diff.tier.label} Tug of War",
            right = "Pulls Won $p1Score / 2",
            progress = (p1Score / 2f).coerceIn(0.05f, 1f)
        )
        B5ModePills(
            options = listOf("VS AI BOT", "2P PARTY DUEL"),
            selected = modeIdx,
            onSelect = { modeIdx = it; resetRound() }
        )
        B5TurnPill(text = status, accent = Color(0xFF38BDF8))

        if (modeIdx == 1) {
            Button(
                onClick = { pullP2() },
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                modifier = Modifier.fillMaxWidth().height(64.dp)
            ) {
                Text("RED PLAYER — TAP TO PULL UP!", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color.White)
            }
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF0F172A),
            border = BorderStroke(1.5.dp, Color(0xFF334155)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val topLine = size.height * 0.18f
                val botLine = size.height * 0.82f
                val knotY = cy + ropePos * (size.height * 0.32f)

                drawRect(Color(0xFFEF4444).copy(alpha = 0.14f), Offset.Zero, Size(size.width, topLine))
                drawRect(Color(0xFF38BDF8).copy(alpha = 0.14f), Offset(0f, botLine), Size(size.width, size.height - botLine))
                drawLine(Color(0xFFEF4444), Offset(24f, topLine), Offset(size.width - 24f, topLine), 4f)
                drawLine(Color(0xFF38BDF8), Offset(24f, botLine), Offset(size.width - 24f, botLine), 4f)
                drawLine(Color.White.copy(alpha = 0.2f), Offset(24f, cy), Offset(size.width - 24f, cy), 2f)

                drawLine(Color(0xFFD97706), Offset(cx, 16f), Offset(cx, size.height - 16f), 14f, StrokeCap.Round)
                drawLine(Color(0xFFFDE68A), Offset(cx, 16f), Offset(cx, size.height - 16f), 5f, StrokeCap.Round)

                drawRoundRect(
                    color = Color(0xFFFACC15),
                    topLeft = Offset(cx - 28f, knotY - 12f),
                    size = Size(56f, 24f),
                    cornerRadius = CornerRadius(12f, 12f)
                )
            }
        }

        if (roundOver) {
            B5PrimaryButton("NEXT PULL", Icons.Rounded.Refresh, Modifier.fillMaxWidth()) { resetRound() }
        } else {
            Button(
                onClick = { pullP1() },
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                modifier = Modifier.fillMaxWidth().height(64.dp)
            ) {
                Text("BLUE PLAYER — TAP TO PULL DOWN!", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color.White)
            }
        }
    }
}
