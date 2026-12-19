package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.LetterTiles
import com.topgames.core.games.LetterTilesState
import com.topgames.core.games.Tally
import com.topgames.core.games.TilePlace
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Letter Tiles: a crossword tile game on a wooden board. Drag tiles (or tap a tile, then a square) to lay a word,
// then tap Play. Against the computer, game after game in Endless, or two people passing one phone.

@Composable
internal fun LetterTilesGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) = WordFiles("common", "dictionary") {
    val mode = boardMode(game.id, state)
    key(mode) { LetterTilesTable(game, state, store, mode) }
}

/** The board on top, the rack of the player whose turn it is below it. */
private class TilesSpace(val size: Size) {
    val side = min(size.width, size.height / 1.17f)
    val board = Rect(Offset((size.width - side) / 2, 0f), Size(side, side))
    val frame = side * .025f
    val grid = Rect(board.left + frame, board.top + frame, board.right - frame, board.bottom - frame)
    val cell = grid.width / LetterTiles.N
    val tile = min(side / 8.2f, (size.height - side) * .78f)
    val rackY = board.bottom + (size.height - board.bottom) * .5f
    fun cellCentre(c: Int) = Offset(grid.left + (LetterTiles.col(c) + .5f) * cell, grid.top + (LetterTiles.row(c) + .5f) * cell)
    fun cellAt(p: Offset): Int? { val c = ((p.x - grid.left) / cell).toInt(); val r = ((p.y - grid.top) / cell).toInt(); return if (p.x < grid.left || p.y < grid.top || c !in 0 until LetterTiles.N || r !in 0 until LetterTiles.N) null else r * LetterTiles.N + c }
    fun slot(i: Int, n: Int) = Offset(size.width / 2 + (i - (n - 1) / 2f) * tile * 1.1f, rackY)
    fun slotAt(p: Offset, n: Int): Int? = (0 until n).firstOrNull { (p - slot(it, n)).getDistance() < tile * .6f }
}

