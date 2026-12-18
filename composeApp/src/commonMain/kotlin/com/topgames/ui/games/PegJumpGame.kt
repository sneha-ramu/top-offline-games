package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Adjust
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.currentEpochDay
import com.topgames.core.games.LogicHint
import com.topgames.core.games.PegJump
import com.topgames.core.games.PegJumpMove
import com.topgames.core.games.PegJumpState
import com.topgames.core.games.levelSeed
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// Peg Jump: glass marbles on a turned wooden board, steel balls on polished marble, or pearls on blue glass.
// Jump a marble over its neighbour into a gap; the one jumped over rolls into the groove. Leave just one.

@Composable
internal fun PegJumpGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) {
        val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val prefs = rememberPuzzlePrefs(store, state)
        val saved = rememberSavedGame<PegJumpState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && it.board in 0..2 && it.cells.size == PegJump.Shapes[it.board].size && it.start.size == it.cells.size }
        PreparePuzzle(session, saved, {
            if (endless) PegJump.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("size", 0), prefs.number("board", 3), prefs.number("skin", 3), 0, 0)
            else if (state.dailyModeActive) PegJump.new(1, currentEpochDay().toInt() * 37 + 101, board = currentEpochDay().toInt() % 3, pegs = 14 + currentEpochDay().toInt() % 6, skin = currentEpochDay().toInt() % 3)
            else PegJump.new(level, levelSeed(level, 101))
        }) { PegJumpTable(game, state, store, prefs, endless, it) }
    }
}

/** The jump being shown: the marble leaves [from] (in pixels) for the hole [to]. */
private class PegJumpHop(val m: PegJumpMove, val from: Offset)

