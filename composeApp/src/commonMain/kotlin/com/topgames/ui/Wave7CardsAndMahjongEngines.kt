package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochMillis
import kotlin.math.abs
import kotlin.random.Random

private data class ClassicCard(val rank: Int, val suit: Int) {
    val label: String get() = when (rank) { 1 -> "A"; 11 -> "J"; 12 -> "Q"; 13 -> "K"; else -> "$rank" }
    val suitSym: String get() = listOf("♠", "♥", "♦", "♣")[suit % 4]
    val isRed: Boolean get() = suit == 1 || suit == 2
    val bjValue: Int get() = if (rank == 1) 11 else rank.coerceAtMost(10)
}

@Composable
private fun CrispPlayingCard(card: ClassicCard, hidden: Boolean = false, selected: Boolean = false, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val bg = if (hidden) Color(0xFF1E3A8A) else Color(0xFFFFFDF7)
    val border = if (selected) VaultPalette.Gold else if (hidden) Color(0xFF60A5FA) else Color(0xFFCBD5E1)
    val textCol = if (card.isRed) Color(0xFFDC2626) else Color(0xFF0F172A)
    if (onClick != null) {
        Surface(onClick = onClick, shape = RoundedCornerShape(12.dp), color = bg, border = BorderStroke(if (selected) 2.5.dp else 1.5.dp, border), shadowElevation = 4.dp, modifier = modifier) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (hidden) Text("✦", fontSize = 22.sp, color = Color.White.copy(alpha = 0.7f))
                else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(card.label, fontSize = 18.sp, fontWeight = FontWeight.Black, color = textCol)
                    Text(card.suitSym, fontSize = 16.sp, color = textCol)
                }
            }
        }
    } else {
        Surface(shape = RoundedCornerShape(12.dp), color = bg, border = BorderStroke(if (selected) 2.5.dp else 1.5.dp, border), shadowElevation = 4.dp, modifier = modifier) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (hidden) Text("✦", fontSize = 22.sp, color = Color.White.copy(alpha = 0.7f))
                else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(card.label, fontSize = 18.sp, fontWeight = FontWeight.Black, color = textCol)
                    Text(card.suitSym, fontSize = 16.sp, color = textCol)
                }
            }
        }
    }
}