@Composable
private fun LetterTilesTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, bm: BoardMode) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val mode = when (bm) { BoardMode.LEVELS -> LetterTiles.LEVELS; BoardMode.ENDLESS -> LetterTiles.ENDLESS; BoardMode.FRIENDS -> LetterTiles.FRIENDS }
    val slot = bm.slot(game.id)
    val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<LetterTilesState>(store, slot, session) { it.mode == mode && it.board.length == LetterTiles.N * LetterTiles.N && it.racks.size == 2 && (mode != LetterTiles.LEVELS || it.level == level) && !it.over }
    fun strength(t: Tally) = if (mode == LetterTiles.ENDLESS) (3 + t.you * 2 - t.they).coerceIn(1, 40) else level
    fun fresh(t: Tally = Tally(), starter: Int = 0) = LetterTiles.new(strength(t), mode, Random.nextInt(1, Int.MAX_VALUE), t, starter)
    var now by remember(session) { mutableStateOf(saved?.let(LetterTiles::resumeTurn) ?: fresh()) }
    var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, slot, session, inProgress = kept) { now }
    var finishing by remember(session) { mutableStateOf(false) }; var roundUp by remember(session) { mutableStateOf(false) }
    var thinking by remember(session) { mutableStateOf(false) }
    var cover by remember(session) { mutableStateOf(mode == LetterTiles.FRIENDS) }
    var picked by remember(session) { mutableStateOf(-1) }
    var drag by remember(session) { mutableStateOf<Pair<Char, Offset>?>(null) }
    var note by remember(session) { mutableStateOf<String?>(null) }; var noteJob by remember(session) { mutableStateOf<Job?>(null) }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var boardPx by remember { mutableStateOf(Size(1f, 1f)) }
    val ink = rememberPuzzleInk()
    val flash = remember(session) { Animatable(0f) }; val shake = remember(session) { Animatable(0f) }; val intro = remember(session) { Animatable(0f) }; val drop = remember(session) { Animatable(1f) }
    val computerTurn = mode != LetterTiles.FRIENDS && now.turn == 1
    fun nameOf(i: Int) = if (mode == LetterTiles.FRIENDS) duel2pName(i) else if (i == 0) "You" else "Computer"
    val face = if (mode == LetterTiles.FRIENDS) 3 else computerFace(now.level)

    fun say(words: String) { note = words; noteJob?.cancel(); noteJob = scope.launch { delay(1900); note = null } }
    LaunchedEffect(session, cover) { if (!cover && LetterTiles.empty(now)) { intro.snapTo(1f); delay(3200); intro.animateTo(0f, tween(500)) } }

    fun finish() {
        if (finishing) return
        finishing = true; now = LetterTiles.settle(now); picked = -1
        scope.launch {
            val w = LetterTiles.winner(now); delay(500)
            if (w == 0 || mode == LetterTiles.FRIENDS && w == 1) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12, 16)[k], .55f); delay(110) }
                val sp = TilesSpace(boardPx); for (k in 0..8) sparks.burst(sp.board.center + Offset((k - 4) * sp.cell, sin(k * 1.7f) * sp.cell * 2), listOf(Color(0xFFFFC94A), Color(0xFF3FAE6A), Color(0xFFE8546B))[k % 3], sp.cell * 1.2f, 8, 1f)
            } else store.playClip("word_no.wav", -4, .5f)
            delay(1100)
            when (mode) {
                LetterTiles.LEVELS -> { kept = false; if (w == 0 || w == 2) store.recordVaultWin(game, LetterTiles.finalScore(now), if (w == 2) "A draw!" else "You win!", LetterTiles.stars(now))
                    else store.recordVaultLoss(game, "The computer won", "Computer ${now.scores[1]}, you ${now.scores[0]}. A new game is waiting.") }
                else -> { if (mode == LetterTiles.ENDLESS) store.updateVaultBestScore(game, now.scores[0]); roundUp = true }
            }
        }
    }
    LaunchedEffect(session) { if (now.over) finish() }

    fun afterTurn(before: LetterTilesState) {
        if (now.over) { finish(); return }
        if (mode == LetterTiles.FRIENDS && now.turn != before.turn) cover = true
    }
    fun showMove(t: LetterTilesState) {
        if (t.lastWord.isEmpty()) return
        val sp = TilesSpace(boardPx); val mid = t.last.fold(Offset.Zero) { a, c -> a + sp.cellCentre(c) } / t.last.size.coerceAtLeast(1).toFloat()
        sparks.say("${t.lastWord.uppercase()} +${t.lastScore}", mid - Offset(0f, sp.cell), Color.White, t.lastScore >= 30)
        for (c in t.last) sparks.burst(sp.cellCentre(c), Color(0xFFFFD45E), sp.cell * .5f, 3, .6f)
        scope.launch { flash.snapTo(1f); flash.animateTo(0f, tween(1600)) }
        scope.launch { drop.snapTo(0f); drop.animateTo(1f, spring(dampingRatio = .5f, stiffness = 500f)) }
        store.playClip("tile_set.wav", gain = .55f); scope.launch { delay(120); store.playClip("word_found_${(t.lastWord.length - 2).coerceIn(1, 3)}.wav", gain = .5f) }
        if (t.lastScore - (if (t.last.size == LetterTiles.Rack) LetterTiles.AllTiles else 0) >= 0 && t.last.size == LetterTiles.Rack) cheer = "All seven tiles! +30".also { c -> scope.launch { delay(1400); if (cheer == c) cheer = null } }
    }
    fun play() {
        if (finishing || computerTurn || cover || now.over) return
        when (val c = LetterTiles.check(now)) {
            is LetterTiles.Check.No -> { say(c.why); store.playClip("word_no.wav", gain = .4f); scope.launch { shake.snapTo(1f); shake.animateTo(0f, tween(420, easing = LinearEasing)) } }
            is LetterTiles.Check.Yes -> { val before = now; now = LetterTiles.play(now); picked = -1; haptic.performHapticFeedback(HapticFeedbackType.LongPress); showMove(now); afterTurn(before) }
        }
    }
    fun swap() {
        if (finishing || computerTurn || cover || now.over) return
        if (!LetterTiles.canSwap(now)) { say("Too few tiles left in the bag to swap"); return }
        val before = now; now = LetterTiles.swap(now, Random.nextInt()); picked = -1; store.playClip("tile_trio.wav", gain = .5f); say("${nameOf(before.turn)} swapped tiles"); afterTurn(before)
    }
    fun pass() { if (finishing || computerTurn || cover || now.over) return; val before = now; now = LetterTiles.pass(now); picked = -1; store.playTap(); say("${nameOf(before.turn)} passed"); afterTurn(before) }
    fun hint() {
        if (finishing || computerTurn || cover || now.over) return
        if (thinking) return
        val request = now
        thinking = true
        scope.launch {
            val h = withContext(Dispatchers.Default) { LetterTiles.hint(request) }
            // A drag, pass or swap during the search invalidates the proposed tiles.
            if (now !== request) {
                if (now.turn == request.turn) thinking = false
                return@launch
            }
            thinking = false
            if (h == null) say("No word here. Try Swap") else { now = h; picked = -1; store.playClip("marimba_win_note.wav", -5, .45f) }
        }
    }
    fun putAt(rackIndex: Int, cell: Int) {
        val t = LetterTiles.put(now, rackIndex, cell); if (t === now) return
        now = t; picked = -1; store.playClip("tile_set.wav", Random.nextInt(-2, 3), .4f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // The computer looks for its move away from the screen, then lays it a tile at a time.
    LaunchedEffect(now.turn, now.scores, now.quiet, cover, finishing) {
        if (!computerTurn || now.over || finishing) return@LaunchedEffect
        thinking = true; val r = Random(now.seed + now.scores.sum() * 7 + now.quiet)
        delay(700)
        val mv = withContext(Dispatchers.Default) { LetterTiles.computerMove(now, r) }
        delay(500L + r.nextInt(900)); thinking = false
        val before = now
        if (mv == null) { now = if (LetterTiles.canSwap(now)) LetterTiles.swap(now, r.nextInt()) else LetterTiles.pass(now); say(if (now.lastBy == 1 && before.bag.length >= LetterTiles.Rack) "The computer swapped tiles" else "The computer passed"); afterTurn(before); return@LaunchedEffect }
        for (p in mv.places) { val i = now.racks[1].indexOf(p.ch); if (i >= 0) now = LetterTiles.put(now, i, p.cell); store.playClip("tile_set.wav", Random.nextInt(-2, 3), .35f); delay(170) }
        delay(250); now = LetterTiles.finishComputerMove(now)
        showMove(now); afterTurn(before)
    }

    PuzzleRoom({ k, _ -> when (k) { Key.Enter, Key.NumPadEnter -> { play(); true }; Key.Backspace -> { if (!computerTurn && !cover && !finishing) now = LetterTiles.recall(now); true }; else -> false } }) { low -> BoxWithConstraints(Modifier.fillMaxSize()) { val short = !low && maxHeight < 700.dp
        val narrow = maxWidth < 520.dp; val shortNames = mode != LetterTiles.FRIENDS && (maxWidth < 400.dp || maxWidth > maxHeight && maxHeight < 520.dp)
        val myTurn = !computerTurn && !now.over && !finishing && !cover
        val check = LetterTiles.check(now)
        GameTable(
            ratio = { _ -> 1f / 1.17f }, side = if (low) 320.dp else 360.dp,
            top = { m, _ ->
                val title = when (mode) { LetterTiles.LEVELS -> "Level ${now.level}  ·  Outscore the computer"; LetterTiles.ENDLESS -> "Endless  ·  You ${now.tally.you}, computer ${now.tally.they}"; else -> "Two players  ·  ${duel2pName(0)} ${now.tally.you}, ${duel2pName(1)} ${now.tally.they}" }
                GoalCard(m, title, if (shortNames) "You ${now.scores[0]}  ·  Them ${now.scores[1]}" else "${nameOf(0)} ${now.scores[0]}  ·  ${nameOf(1)} ${now.scores[1]}", null, badge = "${now.bag.length}", badgeLabel = "in bag", low = low)
            },
            tools = { m, wide ->
                Column(m, verticalArrangement = Arrangement.spacedBy(if (low || short) 6.dp else 9.dp)) {
                    val label = when { thinking && computerTurn -> "The computer is thinking…"; computerTurn -> "The computer is playing"; now.trial.isEmpty() -> "Drag tiles onto the board"; check is LetterTiles.Check.Yes -> "Play  +${check.score}"; else -> "Play" }
                    LookButton(label, Modifier.fillMaxWidth(), height = if (low) 46.dp else if (short) 50.dp else 56.dp) { play() }
                    val list = listOf(
                        if (now.trial.isNotEmpty()) PuzzleTool(Icons.Rounded.Undo, "Recall", ready = myTurn) { now = LetterTiles.recall(now); picked = -1; store.playClip("word_back.wav", gain = .4f) }
                        else PuzzleTool(Icons.Rounded.Shuffle, "Shuffle", ready = myTurn) { now = LetterTiles.shuffle(now, Random.nextInt()); picked = -1; store.playClip("wheel_shuffle.wav", gain = .4f) },
                        PuzzleTool(Icons.Rounded.SwapHoriz, "Swap", ready = myTurn && LetterTiles.canSwap(now)) { swap() },
                        PuzzleTool(Icons.Rounded.SkipNext, "Pass", ready = myTurn) { pass() },
                        PuzzleTool(Icons.Rounded.Lightbulb, "Hint", ready = myTurn && !thinking) { hint() },
                    ) + if (!state.dailyModeActive && mode != LetterTiles.FRIENDS) listOf(endlessTool(store, game.id, mode == LetterTiles.ENDLESS, true)) else emptyList()
                    if (low) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { list.forEach { RoundTool(it) }; if (!state.dailyModeActive) FriendsTool(Modifier.width(88.dp).height(44.dp), store, game.id, bm) }
                    else if (wide) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        (list.map { t -> @Composable { mm: Modifier -> ToolTile(mm, t.icon, t.label, ready = t.ready, onClick = t.onClick) } } + if (!state.dailyModeActive) listOf(@Composable { mm: Modifier -> FriendsTool(mm, store, game.id, bm) }) else emptyList())
                            .chunked(3).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { it(Modifier.weight(1f).height(60.dp)) } } }
                    } else if (narrow) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        // A phone: two rows of three, so every label reads in full.
                        (list.map { t -> @Composable { mm: Modifier -> ToolTile(mm, t.icon, t.label, ready = t.ready, onClick = t.onClick) } } + if (!state.dailyModeActive) listOf(@Composable { mm: Modifier -> FriendsTool(mm, store, game.id, bm) }) else emptyList())
                            .chunked(3).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { row.forEach { it(Modifier.weight(1f).height(if (short) 44.dp else 50.dp)) } } }
                    } else Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        list.forEach { t -> ToolTile(Modifier.weight(1f).height(if (short) 54.dp else 62.dp), t.icon, t.label, ready = t.ready, onClick = t.onClick) }
                        if (!state.dailyModeActive) FriendsTool(Modifier.weight(1.15f).height(if (short) 54.dp else 62.dp), store, game.id, bm)
                    }
                }
            }
        ) { _ ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().onSizeChanged { boardPx = Size(it.width.toFloat(), it.height.toFloat()) }
                    .semantics { contentDescription = tilesReading(now) }
                    .pointerInput(session) {
                        awaitEachGesture {
                            val down = awaitFirstDown(); if ((mode != LetterTiles.FRIENDS && now.turn == 1) || cover || now.over || finishing) return@awaitEachGesture
                            val sp = TilesSpace(Size(size.width.toFloat(), size.height.toFloat())); val rack = now.racks[now.turn]
                            val fromSlot = sp.slotAt(down.position, rack.length); val fromCell = sp.cellAt(down.position)?.takeIf { c -> now.trial.any { it.cell == c } }
                            val ch = fromSlot?.let { rack[it] } ?: fromCell?.let { c -> now.trial.first { it.cell == c }.ch }
                            var moved = false; var at = down.position
                            if (ch != null) down.consume()
                            while (true) {
                                val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                at = c.position; if (ch != null && (at - down.position).getDistance() > sp.cell * .35f) { moved = true; drag = ch to at; c.consume() }
                            }
                            drag = null
                            val target = sp.cellAt(at)
                            when {
                                moved && fromSlot != null && target != null -> putAt(fromSlot, target)
                                moved && fromCell != null && target != null && target != fromCell -> { now = LetterTiles.move(now, fromCell, target).let { t -> if (t === now) LetterTiles.take(now, fromCell) else t }; store.playClip("tile_set.wav", gain = .35f) }
                                moved && fromCell != null && target == null -> { now = LetterTiles.take(now, fromCell); store.playClip("word_back.wav", gain = .35f) }
                                !moved && fromSlot != null -> { picked = if (picked == fromSlot) -1 else fromSlot; store.playClip("tile_lift.wav", gain = .4f) }
                                !moved && fromCell != null -> { now = LetterTiles.take(now, fromCell); picked = -1; store.playClip("word_back.wav", gain = .35f) }
                                !moved && target != null && picked >= 0 -> putAt(picked, target)
                            }
                        }
                    }) {
                    val sp = TilesSpace(size)
                    drawTilesBoard(ink, sp, now, flash.value, drop.value, if (check is LetterTiles.Check.Yes) check.cells.toSet() else emptySet(), shake.value)
                    if (!cover) drawTilesRack(ink, sp, if (computerTurn) "" else now.racks[now.turn], picked, drag?.first)
                    if (computerTurn) drawTilesWaiting(ink, sp, face, thinking, now.racks[1].length)
                    drag?.let { (c, p) -> drawTile(ink, p - Offset(0f, sp.tile * .3f), sp.tile * 1.05f, c, lift = 1f) }
                    if (intro.value > 0f && !cover) {
                        readableIntro(ink, sp, if (mode == LetterTiles.FRIENDS) "${duel2pName(now.turn)} starts: cover the star with a word" else "Level ${now.level}  ·  Cover the star with your first word", intro.value)
                    }
                }
                SparkLayer(sparks, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.Center)) { WordNote(note) }
                Cheer(cheer)
                if (mode == LetterTiles.FRIENDS && !roundUp) Duel2pCover(cover && !now.over, now.turn, "${duel2pName(now.turn)}, your turn",
                    (if (now.lastWord.isNotEmpty()) "${duel2pName(now.lastBy)} played ${now.lastWord.uppercase()} for ${now.lastScore}. " else "") + "${duel2pName(1 - now.turn)}, look away from the tiles.", "Show my tiles") { cover = false; store.playTap() }
                if (roundUp) {
                    val w = LetterTiles.winner(now)
                    val names = nameOf(0) to nameOf(1)
                    RoundCard(true, if (w == 1) face else 1, if (w == 0 || mode == LetterTiles.FRIENDS) Mood.HAPPY else Mood.SAD,
                        when (w) { 2 -> "A draw!"; 0 -> if (mode == LetterTiles.FRIENDS) "${duel2pName(0)} wins" else "You win!"; else -> if (mode == LetterTiles.FRIENDS) "${duel2pName(1)} wins" else "The computer won" },
                        "${names.first} ${now.scores[0]}, ${names.second} ${now.scores[1]}.", now.tally, names, "Next game") {
                        now = fresh(now.tally, 1 - now.starter); roundUp = false; finishing = false; cover = mode == LetterTiles.FRIENDS; store.playTap()
                    }
                }
            }
        }
    } }
}

