package com.topgames.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlin.random.Random

// =====================================================================================
// WORLD CARDS & CASINO CLASSICS (India, Vegas & Macau Top-Played — 100% Free Chips):
//   6. Teen Patti Classic     (India #1 Card Game — Trail/Pure Seq/Color/Pair, Blind/Seen/Show)
//   7. Indian Rummy 13-Card   (India Classic — Draw/Discard, Pure Sequence + Set, Declare)
//   8. Classic Craps Dice     (Vegas — Pass Line / Field / Any 7 + Bottom-Center 3D Dice)
//   9. Keno 80 Lucky Draw     (Casino — Pick 6 Numbers on 40-Spot Board, Draw 10 Balls)
//  10. Wheel of Dice Sic Bo   (Macau #1 — 3 Ivory 3D Dice, Small/Big/Triple x30)
// =====================================================================================

private val FELT_GREEN_GRAD = com.topgames.ui.SafeBrush.radialGradient(
    listOf(Color(0xFF145C3E), Color(0xFF0A3A26), Color(0xFF062417))
)

// =====================================================================================
// 6. TEEN PATTI CLASSIC (India #1 Card Game)
// =====================================================================================

private fun teenPattiRank(hand: List<PlayingCard>): Pair<Int, String> {
    val r = hand.map { if (it.rank == 1) 14 else it.rank }.sortedDescending()
    val flush = hand.map { it.suit }.distinct().size == 1
    val straight = (r[0] == r[1] + 1 && r[1] == r[2] + 1) || r == listOf(14, 3, 2)
    val base = r[0] * 256 + r[1] * 16 + r[2]
    return when {
        r[0] == r[1] && r[1] == r[2] -> (6_000_000 + base) to "TRAIL (TRIO)!"
        flush && straight -> (5_000_000 + base) to "PURE SEQUENCE!"
        straight -> (4_000_000 + base) to "SEQUENCE!"
        flush -> (3_000_000 + base) to "COLOR (FLUSH)!"
        r[0] == r[1] || r[1] == r[2] -> (2_000_000 + (if (r[0] == r[1]) r[0] else r[1]) * 100 + base) to "PAIR"
        else -> (1_000_000 + base) to "HIGH CARD"
    }
}