@Composable
private fun PegJumpTable(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, prefs: PuzzlePrefs, endless: Boolean, first: PegJumpState) {
    val session = state.gameSessionKey; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    var now by remember(session) { mutableStateOf(first) }
    var finished by remember(session) { mutableStateOf(false) }; var kept by remember(session) { mutableStateOf(true) }
    AutoSaveGame(store, game.id, session, inProgress = kept) { now }
    var hint by remember(session) { mutableStateOf<LogicHint?>(null) }; var thinking by remember(session) { mutableStateOf(false) }
    var options by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    var picked by remember(session) { mutableStateOf(-1) }; var drag by remember(session) { mutableStateOf<Offset?>(null) }
    var boardSize by remember(session) { mutableStateOf(0f) }
    var hop by remember(session) { mutableStateOf<PegJumpHop?>(null) }; val hopT = remember(session) { Animatable(1f) }
    val squash = remember(session) { Animatable(0f) }; val lift = remember(session) { Animatable(0f) }
    var rolling by remember(session) { mutableStateOf(0) }
    val sh = PegJump.shape(now); val holes = sh.size
    val appear = remember(session, now.start, now.board) { List(holes) { Animatable(1f) } }
    val glow = remember(session) { Animatable(0f) }; val rise = remember(session, now.start) { Animatable(0f) }; val win = remember(session, now.start) { Animatable(0f) }
    val back = remember(session) { Animatable(0f) }; var backFrom by remember(session) { mutableStateOf<Pair<Int, Offset>?>(null) }
    val skin = prefs.number("skin", 3).let { if (it in 0..2) it else now.skin }
    LaunchedEffect(session, now.start) { rise.snapTo(0f); rise.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    LaunchedEffect(hint) { if (hint != null) while (true) { glow.animateTo(1f, tween(560)); glow.animateTo(.2f, tween(560)) } else glow.snapTo(0f) }
    LaunchedEffect(picked) { if (picked >= 0) lift.animateTo(1f, spring(dampingRatio = .55f, stiffness = 520f)) else lift.animateTo(0f, spring(dampingRatio = .8f, stiffness = 600f)) }
    // Marbles that come back (undo, restart) grow back into their holes.
    var lastCells by remember(session, now.start) { mutableStateOf(now.cells) }; var jumpTo by remember(session) { mutableStateOf(-1) }
    LaunchedEffect(now.cells) {
        val was = lastCells; lastCells = now.cells
        for (i in now.cells.indices) if (now.cells[i] != 0 && was.getOrNull(i) == 0 && i != jumpTo) launch { appear[i].snapTo(0f); appear[i].animateTo(1f, spring(dampingRatio = .45f, stiffness = 420f)) }
        jumpTo = -1
    }
    var stuckShown by remember(session) { mutableStateOf(false) }
    LaunchedEffect(now.cells, finished) { stuckShown = false; if (!finished && PegJump.stuck(now)) { delay(750); stuckShown = true; store.playClip("chime_bamboo_2.wav", -5, .35f) } }

    suspend fun next(done: Int, points: Int) {
        rise.animateTo(0f, tween(260)); val f = withContext(Dispatchers.Default) { PegJump.endless(Random.nextInt(1, Int.MAX_VALUE), prefs.number("size", 0), prefs.number("board", 3), prefs.number("skin", 3), done, points) }
        now = f; hint = null; picked = -1; finished = false; rolling = 0; store.playClip("paper_swipe_brush.wav", gain = .45f)
    }
    fun finish() {
        if (finished) return
        finished = true; hint = null; picked = -1
        val stars = PegJump.stars(now); val perfect = PegJump.perfect(now)
        scope.launch {
            delay(420); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { for (k in 0..4) { store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 11, 14)[k], .55f); delay(120) } }
            store.playClip("glass_clink_chime.wav", 5, .4f)
            val g = PegJumpGeo(boardSize, now.board); launch { for (k in 0 until 10) { val i = Random.nextInt(holes); sparks.burst(g.hole(i), PegJumpSparks.random(), g.u * .8f, 7, .7f); delay(65) } }
            win.animateTo(1f, tween(1500, easing = LinearEasing))
            if (endless) {
                val points = now.points + PegJump.score(now); store.updateVaultBestScore(game, points)
                cheer = if (perfect) "Right in the middle!" else listOf("Just one left!", "Cleared!", "Lovely jumping!").random(); delay(1300); cheer = null; next(now.done + 1, points)
            } else { delay(150); kept = false; store.recordVaultWin(game, PegJump.score(now), if (perfect) "Right in the middle!" else if (stars == 3) "Just one left!" else "Level ${now.level} done!", stars) }
        }
    }
    LaunchedEffect(session) { if (PegJump.won(now)) { delay(500); finish() } }

    /** Makes the jump: the rules change at once, the picture catches up. */
    fun jump(m: PegJumpMove, fromPx: Offset?) {
        if (finished) return
        val g = PegJumpGeo(boardSize, now.board); val gone = now.cells[m.over]
        now = PegJump.jump(now, m); jumpTo = m.to; picked = -1; hint = null; drag = null; stuckShown = false
        hop = PegJumpHop(m, fromPx ?: g.hole(m.from)); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        store.playClip("wood_piece_lift.wav", 2, .35f)
        val removed = PegJump.taken(now).size - 1
        scope.launch {
            hopT.snapTo(0f); hopT.animateTo(1f, tween(300, easing = FastOutSlowInEasing)); hop = null
            store.playClip(PegJumpLand[skin], Random.nextInt(-1, 2), .55f); sparks.burst(g.hole(m.to), PegJumpDust[skin], g.u * .45f, 5, .35f)
            squash.snapTo(1f); squash.animateTo(0f, spring(dampingRatio = .35f, stiffness = 700f))
        }
        // The marble jumped over pops up and rolls into the groove.
        rolling++
        sparks.fly(g.hole(m.over), g.slot(removed), .62f, .12f, .32f, done = { rolling = (rolling - 1).coerceAtLeast(0); store.playClip("pool_pocket_drop.wav", 4, .22f) }) { p, k ->
            pegJumpMarble(p - Offset(0f, sin(k * PI.toFloat()) * g.u * .5f), pegLerp(g.r, g.slotR, k), skin, gone, sin(k * PI.toFloat()))
        }
        scope.launch { delay(130); store.playClip("bowl_roll.wav", 3, .16f) }
        if (PegJump.won(now)) finish()
    }
    fun change(to: PegJumpState) { if (finished || to == now) return; now = to; hint = null; picked = -1; drag = null; store.playClip("sand_brush_soft.wav", gain = .4f) }
    fun askHint() {
        if (finished || thinking) return; thinking = true; picked = -1
        val at = now; scope.launch { val h = withContext(Dispatchers.Default) { PegJump.hint(at) }; thinking = false; if (now != at || h == null) return@launch; hint = h; if (!h.wrong) now = now.copy(hints = now.hints + 1); store.playClip("marimba_win_note.wav", -5, .45f) }
    }
    fun follow() { val h = hint ?: return; hint = null; if (h.wrong) { change(PegJump.undo(now)); return }; PegJump.jumpFor(now, h.at.first(), h.put)?.let { jump(it, null) } }
    fun pick(i: Int) { picked = i; store.playClip("wood_piece_lift.wav", 4, .3f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    fun refuse(i: Int, at: Offset?) {
        // A drop the rules don't allow: the marble rolls back to its hole.
        store.playClip("wood_capture_thock.wav", -4, .25f)
        if (at != null) { backFrom = i to at; scope.launch { back.snapTo(1f); back.animateTo(0f, spring(dampingRatio = .6f, stiffness = 500f)); backFrom = null } }
    }

    PuzzleRoom({ k, e ->
        val cmd = e.isCtrlPressed || e.isMetaPressed
        when {
            options -> false
            k == Key.Z && cmd && e.isShiftPressed || k == Key.Y && cmd -> { change(PegJump.redo(now)); true }
            k == Key.Z && cmd || k == Key.U || k == Key.Backspace -> { change(PegJump.undo(now)); true }
            k == Key.R -> { change(PegJump.restart(now)); true }
            k == Key.H -> { askHint(); true }
            k == Key.Escape -> { if (hint != null) hint = null else picked = -1; true }
            else -> false
        }
    }) { low ->
        val left = PegJump.pegs(now); val total = now.start.count { it != 0 }
        GameTable(
            ratio = { _ -> 1f }, side = if (low) 290.dp else 300.dp,
            top = { m, _ ->
                PuzzleTop(m, (if (endless) "Endless" + (if (now.done > 0) "  ·  ${now.done} cleared" else "") else if (state.dailyModeActive) "Today's board" else "Level ${now.level}") + "  ·  " + PegJump.BoardNames[now.board],
                    if (finished || left == 1) "One peg left!" else "$left pegs left", (total - left) / (total - 1).coerceAtLeast(1).toFloat(), { options = true; store.playTap() })
            },
            tools = { m, wide ->
                HintOver(hint?.words, if (hint?.wrong == true) "Undo one" else "Show me", ::follow, { hint = null }, m) {
                    PuzzleTools(Modifier.fillMaxWidth(), wide, low, if (now.log.canUndo && !finished) ({ change(PegJump.undo(now)) }) else null, if (now.log.canRedo && !finished) ({ change(PegJump.redo(now)) }) else null, buildList {
                        add(PuzzleTool(Icons.Rounded.RestartAlt, "Restart", ready = !finished && now.cells != now.start) { change(PegJump.restart(now)) })
                        add(PuzzleTool(Icons.Rounded.Lightbulb, if (thinking) "Thinking" else "Hint", ready = !finished && !thinking) { askHint() }); if (!state.dailyModeActive) add(endlessTool(store, game.id, endless, !finished))
                    })
                }
            }
        ) { _ ->
            val nowState by rememberUpdatedState(now); val pickedNow by rememberUpdatedState(picked); val finishedNow by rememberUpdatedState(finished)
            val jumpNow by rememberUpdatedState(::jump); val pickNow by rememberUpdatedState(::pick); val refuseNow by rememberUpdatedState(::refuse)
            val view = PegJumpView(now, skin, picked, { drag }, hop, { hopT.value }, { squash.value }, { lift.value }, appear, hint, { glow.value }, { rise.value }, { win.value }, rolling, backFrom, { back.value })
            PegJumpBoard(view, Modifier.fillMaxSize().onSizeChanged { boardSize = it.width.toFloat() }.semantics { contentDescription = "Peg board, ${PegJump.BoardNames[now.board]}. $left pegs left." }
                .pointerInput(session, now.board) {
                    awaitEachGesture {
                        val down = awaitFirstDown(); val g = PegJumpGeo(size.width.toFloat(), nowState.board)
                        if (finishedNow || hopT.isRunning) return@awaitEachGesture
                        val at = g.holeAt(down.position) ?: run { if (pickedNow >= 0) picked = -1; return@awaitEachGesture }
                        val s = nowState
                        if (s.cells[at] == 0) {
                            val p = pickedNow; if (p >= 0) { val m = PegJump.jumpFor(s, p, at); if (m != null) jumpNow(m, null) else refuseNow(p, null) }
                            return@awaitEachGesture
                        }
                        down.consume(); val wasPicked = pickedNow == at; if (!wasPicked) pickNow(at)
                        var moved = 0f; var last = down.position
                        while (true) {
                            val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: e.changes.first(); if (!c.pressed) break
                            moved += (c.position - last).getDistance(); last = c.position; if (moved > g.u * .18f) drag = c.position - g.hole(at); c.consume()
                        }
                        val d = drag; drag = null
                        if (d == null) { if (wasPicked) picked = -1; return@awaitEachGesture }
                        val to = g.holeAt(last, .62f)
                        val m = if (to != null) PegJump.jumpFor(nowState, at, to) else null
                        if (m != null) jumpNow(m, g.hole(at) + d) else { refuseNow(at, g.hole(at) + d) }
                    }
                })
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer)
            if (!finished) Calm3Banner(if (endless) "e${now.done}" to now.start else now.level to now.start, if (endless) "Endless  ·  Board ${now.done + 1}" else "Level ${now.level}  ·  Leave one peg" + (if (now.classic) " in the middle" else ""),
                "Jump a peg over its neighbour into a gap", Icons.Rounded.Adjust)
            PegJumpStuck(stuckShown && !finished, { change(PegJump.undo(now)) }, { change(PegJump.restart(now)) })
        }
        OptionsSheet(options, "Options", { options = false }) {
            ChoiceRow("Board look", "", listOf("By level", "Wood", "Marble", "Glass"), prefs.number("skin", 3).let { if (it in 0..2) it + 1 else 0 }) { prefs.set("skin", if (it == 0) 3 else it - 1) }
            if (endless) {
                ChoiceRow("Which board?", "Starts a new board", listOf("English", "French", "Triangle", "Mixed"), prefs.number("board", 3)) { prefs.set("board", it); options = false; if (!finished) scope.launch { finished = true; next(now.done, now.points) } }
                ChoiceRow("How full?", "Starts a new board", listOf("Short", "Long", "Full board"), prefs.number("size", 0)) { prefs.set("size", it); options = false; if (!finished) scope.launch { finished = true; next(now.done, now.points) } }
            } else Text("Tap a peg, then the gap beyond its neighbour. Or drag it there.", color = Look.InkSoft)
        }
    }
}