// ==================== WAVE 7 ENGINE 19: BLACKJACK 21 / HI-LO / WAR / BACCARAT ====================
@Composable
fun BlackjackCasinoEngine(game: VaultGame, store: TopGamesStore) {
    val mode = game.variantTag
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }
    var chips by remember(game.id, level) { mutableStateOf(500) }
    val targetChips = 700 + (level - 1) * 150
    var dealSeq by remember(game.id) { mutableStateOf(1) }

    fun freshDeck(seed: Int): List<ClassicCard> =
        (0..3).flatMap { s -> (1..13).map { r -> ClassicCard(r, s) } }.shuffled(Random(seed))

    fun handTotal(cards: List<ClassicCard>): Int {
        var total = cards.sumOf { it.bjValue }
        var aces = cards.count { it.rank == 1 }
        while (total > 21 && aces > 0) { total -= 10; aces-- }
        return total
    }

    var deck by remember(game.id, dealSeq) { mutableStateOf(freshDeck(game.variantIndex * 53 + dealSeq * 37 + currentEpochMillis().toInt())) }
    var playerHand by remember(game.id, dealSeq) { mutableStateOf(deck.take(2)) }
    var dealerHand by remember(game.id, dealSeq) { mutableStateOf(deck.drop(2).take(2)) }
    var deckPtr by remember(game.id, dealSeq) { mutableStateOf(4) }
    var roundOver by remember(game.id, dealSeq) { mutableStateOf(false) }
    var status by remember(game.id, dealSeq) {
        mutableStateOf(
            when (mode) {
                "HILO" -> "Predict if the next card is Higher or Lower than ${deck.first().label}!"
                "REDBLACK" -> "Predict if the next card is Red (♥♦) or Black (♠♣)!"
                else -> "Tap Hit for another card or Stand to challenge the Dealer!"
            }
        )
    }

    fun awardChips(delta: Int, msg: String, win: Boolean) {
        chips = (chips + delta).coerceAtLeast(0)
        status = msg; roundOver = true
        if (win) store.playGood() else store.playError()
        if (chips >= targetChips) {
            store.recordVaultWin(game, chips, "${game.title} Table Lv.$level Won!")
            level += 1
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Table" to "Lv.$level", "Chips" to "$chips / $targetChips", "Hand" to "${handTotal(playerHand)}"))
        Text(status, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0B3B28),
            border = BorderStroke(3.dp, VaultPalette.Gold.copy(alpha = 0.65f))
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (roundOver) "DEALER (${handTotal(dealerHand)})" else "DEALER", fontSize = 11.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        dealerHand.forEachIndexed { idx, c ->
                            CrispPlayingCard(c, hidden = !roundOver && idx == 1 && mode == "BJ21", modifier = Modifier.width(64.dp).height(92.dp))
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        playerHand.forEach { c ->
                            CrispPlayingCard(c, modifier = Modifier.width(64.dp).height(92.dp))
                        }
                    }
                    Text("YOUR HAND (${handTotal(playerHand)})", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.White)
                }
            }
        }

        if (roundOver) {
            Button(onClick = { dealSeq++; store.playCardSlide() }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Deal Next Hand", fontSize = 14.sp, fontWeight = FontWeight.Black)
            }
        } else if (mode == "HILO" || mode == "REDBLACK") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        val nextC = deck[deckPtr % deck.size]
                        playerHand = listOf(playerHand.first(), nextC)
                        val win = if (mode == "HILO") nextC.rank >= playerHand.first().rank else nextC.isRed
                        awardChips(if (win) 80 else -40, if (win) "Correct! +80 chips" else "Missed! -40 chips", win)
                    },
                    modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp)
                ) { Text(if (mode == "HILO") "Higher ↑" else "Red ♥♦", fontWeight = FontWeight.Black) }
                Button(
                    onClick = {
                        val nextC = deck[deckPtr % deck.size]
                        playerHand = listOf(playerHand.first(), nextC)
                        val win = if (mode == "HILO") nextC.rank <= playerHand.first().rank else !nextC.isRed
                        awardChips(if (win) 80 else -40, if (win) "Correct! +80 chips" else "Missed! -40 chips", win)
                    },
                    modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp)
                ) { Text(if (mode == "HILO") "Lower ↓" else "Black ♠♣", fontWeight = FontWeight.Black) }
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val next = playerHand + deck[deckPtr % deck.size]
                        deckPtr++; playerHand = next; store.playCardSlide()
                        if (handTotal(next) > 21) awardChips(-50, "Bust (${handTotal(next)})! Dealer wins.", false)
                    },
                    modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp)
                ) { Text("Hit +Card", fontWeight = FontWeight.Black) }
                Button(
                    onClick = {
                        var dHand = dealerHand
                        while (handTotal(dHand) < 17) { dHand = dHand + deck[deckPtr % deck.size]; deckPtr++ }
                        dealerHand = dHand
                        val pt = handTotal(playerHand); val dt = handTotal(dHand)
                        when {
                            dt > 21 || pt > dt -> awardChips(100, "You Beat Dealer ($pt vs $dt)! +100", true)
                            pt < dt -> awardChips(-50, "Dealer Wins ($dt vs $pt).", false)
                            else -> awardChips(0, "Push ($pt–$dt) — Chips returned!", true)
                        }
                    },
                    modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp)
                ) { Text("Stand", fontWeight = FontWeight.Black) }
            }
        }
    }
}

