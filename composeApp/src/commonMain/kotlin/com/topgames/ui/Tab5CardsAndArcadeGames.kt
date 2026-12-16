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
internal enum class CardSuit(val symbol: String, val isRed: Boolean) {
    SPADES("♠", false), HEARTS("♥", true), CLUBS("♣", false), DIAMONDS("♦", true)
}

internal data class PlayingCard(val rank: Int, val suit: CardSuit, val faceUp: Boolean = true) {
    val label: String
        get() = when (rank) {
            1 -> "A"; 11 -> "J"; 12 -> "Q"; 13 -> "K"; else -> "$rank"
        }
}

internal fun fullShuffledDeck(seed: Int): List<PlayingCard> =
    CardSuit.entries.flatMap { s -> (1..13).map { r -> PlayingCard(r, s, faceUp = true) } }
        .shuffled(Random(seed * 71 + 19))

@Composable
internal fun MiniCardChip(
    card: PlayingCard?,
    selected: Boolean = false,
    hinted: Boolean = false,
    playable: Boolean = true,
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
    val liftY = if (selected) -7f else if (playable && onClick != null) -2f else 0f
    val surfaceMod = (if (onClick != null && playable) modifier.clickable { onClick() } else modifier).graphicsLayer {
        if (card != null) {
            rotationY = flipDeg
            translationY = liftY
            alpha = if (playable || showBack) 1f else 0.56f
            cameraDistance = 14f * density
        }
    }

    Surface(
        modifier = surfaceMod,
        shape = RoundedCornerShape(9.dp),
        color = bg,
        shadowElevation = if (card != null) (if (selected || hinted) 12.dp else if (playable) 6.dp else 2.dp) else 0.dp,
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
        com.topgames.ui.SafeBrush.radialGradient(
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
                QuietButton(
                    onClick = {
                        val snap = undoStack.lastOrNull() ?: return@QuietButton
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
                    QuietButton(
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
                    onClick = { store.playCardRiffle(); dealOffset++ },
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
                            brush = com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, VaultPalette.Sky), center = c, radius = 9f),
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
            QuietButton(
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
