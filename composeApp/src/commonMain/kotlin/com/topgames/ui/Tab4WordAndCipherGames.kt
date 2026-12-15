package com.topgames.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.GameId
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.currentEpochDay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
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
            // Editorial Cream Paper Crossword Frame
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFF7F3EB),
                border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.72f)),
                shadowElevation = 10.dp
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
                                                isSel -> VaultPalette.Gold.copy(alpha = 0.42f)
                                                won && isGood -> Color(0xFFDCFCE7)
                                                isRow -> Color(0xFFFEF3C7)
                                                else -> Color(0xFFFFFDF9)
                                            }
                                        )
                                        .border(
                                            if (isSel) 2.2.dp else 1.dp,
                                            if (isSel) Color(0xFFD97706) else Color(0xFFCBD5E1),
                                            RoundedCornerShape(7.dp)
                                        )
                                        .clickable(enabled = !won) { store.playTap(); selected = r to c },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (c == 0) {
                                        Text(
                                            "${r + 1}",
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF64748B),
                                            modifier = Modifier.align(Alignment.TopStart).padding(start = 3.dp, top = 1.dp)
                                        )
                                    }
                                    Text(
                                        if (ch == ' ') "" else "$ch",
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (ch != ' ' && !isGood) Color(0xFFDC2626) else Color(0xFF0F172A)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sticky Active Clue Banner directly above keyboard (← Prev | Clue | Next →)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF151B26),
            border = BorderStroke(1.2.dp, VaultPalette.Gold.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    onClick = { selected = ((selected.first + 4) % 5) to 0; store.playTap() },
                    shape = CircleShape,
                    color = VaultPalette.Gold.copy(alpha = 0.16f)
                ) {
                    Text("◀", fontSize = 11.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                }
                Text(
                    puzzle.acrossClues[selected.first],
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFDF8EE),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Surface(
                    onClick = { selected = ((selected.first + 1) % 5) to 0; store.playTap() },
                    shape = CircleShape,
                    color = VaultPalette.Gold.copy(alpha = 0.16f)
                ) {
                    Text("▶", fontSize = 11.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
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

// ==================== #38 SPELLING HONEYCOMB ====================
private data class HivePuzzle(val center: Char, val outer: String, val validWords: Set<String>)

private val HIVE_PUZZLES = listOf(
    HivePuzzle('A', "ELPRST", setOf("PART", "STAR", "RATE", "LATE", "TALE", "SALE", "PALE", "PEAR", "REAL", "SEAL", "TRAP", "SLAP", "LAST", "FAST", "PAST", "PEARL", "PLATE", "SLATE", "STARE", "STRAP", "LEAST", "STALE", "ALERT", "LATER", "PLANET", "PLASTER")),
    HivePuzzle('O', "CDLNRS", setOf("COLD", "CORD", "LORD", "SOLD", "GOLD", "NOON", "SOON", "DOOR", "ROOD", "LOON", "CORN", "SCORN", "COLOR", "CROON", "DONOR", "CONDO", "CONDOR")),
    HivePuzzle('I', "BGNRTW", setOf("RING", "WING", "KING", "BRING", "GRIN", "TWIN", "WIRING", "WRING", "WRITING", "BITING", "BING", "TRIG", "GRIT"))
)

@Composable
private fun HoneycombHexTile(
    letter: Char,
    isCenter: Boolean,
    bounceTrigger: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val fill = if (isCenter) VaultPalette.Gold else MaterialTheme.colorScheme.surfaceVariant
    val border = if (isCenter) Color(0xFFFDE047) else MaterialTheme.colorScheme.outline

    LaunchedEffect(bounceTrigger) {
        if (bounceTrigger > 0) {
            scale.snapTo(0.84f)
            scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
        }
    }

    Box(
        modifier = modifier
            .size(66.dp)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clickable {
                scope.launch {
                    scale.snapTo(0.82f)
                    scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                }
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension * 0.47f
            val hex = Path().apply {
                for (i in 0 until 6) {
                    val ang = (i * 60.0) * PI / 180.0
                    val x = cx + (r * cos(ang)).toFloat()
                    val y = cy + (r * sin(ang)).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(hex, color = fill)
            drawPath(hex, color = border, style = Stroke(width = if (isCenter) 3.5f else 2f))
        }
        Text(
            "$letter",
            fontSize = if (isCenter) 24.sp else 21.sp,
            fontWeight = FontWeight.Black,
            color = if (isCenter) Color(0xFF1E1B4B) else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun SpellingHiveGame(state: TopGamesUiState, store: TopGamesStore) {
    var puzzleIdx by remember { mutableStateOf(0) }
    val puzzle = HIVE_PUZZLES[puzzleIdx % HIVE_PUZZLES.size]
    var outerLetters by remember(puzzleIdx) { mutableStateOf(puzzle.outer.toList()) }
    var shuffleTick by remember(puzzleIdx) { mutableStateOf(0) }
    var input by remember(puzzleIdx) { mutableStateOf("") }
    var found by remember(puzzleIdx) { mutableStateOf<List<String>>(emptyList()) }
    var feedback by remember(puzzleIdx) { mutableStateOf("Build 4+ letter words using the golden center '${puzzle.center}'!") }
    var popBadge by remember(puzzleIdx) { mutableStateOf<String?>(null) }
    var won by remember(puzzleIdx) { mutableStateOf(false) }

    val score = found.sumOf { if (it.length == 4) 1 else it.length }
    val rank = when {
        score >= 25 -> "Genius"
        score >= 16 -> "Amazing"
        score >= 8 -> "Solid"
        else -> "Starter"
    }
    val progressAnim by animateFloatAsState(
        targetValue = (score / 25f).coerceIn(0f, 1f),
        animationSpec = tween(420)
    )
    val wordPop = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Rank" to rank, "Points" to "$score", "Words" to "${found.size}/${puzzle.validWords.size}"))

        // Animated Rank Progress Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progressAnim)
                    .clip(CircleShape)
                    .background(VaultPalette.Gold)
            )
        }

        Text(
            popBadge ?: feedback,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (popBadge != null) VaultPalette.Gold else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        // Live animated typed word pill
        Surface(
            modifier = Modifier.graphicsLayer { scaleX = wordPop.value; scaleY = wordPop.value },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, VaultPalette.Gold.copy(alpha = 0.7f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (input.isEmpty()) {
                    Text("Tap Hex Letters", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    input.forEach { ch ->
                        Text(
                            "$ch",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            color = if (ch == puzzle.center) VaultPalette.Gold else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Authentic 7-Hexagon Honeycomb Flower Layout
        Box(
            modifier = Modifier.size(width = 220.dp, height = 210.dp),
            contentAlignment = Alignment.Center
        ) {
            val radiusDp = 64.dp
            // 6 outer hexagons at 30°, 90°, 150°, 210°, 270°, 330°
            outerLetters.take(6).forEachIndexed { i, ch ->
                val angle = (i * 60.0 - 90.0) * PI / 180.0
                val ox = (radiusDp.value * cos(angle)).dp
                val oy = (radiusDp.value * sin(angle)).dp
                HoneycombHexTile(
                    letter = ch,
                    isCenter = false,
                    bounceTrigger = shuffleTick,
                    onClick = {
                        store.playTap()
                        input += ch
                        popBadge = null
                    },
                    modifier = Modifier.offset(x = ox, y = oy)
                )
            }
            // Golden center required hexagon
            HoneycombHexTile(
                letter = puzzle.center,
                isCenter = true,
                bounceTrigger = shuffleTick,
                onClick = {
                    store.playTap()
                    input += puzzle.center
                    popBadge = null
                }
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
                onClick = { store.playTap(); input = input.dropLast(1) },
                modifier = Modifier.weight(1f).height(38.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Delete", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = {
                    store.playTap()
                    outerLetters = outerLetters.shuffled()
                    shuffleTick++
                },
                modifier = Modifier.weight(0.95f).height(38.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Shuffle", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
            Button(
                onClick = {
                    val w = input.uppercase()
                    when {
                        w.length < 4 -> { feedback = "Need at least 4 letters"; popBadge = null; store.playError() }
                        puzzle.center !in w -> { feedback = "Must include golden '${puzzle.center}'"; popBadge = null; store.playError() }
                        w in found -> { feedback = "Already found $w!"; popBadge = null; store.playError() }
                        w in puzzle.validWords -> {
                            val pts = if (w.length == 4) 1 else w.length
                            val isPangram = puzzle.outer.all { it in w } && puzzle.center in w
                            found = listOf(w) + found
                            popBadge = if (isPangram) "✨ PANGRAM! +${pts + 7} pts ($w)" else "✨ Nice! +$pts pts ($w)"
                            feedback = popBadge!!
                            store.playGood()
                            scope.launch {
                                wordPop.snapTo(1.18f)
                                wordPop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                            }
                            if (found.size >= 6 && !won) {
                                won = true
                                store.recordWin(GameId.SPELLING_HIVE, score = 160, message = "Honeycomb Rank: $rank!")
                            }
                        }
                        else -> { feedback = "Not in this honeycomb word list"; popBadge = null; store.playError() }
                    }
                    input = ""
                },
                modifier = Modifier.weight(1.1f).height(38.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) { Text("Enter", fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false) }
            OutlinedButton(
                onClick = { store.playTap(); puzzleIdx = (puzzleIdx + 1) % HIVE_PUZZLES.size },
                modifier = Modifier.weight(0.95f).height(38.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) { Text("Next →", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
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
        val cipherFreq = remember(encoded, selectedCipher) { encoded.count { it == selectedCipher } }
        VaultStatBar(listOf("Cipher" to "#${quoteIdx + 1}", "Selected" to "$selectedCipher (×$cipherFreq) → ${guesses[selectedCipher] ?: '?'}", "Author" to author))

        // Vintage Cream Parchment & Brushed Brass Cipher Sheet
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFFF7F3EB),
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.72f)),
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val words = encoded.split(" ")
                words.chunked(4).forEach { lineWords ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                        lineWords.forEach { w ->
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                w.forEach { cCh ->
                                    val dec = guesses[cCh]
                                    val isSel = cCh == selectedCipher
                                    Column(
                                        modifier = Modifier
                                            .width(25.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (isSel) VaultPalette.Gold.copy(alpha = 0.36f) else Color(0xFFFFFDF8))
                                            .border(
                                                if (isSel) 1.6.dp else 0.8.dp,
                                                if (isSel) Color(0xFFD97706) else Color(0xFFD6CEBE),
                                                RoundedCornerShape(7.dp)
                                            )
                                            .clickable(enabled = !won) { store.playTap(); selectedCipher = cCh }
                                            .padding(vertical = 3.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            dec?.toString() ?: "_",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Black,
                                            color = if (won) Color(0xFF15803D) else Color(0xFF0F172A)
                                        )
                                        Text(
                                            "$cCh",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isSel) Color(0xFFB45309) else Color(0xFF64748B)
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