private fun tilesReading(s: LetterTilesState): String {
    val words = (0 until LetterTiles.N).map { r -> (0 until LetterTiles.N).map { c -> LetterTiles.at(s, r * LetterTiles.N + c) ?: '.' }.joinToString("") }
    return "Letter tiles board. " + words.withIndex().filter { (_, l) -> l.any { it != '.' } }.joinToString(". ") { (i, l) -> "Row ${i + 1}: $l" } + ". Your tiles: ${s.racks[s.turn].uppercase()}. Scores ${s.scores[0]} to ${s.scores[1]}."
}

// ==================== DRAWING ====================

private val TileFace = listOf(Color(0xFFFFF3D9), Color(0xFFF6DFB2)); private val TileInk = Color(0xFF3A2A1C)

private fun bonusColour(b: Char) = when (b) { 'T' -> Color(0xFFE8604F); 'D', '*' -> Color(0xFFF29BB4); 't' -> Color(0xFF3F8FD8); 'd' -> Color(0xFF9DD0F2); else -> Color.Transparent }
private fun bonusLabel(b: Char) = when (b) { 'T' -> "3W"; 'D' -> "2W"; 't' -> "3L"; 'd' -> "2L"; else -> "" }

/** The wooden board, its coloured squares, the tiles down and the tiles laid this turn. */
private fun DrawScope.drawTilesBoard(ink: PuzzleInk, sp: TilesSpace, s: LetterTilesState, flash: Float, drop: Float, good: Set<Int>, shake: Float) {
    val b = sp.board; val g = sp.grid; val dark = Look.dark
    drawRoundRect(Color.Black.copy(alpha = .25f), b.topLeft + Offset(0f, sp.frame * .5f), b.size, CornerRadius(sp.frame * 1.4f))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFB8834F), Color(0xFF8A5A2E), Color(0xFFA9743F)), b.topLeft, b.bottomRight), b.topLeft, b.size, CornerRadius(sp.frame * 1.4f))
    drawRoundRect(Color.White.copy(alpha = .22f), b.topLeft + Offset(sp.frame * .3f, sp.frame * .25f), Size(b.width - sp.frame * .6f, sp.frame * .3f), CornerRadius(sp.frame))
    drawRect(if (dark) Color(0xFF2C4A40) else Color(0xFF3E7A63), g.topLeft, g.size)
    val c = sp.cell; val gap = c * .06f
    for (cell in 0 until LetterTiles.N * LetterTiles.N) {
        val o = sp.cellCentre(cell) - Offset(c / 2 - gap / 2, c / 2 - gap / 2); val z = Size(c - gap, c - gap); val bo = LetterTiles.bonus(cell)
        drawRoundRect(if (bo == '.') (if (dark) Color(0xFF365A4E) else Color(0xFFDDEBDF)) else bonusColour(bo), o, z, CornerRadius(c * .12f))
        drawRoundRect(Color.White.copy(alpha = .12f), o, Size(z.width, z.height * .35f), CornerRadius(c * .12f))
        if (bo == '*') drawTilesStar(sp.cellCentre(cell), c * .34f, Color.White)
        else if (bo != '.') with(ink) { word(bonusLabel(bo), sp.cellCentre(cell), c * .36f, Color.White, FontWeight.Black) }
    }
    val jig = sin(shake * 30f) * shake * c * .1f
    for (cell in 0 until LetterTiles.N * LetterTiles.N) {
        val down = s.board[cell].takeIf { it != ' ' }; val tr = s.trial.firstOrNull { it.cell == cell }
        val ch = down ?: tr?.ch ?: continue
        val isLast = cell in s.last && down != null
        var at = sp.cellCentre(cell); if (tr != null) at += Offset(jig, 0f)
        val k = if (isLast) .85f + .15f * drop else 1f
        scale(k, at) { drawTile(ink, at, c * .94f, ch, glow = if (isLast) .35f + .65f * flash else 0f, trial = tr != null, good = tr != null && cell in good) }
    }
}

