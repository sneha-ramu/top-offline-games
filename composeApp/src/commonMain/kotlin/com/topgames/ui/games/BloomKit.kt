package com.topgames.ui.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesUiState
import com.topgames.core.VaultGame
import com.topgames.core.games.BloomGoal
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.topgames.core.TopGamesStore
import com.topgames.core.games.BloomCell
import com.topgames.core.games.BloomMove
import com.topgames.core.games.BloomState
import com.topgames.core.games.BloomStep
import com.topgames.core.games.BloomSwap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

// The swap board shared by Garden Bloom and Room Makeover: dragging to swap, and the animation of every step of a move
// (pop, blast, fall, land). Each game brings its own look through a [BloomSkin].

/** How one game looks. Every picture is drawn with its middle at c and s across. */
internal class BloomSkin(
    val id: String,
    /** A piece: kind 0..5 or BLOOM, with its power drawn on top by [power]. */
    val tile: DrawScope.(kind: Int, c: Offset, s: Float) -> Unit,
    /** The marks a power puts on a piece: ROW, COL, BURST. t in seconds, for a slow shimmer. */
    val power: DrawScope.(power: Int, c: Offset, s: Float, t: Float) -> Unit,
    /** The ground under one cell: [odd] for a gentle checker; [under] layers of soil or dust on it. */
    val ground: DrawScope.(r: Rect, odd: Boolean, under: Int, dark: Boolean) -> Unit,
    val cover: DrawScope.(layers: Int, c: Offset, s: Float, t: Float) -> Unit,
    val block: DrawScope.(hp: Int, c: Offset, s: Float, seed: Int) -> Unit,
    /** The frame around the whole board, behind the cells. */
    val frame: DrawScope.(r: Rect, cell: Float, dark: Boolean) -> Unit,
    /** The colour of each kind, for bursts. */
    val colours: List<Color>,
    /** Sounds: a clear at cascade n, a special going off, a blocker hit, a bad swap. */
    val popClip: (cascade: Int) -> Pair<String, Int>, val blastClip: String, val hitClip: String, val swapClip: String, val bumpClip: String, val landClip: String
)

/** Board geometry. */
internal class BloomLay(w: Float, h: Float, cols: Int, rows: Int) {
    val cell = min(w / (cols + .5f), h / (rows + .5f)); val o = Offset((w - cell * cols) / 2, (h - cell * rows) / 2)
    fun c(x: Int, y: Float) = Offset(o.x + (x + .5f) * cell, o.y + (y + .5f) * cell)
    fun at(p: Offset, cols: Int, rows: Int): Int { val x = ((p.x - o.x) / cell).toInt(); val y = ((p.y - o.y) / cell).toInt(); return if (p.x >= o.x && p.y >= o.y && x in 0 until cols && y in 0 until rows) y * cols + x else -1 }
}

/** The play of one move on screen. */
@Stable
internal class BloomShow {
    var move by mutableStateOf<BloomMove?>(null)
    var a = -1; var b = -1
    var bad = false
    var clock by mutableFloatStateOf(0f)
    var pick by mutableIntStateOf(-1)
    var hint by mutableStateOf<Pair<Int, Int>?>(null); var hintAt = 0f
    var t by mutableFloatStateOf(0f)
    val busy get() = move != null || bad
    /** When each part of the move begins: the swap, then for every step its pop and its fall. */
    fun stepStart(k: Int) = BloomSwapTime + k * (BloomPopTime + BloomFallTime)
    fun total() = move?.let { stepStart(it.steps.size) + .05f } ?: if (bad) BloomSwapTime * 2 else 0f
}

internal const val BloomSwapTime = .17f
internal const val BloomPopTime = .24f
internal const val BloomFallTime = .3f

/**
 * The board. [onMove] is told of every swap that lines something up, before its animation, so the result is kept at
 * once; [onShown] runs once the animation has played out. Swaps are made by dragging a piece onto a neighbour, or by
 * tapping one piece and then the next.
 */