@Composable
fun TeenPattiClassicEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    val bankGoal = 1200 + activeLevel * 350
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var bankroll by remember(matchKey) { mutableStateOf(500) }
    var handNum by remember(matchKey) { mutableStateOf(1) }
    val deal = remember(matchKey, handNum) {
        val d = fullShuffledDeck(activeLevel * 83 + handNum * 37 + roundIdx * 11)
        Triple(d.take(3), d.subList(3, 6), d.subList(6, 9))
    }
    var seen by remember(matchKey, handNum) { mutableStateOf(false) }
    var revealed by remember(matchKey, handNum) { mutableStateOf(false) }
    var pot by remember(matchKey, handNum) { mutableStateOf(60) }
    var banner by remember(matchKey, handNum) { mutableStateOf("Tap SEE CARDS, raise CHAAL, or SHOW!") }
    var won by remember(matchKey) { mutableStateOf(false) }

    val pHand = deal.first
    val bot1 = deal.second
    val bot2 = deal.third

    fun doShow() {
        if (revealed || won) return
        seen = true
        revealed = true
        val (ps, pName) = teenPattiRank(pHand)
        val (b1s, b1Name) = teenPattiRank(bot1)
        val (b2s, b2Name) = teenPattiRank(bot2)
        if (ps >= b1s && ps >= b2s) {
            bankroll += pot
            banner = "YOU WIN +$pot! ($pName)"
            store.playGood(3)
            if (bankroll >= bankGoal && !won) {
                won = true
                store.recordVaultWin(game, bankroll, "Teen Patti Raja! Reached $bankGoal!")
            }
        } else {
            val winnerName = if (b1s >= b2s) "Bot 1 ($b1Name)" else "Bot 2 ($b2Name)"
            banner = "$winnerName wins pot — Tap Next Hand!"
            store.playError()
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Chips" to "$bankroll",
            "Pot" to "$pot",
            "Goal" to "$bankGoal"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Teen Patti",
            right = if (seen) teenPattiRank(pHand).second else "BLIND MODE",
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
                Modifier.fillMaxSize().background(FELT_GREEN_GRAD).padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 2 AI Opponents
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("BOT 1", fontSize = 10.sp, fontWeight = FontWeight.Black, color = VaultPalette.Coral)
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            bot1.forEach { MiniCardChip(card = it.copy(faceUp = revealed), modifier = Modifier.size(46.dp, 64.dp)) }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("BOT 2", fontSize = 10.sp, fontWeight = FontWeight.Black, color = VaultPalette.Sky)
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            bot2.forEach { MiniCardChip(card = it.copy(faceUp = revealed), modifier = Modifier.size(46.dp, 64.dp)) }
                        }
                    }
                }

                // Center Gold Pot Chip
                Surface(shape = CircleShape, color = VaultPalette.Gold.copy(alpha = 0.2f), border = BorderStroke(1.5.dp, VaultPalette.Gold)) {
                    Text("POT: $pot", fontSize = 15.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }

                // Your 3 Cards
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(if (seen) "YOUR HAND: ${teenPattiRank(pHand).second}" else "YOUR HAND (TAP SEE)", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pHand.forEach {
                            MiniCardChip(
                                card = it.copy(faceUp = seen),
                                selected = seen,
                                onClick = { if (!seen) { seen = true; store.playTap() } },
                                modifier = Modifier.size(74.dp, 104.dp)
                            )
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!revealed) {
                B5ToolButton("See", Icons.Rounded.Visibility, Modifier.weight(0.85f), enabled = !seen) {
                    seen = true; store.playTap()
                }
                B5ToolButton("Chaal +30", Icons.Rounded.AddCircle, Modifier.weight(1.1f)) {
                    if (bankroll < 30) bankroll += 250
                    bankroll -= 30; pot += 90
                    banner = "Chaal! Pot raised to $pot!"
                    store.playChipClink()
                }
                B5PrimaryButton("SHOW", Icons.Rounded.Style, Modifier.weight(0.95f)) { doShow() }
            } else {
                B5PrimaryButton("NEXT HAND", Icons.Rounded.Refresh, Modifier.weight(1.3f), enabled = !won) {
                    if (bankroll < 20) bankroll += 250
                    bankroll -= 20; handNum++
                    store.playTap()
                }
                B5ToolButton("+250", Icons.Rounded.Savings, Modifier.weight(0.75f)) { bankroll += 250; store.playChipClink() }
            }
        }
    }
}

// =====================================================================================
// 7. INDIAN RUMMY (7-Card Fast Meld — Pure Sequence + Set + Declare)
// =====================================================================================

private fun rummyIsValidWin(hand: List<PlayingCard>): Boolean {
    if (hand.size != 7) return false
    // Check if we can split 7 cards into a 3-card Pure Sequence + 4-card Set/Sequence (or 4-card Pure Seq + 3-card Set/Seq)
    fun isSeq(cards: List<PlayingCard>): Boolean {
        if (cards.map { it.suit }.distinct().size != 1) return false
        val r = cards.map { it.rank }.sorted()
        return r.zipWithNext().all { (a, b) -> b == a + 1 }
    }
    fun isSet(cards: List<PlayingCard>): Boolean =
        cards.map { it.rank }.distinct().size == 1 && cards.map { it.suit }.distinct().size == cards.size

    // Try all 3-card subsets for Pure Sequence
    for (i in 0 until 7) for (j in i + 1 until 7) for (k in j + 1 until 7) {
        val g1 = listOf(hand[i], hand[j], hand[k])
        val g2 = hand.filterIndexed { idx, _ -> idx != i && idx != j && idx != k }
        if ((isSeq(g1) && (isSeq(g2) || isSet(g2))) || (isSeq(g2) && (isSeq(g1) || isSet(g1)))) return true
    }
    return false
}

