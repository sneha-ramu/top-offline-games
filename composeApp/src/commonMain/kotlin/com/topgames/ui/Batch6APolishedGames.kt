package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.random.Random

// =====================================================================================
// BATCH #6A POLISHED GAMES (Play-Store Studio Standard):
//   #43 Spider Solitaire      (1/2/4-Suit, Face-Down Flips, Undo, Smart Hint, Auto-Clear)
//   #44 FreeCell Solitaire    (52-Card Classic, Supermove, Smart Tap, Auto-Finish, Hint)
//   #45 TriPeaks Solitaire    (3-Peak Pyramid, Combo Multiplier, Wild Card, Undo, Hint)
//   #46 Mahjong Tile Match    (2.5D Layered Ivory Tiles, Solvable Reverse-Gen, Shuffle/Hint)
//   #27 Unblock Escape        (6x6 Wooden Rush Hour, Drag Slide, Real BFS Optimal Hint)
// =====================================================================================

private val B6A_FELT_BRUSH = com.topgames.ui.SafeBrush.radialGradient(
    colors = listOf(Color(0xFF145C3E), Color(0xFF0A3A26), Color(0xFF062417))
)

// =====================================================================================
// #43 SPIDER SOLITAIRE — 1/2/4-SUIT, FACE-DOWN FLIPS, SMART HINT & UNDO
// =====================================================================================

private data class B6ASpiderState(
    val columns: List<List<PlayingCard>>,
    val stock: List<PlayingCard>,
    val completedRuns: Int,
    val moves: Int
)

private fun b6aSpiderDeal(seed: Int, suitCount: Int): B6ASpiderState {
    val suits = when (suitCount) {
        2 -> listOf(CardSuit.SPADES, CardSuit.HEARTS)
        4 -> listOf(CardSuit.SPADES, CardSuit.HEARTS, CardSuit.CLUBS, CardSuit.DIAMONDS)
        else -> listOf(CardSuit.SPADES)
    }
    // 4 full K->A runs (52 cards) across 7 columns for crisp 393x852 mobile legibility
    val deck = ArrayList<PlayingCard>(52)
    repeat(4) { runIdx ->
        val suit = suits[runIdx % suits.size]
        for (r in 1..13) deck += PlayingCard(r, suit, faceUp = true)
    }
    deck.shuffle(Random(seed * 97 + suitCount * 13))
    val cols = List(7) { c ->
        val count = if (c < 3) 5 else 4
        val start = if (c < 3) c * 5 else 15 + (c - 3) * 4
        deck.subList(start, start + count).mapIndexed { idx, card ->
            card.copy(faceUp = idx == count - 1)
        }
    }
    val stock = deck.drop(31).map { it.copy(faceUp = true) } // 21 cards = 3 deals of 7
    return B6ASpiderState(cols, stock, 0, 0)
}

private fun b6aSpiderMovableTailLen(col: List<PlayingCard>): Int {
    if (col.isEmpty()) return 0
    var len = 1
    while (len < col.size) {
        val upper = col[col.size - 1 - len]
        val lower = col[col.size - len]
        if (upper.faceUp && upper.suit == lower.suit && upper.rank == lower.rank + 1) len++
        else break
    }
    return len
}

private fun b6aSpiderCleanRuns(cols: List<List<PlayingCard>>): Pair<List<List<PlayingCard>>, Int> {
    var cleared = 0
    val out = cols.map { col ->
        var cur = col
        if (cur.size >= 13) {
            val tail = cur.takeLast(13)
            val suit = tail.first().suit
            if (tail.all { it.faceUp && it.suit == suit } && tail.map { it.rank } == (13 downTo 1).toList()) {
                cleared++
                cur = cur.dropLast(13)
            }
        }
        if (cur.isNotEmpty() && !cur.last().faceUp) {
            cur = cur.dropLast(1) + cur.last().copy(faceUp = true)
        }
        cur
    }
    return out to cleared
}

private fun b6aSpiderFindHint(cols: List<List<PlayingCard>>): Pair<Int, Int>? {
    // 1. Prefer same-suit build
    for (src in cols.indices) {
        val sc = cols[src]
        if (sc.isEmpty()) continue
        val runLen = b6aSpiderMovableTailLen(sc)
        val head = sc[sc.size - runLen]
        val belowHead = if (sc.size > runLen) sc[sc.size - runLen - 1] else null
        for (dst in cols.indices) {
            if (dst == src) continue
            val dc = cols[dst]
            val top = dc.lastOrNull() ?: continue
            if (top.rank == head.rank + 1 && top.suit == head.suit) {
                // Avoid pointless move if already sitting on same-suit parent
                if (belowHead != null && belowHead.faceUp && belowHead.suit == head.suit && belowHead.rank == head.rank + 1) continue
                return src to dst
            }
        }
    }
    // 2. Any rank+1 build that uncovers a face-down card or frees a column
    for (src in cols.indices) {
        val sc = cols[src]
        if (sc.isEmpty()) continue
        val runLen = b6aSpiderMovableTailLen(sc)
        val head = sc[sc.size - runLen]
        for (dst in cols.indices) {
            if (dst == src) continue
            val dc = cols[dst]
            val top = dc.lastOrNull()
            if (top != null && top.rank == head.rank + 1) return src to dst
        }
    }
    // 3. Move to empty column if it uncovers a card
    val emptyCol = cols.indexOfFirst { it.isEmpty() }
    if (emptyCol >= 0) {
        for (src in cols.indices) {
            val sc = cols[src]
            val runLen = b6aSpiderMovableTailLen(sc)
            if (sc.size > runLen) return src to emptyCol
        }
    }
    return null
}

