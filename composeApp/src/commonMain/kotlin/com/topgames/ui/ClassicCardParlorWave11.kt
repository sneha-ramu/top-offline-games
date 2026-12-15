package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlin.random.Random

// ═══════════════════════════════════════════════════════════════════════════════
// CLASSIC CARD PARLOR WAVE 11 — LUXURY TABLETOP FELT & WALNUT CARD HITS
// Uses upgraded MiniCardChip (playable lift + unplayable dim) & silky card foley!
// 1. GinRummyClassicEngine   ("GIN_RUMMY")       — 10-Card Draw/Discard, Deadwood & Gin!
// 2. ClassicSpades4PEngine   ("CLASSIC_SPADES")  — 4P Bid & Spades-Trump Trick-Taking
// 3. HeartsMoonshotEngine    ("HEARTS_MOONSHOT") — 4P Avoid Hearts & Queen of Spades
// 4. CrazyEightsParlorEngine ("CRAZY_EIGHTS")    — Classic Suit Shedding + Wild 8 Picker
// 5. TileRummyEngine         ("TILE_RUMMY")      — Plays like Rummikub (Walnut Rack & Melds)
// ═══════════════════════════════════════════════════════════════════════════════

private fun cardDeadwoodValue(c: PlayingCard): Int = c.rank.coerceAtMost(10)

private fun computeGinDeadwood(hand: List<PlayingCard>): Pair<Int, Int> {
    val used = mutableSetOf<Int>()
    var melds = 0
    // Detect 3-of-a-kind / 4-of-a-kind Sets
    val byRank = hand.withIndex().groupBy { it.value.rank }
    byRank.values.filter { it.size >= 3 }.forEach { grp ->
        melds++
        grp.forEach { used += it.index }
    }
    // Detect 3+ same-suit Runs among remaining cards
    val bySuit = hand.withIndex().filter { it.index !in used }.groupBy { it.value.suit }
    bySuit.values.forEach { list ->
        val sorted = list.sortedBy { it.value.rank }
        var i = 0
        while (i < sorted.size) {
            var j = i + 1
            while (j < sorted.size && sorted[j].value.rank == sorted[j - 1].value.rank + 1) j++
            if (j - i >= 3) {
                melds++
                for (k in i until j) used += sorted[k].index
            }
            i = j
        }
    }
    val deadwood = hand.withIndex().filter { it.index !in used }.sumOf { cardDeadwoodValue(it.value) }
    return deadwood to melds
}