@Composable
internal fun BloomBoard(
    state: BloomState, skin: BloomSkin, store: TopGamesStore, sparks: Sparks, show: BloomShow, locked: Boolean, dark: Boolean,
    sprites: MatchSprites, label: String, onMove: (BloomMove) -> Unit, onShown: (BloomMove) -> Unit, modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var lay by remember { mutableStateOf<BloomLay?>(null) }
    val current by rememberUpdatedState(state); val isLocked by rememberUpdatedState(locked); val shown by rememberUpdatedState(onShown)
    LaunchedEffect(show) { var last = 0L; while (true) withFrameNanos { n -> val dt = if (last == 0L) 0f else ((n - last) / 1e9f).coerceAtMost(.05f); last = n; show.t += dt
        if (show.busy) { val before = show.clock; show.clock += dt; val m = show.move
            // Sounds and bursts as each step begins.
            if (m != null) for ((k, st) in m.steps.withIndex()) { val at = show.stepStart(k); if (before < at && show.clock >= at) bloomStepEffects(st, k, skin, store, sparks, lay, state.w, haptic::performHapticFeedback)
                val land = at + BloomPopTime + BloomFallTime * .8f; if (before < land && show.clock >= land && st.falls.isNotEmpty()) store.playClip(skin.landClip, (k % 3), .35f) }
            if (show.clock >= show.total()) { val done = show.move; show.move = null; show.bad = false; show.clock = 0f; show.a = -1; show.b = -1; if (done != null) shown(done) }
        } } }
    fun tryMove(a: Int, b: Int) {
        val s = current; if (isLocked || show.busy) return
        val m = BloomSwap.swap(s, a, b) ?: return
        show.pick = -1; show.hint = null; show.a = a; show.b = b; show.clock = 0f
        if (!m.ok) { show.bad = true; store.playClip(skin.bumpClip, 0, .5f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); return }
        store.playClip(skin.swapClip, 0, .5f); show.move = m; onMove(m)
    }
    Canvas(modifier.fillMaxSize().semantics { contentDescription = label }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(); val l = lay ?: return@awaitEachGesture; val s = current
                val from = l.at(down.position, s.w, s.h); if (from < 0 || isLocked || show.busy) return@awaitEachGesture
                var done = false
                while (true) {
                    val e = awaitPointerEvent(); val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    val d = ch.position - down.position
                    if (!done && (abs(d.x) > l.cell * .38f || abs(d.y) > l.cell * .38f)) {
                        done = true; ch.consume()
                        val x = from % s.w; val y = from / s.w
                        val to = if (abs(d.x) > abs(d.y)) (if (d.x > 0 && x < s.w - 1) from + 1 else if (d.x < 0 && x > 0) from - 1 else -1) else (if (d.y > 0 && y < s.h - 1) from + s.w else if (d.y < 0 && y > 0) from - s.w else -1)
                        if (to >= 0) tryMove(from, to)
                    }
                }
                if (!done) {
                    val p = show.pick
                    when {
                        p >= 0 && p != from && BloomSwap.near(s, p, from) -> tryMove(p, from)
                        p == from -> show.pick = -1
                        s.cells[from].free -> { show.pick = from; store.playClip("tot_pick.wav", 4, .3f) }
                    }
                }
            }
        }) {
        val l = BloomLay(size.width, size.height, state.w, state.h).also { if (lay?.cell != it.cell || lay?.o != it.o) lay = it }
        drawBloom(l, state, skin, show, dark, sprites)
    }
}

private fun bloomStepEffects(st: BloomStep, k: Int, skin: BloomSkin, store: TopGamesStore, sparks: Sparks, l: BloomLay?, w: Int, buzz: (HapticFeedbackType) -> Unit) {
    val (clip, step) = skin.popClip(k); if (st.cleared.isNotEmpty()) store.playClip(clip, step, .55f)
    if (st.fired.isNotEmpty()) { store.playClip(skin.blastClip, 0, .6f); buzz(HapticFeedbackType.LongPress) }
    if (st.hit.isNotEmpty()) store.playClip(skin.hitClip, 0, .5f)
    if (st.made.isNotEmpty()) store.playClip("tot_star.wav", 2, .45f)
    l ?: return
    for (i in st.cleared) { val c = st.before[i]; val col = if (c.tile in 0..5) skin.colours[c.tile] else Color.White; sparks.burst(l.c(i % w, (i / w).toFloat()), col, l.cell * .16f, 4, .9f) }
    if (k >= 1 && st.cleared.size >= 3) sparks.say(listOf("Lovely!", "Wonderful!", "Brilliant!", "Splendid!")[(k - 1).coerceAtMost(3)], l.c(w / 2, 3f), Color.White, big = k >= 2)
}