private fun DrawScope.drawTilesStar(c: Offset, r: Float, col: Color) {
    val p = Path(); for (k in 0..9) { val a = -kotlin.math.PI.toFloat() / 2 + k * kotlin.math.PI.toFloat() / 5; val rr = if (k % 2 == 0) r else r * .45f; val q = Offset(c.x + kotlin.math.cos(a) * rr, c.y + kotlin.math.sin(a) * rr); if (k == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close()
    drawPath(p, col)
}

/** One wooden tile: letter in the middle, its value small in the corner. */
private fun DrawScope.drawTile(ink: PuzzleInk, c: Offset, z: Float, ch: Char, lift: Float = 0f, glow: Float = 0f, trial: Boolean = false, good: Boolean = false, alpha: Float = 1f) {
    val o = c - Offset(z / 2, z / 2); val r = CornerRadius(z * .14f)
    drawRoundRect(Color.Black.copy(alpha = (.25f + .15f * lift) * alpha), o + Offset(z * .03f, z * (.07f + .08f * lift)), Size(z, z), r)
    drawRoundRect(Color(0xFFC9A26A), o, Size(z, z), r, alpha = alpha)
    drawRoundRect(Brush.verticalGradient(if (trial) listOf(Color(0xFFFFF9E6), Color(0xFFFFE7A8)) else TileFace, o.y, o.y + z * .92f), o, Size(z, z * .92f), r, alpha = alpha)
    drawRoundRect(Color.White.copy(alpha = .55f * alpha), o + Offset(z * .12f, z * .06f), Size(z * .5f, z * .07f), CornerRadius(z * .03f))
    if (glow > 0f) drawRoundRect(Color(0xFFFFC94A).copy(alpha = glow * alpha), o, Size(z, z), r, style = Stroke(z * .09f))
    if (trial) drawRoundRect((if (good) Color(0xFF3FAE6A) else Color(0xFFF2A33A)).copy(alpha = alpha), o, Size(z, z), r, style = Stroke(z * .07f))
    with(ink) {
        word(ch.uppercase(), c + Offset(0f, -z * .04f), z * .62f, TileInk, FontWeight.Black, alpha)
        word("${LetterTiles.value(ch)}", c + Offset(z * .3f, z * .27f), z * .22f, TileInk.copy(alpha = .75f), FontWeight.Bold, alpha)
    }
}

/** The rack: a wooden shelf with the tiles of the player whose turn it is. */
private fun DrawScope.drawTilesRack(ink: PuzzleInk, sp: TilesSpace, rack: String, picked: Int, dragging: Char?) {
    val w = sp.tile * 1.1f * LetterTiles.Rack + sp.tile * .4f; val y = sp.rackY + sp.tile * .38f; val h = sp.tile * .34f
    drawRoundRect(Color.Black.copy(alpha = .2f), Offset(sp.size.width / 2 - w / 2, y + h * .2f), Size(w, h), CornerRadius(h * .4f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB98552), Color(0xFF7D5029)), y, y + h), Offset(sp.size.width / 2 - w / 2, y), Size(w, h), CornerRadius(h * .4f))
    for ((i, ch) in rack.withIndex()) {
        val lift = if (i == picked) 1f else 0f
        drawTile(ink, sp.slot(i, rack.length) - Offset(0f, sp.tile * .14f * lift), sp.tile, ch, lift = lift, glow = lift)
    }
}

