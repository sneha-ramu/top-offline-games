package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// =====================================================================================
// BATCH #7A POLISHED GAMES (Play-Store Studio Standard):
//   #22 Dominoes Draw         (Emerald Club Felt, Ivory Tiles, Boneyard, AI/2P & Hint)
//   #36 Word Search           (Cream Paper Grid, Themed Packs, Capsule Highlight & Hint)
//   #37 Letter Wheel          (Words of Wonders Style Wheel, Target Grid, Shuffle & Hint)
//   #10 Word Links 4x4        (NYT Connections Style 4-Color Groups, 4 Lives & Hint)
//   #34 15-Slide Puzzle       (Mahogany 3x3 -> 4x4 Solvable Tiles, Multi-Slide & Hint)
// =====================================================================================

// =====================================================================================
// #22 DOMINOES DRAW — IVORY TILES, BONEYARD, AI TIERS / 2P & HINT
// =====================================================================================

private data class B7ADomino(val a: Int, val b: Int) {
    val pipSum: Int get() = a + b
    fun matches(v: Int): Boolean = a == v || b == v
    fun flipped(): B7ADomino = B7ADomino(b, a)
}

@Composable
private fun B7ADominoTileView(
    tile: B7ADomino,
    horizontal: Boolean,
    highlighted: Boolean = false,
    playable: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val pipColors = listOf(
        Color(0xFF0F172A), Color(0xFF0284C7), Color(0xFF16A34A), Color(0xFFDC2626),
        Color(0xFF7C3AED), Color(0xFFD97706), Color(0xFF0F172A)
    )
    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null && playable,
        shape = RoundedCornerShape(8.dp),
        color = if (playable) Color(0xFFFFFBF0) else Color(0xFFCBD5E1),
        shadowElevation = if (highlighted) 8.dp else 4.dp,
        border = BorderStroke(if (highlighted) 2.2.dp else 1.2.dp, if (highlighted) VaultPalette.Gold else Color(0xFFD6C7A9)),
        modifier = modifier
    ) {
        if (horizontal) {
            Row(Modifier.fillMaxSize().padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Text("${tile.a}", fontSize = 14.sp, fontWeight = FontWeight.Black, color = pipColors[tile.a % 7])
                }
                Box(Modifier.width(1.5.dp).fillMaxHeight(0.75f).background(Color(0xFF94A3B8)))
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Text("${tile.b}", fontSize = 14.sp, fontWeight = FontWeight.Black, color = pipColors[tile.b % 7])
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("${tile.a}", fontSize = 15.sp, fontWeight = FontWeight.Black, color = pipColors[tile.a % 7])
                }
                Box(Modifier.height(1.5.dp).fillMaxWidth(0.75f).background(Color(0xFF94A3B8)))
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("${tile.b}", fontSize = 15.sp, fontWeight = FontWeight.Black, color = pipColors[tile.b % 7])
                }
            }
        }
    }
}