// ==================== DRAWING ====================

private fun DrawScope.drawBloom(l: BloomLay, s: BloomState, skin: BloomSkin, show: BloomShow, dark: Boolean, sprites: MatchSprites) {
    val cell = l.cell; val w = s.w; val h = s.h; val t = show.t
    val m = show.move
    // Which board to show and how far through the move we are.
    var board = s.cells; var step: BloomStep? = null; var pop = -1f; var fall = -1f
    if (m != null) {
        val k = ((show.clock - BloomSwapTime) / (BloomPopTime + BloomFallTime)).toInt()
        if (show.clock < BloomSwapTime || m.steps.isEmpty()) board = m.steps.firstOrNull()?.before ?: s.cells
        else { val st = m.steps[k.coerceIn(0, m.steps.size - 1)]; step = st; val into = show.clock - show.stepStart(k.coerceIn(0, m.steps.size - 1))
            if (into < BloomPopTime) { board = st.before; pop = into / BloomPopTime } else { board = st.after; fall = ((into - BloomPopTime) / BloomFallTime).coerceIn(0f, 1f) } }
    }
    val area = Rect(l.o, Size(cell * w, cell * h))
    skin.frame(this, area, cell, dark)
    for (y in 0 until h) for (x in 0 until w) { val i = y * w + x; val c = board[i]; if (c.hole) continue
        skin.ground(this, Rect(Offset(l.o.x + x * cell, l.o.y + y * cell), Size(cell, cell)), (x + y) % 2 == 0, c.under, dark) }
    // Lines a power sends out, under the pieces.
    if (step != null && pop >= 0f) for ((i, p) in step.fired) { val c = l.c(i % w, (i / w).toFloat()); val k = pop
        val glow = Color.White.copy(alpha = (1f - k) * .85f)
        when (p) {
            BloomSwap.ROW -> drawRect(Brush.verticalGradient(listOf(Color.Transparent, glow, Color.Transparent), c.y - cell * .5f, c.y + cell * .5f), Offset(area.left, c.y - cell * .5f), Size(area.width, cell))
            BloomSwap.COL -> drawRect(Brush.horizontalGradient(listOf(Color.Transparent, glow, Color.Transparent), c.x - cell * .5f, c.x + cell * .5f), Offset(c.x - cell * .5f, area.top), Size(cell, area.height))
            BloomSwap.BURST -> drawCircle(glow, cell * (.6f + 1.4f * k), c, style = Stroke(cell * .25f * (1f - k)))
            else -> drawCircle(SafeBrush(glow, c, cell * (1f + 6f * k)), cell * (1f + 6f * k), c)
        }
    }
    val falling = HashMap<Int, Float>()
    if (step != null && fall >= 0f) for (f in step.falls) { val e = bloomDrop(fall); falling[f.to * w + f.col] = f.from + (f.to - f.from) * e }
    for (y in 0 until h) for (x in 0 until w) {
        val i = y * w + x; val c = board[i]; if (c.hole) continue
        var row = y.toFloat(); var scale = 1f; var alpha = 1f; var dx = 0f
        // The two pieces being swapped slide past each other (and back again after a bad swap).
        if ((m != null && show.clock < BloomSwapTime || show.bad) && (i == show.a || i == show.b)) {
            val other = if (i == show.a) show.b else show.a; val k = if (show.bad) (if (show.clock < BloomSwapTime) show.clock / BloomSwapTime else 2f - show.clock / BloomSwapTime).coerceIn(0f, 1f) else 1f - show.clock / BloomSwapTime
            val tk = soft(k); val ox = (other % w - x) * cell; val oy = (other / w - y) * cell
            // During a good swap the board already shows them swapped, so they slide in from where they were.
            val src = if (show.bad) s.cells[i] else c
            val pos = l.c(x, y.toFloat()) + Offset(ox, oy) * tk
            drawBloomPiece(src, pos, cell, skin, sprites, t, if (i == show.a) 1.08f else 1f, 1f, i)
            continue
        }
        if (step != null && pop >= 0f && i in step.cleared) { scale = 1f + .25f * sin(pop * PI.toFloat()) - pop * .9f; alpha = 1f - soft(pop, .5f, 1f) }
        if (step != null && fall >= 0f) { falling[i]?.let { row = it; if (it < 0f) alpha = soft(it + 1.4f, 0f, 1f) }; if (i in step.made) scale = .4f + .6f * soft(fall, 0f, .6f) + .12f * sin(soft(fall) * PI.toFloat()) }
        if (step != null && pop >= 0f && i in step.hit) dx = sin(pop * 40f) * cell * .04f * (1f - pop)
        if (row < -.5f && alpha <= .01f) continue
        val pos = l.c(x, row) + Offset(dx, 0f)
        if (c.block > 0) { skin.block(this, c.block, pos, cell * .96f, i); if (step != null && pop >= 0f && i in step.hit) drawCircle(Color.White.copy(alpha = .5f * (1f - pop)), cell * .5f, pos); continue }
        if (c.tile >= 0) drawBloomPiece(c, pos, cell, skin, sprites, t, scale, alpha, i, picked = i == show.pick)
        if (c.cover > 0) skin.cover(this, c.cover, l.c(x, y.toFloat()), cell, t)
    }
    // A hint the player asked for: the two pieces nod at each other.
    show.hint?.let { (a, b) -> if (!show.busy) for (i in listOf(a, b)) { val c = l.c(i % w, (i / w).toFloat()); val k = .5f + .5f * sin(t * 6f)
        drawRoundRect(Color.White.copy(alpha = .35f + .4f * k), c - Offset(cell * .48f, cell * .48f), Size(cell * .96f, cell * .96f), CornerRadius(cell * .22f), style = Stroke(cell * .07f)) } }
}