/** While the computer plays: its face and the backs of its tiles on the shelf. */
private fun DrawScope.drawTilesWaiting(ink: PuzzleInk, sp: TilesSpace, face: Int, thinking: Boolean, n: Int) {
    val r = sp.tile * .42f; drawFace(face, Offset(sp.size.width / 2 - sp.tile * 2.6f, sp.rackY), r, if (thinking) Mood.THINK else Mood.CALM)
    for (i in 0 until n) { val c = Offset(sp.size.width / 2 - sp.tile * 1.2f + i * sp.tile * .62f, sp.rackY)
        drawRoundRect(Color(0xFF8A5A2E), c - Offset(sp.tile * .28f, sp.tile * .36f), Size(sp.tile * .56f, sp.tile * .72f), CornerRadius(sp.tile * .1f))
        drawRoundRect(Color(0xFFB8834F), c - Offset(sp.tile * .24f, sp.tile * .32f), Size(sp.tile * .48f, sp.tile * .64f), CornerRadius(sp.tile * .08f)) }
    if (thinking) with(ink) { word("thinking…", Offset(sp.size.width / 2 + sp.tile * 2.9f, sp.rackY), sp.tile * .28f, Look.Ink, FontWeight.Bold) }
}

private fun DrawScope.readableIntro(ink: PuzzleInk, sp: TilesSpace, text: String, a: Float) {
    val h = sp.cell * 1.05f; val w = min(sp.board.width * .94f, text.length * h * .3f + h); val c = Offset(sp.board.center.x, sp.grid.top + sp.cell * 3.4f)
    drawRoundRect(Color(0xFF2B1A2E).copy(alpha = .82f * a), c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h / 2))
    with(ink) { word(text, c, h * .44f, Color.White, FontWeight.Black, a) }
}