/** No jumps are left: a calm card with the two ways on. */
@Composable
private fun BoxScope.PegJumpStuck(show: Boolean, undo: () -> Unit, again: () -> Unit) {
    val k by animateFloatAsState(if (show) 1f else 0f, spring(dampingRatio = .7f, stiffness = 380f)); if (k < .01f) return
    Surface(Modifier.align(Alignment.BottomCenter).padding(14.dp).widthIn(max = 380.dp).graphicsLayer { alpha = k.coerceIn(0f, 1f); translationY = (1f - k) * 40.dp.toPx() }.semantics { contentDescription = "No jumps left" },
        shape = RoundedCornerShape(24.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 12.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("No jumps left", fontSize = 19.sp, fontWeight = FontWeight.Black)
            Text("More than one peg is still on the board. Take a jump back, or start again.", fontSize = 14.sp, lineHeight = 18.sp, color = Look.InkSoft)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LookButton("Undo", Modifier.weight(1f), quiet = true, height = 46.dp, onClick = undo); LookButton("Try again", Modifier.weight(1f), height = 46.dp, onClick = again) }
        }
    }
}

// ==================== THE BOARD ====================

/** Where things lie on a board drawn [w] pixels wide. Round boards have the groove all the way round; the triangle has a groove along its foot. */
private class PegJumpGeo(val w: Float, val board: Int) {
    val tri = board == 2
    val u = if (tri) w / 9.8f else w / 9.4f
    val c = if (tri) Offset(w / 2, w / 2 + u * 1.25f) else Offset(w / 2, w / 2)
    val r = u * (if (tri) .36f else .34f)
    val slotR = u * (if (tri) .2f else .19f)
    val sh = PegJump.Shapes[board]
    fun hole(i: Int) = c + Offset(sh.x[i] * u * (if (tri) 1.12f else 1f), sh.y[i] * u * (if (tri) 1.12f else 1f))
    /** Where the [k]th marble taken off rests in the groove. */
    fun slot(k: Int): Offset = if (tri) { val per = 16; val row = k / per; val x = (k % per - (per - 1) / 2f) * slotR * 2.05f; c + Offset(x, u * 2.15f + row * slotR * 2.1f) }
        else { val ring = w * .438f; val a = -PI / 2 - .38 - k * (slotR * 2.08f / ring); c + Offset((cos(a) * ring).toFloat(), (sin(a) * ring).toFloat()) }
    fun holeAt(p: Offset, reach: Float = .5f): Int? { var best = -1; var bd = u * reach; for (i in 0 until sh.size) { val d = (hole(i) - p).getDistance(); if (d < bd) { bd = d; best = i } }; return best.takeIf { it >= 0 } }
    /** The triangle board's outline. */
    fun trianglePath(grow: Float = 0f): Path {
        val R = u * 5.55f + grow; val pts = (0..2).map { val a = -PI / 2 + it * 2 * PI / 3; c + Offset((cos(a) * R).toFloat(), (sin(a) * R).toFloat()) }
        val round = u * 1.1f; val p = Path()
        for (i in 0..2) { val a = pts[i]; val b = pts[(i + 1) % 3]; val prev = pts[(i + 2) % 3]
            val inA = a + (prev - a) * (round / (prev - a).getDistance()); val outA = a + (b - a) * (round / (b - a).getDistance())
            if (i == 0) p.moveTo(inA.x, inA.y) else p.lineTo(inA.x, inA.y); p.quadraticTo(a.x, a.y, outA.x, outA.y) }
        p.close(); return p
    }
}