/** A soft glow brush, made safely. */
private fun SafeBrush(c: Color, at: Offset, r: Float) = com.topgames.ui.SafeBrush.radialGradient(listOf(c, Color.Transparent), at, r)

/** A drop that lands with a small bounce. */
internal fun bloomDrop(k: Float): Float { val x = k.coerceIn(0f, 1f); return if (x < .78f) { val q = x / .78f; q * q } else 1f - sin((x - .78f) / .22f * PI.toFloat()) * .06f }

private fun DrawScope.drawBloomPiece(c: BloomCell, pos: Offset, cell: Float, skin: BloomSkin, sprites: MatchSprites, t: Float, scale: Float, alpha: Float, i: Int, picked: Boolean = false) {
    if (scale <= .02f || alpha <= .01f) return
    val px = (cell * 1.0f).toInt().coerceIn(8, 400)
    val img = sprites.get("${skin.id}${c.tile}", px) { skin.tile(this, c.tile, Offset(px / 2f, px / 2f), px * .9f) }
    val bob = if (picked) sin(t * 9f) * cell * .03f - cell * .05f else 0f
    val sc = scale * (if (picked) 1.1f else 1f)
    if (picked) drawCircle(Color.White.copy(alpha = .45f), cell * .5f, pos)
    putSprite(img, pos + Offset(0f, bob), cell * sc, cell * sc, alpha)
    if (c.power != 0 && c.tile != BloomSwap.BLOOM) withTransform({ scale(sc, sc, pos + Offset(0f, bob)) }) { skin.power(this, c.power, pos + Offset(0f, bob), cell * .9f, t + i * .13f) }
    if (c.tile == BloomSwap.BLOOM) rotate(t * 40f, pos) { for (k in 0 until 6) { val a = k * PI.toFloat() / 3; drawCircle(Color.White.copy(alpha = .5f * alpha), cell * .05f, pos + Offset(kotlin.math.cos(a), sin(a)) * cell * .44f * sc) } }
}

/** The goal kinds as small pictures for the goal card. */
internal fun DrawScope.drawBloomGoalIcon(kind: Int, skin: BloomSkin, c: Offset, s: Float, t: Float) {
    when (kind) {
        BloomSwap.COVER -> { skin.ground(this, Rect(c - Offset(s / 2, s / 2), Size(s, s)), true, 0, false); skin.tile(this, 3, c, s * .8f); skin.cover(this, 1, c, s, t) }
        BloomSwap.BLOCK -> skin.block(this, 1, c, s, 3)
        BloomSwap.UNDER -> skin.ground(this, Rect(c - Offset(s / 2, s / 2), Size(s, s)), true, 1, false)
        in 0..5 -> skin.tile(this, kind, c, s)
        else -> {}
    }
}

