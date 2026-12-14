package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.GameId
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.currentEpochDay
import kotlin.math.abs
import kotlin.random.Random

// Shared compact QWERTY row keyboard for Word & Cipher Vault
@Composable
private fun CompactQwertyPad(
    usedCorrect: Set<Char> = emptySet(),
    usedWrong: Set<Char> = emptySet(),
    onLetter: (Char) -> Unit,
    onBackspace: (() -> Unit)? = null
) {
    val rows = listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEachIndexed { rIdx, row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
            ) {
                for (ch in row) {
                    val bg = when {
                        ch in usedCorrect -> VaultPalette.Emerald
                        ch in usedWrong -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val fg = when {
                        ch in usedCorrect -> Color.White
                        ch in usedWrong -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    Surface(
                        onClick = { onLetter(ch) },
                        shape = RoundedCornerShape(7.dp),
                        color = bg,
                        modifier = Modifier.weight(1f).height(36.dp)
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("$ch", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = fg)
                        }
                    }
                }
                if (rIdx == 2 && onBackspace != null) {
                    Surface(
                        onClick = onBackspace,
                        shape = RoundedCornerShape(7.dp),
                        color = VaultPalette.Coral.copy(alpha = 0.2f),
                        modifier = Modifier.width(44.dp).height(36.dp)
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("⌫", fontSize = 14.sp, fontWeight = FontWeight.Black, color = VaultPalette.Coral)
                        }
                    }
                }
            }
        }
    }
}

// ==================== #35 MINI 5×5 CROSSWORD ====================
private data class MiniCrosswordPuzzle(
    val title: String,
    val grid: List<String>, // 5 rows of 5 chars ('.' = black square)
    val acrossClues: List<String>,
    val downClues: List<String>
)

private val MINI_CROSSWORDS = listOf(
    MiniCrosswordPuzzle(
        "Morning Flight",
        listOf(
            "PLANE",
            "RIVER",
            "OCEAN",
            "TRAIN",
            "STARS"
        ),
        acrossClues = listOf(
            "1A: Aircraft soaring above clouds",
            "2A: Flowing freshwater stream",
            "3A: Vast body of salt water",
            "4A: Commuter vehicle on rails",
            "5A: Bright lights in the night sky"
        ),
        downClues = listOf(
            "1D: P-R-O-T-S vertical starter",
            "2D: L-I-C-R-T second column",
            "5D: E-R-N-N-S final column"
        )
    ),
    MiniCrosswordPuzzle(
        "Cozy Study",
        listOf(
            "CHESS",
            "LIGHT",
            "APPLE",
            "STONE",
            "BRAIN"
        ),
        acrossClues = listOf(
            "1A: 64-square strategy board game",
            "2A: Lamp beam in the dark",
            "3A: Crisp orchard fruit",
            "4A: Smooth garden pebble",
            "5A: Organ trained by logic puzzles"
        ),
        downClues = listOf(
            "1D: First letter spell C-L-A-S-B",
            "3D: Center spine E-G-P-O-A"
        )
    ),
    MiniCrosswordPuzzle(
        "Classic Gems",
        listOf(
            "CLOUD",
            "TIMER",
            "SPARK",
            "PEARL",
            "CROWN"
        ),
        acrossClues = listOf(
            "1A: Fluffy white sky drift",
            "2A: Countdown gadget",
            "3A: Bright electric flash",
            "4A: Lustrous ocean gem",
            "5A: Royal golden headpiece"
        ),
        downClues = listOf(
            "1D: Vertical C-T-S-P-C",
            "5D: Vertical D-R-K-L-N"
        )
    )
)