private val PegJumpSparks = listOf(Color(0xFFFFD27A), Color(0xFFFFFFFF), Color(0xFF9FE3FF), Color(0xFFFFB3C9))
private val PegJumpDust = listOf(Color(0xFFE9C28A), Color(0xFFE6E2DA), Color(0xFFBFF3FF))
private val PegJumpLand = listOf("cradle_wood_2.wav", "jade_clack_1.wav", "cradle_glass_2.wav")
private val PegJumpGlass = listOf(Color(0xFFE2304A), Color(0xFF2F7FE0), Color(0xFF1FA567), Color(0xFFF0A21C), Color(0xFF8B4FD8), Color(0xFF14A3B8))

/** The board itself, carved holes and the groove. Drawn once and kept. */
private fun DrawScope.pegJumpBoard(board: Int, skin: Int) {
    val g = PegJumpGeo(size.width, board); val u = g.u; val dark = Look.dark
    val shape = if (g.tri) g.trianglePath() else Path().apply { addOval(Rect(g.c, size.width * .485f)) }
    // Soft shadow on the world under the board.
    for (k in 4 downTo 1) translate(u * .05f * k, u * .12f * k) { drawPath(shape, Color.Black.copy(alpha = .07f)) }
    // The edge of the board: a darker band, then the face slightly inset, so it reads as a thick slab.
    val (edge, faceA, faceB, faceC) = when (skin) {
        0 -> listOf(Color(0xFF4A2A16), Color(0xFFC88B52), Color(0xFFA8683A), Color(0xFF7E4823))
        1 -> listOf(Color(0xFF8E8A86), Color(0xFFFBFAF7), Color(0xFFE9E6E1), Color(0xFFCFCAC3))
        else -> listOf(Color(0xFF0B3B4F), Color(0xFF5FC4D8), Color(0xFF237E9B), Color(0xFF0F4C66))
    }
    translate(0f, u * .16f) { drawPath(shape, edge) }
    drawPath(shape, Brush.linearGradient(listOf(faceA, faceB, faceC), g.c - Offset(size.width * .4f, size.width * .4f), g.c + Offset(size.width * .4f, size.width * .4f)))
    clipPath(shape) {
        when (skin) {
            0 -> { // Turned wood: rings round the middle and a little figure.
                val rnd = Random(7); for (k in 0 until 34) { val rr = size.width * (.05f + k * .0135f + rnd.nextFloat() * .004f); drawCircle(Color(0xFF5A3016).copy(alpha = .05f + rnd.nextFloat() * .09f), rr, g.c + Offset(rnd.nextFloat() * u * .1f, rnd.nextFloat() * u * .1f), style = Stroke(u * (.02f + rnd.nextFloat() * .05f))) }
                for (k in 0 until 6) drawCircle(Color(0xFFFFE2B8).copy(alpha = .06f), size.width * (.12f + k * .06f), g.c, style = Stroke(u * .03f))
            }
            1 -> { // Polished marble: soft grey veins.
                val rnd = Random(11); repeat(9) { val a = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height); val b = a + Offset((rnd.nextFloat() - .5f) * size.width * .9f, (rnd.nextFloat() - .3f) * size.height * .7f)
                    val p = Path().apply { moveTo(a.x, a.y); cubicTo(a.x + (b.x - a.x) * .3f + u * (rnd.nextFloat() - .5f) * 3, a.y + u * (rnd.nextFloat() - .5f) * 3, a.x + (b.x - a.x) * .7f + u * (rnd.nextFloat() - .5f) * 3, b.y + u * (rnd.nextFloat() - .5f) * 2, b.x, b.y) }
                    drawPath(p, Color(0xFF8C8F96).copy(alpha = .16f + rnd.nextFloat() * .16f), style = Stroke(u * (.02f + rnd.nextFloat() * .06f), cap = StrokeCap.Round))
                    drawPath(p, Color(0xFFB59A6A).copy(alpha = .08f), style = Stroke(u * .12f, cap = StrokeCap.Round)) }
            }
            else -> { // Glass: deep blue with light caught inside.
                drawCircle(SafeBrush.radialGradient(listOf(Color(0x66C8F6FF), Color.Transparent), g.c + Offset(-size.width * .18f, -size.width * .2f), size.width * .42f), size.width * .42f, g.c + Offset(-size.width * .18f, -size.width * .2f))
                for (k in 0 until 5) drawCircle(Color.White.copy(alpha = .05f), size.width * (.18f + k * .07f), g.c, style = Stroke(u * .05f))
            }
        }
        // Light from the upper left: a bright rim at the top, a shade at the foot.
        drawPath(shape, Brush.linearGradient(listOf(Color.White.copy(alpha = if (skin == 2) .28f else .2f), Color.Transparent, Color.Black.copy(alpha = if (dark) .26f else .16f)), g.c - Offset(size.width * .45f, size.width * .45f), g.c + Offset(size.width * .45f, size.width * .45f)))
    }
    drawPath(shape, Color.White.copy(alpha = if (skin == 1) .7f else .32f), style = Stroke(u * .05f))
    // The groove.
    if (g.tri) {
        val a = g.slot(0); val b = g.slot(15); val h = g.slotR * 2.5f
        drawRoundRect(edge.copy(alpha = .55f), Offset(a.x - g.slotR * 1.4f, a.y - h / 2), Size(b.x - a.x + g.slotR * 2.8f, h), CornerRadius(h / 2))
        drawInnerShade(Offset(a.x - g.slotR * 1.4f, a.y - h / 2), Size(b.x - a.x + g.slotR * 2.8f, h), h / 2, h * .45f)
        drawLine(Color.White.copy(alpha = .22f), Offset(a.x - g.slotR, a.y + h / 2 + u * .02f), Offset(b.x + g.slotR, a.y + h / 2 + u * .02f), u * .03f, StrokeCap.Round)
    } else {
        val ring = size.width * .438f
        drawCircle(edge.copy(alpha = .55f), ring, g.c, style = Stroke(g.slotR * 2.5f))
        drawCircle(Color.Black.copy(alpha = .22f), ring - g.slotR * .35f, g.c, style = Stroke(g.slotR * 1.2f))
        drawArc(Color.White.copy(alpha = .25f), 20f, 140f, false, g.c - Offset(ring + g.slotR * 1.25f, ring + g.slotR * 1.25f), Size((ring + g.slotR * 1.25f) * 2, (ring + g.slotR * 1.25f) * 2), style = Stroke(u * .03f))
    }
    // The holes: dark wells with a light lip at the lower right.
    for (i in 0 until g.sh.size) pegJumpWell(g.hole(i), g.r * 1.04f, skin)
}