@Composable
fun DominoesDrawGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 22) }
    val tier = b5TierIndex(activeLevel)
    var vsBot by remember(state.gameSessionKey) { mutableStateOf(true) }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx-$vsBot"

    val deal = remember(matchKey) {
        val full = ArrayList<B7ADomino>(28)
        for (i in 0..6) for (j in i..6) full += B7ADomino(i, j)
        full.shuffle(Random(activeLevel * 59 + roundIdx * 23 + 22))
        Triple(full.take(7), full.subList(7, 14), full.drop(14))
    }

    var p1Hand by remember(matchKey) { mutableStateOf<List<B7ADomino>>(deal.first) }
    var p2Hand by remember(matchKey) { mutableStateOf<List<B7ADomino>>(deal.second) }
    var boneyard by remember(matchKey) { mutableStateOf(deal.third) }
    var chain by remember(matchKey) { mutableStateOf<List<B7ADomino>>(emptyList()) }
    var p1Turn by remember(matchKey) { mutableStateOf(true) }
    var hintIdx by remember(matchKey) { mutableStateOf<Int?>(null) }
    var hintsLeft by remember(matchKey) { mutableStateOf(5) }
    var passes by remember(matchKey) { mutableStateOf(0) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val leftEnd = chain.firstOrNull()?.a
    val rightEnd = chain.lastOrNull()?.b

    fun canPlay(t: B7ADomino): Boolean = chain.isEmpty() || t.matches(leftEnd!!) || t.matches(rightEnd!!)

    fun finishByPips() {
        if (finished) return
        finished = true
        val p1Pips = p1Hand.sumOf { it.pipSum }
        val p2Pips = p2Hand.sumOf { it.pipSum }
        when {
            p1Pips < p2Pips -> store.recordVaultWin(state.activeVaultGame, 280 + (p2Pips - p1Pips) * 10, "Blocked win! You had $p1Pips pips vs $p2Pips.")
            p2Pips < p1Pips -> if (vsBot) store.recordVaultLoss(state.activeVaultGame, "AI Wins on Pips", "AI had $p2Pips pips vs your $p1Pips.") else store.recordVaultWin(state.activeVaultGame, 260, "Player 2 wins on pips!")
            else -> store.recordVaultDraw(state.activeVaultGame, "Pip Tie!", "Both hands tied at $p1Pips pips.")
        }
    }

    fun playTile(idx: Int, forP1: Boolean): Boolean {
        val hand = if (forP1) p1Hand else p2Hand
        if (idx !in hand.indices || finished) return false
        val t = hand[idx]
        if (!canPlay(t)) return false
        val nextChain = when {
            chain.isEmpty() -> listOf(t)
            t.b == leftEnd -> listOf(t) + chain
            t.a == leftEnd -> listOf(t.flipped()) + chain
            t.a == rightEnd -> chain + t
            else -> chain + t.flipped()
        }
        val nextHand = hand.toMutableList().also { it.removeAt(idx) }
        chain = nextChain
        if (forP1) p1Hand = nextHand else p2Hand = nextHand
        passes = 0
        hintIdx = null
        store.playWoodPieceThud()

        if (nextHand.isEmpty() && !finished) {
            finished = true
            if (forP1) {
                val oppPips = p2Hand.sumOf { it.pipSum }
                store.recordVaultWin(state.activeVaultGame, 320 + oppPips * 8, "Domino! Hand cleared (+$oppPips opponent pips).")
            } else {
                if (vsBot) store.recordVaultLoss(state.activeVaultGame, "AI Cleared Hand", "The ${diff.tier.label} bot played its last tile.")
                else store.recordVaultWin(state.activeVaultGame, 300, "Player 2 cleared their hand!")
            }
            return true
        }
        p1Turn = !forP1
        return true
    }

    fun drawOrPass(forP1: Boolean) {
        if (finished) return
        if (boneyard.isNotEmpty()) {
            val drawn = boneyard.first()
            boneyard = boneyard.drop(1)
            if (forP1) p1Hand = p1Hand + drawn else p2Hand = p2Hand + drawn
            store.playClack()
        } else {
            passes++
            store.playTap()
            if (passes >= 2) finishByPips() else p1Turn = !forP1
        }
    }

    // Visible AI Turn
    LaunchedEffect(matchKey, p1Turn, p2Hand.size, finished) {
        if (vsBot && !p1Turn && !finished) {
            delay(460)
            val playable = p2Hand.indices.filter { canPlay(p2Hand[it]) }
            if (playable.isNotEmpty()) {
                val pick = if (tier == 0) playable.first() else playable.maxByOrNull { p2Hand[it].pipSum }!!
                playTile(pick, forP1 = false)
            } else {
                drawOrPass(forP1 = false)
            }
        }
    }

    val activeHand = if (p1Turn || vsBot) p1Hand else p2Hand
    val hasPlayable = activeHand.any { canPlay(it) }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        B5ModePills(listOf("vs AI (${diff.tier.label})", "2P Pass & Play"), if (vsBot) 0 else 1) {
            store.playTap(); vsBot = (it == 0)
        }
        VaultStatBar(listOf(
            "You" to "${p1Hand.size} tiles",
            (if (vsBot) "AI" else "P2") to "${p2Hand.size} tiles",
            "Boneyard" to "${boneyard.size}"
        ))
        B5TurnPill(
            text = when {
                finished -> "Match Complete"
                !p1Turn && vsBot -> "AI (${diff.tier.label}) is thinking…"
                !hasPlayable -> if (boneyard.isNotEmpty()) "No Match — Tap Draw Tile!" else "No Match — Tap Pass"
                else -> "${if (p1Turn) "Your" else "P2"} Turn • Match ${leftEnd ?: "Any"} or ${rightEnd ?: "Any"}"
            },
            accent = if (p1Turn) VaultPalette.Emerald else VaultPalette.Coral
        )

        // Emerald Felt Domino Table
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0A3A26),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Box(
                Modifier.fillMaxSize().background(
                    com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF145C3E), Color(0xFF062417)))
                ).padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                if (chain.isEmpty()) {
                    Text(
                        "Tap any domino below to start the chain",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = VaultPalette.Gold.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "OPEN ENDS:  [ $leftEnd ]  ···  [ $rightEnd ]",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = VaultPalette.Gold,
                            maxLines = 1, softWrap = false
                        )
                        val rows = chain.takeLast(16).chunked(4)
                        rows.forEach { rowTiles ->
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                rowTiles.forEach { t ->
                                    B7ADominoTileView(
                                        tile = t,
                                        horizontal = true,
                                        modifier = Modifier.size(width = 72.dp, height = 36.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Player Hand Rack
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF151B26),
            border = BorderStroke(1.2.dp, VaultPalette.Gold.copy(alpha = 0.45f))
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
            ) {
                activeHand.take(7).forEachIndexed { idx, tile ->
                    val ok = canPlay(tile) && (!vsBot || p1Turn) && !finished
                    B7ADominoTileView(
                        tile = tile,
                        horizontal = false,
                        highlighted = hintIdx == idx,
                        playable = ok,
                        onClick = { playTile(idx, forP1 = p1Turn) },
                        modifier = Modifier.weight(1f).height(64.dp)
                    )
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton(
                label = if (boneyard.isNotEmpty()) "Draw (${boneyard.size})" else "Pass",
                icon = Icons.Rounded.AddBox,
                modifier = Modifier.weight(1f),
                enabled = !finished && (!vsBot || p1Turn) && !hasPlayable
            ) { drawOrPass(forP1 = p1Turn) }
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && hasPlayable && !finished) {
                val best = activeHand.indices.filter { canPlay(activeHand[it]) }.maxByOrNull { activeHand[it].pipSum }
                if (best != null) { hintIdx = best; hintsLeft--; store.playTap() }
            }
            B5PrimaryButton("New", Icons.Rounded.Refresh, Modifier.weight(0.9f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// #36 WORD SEARCH — CURATED THEMES, TAP START->END SELECTION, CAPSULE HIGHLIGHT & HINT
// =====================================================================================

private data class B7AWordSearchPack(val theme: String, val words: List<String>)

private val B7A_WS_PACKS = listOf(
    B7AWordSearchPack("Cosmos", listOf("STAR", "MOON", "MARS", "ORBIT", "COMET")),
    B7AWordSearchPack("Ocean", listOf("WAVE", "REEF", "SHARK", "CORAL", "WHALE")),
    B7AWordSearchPack("Safari", listOf("LION", "ZEBRA", "TIGER", "HIPPO", "RHINO")),
    B7AWordSearchPack("Music", listOf("PIANO", "FLUTE", "DRUMS", "CHORD", "TEMPO")),
    B7AWordSearchPack("Travel", listOf("TRAIN", "PLANE", "MAP", "COAST", "HOTEL")),
    B7AWordSearchPack("Kitchen", listOf("BREAD", "SPICE", "PASTA", "HONEY", "LEMON"))
)

private data class B7APlacedWord(val word: String, val cells: List<Int>)

private fun b7aBuildWordSearch(n: Int, words: List<String>, seed: Int): Pair<CharArray, List<B7APlacedWord>> {
    val rnd = Random(seed)
    val grid = CharArray(n * n) { ' ' }
    val placed = ArrayList<B7APlacedWord>()
    val dirs = listOf(0 to 1, 1 to 0, 1 to 1, -1 to 1)

    for (w in words) {
        var done = false
        for (attempt in 0 until 200) {
            val (dr, dc) = dirs[rnd.nextInt(dirs.size)]
            val r0 = rnd.nextInt(n)
            val c0 = rnd.nextInt(n)
            val rEnd = r0 + dr * (w.length - 1)
            val cEnd = c0 + dc * (w.length - 1)
            if (rEnd !in 0 until n || cEnd !in 0 until n) continue
            var ok = true
            val cells = ArrayList<Int>(w.length)
            for (k in w.indices) {
                val idx = (r0 + dr * k) * n + (c0 + dc * k)
                if (grid[idx] != ' ' && grid[idx] != w[k]) { ok = false; break }
                cells += idx
            }
            if (ok) {
                cells.forEachIndexed { k, idx -> grid[idx] = w[k] }
                placed += B7APlacedWord(w, cells)
                done = true
                break
            }
        }
        if (!done) continue
    }
    for (i in grid.indices) if (grid[i] == ' ') grid[i] = ('A' + rnd.nextInt(26))
    return grid to placed
}

@Composable
fun WordSearchGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 36) }
    val pack = remember(activeLevel) { B7A_WS_PACKS[(activeLevel - 1) % B7A_WS_PACKS.size] }
    val n = if (activeLevel <= 3) 7 else 8
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    val (grid, placedWords) = remember(matchKey) { b7aBuildWordSearch(n, pack.words, activeLevel * 79 + roundIdx * 31 + 36) }
    var foundWords by remember(matchKey) { mutableStateOf<Set<String>>(emptySet()) }
    var startCell by remember(matchKey) { mutableStateOf<Int?>(null) }
    var hintCell by remember(matchKey) { mutableStateOf<Int?>(null) }
    var hintsLeft by remember(matchKey) { mutableStateOf(4) }
    var won by remember(matchKey) { mutableStateOf(false) }

    val foundCells = remember(foundWords, placedWords) {
        placedWords.filter { it.word in foundWords }.flatMap { it.cells }.toSet()
    }

    fun tapCell(idx: Int) {
        if (won) return
        val s = startCell
        if (s == null) {
            startCell = idx
            store.playTap()
            return
        }
        if (s == idx) { startCell = null; store.playTap(); return }
        val r1 = s / n; val c1 = s % n
        val r2 = idx / n; val c2 = idx % n
        val dr = r2 - r1; val dc = c2 - c1
        val steps = maxOf(abs(dr), abs(dc))
        val validLine = (dr == 0 || dc == 0 || abs(dr) == abs(dc)) && steps > 0
        if (validLine) {
            val sr = dr.coerceIn(-1, 1); val sc = dc.coerceIn(-1, 1)
            val lineCells = (0..steps).map { k -> (r1 + sr * k) * n + (c1 + sc * k) }
            val text = lineCells.map { grid[it] }.joinToString("")
            val rev = text.reversed()
            val match = placedWords.firstOrNull { it.word !in foundWords && (it.word == text || it.word == rev) }
            if (match != null) {
                val nextFound = foundWords + match.word
                foundWords = nextFound
                hintCell = null
                store.playGood(nextFound.size)
                if (nextFound.size >= placedWords.size && !won) {
                    won = true
                    store.recordVaultWin(state.activeVaultGame, 260 + activeLevel * 25, "Found all ${placedWords.size} ${pack.theme} words!")
                }
            } else {
                store.playError()
            }
        } else {
            store.playError()
        }
        startCell = null
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Theme" to pack.theme,
            "Found" to "${foundWords.size}/${placedWords.size}",
            "Grid" to "${n}×$n"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Word Search",
            right = "Tap First & Last Letter",
            progress = foundWords.size.toFloat() / placedWords.size.coerceAtLeast(1)
        )

        // Word pills row
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            placedWords.forEach { pw ->
                val done = pw.word in foundWords
                Surface(
                    shape = CircleShape,
                    color = if (done) VaultPalette.Emerald.copy(alpha = 0.22f) else Color(0xFF151B26),
                    border = BorderStroke(1.dp, if (done) VaultPalette.Emerald else Color.White.copy(alpha = 0.16f)),
                    modifier = Modifier.weight(1f).height(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            pw.word,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = if (done) VaultPalette.Emerald else Color.White,
                            textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Cream Paper Letter Grid
        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFFFAF6EE),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for (r in 0 until n) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (c in 0 until n) {
                            val idx = r * n + c
                            val isFound = idx in foundCells
                            val isStart = startCell == idx
                            val isHint = hintCell == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when {
                                            isStart -> VaultPalette.Gold
                                            isHint -> VaultPalette.Sky.copy(alpha = 0.35f)
                                            isFound -> Color(0xFFBBF7D0)
                                            else -> Color.White
                                        }
                                    )
                                    .border(
                                        if (isStart || isHint) 2.dp else 0.8.dp,
                                        when {
                                            isStart -> Color(0xFF92400E)
                                            isHint -> VaultPalette.Sky
                                            isFound -> Color(0xFF16A34A)
                                            else -> Color(0xFFE2E8F0)
                                        },
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable(enabled = !won) { tapCell(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "${grid[idx]}",
                                    fontSize = if (n <= 7) 18.sp else 16.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF0F172A)
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && !won) {
                val missing = placedWords.firstOrNull { it.word !in foundWords }
                if (missing != null) {
                    hintCell = missing.cells.first()
                    startCell = missing.cells.first()
                    hintsLeft--
                    store.playTap()
                }
            }
            B5PrimaryButton("New Grid", Icons.Rounded.Refresh, Modifier.weight(1f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// #37 LETTER WHEEL — WORDS OF WONDERS STYLE WHEEL + TARGET BOXES + SHUFFLE + HINT
// =====================================================================================

private data class B7AWheelPuzzle(val letters: String, val targets: List<String>)

private val B7A_WHEEL_PUZZLES = listOf(
    B7AWheelPuzzle("STARE", listOf("STAR", "RATE", "TEAR", "STARE", "ARTS")),
    B7AWheelPuzzle("STONE", listOf("TONE", "NOTE", "NEST", "STONE", "SENT")),
    B7AWheelPuzzle("HEART", listOf("HEAR", "HEAT", "RATE", "EARTH", "HEART")),
    B7AWheelPuzzle("PLANT", listOf("PLAN", "PANT", "RANT".take(0).ifEmpty { "ANT" }, "PLANT", "TAN")),
    B7AWheelPuzzle("OCEAN", listOf("CONE", "CANE", "ACNE", "ONCE", "OCEAN")),
    B7AWheelPuzzle("LIGHT", listOf("HIT", "LIT", "GILT", "HILT", "LIGHT"))
)

@Composable
fun LetterWheelGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 37) }
    val puzzle = remember(activeLevel) { B7A_WHEEL_PUZZLES[(activeLevel - 1) % B7A_WHEEL_PUZZLES.size] }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var wheelChars by remember(matchKey) { mutableStateOf(puzzle.letters.toList()) }
    var pickedIndices by remember(matchKey) { mutableStateOf<List<Int>>(emptyList()) }
    var found by remember(matchKey) { mutableStateOf<Set<String>>(emptySet()) }
    var hintsLeft by remember(matchKey) { mutableStateOf(4) }
    var won by remember(matchKey) { mutableStateOf(false) }

    val currentWord = pickedIndices.map { wheelChars[it] }.joinToString("")

    fun submitWord() {
        if (won || currentWord.isEmpty()) return
        if (currentWord in puzzle.targets && currentWord !in found) {
            val next = found + currentWord
            found = next
            store.playGood(next.size)
            if (next.size >= puzzle.targets.size && !won) {
                won = true
                store.recordVaultWin(state.activeVaultGame, 280 + activeLevel * 30, "Solved all ${puzzle.targets.size} words on the wheel!")
            }
        } else {
            store.playError()
        }
        pickedIndices = emptyList()
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Found" to "${found.size}/${puzzle.targets.size}",
            "Level" to "$activeLevel",
            "Tier" to diff.tier.label
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • Word Wonders Wheel",
            right = "${(found.size * 100) / puzzle.targets.size}% Complete",
            progress = found.size.toFloat() / puzzle.targets.size
        )

        // Target word slots card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF132238),
            shadowElevation = 12.dp,
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.78f))
        ) {
            Column(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                puzzle.targets.forEach { w ->
                    val solved = w in found
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        w.forEach { ch ->
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (solved) VaultPalette.Emerald else Color(0xFF0A1424))
                                    .border(1.2.dp, if (solved) VaultPalette.Gold else Color.White.copy(alpha = 0.22f), RoundedCornerShape(7.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (solved) "$ch" else "",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Current spelling pill
        B5TurnPill(
            text = if (currentWord.isEmpty()) "Tap Wheel Letters Below" else currentWord,
            accent = VaultPalette.Gold
        )

        // Circular Golden Letter Wheel
        Box(
            modifier = Modifier.size(196.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = CircleShape,
                color = Color(0xFF151B26),
                shadowElevation = 12.dp,
                border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.78f))
            ) {}

            // Center Submit button
            Surface(
                onClick = { submitWord() },
                enabled = currentWord.length >= 3 && !won,
                shape = CircleShape,
                color = if (currentWord.length >= 3) VaultPalette.Gold else Color(0xFF1E293B),
                modifier = Modifier.size(58.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("GO", fontSize = 14.sp, fontWeight = FontWeight.Black, color = if (currentWord.length >= 3) Color(0xFF0B0E14) else Color(0xFF94A3B8))
                }
            }

            wheelChars.forEachIndexed { idx, ch ->
                val angle = (idx * 2.0 * PI / wheelChars.size) - PI / 2.0
                val r = 68f
                val ox = (cos(angle) * r).toFloat().dp
                val oy = (sin(angle) * r).toFloat().dp
                val picked = idx in pickedIndices
                Surface(
                    onClick = {
                        if (won) return@Surface
                        if (picked) {
                            pickedIndices = pickedIndices.filterNot { it == idx }
                        } else {
                            pickedIndices = pickedIndices + idx
                        }
                        store.playTap()
                    },
                    shape = CircleShape,
                    color = if (picked) VaultPalette.Gold else Color(0xFFFFFBF0),
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.5.dp, if (picked) Color.White else VaultPalette.Gold),
                    modifier = Modifier.offset(x = ox, y = oy).size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("$ch", fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A))
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Shuffle", Icons.Rounded.Shuffle, Modifier.weight(1f), enabled = !won) {
                wheelChars = wheelChars.shuffled()
                pickedIndices = emptyList()
                store.playTap()
            }
            B5ToolButton("Clear", Icons.AutoMirrored.Rounded.Backspace, Modifier.weight(0.9f), enabled = pickedIndices.isNotEmpty()) {
                pickedIndices = emptyList(); store.playTap()
            }
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && !won) {
                val nextW = puzzle.targets.firstOrNull { it !in found }
                if (nextW != null) {
                    val nextSet = found + nextW
                    found = nextSet
                    hintsLeft--
                    store.playGood()
                    if (nextSet.size >= puzzle.targets.size && !won) {
                        won = true
                        store.recordVaultWin(state.activeVaultGame, 240, "All words solved!")
                    }
                }
            }
        }
    }
}

// =====================================================================================
// #10 WORD LINKS 4x4 — NYT CONNECTIONS STYLE, 4 COLOR GROUPS, 4 MISTAKES & HINT
// =====================================================================================

private data class B7AConnectGroup(val title: String, val colorHex: Long, val words: List<String>)

private val B7A_CONNECTIONS_LEVELS = listOf(
    listOf(
        B7AConnectGroup("PLANETS", 0xFFFACC15, listOf("MARS", "VENUS", "SATURN", "EARTH")),
        B7AConnectGroup("CARD SUITS", 0xFF34D399, listOf("SPADE", "HEART", "CLUB", "DIAMOND")),
        B7AConnectGroup("CHESS PIECES", 0xFF38BDF8, listOf("ROOK", "BISHOP", "KNIGHT", "PAWN")),
        B7AConnectGroup("COFFEE DRINKS", 0xFFC084FC, listOf("LATTE", "MOCHA", "ESPRESSO", "LUNGO"))
    ),
    listOf(
        B7AConnectGroup("FRUITS", 0xFFFACC15, listOf("MANGO", "PEACH", "GUAVA", "MELON")),
        B7AConnectGroup("WEATHER", 0xFF34D399, listOf("STORM", "FROST", "BREEZE", "DRIZZLE")),
        B7AConnectGroup("INSTRUMENTS", 0xFF38BDF8, listOf("CELLO", "BANJO", "OBOE", "HARP")),
        B7AConnectGroup("METALS", 0xFFC084FC, listOf("GOLD", "SILVER", "BRONZE", "COPPER"))
    ),
    listOf(
        B7AConnectGroup("OCEAN LIFE", 0xFFFACC15, listOf("CORAL", "SQUID", "OTTER", "SHARK")),
        B7AConnectGroup("SPORTS BALLS", 0xFF34D399, listOf("TENNIS", "RUGBY", "GOLF", "POLO")),
        B7AConnectGroup("SPICES", 0xFF38BDF8, listOf("CUMIN", "THYME", "CLOVE", "BASIL")),
        B7AConnectGroup("GEMS", 0xFFC084FC, listOf("RUBY", "TOPAZ", "OPAL", "JADE"))
    )
)

@Composable
fun WordLinks4x4Game(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 10) }
    val groups = remember(activeLevel) { B7A_CONNECTIONS_LEVELS[(activeLevel - 1) % B7A_CONNECTIONS_LEVELS.size] }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var remainingWords by remember(matchKey) {
        mutableStateOf(groups.flatMap { it.words }.shuffled(Random(activeLevel * 61 + roundIdx * 13 + 10)))
    }
    var solvedGroups by remember(matchKey) { mutableStateOf<List<B7AConnectGroup>>(emptyList()) }
    var selected by remember(matchKey) { mutableStateOf<Set<String>>(emptySet()) }
    var mistakesLeft by remember(matchKey) { mutableStateOf(4) }
    var hintsLeft by remember(matchKey) { mutableStateOf(3) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    fun submitSelection() {
        if (selected.size != 4 || finished) return
        val match = groups.firstOrNull { g -> g !in solvedGroups && g.words.toSet() == selected }
        if (match != null) {
            val nextSolved = solvedGroups + match
            solvedGroups = nextSolved
            remainingWords = remainingWords.filterNot { it in match.words }
            selected = emptySet()
            store.playGood(nextSolved.size)
            if (nextSolved.size >= 4 && !finished) {
                finished = true
                store.recordVaultWin(state.activeVaultGame, 320 + mistakesLeft * 40, "All 4 Connections linked!")
            }
        } else {
            mistakesLeft--
            store.playError()
            val oneAway = groups.any { g -> g !in solvedGroups && g.words.count { it in selected } == 3 }
            if (oneAway) store.showToast("One away!")
            selected = emptySet()
            if (mistakesLeft <= 0 && !finished) {
                finished = true
                store.recordVaultLoss(state.activeVaultGame, "Out of Tries", "Try grouping the easiest category first!")
            }
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Groups" to "${solvedGroups.size}/4",
            "Tries" to "●".repeat(mistakesLeft.coerceAtLeast(0)) + "○".repeat((4 - mistakesLeft).coerceAtLeast(0)),
            "Picked" to "${selected.size}/4"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Connections",
            right = "Select 4 Related Words",
            progress = solvedGroups.size / 4f
        )

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF141B29),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Column(
                Modifier.fillMaxSize().padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                solvedGroups.forEach { g ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(g.colorHex),
                        modifier = Modifier.fillMaxWidth().height(54.dp)
                    ) {
                        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text(g.title, fontSize = 12.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A), maxLines = 1, softWrap = false)
                            Text(g.words.joinToString(" • "), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1E293B), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                remainingWords.chunked(4).forEach { rowWords ->
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowWords.forEach { word ->
                            val isSel = word in selected
                            Surface(
                                onClick = {
                                    if (finished) return@Surface
                                    selected = if (isSel) selected - word else if (selected.size < 4) selected + word else selected
                                    store.playTap()
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSel) VaultPalette.Gold else Color(0xFFFFFBF2),
                                border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) Color.White else Color(0xFFD6C7A9)),
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            ) {
                                Box(Modifier.fillMaxSize().padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        word,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF0F172A),
                                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            B5ToolButton("Shuffle", Icons.Rounded.Shuffle, Modifier.weight(0.95f), enabled = !finished) {
                remainingWords = remainingWords.shuffled(); store.playTap()
            }
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && !finished) {
                val target = groups.firstOrNull { it !in solvedGroups }
                if (target != null) {
                    selected = target.words.take(2).toSet()
                    hintsLeft--
                    store.playTap()
                }
            }
            B5PrimaryButton("Submit", Icons.Rounded.Check, Modifier.weight(1.05f), enabled = selected.size == 4 && !finished) {
                submitSelection()
            }
        }
    }
}

// =====================================================================================
// #34 15-SLIDE PUZZLE — 3x3 -> 4x4 MAHOGANY & IVORY SLIDING TILES, GUARANTEED SOLVABLE
// =====================================================================================

private fun b7aSlideShuffled(n: Int, steps: Int, seed: Int): IntArray {
    val rnd = Random(seed)
    val board = IntArray(n * n) { if (it == n * n - 1) 0 else it + 1 }
    var blank = n * n - 1
    var prev = -1
    repeat(steps) {
        val br = blank / n; val bc = blank % n
        val neighbors = listOf((br - 1) to bc, (br + 1) to bc, br to (bc - 1), br to (bc + 1))
            .filter { (r, c) -> r in 0 until n && c in 0 until n }
            .map { (r, c) -> r * n + c }
            .filter { it != prev }
        val pick = neighbors[rnd.nextInt(neighbors.size)]
        board[blank] = board[pick]
        board[pick] = 0
        prev = blank
        blank = pick
    }
    return board
}

@Composable
fun Slide15Game(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 34) }
    val n = if (activeLevel <= 2) 3 else 4
    val shuffleSteps = (18 + activeLevel * 10).coerceAtMost(90)
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var board by remember(matchKey) { mutableStateOf(b7aSlideShuffled(n, shuffleSteps, activeLevel * 83 + roundIdx * 29 + 34)) }
    var moves by remember(matchKey) { mutableStateOf(0) }
    var hintTile by remember(matchKey) { mutableStateOf<Int?>(null) }
    var hintsLeft by remember(matchKey) { mutableStateOf(5) }
    var won by remember(matchKey) { mutableStateOf(false) }

    val inPlace = (0 until n * n - 1).count { board[it] == it + 1 }
    val totalTiles = n * n - 1

    fun slideAt(idx: Int) {
        if (won || board[idx] == 0) return
        val blank = board.indexOf(0)
        val r = idx / n; val c = idx % n
        val br = blank / n; val bc = blank % n
        if (r != br && c != bc) { store.playError(); return }
        val next = board.copyOf()
        if (r == br) {
            val step = if (c < bc) -1 else 1
            var cur = bc
            while (cur != c) {
                next[r * n + cur] = next[r * n + cur + step]
                cur += step
            }
            next[idx] = 0
        } else {
            val step = if (r < br) -1 else 1
            var cur = br
            while (cur != r) {
                next[cur * n + c] = next[(cur + step) * n + c]
                cur += step
            }
            next[idx] = 0
        }
        board = next
        moves++
        hintTile = null
        store.playWoodPieceThud()
        if ((0 until totalTiles).all { next[it] == it + 1 } && !won) {
            won = true
            store.recordVaultWin(state.activeVaultGame, (340 + n * 40 - moves * 2).coerceAtLeast(180), "Solved ${n}×$n Slide in $moves moves!")
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Board" to "${n}×$n",
            "In Place" to "$inPlace/$totalTiles",
            "Moves" to "$moves"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Slide",
            right = "${(inPlace * 100) / totalTiles}% Ordered",
            progress = inPlace.toFloat() / totalTiles
        )

        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF2B1810),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Column(Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (r in 0 until n) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (c in 0 until n) {
                            val idx = r * n + c
                            val v = board[idx]
                            val correct = v != 0 && v == idx + 1
                            val isHint = hintTile == idx
                            if (v == 0) {
                                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1A0D08)))
                            } else {
                                Surface(
                                    onClick = { slideAt(idx) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = when {
                                        isHint -> Color(0xFFD1FAE5)
                                        correct -> Color(0xFFFEF3C7)
                                        else -> Color(0xFFFFFBF2)
                                    },
                                    shadowElevation = 6.dp,
                                    border = BorderStroke(if (isHint || correct) 2.dp else 1.2.dp, if (isHint) VaultPalette.Emerald else if (correct) VaultPalette.Gold else Color(0xFFD6C7A9)),
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("$v", fontSize = if (n == 3) 34.sp else 26.sp, fontWeight = FontWeight.Black, color = Color(0xFF1E293B))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && !won) {
                val blank = board.indexOf(0)
                val br = blank / n; val bc = blank % n
                val adj = listOf((br - 1) to bc, (br + 1) to bc, br to (bc - 1), br to (bc + 1))
                    .filter { (r, c) -> r in 0 until n && c in 0 until n }
                    .map { (r, c) -> r * n + c }
                // Pick neighbor whose value is closer to its goal after moving into blank
                val best = adj.minByOrNull { src ->
                    val v = board[src] - 1
                    abs(br - v / n) + abs(bc - v % n)
                }
                if (best != null) { hintTile = best; hintsLeft--; store.playTap() }
            }
            B5PrimaryButton("New Shuffle", Icons.Rounded.Refresh, Modifier.weight(1.1f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}