@Composable
fun MiniCrosswordGame(state: TopGamesUiState, store: TopGamesStore) {
    var puzzleIdx by remember { mutableStateOf(if (state.dailyModeActive) (currentEpochDay().toInt().let { if (it < 0) -it else it }) % MINI_CROSSWORDS.size else 0) }
    val puzzle = MINI_CROSSWORDS[puzzleIdx % MINI_CROSSWORDS.size]
    var entries by remember(puzzleIdx) {
        mutableStateOf(
            List(5) { r -> List(5) { c -> if (c == 0) puzzle.grid[r][c] else ' ' } }
        )
    }
    var selected by remember(puzzleIdx) { mutableStateOf(0 to 1) }
    var won by remember(puzzleIdx) { mutableStateOf(false) }

    fun advanceCursor(r: Int, c: Int): Pair<Int, Int> {
        val nextIdx = (r * 5 + c + 1) % 25
        return (nextIdx / 5) to (nextIdx % 5)
    }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Mini" to puzzle.title, "Row" to "${selected.first + 1} Across", "Solved" to if (won) "100%" else "${entries.flatten().count { it != ' ' }}/25"))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        ) {
            Text(
                puzzle.acrossClues[selected.first],
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 290.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (r in 0..4) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (c in 0..4) {
                                val ch = entries[r][c]
                                val isSel = selected == (r to c)
                                val isRow = selected.first == r
                                val isGood = ch == puzzle.grid[r][c]
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(
                                            when {
                                                isSel -> MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)
                                                won && isGood -> VaultPalette.Emerald.copy(alpha = 0.25f)
                                                isRow -> MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                                else -> MaterialTheme.colorScheme.background
                                            }
                                        )
                                        .border(
                                            if (isSel) 2.dp else 1.dp,
                                            if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                                            RoundedCornerShape(7.dp)
                                        )
                                        .clickable(enabled = !won) { store.playTap(); selected = r to c },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (ch == ' ') "" else "$ch",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (ch != ' ' && !isGood) VaultPalette.Coral else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        CompactQwertyPad(
            onLetter = { letter ->
                if (won) return@CompactQwertyPad
                val (r, c) = selected
                val next = entries.mapIndexed { ri, row -> row.mapIndexed { ci, v -> if (ri == r && ci == c) letter else v } }
                entries = next
                store.playClack()
                val allCorrect = (0..4).all { ri -> (0..4).all { ci -> next[ri][ci] == puzzle.grid[ri][ci] } }
                if (allCorrect) {
                    won = true
                    store.recordWin(GameId.MINI_CROSSWORD, score = 160)
                } else {
                    selected = advanceCursor(r, c)
                }
            },
            onBackspace = {
                if (won) return@CompactQwertyPad
                val (r, c) = selected
                entries = entries.mapIndexed { ri, row -> row.mapIndexed { ci, v -> if (ri == r && ci == c) ' ' else v } }
                store.playTap()
            }
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    if (won) return@OutlinedButton
                    val (r, c) = selected
                    entries = entries.mapIndexed { ri, row -> row.mapIndexed { ci, v -> if (ri == r && ci == c) puzzle.grid[r][c] else v } }
                    selected = advanceCursor(r, c)
                    store.playGood()
                },
                modifier = Modifier.height(34.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) { Text("Reveal Letter", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { store.playTap(); puzzleIdx++ },
                modifier = Modifier.height(34.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("Next Crossword", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #36 WORD SEARCH ====================
private data class WordSearchTheme(val theme: String, val words: List<String>)

private val WORD_SEARCH_THEMES = listOf(
    WordSearchTheme("Aviation & Travel", listOf("FLIGHT", "PILOT", "ATLAS", "CABIN", "TRAIN")),
    WordSearchTheme("Deep Space", listOf("COMET", "ORBIT", "LUNAR", "STAR", "NOVA")),
    WordSearchTheme("World Kitchen", listOf("PASTA", "CURRY", "SUSHI", "BREAD", "MANGO")),
    WordSearchTheme("Nature Trails", listOf("RIVER", "CEDAR", "TRAIL", "CLIFF", "MOSS"))
)

private fun buildWordSearchBoard(theme: WordSearchTheme, seed: Int): Pair<List<List<Char>>, Map<String, List<Pair<Int, Int>>>> {
    val size = 7
    val grid = Array(size) { CharArray(size) { ' ' } }
    val placements = mutableMapOf<String, List<Pair<Int, Int>>>()
    val rng = Random(seed * 47 + 3)

    // Place each word cleanly on its own horizontal row or vertical column
    theme.words.forEachIndexed { idx, w ->
        val r = (idx * 1) % size
        val maxStart = (size - w.length).coerceAtLeast(0)
        val startC = if (maxStart == 0) 0 else rng.nextInt(maxStart + 1)
        val coords = mutableListOf<Pair<Int, Int>>()
        for (i in w.indices) {
            grid[r][startC + i] = w[i]
            coords += (r to (startC + i))
        }
        placements[w] = coords
    }
    val letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    for (r in 0 until size) for (c in 0 until size) {
        if (grid[r][c] == ' ') grid[r][c] = letters[rng.nextInt(letters.length)]
    }
    return List(size) { r -> grid[r].toList() } to placements
}

@Composable
fun WordSearchGame(state: TopGamesUiState, store: TopGamesStore) {
    var themeIdx by remember { mutableStateOf(0) }
    val theme = WORD_SEARCH_THEMES[themeIdx % WORD_SEARCH_THEMES.size]
    val (grid, placements) = remember(themeIdx) { buildWordSearchBoard(theme, themeIdx + 10) }
    var selectedCells by remember(themeIdx) { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    var foundWords by remember(themeIdx) { mutableStateOf<Set<String>>(emptySet()) }
    var won by remember(themeIdx) { mutableStateOf(false) }

    val foundCoords = remember(foundWords, placements) {
        foundWords.flatMap { placements[it].orEmpty() }.toSet()
    }

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Pack" to theme.theme, "Found" to "${foundWords.size}/${theme.words.size}", "Picking" to selectedCells.map { (r, c) -> grid[r][c] }.joinToString("")))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            theme.words.forEach { w ->
                val done = w in foundWords
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (done) VaultPalette.Emerald.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        w,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = if (done) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 360.dp)
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (r in 0..6) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            for (c in 0..6) {
                                val cell = r to c
                                val isSel = cell in selectedCells
                                val isFound = cell in foundCoords
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(
                                            when {
                                                isSel -> VaultPalette.Sky
                                                isFound -> VaultPalette.Emerald.copy(alpha = 0.35f)
                                                else -> MaterialTheme.colorScheme.background
                                            }
                                        )
                                        .clickable(enabled = !won) {
                                            val next = if (cell in selectedCells) selectedCells - cell else selectedCells + cell
                                            val spelled = next.map { (ri, ci) -> grid[ri][ci] }.joinToString("")
                                            val matched = theme.words.firstOrNull { it !in foundWords && (it == spelled || it == spelled.reversed()) }
                                            if (matched != null) {
                                                val nf = foundWords + matched
                                                foundWords = nf
                                                selectedCells = emptyList()
                                                store.playGood()
                                                if (nf.size == theme.words.size) {
                                                    won = true
                                                    store.recordWin(GameId.WORD_SEARCH, score = 140)
                                                }
                                            } else {
                                                selectedCells = next
                                                store.playTap()
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "${grid[r][c]}",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { store.playTap(); selectedCells = emptyList() },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("Clear Selection", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { store.playTap(); themeIdx++ },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
            ) { Text("Next Theme Pack", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #37 LETTER WHEEL ====================
private data class WheelLevel(val letters: String, val targets: List<String>)

private val WHEEL_LEVELS = listOf(
    WheelLevel("EARTH", listOf("ART", "EAR", "HAT", "RATE", "HEAT", "HEART", "EARTH")),
    WheelLevel("STONE", listOf("ONE", "TEN", "TON", "NOTE", "TONE", "NEST", "STONE")),
    WheelLevel("PLAIN", listOf("ALP", "LAP", "NAP", "PAIN", "PLAN", "NAIL", "PLAIN")),
    WheelLevel("SPARK", listOf("ARK", "PAR", "RAP", "PARK", "SPAR", "SPARK"))
)

@Composable
fun LetterWheelGame(state: TopGamesUiState, store: TopGamesStore) {
    var levelIdx by remember { mutableStateOf(0) }
    val level = WHEEL_LEVELS[levelIdx % WHEEL_LEVELS.size]
    var pickedIndices by remember(levelIdx) { mutableStateOf<List<Int>>(emptyList()) }
    var solvedWords by remember(levelIdx) { mutableStateOf<Set<String>>(emptySet()) }
    var won by remember(levelIdx) { mutableStateOf(false) }

    val currentWord = pickedIndices.map { level.letters[it] }.joinToString("")

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Wheel" to "#${levelIdx + 1}", "Unlocked" to "${solvedWords.size}/${level.targets.size}", "Word" to currentWord.ifEmpty { "—" }))

        // Target slots card
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                level.targets.forEach { target ->
                    val unlocked = target in solvedWords
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        target.forEach { ch ->
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (unlocked) VaultPalette.Violet else MaterialTheme.colorScheme.background)
                                    .border(1.dp, if (unlocked) VaultPalette.Violet else MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(if (unlocked) "$ch" else "", fontSize = 15.sp, fontWeight = FontWeight.Black, color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Letter wheel row
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            level.letters.forEachIndexed { idx, ch ->
                val used = idx in pickedIndices
                Surface(
                    onClick = {
                        if (!won && !used) {
                            pickedIndices = pickedIndices + idx
                            store.playTap()
                        }
                    },
                    shape = CircleShape,
                    color = if (used) VaultPalette.Violet else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.5.dp, if (used) Color.White else VaultPalette.Violet.copy(alpha = 0.6f)),
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("$ch", fontSize = 20.sp, fontWeight = FontWeight.Black, color = if (used) Color.White else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { store.playTap(); pickedIndices = emptyList() },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("Clear", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = {
                    if (won) { levelIdx++; return@Button }
                    if (currentWord in level.targets && currentWord !in solvedWords) {
                        val ns = solvedWords + currentWord
                        solvedWords = ns
                        pickedIndices = emptyList()
                        store.playGood()
                        if (ns.size == level.targets.size) {
                            won = true
                            store.recordWin(GameId.LETTER_WHEEL, score = 150)
                        }
                    } else {
                        store.playError()
                        pickedIndices = emptyList()
                    }
                },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
            ) { Text(if (won) "Next Wheel" else "Submit Word", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #38 SPELLING HONEYCOMB ====================
private data class HivePuzzle(val center: Char, val outer: String, val validWords: Set<String>)

private val HIVE_PUZZLES = listOf(
    HivePuzzle('A', "ELPRST", setOf("PART", "STAR", "RATE", "LATE", "TALE", "SALE", "PALE", "PEAR", "REAL", "SEAL", "TRAP", "SLAP", "LAST", "FAST", "PAST", "PEARL", "PLATE", "SLATE", "STARE", "STRAP", "LEAST", "STALE", "ALERT", "LATER", "PLANET", "PLASTER")),
    HivePuzzle('O', "CDLNRS", setOf("COLD", "CORD", "LORD", "SOLD", "GOLD", "NOON", "SOON", "DOOR", "ROOD", "LOON", "CORN", "SCORN", "COLOR", "CROON", "DONOR", "CONDO", "CONDOR")),
    HivePuzzle('I', "BGNRTW", setOf("RING", "WING", "KING", "BRING", "GRIN", "TWIN", "WIRING", "WRING", "WRITING", "BITING", "BING", "TRIG", "GRIT"))
)

@Composable
fun SpellingHiveGame(state: TopGamesUiState, store: TopGamesStore) {
    var puzzleIdx by remember { mutableStateOf(0) }
    val puzzle = HIVE_PUZZLES[puzzleIdx % HIVE_PUZZLES.size]
    var input by remember(puzzleIdx) { mutableStateOf("") }
    var found by remember(puzzleIdx) { mutableStateOf<List<String>>(emptyList()) }
    var feedback by remember(puzzleIdx) { mutableStateOf("Build 4+ letter words using the golden center letter '${puzzle.center}'!") }
    var won by remember(puzzleIdx) { mutableStateOf(false) }

    val score = found.sumOf { if (it.length == 4) 1 else it.length }
    val rank = when {
        score >= 25 -> "Genius"
        score >= 16 -> "Amazing"
        score >= 8 -> "Solid"
        else -> "Starter"
    }

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Rank" to rank, "Points" to "$score", "Words" to "${found.size}/${puzzle.validWords.size}"))
        Text(feedback, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        // Live typed word pill
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, VaultPalette.Gold.copy(alpha = 0.6f))
        ) {
            Text(
                input.ifEmpty { "Tap Honeycomb Letters" },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                color = if (input.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            )
        }

        // Honeycomb cluster (top 3 + center + bottom 3)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                puzzle.outer.take(3).forEach { ch ->
                    Surface(
                        onClick = { store.playTap(); input += ch },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("$ch", fontSize = 20.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
            // Golden required center letter
            Surface(
                onClick = { store.playTap(); input += puzzle.center },
                shape = CircleShape,
                color = VaultPalette.Gold,
                border = BorderStroke(2.dp, Color.White),
                modifier = Modifier.size(64.dp)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("${puzzle.center}", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color(0xFF1E1B4B))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                puzzle.outer.drop(3).forEach { ch ->
                    Surface(
                        onClick = { store.playTap(); input += ch },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("$ch", fontSize = 20.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { store.playTap(); input = input.dropLast(1) },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("Delete", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = {
                    val w = input.uppercase()
                    when {
                        w.length < 4 -> { feedback = "Need at least 4 letters"; store.playError() }
                        puzzle.center !in w -> { feedback = "Must include golden letter '${puzzle.center}'"; store.playError() }
                        w in found -> { feedback = "Already found $w!"; store.playError() }
                        w in puzzle.validWords -> {
                            found = listOf(w) + found
                            feedback = "Awesome! +${if (w.length == 4) 1 else w.length} pts ($w)"
                            store.playGood()
                            if (found.size >= 6 && !won) {
                                won = true
                                store.recordWin(GameId.SPELLING_HIVE, score = 150)
                            }
                        }
                        else -> { feedback = "Not in this honeycomb word list"; store.playError() }
                    }
                    input = ""
                },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
            ) { Text("Enter", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = { store.playTap(); puzzleIdx++ },
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) { Text("Next Hive", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Text(
                if (found.isEmpty()) "Found words appear here..." else "Found: ${found.joinToString("  •  ")}",
                modifier = Modifier.padding(12.dp),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ==================== #39 CRYPTOGRAM QUOTES ====================
private val CRYPTO_QUOTES = listOf(
    "SIMPLICITY IS THE ULTIMATE SOPHISTICATION" to "Leonardo da Vinci",
    "KNOWLEDGE SPEAKS BUT WISDOM LISTENS" to "Jimi Hendrix",
    "THE JOURNEY OF A THOUSAND MILES BEGINS WITH ONE STEP" to "Lao Tzu",
    "CREATIVITY IS INTELLIGENCE HAVING FUN" to "Albert Einstein",
    "CALM MINDS BRING INNER STRENGTH AND CONFIDENCE" to "Timeless Proverb"
)

@Composable
fun CryptogramQuotesGame(state: TopGamesUiState, store: TopGamesStore) {
    var quoteIdx by remember { mutableStateOf(0) }
    val (plain, author) = CRYPTO_QUOTES[quoteIdx % CRYPTO_QUOTES.size]
    val cipherMap = remember(quoteIdx) {
        val alpha = ('A'..'Z').toList()
        val shifted = alpha.shuffled(Random(quoteIdx * 83 + 17))
        alpha.zip(shifted).toMap()
    }
    val encoded = remember(plain, cipherMap) { plain.map { cipherMap[it] ?: it }.joinToString("") }
    // Pre-reveal 4 distinct letters to give a fun entry point
    val preRevealed = remember(quoteIdx) {
        plain.filter { it in 'A'..'Z' }.toSet().take(4).associate { p -> cipherMap[p]!! to p }
    }
    var guesses by remember(quoteIdx) { mutableStateOf(preRevealed) }
    var selectedCipher by remember(quoteIdx) {
        mutableStateOf(encoded.firstOrNull { it in 'A'..'Z' && it !in preRevealed } ?: 'A')
    }
    var won by remember(quoteIdx) { mutableStateOf(false) }

    Column(
        modifier = Modifier.widthIn(max = 580.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Cipher" to "#${quoteIdx + 1}", "Selected" to "$selectedCipher → ${guesses[selectedCipher] ?: '?'}", "Author" to author))

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val words = encoded.split(" ")
                words.chunked(4).forEach { lineWords ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                        lineWords.forEach { w ->
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                w.forEach { cCh ->
                                    val dec = guesses[cCh]
                                    val isSel = cCh == selectedCipher
                                    Column(
                                        modifier = Modifier
                                            .width(24.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isSel) VaultPalette.Sky.copy(alpha = 0.25f) else Color.Transparent)
                                            .clickable(enabled = !won) { store.playTap(); selectedCipher = cCh }
                                            .padding(vertical = 3.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            dec?.toString() ?: "_",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (won) VaultPalette.Emerald else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            "$cCh",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSel) VaultPalette.Sky else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        CompactQwertyPad(
            onLetter = { plainGuess ->
                if (won) return@CompactQwertyPad
                val next = guesses + (selectedCipher to plainGuess)
                guesses = next
                store.playClack()
                val decoded = encoded.map { ch -> if (ch in 'A'..'Z') (next[ch] ?: '_') else ch }.joinToString("")
                if (decoded == plain) {
                    won = true
                    store.recordWin(GameId.CRYPTOGRAM_QUOTES, score = 170)
                } else {
                    encoded.firstOrNull { it in 'A'..'Z' && it !in next }?.let { selectedCipher = it }
                }
            },
            onBackspace = {
                if (!won) {
                    guesses = guesses - selectedCipher
                    store.playTap()
                }
            }
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    if (won) return@OutlinedButton
                    val truePlain = cipherMap.entries.firstOrNull { it.value == selectedCipher }?.key
                    if (truePlain != null) {
                        val next = guesses + (selectedCipher to truePlain)
                        guesses = next
                        store.playGood()
                        val decoded = encoded.map { ch -> if (ch in 'A'..'Z') (next[ch] ?: '_') else ch }.joinToString("")
                        if (decoded == plain) {
                            won = true
                            store.recordWin(GameId.CRYPTOGRAM_QUOTES, score = 140)
                        }
                    }
                },
                modifier = Modifier.height(34.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) { Text("Hint Letter", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = { store.playTap(); quoteIdx++ },
                modifier = Modifier.height(34.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) { Text("Next Quote", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

// ==================== #40 WORD RESCUE (ROCKET HANGMAN) ====================
private val RESCUE_WORDS = listOf(
    "ASTRONAUT" to "Space explorer",
    "COMPASS" to "Navigation tool",
    "LABYRINTH" to "Complex winding maze",
    "SYMPHONY" to "Full orchestra piece",
    "VOLCANO" to "Fiery mountain peak",
    "WATERFALL" to "Cascading river drop",
    "PENDULUM" to "Swinging clock weight",
    "TELESCOPE" to "Star-gazing instrument",
    "ORIGAMI" to "Japanese paper folding",
    "CHECKMATE" to "Final Chess victory"
)

@Composable
fun WordRescueGame(state: TopGamesUiState, store: TopGamesStore) {
    var wordIdx by remember { mutableStateOf(0) }
    val (secret, hint) = RESCUE_WORDS[wordIdx % RESCUE_WORDS.size]
    var guessed by remember(wordIdx) { mutableStateOf<Set<Char>>(emptySet()) }
    var streak by remember { mutableStateOf(0) }

    val wrongGuesses = guessed.filter { it !in secret }.toSet()
    val correctGuesses = guessed.filter { it in secret }.toSet()
    val maxMisses = 6
    val fuelLeft = (maxMisses - wrongGuesses.size).coerceAtLeast(0)
    val won = secret.all { it in guessed }
    val lost = fuelLeft == 0 && !won

    Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Fuel Bars" to "$fuelLeft/$maxMisses", "Streak" to "$streak", "Hint" to hint))

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Rocket fuel gauge
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.RocketLaunch,
                        null,
                        tint = if (lost) VaultPalette.Coral else VaultPalette.Sky,
                        modifier = Modifier.size(30.dp)
                    )
                    for (i in 0 until maxMisses) {
                        Box(
                            modifier = Modifier
                                .width(28.dp)
                                .height(12.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (i < fuelLeft) VaultPalette.Emerald else VaultPalette.Coral.copy(alpha = 0.25f))
                        )
                    }
                }

                // Word letter blanks
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) {
                    secret.forEach { ch ->
                        val reveal = ch in guessed || lost
                        Box(
                            modifier = Modifier
                                .width(32.dp)
                                .height(42.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (won) VaultPalette.Emerald.copy(alpha = 0.25f) else MaterialTheme.colorScheme.background)
                                .border(1.5.dp, if (reveal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(9.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (reveal) "$ch" else "",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                color = if (lost && ch !in guessed) VaultPalette.Coral else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Text(
                    when {
                        won -> "Rocket Saved! Streak: $streak"
                        lost -> "Out of fuel! Word was $secret"
                        else -> "Tap letters below to rescue the rocket before fuel hits 0."
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        won -> VaultPalette.Emerald
                        lost -> VaultPalette.Coral
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }

        CompactQwertyPad(
            usedCorrect = correctGuesses,
            usedWrong = wrongGuesses,
            onLetter = { ch ->
                if (won || lost || ch in guessed) return@CompactQwertyPad
                val next = guessed + ch
                guessed = next
                if (ch in secret) {
                    store.playGood()
                    if (secret.all { it in next }) {
                        streak++
                        store.recordWin(GameId.WORD_RESCUE, score = 110 + fuelLeft * 15)
                    }
                } else {
                    store.playError()
                    if (next.count { it !in secret } >= maxMisses) streak = 0
                }
            }
        )

        Button(
            onClick = { store.playTap(); wordIdx++ },
            modifier = Modifier.height(36.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp)
        ) { Text(if (won || lost) "Next Mission" else "Skip Word", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
    }
}

// ==================== #41 IMPOSTOR WORD PARTY (PASS-THE-PHONE) ====================
private val PARTY_TOPICS = listOf(
    "Airport Gate" to "Travel",
    "Submarine" to "Ocean",
    "Pizza Oven" to "Food",
    "Chess Tournament" to "Games",
    "Space Station" to "Sci-Fi",
    "Coffee Shop" to "City Life",
    "London Underground" to "Commute",
    "Safari Jeep" to "Adventure"
)

@Composable
fun ImpostorPartyGame(state: TopGamesUiState, store: TopGamesStore) {
    var playerCount by remember { mutableStateOf(4) }
    var round by remember { mutableStateOf(1) }
    var phase by remember(round) { mutableStateOf(0) } // 0 = Setup/Pass, 1 = Revealed card, 2 = Discussion & Vote, 3 = Result
    var currentPlayer by remember(round) { mutableStateOf(0) }
    val (secretWord, topicHint) = PARTY_TOPICS[(round - 1) % PARTY_TOPICS.size]
    val impostorIndex = remember(round, playerCount) { Random(round * 37 + playerCount).nextInt(playerCount) }
    var votedPlayer by remember(round) { mutableStateOf<Int?>(null) }

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Players" to "$playerCount", "Round" to "#$round", "Category" to topicHint))

        // Player count selector when on first player pass
        if (phase == 0 && currentPlayer == 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(3, 4, 5, 6).forEach { cnt ->
                    FilterChip(
                        selected = playerCount == cnt,
                        onClick = { store.playTap(); playerCount = cnt },
                        label = { Text("${cnt}P", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (phase) {
                    0 -> {
                        Icon(Icons.Rounded.Groups, null, tint = VaultPalette.Indigo, modifier = Modifier.size(44.dp))
                        Text("Pass Device to Player ${currentPlayer + 1}", fontSize = 20.sp, fontWeight = FontWeight.Black)
                        Text(
                            "Keep the screen private! Tap Reveal Secret Role when only Player ${currentPlayer + 1} is looking.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { store.playTap(); phase = 1 },
                            modifier = Modifier.height(42.dp),
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 0.dp)
                        ) { Text("Reveal Player ${currentPlayer + 1}'s Card", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    }
                    1 -> {
                        val isImp = currentPlayer == impostorIndex
                        Icon(
                            if (isImp) Icons.Rounded.VisibilityOff else Icons.Rounded.VerifiedUser,
                            null,
                            tint = if (isImp) VaultPalette.Coral else VaultPalette.Emerald,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            if (isImp) "YOU ARE THE IMPOSTOR!" else "SECRET WORD:",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isImp) VaultPalette.Coral else VaultPalette.Emerald
                        )
                        Text(
                            if (isImp) "Category Hint: $topicHint" else secretWord,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            if (isImp) "Blend in without knowing the exact word!" else "Give a subtle 1-word clue without giving it away.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                store.playClack()
                                if (currentPlayer + 1 < playerCount) {
                                    currentPlayer++
                                    phase = 0
                                } else {
                                    phase = 2
                                }
                            },
                            modifier = Modifier.height(42.dp),
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 0.dp)
                        ) { Text("Hide & Pass Next", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    }
                    2 -> {
                        Text("Discuss & Vote Out the Impostor!", fontSize = 19.sp, fontWeight = FontWeight.Black)
                        Text(
                            "Each player says one clue about the secret word, then tap who you suspect:",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (p in 0 until playerCount) {
                                Button(
                                    onClick = {
                                        votedPlayer = p
                                        phase = 3
                                        if (p == impostorIndex) {
                                            store.recordWin(GameId.IMPOSTOR_PARTY, score = 150, message = "Impostor Caught! Player ${impostorIndex + 1}")
                                        } else {
                                            store.playError()
                                        }
                                    },
                                    modifier = Modifier.height(40.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
                                ) { Text("P${p + 1}", fontSize = 13.sp, fontWeight = FontWeight.Black) }
                            }
                        }
                    }
                    else -> {
                        val caught = votedPlayer == impostorIndex
                        Text(
                            if (caught) "Crew Wins! Impostor Caught!" else "Impostor Escaped!",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Black,
                            color = if (caught) VaultPalette.Emerald else VaultPalette.Coral
                        )
                        Text(
                            "Player ${impostorIndex + 1} was the Impostor • Secret word: $secretWord",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = { store.playTap(); round++ },
                            modifier = Modifier.height(40.dp),
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 0.dp)
                        ) { Text("Play Next Round", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}