// ==================== THE SCREEN ====================

/** The words a game uses for its pieces and blockers, and for winning and losing. */
internal class BloomWords(val kinds: List<String>, val cover: String, val block: String, val under: String, val winTitle: String, val lossTitle: String, val lossText: String) {
    fun goal(g: BloomGoal) = when (g.kind) { BloomSwap.COVER -> cover; BloomSwap.BLOCK -> block; BloomSwap.UNDER -> under; in 0..5 -> kinds[g.kind]; else -> "points" }
    /** The level's goal in one line, for its start. */
    fun line(s: BloomState): String = if (s.endless) "Swap to match three. Play as long as you like!" else
        s.goals.joinToString(", ", prefix = when (s.goals.firstOrNull()?.kind) { BloomSwap.COVER, BloomSwap.BLOCK, BloomSwap.UNDER -> "Clear "; else -> "Collect " }) { "${it.need} ${goal(it)}" }.let { val i = it.lastIndexOf(", "); if (i > 0) it.substring(0, i) + " and " + it.substring(i + 2) else it } + " in ${s.movesAtStart} moves"
}

@Composable
internal fun BloomGoalRow(s: BloomState, skin: BloomSkin, words: BloomWords) {
    // Three goals in a narrow card (a landscape side panel) shrink together rather than being cut off.
    BoxWithConstraints {
    val need = s.goals.size * 74f - 10f; val k = if (maxWidth.value.isFinite() && maxWidth.value < need) (maxWidth.value / need).coerceIn(.62f, 1f) else 1f
    Row(horizontalArrangement = Arrangement.spacedBy((10 * k).dp), verticalAlignment = Alignment.CenterVertically) {
        for (g in s.goals) {
            val left = BloomSwap.left(s, g)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((4 * k).dp), modifier = Modifier.semantics { contentDescription = "$left ${words.goal(g)} to go" }) {
                Box(Modifier.size((30 * k).dp)) {
                    Canvas(Modifier.fillMaxSize()) { drawBloomGoalIcon(g.kind, skin, center, size.minDimension, 0f) }
                    if (g.met) Canvas(Modifier.fillMaxSize()) { drawCircle(Look.Leaf, size.minDimension * .26f, Offset(size.width * .8f, size.height * .78f)); drawLine(Color.White, Offset(size.width * .7f, size.height * .78f), Offset(size.width * .78f, size.height * .86f), size.minDimension * .07f, StrokeCap.Round); drawLine(Color.White, Offset(size.width * .78f, size.height * .86f), Offset(size.width * .92f, size.height * .68f), size.minDimension * .07f, StrokeCap.Round) }
                }
                Text(if (g.met) "Done" else "$left", fontSize = (20 * k).sp, lineHeight = (22 * k).sp, fontWeight = FontWeight.Black, color = if (g.met) Look.Leaf else Look.Ink, maxLines = 1, softWrap = false)
            }
        }
    }
    }
}