// ==================== COVER AND GUIDE ====================

private fun tilesSample(trial: List<TilePlace> = emptyList(), rack: String = "rteasln", lastWord: Boolean = true): LetterTilesState {
    val b = CharArray(LetterTiles.N * LetterTiles.N) { ' ' }
    for ((i, ch) in "games".withIndex()) b[5 * LetterTiles.N + 3 + i] = ch
    for ((i, ch) in "tree".withIndex()) b[(2 + i) * LetterTiles.N + 6] = ch   // TREE down column 6, ending on the E of GAMES
    return LetterTilesState(b.concatToString(), listOf(rack, "aaaaaaa"), trial, "x".repeat(40), listOf(24, 18), last = if (lastWord) (2..5).map { it * LetterTiles.N + 6 } else emptyList(), lastWord = "tree", lastBy = 1, lastScore = 18)
}

private fun DrawScope.tilesMini(ink: PuzzleInk, s: LetterTilesState, picked: Int = -1, flash: Float = 0f, drag: Pair<Char, Offset>? = null) {
    val h = min(size.height, size.width * 1.17f); val w = h / 1.17f
    translate((size.width - w) / 2, (size.height - h) / 2) {
        val sp = TilesSpace(Size(w, h)); val ok = LetterTiles.check(s) as? LetterTiles.Check.Yes
        drawTilesBoard(ink, sp, s, flash, 1f, ok?.cells?.toSet() ?: emptySet(), 0f); drawTilesRack(ink, sp, s.racks[0], picked, null)
        drag?.let { (c, p) -> drawTile(ink, Offset(p.x * w, p.y * h), sp.tile, c, lift = 1f) }
    }
}