private fun DrawScope.pegJumpWell(c: Offset, r: Float, skin: Int) {
    val deep = when (skin) { 0 -> Color(0xFF2A160A); 1 -> Color(0xFF6E6A66); else -> Color(0xFF052434) }
    drawCircle(SafeBrush.radialGradient(listOf(deep, lerp(deep, Color.Black, .2f), deep.copy(alpha = .7f)), c + Offset(-r * .15f, -r * .2f), r * 1.1f), r, c)
    drawArc(Color.White.copy(alpha = if (skin == 1) .8f else .3f), 10f, 120f, false, c - Offset(r, r), Size(r * 2, r * 2), style = Stroke(r * .14f))
    drawArc(Color.Black.copy(alpha = .3f), 190f, 120f, false, c - Offset(r * .9f, r * .9f), Size(r * 1.8f, r * 1.8f), style = Stroke(r * .16f))
}

/** One marble: a glass marble with a swirl (wood), a steel ball (marble) or a pearl (glass). [up] lifts it off the board. */
private fun DrawScope.pegJumpMarble(c: Offset, r: Float, skin: Int, id: Int, up: Float = 0f, alpha: Float = 1f, squash: Float = 0f) {
    if (r <= .5f || alpha <= .01f) return
    val lift = up * r * .9f
    // The contact shadow stays on the board while the marble rises.
    drawOval(Color.Black.copy(alpha = (.38f - up * .2f) * alpha), Offset(c.x - r * (.85f + up * .25f) + r * .18f, c.y + r * .5f - r * .25f + up * r * .2f), Size(r * (1.7f + up * .5f), r * (.75f + up * .2f)))
    val p = c - Offset(0f, lift); val sx = 1f + squash * .14f; val sy = 1f - squash * .14f
    scale(sx, sy, p + Offset(0f, r)) {
        when (skin) {
            0 -> {
                val base = PegJumpGlass[id % PegJumpGlass.size]
                drawCircle(SafeBrush.radialGradient(listOf(lerp(base, Color.White, .55f), base, lerp(base, Color.Black, .45f)), p - Offset(r * .35f, r * .4f), r * 1.5f), r, p, alpha = alpha)
                // A white swirl inside the glass.
                clipPath(Path().apply { addOval(Rect(p, r * .92f)) }) {
                    val turn = (id * 47 % 360).toFloat()
                    val s = Path().apply { moveTo(p.x - r, p.y + r * .2f); cubicTo(p.x - r * .3f, p.y - r * .7f, p.x + r * .2f, p.y + r * .8f, p.x + r, p.y - r * .3f) }
                    rotate(turn, p) { drawPath(s, Color.White.copy(alpha = .55f * alpha), style = Stroke(r * .2f, cap = StrokeCap.Round)); drawPath(s, lerp(base, Color.White, .3f).copy(alpha = .5f * alpha), style = Stroke(r * .42f, cap = StrokeCap.Round)) }
                }
                drawCircle(lerp(base, Color.Black, .5f).copy(alpha = .5f * alpha), r, p, style = Stroke(r * .08f))
            }
            1 -> {
                drawCircle(Brush.verticalGradient(listOf(Color(0xFFF7F8FA), Color(0xFFB8BEC8), Color(0xFF4E5560), Color(0xFF9AA3AE), Color(0xFFE2E6EC)), p.y - r, p.y + r), r, p, alpha = alpha)
                drawCircle(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .35f)), p, r), r, p, alpha = alpha)
            }
            else -> {
                drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF6E8F0), Color(0xFFD9C3D9), Color(0xFF9C8AA8)), p - Offset(r * .3f, r * .35f), r * 1.45f), r, p, alpha = alpha)
                drawArc(Color(0xFF9FE8FF).copy(alpha = .35f * alpha), 20f, 110f, false, p - Offset(r * .8f, r * .8f), Size(r * 1.6f, r * 1.6f), style = Stroke(r * .14f))
            }
        }
        // The shine: a sharp spot and a soft second light below.
        drawOval(Color.White.copy(alpha = .85f * alpha), p + Offset(-r * .55f, -r * .62f), Size(r * .5f, r * .32f))
        drawCircle(Color.White.copy(alpha = .22f * alpha), r * .22f, p + Offset(r * .38f, r * .45f))
    }
}