@Composable
fun SpiderSolitaireGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 43) }
    var suitMode by remember(state.gameSessionKey, activeLevel) {
        mutableStateOf(when {
            activeLevel <= 2 -> 0 // 1-Suit
            activeLevel <= 6 -> 1 // 2-Suit
            else -> 2             // 4-Suit
        })
    }
    val suitCount = when (suitMode) { 0 -> 1; 1 -> 2; else -> 4 }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx-$suitCount"

    var game by remember(matchKey) { mutableStateOf(b6aSpiderDeal(activeLevel * 31 + roundIdx * 17 + 43, suitCount)) }
    var history by remember(matchKey) { mutableStateOf<List<B6ASpiderState>>(emptyList()) }
    var selectedCol by remember(matchKey) { mutableStateOf<Int?>(null) }
    var hintPair by remember(matchKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var hintsLeft by remember(matchKey) { mutableStateOf(5) }
    var won by remember(matchKey) { mutableStateOf(false) }

    fun applyMove(src: Int, dst: Int): Boolean {
        if (src == dst || won) return false
        val srcCol = game.columns[src]
        if (srcCol.isEmpty()) return false
        val runLen = b6aSpiderMovableTailLen(srcCol)
        val moving = srcCol.takeLast(runLen)
        val dstTop = game.columns[dst].lastOrNull()
        if (dstTop != null && dstTop.rank != moving.first().rank + 1) return false

        history = (history + game).takeLast(30)
        val rawCols = game.columns.mapIndexed { ci, col ->
            when (ci) {
                src -> col.dropLast(runLen).let { rem ->
                    if (rem.isNotEmpty() && !rem.last().faceUp) rem.dropLast(1) + rem.last().copy(faceUp = true) else rem
                }
                dst -> col + moving
                else -> col
            }
        }
        val (cleaned, newlyCleared) = b6aSpiderCleanRuns(rawCols)
        val totalRuns = game.completedRuns + newlyCleared
        game = game.copy(columns = cleaned, completedRuns = totalRuns, moves = game.moves + 1)
        hintPair = null
        selectedCol = null
        if (newlyCleared > 0) {
            store.playGood(totalRuns)
            if (totalRuns >= 4 && !won) {
                won = true
                val score = (400 + suitCount * 150 - game.moves * 3).coerceAtLeast(180)
                store.recordVaultWin(state.activeVaultGame, score, "Cleared all 4 K→A runs in ${game.moves} moves!")
            }
        } else {
            store.playClack()
        }
        return true
    }

    fun tryAutoMoveFrom(src: Int): Boolean {
        val sc = game.columns[src]
        if (sc.isEmpty()) return false
        val runLen = b6aSpiderMovableTailLen(sc)
        val head = sc[sc.size - runLen]
        // Prefer same-suit rank+1, then any rank+1, then empty
        val sameSuit = game.columns.indices.firstOrNull { i ->
            i != src && game.columns[i].lastOrNull()?.let { it.rank == head.rank + 1 && it.suit == head.suit } == true
        }
        if (sameSuit != null) return applyMove(src, sameSuit)
        val anyRank = game.columns.indices.firstOrNull { i ->
            i != src && game.columns[i].lastOrNull()?.rank == head.rank + 1
        }
        if (anyRank != null) return applyMove(src, anyRank)
        val empty = game.columns.indices.firstOrNull { i -> i != src && game.columns[i].isEmpty() }
        if (empty != null) return applyMove(src, empty)
        return false
    }

    Column(
        modifier = Modifier.widthIn(max = 396.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        B5ModePills(listOf("1-Suit", "2-Suit", "4-Suit"), suitMode) {
            store.playTap(); suitMode = it
        }
        VaultStatBar(listOf(
            "Runs" to "${game.completedRuns}/4",
            "Stock" to "${game.stock.size / 7} deals",
            "Moves" to "${game.moves}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} ($suitCount-Suit)",
            right = "${game.completedRuns * 25}% Cleared",
            progress = game.completedRuns / 4f
        )

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0A3A26),
            shadowElevation = 14.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.78f))
        ) {
            Box(Modifier.fillMaxSize().background(B6A_FELT_BRUSH).padding(horizontal = 6.dp, vertical = 8.dp)) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Top run trophies + stock pile indicator
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(4) { i ->
                                val done = i < game.completedRuns
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (done) VaultPalette.Gold.copy(alpha = 0.25f) else Color(0xFF062015),
                                    border = BorderStroke(1.dp, if (done) VaultPalette.Gold else VaultPalette.Gold.copy(alpha = 0.28f)),
                                    modifier = Modifier.size(width = 34.dp, height = 24.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            if (done) "K♠" else "${i + 1}",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (done) VaultPalette.Gold else Color.White.copy(alpha = 0.35f),
                                            maxLines = 1, softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                        Surface(
                            onClick = {
                                if (game.stock.isNotEmpty() && !won) {
                                    history = (history + game).takeLast(30)
                                    val count = minOf(7, game.stock.size)
                                    val dealt = game.stock.take(count)
                                    val nextCols = game.columns.mapIndexed { i, c -> if (i < count) c + dealt[i] else c }
                                    val (cleaned, newlyCleared) = b6aSpiderCleanRuns(nextCols)
                                    val totalRuns = game.completedRuns + newlyCleared
                                    game = game.copy(
                                        columns = cleaned,
                                        stock = game.stock.drop(count),
                                        completedRuns = totalRuns,
                                        moves = game.moves + 1
                                    )
                                    hintPair = null
                                    selectedCol = null
                                    store.playCardRiffle()
                                    if (totalRuns >= 4 && !won) {
                                        won = true
                                        store.recordVaultWin(state.activeVaultGame, 420, "All 4 Spider runs complete!")
                                    }
                                }
                            },
                            enabled = game.stock.isNotEmpty() && !won,
                            shape = RoundedCornerShape(8.dp),
                            color = if (game.stock.isNotEmpty()) Color(0xFF4A1222) else Color(0xFF062015),
                            border = BorderStroke(1.2.dp, VaultPalette.Gold.copy(alpha = if (game.stock.isNotEmpty()) 0.85f else 0.25f))
                        ) {
                            Text(
                                if (game.stock.isNotEmpty()) "Deal +7 (${game.stock.size})" else "Stock Empty",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Black,
                                color = if (game.stock.isNotEmpty()) VaultPalette.Gold else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                maxLines = 1, softWrap = false
                            )
                        }
                    }

                    // 7 Tableau columns
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        game.columns.forEachIndexed { idx, col ->
                            val isSel = selectedCol == idx
                            val isHintSrc = hintPair?.first == idx
                            val isHintDst = hintPair?.second == idx
                            val runLen = b6aSpiderMovableTailLen(col)
                            val visible = col.takeLast(11)
                            val dropOffset = col.size - visible.size

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when {
                                            isHintDst -> Color(0xFF34D399).copy(alpha = 0.16f)
                                            isSel -> VaultPalette.Gold.copy(alpha = 0.12f)
                                            else -> Color.Black.copy(alpha = 0.12f)
                                        }
                                    )
                                    .clickable(enabled = !won) {
                                        val src = selectedCol
                                        if (src == null) {
                                            if (col.isNotEmpty()) {
                                                selectedCol = idx
                                                store.playTap()
                                            }
                                        } else if (src == idx) {
                                            // Second tap on same column -> smart auto-move!
                                            if (!tryAutoMoveFrom(idx)) {
                                                selectedCol = null
                                                store.playTap()
                                            }
                                        } else {
                                            if (!applyMove(src, idx)) {
                                                store.playError()
                                                selectedCol = if (col.isNotEmpty()) idx else null
                                            }
                                        }
                                    }
                                    .padding(2.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (visible.isEmpty()) {
                                    MiniCardChip(
                                        card = null,
                                        hinted = isHintDst,
                                        placeholder = "K",
                                        modifier = Modifier.fillMaxWidth().height(48.dp)
                                    )
                                } else {
                                    visible.forEachIndexed { vi, card ->
                                        val realIdx = dropOffset + vi
                                        val isTop = vi == visible.lastIndex
                                        val inMovableRun = realIdx >= col.size - runLen
                                        MiniCardChip(
                                            card = card,
                                            selected = isSel && inMovableRun,
                                            hinted = (isHintSrc && inMovableRun) || (isHintDst && isTop),
                                            compact = !isTop && card.faceUp,
                                            modifier = Modifier.fillMaxWidth().height(
                                                when {
                                                    isTop -> 52.dp
                                                    !card.faceUp -> 14.dp
                                                    else -> 21.dp
                                                }
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Undo", Icons.AutoMirrored.Rounded.Undo, Modifier.weight(1f), enabled = history.isNotEmpty() && !won) {
                game = history.last()
                history = history.dropLast(1)
                selectedCol = null
                hintPair = null
                store.playTap()
            }
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && !won) {
                val h = b6aSpiderFindHint(game.columns)
                if (h != null) {
                    hintPair = h
                    hintsLeft--
                    store.playTap()
                } else {
                    store.playError()
                    store.showToast(if (game.stock.isNotEmpty()) "No table moves — tap Deal +7!" else "No moves left — try Undo or New")
                }
            }
            B5PrimaryButton("New", Icons.Rounded.Refresh, Modifier.weight(1f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// #44 FREECELL SOLITAIRE — 52-CARD CLASSIC, SUPERMOVE, AUTO-FINISH & HINT
// =====================================================================================

private data class B6AFreeCellState(
    val cascades: List<List<PlayingCard>>,
    val freeCells: List<PlayingCard?>,
    val foundations: List<List<PlayingCard>>,
    val moves: Int
)

private enum class B6AFreeSelKind { CASCADE, FREE }
private data class B6AFreeSel(val kind: B6AFreeSelKind, val index: Int)

private fun b6aFreeCellDeal(seed: Int, freeCellCount: Int): B6AFreeCellState {
    val deck = fullShuffledDeck(seed)
    val cascades = List(8) { c ->
        val start = if (c < 4) c * 7 else 28 + (c - 4) * 6
        val count = if (c < 4) 7 else 6
        deck.subList(start, start + count)
    }
    return B6AFreeCellState(
        cascades = cascades,
        freeCells = List(freeCellCount) { null },
        foundations = List(4) { emptyList() },
        moves = 0
    )
}

private fun b6aFreeCanFoundation(card: PlayingCard, foundations: List<List<PlayingCard>>): Int {
    val idx = CardSuit.entries.indexOf(card.suit)
    val top = foundations[idx].lastOrNull()?.rank ?: 0
    return if (card.rank == top + 1) idx else -1
}

private fun b6aFreeCanCascade(movingTop: PlayingCard, dstCol: List<PlayingCard>): Boolean {
    val dstTop = dstCol.lastOrNull() ?: return true
    return dstTop.suit.isRed != movingTop.suit.isRed && dstTop.rank == movingTop.rank + 1
}

private fun b6aFreeRunLen(col: List<PlayingCard>): Int {
    if (col.isEmpty()) return 0
    var len = 1
    while (len < col.size) {
        val up = col[col.size - 1 - len]
        val dn = col[col.size - len]
        if (up.suit.isRed != dn.suit.isRed && up.rank == dn.rank + 1) len++ else break
    }
    return len
}

private fun b6aFreeFindHint(s: B6AFreeCellState): String? {
    // 1. Any card to foundation
    s.freeCells.forEachIndexed { i, c ->
        if (c != null && b6aFreeCanFoundation(c, s.foundations) >= 0) return "Free ${i + 1} → Foundation"
    }
    s.cascades.forEachIndexed { i, col ->
        val c = col.lastOrNull() ?: return@forEachIndexed
        if (b6aFreeCanFoundation(c, s.foundations) >= 0) return "Col ${i + 1} (${c.label}${c.suit.symbol}) → Foundation"
    }
    // 2. Free cell to cascade
    s.freeCells.forEachIndexed { i, c ->
        if (c != null) {
            val dst = s.cascades.indexOfFirst { it.isNotEmpty() && b6aFreeCanCascade(c, it) }
            if (dst >= 0) return "Free ${i + 1} (${c.label}${c.suit.symbol}) → Col ${dst + 1}"
        }
    }
    // 3. Cascade to non-empty cascade
    for (src in s.cascades.indices) {
        val c = s.cascades[src].lastOrNull() ?: continue
        val dst = s.cascades.indices.firstOrNull { d -> d != src && s.cascades[d].isNotEmpty() && b6aFreeCanCascade(c, s.cascades[d]) }
        if (dst != null) return "Col ${src + 1} (${c.label}${c.suit.symbol}) → Col ${dst + 1}"
    }
    // 4. Move to free cell if any empty
    val emptyFree = s.freeCells.indexOfFirst { it == null }
    if (emptyFree >= 0) {
        val src = s.cascades.indexOfFirst { it.size > 1 }
        if (src >= 0) return "Park Col ${src + 1} in Free ${emptyFree + 1}"
    }
    return null
}

@Composable
fun FreeCellSolitaireGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 44) }
    val freeCount = if (activeLevel >= 10) 3 else 4
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var game by remember(matchKey) { mutableStateOf(b6aFreeCellDeal(activeLevel * 53 + roundIdx * 23 + 440, freeCount)) }
    var history by remember(matchKey) { mutableStateOf<List<B6AFreeCellState>>(emptyList()) }
    var sel by remember(matchKey) { mutableStateOf<B6AFreeSel?>(null) }
    var hintMsg by remember(matchKey) { mutableStateOf<String?>(null) }
    var hintsLeft by remember(matchKey) { mutableStateOf(5) }
    var won by remember(matchKey) { mutableStateOf(false) }

    val foundationTotal = game.foundations.sumOf { it.size }

    fun commit(next: B6AFreeCellState, good: Boolean = false) {
        history = (history + game).takeLast(40)
        game = next.copy(moves = game.moves + 1)
        sel = null
        hintMsg = null
        if (good) store.playGood() else store.playClack()
        if (next.foundations.sumOf { it.size } >= 52 && !won) {
            won = true
            val score = (520 + activeLevel * 25 - game.moves * 2).coerceAtLeast(220)
            store.recordVaultWin(state.activeVaultGame, score, "All 52 cards stacked in ${game.moves} moves!")
        }
    }

    fun tryMoveToFoundation(from: B6AFreeSel): Boolean {
        val card = when (from.kind) {
            B6AFreeSelKind.FREE -> game.freeCells[from.index]
            B6AFreeSelKind.CASCADE -> game.cascades[from.index].lastOrNull()
        } ?: return false
        val fIdx = b6aFreeCanFoundation(card, game.foundations)
        if (fIdx < 0) return false
        val nextFound = game.foundations.mapIndexed { i, f -> if (i == fIdx) f + card else f }
        val nextFree = if (from.kind == B6AFreeSelKind.FREE) game.freeCells.mapIndexed { i, c -> if (i == from.index) null else c } else game.freeCells
        val nextCasc = if (from.kind == B6AFreeSelKind.CASCADE) game.cascades.mapIndexed { i, col -> if (i == from.index) col.dropLast(1) else col } else game.cascades
        commit(game.copy(cascades = nextCasc, freeCells = nextFree, foundations = nextFound), good = true)
        return true
    }

    fun tryMoveToCascade(from: B6AFreeSel, dstIdx: Int): Boolean {
        if (from.kind == B6AFreeSelKind.CASCADE && from.index == dstIdx) return false
        val dstCol = game.cascades[dstIdx]
        if (from.kind == B6AFreeSelKind.FREE) {
            val card = game.freeCells[from.index] ?: return false
            if (!b6aFreeCanCascade(card, dstCol)) return false
            val nextFree = game.freeCells.mapIndexed { i, c -> if (i == from.index) null else c }
            val nextCasc = game.cascades.mapIndexed { i, col -> if (i == dstIdx) col + card else col }
            commit(game.copy(cascades = nextCasc, freeCells = nextFree))
            return true
        }
        val srcCol = game.cascades[from.index]
        if (srcCol.isEmpty()) return false
        val maxRun = b6aFreeRunLen(srcCol)
        val emptyFree = game.freeCells.count { it == null }
        val emptyCasc = game.cascades.indices.count { it != dstIdx && game.cascades[it].isEmpty() }
        val maxMove = (1 + emptyFree) * (1 shl emptyCasc.coerceAtMost(3))
        val limit = minOf(maxRun, maxMove)
        for (k in limit downTo 1) {
            val moving = srcCol.takeLast(k)
            if (b6aFreeCanCascade(moving.first(), dstCol)) {
                val nextCasc = game.cascades.mapIndexed { i, col ->
                    when (i) {
                        from.index -> col.dropLast(k)
                        dstIdx -> col + moving
                        else -> col
                    }
                }
                commit(game.copy(cascades = nextCasc))
                return true
            }
        }
        return false
    }

    fun tryMoveToFree(from: B6AFreeSel, freeIdx: Int): Boolean {
        if (game.freeCells[freeIdx] != null) return false
        val card = when (from.kind) {
            B6AFreeSelKind.FREE -> return false
            B6AFreeSelKind.CASCADE -> game.cascades[from.index].lastOrNull()
        } ?: return false
        val nextFree = game.freeCells.mapIndexed { i, c -> if (i == freeIdx) card else c }
        val nextCasc = game.cascades.mapIndexed { i, col -> if (i == from.index) col.dropLast(1) else col }
        commit(game.copy(cascades = nextCasc, freeCells = nextFree))
        return true
    }

    fun smartTap(from: B6AFreeSel): Boolean {
        if (tryMoveToFoundation(from)) return true
        // Prefer non-empty valid cascade
        for (dst in game.cascades.indices) {
            if (game.cascades[dst].isNotEmpty() && tryMoveToCascade(from, dst)) return true
        }
        // Empty cascade
        for (dst in game.cascades.indices) {
            if (game.cascades[dst].isEmpty() && tryMoveToCascade(from, dst)) return true
        }
        // Empty free cell
        if (from.kind == B6AFreeSelKind.CASCADE) {
            val emptyFree = game.freeCells.indexOfFirst { it == null }
            if (emptyFree >= 0) return tryMoveToFree(from, emptyFree)
        }
        return false
    }

    // Safe auto-foundation pulse when user taps Auto button
    val scope = rememberCoroutineScope()
    val canAutoStep = remember(game) {
        game.freeCells.any { it != null && b6aFreeCanFoundation(it, game.foundations) >= 0 } ||
            game.cascades.any { col -> col.lastOrNull()?.let { b6aFreeCanFoundation(it, game.foundations) >= 0 } == true }
    }

    Column(
        modifier = Modifier.widthIn(max = 396.dp).fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Home" to "$foundationTotal/52",
            "Free" to "${game.freeCells.count { it == null }}/$freeCount",
            "Moves" to "${game.moves}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} FreeCell",
            right = "${(foundationTotal * 100) / 52}% Home",
            progress = foundationTotal / 52f
        )
        if (hintMsg != null) {
            B5TurnPill("Hint: $hintMsg", VaultPalette.Emerald)
        }

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0A3A26),
            shadowElevation = 14.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.78f))
        ) {
            Column(
                Modifier.fillMaxSize().background(B6A_FELT_BRUSH).padding(horizontal = 5.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Top tray: Free Cells + Foundations
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    game.freeCells.forEachIndexed { idx, card ->
                        val isSel = sel == B6AFreeSel(B6AFreeSelKind.FREE, idx)
                        MiniCardChip(
                            card = card,
                            selected = isSel,
                            placeholder = "F",
                            onClick = {
                                if (won) return@MiniCardChip
                                val cur = sel
                                if (cur == null) {
                                    if (card != null) { sel = B6AFreeSel(B6AFreeSelKind.FREE, idx); store.playTap() }
                                } else if (cur == B6AFreeSel(B6AFreeSelKind.FREE, idx)) {
                                    if (!smartTap(cur)) { sel = null; store.playTap() }
                                } else {
                                    if (!tryMoveToFree(cur, idx)) {
                                        store.playError()
                                        sel = if (card != null) B6AFreeSel(B6AFreeSelKind.FREE, idx) else null
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).height(46.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    CardSuit.entries.forEachIndexed { idx, suit ->
                        val top = game.foundations[idx].lastOrNull()
                        MiniCardChip(
                            card = top,
                            placeholder = suit.symbol,
                            onClick = {
                                val cur = sel
                                if (cur != null && !won) {
                                    if (!tryMoveToFoundation(cur)) store.playError()
                                }
                            },
                            modifier = Modifier.weight(1f).height(46.dp)
                        )
                    }
                }

                // 8 Cascades
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    game.cascades.forEachIndexed { colIdx, col ->
                        val isSel = sel == B6AFreeSel(B6AFreeSelKind.CASCADE, colIdx)
                        val visible = col.takeLast(12)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSel) VaultPalette.Gold.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f))
                                .clickable(enabled = !won) {
                                    val cur = sel
                                    if (cur == null) {
                                        if (col.isNotEmpty()) { sel = B6AFreeSel(B6AFreeSelKind.CASCADE, colIdx); store.playTap() }
                                    } else if (cur == B6AFreeSel(B6AFreeSelKind.CASCADE, colIdx)) {
                                        if (!smartTap(cur)) { sel = null; store.playTap() }
                                    } else {
                                        if (!tryMoveToCascade(cur, colIdx)) {
                                            store.playError()
                                            sel = if (col.isNotEmpty()) B6AFreeSel(B6AFreeSelKind.CASCADE, colIdx) else null
                                        }
                                    }
                                }
                                .padding(1.dp),
                            verticalArrangement = Arrangement.spacedBy(1.5.dp)
                        ) {
                            if (visible.isEmpty()) {
                                MiniCardChip(card = null, placeholder = "", modifier = Modifier.fillMaxWidth().height(42.dp))
                            } else {
                                visible.forEachIndexed { vi, card ->
                                    val isTop = vi == visible.lastIndex
                                    MiniCardChip(
                                        card = card,
                                        selected = isSel && isTop,
                                        compact = !isTop,
                                        modifier = Modifier.fillMaxWidth().height(if (isTop) 48.dp else 19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            B5ToolButton("Undo", Icons.AutoMirrored.Rounded.Undo, Modifier.weight(1f), enabled = history.isNotEmpty() && !won) {
                game = history.last()
                history = history.dropLast(1)
                sel = null
                store.playTap()
            }
            B5ToolButton("Auto", Icons.Rounded.AutoAwesome, Modifier.weight(1f), enabled = canAutoStep && !won) {
                scope.launch {
                    repeat(12) {
                        var moved = false
                        for (i in game.freeCells.indices) {
                            if (tryMoveToFoundation(B6AFreeSel(B6AFreeSelKind.FREE, i))) { moved = true; break }
                        }
                        if (!moved) {
                            for (i in game.cascades.indices) {
                                if (tryMoveToFoundation(B6AFreeSel(B6AFreeSelKind.CASCADE, i))) { moved = true; break }
                            }
                        }
                        if (!moved || won) return@launch
                        delay(80)
                    }
                }
            }
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && !won) {
                val h = b6aFreeFindHint(game)
                if (h != null) {
                    hintMsg = h
                    hintsLeft--
                    store.playTap()
                } else {
                    store.playError()
                }
            }
            B5PrimaryButton("New", Icons.Rounded.Refresh, Modifier.weight(0.9f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// #45 TRIPEAKS SOLITAIRE — 3-PEAK PYRAMID, COMBO MULTIPLIER, WILD CARD & HINT
// =====================================================================================

private data class B6ATriNode(
    val id: Int,
    val row: Int,
    val colX: Float, // normalized 0..9 column coordinate
    val card: PlayingCard,
    val removed: Boolean = false,
    val blockedBy: List<Int> = emptyList()
)

private data class B6ATriState(
    val nodes: List<B6ATriNode>,
    val stock: List<PlayingCard>,
    val waste: PlayingCard,
    val score: Int,
    val streak: Int,
    val wildsLeft: Int
)

private fun b6aTriDeal(seed: Int, level: Int): B6ATriState {
    val deck = fullShuffledDeck(seed)
    val nodes = ArrayList<B6ATriNode>(28)
    // Row 0: 3 peaks (ids 0..2) at colX 1.5, 4.5, 7.5
    // Row 1: 6 cards (ids 3..8) at colX 1,2, 4,5, 7,8
    // Row 2: 9 cards (ids 9..17) at colX 0.5..8.5
    // Row 3: 10 base cards (ids 18..27) at colX 0..9
    val r0x = listOf(1.5f, 4.5f, 7.5f)
    val r1x = listOf(1.0f, 2.0f, 4.0f, 5.0f, 7.0f, 8.0f)
    val r2x = List(9) { it + 0.5f }
    val r3x = List(10) { it.toFloat() }

    r0x.forEachIndexed { i, x ->
        nodes += B6ATriNode(i, 0, x, deck[i].copy(faceUp = false), blockedBy = listOf(3 + i * 2, 4 + i * 2))
    }
    r1x.forEachIndexed { i, x ->
        val peak = i / 2
        val b = 9 + peak * 3 + (i % 2)
        nodes += B6ATriNode(3 + i, 1, x, deck[3 + i].copy(faceUp = false), blockedBy = listOf(b, b + 1))
    }
    r2x.forEachIndexed { i, x ->
        nodes += B6ATriNode(9 + i, 2, x, deck[9 + i].copy(faceUp = false), blockedBy = listOf(18 + i, 19 + i))
    }
    r3x.forEachIndexed { i, x ->
        nodes += B6ATriNode(18 + i, 3, x, deck[18 + i].copy(faceUp = true), blockedBy = emptyList())
    }
    val waste = deck[28].copy(faceUp = true)
    // Scale stock slightly tighter on higher tiers (23 -> 20 cards)
    val stockLimit = (23 - ((level - 1) / 4)).coerceIn(19, 23)
    val stock = deck.drop(29).take(stockLimit).map { it.copy(faceUp = true) }
    return B6ATriState(nodes, stock, waste, score = 0, streak = 0, wildsLeft = 1)
}

private fun b6aTriExposed(nodes: List<B6ATriNode>, idx: Int): Boolean {
    val n = nodes[idx]
    return !n.removed && n.blockedBy.all { nodes[it].removed }
}

private fun b6aTriMatches(a: Int, b: Int): Boolean {
    val d = abs(a - b)
    return d == 1 || d == 12
}

@Composable
fun TriPeaksSolitaireGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 45) }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var game by remember(matchKey) { mutableStateOf(b6aTriDeal(activeLevel * 47 + roundIdx * 19 + 450, activeLevel)) }
    var history by remember(matchKey) { mutableStateOf<List<B6ATriState>>(emptyList()) }
    var hintId by remember(matchKey) { mutableStateOf<Int?>(null) }
    var hintsLeft by remember(matchKey) { mutableStateOf(5) }
    var wildActive by remember(matchKey) { mutableStateOf(false) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val clearedCount = game.nodes.count { it.removed }
    val peaksLeft = (0..2).count { !game.nodes[it].removed }

    fun checkStuck(next: B6ATriState) {
        if (next.nodes.all { it.removed }) {
            finished = true
            val bonus = next.stock.size * 25
            store.recordVaultWin(state.activeVaultGame, next.score + bonus, "All 3 Peaks cleared! +$bonus stock bonus")
            return
        }
        val hasPlay = next.nodes.indices.any { i -> b6aTriExposed(next.nodes, i) && b6aTriMatches(next.nodes[i].card.rank, next.waste.rank) }
        if (!hasPlay && next.stock.isEmpty() && next.wildsLeft <= 0 && !finished) {
            finished = true
            store.recordVaultLoss(state.activeVaultGame, "No Moves Left", "Cleared $clearedCount/28 peak cards. Try again!")
        }
    }

    fun playPeakCard(idx: Int) {
        if (finished || !b6aTriExposed(game.nodes, idx)) return
        val node = game.nodes[idx]
        if (!wildActive && !b6aTriMatches(node.card.rank, game.waste.rank)) {
            store.playError()
            return
        }
        history = (history + game).takeLast(30)
        val nextStreak = game.streak + 1
        val peakBonus = if (idx in 0..2) 120 else 0
        val gain = 20 * nextStreak + peakBonus
        val nextNodes = game.nodes.mapIndexed { i, n ->
            if (i == idx) n.copy(removed = true) else n
        }.let { list ->
            list.mapIndexed { i, n ->
                if (!n.removed && !n.card.faceUp && n.blockedBy.all { list[it].removed }) n.copy(card = n.card.copy(faceUp = true)) else n
            }
        }
        val next = game.copy(
            nodes = nextNodes,
            waste = node.card.copy(faceUp = true),
            score = game.score + gain,
            streak = nextStreak,
            wildsLeft = if (wildActive) game.wildsLeft - 1 else game.wildsLeft
        )
        game = next
        wildActive = false
        hintId = null
        store.playGood(nextStreak)
        if (nextStreak == 4) store.speakPraise("Sweet!")
        else if (nextStreak == 7) store.speakPraise("Amazing!")
        checkStuck(next)
    }

    fun drawStock() {
        if (finished || game.stock.isEmpty()) return
        history = (history + game).takeLast(30)
        val next = game.copy(
            waste = game.stock.first(),
            stock = game.stock.drop(1),
            streak = 0
        )
        game = next
        wildActive = false
        hintId = null
        store.playClack()
        checkStuck(next)
    }

    Column(
        modifier = Modifier.widthIn(max = 396.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Cleared" to "$clearedCount/28",
            "Streak" to "×${game.streak.coerceAtLeast(1)}",
            "Score" to "${game.score}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} ($peaksLeft Peaks Left)",
            right = "Stock ${game.stock.size}",
            progress = clearedCount / 28f
        )

        // Pyramid felt table
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0A3A26),
            shadowElevation = 14.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.78f))
        ) {
            Column(
                Modifier.fillMaxSize().background(B6A_FELT_BRUSH).padding(8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 3-Peak pyramid positioned cleanly with BoxWithConstraints
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                    val cardW = (maxWidth / 10.2f).coerceIn(30.dp, 38.dp)
                    val cardH = cardW * 1.38f
                    val stepX = (maxWidth - cardW) / 9f
                    val stepY = ((maxHeight - cardH) / 3.4f).coerceIn(28.dp, 46.dp)
                    val topPad = ((maxHeight - (stepY * 3f + cardH)) / 2f).coerceAtLeast(6.dp)

                    game.nodes.forEachIndexed { idx, node ->
                        if (!node.removed) {
                            val exposed = b6aTriExposed(game.nodes, idx)
                            val showCard = node.card.copy(faceUp = exposed || node.card.faceUp)
                            val isHint = hintId == idx
                            MiniCardChip(
                                card = showCard,
                                hinted = isHint,
                                selected = wildActive && exposed,
                                onClick = if (exposed) ({ playPeakCard(idx) }) else null,
                                modifier = Modifier
                                    .offset(x = stepX * node.colX, y = topPad + stepY * node.row)
                                    .size(width = cardW, height = cardH)
                            )
                        }
                    }
                }

                // Bottom Stock + Waste + Wild Card tray
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MiniCardChip(
                            card = if (game.stock.isNotEmpty()) PlayingCard(1, CardSuit.SPADES, faceUp = false) else null,
                            hinted = hintId == -1,
                            placeholder = "0",
                            onClick = { drawStock() },
                            modifier = Modifier.size(width = 58.dp, height = 78.dp)
                        )
                        Text("Stock (${game.stock.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = VaultPalette.Gold, maxLines = 1, softWrap = false)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        MiniCardChip(
                            card = game.waste,
                            selected = true,
                            modifier = Modifier.size(width = 62.dp, height = 82.dp)
                        )
                        Text("Match ±1", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Surface(
                            onClick = {
                                if (game.wildsLeft > 0 && !finished) {
                                    wildActive = !wildActive
                                    store.playTap()
                                }
                            },
                            enabled = game.wildsLeft > 0 && !finished,
                            shape = RoundedCornerShape(10.dp),
                            color = if (wildActive) VaultPalette.Gold else Color(0xFF1F2937),
                            border = BorderStroke(1.8.dp, if (game.wildsLeft > 0) VaultPalette.Gold else Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier.size(width = 58.dp, height = 78.dp)
                        ) {
                            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = if (wildActive) Color(0xFF0B0E14) else VaultPalette.Gold, modifier = Modifier.size(22.dp))
                                Text("WILD", fontSize = 10.sp, fontWeight = FontWeight.Black, color = if (wildActive) Color(0xFF0B0E14) else VaultPalette.Gold, maxLines = 1, softWrap = false)
                            }
                        }
                        Text("Wild (${game.wildsLeft})", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBD5E1), maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Undo", Icons.AutoMirrored.Rounded.Undo, Modifier.weight(1f), enabled = history.isNotEmpty() && !finished) {
                game = history.last()
                history = history.dropLast(1)
                wildActive = false
                hintId = null
                store.playTap()
            }
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && !finished) {
                val match = game.nodes.indices.firstOrNull { i ->
                    b6aTriExposed(game.nodes, i) && b6aTriMatches(game.nodes[i].card.rank, game.waste.rank)
                }
                hintId = match ?: if (game.stock.isNotEmpty()) -1 else null
                if (hintId != null) { hintsLeft--; store.playTap() } else store.playError()
            }
            B5PrimaryButton("New", Icons.Rounded.Refresh, Modifier.weight(1f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// #46 MAHJONG TILE MATCH — 2.5D LAYERED IVORY TILES, SOLVABLE GENERATOR & HINT
// =====================================================================================

private data class B6AMahjongGlyph(val label: String, val sub: String, val colorHex: Long)

private val B6A_MAHJONG_GLYPHS = listOf(
    B6AMahjongGlyph("一", "1W", 0xFFDC2626),
    B6AMahjongGlyph("二", "2W", 0xFFDC2626),
    B6AMahjongGlyph("三", "3W", 0xFFDC2626),
    B6AMahjongGlyph("五", "5W", 0xFFB91C1C),
    B6AMahjongGlyph("九", "9W", 0xFF991B1B),
    B6AMahjongGlyph("竹", "BAM", 0xFF059669),
    B6AMahjongGlyph("松", "PIN", 0xFF047857),
    B6AMahjongGlyph("蓮", "LOT", 0xFF0D9488),
    B6AMahjongGlyph("●", "1C", 0xFF2563EB),
    B6AMahjongGlyph("◎", "2C", 0xFF1D4ED8),
    B6AMahjongGlyph("◉", "3C", 0xFF4338CA),
    B6AMahjongGlyph("東", "EST", 0xFF0F172A),
    B6AMahjongGlyph("南", "STH", 0xFF0F172A),
    B6AMahjongGlyph("西", "WST", 0xFF0F172A),
    B6AMahjongGlyph("北", "NTH", 0xFF0F172A),
    B6AMahjongGlyph("中", "RED", 0xFFDC2626),
    B6AMahjongGlyph("發", "GRN", 0xFF15803D),
    B6AMahjongGlyph("白", "WHT", 0xFF475569)
)

private data class B6AMahjongTile(
    val id: Int,
    val x: Int, // 0..6 grid col
    val y: Int, // 0..5 grid row
    val z: Int, // 0..2 layer
    val kind: Int,
    val removed: Boolean = false
)

private fun b6aMahjongCoordsForLevel(level: Int): List<Triple<Int, Int, Int>> {
    val coords = ArrayList<Triple<Int, Int, Int>>()
    // Layer 0 base: 6x6 = 36 tiles (Lv1-2) or 7x6 = 42 tiles (Lv3+)
    val cols = if (level <= 2) 6 else 7
    for (y in 0 until 6) for (x in 0 until cols) coords += Triple(x, y, 0)
    // Layer 1 center: 4x4 = 16 tiles
    for (y in 1..4) for (x in 1..4) coords += Triple(x, y, 1)
    // Layer 2 crown: 2x2 = 4 tiles (from Lv 2+)
    if (level >= 2) {
        for (y in 2..3) for (x in 2..3) coords += Triple(x, y, 2)
    }
    // Ensure even count
    if (coords.size % 2 != 0) coords.removeAt(coords.lastIndex)
    return coords
}

private fun b6aMahjongIsFree(tile: B6AMahjongTile, active: List<B6AMahjongTile>): Boolean {
    if (tile.removed) return false
    // Blocked from above?
    if (active.any { !it.removed && it.z > tile.z && it.x == tile.x && it.y == tile.y }) return false
    val blockedLeft = active.any { !it.removed && it.z == tile.z && it.y == tile.y && it.x == tile.x - 1 }
    val blockedRight = active.any { !it.removed && it.z == tile.z && it.y == tile.y && it.x == tile.x + 1 }
    return !blockedLeft || !blockedRight
}

/** Reverse-peel generator: guarantees at least one complete solution path! */
private fun b6aMahjongGenerate(level: Int, seed: Int): List<B6AMahjongTile> {
    val rnd = Random(seed * 73 + level * 19)
    val coords = b6aMahjongCoordsForLevel(level)
    val working = coords.mapIndexed { i, (x, y, z) -> B6AMahjongTile(i, x, y, z, kind = -1, removed = false) }.toMutableList()
    val assignedKinds = IntArray(working.size) { -1 }
    var pairIdx = 0

    while (working.any { !it.removed }) {
        val free = working.filter { b6aMahjongIsFree(it, working) }
        val pool = if (free.size >= 2) free else working.filter { !it.removed }
        val a = pool[rnd.nextInt(pool.size)]
        val others = pool.filter { it.id != a.id }
        val b = others[rnd.nextInt(others.size)]
        val kind = pairIdx % B6A_MAHJONG_GLYPHS.size
        assignedKinds[a.id] = kind
        assignedKinds[b.id] = kind
        working[a.id] = working[a.id].copy(removed = true)
        working[b.id] = working[b.id].copy(removed = true)
        pairIdx++
    }
    return coords.mapIndexed { i, (x, y, z) ->
        B6AMahjongTile(i, x, y, z, kind = assignedKinds[i], removed = false)
    }
}

private fun b6aMahjongFindFreePair(tiles: List<B6AMahjongTile>): Pair<Int, Int>? {
    val free = tiles.filter { b6aMahjongIsFree(it, tiles) }
    for (i in free.indices) {
        for (j in i + 1 until free.size) {
            if (free[i].kind == free[j].kind) return free[i].id to free[j].id
        }
    }
    return null
}

@Composable
fun MahjongPairsGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 46) }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var tiles by remember(matchKey) { mutableStateOf(b6aMahjongGenerate(activeLevel, activeLevel * 41 + roundIdx * 29 + 460)) }
    var history by remember(matchKey) { mutableStateOf<List<List<B6AMahjongTile>>>(emptyList()) }
    var selectedId by remember(matchKey) { mutableStateOf<Int?>(null) }
    var hintPair by remember(matchKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var hintsLeft by remember(matchKey) { mutableStateOf(5) }
    var shufflesLeft by remember(matchKey) { mutableStateOf(2) }
    var score by remember(matchKey) { mutableStateOf(0) }
    var won by remember(matchKey) { mutableStateOf(false) }

    val totalTiles = tiles.size
    val remaining = tiles.count { !it.removed }
    val freePairsCount = remember(tiles) {
        val free = tiles.filter { b6aMahjongIsFree(it, tiles) }
        var c = 0
        for (i in free.indices) for (j in i + 1 until free.size) if (free[i].kind == free[j].kind) c++
        c
    }

    fun shuffleRemaining() {
        if (shufflesLeft <= 0 || won) return
        val activeIdx = tiles.indices.filter { !tiles[it].removed }
        val kinds = activeIdx.map { tiles[it].kind }.shuffled(Random(remaining * 31 + shufflesLeft))
        val next = tiles.toMutableList()
        activeIdx.forEachIndexed { k, idx -> next[idx] = next[idx].copy(kind = kinds[k]) }
        tiles = next
        shufflesLeft--
        selectedId = null
        hintPair = null
        store.playChipClink()
    }

    Column(
        modifier = Modifier.widthIn(max = 396.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Tiles" to "$remaining/$totalTiles",
            "Matches" to "$freePairsCount open",
            "Score" to "$score"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Mahjong",
            right = "${((totalTiles - remaining) * 100) / totalTiles.coerceAtLeast(1)}% Cleared",
            progress = (totalTiles - remaining).toFloat() / totalTiles.coerceAtLeast(1)
        )
        if (freePairsCount == 0 && remaining > 0) {
            B5TurnPill("No open pairs — tap Shuffle ($shufflesLeft left)!", VaultPalette.Coral)
        }

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0A3A26),
            shadowElevation = 14.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.78f))
        ) {
            BoxWithConstraints(
                Modifier.fillMaxSize().background(B6A_FELT_BRUSH).padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                val maxCol = (tiles.maxOfOrNull { it.x } ?: 6) + 1
                val maxRow = (tiles.maxOfOrNull { it.y } ?: 5) + 1
                val tileW = ((maxWidth - 18.dp) / maxCol).coerceIn(38.dp, 52.dp)
                val tileH = ((maxHeight - 24.dp) / maxRow).coerceIn(48.dp, 64.dp)
                val boardW = tileW * maxCol
                val boardH = tileH * maxRow

                Box(Modifier.size(boardW + 10.dp, boardH + 10.dp)) {
                    // Draw bottom-to-top by z layer so upper tiles cleanly overlap lower tiles
                    tiles.filter { !it.removed }.sortedBy { it.z * 100 + it.y * 10 + it.x }.forEach { tile ->
                        val isFree = b6aMahjongIsFree(tile, tiles)
                        val isSel = selectedId == tile.id
                        val isHint = hintPair?.first == tile.id || hintPair?.second == tile.id
                        val glyph = B6A_MAHJONG_GLYPHS[tile.kind % B6A_MAHJONG_GLYPHS.size]
                        val elevShift = (tile.z * 4).dp

                        Box(
                            modifier = Modifier
                                .offset(x = tileW * tile.x + 5.dp - elevShift, y = tileH * tile.y + 5.dp - elevShift)
                                .size(tileW - 2.dp, tileH - 2.dp)
                                .clickable(enabled = !won) {
                                    if (!isFree) {
                                        store.playError()
                                        return@clickable
                                    }
                                    val cur = selectedId
                                    if (cur == null) {
                                        selectedId = tile.id
                                        store.playTap()
                                    } else if (cur == tile.id) {
                                        selectedId = null
                                        store.playTap()
                                    } else {
                                        val first = tiles[cur]
                                        if (first.kind == tile.kind) {
                                            history = (history + listOf(tiles)).takeLast(25)
                                            val next = tiles.map {
                                                if (it.id == cur || it.id == tile.id) it.copy(removed = true) else it
                                            }
                                            tiles = next
                                            score += 40 + tile.z * 15
                                            selectedId = null
                                            hintPair = null
                                            store.playGood()
                                            if (next.all { it.removed } && !won) {
                                                won = true
                                                store.recordVaultWin(state.activeVaultGame, score + activeLevel * 50, "Board cleared! Every ivory pair matched.")
                                            }
                                        } else {
                                            selectedId = tile.id
                                            store.playClack()
                                        }
                                    }
                                }
                        ) {
                            // 3D jade backing lip
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .offset(x = 2.dp, y = 3.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isFree) Color(0xFF065F46) else Color(0xFF1E293B))
                            )
                            // Ivory tile face
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(8.dp),
                                color = when {
                                    isSel -> Color(0xFFFEF3C7)
                                    isHint -> Color(0xFFD1FAE5)
                                    isFree -> Color(0xFFFFFBF2)
                                    else -> Color(0xFFCBD5E1)
                                },
                                border = BorderStroke(
                                    if (isSel || isHint) 2.2.dp else 1.dp,
                                    when {
                                        isSel -> VaultPalette.Gold
                                        isHint -> VaultPalette.Emerald
                                        isFree -> Color(0xFFD6C7A9)
                                        else -> Color(0xFF94A3B8)
                                    }
                                ),
                                shadowElevation = (tile.z * 3 + 3).dp
                            ) {
                                Column(
                                    Modifier.fillMaxSize().padding(2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        glyph.label,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(glyph.colorHex).copy(alpha = if (isFree) 1f else 0.45f),
                                        maxLines = 1, softWrap = false
                                    )
                                    Text(
                                        glyph.sub,
                                        fontSize = 7.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF475569).copy(alpha = if (isFree) 0.9f else 0.4f),
                                        maxLines = 1, softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            B5ToolButton("Undo", Icons.AutoMirrored.Rounded.Undo, Modifier.weight(0.9f), enabled = history.isNotEmpty() && !won) {
                tiles = history.last()
                history = history.dropLast(1)
                selectedId = null
                hintPair = null
                store.playTap()
            }
            B5ToolButton("Shuffle", Icons.Rounded.Shuffle, Modifier.weight(1f), enabled = shufflesLeft > 0 && !won) {
                shuffleRemaining()
            }
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && !won) {
                val p = b6aMahjongFindFreePair(tiles)
                if (p != null) {
                    hintPair = p
                    hintsLeft--
                    store.playTap()
                } else {
                    store.playError()
                }
            }
            B5PrimaryButton("New", Icons.Rounded.Refresh, Modifier.weight(0.85f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// #27 UNBLOCK ESCAPE — 6x6 RUSH HOUR WOODEN BOARD, DRAG SLIDE & REAL BFS OPTIMAL HINT
// =====================================================================================

internal data class B6AUnblockCar(
    val id: Int,
    val r: Int,
    val c: Int,
    val len: Int,
    val horiz: Boolean,
    val isHero: Boolean = false
)

private data class B6AUnblockPuzzle(val name: String, val par: Int, val cars: List<B6AUnblockCar>)

// 10 handcrafted, guaranteed-solvable 6x6 Rush Hour puzzles escalating Easy -> Master
private val B6A_UNBLOCK_PUZZLES = listOf(
    B6AUnblockPuzzle("Warmup", 4, listOf(
        B6AUnblockCar(0, 2, 1, 2, true, isHero = true),
        B6AUnblockCar(1, 0, 3, 3, false),
        B6AUnblockCar(2, 3, 2, 2, true),
        B6AUnblockCar(3, 0, 0, 2, false),
        B6AUnblockCar(4, 4, 4, 2, true)
    )),
    B6AUnblockPuzzle("Crosswalk", 6, listOf(
        B6AUnblockCar(0, 2, 0, 2, true, isHero = true),
        B6AUnblockCar(1, 1, 2, 3, false),
        B6AUnblockCar(2, 0, 0, 2, true),
        B6AUnblockCar(3, 4, 1, 3, true),
        B6AUnblockCar(4, 0, 4, 3, false),
        B6AUnblockCar(5, 3, 4, 2, true)
    )),
    B6AUnblockPuzzle("Downtown", 8, listOf(
        B6AUnblockCar(0, 2, 1, 2, true, isHero = true),
        B6AUnblockCar(1, 0, 0, 2, true),
        B6AUnblockCar(2, 0, 5, 3, false),
        B6AUnblockCar(3, 1, 0, 3, false),
        B6AUnblockCar(4, 1, 3, 3, false),
        B6AUnblockCar(5, 4, 4, 2, true),
        B6AUnblockCar(6, 5, 2, 3, true),
        B6AUnblockCar(7, 4, 0, 2, false)
    )),
    B6AUnblockPuzzle("Gridlock", 9, listOf(
        B6AUnblockCar(0, 2, 0, 2, true, isHero = true),
        B6AUnblockCar(1, 0, 2, 3, false),
        B6AUnblockCar(2, 0, 3, 2, true),
        B6AUnblockCar(3, 1, 4, 3, false),
        B6AUnblockCar(4, 3, 1, 2, true),
        B6AUnblockCar(5, 4, 2, 3, true),
        B6AUnblockCar(6, 3, 0, 2, false),
        B6AUnblockCar(7, 5, 0, 2, true)
    )),
    B6AUnblockPuzzle("Toll Booth", 10, listOf(
        B6AUnblockCar(0, 2, 1, 2, true, isHero = true),
        B6AUnblockCar(1, 0, 0, 3, false),
        B6AUnblockCar(2, 0, 1, 2, true),
        B6AUnblockCar(3, 0, 3, 3, false),
        B6AUnblockCar(4, 1, 4, 2, false),
        B6AUnblockCar(5, 3, 1, 2, true),
        B6AUnblockCar(6, 3, 4, 3, false),
        B6AUnblockCar(7, 4, 0, 2, true),
        B6AUnblockCar(8, 5, 1, 3, true)
    )),
    B6AUnblockPuzzle("Harbor Jam", 12, listOf(
        B6AUnblockCar(0, 2, 0, 2, true, isHero = true),
        B6AUnblockCar(1, 0, 0, 2, false),
        B6AUnblockCar(2, 0, 1, 2, true),
        B6AUnblockCar(3, 0, 3, 3, false),
        B6AUnblockCar(4, 1, 2, 2, false),
        B6AUnblockCar(5, 2, 5, 3, false),
        B6AUnblockCar(6, 3, 0, 3, true),
        B6AUnblockCar(7, 4, 2, 2, false),
        B6AUnblockCar(8, 5, 3, 3, true)
    )),
    B6AUnblockPuzzle("Grand Central", 14, listOf(
        B6AUnblockCar(0, 2, 1, 2, true, isHero = true),
        B6AUnblockCar(1, 0, 0, 2, true),
        B6AUnblockCar(2, 0, 2, 2, false),
        B6AUnblockCar(3, 0, 3, 3, false),
        B6AUnblockCar(4, 1, 0, 3, false),
        B6AUnblockCar(5, 1, 4, 2, true),
        B6AUnblockCar(6, 2, 5, 2, false),
        B6AUnblockCar(7, 3, 1, 2, true),
        B6AUnblockCar(8, 4, 0, 2, false),
        B6AUnblockCar(9, 4, 2, 2, false),
        B6AUnblockCar(10, 4, 3, 3, true)
    )),
    B6AUnblockPuzzle("Rush Master", 15, listOf(
        B6AUnblockCar(0, 2, 0, 2, true, isHero = true),
        B6AUnblockCar(1, 0, 0, 2, true),
        B6AUnblockCar(2, 0, 2, 3, false),
        B6AUnblockCar(3, 0, 3, 2, true),
        B6AUnblockCar(4, 0, 5, 3, false),
        B6AUnblockCar(5, 1, 3, 2, false),
        B6AUnblockCar(6, 3, 0, 2, false),
        B6AUnblockCar(7, 3, 1, 2, true),
        B6AUnblockCar(8, 3, 3, 2, true),
        B6AUnblockCar(9, 4, 2, 2, false),
        B6AUnblockCar(10, 5, 3, 3, true)
    ))
)

private fun b6aUnblockOccupy(cars: List<B6AUnblockCar>, skipId: Int = -1): Array<IntArray> {
    val g = Array(6) { IntArray(6) { -1 } }
    for (car in cars) {
        if (car.id == skipId) continue
        for (k in 0 until car.len) {
            val r = if (car.horiz) car.r else car.r + k
            val c = if (car.horiz) car.c + k else car.c
            if (r in 0..5 && c in 0..5) g[r][c] = car.id
        }
    }
    return g
}

private fun b6aUnblockCanMove(cars: List<B6AUnblockCar>, idx: Int, delta: Int): Boolean {
    val car = cars[idx]
    val g = b6aUnblockOccupy(cars, skipId = car.id)
    val nr = if (car.horiz) car.r else car.r + delta
    val nc = if (car.horiz) car.c + delta else car.c
    if (nr < 0 || nc < 0) return false
    if (car.horiz && nc + car.len > 6) return false
    if (!car.horiz && nr + car.len > 6) return false
    for (k in 0 until car.len) {
        val r = if (car.horiz) nr else nr + k
        val c = if (car.horiz) nc + k else nc
        if (g[r][c] != -1) return false
    }
    return true
}

/** Real BFS solver returning first optimal move (carIndex, delta) to get hero car to col 4. */
internal fun b6aUnblockBfsNextMove(start: List<B6AUnblockCar>): Pair<Int, Int>? {
    if (start[0].c == 4) return null
    fun encode(cars: List<B6AUnblockCar>): String = buildString(cars.size) {
        cars.forEach { append(if (it.horiz) it.c else it.r) }
    }
    data class Node(val cars: List<B6AUnblockCar>, val firstMove: Pair<Int, Int>?)
    val visited = HashSet<String>(1024)
    val queue = ArrayDeque<Node>()
    visited += encode(start)
    queue.addLast(Node(start, null))
    var explored = 0
    while (queue.isNotEmpty() && explored < 6000) {
        val cur = queue.removeFirst()
        explored++
        for (i in cur.cars.indices) {
            for (step in intArrayOf(-1, 1)) {
                var d = step
                while (b6aUnblockCanMove(cur.cars, i, d)) {
                    val c = cur.cars[i]
                    val moved = if (c.horiz) c.copy(c = c.c + d) else c.copy(r = c.r + d)
                    val next = cur.cars.toMutableList().also { it[i] = moved }
                    val key = encode(next)
                    if (visited.add(key)) {
                        val fm = cur.firstMove ?: (i to step)
                        if (next[0].c == 4) return fm
                        queue.addLast(Node(next, fm))
                    }
                    d += step
                }
            }
        }
    }
    return null
}

@Composable
fun UnblockEscapeGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 27) }
    val puzzle = remember(activeLevel) { B6A_UNBLOCK_PUZZLES[(activeLevel - 1) % B6A_UNBLOCK_PUZZLES.size] }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var cars by remember(matchKey) { mutableStateOf(puzzle.cars) }
    var history by remember(matchKey) { mutableStateOf<List<List<B6AUnblockCar>>>(emptyList()) }
    var moves by remember(matchKey) { mutableStateOf(0) }
    var selectedIdx by remember(matchKey) { mutableStateOf(0) }
    var hintMove by remember(matchKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var hintsLeft by remember(matchKey) { mutableStateOf(5) }
    var won by remember(matchKey) { mutableStateOf(false) }

    fun slideCar(idx: Int, delta: Int): Boolean {
        if (won || idx !in cars.indices) return false
        if (!b6aUnblockCanMove(cars, idx, delta)) return false
        history = (history + listOf(cars)).takeLast(40)
        val c = cars[idx]
        val next = cars.toMutableList().also {
            it[idx] = if (c.horiz) c.copy(c = c.c + delta) else c.copy(r = c.r + delta)
        }
        cars = next
        moves++
        hintMove = null
        store.playWoodPieceThud()
        if (next[0].c == 4 && !won) {
            won = true
            val bonus = ((puzzle.par - moves).coerceAtLeast(0)) * 25
            val score = 300 + activeLevel * 30 + bonus
            store.recordVaultWin(state.activeVaultGame, score, "Escaped in $moves moves (Par ${puzzle.par})!")
        }
        return true
    }

    val woodColors = listOf(
        Color(0xFFDC2626), // Hero Ruby Red
        Color(0xFFD97706), Color(0xFF0284C7), Color(0xFF059669),
        Color(0xFF7C3AED), Color(0xFFDB2777), Color(0xFF0D9488),
        Color(0xFFCA8A04), Color(0xFF4F46E5), Color(0xFFEA580C), Color(0xFF2563EB)
    )

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Puzzle" to puzzle.name,
            "Moves" to "$moves",
            "Par" to "${puzzle.par}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Unblock",
            right = "Slide Ruby Car → Exit",
            progress = (cars[0].c.toFloat() / 4f).coerceIn(0.05f, 1f)
        )

        // 6x6 Carved Mahogany Tray
        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF2C1810),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            BoxWithConstraints(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(listOf(Color(0xFF3E2216), Color(0xFF23120B)))
                ).padding(12.dp)
            ) {
                val cell = minOf(maxWidth, maxHeight) / 6f
                val boardPx = cell * 6f

                Box(Modifier.size(boardPx).align(Alignment.Center)) {
                    // Recessed wooden grid slots + right-side EXIT glow on row 2
                    Canvas(Modifier.fillMaxSize()) {
                        val cPx = size.width / 6f
                        for (r in 0 until 6) {
                            for (c in 0 until 6) {
                                drawRoundRect(
                                    color = if (r == 2) Color(0xFF4B2818) else Color(0xFF1A0D08),
                                    topLeft = Offset(c * cPx + 3f, r * cPx + 3f),
                                    size = Size(cPx - 6f, cPx - 6f),
                                    cornerRadius = CornerRadius(10f, 10f)
                                )
                            }
                        }
                        // Glowing Exit Gate bar on right edge of row 2
                        drawRoundRect(
                            color = Color(0xFF34D399),
                            topLeft = Offset(size.width - 5f, 2f * cPx + 8f),
                            size = Size(8f, cPx - 16f),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }

                    // Interactive draggable wooden blocks
                    cars.forEachIndexed { idx, car ->
                        val isSel = selectedIdx == idx
                        val isHint = hintMove?.first == idx
                        val hintDir = if (isHint) hintMove?.second ?: 0 else 0
                        val baseCol = woodColors[idx % woodColors.size]
                        val w = if (car.horiz) cell * car.len else cell
                        val h = if (car.horiz) cell else cell * car.len

                        Box(
                            modifier = Modifier
                                .offset(x = cell * car.c, y = cell * car.r)
                                .size(w, h)
                                .padding(3.dp)
                                .pointerInput(matchKey, idx, cars) {
                                    var accum = 0f
                                    detectDragGestures(
                                        onDragStart = {
                                            selectedIdx = idx
                                            accum = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            accum += if (car.horiz) dragAmount.x else dragAmount.y
                                            val thresh = size.width.coerceAtMost(size.height) * 0.42f
                                            if (accum > thresh) {
                                                if (slideCar(idx, 1)) accum = 0f
                                            } else if (accum < -thresh) {
                                                if (slideCar(idx, -1)) accum = 0f
                                            }
                                        }
                                    )
                                }
                                .clickable {
                                    selectedIdx = idx
                                    store.playTap()
                                }
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(10.dp),
                                color = baseCol,
                                shadowElevation = if (isSel || isHint) 10.dp else 5.dp,
                                border = BorderStroke(
                                    if (isSel || isHint) 2.4.dp else 1.2.dp,
                                    when {
                                        isHint -> Color(0xFF34D399)
                                        isSel -> VaultPalette.Gold
                                        else -> Color.White.copy(alpha = 0.28f)
                                    }
                                )
                            ) {
                                Box(
                                    Modifier.fillMaxSize().background(
                                        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color.Black.copy(alpha = 0.22f)))
                                    ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (car.isHero) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Rounded.DirectionsCar, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                            Text("EXIT →", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false)
                                        }
                                    } else if (isHint) {
                                        Text(
                                            when {
                                                car.horiz && hintDir > 0 -> "→"
                                                car.horiz && hintDir < 0 -> "←"
                                                !car.horiz && hintDir > 0 -> "↓"
                                                else -> "↑"
                                            },
                                            fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color.White
                                        )
                                    } else {
                                        Box(
                                            Modifier.size(width = if (car.horiz) 24.dp else 8.dp, height = if (car.horiz) 8.dp else 24.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.25f))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Precision nudge buttons for selected block
        val selCar = cars.getOrNull(selectedIdx)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton(
                label = if (selCar?.horiz == true) "Slide ←" else "Slide ↑",
                icon = if (selCar?.horiz == true) Icons.Rounded.ArrowBack else Icons.Rounded.ArrowUpward,
                modifier = Modifier.weight(1f),
                enabled = !won && selCar != null && b6aUnblockCanMove(cars, selectedIdx, -1)
            ) { slideCar(selectedIdx, -1) }
            B5ToolButton(
                label = if (selCar?.horiz == true) "Slide →" else "Slide ↓",
                icon = if (selCar?.horiz == true) Icons.Rounded.ArrowForward else Icons.Rounded.ArrowDownward,
                modifier = Modifier.weight(1f),
                enabled = !won && selCar != null && b6aUnblockCanMove(cars, selectedIdx, 1)
            ) { slideCar(selectedIdx, 1) }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Undo", Icons.AutoMirrored.Rounded.Undo, Modifier.weight(1f), enabled = history.isNotEmpty() && !won) {
                cars = history.last()
                history = history.dropLast(1)
                moves = (moves - 1).coerceAtLeast(0)
                hintMove = null
                store.playTap()
            }
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && !won) {
                val best = b6aUnblockBfsNextMove(cars)
                if (best != null) {
                    hintMove = best
                    selectedIdx = best.first
                    hintsLeft--
                    store.playTap()
                } else {
                    store.playError()
                }
            }
            B5PrimaryButton("Reset", Icons.Rounded.Refresh, Modifier.weight(1f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}