internal val LetterTilesCover: DrawScope.(TextMeasurer) -> Unit = { m -> tilesMini(PuzzleInk(m), tilesSample(listOf(TilePlace(6 * LetterTiles.N + 4, 'n'), TilePlace(7 * LetterTiles.N + 4, 't')), rack = "rqeslxo"), flash = .6f) }

internal val LetterTilesGuide = listOf(
    GuidePage("Lay a word", "Drag tiles from your rack onto the board, or tap a tile and then a square. Tap Play when the word is ready.", 3.8f) { t, m ->
        val k = smooth(t, .4f, 1.6f); val placed = t > 1.6f
        tilesMini(PuzzleInk(m), tilesSample(if (placed) listOf(TilePlace(6 * LetterTiles.N + 4, 'n'), TilePlace(7 * LetterTiles.N + 4, 't')).take(if (t > 2.6f) 2 else 1) else emptyList(), rack = if (placed) "rqeslxo" else "nrqeslxo".take(7)),
            drag = if (!placed) 'a' to Offset(.5f + (.5f - .5f) * k, .93f - k * .42f) else null)
    },
    GuidePage("Join the tiles", "Every new word must touch the tiles already down, in one row or one column. All the lines you make must be words.", 3.6f) { _, m ->
        tilesMini(PuzzleInk(m), tilesSample(listOf(TilePlace(6 * LetterTiles.N + 7, 'e'), TilePlace(7 * LetterTiles.N + 7, 'a'))))
    },
    GuidePage("Coloured squares", "2L and 3L double or triple a letter. 2W and 3W double or triple the whole word. All seven tiles at once earn 30 more.", 3.6f) { t, m ->
        tilesMini(PuzzleInk(m), tilesSample(), flash = (sin(t * 3f) + 1f) / 2f)
    },
    GuidePage("Computer or friend", "Beat the computer to win a level, play game after game in Endless, or pass the phone to a friend.", 3.6f) { t, m ->
        tilesMini(PuzzleInk(m), tilesSample(), flash = (sin(t * 3f) + 1f) / 2f)
    }
)