private class PegJumpView(
    val s: PegJumpState, val skin: Int, val picked: Int, val drag: () -> Offset?, val hop: PegJumpHop?, val hopT: () -> Float, val squash: () -> Float, val lift: () -> Float,
    val appear: List<Animatable<Float, *>>, val hint: LogicHint?, val glow: () -> Float, val rise: () -> Float, val win: () -> Float, val rolling: Int, val backFrom: Pair<Int, Offset>?, val back: () -> Float
)

@Composable
private fun PegJumpBoard(v: PegJumpView, modifier: Modifier) {
    val s = v.s; val dark = Look.dark; val skin = v.skin
    key(dark, s.board, skin) { Canvas(Modifier.fillMaxSize().drawWithCache { onDrawBehind { pegJumpBoard(s.board, skin) } }) { } }
    Canvas(modifier) {
        val g = PegJumpGeo(size.width, s.board); val rise = v.rise(); val win = v.win()
        // Marbles already taken off, resting in the groove.
        val gone = PegJump.taken(s)
        for (k in 0 until (gone.size - v.rolling).coerceAtLeast(0)) pegJumpMarble(g.slot(k), g.slotR, skin, gone[k])
        val h = v.hint
        if (h != null && !h.wrong) {
            val a = g.hole(h.at.first()); val b = g.hole(h.put); val mid = g.hole(h.because.first())
            val arc = Path().apply { moveTo(a.x, a.y); quadraticTo(mid.x + (mid.x - (a.x + b.x) / 2) * 0f, mid.y - g.u * 1.1f, b.x, b.y) }
            drawPath(arc, Color(0xFFFFE08A).copy(alpha = .55f + .45f * v.glow()), style = Stroke(g.u * .08f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(g.u * .18f, g.u * .14f))))
            drawCircle(Color(0xFFFFE08A).copy(alpha = .4f + .5f * v.glow()), g.r * 1.15f, b, style = Stroke(g.u * .07f))
        }
        val hop = v.hop; val t = v.hopT(); val drag = v.drag(); val back = v.backFrom; val bk = v.back()
        for (i in 0 until g.sh.size) {
            if (s.cells[i] == 0) continue
            if (hop != null && i == hop.m.to) continue
            val k = smooth(rise, (g.hole(i).y / size.height) * .45f, .45f + (g.hole(i).y / size.height) * .45f); if (k <= 0f) continue
            var p = g.hole(i) - Offset(0f, (1f - k) * g.u * .6f); var up = 0f
            if (i == v.picked) { up = v.lift(); if (drag != null) { p = g.hole(i) + drag; up = 1f } }
            if (back != null && back.first == i) { p = g.hole(i) + (back.second - g.hole(i)) * bk; up = maxOf(up, bk) }
            val last = win > 0f && PegJump.pegs(s) == 1
            if (last) { val pulse = .5f + .5f * sin(win * 12f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE9A8).copy(alpha = .8f), Color.Transparent), p, g.u * (1.2f + pulse * .5f)), g.u * (1.2f + pulse * .5f), p) }
            if (h != null && !h.wrong && i == h.at.first()) drawCircle(Color(0xFFFFE08A).copy(alpha = .45f + .5f * v.glow()), g.r * 1.35f, p, style = Stroke(g.u * .09f))
            if (i == v.picked && drag == null) drawCircle(Color.White.copy(alpha = .7f), g.r * 1.32f, p - Offset(0f, up * g.r * .9f), style = Stroke(g.u * .06f))
            pegJumpMarble(p, g.r * v.appear[i].value.coerceAtLeast(0f), skin, s.cells[i], up, k, if (hop == null && i == lastLanded(s)) v.squash() else 0f)
        }
        // The marble in the air.
        if (hop != null) {
            val a = hop.from; val b = g.hole(hop.m.to); val e = FastOutSlowInEasing.transform(t)
            val p = a + (b - a) * e - Offset(0f, sin(t * PI.toFloat()) * g.u * .9f)
            pegJumpMarble(p + Offset(0f, sin(t * PI.toFloat()) * g.u * .9f), g.r * (1f + .18f * sin(t * PI.toFloat())), skin, s.cells[hop.m.to], sin(t * PI.toFloat()) * 1.6f + (1f - t) * .3f)
        }
        // A sweep of light over the board when it is done.
        if (win > 0f) { val sw = smooth(win, .2f, .9f); if (sw in .01f..0.99f) { val x = (sw * 1.6f - .3f) * size.width; val shape = if (g.tri) g.trianglePath() else Path().apply { addOval(Rect(g.c, size.width * .485f)) }
            drawPath(shape, Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .22f), Color.Transparent), Offset(x - g.u * 1.5f, 0f), Offset(x + g.u * 1.5f, g.u * 2f))) } }
    }
}
/** The hole the last jump landed in, for its little squash. */
private fun pegLerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun lastLanded(s: PegJumpState): Int { val m = s.log.past.lastOrNull() ?: return -1; return m.at.indices.firstOrNull { m.now[it] != 0 }?.let { m.at[it] } ?: -1 }