@Composable
fun IndianRummyEngine(game: VaultGame, store: TopGamesStore) {
    val state by store.state.collectAsState()
    val activeLevel = remember(game.id, state.gameSessionKey) {
        store.statsFor(game).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = game.number) }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    val initDeck = remember(matchKey) { fullShuffledDeck(activeLevel * 79 + roundIdx * 29 + 13) }
    var hand by remember(matchKey) { mutableStateOf(initDeck.take(7).sortedWith(compareBy({ it.suit.ordinal }, { it.rank }))) }
    var stock by remember(matchKey) { mutableStateOf(initDeck.drop(8)) }
    var discard by remember(matchKey) { mutableStateOf(initDeck[7]) }
    var mustDiscard by remember(matchKey) { mutableStateOf(false) }
    var turns by remember(matchKey) { mutableStateOf(0) }
    var won by remember(matchKey) { mutableStateOf(false) }

    val canDeclare = !mustDiscard && rummyIsValidWin(hand)

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Hand" to "${hand.size} cards",
            "Deck" to "${stock.size}",
            "Turns" to "$turns"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Indian Rummy",
            right = "Form 1 Pure Seq + 1 Set/Seq",
            progress = if (canDeclare) 1f else (turns / 12f).coerceIn(0.08f, 0.9f)
        )
        B5TurnPill(
            text = when {
                canDeclare -> "VALID MELD READY! Tap DECLARE to Win!"
                mustDiscard -> "Tap any card in your hand to DISCARD"
                else -> "Draw from Closed Deck or Open Discard Pile"
            },
            accent = if (canDeclare) VaultPalette.Emerald else VaultPalette.Gold
        )

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0A3A26),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold)
        ) {
            Column(
                Modifier.fillMaxSize().background(FELT_GREEN_GRAD).padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Draw Deck & Open Discard Pile
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MiniCardChip(
                            card = if (stock.isNotEmpty()) PlayingCard(1, CardSuit.SPADES, faceUp = false) else null,
                            hinted = !mustDiscard,
                            placeholder = "0",
                            onClick = {
                                if (!mustDiscard && stock.isNotEmpty() && !won) {
                                    hand = (hand + stock.first()).sortedWith(compareBy({ it.suit.ordinal }, { it.rank }))
                                    stock = stock.drop(1)
                                    mustDiscard = true
                                    store.playClack()
                                }
                            },
                            modifier = Modifier.size(72.dp, 98.dp)
                        )
                        Text("Closed Deck", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VaultPalette.Gold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MiniCardChip(
                            card = discard,
                            selected = !mustDiscard,
                            onClick = {
                                if (!mustDiscard && !won) {
                                    hand = (hand + discard).sortedWith(compareBy({ it.suit.ordinal }, { it.rank }))
                                    mustDiscard = true
                                    store.playClack()
                                }
                            },
                            modifier = Modifier.size(72.dp, 98.dp)
                        )
                        Text("Open Discard", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                // Player Hand (7 or 8 cards)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("YOUR RUMMY HAND (SORTED BY SUIT)", fontSize = 10.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold.copy(alpha = 0.85f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        hand.forEachIndexed { idx, card ->
                            MiniCardChip(
                                card = card,
                                hinted = mustDiscard,
                                onClick = {
                                    if (mustDiscard && !won) {
                                        discard = card
                                        hand = hand.filterIndexed { i, _ -> i != idx }
                                        mustDiscard = false
                                        turns++
                                        store.playWoodPieceThud()
                                    }
                                },
                                modifier = Modifier.weight(1f).height(82.dp)
                            )
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton("DECLARE RUMMY", Icons.Rounded.EmojiEvents, Modifier.weight(1.3f), enabled = canDeclare && !won) {
                won = true
                store.playGood(4)
                store.recordVaultWin(game, 380 + activeLevel * 35, "Pure Sequence & Meld Declared in $turns turns!")
            }
            B5ToolButton("New", Icons.Rounded.Refresh, Modifier.weight(0.75f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// 8. CLASSIC CRAPS DICE (Vegas — Bottom-Center 3D Ivory Dice)
// =====================================================================================

@Composable
fun ClassicCrapsDiceEngine(game: VaultGame, store: TopGamesStore) {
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
    var betType by remember(matchKey) { mutableStateOf(0) } // 0=PASS LINE, 1=FIELD, 2=ANY 7 (x4)
    var point by remember(matchKey) { mutableStateOf<Int?>(null) }
    var d1 by remember(matchKey) { mutableStateOf(4) }
    var d2 by remember(matchKey) { mutableStateOf(3) }
    var rollId by remember(matchKey) { mutableStateOf(0) }
    var banner by remember(matchKey) { mutableStateOf("Tap the 3D Dice below for Come-Out Roll!") }
    var won by remember(matchKey) { mutableStateOf(false) }

    fun rollCraps() {
        if (won) return
        if (bankroll < bet) { bankroll += 250; store.playChipClink(); banner = "+250 Free Chips!"; return }
        val rnd = Random(activeLevel * 73 + rollId * 29 + bankroll * 7 + 19)
        val a = rnd.nextInt(1, 7); val b = rnd.nextInt(1, 7)
        val sum = a + b
        d1 = a; d2 = b; rollId++
        store.playDiceRattle()

        when (betType) {
            1 -> { // FIELD: 2,3,4,9,10,11,12 win
                bankroll -= bet
                if (sum in setOf(2, 3, 4, 9, 10, 11, 12)) {
                    val mult = if (sum == 2 || sum == 12) 3 else 2
                    bankroll += bet * mult
                    banner = "Rolled $sum • FIELD WIN +${bet * mult}!"
                    store.playGood(2)
                } else {
                    banner = "Rolled $sum • Field misses — Roll again!"
                    store.playClack()
                }
            }
            2 -> { // ANY 7 x4
                bankroll -= bet
                if (sum == 7) {
                    bankroll += bet * 4
                    banner = "LUCKY SEVEN! WON +${bet * 4}!"
                    store.playGood(4)
                } else {
                    banner = "Rolled $sum • Need 7 — Roll again!"
                    store.playClack()
                }
            }
            else -> { // Authentic PASS LINE
                val curPt = point
                if (curPt == null) {
                    when (sum) {
                        7, 11 -> { bankroll += bet; banner = "NATURAL $sum! PASS LINE WINS +$bet!"; store.playGood(2) }
                        2, 3, 12 -> { bankroll -= bet; banner = "CRAPS ($sum)! Try next roll!"; store.playError() }
                        else -> { point = sum; banner = "POINT IS $sum! Roll $sum before 7!"; store.playTap() }
                    }
                } else {
                    when (sum) {
                        curPt -> { bankroll += bet; point = null; banner = "HIT POINT $curPt! WON +$bet!"; store.playGood(3) }
                        7 -> { bankroll -= bet; point = null; banner = "SEVEN OUT! New Come-Out Roll!"; store.playError() }
                        else -> { banner = "Rolled $sum — Keep rolling for Point $curPt!"; store.playClack() }
                    }
                }
            }
        }
        if (bankroll >= bankGoal && !won) {
            won = true
            store.recordVaultWin(game, bankroll, "Vegas Craps High Roller! Bankroll $bankroll!")
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Chips" to "$bankroll",
            "Point" to (point?.toString() ?: "OFF"),
            "Last" to "${d1 + d2}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Vegas Craps",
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
                Modifier.fillMaxSize().background(FELT_GREEN_GRAD).padding(14.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf(4, 5, 6, 8, 9, 10).forEach { p ->
                        val isPt = point == p
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isPt) VaultPalette.Gold else Color.Black.copy(alpha = 0.35f),
                            border = BorderStroke(1.5.dp, VaultPalette.Gold),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("$p", fontSize = 18.sp, fontWeight = FontWeight.Black, color = if (isPt) Color.Black else Color.White)
                            }
                        }
                    }
                }
                Text(
                    if (point == null) "COME-OUT ROLL • 7 or 11 Wins!" else "POINT $point ACTIVE • Roll $point before 7!",
                    fontSize = 12.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold
                )
            }
        }

        B5ModePills(listOf("PASS LINE", "FIELD ×2", "ANY 7 ×4"), betType) {
            betType = it; point = null; store.playTap()
        }

        // Bottom-Center 3D Ivory Dice Pod
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PhysicsLockedPremiumDie3D(d1, rollId, onRollRequest = { rollCraps() }, onImpactSound = { store.playWoodPieceThud() }, enabled = !won, dieSize = 58.dp)
            Spacer(Modifier.width(16.dp))
            PhysicsLockedPremiumDie3D(d2, rollId, onRollRequest = { rollCraps() }, onImpactSound = { store.playWoodPieceThud() }, enabled = !won, dieSize = 58.dp)
        }
    }
}

// =====================================================================================
// 9. KENO 80 LUCKY DRAW
// =====================================================================================

@Composable
fun Keno80DrawEngine(game: VaultGame, store: TopGamesStore) {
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
    var picks by remember(matchKey) { mutableStateOf(setOf(7, 14, 21, 28, 35, 40)) }
    var drawn by remember(matchKey) { mutableStateOf<Set<Int>>(emptySet()) }
    var banner by remember(matchKey) { mutableStateOf("Pick 6 lucky numbers & tap DRAW 10 BALLS!") }
    var won by remember(matchKey) { mutableStateOf(false) }

    fun drawBalls() {
        if (won || picks.isEmpty()) return
        if (bankroll < bet) { bankroll += 250; store.playChipClink(); banner = "+250 Free Chips!"; return }
        bankroll -= bet
        val balls = (1..40).shuffled(Random(activeLevel * 91 + bankroll * 17 + kotlin.random.Random.nextInt())).take(10).toSet()
        drawn = balls
        val hits = picks.count { it in balls }
        val mult = when (hits) { 6 -> 50; 5 -> 20; 4 -> 8; 3 -> 3; 2 -> 1; else -> 0 }
        if (mult > 0) {
            val payout = bet * mult
            bankroll += payout
            banner = "MATCHED $hits/6 BALLS • WON +$payout!"
            store.playGood(hits)
            if (bankroll >= bankGoal && !won) {
                won = true
                store.recordVaultWin(game, bankroll, "Keno Jackpot! Reached $bankGoal!")
            }
        } else {
            banner = "Matched $hits/6 — Draw again!"
            store.playClack()
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Chips" to "$bankroll",
            "Picked" to "${picks.size}/6",
            "Hits" to "${picks.count { it in drawn }}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Keno",
            right = "6/6 = ×50 Jackpot",
            progress = (bankroll.toFloat() / bankGoal).coerceIn(0.05f, 1f)
        )
        B5TurnPill(banner, VaultPalette.Gold)

        // 5x8 = 40-spot Keno Board
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF141B29),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold)
        ) {
            Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (r in 0 until 8) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (c in 0 until 5) {
                            val num = r * 5 + c + 1
                            val isPick = num in picks
                            val isDraw = num in drawn
                            val isHit = isPick && isDraw
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when {
                                            isHit -> VaultPalette.Emerald
                                            isPick -> VaultPalette.Gold
                                            isDraw -> Color(0xFF38BDF8).copy(alpha = 0.35f)
                                            else -> Color(0xFF1E293B)
                                        }
                                    )
                                    .clickable(enabled = !won) {
                                        picks = if (isPick) picks - num else if (picks.size < 6) picks + num else picks
                                        drawn = emptySet()
                                        store.playTap()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("$num", fontSize = 13.sp, fontWeight = FontWeight.Black, color = if (isPick || isHit) Color(0xFF0B0E14) else Color.White)
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5PrimaryButton("DRAW 10 BALLS", Icons.Rounded.Casino, Modifier.weight(1.3f), enabled = picks.size == 6 && !won) { drawBalls() }
            B5ToolButton("+250", Icons.Rounded.Savings, Modifier.weight(0.75f)) { bankroll += 250; store.playChipClink() }
        }
    }
}