// ─────────────────────────────────────────────────────────────────────────────
// 1. GIN RUMMY CLASSIC
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun GinRummyClassicEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val knockLimit = (12 - (level / 3)).coerceIn(6, 12)

    var deck by remember(sessionKey) { mutableStateOf<List<PlayingCard>>(fullShuffledDeck(level * 101 + 7)) }
    var hand by remember(sessionKey) { mutableStateOf<List<PlayingCard>>(deck.take(10).sortedWith(compareBy({ it.suit.ordinal }, { it.rank }))) }
    var discardPile by remember(sessionKey) { mutableStateOf<List<PlayingCard>>(listOf(deck[10])) }
    var drawCursor by remember(sessionKey) { mutableStateOf(11) }
    var phase by remember(sessionKey) { mutableStateOf(0) } // 0 = Draw, 1 = Discard
    var turns by remember(sessionKey) { mutableStateOf(0) }
    var status by remember(sessionKey) { mutableStateOf("Draw from Stock or Discard, then tap a card to discard!") }
    var won by remember(sessionKey) { mutableStateOf(false) }

    val (deadwood, melds) = remember(hand) { computeGinDeadwood(hand) }

    fun drawCard(fromDiscard: Boolean) {
        if (won || phase != 0) return
        val picked = if (fromDiscard && discardPile.isNotEmpty()) {
            val top = discardPile.last()
            discardPile = discardPile.dropLast(1)
            top
        } else {
            if (drawCursor >= deck.size) {
                deck = fullShuffledDeck(level * 101 + turns + 33)
                drawCursor = 0
            }
            deck[drawCursor++]
        }
        hand = (hand + picked).sortedWith(compareBy({ it.suit.ordinal }, { it.rank }))
        phase = 1
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        store.playCardSnap()
        status = "Tap any high deadwood card in your hand to discard."
    }

    fun discardCard(card: PlayingCard) {
        if (won || phase != 1) return
        hand = hand.toMutableList().apply { remove(card) }
        discardPile = discardPile + card
        phase = 0
        turns++
        store.playCardSnap()
        val (dw, m) = computeGinDeadwood(hand)
        status = if (dw <= knockLimit) "KNOCK READY! Deadwood $dw (≤ $knockLimit) — Tap KNOCK / GIN!" else "Deadwood: $dw pts • $m Melds. Draw next card."
    }

    fun knockOrGin() {
        if (won || deadwood > knockLimit) return
        won = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        store.playGood(5)
        val bonus = if (deadwood == 0) 350 else 220 + (knockLimit - deadwood) * 20
        val label = if (deadwood == 0) "GIN!! Zero Deadwood!" else "KNOCK WIN! Deadwood $deadwood!"
        store.recordVaultWin(game, bonus, "$label • Gin Rummy Lv.$level Cleared!")
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "DEADWOOD" to "$deadwood pts",
                "MELDS" to "$melds",
                "KNOCK AT" to "≤ $knockLimit"
            )
        )
        B5TurnPill(text = status, accent = if (deadwood <= knockLimit) Color(0xFF22C55E) else VaultPalette.Gold)

        // Luxury Emerald Club Felt Table
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0A3A28),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF0D4A33), Color(0xFF082E20))))
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Opponent Fan
                Row(horizontalArrangement = Arrangement.spacedBy((-14).dp)) {
                    repeat(7) {
                        MiniCardChip(card = PlayingCard(1, CardSuit.SPADES, faceUp = false), modifier = Modifier.size(44.dp, 62.dp))
                    }
                }

                // Stock & Discard Piles
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MiniCardChip(
                            card = PlayingCard(1, CardSuit.HEARTS, faceUp = false),
                            selected = phase == 0,
                            playable = phase == 0,
                            onClick = { drawCard(false) },
                            modifier = Modifier.size(66.dp, 94.dp)
                        )
                        Text("STOCK", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFF86EFAC))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MiniCardChip(
                            card = discardPile.lastOrNull()?.copy(faceUp = true),
                            selected = phase == 0,
                            playable = phase == 0 && discardPile.isNotEmpty(),
                            onClick = { drawCard(true) },
                            modifier = Modifier.size(66.dp, 94.dp)
                        )
                        Text("DISCARD", fontSize = 10.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                    }
                }

                // Your 10-Card Scrollable Fan (Auto-Sorted by Suit & Rank)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (phase == 0) "TAP STOCK OR DISCARD TO DRAW" else "TAP A CARD TO DISCARD",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFFFDE047)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        hand.forEach { card ->
                            MiniCardChip(
                                card = card.copy(faceUp = true),
                                playable = phase == 1,
                                onClick = { discardCard(card) },
                                modifier = Modifier.size(54.dp, 78.dp)
                            )
                        }
                    }
                }
            }
        }

        B5PrimaryButton(
            label = if (deadwood == 0) "DECLARE GIN!!" else "KNOCK (DEADWOOD $deadwood ≤ $knockLimit)",
            icon = Icons.Rounded.EmojiEvents,
            modifier = Modifier.fillMaxWidth(),
            enabled = deadwood <= knockLimit && !won
        ) { knockOrGin() }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. CLASSIC SPADES 4P (PARTNERSHIP TRICK-TAKING)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun ClassicSpades4PEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val bidTarget = (4 + (level / 4)).coerceIn(4, 6)

    val initialDeck = remember(sessionKey) { fullShuffledDeck(level * 173 + 5) }
    var hand by remember(sessionKey) { mutableStateOf<List<PlayingCard>>(initialDeck.take(8).sortedWith(compareBy({ it.suit.ordinal }, { it.rank }))) }
    var trick by remember(sessionKey) { mutableStateOf<List<Pair<String, PlayingCard>>>(emptyList()) }
    var tricksWon by remember(sessionKey) { mutableStateOf(0) }
    var botTricks by remember(sessionKey) { mutableStateOf(0) }
    var spadesBroken by remember(sessionKey) { mutableStateOf(false) }
    var status by remember(sessionKey) { mutableStateOf("Bid $bidTarget tricks! Spades ♠ are Trump. Play a lifted card!") }
    var finished by remember(sessionKey) { mutableStateOf(false) }

    fun power(c: PlayingCard, leadSuit: CardSuit): Int {
        val r = if (c.rank == 1) 14 else c.rank
        return when {
            c.suit == CardSuit.SPADES -> 100 + r
            c.suit == leadSuit -> 50 + r
            else -> r
        }
    }

    fun playSpadesCard(card: PlayingCard) {
        if (finished) return
        hand = hand.toMutableList().apply { remove(card) }
        if (card.suit == CardSuit.SPADES) spadesBroken = true
        val rng = Random(level * 37 + hand.size * 13)
        val pool = fullShuffledDeck(level * 19 + hand.size * 7)
        val west = pool[0]
        val north = pool[1]
        val east = pool[2]
        val round = listOf("You" to card, "West" to west, "Partner" to north, "East" to east)
        trick = round
        val winner = round.maxByOrNull { power(it.second, card.suit) }!!.first
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        store.playCardSnap()
        if (winner == "You" || winner == "Partner") {
            tricksWon++
            status = "$winner won the trick! Team: $tricksWon / $bidTarget"
            store.playGood(2)
        } else {
            botTricks++
            status = "$winner took the trick. Team: $tricksWon / $bidTarget"
        }

        if (hand.isEmpty() || tricksWon >= bidTarget) {
            if (tricksWon >= bidTarget && !finished) {
                finished = true
                store.recordVaultWin(game, 250 + tricksWon * 40, "Spades Bid Made! Won $tricksWon/$bidTarget tricks!")
            } else if (hand.isEmpty() && !finished) {
                finished = true
                store.playError()
                store.recordVaultLoss(game, "Set on Bid!", "Won $tricksWon / $bidTarget tricks. Save high ♠ Spades!")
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
                "YOUR TEAM" to "$tricksWon / $bidTarget",
                "RIVALS" to "$botTricks",
                "TRUMP" to "♠ SPADES"
            )
        )
        B5TurnPill(text = status, accent = Color(0xFF38BDF8))

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0B2E26),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("NORTH (PARTNER)", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFF86EFAC))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (trick.isEmpty()) {
                        Text("Lead any lifted card to start Trick 1", fontSize = 12.sp, color = Color(0xFF94A3B8))
                    } else {
                        trick.forEach { (who, c) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(who, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBD5E1))
                                MiniCardChip(card = c.copy(faceUp = true), modifier = Modifier.size(52.dp, 74.dp))
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val onlySpades = hand.all { it.suit == CardSuit.SPADES }
                    hand.forEach { card ->
                        val canLead = spadesBroken || card.suit != CardSuit.SPADES || onlySpades
                        MiniCardChip(
                            card = card.copy(faceUp = true),
                            playable = canLead && !finished,
                            onClick = { playSpadesCard(card) },
                            modifier = Modifier.size(54.dp, 78.dp)
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. HEARTS MOONSHOT (AVOID HEARTS & QUEEN OF SPADES)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun HeartsMoonshotEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val maxAllowedPenalty = (8 - (level / 3)).coerceIn(3, 8)

    val initialDeck = remember(sessionKey) { fullShuffledDeck(level * 211 + 19) }
    var hand by remember(sessionKey) { mutableStateOf<List<PlayingCard>>(initialDeck.take(8).sortedWith(compareBy({ it.suit.ordinal }, { it.rank }))) }
    var tableCards by remember(sessionKey) { mutableStateOf<List<PlayingCard>>(emptyList()) }
    var penaltyPts by remember(sessionKey) { mutableStateOf(0) }
    var status by remember(sessionKey) { mutableStateOf("Duck low cards! Avoid ♥ Hearts (1pt) & ♠Q (13pts)!") }
    var finished by remember(sessionKey) { mutableStateOf(false) }

    fun playHeartsCard(card: PlayingCard) {
        if (finished) return
        hand = hand.toMutableList().apply { remove(card) }
        val pool = fullShuffledDeck(level * 29 + hand.size * 11)
        val bots = pool.take(3)
        val round = listOf(card) + bots
        tableCards = round
        val myPow = if (card.rank == 1) 14 else card.rank
        val botMax = bots.filter { it.suit == card.suit }.maxOfOrNull { if (it.rank == 1) 14 else it.rank } ?: 0
        val roundPen: Int = round.sumOf { c: PlayingCard ->
            val p: Int = when {
                c.suit == CardSuit.SPADES && c.rank == 12 -> 13
                c.suit == CardSuit.HEARTS -> 1
                else -> 0
            }
            p
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        store.playCardSnap()
        if (myPow > botMax && roundPen > 0) {
            penaltyPts += roundPen
            store.playError()
            status = "Ouch! Took +$roundPen Heart penalty! (Total $penaltyPts / $maxAllowedPenalty)"
        } else {
            status = "Clean duck! Zero Heart points taken!"
            store.playGood(2)
        }

        if (penaltyPts > maxAllowedPenalty && !finished) {
            finished = true
            store.recordVaultLoss(game, "Hearts Penalty!", "Took $penaltyPts pts (Limit $maxAllowedPenalty). Shed high cards early!")
        } else if (hand.isEmpty() && !finished) {
            finished = true
            store.recordVaultWin(game, 280 - penaltyPts * 20, "Hearts Cleared with only $penaltyPts penalty pts!")
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "PENALTY" to "$penaltyPts / $maxAllowedPenalty",
                "CARDS LEFT" to "${hand.size}",
                "AVOID" to "♥ & ♠Q"
            )
        )
        B5TurnPill(text = status, accent = Color(0xFFEF4444))

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF2E0F1A),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("HEARTS PARLOR • 4 PLAYERS", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFFFCA5A5))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (tableCards.isEmpty()) {
                        Text("Play your lowest safe card", fontSize = 12.sp, color = Color(0xFFE2E8F0))
                    } else {
                        tableCards.forEach { c ->
                            MiniCardChip(card = c.copy(faceUp = true), modifier = Modifier.size(54.dp, 76.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    hand.forEach { card ->
                        MiniCardChip(
                            card = card.copy(faceUp = true),
                            playable = !finished,
                            onClick = { playHeartsCard(card) },
                            modifier = Modifier.size(54.dp, 78.dp)
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. CRAZY EIGHTS PARLOR (WILD 8 SUIT PICKER + PLAYABLE CARD LIFT)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun CrazyEightsParlorEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }

    var deck by remember(sessionKey) { mutableStateOf<List<PlayingCard>>(fullShuffledDeck(level * 251 + 9)) }
    var hand by remember(sessionKey) { mutableStateOf<List<PlayingCard>>(deck.take(7)) }
    var botCount by remember(sessionKey) { mutableStateOf(7) }
    var topCard by remember(sessionKey) { mutableStateOf(deck[7]) }
    var activeSuit by remember(sessionKey) { mutableStateOf(deck[7].suit) }
    var drawIdx by remember(sessionKey) { mutableStateOf(8) }
    var pickingSuit by remember(sessionKey) { mutableStateOf(false) }
    var status by remember(sessionKey) { mutableStateOf("Match suit or rank — 8s are WILD! Lifted cards are playable.") }
    var finished by remember(sessionKey) { mutableStateOf(false) }

    fun canPlay(c: PlayingCard): Boolean = c.rank == 8 || c.suit == activeSuit || c.rank == topCard.rank

    fun botTurn() {
        if (finished) return
        if (Random.nextFloat() < 0.72f) {
            botCount--
            if (botCount <= 0) {
                finished = true
                store.playError()
                store.recordVaultLoss(game, "Bot Shed First!", "You had ${hand.size} cards left. Save your Wild 8s!")
            }
        } else {
            botCount++
        }
    }

    fun playCard(c: PlayingCard) {
        if (finished || pickingSuit || !canPlay(c)) return
        hand = hand.toMutableList().apply { remove(c) }
        topCard = c
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        store.playCardSnap()
        if (hand.isEmpty()) {
            finished = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            store.recordVaultWin(game, 240 + botCount * 35, "Crazy Eights Victory! Emptied hand with $botCount bot cards left!")
            return
        }
        if (c.rank == 8) {
            pickingSuit = true
            status = "WILD 8 PLAYED! Choose the next Suit below!"
        } else {
            activeSuit = c.suit
            status = "Played ${c.rank}${c.suit.symbol}! Bot responds…"
            botTurn()
        }
    }

    fun drawOne() {
        if (finished || pickingSuit) return
        if (drawIdx >= deck.size) {
            deck = fullShuffledDeck(level * 251 + hand.size + 41)
            drawIdx = 0
        }
        hand = hand + deck[drawIdx++]
        store.playCardSnap()
        status = "Drew a card. Play any lifted card!"
        botTurn()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "YOUR CARDS" to "${hand.size}",
                "BOT CARDS" to "$botCount",
                "SUIT" to activeSuit.symbol
            )
        )
        B5TurnPill(text = status, accent = VaultPalette.Gold)

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF102A3A),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("RIVAL BOT • $botCount CARDS", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFF7DD3FC))

                Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    MiniCardChip(
                        card = PlayingCard(1, CardSuit.SPADES, faceUp = false),
                        playable = !pickingSuit && !finished,
                        onClick = { drawOne() },
                        modifier = Modifier.size(66.dp, 94.dp)
                    )
                    MiniCardChip(
                        card = topCard.copy(faceUp = true),
                        selected = true,
                        modifier = Modifier.size(72.dp, 102.dp)
                    )
                }

                if (pickingSuit) {
                    B5ModePills(
                        options = listOf("♠ Spades", "♥ Hearts", "♦ Diamonds", "♣ Clubs"),
                        selected = activeSuit.ordinal,
                        onSelect = { idx ->
                            activeSuit = CardSuit.entries[idx]
                            pickingSuit = false
                            status = "Suit changed to ${activeSuit.symbol}!"
                            store.playGood(2)
                            botTurn()
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    hand.forEach { card ->
                        MiniCardChip(
                            card = card.copy(faceUp = true),
                            playable = canPlay(card) && !pickingSuit && !finished,
                            onClick = { playCard(card) },
                            modifier = Modifier.size(56.dp, 80.dp)
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 5. TILE RUMMY (PLAYS LIKE RUMMIKUB — WALNUT TABLETOP RUNS & SETS)
// ─────────────────────────────────────────────────────────────────────────────
private data class RummiTile(val id: Int, val number: Int, val colorIdx: Int)

private val RUMMI_COLORS = listOf(Color(0xFFEF4444), Color(0xFF2563EB), Color(0xFFD97706), Color(0xFF0F172A))

@Composable
fun TileRummyEngine(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val haptic = LocalHapticFeedback.current
    val sessionKey = state.gameSessionKey
    val level = remember(sessionKey) { store.statsFor(game).currentLevel.coerceAtLeast(1) }

    fun dealRack(seed: Int): List<RummiTile> {
        val rng = Random(seed * 313 + 7)
        // Seed guaranteed playable runs & sets so Lv.1 feels rewarding!
        val list = mutableListOf(
            RummiTile(1, 5, 0), RummiTile(2, 6, 0), RummiTile(3, 7, 0),
            RummiTile(4, 9, 0), RummiTile(5, 9, 1), RummiTile(6, 9, 2),
            RummiTile(7, 3, 1), RummiTile(8, 4, 1), RummiTile(9, 5, 1)
        )
        var nextId = 10
        repeat(3 + (level / 3).coerceAtMost(4)) {
            list += RummiTile(nextId++, 1 + rng.nextInt(13), rng.nextInt(4))
        }
        return list.sortedWith(compareBy({ it.colorIdx }, { it.number }))
    }

    var rack by remember(sessionKey) { mutableStateOf(dealRack(level)) }
    var selectedIds by remember(sessionKey) { mutableStateOf<Set<Int>>(emptySet()) }
    var tableMelds by remember(sessionKey) { mutableStateOf<List<List<RummiTile>>>(emptyList()) }
    var nextTileId by remember(sessionKey) { mutableStateOf(100) }
    var status by remember(sessionKey) { mutableStateOf("Select 3+ tiles forming a Run (5-6-7 same color) or Set (9-9-9)!") }
    var won by remember(sessionKey) { mutableStateOf(false) }

    fun isValidMeld(tiles: List<RummiTile>): Boolean {
        if (tiles.size < 3) return false
        val sameNum = tiles.all { it.number == tiles.first().number } && tiles.map { it.colorIdx }.distinct().size == tiles.size
        val sameCol = tiles.all { it.colorIdx == tiles.first().colorIdx }
        val sortedNums = tiles.map { it.number }.sorted()
        val isRun = sameCol && (1 until sortedNums.size).all { sortedNums[it] == sortedNums[it - 1] + 1 }
        return sameNum || isRun
    }

    fun playSelectedMeld() {
        val chosen = rack.filter { it.id in selectedIds }
        if (!isValidMeld(chosen)) {
            store.playError()
            status = "Need 3+ tiles in same-color Run (e.g. 5-6-7) or different-color Set (9-9-9)!"
            return
        }
        tableMelds = tableMelds + listOf(chosen.sortedBy { it.number })
        rack = rack.filterNot { it.id in selectedIds }
        selectedIds = emptySet()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        store.playWoodPieceThud()
        status = "Meld placed on walnut table! ${rack.size} tiles left on rack."
        if (rack.size <= 3 && !won) {
            won = true
            store.recordVaultWin(game, 260 + tableMelds.size * 50, "Tile Rummy Master! Cleared table on Lv.$level!")
        }
    }

    fun drawTile() {
        if (won) return
        val rng = Random(level * 41 + nextTileId)
        val t = RummiTile(nextTileId++, 1 + rng.nextInt(13), rng.nextInt(4))
        rack = (rack + t).sortedWith(compareBy({ it.colorIdx }, { it.number }))
        store.playWoodPieceThud()
        status = "Drew tile ${t.number}. Select 3+ matching tiles to lay a meld!"
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VaultStatBar(
            listOf(
                "RACK LEFT" to "${rack.size}",
                "MELDS" to "${tableMelds.size}",
                "SELECTED" to "${selectedIds.size}"
            )
        )
        B5TurnPill(text = status, accent = VaultPalette.Gold)

        // Warm Walnut Tabletop for Placed Melds
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF2B1D14),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("WALNUT TABLE MELDS", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFFFDE68A))
                if (tableMelds.isEmpty()) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text("Lay your first 3-tile Run or Set here!", fontSize = 12.sp, color = Color(0xFFCBD5E1))
                    }
                } else {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        tableMelds.takeLast(4).forEach { meld ->
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                meld.forEach { t ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFFFBF0),
                                        border = BorderStroke(1.2.dp, RUMMI_COLORS[t.colorIdx]),
                                        modifier = Modifier.size(38.dp, 50.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("${t.number}", fontSize = 18.sp, fontWeight = FontWeight.Black, color = RUMMI_COLORS[t.colorIdx])
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Wooden Tile Rack
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF452815),
                    border = BorderStroke(1.5.dp, Color(0xFF92400E)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rack.forEach { t ->
                            val sel = t.id in selectedIds
                            Surface(
                                onClick = {
                                    selectedIds = if (sel) selectedIds - t.id else selectedIds + t.id
                                    store.playTap()
                                },
                                shape = RoundedCornerShape(9.dp),
                                color = Color(0xFFFFFBF0),
                                border = BorderStroke(if (sel) 2.5.dp else 1.2.dp, if (sel) VaultPalette.Gold else RUMMI_COLORS[t.colorIdx]),
                                shadowElevation = if (sel) 8.dp else 3.dp,
                                modifier = Modifier.size(44.dp, 58.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("${t.number}", fontSize = 20.sp, fontWeight = FontWeight.Black, color = RUMMI_COLORS[t.colorIdx])
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("DRAW TILE", Icons.Rounded.AddBox, Modifier.weight(1f)) { drawTile() }
            B5PrimaryButton("LAY MELD", Icons.Rounded.CheckCircle, Modifier.weight(1.3f), enabled = selectedIds.size >= 3 && !won) {
                playSelectedMeld()
            }
        }
    }
}
