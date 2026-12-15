package com.topgames.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.topgames.core.GameId
import com.topgames.core.InfiniteLevelDifficulty
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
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
    hinted: Boolean = false,
    placeholder: String = "",
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val flipDeg by animateFloatAsState(
        targetValue = if (card != null && !card.faceUp) 180f else 0f,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "solitaireFlip"
    )
    val showBack = card != null && flipDeg > 90f

    val bg = when {
        card == null -> Color(0xFF0A2A1B).copy(alpha = 0.65f)
        showBack -> Color(0xFF4A1222)
        else -> Color(0xFFFFFDF8)
    }
    val border = when {
        selected -> VaultPalette.Gold
        hinted -> Color(0xFF34D399)
        card == null -> VaultPalette.Gold.copy(alpha = 0.35f)
        showBack -> VaultPalette.Gold.copy(alpha = 0.78f)
        else -> Color(0xFFD5CCBC)
    }
    val surfaceMod = (if (onClick != null) modifier.clickable { onClick() } else modifier).graphicsLayer {
        if (card != null) {
            rotationY = flipDeg
            cameraDistance = 14f * density
        }
    }

    Surface(
        modifier = surfaceMod,
        shape = RoundedCornerShape(8.dp),
        color = bg,
        shadowElevation = if (card != null) (if (selected || hinted) 10.dp else 5.dp) else 0.dp,
        border = BorderStroke(if (selected || hinted) 2.2.dp else 1.1.dp, border)
    ) {
        if (card == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (placeholder.isNotEmpty()) {
                    Text(placeholder, fontSize = 15.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold.copy(alpha = 0.42f))
                }
            }
        } else if (showBack) {
            // Studio Burgundy (#4A1222) & Brushed Gold (#F5B041) Ornate Card Back
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationY = 180f }
                    .background(Brush.linearGradient(listOf(Color(0xFF6B1528), Color(0xFF4A1222), Color(0xFF2D0A14))))
                    .padding(3.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .border(1.dp, VaultPalette.Gold.copy(alpha = 0.78f), RoundedCornerShape(5.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("❖", fontSize = 14.sp, color = VaultPalette.Gold)
            }
        } else {
            val ink = if (card.suit.isRed) Color(0xFFDC2626) else Color(0xFF0F172A)
            val isCourt = card.rank in 11..13
            if (compact) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF6EFE1))))
                        .padding(top = 1.dp)
                        .border(0.6.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${card.label}${card.suit.symbol}", fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = ink, maxLines = 1, softWrap = false)
                    Text(card.suit.symbol, fontSize = 11.sp, color = ink.copy(alpha = 0.75f))
                }
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF6EFE1))))
                        .padding(top = 1.dp)
                        .border(0.8.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
                        .padding(2.dp)
                        .border(0.6.dp, Color(0xFFE5DEC9), RoundedCornerShape(6.dp))
                        .padding(horizontal = 3.dp, vertical = 2.dp)
                ) {
                    Text(
                        "${card.label}${card.suit.symbol}",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                        color = ink,
                        modifier = Modifier.align(Alignment.TopStart),
                        maxLines = 1,
                        softWrap = false
                    )
                    if (isCourt) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = if (card.suit.isRed) Color(0xFFFEE2E2) else Color(0xFFE2E8F0),
                            border = BorderStroke(0.9.dp, VaultPalette.Gold.copy(alpha = 0.78f)),
                            modifier = Modifier.align(Alignment.Center).size(22.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    when (card.rank) { 13 -> "♚"; 12 -> "♛"; else -> "♞" },
                                    fontSize = 13.sp,
                                    color = ink
                                )
                            }
                        }
                    } else {
                        Text(
                            card.suit.symbol,
                            fontSize = if (card.rank == 1) 21.sp else 17.sp,
                            fontWeight = FontWeight.Black,
                            color = ink.copy(alpha = 0.92f),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    Text(
                        "${card.label}${card.suit.symbol}",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = ink.copy(alpha = 0.80f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .graphicsLayer { rotationZ = 180f },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

// ==================== #42 KLONDIKE SOLITAIRE (DRAG-AND-DROP + CASINO FELT) ====================
private data class KlondikeSnapshot(
    val tableau: List<List<PlayingCard>>,
    val stock: List<PlayingCard>,
    val waste: List<PlayingCard>,
    val foundations: List<List<PlayingCard>>
)

@Composable
fun KlondikeSolitaireGame(state: TopGamesUiState, store: TopGamesStore) {
    val sessionKey = state.gameSessionKey
    val currentLevel = remember(sessionKey) { store.statsFor(GameId.KLONDIKE_SOLITAIRE).currentLevel.coerceAtLeast(1) }
    val levelProfile = remember(currentLevel) { com.topgames.core.InfiniteLevelDifficulty.forLevel(currentLevel, gameNumber = 42) }
    var dealOffset by remember(sessionKey) { mutableStateOf(0) }
    val seed = currentLevel * 100 + 420 + dealOffset
    val scope = rememberCoroutineScope()

    val initDeal = remember(seed, levelProfile.tier) {
        val rng = Random(seed * 71 + 19)
        val deck = when (levelProfile.tier) {
            com.topgames.core.DifficultyTier.EASY -> {
                // Friendly Solvable Draw-1 Deal: keep Aces–4s out of buried face-down slots so Lv.1–3 feel smooth & winnable!
                val allCards = CardSuit.entries.flatMap { s -> (1..13).map { r -> PlayingCard(r, s, faceUp = true) } }
                val lowCards = allCards.filter { it.rank <= 4 }.shuffled(rng)
                val highCards = allCards.filter { it.rank > 4 }.shuffled(rng)
                val buried = highCards.take(21) // exact 21 face-down tableau slots (0+1+2+3+4+5+6)
                val accessible = (lowCards + highCards.drop(21)).shuffled(rng) // 7 face-up tops + 24 stock
                var bIdx = 0; var aIdx = 0
                val built = ArrayList<PlayingCard>(52)
                for (col in 0..6) {
                    for (row in 0..col) {
                        built += if (row == col) accessible[aIdx++] else buried[bIdx++]
                    }
                }
                while (aIdx < accessible.size) built += accessible[aIdx++]
                built
            }
            com.topgames.core.DifficultyTier.MEDIUM -> {
                // Balanced Deal: keep Aces & 2s out of the deepest buried slots
                val allCards = CardSuit.entries.flatMap { s -> (1..13).map { r -> PlayingCard(r, s, faceUp = true) } }
                val acesTwos = allCards.filter { it.rank <= 2 }.shuffled(rng)
                val others = allCards.filter { it.rank > 2 }.shuffled(rng)
                val buried = others.take(21)
                val accessible = (acesTwos + others.drop(21)).shuffled(rng)
                var bIdx = 0; var aIdx = 0
                val built = ArrayList<PlayingCard>(52)
                for (col in 0..6) {
                    for (row in 0..col) {
                        built += if (row == col) accessible[aIdx++] else buried[bIdx++]
                    }
                }
                while (aIdx < accessible.size) built += accessible[aIdx++]
                built
            }
            else -> fullShuffledDeck(seed)
        }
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
    var undoStack by remember(seed) { mutableStateOf<List<KlondikeSnapshot>>(emptyList()) }
    var selectedSource by remember(seed) { mutableStateOf<Pair<String, Int>?>(null) }
    var hintedSource by remember(seed) { mutableStateOf<Pair<String, Int>?>(null) }
    var autoFinishing by remember(seed) { mutableStateOf(false) }
    var moves by remember(seed) { mutableStateOf(0) }
    var won by remember(seed) { mutableStateOf(false) }

    // Drag-and-drop overlay tracking
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val foundationBounds = remember(seed) { mutableStateMapOf<Int, Rect>() }
    val tabBounds = remember(seed) { mutableStateMapOf<Int, Rect>() }
    var draggingSource by remember(seed) { mutableStateOf<Pair<String, Int>?>(null) }
    var draggingCards by remember(seed) { mutableStateOf<List<PlayingCard>>(emptyList()) }
    var dragFingerRoot by remember(seed) { mutableStateOf(Offset.Zero) }

    fun saveUndo() {
        undoStack = (undoStack + KlondikeSnapshot(tableau, stock, waste, foundations)).takeLast(30)
    }

    fun checkKlondikeWin(f: List<List<PlayingCard>>) {
        if (f.sumOf { it.size } == 52 && !won) {
            won = true
            autoFinishing = false
            val scoreVal = (620 - moves * 2).coerceAtLeast(240)
            store.recordWin(GameId.KLONDIKE_SOLITAIRE, score = scoreVal, message = "Solitaire Lv.$currentLevel Cleared!")
        }
    }

    fun trySendToFoundation(src: Pair<String, Int>, targetFIdx: Int? = null): Boolean {
        val card = if (src.first == "waste") waste.lastOrNull() else tableau[src.second].lastOrNull()
        if (card == null || !card.faceUp) return false
        val fIdx = card.suit.ordinal
        if (targetFIdx != null && targetFIdx != fIdx) return false
        val expected = (foundations[fIdx].lastOrNull()?.rank ?: 0) + 1
        if (card.rank != expected) return false
        saveUndo()
        hintedSource = null
        if (src.first == "waste") {
            waste = waste.dropLast(1)
        } else {
            tableau = tableau.mapIndexed { ci, col ->
                if (ci != src.second) col
                else {
                    val rem = col.dropLast(1)
                    if (rem.isNotEmpty()) rem.dropLast(1) + rem.last().copy(faceUp = true) else rem
                }
            }
        }
        val nf = foundations.mapIndexed { i, list -> if (i == fIdx) list + card else list }
        foundations = nf
        moves++
        store.playCardSlide()
        checkKlondikeWin(nf)
        return true
    }

    fun tryMoveToTableau(src: Pair<String, Int>, colIdx: Int): Boolean {
        if (src == ("tab" to colIdx)) return false
        val movingCards = if (src.first == "waste") listOfNotNull(waste.lastOrNull())
        else tableau[src.second].filter { it.faceUp }
        val lead = movingCards.firstOrNull() ?: return false
        val dstTop = tableau[colIdx].lastOrNull()
        val validMove = (dstTop == null && lead.rank == 13) ||
            (dstTop != null && dstTop.faceUp && dstTop.suit.isRed != lead.suit.isRed && dstTop.rank == lead.rank + 1)
        if (!validMove) return false
        saveUndo()
        hintedSource = null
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
        store.playCardSlide()
        return true
    }

    fun findSmartHint(): Pair<String, Int>? {
        // 1. Check any card that can go directly to Foundation
        waste.lastOrNull()?.let { c ->
            if (c.rank == (foundations[c.suit.ordinal].lastOrNull()?.rank ?: 0) + 1) return "waste" to 0
        }
        for (ci in 0..6) {
            val c = tableau[ci].lastOrNull() ?: continue
            if (c.faceUp && c.rank == (foundations[c.suit.ordinal].lastOrNull()?.rank ?: 0) + 1) return "tab" to ci
        }
        // 2. Check tableau move that uncovers a face-down card or moves a King to an empty column
        for (srcCol in 0..6) {
            val faceUp = tableau[srcCol].filter { it.faceUp }
            val lead = faceUp.firstOrNull() ?: continue
            val hasFaceDown = tableau[srcCol].any { !it.faceUp }
            for (dstCol in 0..6) {
                if (srcCol == dstCol) continue
                val dstTop = tableau[dstCol].lastOrNull()
                if (dstTop == null && lead.rank == 13 && hasFaceDown) return "tab" to srcCol
                if (dstTop != null && dstTop.faceUp && dstTop.suit.isRed != lead.suit.isRed && dstTop.rank == lead.rank + 1 && hasFaceDown) {
                    return "tab" to srcCol
                }
            }
        }
        // 3. Check waste to tableau
        waste.lastOrNull()?.let { lead ->
            for (dstCol in 0..6) {
                val dstTop = tableau[dstCol].lastOrNull()
                if ((dstTop == null && lead.rank == 13) ||
                    (dstTop != null && dstTop.faceUp && dstTop.suit.isRed != lead.suit.isRed && dstTop.rank == lead.rank + 1)
                ) return "waste" to 0
            }
        }
        // 4. Suggest drawing from stock
        if (stock.isNotEmpty() || waste.isNotEmpty()) return "stock" to 0
        return null
    }

    val allFaceUp = remember(tableau) { tableau.all { col -> col.all { it.faceUp } } }
    val canAutoFinish = allFaceUp && !won && !autoFinishing && foundations.sumOf { it.size } < 52

    fun triggerAutoFinish() {
        if (!canAutoFinish) return
        autoFinishing = true
        selectedSource = null
        hintedSource = null
        scope.launch {
            var curTab = tableau.map { it.toMutableList() }
            var curStock = stock.toMutableList()
            var curWaste = waste.toMutableList()
            var curFound = foundations.map { it.toMutableList() }
            var safety = 0
            while (curFound.sumOf { it.size } < 52 && safety++ < 160) {
                var moved = false
                // Try lowest needed card from tableau tops
                val needed = curFound.mapIndexed { si, pile -> si to ((pile.lastOrNull()?.rank ?: 0) + 1) }
                    .sortedBy { it.second }
                for ((suitIdx, reqRank) in needed) {
                    if (reqRank > 13) continue
                    val tabHit = curTab.indexOfFirst { col ->
                        val top = col.lastOrNull()
                        top != null && top.suit.ordinal == suitIdx && top.rank == reqRank
                    }
                    if (tabHit >= 0) {
                        val card = curTab[tabHit].removeAt(curTab[tabHit].lastIndex)
                        curFound[suitIdx].add(card)
                        moved = true
                        break
                    }
                    val wasteHit = curWaste.indexOfFirst { it.suit.ordinal == suitIdx && it.rank == reqRank }
                    if (wasteHit >= 0) {
                        val card = curWaste.removeAt(wasteHit)
                        curFound[suitIdx].add(card)
                        moved = true
                        break
                    }
                    val stockHit = curStock.indexOfFirst { it.suit.ordinal == suitIdx && it.rank == reqRank }
                    if (stockHit >= 0) {
                        val card = curStock.removeAt(stockHit).copy(faceUp = true)
                        curFound[suitIdx].add(card)
                        moved = true
                        break
                    }
                }
                if (!moved) break
                tableau = curTab.map { it.toList() }
                stock = curStock.toList()
                waste = curWaste.toList()
                foundations = curFound.map { it.toList() }
                moves++
                store.playCardSlide()
                delay(55L)
            }
            autoFinishing = false
            checkKlondikeWin(foundations)
        }
    }

    fun handleDrop(src: Pair<String, Int>, dropPt: Offset) {
        // 1. Check Foundation hit
        val fHit = foundationBounds.entries.firstOrNull { (_, r) -> r.contains(dropPt) }?.key
        if (fHit != null && trySendToFoundation(src, fHit)) return
        // 2. Check Tableau hit
        val tHit = tabBounds.entries.firstOrNull { (_, r) -> r.contains(dropPt) }?.key
        if (tHit != null && tryMoveToTableau(src, tHit)) return
        // 3. Smart fallback: auto-foundation if single card dropped near top
        if (fHit != null && trySendToFoundation(src)) return
        store.playError()
    }

    val feltBrush = remember {
        Brush.radialGradient(
            colors = listOf(Color(0xFF166534), Color(0xFF0E4426), Color(0xFF072314))
        )
    }
    val suitIcons = listOf("♠", "♥", "♣", "♦")
    val foundationCount = foundations.sumOf { it.size }

    Box(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.boundsInRoot().topLeft }
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            VaultStatBar(listOf("Foundations" to "$foundationCount/52", "Level" to "Lv.$currentLevel", "Moves" to "$moves"))

            // Casino Emerald Felt Table Housing Top Deck + Foundations + 7 Draggable Columns
            Surface(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF0E3E24),
                border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.72f)),
                shadowElevation = 10.dp
            ) {
                Box(modifier = Modifier.fillMaxSize().background(feltBrush)) {
                    // Subtle casino gold felt inlay oval watermark
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 18.dp)
                            .border(1.dp, VaultPalette.Gold.copy(alpha = 0.16f), CircleShape)
                            .padding(horizontal = 18.dp, vertical = 5.dp)
                    ) {
                        Text(
                            "♠ ♥ KLONDIKE • ${levelProfile.tier.label} ♦ ♣",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            color = VaultPalette.Gold.copy(alpha = 0.34f)
                        )
                    }

                    Column(
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Top Row: Stock + Draggable Waste + 4 Foundations
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            MiniCardChip(
                                card = stock.lastOrNull(),
                                hinted = hintedSource == ("stock" to 0),
                                placeholder = "↻",
                                onClick = {
                                    if (autoFinishing || won) return@MiniCardChip
                                    selectedSource = null
                                    hintedSource = null
                                    if (stock.isNotEmpty()) {
                                        saveUndo()
                                        val drawn = stock.last().copy(faceUp = true)
                                        stock = stock.dropLast(1)
                                        waste = waste + drawn
                                        moves++
                                        store.playCardSlide()
                                    } else if (waste.isNotEmpty()) {
                                        saveUndo()
                                        stock = waste.reversed().map { it.copy(faceUp = false) }
                                        waste = emptyList()
                                        store.playCardSlide()
                                    }
                                },
                                modifier = Modifier.weight(1f).height(64.dp)
                            )

                            var wasteOrigin by remember { mutableStateOf(Offset.Zero) }
                            val latestWaste by rememberUpdatedState(waste)
                            val latestSelected by rememberUpdatedState(selectedSource)
                            val latestDragPt by rememberUpdatedState(dragFingerRoot)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(64.dp)
                                    .onGloballyPositioned { wasteOrigin = it.boundsInRoot().topLeft }
                                    .pointerInput(seed) {
                                        detectTapGestures {
                                            if (autoFinishing || won || latestWaste.isEmpty()) return@detectTapGestures
                                            if (latestSelected == ("waste" to 0)) {
                                                trySendToFoundation("waste" to 0)
                                                selectedSource = null
                                            } else {
                                                if (!trySendToFoundation("waste" to 0)) {
                                                    selectedSource = "waste" to 0
                                                    store.playTap()
                                                }
                                            }
                                        }
                                    }
                                    .pointerInput(seed) {
                                        detectDragGestures(
                                            onDragStart = { local ->
                                                if (autoFinishing || won) return@detectDragGestures
                                                val top = latestWaste.lastOrNull() ?: return@detectDragGestures
                                                selectedSource = null
                                                draggingSource = "waste" to 0
                                                draggingCards = listOf(top)
                                                dragFingerRoot = wasteOrigin + local
                                                store.playTap()
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                dragFingerRoot = wasteOrigin + change.position
                                            },
                                            onDragEnd = {
                                                draggingSource?.let { handleDrop(it, latestDragPt) }
                                                draggingSource = null
                                                draggingCards = emptyList()
                                            },
                                            onDragCancel = { draggingSource = null; draggingCards = emptyList() }
                                        )
                                    }
                            ) {
                                MiniCardChip(
                                    card = if (draggingSource == ("waste" to 0)) waste.dropLast(1).lastOrNull() else waste.lastOrNull(),
                                    selected = selectedSource == ("waste" to 0),
                                    hinted = hintedSource == ("waste" to 0),
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Spacer(Modifier.width(3.dp))

                            foundations.forEachIndexed { fIdx, pile ->
                                MiniCardChip(
                                    card = pile.lastOrNull(),
                                    placeholder = suitIcons[fIdx],
                                    onClick = {
                                        if (autoFinishing || won) return@MiniCardChip
                                        val src = selectedSource ?: return@MiniCardChip
                                        trySendToFoundation(src, fIdx)
                                        selectedSource = null
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(64.dp)
                                        .onGloballyPositioned { foundationBounds[fIdx] = it.boundsInRoot() }
                                )
                            }
                        }

                        // 7 Draggable Tableau Columns
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            tableau.forEachIndexed { colIdx, pile ->
                                val isSelCol = selectedSource == ("tab" to colIdx)
                                val isHintCol = hintedSource == ("tab" to colIdx)
                                val isDraggingThisCol = draggingSource == ("tab" to colIdx)
                                var colOrigin by remember { mutableStateOf(Offset.Zero) }
                                val latestTableau by rememberUpdatedState(tableau)
                                val latestSel by rememberUpdatedState(selectedSource)
                                val latestDragPt by rememberUpdatedState(dragFingerRoot)

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .onGloballyPositioned {
                                            val rect = it.boundsInRoot()
                                            tabBounds[colIdx] = rect
                                            colOrigin = rect.topLeft
                                        }
                                        .pointerInput(seed, colIdx) {
                                            detectTapGestures {
                                                if (autoFinishing || won) return@detectTapGestures
                                                val src = latestSel
                                                val col = latestTableau[colIdx]
                                                if (src == null) {
                                                    if (col.isNotEmpty()) {
                                                        selectedSource = "tab" to colIdx
                                                        store.playTap()
                                                    }
                                                } else if (src == ("tab" to colIdx)) {
                                                    trySendToFoundation(src)
                                                    selectedSource = null
                                                } else {
                                                    if (!tryMoveToTableau(src, colIdx)) store.playError()
                                                    selectedSource = null
                                                }
                                            }
                                        }
                                        .pointerInput(seed, colIdx) {
                                            detectDragGestures(
                                                onDragStart = { local ->
                                                    if (autoFinishing || won) return@detectDragGestures
                                                    val faceUpCards = latestTableau[colIdx].filter { it.faceUp }
                                                    if (faceUpCards.isEmpty()) return@detectDragGestures
                                                    selectedSource = null
                                                    draggingSource = "tab" to colIdx
                                                    draggingCards = faceUpCards
                                                    dragFingerRoot = colOrigin + local
                                                    store.playTap()
                                                },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    dragFingerRoot = colOrigin + change.position
                                                },
                                                onDragEnd = {
                                                    draggingSource?.let { handleDrop(it, latestDragPt) }
                                                    draggingSource = null
                                                    draggingCards = emptyList()
                                                },
                                                onDragCancel = { draggingSource = null; draggingCards = emptyList() }
                                            )
                                        },
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    val visiblePile = if (isDraggingThisCol) pile.filter { !it.faceUp } else pile
                                    if (visiblePile.isEmpty()) {
                                        MiniCardChip(
                                            card = null,
                                            placeholder = "K",
                                            modifier = Modifier.fillMaxWidth().height(54.dp)
                                        )
                                    } else {
                                        val shown = visiblePile.takeLast(8)
                                        shown.forEachIndexed { i, card ->
                                            val isTop = i == shown.lastIndex
                                            MiniCardChip(
                                                card = card,
                                                selected = isSelCol && isTop,
                                                hinted = isHintCol && isTop,
                                                compact = !isTop,
                                                modifier = Modifier.fillMaxWidth().height(if (isTop) 60.dp else if (card.faceUp) 22.dp else 14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = {
                        val snap = undoStack.lastOrNull() ?: return@OutlinedButton
                        tableau = snap.tableau; stock = snap.stock; waste = snap.waste; foundations = snap.foundations
                        undoStack = undoStack.dropLast(1)
                        hintedSource = null
                        store.playTap()
                    },
                    enabled = undoStack.isNotEmpty() && !won && !autoFinishing,
                    modifier = Modifier.weight(1f).height(38.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) { Text("Undo", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                if (canAutoFinish) {
                    Button(
                        onClick = { triggerAutoFinish() },
                        modifier = Modifier.weight(1.45f).height(38.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF141008)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) { Text("★ Auto-Finish", fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
                } else {
                    OutlinedButton(
                        onClick = {
                            hintedSource = findSmartHint()
                            store.playGood()
                        },
                        enabled = !won && !autoFinishing,
                        modifier = Modifier.weight(1f).height(38.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) { Text("Hint", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                }
                Button(
                    onClick = { store.playTap(); dealOffset++ },
                    enabled = !autoFinishing,
                    modifier = Modifier.weight(1.1f).height(38.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) { Text("New Deal", fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
            }
        }

        // Floating lifted card stack under finger while dragging
        if (draggingCards.isNotEmpty()) {
            val rel = dragFingerRoot - rootOrigin
            Column(
                modifier = Modifier
                    .zIndex(30f)
                    .width(58.dp)
                    .offset { IntOffset((rel.x - 80f).roundToInt(), (rel.y - 110f).roundToInt()) },
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                draggingCards.forEachIndexed { idx, card ->
                    val isTop = idx == draggingCards.lastIndex
                    MiniCardChip(
                        card = card,
                        selected = true,
                        compact = !isTop,
                        modifier = Modifier.fillMaxWidth().height(if (isTop) 64.dp else 22.dp)
                    )
                }
            }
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

// ==================== #44 FREECELL SOLITAIRE (DRAG-AND-DROP + CASINO FELT) ====================
private data class FreeCellSnapshot(
    val cascades: List<List<PlayingCard>>,
    val freeCells: List<PlayingCard?>,
    val foundations: List<List<PlayingCard>>
)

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
    var undoStack by remember(seed) { mutableStateOf<List<FreeCellSnapshot>>(emptyList()) }
    var selected by remember(seed) { mutableStateOf<Pair<String, Int>?>(null) }
    var won by remember(seed) { mutableStateOf(false) }

    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    val freeBounds = remember(seed) { mutableStateMapOf<Int, Rect>() }
    val foundBounds = remember(seed) { mutableStateMapOf<Int, Rect>() }
    val casBounds = remember(seed) { mutableStateMapOf<Int, Rect>() }
    var draggingSrc by remember(seed) { mutableStateOf<Pair<String, Int>?>(null) }
    var draggingCard by remember(seed) { mutableStateOf<PlayingCard?>(null) }
    var dragFingerRoot by remember(seed) { mutableStateOf(Offset.Zero) }

    fun saveUndo() {
        undoStack = (undoStack + FreeCellSnapshot(cascades, freeCells, foundations)).takeLast(30)
    }

    fun cardAt(src: Pair<String, Int>): PlayingCard? =
        if (src.first == "free") freeCells[src.second] else cascades[src.second].lastOrNull()

    fun tryToFoundation(src: Pair<String, Int>, targetFIdx: Int? = null): Boolean {
        val card = cardAt(src) ?: return false
        val fIdx = card.suit.ordinal
        if (targetFIdx != null && targetFIdx != fIdx) return false
        val exp = (foundations[fIdx].lastOrNull()?.rank ?: 0) + 1
        if (card.rank != exp) return false
        saveUndo()
        if (src.first == "free") freeCells = freeCells.mapIndexed { i, c -> if (i == src.second) null else c }
        else cascades = cascades.mapIndexed { i, col -> if (i == src.second) col.dropLast(1) else col }
        val nf = foundations.mapIndexed { i, list -> if (i == fIdx) list + card else list }
        foundations = nf
        store.playCardSlide()
        if (nf.sumOf { it.size } == 52 && !won) {
            won = true
            store.recordWin(GameId.FREECELL_SOLITAIRE, score = 280, message = "FreeCell Cleared!")
        }
        return true
    }

    fun tryToFreeCell(src: Pair<String, Int>, fIdx: Int): Boolean {
        if (src == ("free" to fIdx) || freeCells[fIdx] != null) return false
        val moving = cardAt(src) ?: return false
        saveUndo()
        freeCells = freeCells.mapIndexed { i, c ->
            when {
                i == fIdx -> moving
                src.first == "free" && i == src.second -> null
                else -> c
            }
        }
        if (src.first == "cas") {
            cascades = cascades.mapIndexed { i, col -> if (i == src.second) col.dropLast(1) else col }
        }
        store.playCardSlide()
        return true
    }

    fun tryToCascade(src: Pair<String, Int>, cIdx: Int): Boolean {
        if (src == ("cas" to cIdx)) return false
        val moving = cardAt(src) ?: return false
        val dstTop = cascades[cIdx].lastOrNull()
        val ok = dstTop == null || (dstTop.suit.isRed != moving.suit.isRed && dstTop.rank == moving.rank + 1)
        if (!ok) return false
        saveUndo()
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
        store.playCardSlide()
        return true
    }

    fun handleDrop(src: Pair<String, Int>, dropPt: Offset) {
        val fHit = foundBounds.entries.firstOrNull { (_, r) -> r.contains(dropPt) }?.key
        if (fHit != null && tryToFoundation(src, fHit)) return
        val frHit = freeBounds.entries.firstOrNull { (_, r) -> r.contains(dropPt) }?.key
        if (frHit != null && tryToFreeCell(src, frHit)) return
        val cHit = casBounds.entries.firstOrNull { (_, r) -> r.contains(dropPt) }?.key
        if (cHit != null && tryToCascade(src, cHit)) return
        if (fHit != null && tryToFoundation(src)) return
        store.playError()
    }

    val feltBrush = remember {
        Brush.verticalGradient(listOf(Color(0xFF14532D), Color(0xFF0A2E1B)))
    }
    val suitIcons = listOf("♠", "♥", "♣", "♦")

    Box(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxSize()
            .onGloballyPositioned { rootOrigin = it.boundsInRoot().topLeft }
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            VaultStatBar(listOf("Foundations" to "${foundations.sumOf { it.size }}/52", "Free Cells" to "${freeCells.count { it == null }}/4", "Open" to "100% Visible"))

            Surface(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF0E3E24),
                border = BorderStroke(2.5.dp, Color(0xFFD97706).copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().background(feltBrush).padding(7.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 4 Draggable Free Cells + 4 Foundations
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        freeCells.forEachIndexed { idx, card ->
                            var cellOrigin by remember { mutableStateOf(Offset.Zero) }
                            val latestSel by rememberUpdatedState(selected)
                            val latestFree by rememberUpdatedState(freeCells)
                            val latestDragPt by rememberUpdatedState(dragFingerRoot)

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .onGloballyPositioned {
                                        val rect = it.boundsInRoot()
                                        freeBounds[idx] = rect
                                        cellOrigin = rect.topLeft
                                    }
                                    .pointerInput(seed, idx) {
                                        detectTapGestures {
                                            val src = latestSel
                                            val c = latestFree[idx]
                                            if (src == null) {
                                                if (c != null) { selected = "free" to idx; store.playTap() }
                                            } else if (src == ("free" to idx)) {
                                                tryToFoundation(src)
                                                selected = null
                                            } else if (c == null) {
                                                tryToFreeCell(src, idx)
                                                selected = null
                                            } else {
                                                selected = "free" to idx
                                            }
                                        }
                                    }
                                    .pointerInput(seed, idx) {
                                        detectDragGestures(
                                            onDragStart = { local ->
                                                val c = latestFree[idx] ?: return@detectDragGestures
                                                selected = null
                                                draggingSrc = "free" to idx
                                                draggingCard = c
                                                dragFingerRoot = cellOrigin + local
                                                store.playTap()
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                dragFingerRoot = cellOrigin + change.position
                                            },
                                            onDragEnd = {
                                                draggingSrc?.let { handleDrop(it, latestDragPt) }
                                                draggingSrc = null
                                                draggingCard = null
                                            },
                                            onDragCancel = { draggingSrc = null; draggingCard = null }
                                        )
                                    }
                            ) {
                                MiniCardChip(
                                    card = if (draggingSrc == ("free" to idx)) null else card,
                                    selected = selected == ("free" to idx),
                                    placeholder = "F",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(Modifier.width(3.dp))

                        foundations.forEachIndexed { fIdx, pile ->
                            MiniCardChip(
                                card = pile.lastOrNull(),
                                placeholder = suitIcons[fIdx],
                                onClick = {
                                    val src = selected ?: return@MiniCardChip
                                    tryToFoundation(src, fIdx)
                                    selected = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .onGloballyPositioned { foundBounds[fIdx] = it.boundsInRoot() }
                            )
                        }
                    }

                    // 8 Draggable Open Cascades
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        cascades.forEachIndexed { cIdx, col ->
                            val isSel = selected == ("cas" to cIdx)
                            val isDraggingThis = draggingSrc == ("cas" to cIdx)
                            var colOrigin by remember { mutableStateOf(Offset.Zero) }
                            val latestSel by rememberUpdatedState(selected)
                            val latestCas by rememberUpdatedState(cascades)
                            val latestDragPt by rememberUpdatedState(dragFingerRoot)

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .onGloballyPositioned {
                                        val rect = it.boundsInRoot()
                                        casBounds[cIdx] = rect
                                        colOrigin = rect.topLeft
                                    }
                                    .pointerInput(seed, cIdx) {
                                        detectTapGestures {
                                            val src = latestSel
                                            val curCol = latestCas[cIdx]
                                            if (src == null) {
                                                if (curCol.isNotEmpty()) { selected = "cas" to cIdx; store.playTap() }
                                            } else if (src == ("cas" to cIdx)) {
                                                tryToFoundation(src)
                                                selected = null
                                            } else {
                                                if (!tryToCascade(src, cIdx)) store.playError()
                                                selected = null
                                            }
                                        }
                                    }
                                    .pointerInput(seed, cIdx) {
                                        detectDragGestures(
                                            onDragStart = { local ->
                                                val top = latestCas[cIdx].lastOrNull() ?: return@detectDragGestures
                                                selected = null
                                                draggingSrc = "cas" to cIdx
                                                draggingCard = top
                                                dragFingerRoot = colOrigin + local
                                                store.playTap()
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                dragFingerRoot = colOrigin + change.position
                                            },
                                            onDragEnd = {
                                                draggingSrc?.let { handleDrop(it, latestDragPt) }
                                                draggingSrc = null
                                                draggingCard = null
                                            },
                                            onDragCancel = { draggingSrc = null; draggingCard = null }
                                        )
                                    },
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val shownCol = if (isDraggingThis) col.dropLast(1) else col
                                if (shownCol.isEmpty()) {
                                    MiniCardChip(card = null, modifier = Modifier.fillMaxWidth().height(48.dp))
                                } else {
                                    val visible = shownCol.takeLast(8)
                                    visible.forEachIndexed { i, card ->
                                        val isTop = i == visible.lastIndex
                                        MiniCardChip(
                                            card = card,
                                            selected = isSel && isTop,
                                            compact = !isTop,
                                            modifier = Modifier.fillMaxWidth().height(if (isTop) 54.dp else 22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = {
                        val snap = undoStack.lastOrNull() ?: return@OutlinedButton
                        cascades = snap.cascades; freeCells = snap.freeCells; foundations = snap.foundations
                        undoStack = undoStack.dropLast(1)
                        store.playTap()
                    },
                    enabled = undoStack.isNotEmpty() && !won,
                    modifier = Modifier.weight(1f).height(36.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) { Text("Undo", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                Text(
                    "Drag any top card to Free Cells, Cascades, or Suits",
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.8f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Button(
                    onClick = { store.playTap(); seed++ },
                    modifier = Modifier.weight(1.1f).height(36.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) { Text("New Deal", fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
            }
        }

        // Floating dragged card under finger
        draggingCard?.let { card ->
            val rel = dragFingerRoot - rootOrigin
            MiniCardChip(
                card = card,
                selected = true,
                modifier = Modifier
                    .zIndex(30f)
                    .size(width = 54.dp, height = 66.dp)
                    .offset { IntOffset((rel.x - 75f).roundToInt(), (rel.y - 105f).roundToInt()) }
            )
        }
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
    var rollSeqs by remember(seed) { mutableStateOf(List(5) { 0 }) }
    var rollsLeft by remember(seed) { mutableStateOf(2) }
    var playerScores by remember(seed) { mutableStateOf<Map<YatzySlot, Int>>(emptyMap()) }
    var aiScore by remember(seed) { mutableStateOf(0) }
    var finished by remember(seed) { mutableStateOf(false) }

    val playerTotal = playerScores.values.sum()

    fun rollUnheldDice() {
        if (rollsLeft <= 0 || finished) return
        dice = dice.mapIndexed { i, cur -> if (held[i]) cur else Random.nextInt(1, 7) }
        rollSeqs = rollSeqs.mapIndexed { i, seq -> if (held[i]) seq else seq + 1 }
        rollsLeft--
        store.playDiceRattle()
    }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("You" to "$playerTotal", "AI Rival" to "$aiScore", "Rolls Left" to "$rollsLeft"))

        // Burgundy Velvet Casino Dice Tray with 5 Brushed-Gold Ivory 3D Dice + Brass LOCKED Hold Slots
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF4A1221),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.72f)),
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.radialGradient(listOf(Color(0xFF6B1830), Color(0xFF3E0E1B), Color(0xFF240710))))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dice.forEachIndexed { idx, v ->
                        val isHeld = held[idx]
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isHeld) VaultPalette.Gold.copy(alpha = 0.22f) else Color.Transparent)
                                    .border(
                                        width = if (isHeld) 1.6.dp else 0.dp,
                                        color = if (isHeld) VaultPalette.Gold else Color.Transparent,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                            ) {
                                PhysicsLockedPremiumDie3D(
                                    targetValue = v,
                                    rollTriggerId = rollSeqs[idx],
                                    onRollRequest = {
                                        store.playTap()
                                        held = held.mapIndexed { i, h -> if (i == idx) !h else h }
                                    },
                                    onImpactSound = { if (idx == 0) store.playWoodPieceThud() },
                                    dieSize = 44.dp
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (isHeld) VaultPalette.Gold else Color(0x440B0E14),
                                border = BorderStroke(0.8.dp, if (isHeld) Color.White else VaultPalette.Gold.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    if (isHeld) "LOCKED" else "HOLD",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (isHeld) Color(0xFF0B0E14) else Color(0xFFE2E8F0),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { rollUnheldDice() },
                        enabled = rollsLeft > 0 && !finished,
                        modifier = Modifier.weight(1.3f).height(38.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                    ) { Text("Roll Unheld ($rollsLeft left)", fontSize = 12.sp, fontWeight = FontWeight.Black) }
                    OutlinedButton(
                        onClick = { store.playTap(); seed++ },
                        modifier = Modifier.weight(0.9f).height(38.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                    ) { Text("New Match", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFDF8EE)) }
                }
            }
        }

        // Editorial Parchment Scorecard Grid (2 columns × 5 rows)
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFFF7F3EB),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.65f)),
            shadowElevation = 6.dp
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
                                    aiScore += Random.nextInt(8, 24)
                                    dice = List(5) { Random.nextInt(1, 7) }
                                    held = List(5) { false }
                                    rollSeqs = rollSeqs.map { it + 1 }
                                    rollsLeft = 2
                                    store.playGood()
                                    if (nextMap.size == YatzySlot.entries.size) {
                                        finished = true
                                        val finalP = nextMap.values.sum()
                                        if (finalP >= aiScore) {
                                            store.recordWin(GameId.YATZY_DICE, score = finalP, message = "Yatzy Champion $finalP – $aiScore!")
                                        } else {
                                            store.recordLoss(GameId.YATZY_DICE, "AI Rival Won $aiScore – $finalP!")
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                shape = RoundedCornerShape(10.dp),
                                color = if (locked != null) Color(0xFFDCFCE7) else Color(0xFFFFFDF9),
                                border = BorderStroke(1.2.dp, if (locked != null) VaultPalette.Emerald else Color(0xFFD6CEBE))
                            ) {
                                Row(
                                    Modifier.fillMaxSize().padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(slot.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        if (locked != null) "$locked" else "+$preview",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (locked != null) Color(0xFF15803D) else Color(0xFFB45309)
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

private data class ActiveBreakerBall(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val active: Boolean = true
)

private fun buildBrickFormationForLevel(level: Int): List<BrickBlock> {
    val palette = listOf(
        Color(0xFFEC4899), Color(0xFF38BDF8), Color(0xFF22C55E),
        Color(0xFFF59E0B), Color(0xFFA855F7), Color(0xFFEF4444)
    )
    val baseHp = (1 + (level - 1) / 2).coerceAtMost(6)
    val out = mutableListOf<BrickBlock>()
    val pattern = (level - 1) % 4
    for (r in 0..3) {
        for (c in 0..5) {
            val include = when (pattern) {
                0 -> (r + c) % 2 == 0 || r == 0 // Classic diamond weave (12-15 bricks)
                1 -> (r == 0 || r == 3 || c == 0 || c == 5 || (r == 1 && c in 2..3)) // Neon Fortress
                2 -> (c in r..(5 - r)) || r == 2 // Inverted Pyramid
                else -> (r != 2 || c % 2 == 0) // Twin Towers
            }
            if (include) {
                val hp = (baseHp + (if (r == 0) 1 else 0)).coerceAtMost(8)
                out += BrickBlock(r, c, hp, palette[(r * 2 + c + level) % palette.size])
            }
        }
    }
    return out
}

@Composable
fun BrickBreakerGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val profile = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 48) }
    val cols = 6
    val rows = 7
    val volleyBalls = remember(activeLevel) { (4 + (activeLevel - 1) / 2).coerceAtMost(8) }
    val textMeasurer = rememberTextMeasurer()

    var score by remember(activeLevel, state.gameSessionKey) { mutableStateOf(0) }
    var turnCount by remember(activeLevel, state.gameSessionKey) { mutableStateOf(1) }
    var aimDeg by remember(activeLevel, state.gameSessionKey) { mutableStateOf(-72f) } // -158..-22 deg
    var launching by remember(activeLevel, state.gameSessionKey) { mutableStateOf(false) }
    var launchX by remember(activeLevel, state.gameSessionKey) { mutableStateOf(0.5f) }
    var liveBalls by remember(activeLevel, state.gameSessionKey) { mutableStateOf<List<ActiveBreakerBall>>(emptyList()) }
    var bricks by remember(activeLevel, state.gameSessionKey) { mutableStateOf(buildBrickFormationForLevel(activeLevel)) }
    val initialBrickCount = remember(activeLevel, state.gameSessionKey) { bricks.size.coerceAtLeast(1) }
    var finished by remember(activeLevel, state.gameSessionKey) { mutableStateOf(false) }

    LaunchedEffect(launching) {
        if (!launching || finished) return@LaunchedEffect
        val rad = aimDeg * (kotlin.math.PI / 180.0)
        val speed = 0.025f
        val initVx = (cos(rad) * speed).toFloat()
        val initVy = (sin(rad) * speed).toFloat()
        val balls = MutableList(volleyBalls) {
            ActiveBreakerBall(launchX, 0.92f, initVx, initVy, active = false)
        }
        var curBricks = bricks
        var nextLaunchX: Float? = null
        var frame = 0
        val cellW = 1f / cols
        val cellH = 0.66f / rows

        while (frame < 520) {
            frame++
            // Stagger launch of each ball in the volley every 5 frames!
            val toActivate = (frame - 1) / 5
            if (toActivate in balls.indices && !balls[toActivate].active && (frame - 1) % 5 == 0) {
                balls[toActivate] = balls[toActivate].copy(active = true)
            }

            var anyMoving = false
            for (i in balls.indices) {
                val b = balls[i]
                if (!b.active) {
                    if (i > toActivate) anyMoving = true
                    continue
                }
                var nx = b.x + b.vx
                var ny = b.y + b.vy
                var nvx = b.vx
                var nvy = b.vy

                if (nx <= 0.03f || nx >= 0.97f) {
                    nvx = -nvx
                    nx = nx.coerceIn(0.03f, 0.97f)
                }
                if (ny <= 0.03f) {
                    nvy = -nvy
                    ny = 0.03f
                }

                // Brick collision with proper X/Y bounce reflection
                val hitIdx = curBricks.indexOfFirst { br ->
                    val x0 = br.c * cellW; val x1 = x0 + cellW
                    val y0 = 0.06f + br.r * cellH; val y1 = y0 + cellH
                    nx in x0..x1 && ny in y0..y1
                }
                if (hitIdx >= 0) {
                    val hit = curBricks[hitIdx]
                    val x0 = hit.c * cellW; val x1 = x0 + cellW
                    val y0 = 0.06f + hit.r * cellH; val y1 = y0 + cellH
                    val overlapX = minOf(nx - x0, x1 - nx)
                    val overlapY = minOf(ny - y0, y1 - ny)
                    if (overlapX < overlapY) nvx = -nvx else nvy = -nvy
                    score += 15
                    store.playBubblePop(comboStreak = (frame % 6))
                    curBricks = if (hit.hp <= 1) curBricks.filterIndexed { idx, _ -> idx != hitIdx }
                    else curBricks.mapIndexed { idx, br -> if (idx == hitIdx) br.copy(hp = br.hp - 1) else br }
                    bricks = curBricks
                }

                if (ny >= 0.93f && nvy > 0f) {
                    if (nextLaunchX == null) nextLaunchX = nx.coerceIn(0.14f, 0.86f)
                    balls[i] = b.copy(x = nx, y = 0.92f, active = false)
                } else {
                    balls[i] = ActiveBreakerBall(nx, ny, nvx, nvy, active = true)
                    anyMoving = true
                }
            }
            liveBalls = balls.filter { it.active }
            if (curBricks.isEmpty()) break
            if (!anyMoving) break
            delay(16L)
        }

        liveBalls = emptyList()
        if (nextLaunchX != null) launchX = nextLaunchX!!
        store.updateVaultBestScore(state.activeVaultGame, score)

        if (curBricks.isEmpty()) {
            finished = true
            store.recordVaultWin(
                state.activeVaultGame,
                score = score.coerceAtLeast(220 + activeLevel * 55),
                message = "Wave Lv.$activeLevel Cleared!"
            )
        } else {
            // Advance existing bricks down 1 row (check danger zone!)
            val shifted = curBricks.map { it.copy(r = it.r + 1) }
            if (shifted.any { it.r >= rows }) {
                finished = true
                bricks = shifted.filter { it.r < rows }
                store.recordVaultLoss(
                    state.activeVaultGame,
                    title = "Bricks Reached Base!",
                    subtitle = "Scored $score pts on Lv.$activeLevel — aim steeper for bounce chains!"
                )
            } else {
                bricks = shifted
                turnCount++
            }
        }
        launching = false
    }

    val clearedPct = ((initialBrickCount - bricks.size).toFloat() / initialBrickCount).coerceIn(0f, 1f)

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Level" to "Lv.$activeLevel",
                "Volley" to "×$volleyBalls Balls",
                "Bricks" to "${bricks.size} Left"
            )
        )

        // Wave Clear Progress Bar
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${profile.tier.label} • Drag arena to aim & release",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = VaultPalette.Gold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${(clearedPct * 100).toInt()}% Cleared",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFCBD5E1),
                    maxLines = 1,
                    softWrap = false
                )
            }
            Box(
                Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                Box(
                    Modifier.fillMaxWidth(clearedPct.coerceAtLeast(0.04f)).fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(listOf(VaultPalette.Pink, VaultPalette.Sky, VaultPalette.Gold)))
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 390.dp)
            val latestLaunching by rememberUpdatedState(launching)
            val latestFinished by rememberUpdatedState(finished)
            val latestLaunchX by rememberUpdatedState(launchX)

            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF070C1A),
                border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.72f)),
                shadowElevation = 16.dp
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(activeLevel, state.gameSessionKey) {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    if (latestLaunching || latestFinished) return@detectDragGestures
                                    val ox = latestLaunchX * size.width
                                    val oy = 0.92f * size.height
                                    val dx = pos.x - ox
                                    val dy = (pos.y - oy).coerceAtMost(-18f)
                                    val deg = (kotlin.math.atan2(dy.toDouble(), dx.toDouble()) * 180.0 / kotlin.math.PI).toFloat()
                                    aimDeg = deg.coerceIn(-158f, -22f)
                                },
                                onDrag = { change, _ ->
                                    if (latestLaunching || latestFinished) return@detectDragGestures
                                    change.consume()
                                    val pos = change.position
                                    val ox = latestLaunchX * size.width
                                    val oy = 0.92f * size.height
                                    val dx = pos.x - ox
                                    val dy = (pos.y - oy).coerceAtMost(-18f)
                                    val deg = (kotlin.math.atan2(dy.toDouble(), dx.toDouble()) * 180.0 / kotlin.math.PI).toFloat()
                                    aimDeg = deg.coerceIn(-158f, -22f)
                                },
                                onDragEnd = {
                                    if (!latestLaunching && !latestFinished) {
                                        store.playTap()
                                        launching = true
                                    }
                                }
                            )
                        }
                ) {
                    val cellW = size.width / cols
                    val cellH = (size.height * 0.66f) / rows

                    // Subtle neon arena grid + danger threshold line
                    val dangerY = size.height * 0.06f + rows * cellH
                    drawLine(
                        color = Color(0xFFEF4444).copy(alpha = 0.45f),
                        start = Offset(12f, dangerY),
                        end = Offset(size.width - 12f, dangerY),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )

                    // 3D Glossy Beveled Bricks with HP Numbers
                    bricks.forEach { br ->
                        val left = br.c * cellW + 4f
                        val top = size.height * 0.06f + br.r * cellH + 4f
                        val bw = cellW - 8f
                        val bh = cellH - 8f
                        // Cast drop shadow
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.42f),
                            topLeft = Offset(left + 2f, top + 3.5f),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(10f, 10f)
                        )
                        // Base 3D body gradient
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(br.color.copy(alpha = 0.98f), br.color.copy(alpha = 0.72f)),
                                startY = top,
                                endY = top + bh
                            ),
                            topLeft = Offset(left, top),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(10f, 10f)
                        )
                        // Top glossy specular strip
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.34f),
                            topLeft = Offset(left + 3f, top + 2.5f),
                            size = Size(bw - 6f, bh * 0.28f),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                        // Rim stroke
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.50f),
                            topLeft = Offset(left, top),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(10f, 10f),
                            style = Stroke(width = 1.5f)
                        )
                        val hpLayout = textMeasurer.measure(
                            text = "${br.hp}",
                            style = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
                        )
                        drawText(
                            textLayoutResult = hpLayout,
                            topLeft = Offset(
                                left + (bw - hpLayout.size.width) * 0.5f,
                                top + (bh - hpLayout.size.height) * 0.5f
                            )
                        )
                    }

                    // Dotted Plasma Laser Aim Guide stopping cleanly at the first hit brick or wall!
                    val origin = Offset(launchX * size.width, 0.92f * size.height)
                    if (!launching && !finished) {
                        val rad = aimDeg * (kotlin.math.PI / 180.0)
                        val ux = cos(rad).toFloat()
                        val uy = sin(rad).toFloat()
                        val tx = if (ux > 0.001f) (size.width * 0.97f - origin.x) / ux else if (ux < -0.001f) (size.width * 0.03f - origin.x) / ux else 9999f
                        val ty = if (uy < -0.001f) (size.height * 0.03f - origin.y) / uy else 9999f
                        var bestT = minOf(tx, ty, size.height * 0.78f * profile.aimGuideScale).coerceAtLeast(24f)
                        // Slab ray-AABB test against every brick so laser stops cleanly OUTSIDE the first hit brick
                        val padR = 8f
                        bricks.forEach { br ->
                            val minX = br.c * cellW + 4f - padR
                            val maxX = (br.c + 1) * cellW - 4f + padR
                            val minY = size.height * 0.06f + br.r * cellH + 4f - padR
                            val maxY = size.height * 0.06f + (br.r + 1) * cellH - 4f + padR
                            val t1 = if (kotlin.math.abs(ux) > 0.0001f) (minX - origin.x) / ux else if (origin.x in minX..maxX) -9999f else 9999f
                            val t2 = if (kotlin.math.abs(ux) > 0.0001f) (maxX - origin.x) / ux else if (origin.x in minX..maxX) 9999f else -9999f
                            val t3 = if (kotlin.math.abs(uy) > 0.0001f) (minY - origin.y) / uy else if (origin.y in minY..maxY) -9999f else 9999f
                            val t4 = if (kotlin.math.abs(uy) > 0.0001f) (maxY - origin.y) / uy else if (origin.y in minY..maxY) 9999f else -9999f
                            val tNear = maxOf(minOf(t1, t2), minOf(t3, t4))
                            val tFar = minOf(maxOf(t1, t2), maxOf(t3, t4))
                            if (tFar >= tNear && tNear > 12f && tNear < bestT) {
                                bestT = tNear
                            }
                        }
                        val endPt = Offset(origin.x + ux * bestT, origin.y + uy * bestT)
                        drawLine(
                            color = VaultPalette.Gold.copy(alpha = 0.88f),
                            start = Offset(origin.x + ux * 11f, origin.y + uy * 11f),
                            end = endPt,
                            strokeWidth = 3.0f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                            cap = StrokeCap.Round
                        )
                        drawCircle(VaultPalette.Gold.copy(alpha = 0.85f), radius = 5.5f, center = endPt)
                        // Launcher halo
                        drawCircle(VaultPalette.Sky.copy(alpha = 0.28f), radius = 17f, center = origin)
                        drawCircle(Color.White, radius = 9.5f, center = origin)
                        drawCircle(VaultPalette.Gold, radius = 9.5f, center = origin, style = Stroke(2.2f))
                    }

                    // Active 60fps Glowing Plasma Balls
                    liveBalls.forEach { b ->
                        val c = Offset(b.x * size.width, b.y * size.height)
                        drawCircle(VaultPalette.Sky.copy(alpha = 0.36f), radius = 14f, center = c)
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color.White, VaultPalette.Sky), center = c, radius = 9f),
                            radius = 8.5f,
                            center = c
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { if (!launching && !finished) { store.playTap(); launching = true } },
                enabled = !launching && !finished,
                colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1.4f).height(38.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) {
                Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Fire ×$volleyBalls Volley", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = {
                    store.playTap()
                    score = 0; turnCount = 1; launching = false; finished = false; liveBalls = emptyList()
                    bricks = buildBrickFormationForLevel(activeLevel)
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(0.9f).height(38.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
            ) {
                Text("Reset", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }
    }
}

// ==================== #49 CLASSIC SNAKE (REAL SWIPE + BIGGER D-PAD + LUSH VISUALS) ====================
@Composable
fun ClassicSnakeGame(state: TopGamesUiState, store: TopGamesStore) {
    val dim = 14
    var speedIdx by remember { mutableStateOf(1) } // 0 Calm, 1 Classic, 2 Turbo
    val tickMs = when (speedIdx) { 0 -> 195L; 1 -> 145L; else -> 105L }
    var running by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var snake by remember { mutableStateOf(listOf(7 to 6, 7 to 5, 7 to 4, 7 to 3)) }
    var dir by remember { mutableStateOf(0 to 1) } // right
    var nextDir by remember { mutableStateOf(0 to 1) }
    var food by remember { mutableStateOf(4 to 10) }
    var score by remember { mutableStateOf(0) }

    fun steer(target: Pair<Int, Int>) {
        if (gameOver) return
        // Prevent 180-degree reverse into own neck
        if (target.first + dir.first == 0 && target.second + dir.second == 0) return
        nextDir = target
        if (!running) running = true
    }

    fun resetSnake() {
        snake = listOf(7 to 6, 7 to 5, 7 to 4, 7 to 3)
        dir = 0 to 1
        nextDir = 0 to 1
        food = 4 to 10
        score = 0
        gameOver = false
        running = true
        store.clearOutcome()
    }

    LaunchedEffect(running, speedIdx) {
        while (running && !gameOver) {
            delay(tickMs)
            dir = nextDir
            val head = snake.first()
            val next = (head.first + dir.first) to (head.second + dir.second)
            if (next.first !in 0 until dim || next.second !in 0 until dim || next in snake.dropLast(1)) {
                gameOver = true
                running = false
                store.updateBestScore(GameId.CLASSIC_SNAKE, score)
                store.recordLoss(GameId.CLASSIC_SNAKE, "Snake Crashed! Score: $score")
            } else {
                val ate = next == food
                val ns = if (ate) listOf(next) + snake else listOf(next) + snake.dropLast(1)
                snake = ns
                if (ate) {
                    score += 10
                    store.playBubblePop()
                    val open = (0 until dim).flatMap { r -> (0 until dim).map { c -> r to c } }.filterNot { it in ns }
                    if (open.isEmpty()) {
                        running = false
                        store.recordWin(GameId.CLASSIC_SNAKE, score = score, message = "Full Arena Mastered!")
                    } else {
                        food = open[Random.nextInt(open.size)]
                    }
                    if (score > 0 && score % 30 == 0) store.updateBestScore(GameId.CLASSIC_SNAKE, score)
                }
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(
            listOf(
                "Score" to "$score",
                "Length" to "${snake.size}",
                "Best" to "${maxOf(score, store.statsFor(GameId.CLASSIC_SNAKE).bestScore)}"
            )
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Calm", "Classic", "Turbo").forEachIndexed { idx, label ->
                FilterChip(
                    selected = speedIdx == idx,
                    onClick = { store.playTap(); speedIdx = idx },
                    label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 360.dp)
            Surface(
                modifier = Modifier
                    .size(side)
                    .pointerInput(Unit) {
                        var dragAccum = Offset.Zero
                        var steered = false
                        detectDragGestures(
                            onDragStart = { dragAccum = Offset.Zero; steered = false },
                            onDrag = { change, amount ->
                                change.consume()
                                if (steered) return@detectDragGestures
                                dragAccum += amount
                                if (abs(dragAccum.x) > 18f || abs(dragAccum.y) > 18f) {
                                    steered = true
                                    if (abs(dragAccum.x) >= abs(dragAccum.y)) {
                                        steer(if (dragAccum.x > 0f) 0 to 1 else 0 to -1)
                                    } else {
                                        steer(if (dragAccum.y > 0f) 1 to 0 else -1 to 0)
                                    }
                                }
                            }
                        )
                    },
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF0D2818),
                border = BorderStroke(2.5.dp, Color(0xFF22C55E).copy(alpha = 0.65f))
            ) {
                Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                    val cell = size.width / dim
                    // 1. Lush alternating arcade grass checkerboard
                    for (r in 0 until dim) {
                        for (c in 0 until dim) {
                            val tileColor = if ((r + c) % 2 == 0) Color(0xFF143A26) else Color(0xFF10311F)
                            drawRect(tileColor, Offset(c * cell, r * cell), Size(cell, cell))
                        }
                    }

                    // 2. Juicy Red Apple with Gloss & Green Leaf
                    val fc = Offset((food.second + 0.5f) * cell, (food.first + 0.5f) * cell)
                    drawCircle(Color(0xFFEF4444).copy(alpha = 0.28f), radius = cell * 0.58f, center = fc)
                    drawCircle(Color(0xFFDC2626), radius = cell * 0.40f, center = fc)
                    drawCircle(Color(0xFFFF8A8A), radius = cell * 0.14f, center = Offset(fc.x - cell * 0.12f, fc.y - cell * 0.12f))
                    // Stem + Leaf
                    drawLine(Color(0xFF92400E), Offset(fc.x, fc.y - cell * 0.34f), Offset(fc.x + cell * 0.05f, fc.y - cell * 0.48f), strokeWidth = 2.5f, cap = StrokeCap.Round)
                    drawOval(Color(0xFF4ADE80), topLeft = Offset(fc.x + cell * 0.02f, fc.y - cell * 0.48f), size = Size(cell * 0.22f, cell * 0.13f))

                    // 3. Smooth Connected Emerald Snake Body
                    if (snake.size >= 2) {
                        val bodyPath = Path().apply {
                            snake.forEachIndexed { idx, (r, c) ->
                                val pt = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
                                if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                            }
                        }
                        drawPath(bodyPath, Color(0xFF15803D), style = Stroke(width = cell * 0.78f, cap = StrokeCap.Round))
                        drawPath(bodyPath, Color(0xFF22C55E), style = Stroke(width = cell * 0.60f, cap = StrokeCap.Round))
                    }
                    // Subtle scales along body
                    snake.drop(1).forEachIndexed { idx, (r, c) ->
                        val pt = Offset((c + 0.5f) * cell, (r + 0.5f) * cell)
                        val rad = cell * (0.20f - (idx * 0.004f).coerceAtMost(0.08f))
                        drawCircle(Color(0xFF86EFAC).copy(alpha = 0.45f), radius = rad, center = pt)
                    }

                    // 4. Snake Head + Directional Eyes + Forked Red Tongue
                    val (hr, hc) = snake.first()
                    val headCenter = Offset((hc + 0.5f) * cell, (hr + 0.5f) * cell)
                    val tongueEnd = Offset(headCenter.x + dir.second * cell * 0.58f, headCenter.y + dir.first * cell * 0.58f)
                    drawLine(Color(0xFFEF4444), headCenter, tongueEnd, strokeWidth = 3f, cap = StrokeCap.Round)
                    drawCircle(Color(0xFF16A34A), radius = cell * 0.46f, center = headCenter)
                    drawCircle(Color(0xFF4ADE80), radius = cell * 0.36f, center = headCenter)
                    // Two directional eyes
                    val perpX = -dir.first * cell * 0.18f
                    val perpY = dir.second * cell * 0.18f
                    val fwdX = dir.second * cell * 0.14f
                    val fwdY = dir.first * cell * 0.14f
                    val eye1 = Offset(headCenter.x + fwdX + perpX, headCenter.y + fwdY + perpY)
                    val eye2 = Offset(headCenter.x + fwdX - perpX, headCenter.y + fwdY - perpY)
                    drawCircle(Color.White, radius = cell * 0.12f, center = eye1)
                    drawCircle(Color.White, radius = cell * 0.12f, center = eye2)
                    drawCircle(Color(0xFF0F172A), radius = cell * 0.06f, center = Offset(eye1.x + fwdX * 0.25f, eye1.y + fwdY * 0.25f))
                    drawCircle(Color(0xFF0F172A), radius = cell * 0.06f, center = Offset(eye2.x + fwdX * 0.25f, eye2.y + fwdY * 0.25f))
                }
            }
        }

        // Bigger Ergonomic Arcade D-Pad + Start/Pause Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = { steer(0 to -1) },
                modifier = Modifier.size(54.dp)
            ) { Icon(Icons.Rounded.ArrowBack, "Left", modifier = Modifier.size(28.dp)) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalIconButton(
                    onClick = { steer(-1 to 0) },
                    modifier = Modifier.size(54.dp)
                ) { Icon(Icons.Rounded.ArrowUpward, "Up", modifier = Modifier.size(28.dp)) }
                FilledTonalIconButton(
                    onClick = { steer(1 to 0) },
                    modifier = Modifier.size(54.dp)
                ) { Icon(Icons.Rounded.ArrowDownward, "Down", modifier = Modifier.size(28.dp)) }
            }
            FilledTonalIconButton(
                onClick = { steer(0 to 1) },
                modifier = Modifier.size(54.dp)
            ) { Icon(Icons.Rounded.ArrowForward, "Right", modifier = Modifier.size(28.dp)) }

            Spacer(Modifier.width(4.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = { store.playTap(); if (gameOver) resetSnake() else running = !running },
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
                ) {
                    Text(
                        if (gameOver) "Play Again" else if (running) "Pause" else "Start",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text("Swipe arena or tap pad", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