// =====================================================================================
// 10. WHEEL OF DICE SIC BO (Asia & Macau #1 — 3 Ivory 3D Dice)
// =====================================================================================

@Composable
fun SicBoDiceEngine(game: VaultGame, store: TopGamesStore) {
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
    var betChoice by remember(matchKey) { mutableStateOf(0) } // 0=SMALL(4-10)x2, 1=BIG(11-17)x2, 2=ANY TRIPLE x30
    var d1 by remember(matchKey) { mutableStateOf(3) }
    var d2 by remember(matchKey) { mutableStateOf(5) }
    var d3 by remember(matchKey) { mutableStateOf(4) }
    var rollId by remember(matchKey) { mutableStateOf(0) }
    var banner by remember(matchKey) { mutableStateOf("Bet Small, Big, or Triple ×30 & Roll 3 Dice!") }
    var won by remember(matchKey) { mutableStateOf(false) }

    fun rollSicBo() {
        if (won) return
        if (bankroll < bet) { bankroll += 250; store.playChipClink(); banner = "+250 Free Chips!"; return }
        bankroll -= bet
        val rnd = Random(activeLevel * 67 + rollId * 31 + bankroll * 11 + 29)
        val a = rnd.nextInt(1, 7); val b = rnd.nextInt(1, 7); val c = rnd.nextInt(1, 7)
        d1 = a; d2 = b; d3 = c; rollId++
        store.playDiceRattle()
        val sum = a + b + c
        val triple = a == b && b == c
        val winMult = when (betChoice) {
            0 -> if (!triple && sum in 4..10) 2 else 0
            1 -> if (!triple && sum in 11..17) 2 else 0
            else -> if (triple) 30 else 0
        }
        if (winMult > 0) {
            val payout = bet * winMult
            bankroll += payout
            banner = "Total $sum ($a+$b+$c) • WON +$payout!"
            store.playGood(if (winMult >= 30) 4 else 2)
            if (bankroll >= bankGoal && !won) {
                won = true
                store.recordVaultWin(game, bankroll, "Macau Sic Bo Master! Bankroll $bankroll!")
            }
        } else {
            banner = "Total $sum ($a+$b+$c) • Roll again!"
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
            "Total" to "${d1 + d2 + d3}",
            "Goal" to "$bankGoal"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Sic Bo",
            right = "3 Ivory Dice • Free Chips",
            progress = (bankroll.toFloat() / bankGoal).coerceIn(0.05f, 1f)
        )
        B5TurnPill(banner, VaultPalette.Gold)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF450A1B),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold)
        ) {
            Column(
                Modifier.fillMaxSize().background(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF7F1D1D), Color(0xFF280713)))).padding(16.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("MACAU SIC BO TABLE", fontSize = 12.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("SMALL 4–10\n×2", "BIG 11–17\n×2", "TRIPLE\n×30").forEachIndexed { idx, lbl ->
                        val sel = betChoice == idx
                        Surface(
                            onClick = { betChoice = idx; store.playTap() },
                            shape = RoundedCornerShape(14.dp),
                            color = if (sel) VaultPalette.Gold else Color.Black.copy(alpha = 0.35f),
                            border = BorderStroke(2.dp, VaultPalette.Gold),
                            modifier = Modifier.weight(1f).height(84.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(lbl, fontSize = 13.sp, fontWeight = FontWeight.Black, color = if (sel) Color.Black else Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Bottom-Center 3 Ivory 3D Dice
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PhysicsLockedPremiumDie3D(d1, rollId, onRollRequest = { rollSicBo() }, onImpactSound = { store.playWoodPieceThud() }, enabled = !won, dieSize = 54.dp)
            Spacer(Modifier.width(12.dp))
            PhysicsLockedPremiumDie3D(d2, rollId, onRollRequest = { rollSicBo() }, onImpactSound = { store.playWoodPieceThud() }, enabled = !won, dieSize = 54.dp)
            Spacer(Modifier.width(12.dp))
            PhysicsLockedPremiumDie3D(d3, rollId, onRollRequest = { rollSicBo() }, onImpactSound = { store.playWoodPieceThud() }, enabled = !won, dieSize = 54.dp)
        }
    }
}
