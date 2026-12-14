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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.GameId
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Shared Playing Card model for Solitaire family (#42–#45)
private enum class CardSuit(val symbol: String, val isRed: Boolean) {
    SPADES("♠", false), HEARTS("♥", true), CLUBS("♣", false), DIAMONDS("♦", true)
}

private data class PlayingCard(val rank: Int, val suit: CardSuit, val faceUp: Boolean = true) {
    val label: String
        get() = when (rank) {
            1 -> "A"; 11 -> "J"; 12 -> "Q"; 13 -> "K"; else -> "$rank"
        }
}

private fun fullShuffledDeck(seed: Int): List<PlayingCard> =
    CardSuit.entries.flatMap { s -> (1..13).map { r -> PlayingCard(r, s, faceUp = true) } }
        .shuffled(Random(seed * 71 + 19))

@Composable
private fun MiniCardChip(
    card: PlayingCard?,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = when {
        card == null -> MaterialTheme.colorScheme.background.copy(alpha = 0.5f)
        !card.faceUp -> Color(0xFF1E3A8A)
        else -> Color(0xFFFDFBF7)
    }
    val border = when {
        selected -> VaultPalette.Gold
        card == null -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        else -> Color(0xFFCBD5E1)
    }
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(if (selected) 2.5.dp else 1.dp, border)
    ) {
        Box(Modifier.fillMaxSize().padding(2.dp), contentAlignment = Alignment.Center) {
            if (card != null && card.faceUp) {
                Text(
                    "${card.label}${card.suit.symbol}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    color = if (card.suit.isRed) Color(0xFFDC2626) else Color(0xFF0F172A),
                    maxLines = 1
                )
            } else if (card != null) {
                Text("❖", fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
            }
        }
    }
}

// ==================== #42 KLONDIKE SOLITAIRE ====================
@Composable
fun KlondikeSolitaireGame(state: TopGamesUiState, store: TopGamesStore) {
    var seed by remember { mutableStateOf(420) }
    val initDeal = remember(seed) {
        val deck = fullShuffledDeck(seed)
        var idx = 0
        val tabs = List(7) { col ->
            List(col + 1) { row ->
                deck[idx++].copy(faceUp = row == col)
            }
        }
        val stock = deck.drop(idx).map { it.copy(faceUp = false) }
        tabs to stock
    }

    var tableau by remember(seed) { mutableStateOf(initDeal.first) }
    var stock by remember(seed) { mutableStateOf(initDeal.second) }
    var waste by remember(seed) { mutableStateOf<List<PlayingCard>>(emptyList()) }
    var foundations by remember(seed) { mutableStateOf(List(4) { emptyList<PlayingCard>() }) }
    var selectedSource by remember(seed) { mutableStateOf<Pair<String, Int>?>(null) } // ("waste", 0) or ("tab", col)
    var moves by remember(seed) { mutableStateOf(0) }
    var won by remember(seed) { mutableStateOf(false) }

    fun checkKlondikeWin(f: List<List<PlayingCard>>) {
        if (f.sumOf { it.size } == 52 && !won) {
            won = true
            store.recordWin(GameId.KLONDIKE_SOLITAIRE, score = 250)
        }
    }

    fun tryAutoFoundation(card: PlayingCard, removeSource: () -> Unit): Boolean {
        val fIdx = card.suit.ordinal
        val top = foundations[fIdx].lastOrNull()
        val expected = (top?.rank ?: 0) + 1
        if (card.rank == expected) {
            removeSource()
            val nf = foundations.mapIndexed { i, list -> if (i == fIdx) list + card else list }
            foundations = nf
            moves++
            store.playGood()
            checkKlondikeWin(nf)
            return true
        }
        return false
    }

    Column(
        modifier = Modifier.widthIn(max = 620.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Foundations" to "${foundations.sumOf { it.size }}/52", "Stock" to "${stock.size}", "Moves" to "$moves"))

        // Top row: Stock + Waste + 4 Foundations
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniCardChip(
                card = stock.lastOrNull(),
                onClick = {
                    selectedSource = null
                    if (stock.isNotEmpty()) {
                        val drawn = stock.last().copy(faceUp = true)
                        stock = stock.dropLast(1)
                        waste = waste + drawn
                        moves++
                        store.playClack()
                    } else if (waste.isNotEmpty()) {
                        stock = waste.reversed().map { it.copy(faceUp = false) }
                        waste = emptyList()
                        store.playTap()
                    }
                },
                modifier = Modifier.weight(1f).height(52.dp)
            )
            MiniCardChip(
                card = waste.lastOrNull(),
                selected = selectedSource?.first == "waste",
                onClick = {
                    val top = waste.lastOrNull() ?: return@MiniCardChip
                    if (selectedSource?.first == "waste") {
                        if (!tryAutoFoundation(top) { waste = waste.dropLast(1) }) {
                            selectedSource = null
                        } else selectedSource = null
                    } else {
                        selectedSource = "waste" to 0
                        store.playTap()
                    }
                },
                modifier = Modifier.weight(1f).height(52.dp)
            )
            Spacer(Modifier.width(4.dp))
            foundations.forEachIndexed { fIdx, pile ->
                MiniCardChip(
                    card = pile.lastOrNull(),
                    onClick = {
                        val src = selectedSource ?: return@MiniCardChip
                        val card = if (src.first == "waste") waste.lastOrNull() else tableau[src.second].lastOrNull()
                        if (card != null && card.suit.ordinal == fIdx) {
                            tryAutoFoundation(card) {
                                if (src.first == "waste") waste = waste.dropLast(1)
                                else {
                                    tableau = tableau.mapIndexed { ci, col ->
                                        if (ci != src.second) col
                                        else {
                                            val rem = col.dropLast(1)
                                            if (rem.isNotEmpty()) rem.dropLast(1) + rem.last().copy(faceUp = true) else rem
                                        }
                                    }
                                }
                            }
                        }
                        selectedSource = null
                    },
                    modifier = Modifier.weight(1f).height(52.dp)
                )
            }
        }

        // 7 Tableau Columns
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0E3326),
            border = BorderStroke(1.5.dp, Color(0xFF245745))
        ) {
            Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                tableau.forEachIndexed { colIdx, pile ->
                    val isSelCol = selectedSource == ("tab" to colIdx)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable {
                                val src = selectedSource
                                val dstTop = pile.lastOrNull()
                                if (src == null) {
                                    if (pile.isNotEmpty()) {
                                        selectedSource = "tab" to colIdx
                                        store.playTap()
                                    }
                                    return@clickable
                                }
                                if (src == ("tab" to colIdx)) {
                                    val top = pile.lastOrNull()
                                    if (top != null) {
                                        tryAutoFoundation(top) {
                                            tableau = tableau.mapIndexed { ci, col ->
                                                if (ci != colIdx) col
                                                else {
                                                    val rem = col.dropLast(1)
                                                    if (rem.isNotEmpty()) rem.dropLast(1) + rem.last().copy(faceUp = true) else rem
                                                }
                                            }
                                        }
                                    }
                                    selectedSource = null
                                    return@clickable
                                }
                                // Attempt move from src to colIdx
                                val movingCards = if (src.first == "waste") {
                                    listOfNotNull(waste.lastOrNull())
                                } else {
                                    tableau[src.second].filter { it.faceUp }
                                }
                                val lead = movingCards.firstOrNull()
                                val validMove = lead != null && (
                                    (dstTop == null && lead.rank == 13) ||
                                    (dstTop != null && dstTop.faceUp && dstTop.suit.isRed != lead.suit.isRed && dstTop.rank == lead.rank + 1)
                                )
                                if (validMove && lead != null) {
                                    if (src.first == "waste") {
                                        waste = waste.dropLast(1)
                                        tableau = tableau.mapIndexed { ci, c -> if (ci == colIdx) c + lead else c }
                                    } else {
                                        tableau = tableau.mapIndexed { ci, c ->
                                            when (ci) {
                                                src.second -> {
                                                    val rem = c.dropLast(movingCards.size)
                                                    if (rem.isNotEmpty()) rem.dropLast(1) + rem.last().copy(faceUp = true) else rem
                                                }
                                                colIdx -> c + movingCards
                                                else -> c
                                            }
                                        }
                                    }
                                    moves++
                                    store.playClack()
                                } else {
                                    store.playError()
                                }
                                selectedSource = null
                            },
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (pile.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) { Text("K", fontSize = 11.sp, color = Color.White.copy(alpha = 0.35f)) }
                        } else {
                            pile.takeLast(8).forEachIndexed { i, card ->
                                val isTop = i == pile.takeLast(8).lastIndex
                                MiniCardChip(
                                    card = card,
                                    selected = isSelCol && isTop,
                                    onClick = {},
                                    modifier = Modifier.fillMaxWidth().height(if (isTop) 44.dp else 26.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Tap card/column to select, tap again to auto-send to Foundation.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { store.playTap(); seed++ },
                modifier = Modifier.height(34.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("New Deal", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #43 SPIDER SOLITAIRE (1-SUIT CALM) ====================
@Composable
fun SpiderSolitaireGame(state: TopGamesUiState, store: TopGamesStore) {
    var seed by remember { mutableStateOf(430) }
    val initDeal = remember(seed) {
        // 4 full Spade runs (52 cards) across 6 compact columns for clean mobile/desktop play
        val deck = List(4) { (1..13).map { PlayingCard(it, CardSuit.SPADES, faceUp = true) } }.flatten().shuffled(Random(seed * 29))
        val cols = List(6) { c -> deck.subList(c * 5, c * 5 + 5) }
        val stock = deck.drop(30)
        cols to stock
    }
    var columns by remember(seed) { mutableStateOf(initDeal.first) }
    var stock by remember(seed) { mutableStateOf(initDeal.second) }
    var completedRuns by remember(seed) { mutableStateOf(0) }
    var selectedCol by remember(seed) { mutableStateOf<Int?>(null) }
    var won by remember(seed) { mutableStateOf(false) }

    fun cleanCompletedRuns(cols: List<List<PlayingCard>>): List<List<PlayingCard>> {
        var added = 0
        val out = cols.map { col ->
            if (col.size >= 13) {
                val tail = col.takeLast(13)
                if (tail.map { it.rank } == (13 downTo 1).toList()) {
                    added++
                    col.dropLast(13)
                } else col
            } else col
        }
        if (added > 0) {
            completedRuns += added
            store.playGood()
            if (completedRuns >= 4 && !won) {
                won = true
                store.recordWin(GameId.SPIDER_SOLITAIRE, score = 240)
            }
        }
        return out
    }

    Column(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("K→A Runs" to "$completedRuns/4", "Deal Left" to "${stock.size}", "Mode" to "1-Suit Calm"))

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF102A43),
            border = BorderStroke(1.5.dp, Color(0xFF243B53))
        ) {
            Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                columns.forEachIndexed { idx, col ->
                    val isSel = selectedCol == idx
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(enabled = !won) {
                                val src = selectedCol
                                if (src == null) {
                                    if (col.isNotEmpty()) { selectedCol = idx; store.playTap() }
                                } else if (src == idx) {
                                    selectedCol = null
                                } else {
                                    // Grab descending run from bottom of src
                                    val srcCol = columns[src]
                                    var runLen = 1
                                    while (runLen < srcCol.size && srcCol[srcCol.size - 1 - runLen].rank == srcCol[srcCol.size - runLen].rank + 1) {
                                        runLen++
                                    }
                                    val moving = srcCol.takeLast(runLen)
                                    val dstTop = col.lastOrNull()
                                    if (dstTop == null || dstTop.rank == moving.first().rank + 1) {
                                        val nextCols = columns.mapIndexed { ci, c ->
                                            when (ci) {
                                                src -> c.dropLast(runLen)
                                                idx -> c + moving
                                                else -> c
                                            }
                                        }
                                        columns = cleanCompletedRuns(nextCols)
                                        store.playClack()
                                    } else {
                                        store.playError()
                                    }
                                    selectedCol = null
                                }
                            },
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        col.takeLast(9).forEachIndexed { i, card ->
                            val isTop = i == col.takeLast(9).lastIndex
                            MiniCardChip(
                                card = card,
                                selected = isSel && isTop,
                                onClick = {},
                                modifier = Modifier.fillMaxWidth().height(if (isTop) 44.dp else 24.dp)
                            )
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (stock.isNotEmpty() && !won) {
                        val dealCount = minOf(6, stock.size)
                        val dealCards = stock.take(dealCount)
                        stock = stock.drop(dealCount)
                        columns = cleanCompletedRuns(columns.mapIndexed { i, c -> if (i < dealCount) c + dealCards[i] else c })
                        store.playClack()
                    }
                },
                enabled = stock.isNotEmpty() && !won,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) { Text("Deal Row (${stock.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = { store.playTap(); seed++ },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("New Spider", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #44 FREECELL SOLITAIRE ====================
@Composable
fun FreeCellSolitaireGame(state: TopGamesUiState, store: TopGamesStore) {
    var seed by remember { mutableStateOf(440) }
    val initCascades = remember(seed) {
        val deck = fullShuffledDeck(seed)
        List(8) { c -> deck.filterIndexed { idx, _ -> idx % 8 == c } }
    }
    var cascades by remember(seed) { mutableStateOf(initCascades) }
    var freeCells by remember(seed) { mutableStateOf(List<PlayingCard?>(4) { null }) }
    var foundations by remember(seed) { mutableStateOf(List(4) { emptyList<PlayingCard>() }) }
    var selected by remember(seed) { mutableStateOf<Pair<String, Int>?>(null) } // ("free", idx) or ("cas", idx)
    var won by remember(seed) { mutableStateOf(false) }

    fun sendToFoundationIfLegal(card: PlayingCard, onRemove: () -> Unit): Boolean {
        val fIdx = card.suit.ordinal
        val exp = (foundations[fIdx].lastOrNull()?.rank ?: 0) + 1
        if (card.rank == exp) {
            onRemove()
            val nf = foundations.mapIndexed { i, list -> if (i == fIdx) list + card else list }
            foundations = nf
            store.playGood()
            if (nf.sumOf { it.size } == 52 && !won) {
                won = true
                store.recordWin(GameId.FREECELL_SOLITAIRE, score = 260)
            }
            return true
        }
        return false
    }

    Column(
        modifier = Modifier.widthIn(max = 640.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Foundations" to "${foundations.sumOf { it.size }}/52", "Free Cells" to "${freeCells.count { it == null }}/4", "Open" to "100% Visible"))

        // 4 Free Cells + 4 Foundations
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            freeCells.forEachIndexed { idx, card ->
                MiniCardChip(
                    card = card,
                    selected = selected == ("free" to idx),
                    onClick = {
                        val src = selected
                        if (src == null) {
                            if (card != null) { selected = "free" to idx; store.playTap() }
                        } else if (src == ("free" to idx)) {
                            if (card != null) sendToFoundationIfLegal(card) { freeCells = freeCells.mapIndexed { i, c -> if (i == idx) null else c } }
                            selected = null
                        } else if (card == null) {
                            val moving = if (src.first == "free") freeCells[src.second] else cascades[src.second].lastOrNull()
                            if (moving != null) {
                                freeCells = freeCells.mapIndexed { i, c ->
                                    when {
                                        i == idx -> moving
                                        src.first == "free" && i == src.second -> null
                                        else -> c
                                    }
                                }
                                if (src.first == "cas") {
                                    cascades = cascades.mapIndexed { i, col -> if (i == src.second) col.dropLast(1) else col }
                                }
                                store.playClack()
                            }
                            selected = null
                        } else {
                            selected = "free" to idx
                        }
                    },
                    modifier = Modifier.weight(1f).height(46.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            foundations.forEachIndexed { fIdx, pile ->
                MiniCardChip(
                    card = pile.lastOrNull(),
                    onClick = {
                        val src = selected ?: return@MiniCardChip
                        val card = if (src.first == "free") freeCells[src.second] else cascades[src.second].lastOrNull()
                        if (card != null && card.suit.ordinal == fIdx) {
                            sendToFoundationIfLegal(card) {
                                if (src.first == "free") freeCells = freeCells.mapIndexed { i, c -> if (i == src.second) null else c }
                                else cascades = cascades.mapIndexed { i, col -> if (i == src.second) col.dropLast(1) else col }
                            }
                        }
                        selected = null
                    },
                    modifier = Modifier.weight(1f).height(46.dp)
                )
            }
        }

        // 8 Open Cascades
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0E3326),
            border = BorderStroke(1.5.dp, Color(0xFF245745))
        ) {
            Row(Modifier.fillMaxSize().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                cascades.forEachIndexed { cIdx, col ->
                    val isSel = selected == ("cas" to cIdx)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(enabled = !won) {
                                val src = selected
                                if (src == null) {
                                    if (col.isNotEmpty()) { selected = "cas" to cIdx; store.playTap() }
                                } else if (src == ("cas" to cIdx)) {
                                    val top = col.lastOrNull()
                                    if (top != null) sendToFoundationIfLegal(top) {
                                        cascades = cascades.mapIndexed { i, c -> if (i == cIdx) c.dropLast(1) else c }
                                    }
                                    selected = null
                                } else {
                                    val moving = if (src.first == "free") freeCells[src.second] else cascades[src.second].lastOrNull()
                                    val dstTop = col.lastOrNull()
                                    if (moving != null && (dstTop == null || (dstTop.suit.isRed != moving.suit.isRed && dstTop.rank == moving.rank + 1))) {
                                        if (src.first == "free") {
                                            freeCells = freeCells.mapIndexed { i, c -> if (i == src.second) null else c }
                                            cascades = cascades.mapIndexed { i, c -> if (i == cIdx) c + moving else c }
                                        } else {
                                            cascades = cascades.mapIndexed { i, c ->
                                                when (i) {
                                                    src.second -> c.dropLast(1)
                                                    cIdx -> c + moving
                                                    else -> c
                                                }
                                            }
                                        }
                                        store.playClack()
                                    } else {
                                        store.playError()
                                    }
                                    selected = null
                                }
                            },
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        col.takeLast(8).forEachIndexed { i, card ->
                            val isTop = i == col.takeLast(8).lastIndex
                            MiniCardChip(
                                card = card,
                                selected = isSel && isTop,
                                onClick = {},
                                modifier = Modifier.fillMaxWidth().height(if (isTop) 40.dp else 22.dp)
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = { store.playTap(); seed++ },
            modifier = Modifier.height(34.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
        ) { Text("New FreeCell Deal", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
    }
}

// ==================== #45 TRIPEAKS SOLITAIRE ====================
@Composable
fun TriPeaksSolitaireGame(state: TopGamesUiState, store: TopGamesStore) {
    var seed by remember { mutableStateOf(450) }
    val initDeal = remember(seed) {
        val deck = fullShuffledDeck(seed)
        val peaks = deck.take(18).map { it as PlayingCard? } // 3 rows: 3 + 6 + 9 cards
        val wasteTop = deck[18]
        val stock = deck.drop(19)
        Triple(peaks, wasteTop, stock)
    }
    var board by remember(seed) { mutableStateOf(initDeal.first) }
    var wasteTop by remember(seed) { mutableStateOf(initDeal.second) }
    var stock by remember(seed) { mutableStateOf(initDeal.third) }
    var streak by remember(seed) { mutableStateOf(0) }
    var score by remember(seed) { mutableStateOf(0) }
    var won by remember(seed) { mutableStateOf(false) }

    fun isUncovered(idx: Int, cards: List<PlayingCard?>): Boolean {
        if (cards[idx] == null) return false
        return when {
            idx >= 9 -> true // Bottom row (9..17) always open
            idx in 3..8 -> {
                val base = 9 + (idx - 3)
                cards.getOrNull(base) == null && cards.getOrNull(base + 1) == null
            }
            else -> {
                val left = 3 + idx * 2
                cards.getOrNull(left) == null && cards.getOrNull(left + 1) == null
            }
        }
    }

    fun isAdjacentRank(a: Int, b: Int): Boolean =
        abs(a - b) == 1 || (a == 1 && b == 13) || (a == 13 && b == 1)

    Column(
        modifier = Modifier.widthIn(max = 580.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Score" to "$score", "Streak" to "${streak}×", "Cards Left" to "${board.count { it != null }}"))
        Text(
            if (won) "All 3 Card Peaks Cleared!" else "Tap any open card 1 rank higher or lower than the active card (A wraps with K).",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (won) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF14382A),
            border = BorderStroke(1.5.dp, Color(0xFF285D48))
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val rows = listOf(0..2, 3..8, 9..17)
                rows.forEach { range ->
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                        for (idx in range) {
                            val card = board[idx]
                            val open = isUncovered(idx, board)
                            MiniCardChip(
                                card = card?.copy(faceUp = open),
                                onClick = {
                                    if (!won && card != null && open && isAdjacentRank(card.rank, wasteTop.rank)) {
                                        val nb = board.mapIndexed { i, c -> if (i == idx) null else c }
                                        board = nb
                                        wasteTop = card
                                        streak++
                                        score += 20 * streak
                                        store.playGood()
                                        if (nb.all { it == null }) {
                                            won = true
                                            store.recordWin(GameId.TRIPEAKS_SOLITAIRE, score = score.coerceAtLeast(150))
                                        }
                                    } else if (card != null) {
                                        store.playError()
                                    }
                                },
                                modifier = Modifier.width(if (range.count() == 9) 34.dp else 44.dp).height(50.dp)
                            )
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    if (stock.isNotEmpty() && !won) {
                        wasteTop = stock.first()
                        stock = stock.drop(1)
                        streak = 0
                        store.playClack()
                    }
                },
                enabled = stock.isNotEmpty() && !won,
                modifier = Modifier.height(44.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) { Text("Draw Deck (${stock.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold) }

            MiniCardChip(card = wasteTop, selected = true, onClick = {}, modifier = Modifier.width(56.dp).height(56.dp))

            OutlinedButton(
                onClick = { store.playTap(); seed++ },
                modifier = Modifier.height(44.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("New Peaks", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #46 MAHJONG TILE MATCH ====================
private val MAHJONG_GLYPHS = listOf(
    "🀇" to Color(0xFFDC2626), "🀐" to Color(0xFF059669), "🀙" to Color(0xFF2563EB),
    "🀀" to Color(0xFF7C3AED), "🀁" to Color(0xFFD97706), "🀂" to Color(0xFF0EA5E9),
    "🀃" to Color(0xFFEC4899), "🀄" to Color(0xFFB91C1C), "🀅" to Color(0xFF15803D),
    "🀆" to Color(0xFF475569), "★" to Color(0xFFEAB308), "❖" to Color(0xFF6366F1)
)

@Composable
fun MahjongPairsGame(state: TopGamesUiState, store: TopGamesStore) {
    var seed by remember { mutableStateOf(460) }
    val initBoard = remember(seed) {
        val pairs = (0 until 12).flatMap { listOf(it, it) }.shuffled(Random(seed * 37))
        List(4) { r -> List(6) { c -> pairs[r * 6 + c] as Int? } }
    }
    var board by remember(seed) { mutableStateOf(initBoard) }
    var selected by remember(seed) { mutableStateOf<Pair<Int, Int>?>(null) }
    var matchedCount by remember(seed) { mutableStateOf(0) }
    var won by remember(seed) { mutableStateOf(false) }

    fun isFree(b: List<List<Int?>>, r: Int, c: Int): Boolean {
        if (b[r][c] == null) return false
        val leftFree = c == 0 || b[r][c - 1] == null
        val rightFree = c == 5 || b[r][c + 1] == null
        return leftFree || rightFree
    }

    Column(
        modifier = Modifier.widthIn(max = 580.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Matched" to "$matchedCount/12", "Remaining" to "${board.flatten().count { it != null }}", "Rule" to "Free Left or Right"))
        Text(
            if (won) "All carved Mahjong tiles matched!" else "Match identical ivory tiles that have an open left or right edge.",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (won) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.fillMaxWidth().height(minOf(maxHeight, 320.dp)),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF14352A),
                border = BorderStroke(1.5.dp, Color(0xFF285947))
            ) {
                Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in 0..3) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (c in 0..5) {
                                val tile = board[r][c]
                                val free = isFree(board, r, c)
                                val isSel = selected == (r to c)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            when {
                                                tile == null -> Color.Transparent
                                                free -> Color(0xFFFDFBF4)
                                                else -> Color(0xFFD6D0C4)
                                            }
                                        )
                                        .border(
                                            if (isSel) 2.5.dp else if (tile != null) 1.dp else 0.dp,
                                            if (isSel) VaultPalette.Gold else Color(0xFF94A3B8),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable(enabled = !won && tile != null && free) {
                                            val prev = selected
                                            if (prev == null) {
                                                selected = r to c
                                                store.playTap()
                                            } else if (prev == (r to c)) {
                                                selected = null
                                            } else if (board[prev.first][prev.second] == tile) {
                                                val nb = board.mapIndexed { ri, row ->
                                                    row.mapIndexed { ci, v ->
                                                        if ((ri to ci) == prev || (ri to ci) == (r to c)) null else v
                                                    }
                                                }
                                                board = nb
                                                selected = null
                                                matchedCount++
                                                store.playGood()
                                                if (nb.flatten().all { it == null }) {
                                                    won = true
                                                    store.recordWin(GameId.MAHJONG_PAIRS, score = 160)
                                                }
                                            } else {
                                                selected = r to c
                                                store.playError()
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (tile != null) {
                                        val (sym, col) = MAHJONG_GLYPHS[tile % MAHJONG_GLYPHS.size]
                                        Text(sym, fontSize = 24.sp, fontWeight = FontWeight.Black, color = col.copy(alpha = if (free) 1f else 0.55f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = { store.playTap(); seed++ },
            modifier = Modifier.height(36.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
        ) { Text("Shuffle Tiles", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
    }
}

// ==================== #47 YATZY 5-DICE VS BOT ====================
private enum class YatzySlot(val label: String) {
    ONES("Ones"), TWOS("Twos"), THREES("Threes"), FOURS("Fours"), FIVES("Fives"), SIXES("Sixes"),
    THREE_KIND("3 of a Kind"), FULL_HOUSE("Full House"), STRAIGHT("Straight"), YATZY("Yatzy (50)")
}

private fun scoreYatzy(slot: YatzySlot, dice: List<Int>): Int {
    val counts = dice.groupingBy { it }.eachCount()
    val sorted = dice.sorted().distinct()
    return when (slot) {
        YatzySlot.ONES -> dice.filter { it == 1 }.sum()
        YatzySlot.TWOS -> dice.filter { it == 2 }.sum()
        YatzySlot.THREES -> dice.filter { it == 3 }.sum()
        YatzySlot.FOURS -> dice.filter { it == 4 }.sum()
        YatzySlot.FIVES -> dice.filter { it == 5 }.sum()
        YatzySlot.SIXES -> dice.filter { it == 6 }.sum()
        YatzySlot.THREE_KIND -> if (counts.values.any { it >= 3 }) dice.sum() else 0
        YatzySlot.FULL_HOUSE -> if (counts.values.sorted() == listOf(2, 3)) 25 else 0
        YatzySlot.STRAIGHT -> if (sorted.size >= 4) 30 else 0
        YatzySlot.YATZY -> if (counts.values.any { it == 5 }) 50 else 0
    }
}

@Composable
fun YatzyDiceGame(state: TopGamesUiState, store: TopGamesStore) {
    var seed by remember { mutableStateOf(1) }
    var dice by remember(seed) { mutableStateOf(List(5) { Random(seed * 13 + it).nextInt(1, 7) }) }
    var held by remember(seed) { mutableStateOf(List(5) { false }) }
    var rollsLeft by remember(seed) { mutableStateOf(2) }
    var playerScores by remember(seed) { mutableStateOf<Map<YatzySlot, Int>>(emptyMap()) }
    var botScore by remember(seed) { mutableStateOf(0) }
    var finished by remember(seed) { mutableStateOf(false) }

    val playerTotal = playerScores.values.sum()

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("You" to "$playerTotal", "Thinking Bot" to "$botScore", "Rolls Left" to "$rollsLeft"))

        // 5 Dice Row
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            dice.forEachIndexed { idx, v ->
                val isHeld = held[idx]
                Surface(
                    onClick = {
                        store.playTap()
                        held = held.mapIndexed { i, h -> if (i == idx) !h else h }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isHeld) VaultPalette.Gold else Color(0xFFFDFBF7),
                    border = BorderStroke(2.dp, if (isHeld) Color.White else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.size(56.dp)
                ) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$v", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A))
                        if (isHeld) Text("HELD", fontSize = 8.sp, fontWeight = FontWeight.Black, color = Color(0xFF1E1B4B))
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (rollsLeft > 0 && !finished) {
                        dice = dice.mapIndexed { i, cur -> if (held[i]) cur else Random.nextInt(1, 7) }
                        rollsLeft--
                        store.playClack()
                    }
                },
                enabled = rollsLeft > 0 && !finished,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
            ) { Text("Roll Dice ($rollsLeft left)", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = { store.playTap(); seed++ },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("New Match", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }

        // Scorecard Grid (2 columns × 5 rows)
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                YatzySlot.entries.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { slot ->
                            val locked = playerScores[slot]
                            val preview = scoreYatzy(slot, dice)
                            Surface(
                                onClick = {
                                    if (locked != null || finished) return@Surface
                                    val nextMap = playerScores + (slot to preview)
                                    playerScores = nextMap
                                    // Bot rolls a turn and takes best score
                                    botScore += Random.nextInt(8, 24)
                                    // Reset dice for next turn
                                    dice = List(5) { Random.nextInt(1, 7) }
                                    held = List(5) { false }
                                    rollsLeft = 2
                                    store.playGood()
                                    if (nextMap.size == YatzySlot.entries.size) {
                                        finished = true
                                        val finalP = nextMap.values.sum()
                                        if (finalP >= botScore) {
                                            store.recordWin(GameId.YATZY_DICE, score = finalP, message = "You beat Bot $finalP – $botScore!")
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                shape = RoundedCornerShape(10.dp),
                                color = if (locked != null) VaultPalette.Emerald.copy(alpha = 0.16f) else MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, if (locked != null) VaultPalette.Emerald else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    Modifier.fillMaxSize().padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(slot.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        if (locked != null) "$locked" else "+$preview",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (locked != null) VaultPalette.Emerald else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== #48 BRICK BREAKER CHAIN (REAL-TIME ARCADE) ====================
private data class BrickBlock(val r: Int, val c: Int, val hp: Int, val color: Color)

@Composable
fun BrickBreakerGame(state: TopGamesUiState, store: TopGamesStore) {
    val cols = 6
    val rows = 6
    var wave by remember { mutableStateOf(1) }
    var score by remember { mutableStateOf(0) }
    var aimDeg by remember { mutableStateOf(-72f) } // -155.. -25 degrees upward
    var launching by remember { mutableStateOf(false) }
    var ballX by remember { mutableStateOf(0.5f) }
    var ballY by remember { mutableStateOf(0.92f) }
    var bricks by remember {
        mutableStateOf(
            listOf(
                BrickBlock(0, 0, 2, VaultPalette.Pink),
                BrickBlock(0, 2, 3, VaultPalette.Indigo),
                BrickBlock(0, 4, 2, VaultPalette.Sky),
                BrickBlock(1, 1, 1, VaultPalette.Emerald),
                BrickBlock(1, 3, 2, VaultPalette.Gold),
                BrickBlock(1, 5, 1, VaultPalette.Violet)
            )
        )
    }

    LaunchedEffect(launching) {
        if (!launching) return@LaunchedEffect
        val rad = aimDeg * (kotlin.math.PI / 180.0)
        var vx = (cos(rad) * 0.024).toFloat()
        var vy = (sin(rad) * 0.024).toFloat()
        var bx = ballX
        var by = ballY
        var curBricks = bricks
        var steps = 0
        while (steps < 260) {
            steps++
            bx += vx
            by += vy
            if (bx <= 0.03f || bx >= 0.97f) { vx = -vx; bx = bx.coerceIn(0.03f, 0.97f) }
            if (by <= 0.03f) { vy = -vy; by = 0.03f }
            // Check brick collision
            val cellW = 1f / cols
            val cellH = 0.65f / rows
            val hitIdx = curBricks.indexOfFirst { br ->
                val x0 = br.c * cellW; val x1 = x0 + cellW
                val y0 = 0.06f + br.r * cellH; val y1 = y0 + cellH
                bx in x0..x1 && by in y0..y1
            }
            if (hitIdx >= 0) {
                val hit = curBricks[hitIdx]
                vy = -vy
                score += 10
                store.playClack()
                curBricks = if (hit.hp <= 1) curBricks.filterIndexed { i, _ -> i != hitIdx }
                else curBricks.mapIndexed { i, b -> if (i == hitIdx) b.copy(hp = b.hp - 1) else b }
                bricks = curBricks
            }
            ballX = bx; ballY = by
            if (by >= 0.94f && vy > 0f) break
            delay(16L)
        }
        // Advance wave & drop new top bricks
        val palette = listOf(VaultPalette.Pink, VaultPalette.Sky, VaultPalette.Emerald, VaultPalette.Gold, VaultPalette.Violet)
        wave++
        val shifted = curBricks.map { it.copy(r = it.r + 1) }.filter { it.r < rows }
        val newTop = (0 until cols).filter { Random.nextBoolean() }.ifEmpty { listOf(2, 3) }.map { c ->
            BrickBlock(0, c, wave.coerceAtMost(5), palette[(wave + c) % palette.size])
        }
        bricks = shifted + newTop
        ballX = bx.coerceIn(0.15f, 0.85f)
        ballY = 0.92f
        store.updateBestScore(GameId.BRICK_BREAKER, score)
        if (wave % 5 == 0) store.recordWin(GameId.BRICK_BREAKER, score = score)
        launching = false
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Score" to "$score", "Wave" to "#$wave", "Bricks" to "${bricks.size}"))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 380.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF0A1022),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val cellW = size.width / cols
                    val cellH = (size.height * 0.65f) / rows
                    bricks.forEach { br ->
                        val left = br.c * cellW + 4f
                        val top = size.height * 0.06f + br.r * cellH + 4f
                        drawRoundRect(
                            color = br.color,
                            topLeft = Offset(left, top),
                            size = Size(cellW - 8f, cellH - 8f),
                            cornerRadius = CornerRadius(10f, 10f)
                        )
                    }
                    // Aim guideline when idle
                    if (!launching) {
                        val rad = aimDeg * (kotlin.math.PI / 180.0)
                        val start = Offset(ballX * size.width, ballY * size.height)
                        val end = Offset(start.x + (cos(rad) * 140).toFloat(), start.y + (sin(rad) * 140).toFloat())
                        drawLine(Color.White.copy(alpha = 0.45f), start, end, strokeWidth = 3f)
                    }
                    // Glowing ball
                    drawCircle(Color.White, radius = 9f, center = Offset(ballX * size.width, ballY * size.height))
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Aim", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Slider(
                value = aimDeg,
                onValueChange = { if (!launching) aimDeg = it },
                valueRange = -155f..-25f,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { if (!launching) { store.playTap(); launching = true } },
                enabled = !launching,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) { Text("Fire!", fontSize = 12.sp, fontWeight = FontWeight.Black) }
        }
    }
}

// ==================== #49 CLASSIC SNAKE (LIVE ARCADE LOOP) ====================
@Composable
fun ClassicSnakeGame(state: TopGamesUiState, store: TopGamesStore) {
    val dim = 12
    var running by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var snake by remember { mutableStateOf(listOf(6 to 6, 6 to 5, 6 to 4)) }
    var dir by remember { mutableStateOf(0 to 1) } // right
    var food by remember { mutableStateOf(3 to 8) }
    var score by remember { mutableStateOf(0) }

    fun resetSnake() {
        snake = listOf(6 to 6, 6 to 5, 6 to 4)
        dir = 0 to 1
        food = 3 to 8
        score = 0
        gameOver = false
        running = true
    }

    LaunchedEffect(running) {
        while (running && !gameOver) {
            delay(170L)
            val head = snake.first()
            val next = (head.first + dir.first) to (head.second + dir.second)
            if (next.first !in 0 until dim || next.second !in 0 until dim || next in snake.dropLast(1)) {
                gameOver = true
                running = false
                store.playError()
                store.updateBestScore(GameId.CLASSIC_SNAKE, score)
            } else {
                val ate = next == food
                val ns = if (ate) listOf(next) + snake else listOf(next) + snake.dropLast(1)
                snake = ns
                if (ate) {
                    score += 10
                    store.playGood()
                    val open = (0 until dim).flatMap { r -> (0 until dim).map { c -> r to c } }.filterNot { it in ns }
                    if (open.isEmpty()) {
                        running = false
                        store.recordWin(GameId.CLASSIC_SNAKE, score = score)
                    } else {
                        food = open[Random.nextInt(open.size)]
                    }
                    if (score > 0 && score % 50 == 0) store.updateBestScore(GameId.CLASSIC_SNAKE, score)
                }
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Score" to "$score", "Length" to "${snake.size}", "Best" to "${maxOf(score, store.statsFor(GameId.CLASSIC_SNAKE).bestScore)}"))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 350.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0B1F16),
                border = BorderStroke(1.5.dp, Color(0xFF1F4E3A))
            ) {
                Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (r in 0 until dim) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (c in 0 until dim) {
                                val cell = r to c
                                val isHead = cell == snake.first()
                                val isBody = cell in snake
                                val isFood = cell == food
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(if (isFood) 99.dp else 4.dp))
                                        .background(
                                            when {
                                                isHead -> Color(0xFF4ADE80)
                                                isBody -> VaultPalette.Emerald
                                                isFood -> VaultPalette.Coral
                                                else -> Color(0xFF112C20)
                                            }
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { if (dir != (0 to 1)) dir = 0 to -1; if (!running && !gameOver) running = true }) { Icon(Icons.Rounded.ArrowBack, "Left") }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalIconButton(onClick = { if (dir != (1 to 0)) dir = -1 to 0; if (!running && !gameOver) running = true }) { Icon(Icons.Rounded.ArrowUpward, "Up") }
                FilledTonalIconButton(onClick = { if (dir != (-1 to 0)) dir = 1 to 0; if (!running && !gameOver) running = true }) { Icon(Icons.Rounded.ArrowDownward, "Down") }
            }
            FilledTonalIconButton(onClick = { if (dir != (0 to -1)) dir = 0 to 1; if (!running && !gameOver) running = true }) { Icon(Icons.Rounded.ArrowForward, "Right") }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { store.playTap(); if (gameOver) resetSnake() else running = !running },
                modifier = Modifier.height(38.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) { Text(if (gameOver) "Play Again" else if (running) "Pause" else "Start", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #50 STACK TOWER (1-TAP REFLEX TIMING) ====================
private data class TowerSlab(val left: Float, val width: Float, val color: Color)

@Composable
fun StackTowerGame(state: TopGamesUiState, store: TopGamesStore) {
    val colors = listOf(VaultPalette.Sky, VaultPalette.Indigo, VaultPalette.Violet, VaultPalette.Pink, VaultPalette.Gold, VaultPalette.Emerald)
    var stack by remember { mutableStateOf(listOf(TowerSlab(0.22f, 0.56f, VaultPalette.Sky))) }
    var movingLeft by remember { mutableStateOf(0.05f) }
    var movingWidth by remember { mutableStateOf(0.56f) }
    var dir by remember { mutableStateOf(1f) }
    var running by remember { mutableStateOf(true) }
    var gameOver by remember { mutableStateOf(false) }
    var perfectStreak by remember { mutableStateOf(0) }

    LaunchedEffect(running, gameOver) {
        while (running && !gameOver) {
            val speed = (0.014f + stack.size * 0.0012f).coerceAtMost(0.034f)
            var next = movingLeft + dir * speed
            if (next + movingWidth >= 0.98f) { next = 0.98f - movingWidth; dir = -1f }
            if (next <= 0.02f) { next = 0.02f; dir = 1f }
            movingLeft = next
            delay(18L)
        }
    }

    fun dropSlab() {
        if (gameOver) {
            stack = listOf(TowerSlab(0.22f, 0.56f, VaultPalette.Sky))
            movingLeft = 0.05f
            movingWidth = 0.56f
            perfectStreak = 0
            gameOver = false
            running = true
            store.playTap()
            return
        }
        val top = stack.last()
        val overlapLeft = maxOf(top.left, movingLeft)
        val overlapRight = minOf(top.left + top.width, movingLeft + movingWidth)
        val overlapWidth = overlapRight - overlapLeft
        if (overlapWidth <= 0.03f) {
            gameOver = true
            running = false
            store.playError()
            store.updateBestScore(GameId.STACK_TOWER, stack.size - 1)
        } else {
            val isPerfect = abs(movingLeft - top.left) < 0.025f
            val finalLeft = if (isPerfect) top.left else overlapLeft
            val finalWidth = if (isPerfect) top.width else overlapWidth
            perfectStreak = if (isPerfect) perfectStreak + 1 else 0
            val nextColor = colors[stack.size % colors.size]
            val ns = stack + TowerSlab(finalLeft, finalWidth, nextColor)
            stack = ns
            movingWidth = finalWidth
            movingLeft = if (dir > 0) 0.03f else (0.97f - finalWidth).coerceAtLeast(0.03f)
            if (isPerfect) store.playGood() else store.playClack()
            val height = ns.size - 1
            store.updateBestScore(GameId.STACK_TOWER, height)
            if (height == 15) store.recordWin(GameId.STACK_TOWER, score = 200, message = "Stratosphere Reached! 15 Floors!")
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Floors" to "${stack.size - 1}",
                "Perfect" to "${perfectStreak}×",
                "Best" to "${maxOf(stack.size - 1, store.statsFor(GameId.STACK_TOWER).bestScore)}"
            )
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 380.dp)
            Surface(
                modifier = Modifier.size(side).clickable { dropSlab() },
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF0A1022),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val visible = stack.takeLast(11)
                    val slabH = size.height / 14f
                    visible.forEachIndexed { i, slab ->
                        val y = size.height - (i + 1) * slabH - 12f
                        drawRoundRect(
                            color = slab.color,
                            topLeft = Offset(slab.left * size.width, y),
                            size = Size(slab.width * size.width, slabH - 4f),
                            cornerRadius = CornerRadius(8f, 8f)
                        )
                    }
                    if (!gameOver) {
                        val moveY = size.height - (visible.size + 1) * slabH - 12f
                        drawRoundRect(
                            color = colors[stack.size % colors.size],
                            topLeft = Offset(movingLeft * size.width, moveY),
                            size = Size(movingWidth * size.width, slabH - 4f),
                            cornerRadius = CornerRadius(8f, 8f)
                        )
                    }
                }
            }
        }

        Button(
            onClick = { dropSlab() },
            modifier = Modifier.fillMaxWidth().height(42.dp),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(0.dp)
        ) {
            Text(
                if (gameOver) "Tower Fell at ${stack.size - 1} — Tap to Restart" else "TAP TO DROP SLAB",
                fontSize = 13.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}