// ==================== WAVE 7 ENGINE 20: SOLITAIRE VARIANTS (GOLF ±1 / PYRAMID 13 / ELEVENS / PAIRS) ====================
@Composable
fun SolitaireVariantsEngine(game: VaultGame, store: TopGamesStore) {
    val rule = game.variantTag
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    val deal = remember(game.id, level) {
        val rng = Random(game.variantIndex * 47 + level * 73 + 11)
        val deck = (0..3).flatMap { s -> (1..13).map { r -> ClassicCard(r, s) } }.shuffled(rng)
        deck.take(15) to deck.drop(15)
    }

    var board by remember(game.id, level) { mutableStateOf<List<ClassicCard?>>(deal.first) }
    var stock by remember(game.id, level) { mutableStateOf(deal.second.drop(1)) }
    var waste by remember(game.id, level) { mutableStateOf(deal.second.first()) }
    var selectedIdx by remember(game.id, level) { mutableStateOf<Int?>(null) }
    var score by remember(game.id, level) { mutableStateOf(0) }

    fun clearIndices(indices: List<Int>) {
        val next = board.toMutableList()
        indices.forEach { next[it] = null }
        board = next; selectedIdx = null; score += 35 * indices.size; store.playCardSlide()
        if (next.all { it == null }) {
            store.recordVaultWin(game, score + 150, "${game.title} Lv.$level Cleared!")
            level += 1
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Left" to "${board.count { it != null }}", "Stock" to "${stock.size}"))
        Text(
            when (rule) {
                "GOLF" -> "Tap any card ±1 rank from the center Waste card (King wraps to Ace)!"
                "PYRAMID13" -> "Tap 2 cards totaling 13 to clear (Kings clear in 1 tap)!"
                "ELEVENS" -> "Tap 2 cards totaling 11 (or tap a J/Q/K face card) to clear!"
                else -> "Tap 2 cards of the same rank to clear pairs from the velvet felt!"
            },
            fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center
        )

        Surface(modifier = Modifier.fillMaxWidth().weight(1f), shape = RoundedCornerShape(20.dp), color = Color(0xFF0B3B28), border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.5f))) {
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (row in 0..2) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (col in 0..4) {
                            val idx = row * 5 + col
                            val card = board[idx]
                            if (card == null) {
                                Spacer(Modifier.weight(1f).fillMaxHeight())
                            } else {
                                CrispPlayingCard(
                                    card = card,
                                    selected = selectedIdx == idx,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    onClick = {
                                        when (rule) {
                                            "GOLF" -> {
                                                val diff = abs(card.rank - waste.rank)
                                                if (diff == 1 || diff == 12) { waste = card; clearIndices(listOf(idx)) }
                                                else store.playError()
                                            }
                                            "PYRAMID13" -> {
                                                if (card.rank == 13) clearIndices(listOf(idx))
                                                else if (selectedIdx == null) { selectedIdx = idx; store.playTap() }
                                                else if (selectedIdx == idx) selectedIdx = null
                                                else {
                                                    val other = board[selectedIdx!!]
                                                    if (other != null && other.rank + card.rank == 13) clearIndices(listOf(selectedIdx!!, idx))
                                                    else { store.playError(); selectedIdx = null }
                                                }
                                            }
                                            "ELEVENS" -> {
                                                if (card.rank >= 11) clearIndices(listOf(idx))
                                                else if (selectedIdx == null) { selectedIdx = idx; store.playTap() }
                                                else if (selectedIdx == idx) selectedIdx = null
                                                else {
                                                    val other = board[selectedIdx!!]
                                                    if (other != null && other.rank + card.rank == 11) clearIndices(listOf(selectedIdx!!, idx))
                                                    else { store.playError(); selectedIdx = null }
                                                }
                                            }
                                            else -> {
                                                if (selectedIdx == null) { selectedIdx = idx; store.playTap() }
                                                else if (selectedIdx == idx) selectedIdx = null
                                                else {
                                                    val other = board[selectedIdx!!]
                                                    if (other != null && other.rank == card.rank) clearIndices(listOf(selectedIdx!!, idx))
                                                    else { store.playError(); selectedIdx = null }
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (rule == "GOLF") {
                CrispPlayingCard(waste, modifier = Modifier.width(56.dp).height(76.dp))
                Button(
                    onClick = {
                        if (stock.isNotEmpty()) { waste = stock.first(); stock = stock.drop(1); store.playCardSlide() }
                        else { store.recordVaultLoss(game, "Stock Empty! Try a Fresh Deal."); level += 0 }
                    },
                    enabled = stock.isNotEmpty(),
                    modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(12.dp)
                ) { Text("Draw Stock (${stock.size})", fontWeight = FontWeight.Black) }
            }
            OutlinedButton(onClick = { level += 1 }, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(12.dp)) {
                Text("Fresh Deal", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ==================== WAVE 7 ENGINE 21: MAHJONG / TRIPLE-TILE STACK MATCH ====================
@Composable
fun TileMatch3DEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    val symbols = remember(game.variantTag) {
        when (game.variantTag) {
            "FRUIT" -> listOf("🍒", "🍋", "🍉", "🍇", "🍊", "🥝")
            "OCEAN" -> listOf("🐚", "⭐", "🦀", "🐳", "🪸", "⚓")
            "SPACE" -> listOf("🚀", "🌙", "🪐", "⭐", "☄️", "🛸")
            "ANIMAL" -> listOf("🐼", "🦊", "🦉", "🐢", "🦁", "🦋")
            "BAKERY" -> listOf("🥐", "🍩", "🧁", "🍰", "🍪", "🥨")
            else -> listOf("🀄", "🎋", "🌸", "💎", "🏮", "🔱")
        }
    }
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    // 18 tiles = 6 exact triples -> guaranteed 100% solvable every level!
    val startTiles = remember(game.id, level) {
        val rng = Random(game.variantIndex * 53 + level * 41 + 17)
        symbols.flatMap { sym -> listOf(sym, sym, sym) }.shuffled(rng)
    }

    var board by remember(game.id, level) { mutableStateOf<List<String?>>(startTiles) }
    var tray by remember(game.id, level) { mutableStateOf<List<String>>(emptyList()) }
    var score by remember(game.id, level) { mutableStateOf(0) }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Tiles Left" to "${board.count { it != null }}", "Tray" to "${tray.size} / 7"))
        Text("Tap tiles into the tray — collect 3 identical tiles to clear them cleanly!", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0..2) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        for (c in 0..5) {
                            val idx = r * 6 + c
                            val sym = board[idx]
                            if (sym == null) {
                                Spacer(Modifier.weight(1f).height(62.dp))
                            } else {
                                Surface(
                                    onClick = {
                                        if (tray.size >= 7) return@Surface
                                        val nextBoard = board.toMutableList().apply { this[idx] = null }
                                        val nextTray = (tray + sym).sorted().toMutableList()
                                        // Pop any triple!
                                        val triple = nextTray.groupingBy { it }.eachCount().entries.firstOrNull { it.value >= 3 }?.key
                                        if (triple != null) {
                                            repeat(3) { nextTray.remove(triple) }
                                            score += 60; store.playBubblePop()
                                        } else store.playClack()
                                        board = nextBoard; tray = nextTray
                                        if (nextBoard.all { it == null } && nextTray.isEmpty()) {
                                            store.recordVaultWin(game, score + 140, "${game.title} Lv.$level Cleared!")
                                            level += 1
                                        } else if (nextTray.size >= 7) {
                                            store.recordVaultLoss(game, "Collector Tray Full! Try again.")
                                            board = startTiles; tray = emptyList(); score = 0
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFFFFFDF7),
                                    border = BorderStroke(2.dp, accent),
                                    shadowElevation = 5.dp,
                                    modifier = Modifier.weight(1f).height(62.dp)
                                ) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(sym, fontSize = 24.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7-Slot Wooden Collector Tray
        Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFF451A03), border = BorderStroke(2.dp, VaultPalette.Gold), modifier = Modifier.fillMaxWidth().height(64.dp)) {
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                for (slot in 0 until 7) {
                    val item = tray.getOrNull(slot)
                    Surface(shape = RoundedCornerShape(10.dp), color = if (item != null) Color(0xFFFFFDF7) else Color(0xFF271206), modifier = Modifier.weight(1f).height(46.dp)) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (item != null) Text(item, fontSize = 20.sp)
                        }
                    }
                }
            }
        }
    }
}