// ==================== COVER AND GUIDE ====================

private fun DrawScope.pegJumpMini(board: Int, skin: Int, cells: List<Int>, w: Float, o: Offset, hop: Triple<Int, Int, Float>? = null, groove: Int = 0, finger: Int = -1, pressed: Boolean = false, flying: Pair<Int, Float>? = null) = translate(o.x, o.y) {
    val old = drawContext.size; drawContext.size = Size(w, w); pegJumpBoard(board, skin); drawContext.size = old
    val g = PegJumpGeo(w, board)
    for (k in 0 until groove) pegJumpMarble(g.slot(k), g.slotR, skin, k * 5 + 2)
    for (i in cells.indices) if (cells[i] != 0 && (hop == null || i != hop.first)) pegJumpMarble(g.hole(i), g.r, skin, cells[i])
    if (flying != null) { val (i, k) = flying; val p = g.hole(i) + (g.slot(groove) - g.hole(i)) * smooth(k, 0f, 1f) - Offset(0f, sin(k * PI.toFloat()) * g.u * .5f); pegJumpMarble(p, pegLerp(g.r, g.slotR, k), skin, i, sin(k * PI.toFloat())) }
    if (hop != null) { val (from, to, t) = hop; val a = g.hole(from); val b = g.hole(to); val e = smooth(t, 0f, 1f); pegJumpMarble(a + (b - a) * e, g.r * (1f + .18f * sin(t * PI.toFloat())), skin, cells[from], sin(t * PI.toFloat()) * 1.6f) }
    if (finger >= 0) drawFinger(g.hole(finger) + Offset(g.u * .2f, g.u * .35f), g.u * 1.5f, 1f, pressed)
}
private fun DrawScope.pegJumpBox(): Pair<Float, Offset> { val w = minOf(size.width * .7f, size.height * .72f); return w to Offset((size.width - w) / 2, size.height * .02f + (size.height * .74f - w) / 2) }
private fun DrawScope.pegJumpCaption(ink: PuzzleInk, text: String) { val c = Offset(size.width / 2, size.height * .88f); drawRoundRect(Look.Cream, c - Offset(size.width * .32f, size.height * .06f), Size(size.width * .64f, size.height * .12f), CornerRadius(size.height * .06f)); with(ink) { word(text, c, size.height * .052f, Look.Ink, FontWeight.Black) } }
/** English board holes by row and column, for the pictures. */
private fun pegE(r: Int, c: Int): Int { var i = 0; for (rr in 0..6) for (cc in 0..6) { val on = !((rr < 2 || rr > 4) && (cc < 2 || cc > 4)); if (rr == r && cc == c) return i; if (on) i++ }; return -1 }
private fun pegCells(vararg on: Int) = List(33) { if (it in on) it + 1 else 0 }