@Composable
internal fun BloomIntro(text: String, show: Boolean, modifier: Modifier) {
    val k by animateFloatAsState(if (show) 1f else 0f, tween(if (show) 380 else 520))
    if (k < .01f) return
    Surface(modifier.graphicsLayer { alpha = k; translationY = (1f - k) * -18.dp.toPx() }, shape = RoundedCornerShape(22.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
        Text(text, Modifier.padding(horizontal = 16.dp, vertical = 9.dp), fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/**
 * A whole swap-three game: levels and endless, saving, tools, the end of a level. The game adds its look, a backdrop
 * behind the board, one tool of its own and the page that tool opens. [onWon] runs just before the win is recorded,
 * so whatever the level earns is kept even if the game is closed at once.
 */
@Composable
internal fun BloomPlay(
    game: VaultGame, state: TopGamesUiState, store: TopGamesStore, skin: BloomSkin, look: Int, words: BloomWords, endless: Boolean,
    backdrop: DrawScope.(t: Float, dark: Boolean) -> Unit, ownTool: @Composable (Modifier) -> Unit, onWon: (BloomState) -> Unit,
    page: @Composable BoxScope.() -> Unit
) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<BloomState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) && !BloomSwap.lost(it) && !BloomSwap.done(it) }
    var now by remember(session) { mutableStateOf(saved ?: BloomSwap.new(level, kotlin.random.Random.nextInt(1, 1_000_000), endless, look)) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val sparks = remember(session) { Sparks() }; val sprites = remember { MatchSprites() }
    val show = remember(session) { BloomShow() }; val dark = Look.dark
    var intro by remember(session) { mutableStateOf(true) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    LaunchedEffect(session) { delay(3800); intro = false }
    fun shout(s: String) { scope.launch { cheer = s; delay(1500); if (cheer == s) cheer = null } }
    fun restart() { store.playTap(); show.move = null; show.bad = false; show.hint = null; now = BloomSwap.new(level, kotlin.random.Random.nextInt(1, 1_000_000), endless, look); intro = true; scope.launch { delay(3200); intro = false } }

    fun settle(m: BloomMove) {
        val s = m.state
        if (m.shuffled) shout("Shuffled!")
        if (endless) { store.updateVaultBestScore(game, s.score); return }
        if (BloomSwap.done(s) && !finished) {
            finished = true; store.playClip("calm_win.wav", 0, .7f)
            scope.launch {
                // Moves to spare turn into a shower of points.
                delay(400); val stars = BloomSwap.stars(s)
                repeat(s.moves.coerceAtMost(10)) { now = now.copy(score = now.score + 60); store.playClip("wheel_note_${(it % 8) + 1}.wav", 0, .35f); delay(110) }
                now = s.copy(score = s.score + s.moves * 60)
                onWon(now); delay(700)
                store.recordVaultWin(game, now.score, words.winTitle, stars)
            }
        } else if (BloomSwap.lost(s) && !finished) {
            finished = true; scope.launch { delay(700); store.recordVaultLoss(game, words.lossTitle, words.lossText) }
        }
    }

    Box(Modifier.fillMaxSize()) {
    GameTable(
        ratio = { wide -> if (wide) 1.0f else .92f },
        top = { m, _ ->
            if (endless) GoalCard(m, "Endless  ·  Stage ${now.stage}", "${grouped(now.score)} points", ((now.score - BloomSwap.target(now.stage - 1).let { if (now.stage == 1) 0 else it }).toFloat() / (BloomSwap.target(now.stage) - if (now.stage == 1) 0 else BloomSwap.target(now.stage - 1))).coerceIn(0f, 1f), "${now.swaps}", "swaps")
            else GoalCard(m, "Level $level", null, null, "${now.moves}", "moves", low = now.moves <= 4) { BloomGoalRow(now, skin, words) }
        },
        tools = { m, wide ->
            ToolGrid(m, wide,
                { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", ready = !finished && !show.busy) { store.playClip("riddle_hint.wav", 0, .5f); show.hint = BloomSwap.hint(now); show.hintAt = show.t; if (!endless) now = now.copy(hints = now.hints + 1) } },
                { ownTool(it) },
                { ToolTile(it, Icons.Rounded.Refresh, "Restart", ready = !show.busy) { restart() } },
                { EndlessTool(it, store, game.id, endless, ready = !show.busy) })
        }
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            val t = show.t
            Canvas(Modifier.fillMaxSize()) { backdrop(t, dark) }
            BloomBoard(now, skin, store, sparks, show, finished, dark, sprites, "A board of ${now.w} by ${now.h} pieces. ${words.line(now)}. Drag a piece onto a neighbour to swap them.",
                onMove = { m -> now = m.state },
                onShown = { m -> settle(m) }, modifier = Modifier.fillMaxSize())
            SparkLayer(sparks, Modifier.fillMaxSize())
            BloomIntro(words.line(now), intro && !finished, Modifier.align(Alignment.TopCenter).padding(top = 8.dp, start = 12.dp, end = 12.dp))
            Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
        }
    }
    // The page between levels lies over the whole screen, so its button is never cut off.
    page()
    }
}