internal val PegJumpCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = minOf(size.width, size.height) * .86f
    val on = listOf(pegE(2, 2), pegE(2, 3), pegE(3, 1), pegE(3, 2), pegE(3, 4), pegE(3, 5), pegE(4, 3), pegE(4, 4), pegE(1, 3), pegE(5, 2))
    pegJumpMini(0, 0, pegCells(*on.toIntArray()), w, Offset((size.width - w) / 2, (size.height - w) / 2), hop = Triple(pegE(3, 5), pegE(3, 3), .5f), groove = 9)
}

internal val PegJumpGuide = listOf(
    GuidePage("Jump over a peg", "Tap a peg, then the gap just beyond its neighbour. Or drag it there.", 3.6f) { t, m ->
        val (w, o) = pegJumpBox(); val a = pegE(3, 1); val b = pegE(3, 2); val c = pegE(3, 3); val k = smooth(t, 1.0f, 1.5f)
        val base = pegCells(a, b, pegE(2, 3), pegE(4, 3))
        if (k <= 0f) pegJumpMini(0, 0, base, w, o, finger = if (t < .9f) a else -1, pressed = t in .3f..0.9f)
        else if (k < 1f) pegJumpMini(0, 0, base, w, o, hop = Triple(a, c, k))
        else pegJumpMini(0, 0, pegCells(c, pegE(2, 3), pegE(4, 3)), w, o, groove = 1)
        pegJumpCaption(PuzzleInk(m), if (k < 1f) "over the neighbour" else "into the gap")
    },
    GuidePage("It rolls away", "The peg you jump over is taken off and rolls into the groove.", 3.2f) { t, m ->
        val (w, o) = pegJumpBox(); val k = smooth(t, .3f, 1.3f)
        pegJumpMini(0, 1, pegCells(pegE(3, 3), pegE(2, 3), pegE(4, 3)), w, o, groove = 3, flying = if (k < 1f) pegE(3, 2) to k else null)
        pegJumpCaption(PuzzleInk(m), "one fewer each jump")
    },
    GuidePage("Leave just one", "Keep jumping until only one peg is left on the board.", 3.4f) { t, m ->
        val (w, o) = pegJumpBox(); val stage = (t / 1.1f).toInt().coerceAtMost(2)
        val cells = listOf(pegCells(pegE(3, 3), pegE(3, 4), pegE(2, 5)), pegCells(pegE(3, 5), pegE(2, 5)), pegCells(pegE(1, 5)))[stage]
        pegJumpMini(0, 2, cells, w, o, groove = 4 + stage)
        if (stage == 2) { val g = PegJumpGeo(w, 0); val p = o + g.hole(pegE(1, 5)); drawCircle(SafeBrush.radialGradient(listOf(Color(0xCCFFE9A8), Color.Transparent), p, g.u * 1.4f), g.u * 1.4f, p) }
        pegJumpCaption(PuzzleInk(m), if (stage == 2) "one peg left!" else "keep jumping")
    },
    GuidePage("Stuck? Take it back", "Undo any jump, or ask for a hint. Every board can be cleared.", 3f) { t, m ->
        val (w, o) = pegJumpBox(); val back = (t % 2f) > 1f
        pegJumpMini(2, 0, List(15) { if (it in listOf(0, 3, 5, 12, 14) || (back && it == 4)) it + 1 else 0 }, w, o, groove = if (back) 9 else 10)
        pegJumpCaption(PuzzleInk(m), if (back) "undo brings it back" else "no jumps left?")
    },
)
