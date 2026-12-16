package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val GPI = PI.toFloat()
private val Felt = Color(0xFF3FA34D)
private val FeltDeep = Color(0xFF2E8A3E)
private val GolfRail = Color(0xFFB9824F)

/** Where the course sits on the screen. Lying screens turn it so the tee is on the left. */
private class GolfLayout(size: Size) {
    val lying = size.width > size.height * 1.15f
    private val m = .11f
    val u = if (lying) min(size.width / (MiniGolf.L + 2 * m), size.height / (MiniGolf.W + 2 * m)) else min(size.width / (MiniGolf.W + 2 * m), size.height / (MiniGolf.L + 2 * m))
    val o = Offset((size.width - u * (if (lying) MiniGolf.L else MiniGolf.W)) / 2, (size.height - u * (if (lying) MiniGolf.W else MiniGolf.L)) / 2)
    fun at(x: Float, y: Float) = if (lying) Offset(o.x + (MiniGolf.L - y) * u, o.y + x * u) else Offset(o.x + x * u, o.y + y * u)
    fun back(p: Offset): Offset { val q = (p - o) / u; return if (lying) Offset(q.y, MiniGolf.L - q.x) else q }
    fun way(dx: Float, dy: Float) = if (lying) Offset(-dy, dx) else Offset(dx, dy)
    /** The turn of the picture in degrees, for things drawn upright on the course. */
    val turn = if (lying) -90f else 0f
}

private class GolfScene {
    var clock = 0f; var run: PuttRun? = null; var t = 0f; var heard = 0; var from = Offset.Zero
    var aim: Offset? = null; var preview: List<Pair<Float, Float>> = emptyList(); var hint: Pair<Float, Float>? = null
    var splash = -9f; var splashAt = Offset.Zero; var sink = -9f; var flag = 0f
    fun ball(s: GolfState): Pair<Float, Float> { val r = run ?: return s.x to s.y; val i = (t / MiniGolf.DT).toInt(); return r.path[i.coerceIn(0, r.path.lastIndex)] }
}

@Composable
internal fun MiniGolfGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { MiniGolfCourse(game, state, store, endless) }
}

@Composable
private fun MiniGolfCourse(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<GolfState>(store, game.id, session) { it.endless == endless && (endless || it.level == level) && !it.over && it.x >= 0f }
    var now by remember(session) { mutableStateOf(saved ?: MiniGolf.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    /** What the picture shows: the state before the putt that is rolling. */
    var shown by remember(session) { mutableStateOf(now) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val sparks = remember(session) { Sparks() }
    val scene = remember(session) { GolfScene() }; val clock = remember(session) { SportClock() }
    val hole = remember(shown.hole, shown.level, shown.seed) { MiniGolf.hole(shown.level, shown.seed, shown.hole, shown.endless) }
    val walls = remember(hole) { MiniGolf.walls(hole) }
    val show = remember(session) { Animatable(0f) }
    var note by remember(session) { mutableStateOf(if (now.hole == 0 && now.strokes == 0) "Pull back from the ball, then let go" else "") }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    var hints by remember(session) { mutableStateOf(3) }; var thinking by remember(session) { mutableStateOf(false) }
    val helps = !endless && level <= 3
    var size by remember { mutableStateOf(Size(1f, 1f)) }
    LaunchedEffect(shown.hole) { show.snapTo(0f); show.animateTo(1f, tween(650)) }

    fun putt(angle: Float, power: Float) {
        if (scene.run != null || finished || show.value < 1f) return
        val s = now; val run = MiniGolf.putt(hole, s.x, s.y, angle, power, scene.clock, walls); val next = MiniGolf.after(s, hole, run)
        scene.run = run; scene.t = 0f; scene.heard = 0; scene.hint = null; now = next; note = ""
        store.playClip("golf_putt.wav", 0, (.35f + power * .65f)); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            delay((run.path.size * MiniGolf.DT * 1000).toLong() + 60)
            val lay = GolfLayout(size); val strokes = s.strokes + 1
            when (run.end) {
                PuttEnd.CUP -> {
                    val par = hole.par; val word = when { strokes == 1 -> "Hole in one!"; strokes <= par - 2 -> "Eagle!"; strokes == par - 1 -> "Birdie!"; strokes == par -> "Par"; strokes == par + 1 -> "Bogey"; else -> "$strokes strokes" }
                    cheer = word; val good = strokes < par; val c = lay.at(hole.cup.first, hole.cup.second)
                    if (good) { store.playClip("crowd_clap.wav", gain = .35f); for (i in 0..3) sparks.burst(c, listOf(Color(0xFFFFD34D), Color.White, Color(0xFFFF6A8A), Color(0xFF6AD7FF))[i], lay.u * .08f, 9) }
                    else sparks.burst(c, Color.White, lay.u * .05f, 6)
                    if (strokes == 1) store.playEffect(FoleyEffect.SUGAR_WIN)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                PuttEnd.WATER -> note = if (next.hole != s.hole) "Picked up" else "In the water. One stroke added"
                else -> if (next.hole != s.hole) note = "Picked up after ${MiniGolf.most(hole.par)}"
            }
            if (endless) store.updateVaultBestScore(game, next.best)
            if (next.hole != s.hole) {
                if (next.over) { finished = true; delay(900)
                    val goal = MiniGolf.goal(next.level, next.parSoFar)
                    if (next.total <= goal) { cheer = "Round of ${next.total}"; delay(500); store.recordVaultWin(game, 100 + max(0, goal - next.total) * 40 + level * 10, "Round of ${next.total}!", MiniGolf.stars(next)) }
                    else store.recordVaultLoss(game, "${next.total} strokes", "The goal was $goal or fewer. Par for the round was ${next.parSoFar}")
                    return@launch }
                delay(1100); show.animateTo(0f, tween(380)); cheer = null; scene.run = null; shown = next
            } else { scene.run = null; shown = next; if (run.end == PuttEnd.WATER) scene.sink = -9f; delay(700); if (cheer != null) cheer = null }
        }
    }

    SportLoop(clock, true) { dt ->
        val c = scene; c.clock += dt; c.flag += dt
        val r = c.run ?: return@SportLoop
        c.t += dt; val i = (c.t / MiniGolf.DT).toInt().coerceAtMost(r.path.lastIndex)
        while (c.heard < i) { c.heard++; val k = c.heard
            if (k in r.hits) { val a = r.path[(k - 3).coerceAtLeast(0)]; val b = r.path[k]; store.playClip("golf_wall.wav", 0, (hypot(b.first - a.first, b.second - a.second) * 60f).coerceIn(.15f, .8f)) }
            if (k == r.splashAt) { c.splash = c.clock; c.splashAt = Offset(r.path[k].first, r.path[k].second); store.playClip("golf_splash.wav", gain = .7f) }
            if (r.end == PuttEnd.CUP && k == r.path.lastIndex - 10) { c.sink = c.clock; store.playClip("golf_cup.wav", gain = .8f) }
        }
    }

    SportTable(
        top = { m, _ ->
            val s = shown; val toPar = s.total - s.parSoFar
            if (endless) GoalCard(m, "Endless  ·  Hole ${s.hole + 1}  ·  Par ${hole.par}", "${s.points} points", badge = "${s.best}", badgeLabel = "best")
            else GoalCard(m, "Hole ${min(s.hole + 1, 9)} of 9  ·  Par ${hole.par}", hole.name.ifEmpty { "Hole ${s.hole + 1}" }, badge = if (toPar == 0) "E" else if (toPar > 0) "+$toPar" else "$toPar", badgeLabel = "to par", middle = { GolfCard(s) })
        },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", left = hints, ready = !thinking && scene.run == null && !finished) {
                if (hints <= 0) return@ToolTile; store.playTap(); thinking = true; val s = now
                scope.launch { val best = withContext(Dispatchers.Default) { MiniGolf.bestPutt(hole, s.x, s.y, scene.clock + 1.2f, 90, 9) }; scene.hint = best; hints--; thinking = false; note = "Follow the dotted line" }
            } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, scene.run == null) }) }, slim = .52f, broad = 1.5f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame().clipToBounds()) {
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = GolfLayout(size); val pic = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) { drawGolfPark(lay, hole, shown.hole * 7 + shown.seed) }; onDrawBehind { drawImage(pic, alpha = .25f + .75f * show.value) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Mini golf hole ${shown.hole + 1}, par ${hole.par}. Stroke ${shown.strokes + 1}. Pull back from the ball and let go to putt" }.pointerInput(session, hole) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); if (scene.run != null || finished) return@awaitEachGesture
                    val lay = GolfLayout(Size(size.width.toFloat(), size.height.toFloat())); val p = down.position; var angle = 0f; var power = 0f
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                        val d = lay.back(p) - lay.back(ch.position); val l = hypot(d.x, d.y); power = (l / .55f).coerceIn(0f, 1f); angle = atan2(d.y, d.x)
                        scene.aim = if (power > .03f) Offset(cos(angle) * power, sin(angle) * power) else null
                        scene.preview = if (power > .03f) MiniGolf.putt(hole, now.x, now.y, angle, power, scene.clock + .4f, walls).let { r -> val cut = if (helps) (r.hits.firstOrNull()?.let { it + 50 } ?: r.path.size) else (r.hits.firstOrNull() ?: r.path.size); r.path.take(cut.coerceAtMost((r.path.size * if (helps) .7f else .45f).toInt().coerceAtLeast(2))) } else emptyList()
                        if (!ch.pressed) break
                    }
                    scene.aim = null; scene.preview = emptyList()
                    if (power > .05f) putt(angle, power) else note = "Pull further back to putt"
                }
            }) {
                clock.frame; size = this.size; val lay = GolfLayout(size); val c = scene
                withAlpha(show.value) { drawGolfMoving(lay, hole, c, shown, now) }
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); if (cheer == null) NotePill(note, Alignment.BottomCenter)
        }
    }
}

private inline fun DrawScope.withAlpha(a: Float, block: DrawScope.() -> Unit) { if (a >= .999f) block() else drawContext.canvas.let { cv -> cv.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = a }); block(); cv.restore() } }

/** The scorecard of the round as nine small marks: gold under par, green on par, red over. */
@Composable
private fun GolfCard(s: GolfState) = Row(Modifier.fillMaxWidth().height(14.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
    for (i in 0 until 9) { val c = s.cards.getOrNull(i); val p = s.pars.getOrNull(i)
        val col = when { c == null || p == null -> if (i == s.hole) Look.Accent.copy(alpha = .5f) else Look.InkSoft.copy(alpha = .18f); c < p -> Color(0xFFF0B63C); c == p -> Color(0xFF3FA34D); else -> Color(0xFFE0566B) }
        Box(Modifier.size(if (i == s.hole) 13.dp else 11.dp).clip(CircleShape).background(col)) }
}

// ==================== DRAWING ====================

private val golfPath = Path()

private fun DrawScope.cellRect(lay: GolfLayout, c: Int, r: Int, inset: Float = 0f): Rect { val a = lay.at(c * MiniGolf.CELL + inset, r * MiniGolf.CELL + inset); val b = lay.at((c + 1) * MiniGolf.CELL - inset, (r + 1) * MiniGolf.CELL - inset); return Rect(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y)) }

/** The still part of a hole: the park, the felt, sand, water, slopes and the wooden borders. Baked once per hole. */
private fun DrawScope.drawGolfPark(lay: GolfLayout, h: GolfHole, seed: Int) {
    val r = Random(seed); val u = lay.u
    // A summer park: mown stripes, little flowers, round bushes.
    drawRect(Brush.verticalGradient(listOf(Color(0xFF7CC66A), Color(0xFF5DAE55), Color(0xFF4E9E4C))))
    val stripe = u * .14f; var y = -stripe; var k = 0; while (y < size.height) { if (k++ % 2 == 0) drawRect(Color.White.copy(alpha = .05f), Offset(0f, y), Size(size.width, stripe)); y += stripe }
    repeat(140) { val p = Offset(r.nextFloat() * size.width, r.nextFloat() * size.height); drawCircle(listOf(Color(0xFFFFF4C2), Color(0xFFFFB3C7), Color(0xFFFFFFFF), Color(0xFFFFD34D))[r.nextInt(4)].copy(alpha = .8f), u * (.004f + .004f * r.nextFloat()), p) }
    val cs = h.cells.map { lay.at((it.c + .5f) * MiniGolf.CELL, (it.r + .5f) * MiniGolf.CELL) }
    repeat(18) { val p = Offset(r.nextFloat() * size.width, r.nextFloat() * size.height); if (cs.none { (it - p).getDistance() < u * .30f }) { val br = u * (.05f + .05f * r.nextFloat()); drawCircle(Color.Black.copy(alpha = .16f), br, p + Offset(br * .25f, br * .35f)); for (j in 0..4) { val a = j * 1.26f; drawCircle(Color(0xFF2F7D3A).lit(.08f * (j % 3)), br * .62f, p + Offset(cos(a), sin(a)) * (br * .42f)) }; drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF7FC86A), Color(0xFF3E8F45)), p - Offset(br * .3f, br * .3f), br), br * .62f, p) } }
    // A soft shadow under the whole course, then the felt.
    for (c in h.cells) { val q = cellRect(lay, c.c, c.r, -.012f); drawRect(Color.Black.copy(alpha = .14f), q.topLeft + Offset(u * .012f, u * .02f), q.size) }
    for (c in h.cells) {
        val q = cellRect(lay, c.c, c.r)
        when (c.lie) {
            Lie.WATER -> { drawRect(Brush.linearGradient(listOf(Color(0xFF3FA7E0), Color(0xFF1F6FB8)), q.topLeft, q.bottomRight), q.topLeft, q.size)
                repeat(6) { val p = Offset(q.left + r.nextFloat() * q.width, q.top + r.nextFloat() * q.height); drawArc(Color.White.copy(alpha = .35f), 200f, 140f, false, p - Offset(u * .03f, u * .01f), Size(u * .06f, u * .02f), style = Stroke(u * .004f)) } }
            Lie.SAND -> { drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFF3DEA6), Color(0xFFE2C383)), q.center, q.width * .8f), q.topLeft, q.size); repeat(90) { drawCircle(Color(0xFFB89357).copy(alpha = .45f), u * .002f, Offset(q.left + r.nextFloat() * q.width, q.top + r.nextFloat() * q.height)) }
                repeat(4) { j -> drawArc(Color(0xFFC9A66A).copy(alpha = .6f), 0f, 180f, false, Offset(q.left + q.width * .1f, q.top + q.height * (.1f + .2f * j)), Size(q.width * .8f, q.height * .12f), style = Stroke(u * .003f)) } }
            else -> drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Felt.lit(.06f), Felt), q.center, q.width), q.topLeft, q.size)
        }
        if (c.lie == Lie.SLOPE) {
            val d = when (c.way) { 0 -> Offset(0f, -1f); 1 -> Offset(1f, 0f); 2 -> Offset(0f, 1f); else -> Offset(-1f, 0f) }.let { lay.way(it.x, it.y) }
            drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = .16f), Color.Black.copy(alpha = .18f)), q.center - d * (q.width / 2), q.center + d * (q.width / 2)), q.topLeft, q.size)
            for (j in -1..1) { val m = q.center + d * (q.width * .26f * j); val sd = Offset(-d.y, d.x); val w = q.width * .13f; golfPath.reset(); golfPath.moveTo((m - d * w * .6f + sd * w).x, (m - d * w * .6f + sd * w).y); golfPath.lineTo((m + d * w * .5f).x, (m + d * w * .5f).y); golfPath.lineTo((m - d * w * .6f - sd * w).x, (m - d * w * .6f - sd * w).y); drawPath(golfPath, Color.White.copy(alpha = .33f), style = Stroke(u * .008f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        }
        if (c.lie == Lie.WATER && c.way != 9) { // A wooden bridge across.
            val across = c.way % 2 == 0; val a = lay.at((c.c + (if (across) .32f else 0f)) * MiniGolf.CELL, (c.r + (if (across) 0f else .32f)) * MiniGolf.CELL); val b = lay.at((c.c + (if (across) .68f else 1f)) * MiniGolf.CELL, (c.r + (if (across) 1f else .68f)) * MiniGolf.CELL)
            val br = Rect(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y)); drawRect(Color.Black.copy(alpha = .25f), br.topLeft + Offset(u * .01f, u * .014f), br.size)
            val alongY = br.height > br.width; val n = 9
            for (j in 0 until n) { val f0 = j / n.toFloat(); val f1 = (j + .88f) / n; val pr = if (alongY) Rect(br.left, br.top + br.height * f0, br.right, br.top + br.height * f1) else Rect(br.left + br.width * f0, br.top, br.left + br.width * f1, br.bottom); drawRect(Brush.linearGradient(listOf(Color(0xFFC89A62), Color(0xFF9A6A3A)), pr.topLeft, pr.bottomRight), pr.topLeft, pr.size) }
            val rw = u * .010f; if (alongY) { drawRect(Color(0xFF7A4E28), br.topLeft, Size(rw, br.height)); drawRect(Color(0xFF7A4E28), Offset(br.right - rw, br.top), Size(rw, br.height)) } else { drawRect(Color(0xFF7A4E28), br.topLeft, Size(br.width, rw)); drawRect(Color(0xFF7A4E28), Offset(br.left, br.bottom - rw), Size(br.width, rw)) }
        }
    }
    // Faint mowing lines on the felt.
    for (c in h.cells) if (c.lie == Lie.GRASS || c.lie == Lie.POST || c.lie == Lie.MILL) { val q = cellRect(lay, c.c, c.r); drawRect(Color.White.copy(alpha = if ((c.c + c.r) % 2 == 0) .035f else 0f), q.topLeft, q.size) }
    // Tee mat.
    val tee = lay.at(h.tee.first, h.tee.second); val tw = u * .09f; drawRoundRect(Color(0xFF1F6B3A), tee - Offset(tw, tw * .55f), Size(tw * 2, tw * 1.1f), CornerRadius(tw * .2f)); drawRoundRect(Color.White.copy(alpha = .25f), tee - Offset(tw, tw * .55f), Size(tw * 2, tw * 1.1f), CornerRadius(tw * .2f), style = Stroke(u * .003f))
    // The cup: a dark hole with a white lip.
    val cup = lay.at(h.cup.first, h.cup.second); val cr = MiniGolf.CUP * u * .78f
    drawCircle(Color.Black.copy(alpha = .12f), cr * 1.9f, cup); drawCircle(Color.White, cr * 1.12f, cup); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF0E1A10), Color(0xFF26382A)), cup + Offset(cr * .3f, cr * .3f), cr * 1.2f), cr, cup)
    // Wooden borders, raised: a shadow on the felt, the side, the lit top.
    val ws = MiniGolf.walls(h); val bw = u * .020f
    for (w in ws) { val a = lay.at(w.ax, w.ay); val b = lay.at(w.bx, w.by); drawLine(Color.Black.copy(alpha = .28f), a + Offset(bw * .45f, bw * .75f), b + Offset(bw * .45f, bw * .75f), bw * 1.3f, StrokeCap.Round) }
    for (w in ws) { val a = lay.at(w.ax, w.ay); val b = lay.at(w.bx, w.by); drawLine(GolfRail.lit(-.30f), a + Offset(0f, bw * .25f), b + Offset(0f, bw * .25f), bw, StrokeCap.Round) }
    for (w in ws) { val a = lay.at(w.ax, w.ay); val b = lay.at(w.bx, w.by); drawLine(GolfRail, a, b, bw, StrokeCap.Round); drawLine(GolfRail.lit(.30f), a - Offset(0f, bw * .18f), b - Offset(0f, bw * .18f), bw * .3f, StrokeCap.Round) }
}

/** Posts, windmill, flag, ball and aim: everything that moves or stands up. */
private fun DrawScope.drawGolfMoving(lay: GolfLayout, h: GolfHole, c: GolfScene, shown: GolfState, now: GolfState) {
    val u = lay.u
    // Water shimmer.
    for (cell in h.cells) if (cell.lie == Lie.WATER) { val q = cellRect(lay, cell.c, cell.r); for (j in 0..2) { val y = q.top + q.height * ((c.clock * .07f + j * .33f + cell.c * .1f) % 1f); drawLine(Color.White.copy(alpha = .14f), Offset(q.left + q.width * .15f, y), Offset(q.left + q.width * (.45f + .3f * sin(c.clock + j)), y), u * .004f, StrokeCap.Round) } }
    // Posts: round bumpers striped red and white.
    for (cell in h.cells) if (cell.lie == Lie.POST) { val p = lay.at((cell.c + .5f) * MiniGolf.CELL, (cell.r + .5f) * MiniGolf.CELL); val pr = MiniGolf.CELL * .15f * u
        drawCircle(Color.Black.copy(alpha = .3f), pr, p + Offset(pr * .25f, pr * .4f)); drawCircle(Color(0xFFD8423A), pr, p); drawCircle(Color.White, pr * .72f, p); drawCircle(Color(0xFFD8423A), pr * .45f, p); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .55f), Color.Transparent), p - Offset(pr * .35f, pr * .4f), pr * .6f), pr, p) }
    // The splash where the ball went in.
    val sp = c.clock - c.splash; if (sp in 0f..1.2f) { val p = lay.at(c.splashAt.x, c.splashAt.y); for (j in 0..2) { val k = ((sp - j * .18f) / .9f).coerceIn(0f, 1f); if (k > 0f) drawCircle(Color.White.copy(alpha = .7f * (1f - k)), u * (.01f + .09f * k), p, style = Stroke(u * .006f)) } }
    // The ball.
    val r = c.run; val (bx, by) = c.ball(if (r != null) shown else now)
    val inWater = r != null && r.end == PuttEnd.WATER && c.t >= r.path.size * MiniGolf.DT
    val sunk = c.clock - c.sink
    if (!inWater) { val p = lay.at(bx, by); val br = MiniGolf.R * u * (if (sunk in 0f..2f) (1f - sunk * 3f).coerceIn(.0f, 1f) * .4f + .6f else 1f)
        if (!(sunk in .35f..2.5f && r != null)) drawGolfBall(p, br) }
    // Aim and hint.
    if (r == null) {
        c.hint?.let { (a, pw) -> val b = lay.at(now.x, now.y); val d = lay.way(cos(a), sin(a)); val n = (8 + pw * 16).toInt(); for (i in 1..n) drawCircle(Color(0xFFFFE27A).copy(alpha = .9f - .5f * i / n), u * .007f, b + d * (u * (.04f + .035f * i))) }
        val aim = c.aim; if (aim != null) {
            val b = lay.at(now.x, now.y); val pw = hypot(aim.x, aim.y); val d = lay.way(aim.x / pw, aim.y / pw)
            val col = lerp(Color(0xFF8CF0B0), Color(0xFFFF5A4A), pw)
            drawCircle(col.copy(alpha = .25f), u * (.04f + .05f * pw), b); drawArc(col, -90f, 360f * pw, false, b - Offset(u * .06f, u * .06f), Size(u * .12f, u * .12f), style = Stroke(u * .010f, cap = StrokeCap.Round))
            val pts = c.preview; for ((i, q) in pts.withIndex()) if (i % 10 == 0 && i > 0) drawCircle(Color.White.copy(alpha = .85f * (1f - i / pts.size.toFloat() * .7f)), u * .0065f, lay.at(q.first, q.second))
            // The putter, behind the ball.
            val back = b - d * (u * (.05f + .16f * pw)); val sd = Offset(-d.y, d.x)
            drawLine(Color.Black.copy(alpha = .25f), back + Offset(u * .01f, u * .015f) - sd * (u * .035f), back + Offset(u * .01f, u * .015f) + sd * (u * .035f), u * .018f, StrokeCap.Round)
            drawLine(Color(0xFF2B2F3A), back - sd * (u * .035f), back + sd * (u * .035f), u * .018f, StrokeCap.Round); drawLine(Color(0xFFB8C2D6), back - sd * (u * .03f) - d * (u * .004f), back + sd * (u * .03f) - d * (u * .004f), u * .005f, StrokeCap.Round)
            drawLine(Color(0xFF9AA4B8), back - d * (u * .008f), back - d * (u * .30f) + sd * (u * .04f), u * .008f, StrokeCap.Round)
        }
    }
    // The windmill: a red house with a dark way through and four turning sails.
    for (cell in h.cells) if (cell.lie == Lie.MILL) drawGolfMill(lay, cell, c.clock)
    // The flag waves over the cup unless the ball is close.
    val cup = lay.at(h.cup.first, h.cup.second); val near = hypot(bx - h.cup.first, by - h.cup.second) < .12f && r != null
    if (!near) { val pole = u * .26f; val top = cup + lay.way(0f, 0f) - Offset(0f, pole); drawLine(Color.Black.copy(alpha = .22f), cup, cup + Offset(pole * .45f, -pole * .1f), u * .008f, StrokeCap.Round)
        drawLine(Color(0xFFEDEDED), cup, top, u * .008f, StrokeCap.Round)
        golfPath.reset(); golfPath.moveTo(top.x, top.y); val wv = sin(c.flag * 5f) * u * .012f; golfPath.cubicTo(top.x + u * .05f, top.y + wv, top.x + u * .08f, top.y - wv, top.x + u * .12f, top.y + u * .03f + wv * .5f); golfPath.lineTo(top.x, top.y + u * .07f); golfPath.close(); drawPath(golfPath, Color(0xFFE8394A)) }
}

private fun DrawScope.drawGolfBall(p: Offset, r: Float) {
    drawCircle(Color.Black.copy(alpha = .30f), r * 1.05f, p + Offset(r * .35f, r * .55f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White, .6f to Color(0xFFF2F2EE), 1f to Color(0xFFBFC3C8), center = p - Offset(r * .35f, r * .4f), radius = r * 1.5f), r, p)
    for (j in 0 until 6) { val a = j * 1.05f; drawCircle(Color.Black.copy(alpha = .06f), r * .14f, p + Offset(cos(a), sin(a)) * (r * .55f)) }
}

private fun DrawScope.drawGolfMill(lay: GolfLayout, cell: GolfCell, t: Float) {
    val u = lay.u; val x0 = cell.c * MiniGolf.CELL; val y0 = cell.r * MiniGolf.CELL; val C = MiniGolf.CELL
    fun box(a: Float, b: Float, c: Float, d: Float): Rect { val p = lay.at(x0 + C * a, y0 + C * b); val q = lay.at(x0 + C * c, y0 + C * d); return Rect(min(p.x, q.x), min(p.y, q.y), max(p.x, q.x), max(p.y, q.y)) }
    val house = box(.12f, .28f, .88f, .72f); drawRect(Color.Black.copy(alpha = .3f), house.topLeft + Offset(u * .02f, u * .03f), house.size)
    val tunnel = box(.34f, .28f, .66f, .72f)
    for (side in listOf(box(.12f, .28f, .34f, .72f), box(.66f, .28f, .88f, .72f))) { drawRect(Brush.linearGradient(listOf(Color(0xFFE8574A), Color(0xFFB8352E)), side.topLeft, side.bottomRight), side.topLeft, side.size); drawRect(Color(0xFFFFE9C9).copy(alpha = .9f), side.topLeft, side.size, style = Stroke(u * .004f)) }
    drawRect(Color(0xFF2A1C14), tunnel.topLeft, tunnel.size)
    // A pointed roof across the top, seen from above as two slopes.
    val roof = box(.09f, .24f, .91f, .76f); val mid = roof.center
    golfPath.reset(); golfPath.moveTo(roof.left, roof.top); golfPath.lineTo(roof.right, roof.top); golfPath.lineTo(mid.x, mid.y); golfPath.close(); drawPath(golfPath, Color(0xFF6E4A2E).copy(alpha = .55f))
    golfPath.reset(); golfPath.moveTo(roof.left, roof.bottom); golfPath.lineTo(roof.right, roof.bottom); golfPath.lineTo(mid.x, mid.y); golfPath.close(); drawPath(golfPath, Color(0xFF8E623C).copy(alpha = .45f))
    // Sails, turning about the hub over the mouth of the way through.
    val hub = lay.at(x0 + C * .5f, y0 + C * .72f); val rot = t / MiniGolf.MILL_TURN * 2 * GPI + GPI / 2 - .13f * GPI / 2
    for (k in 0 until 4) { val a = rot + k * GPI / 2; val d0 = Offset(cos(a), sin(a)); val d = lay.way(d0.x, d0.y); val sd = Offset(-d.y, d.x); val len = C * .46f * u; val w = C * .085f * u
        val p0 = hub + d * (w * .4f); val p1 = hub + d * len
        drawLine(Color.Black.copy(alpha = .22f), p0 + Offset(u * .02f, u * .03f), p1 + Offset(u * .02f, u * .03f), w * 1.1f)
        golfPath.reset(); golfPath.moveTo((p0).x, p0.y); golfPath.lineTo((p1).x, p1.y); golfPath.lineTo((p1 + sd * w).x, (p1 + sd * w).y); golfPath.lineTo((p0 + sd * w).x, (p0 + sd * w).y); golfPath.close()
        drawPath(golfPath, Color(0xFFF7EBD3)); drawPath(golfPath, Color(0xFF6E4A2E), style = Stroke(u * .003f))
        for (j in 1..4) { val q = p0 + (p1 - p0) * (j / 5f); drawLine(Color(0xFF6E4A2E).copy(alpha = .7f), q, q + sd * w, u * .002f) }
        drawLine(Color(0xFF5A3A22), hub, p1, u * .006f, StrokeCap.Round) }
    drawCircle(Color(0xFF3A2516), C * .05f * u, hub); drawCircle(Color(0xFFE8C88A), C * .022f * u, hub)
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.guideHole(h: GolfHole, t: Float, aim: Offset?, ball: Pair<Float, Float>, mill: Float = t): GolfLayout {
    val lay = GolfLayout(size); drawGolfPark(lay, h, 3); val s = MiniGolf.new(1, 1, false).copy(x = ball.first, y = ball.second)
    val c = GolfScene(); c.clock = mill; c.flag = t; c.aim = aim; drawGolfMoving(lay, h, c, s, s); return lay
}

internal val MiniGolfGuide = listOf(
    GuidePage("Pull back and let go", "Drag back from the ball. The further you pull, the harder the putt. Let go to hit it.", 3.2f) { t, _ ->
        val h = MiniGolf.Made[0]; val k = glide(t, .3f, 1.6f); val shot = t > 1.9f
        val run = MiniGolf.putt(h, h.tee.first, h.tee.second, -GPI / 2, .52f); val i = if (shot) ((t - 1.9f) / MiniGolf.DT * 1.4f).toInt().coerceAtMost(run.path.lastIndex) else 0
        val lay = guideHole(h, t, if (!shot && k > .05f) Offset(0f, -.52f * k) else null, if (shot) run.path[i] else h.tee)
        if (!shot) { val b = lay.at(h.tee.first, h.tee.second); drawFinger(b + Offset(0f, lay.u * (.05f + .28f * k)), size.height * .14f, 1f, true) }
    },
    GuidePage("Bounce off the walls", "The wooden borders send the ball back at the same angle. Use them to get round corners.", 3.4f) { t, _ ->
        val h = MiniGolf.Made[1]; val run = MiniGolf.putt(h, h.tee.first, h.tee.second, -1.12f, .62f); val i = ((t - .3f).coerceAtLeast(0f) / MiniGolf.DT).toInt().coerceAtMost(run.path.lastIndex); guideHole(h, t, null, run.path[i])
    },
    GuidePage("Mind the windmill", "The sails close the way through now and then. Water costs a stroke; slopes and sand change the roll.", 3.2f) { t, _ ->
        guideHole(MiniGolf.Made[4], t, null, MiniGolf.Made[4].tee, t * 1.4f)
    },
    GuidePage("Fewer strokes win", "Each hole has a par. Finish the nine within the goal to clear the level. A hint shows a good line.", 3.0f) { t, _ ->
        val h = MiniGolf.Made[0]; val lay = guideHole(h, t, null, h.cup); val c = lay.at(h.cup.first, h.cup.second); val k = glide(t, .2f, .9f)
        for (j in 0 until 9) { val col = listOf(Color(0xFFF0B63C), Color(0xFF3FA34D), Color(0xFF3FA34D), Color(0xFFF0B63C), Color(0xFF3FA34D), Color(0xFFE0566B), Color(0xFF3FA34D), Color(0xFFF0B63C), Color(0xFF3FA34D))[j]; drawCircle(col, size.height * .022f * glide(t, .1f * j, .1f * j + .3f), Offset(size.width * (.18f + .08f * j), size.height * .86f)) }
        drawCircle(Color.White.copy(alpha = .5f * (1f - k)), lay.u * (.05f + .2f * k), c, style = Stroke(lay.u * .01f))
    }
)

internal fun DrawScope.drawMiniGolfCover() {
    val h = min(size.width, size.height) * .9f; val c = center
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF8BD27A), Color(0xFF3E8F45)), c - Offset(0f, h * .15f), h * .7f), h * .5f, c)
    val cup = c + Offset(h * .12f, -h * .10f); drawCircle(Color.Black.copy(alpha = .15f), h * .16f, cup); drawCircle(Color.White, h * .095f, cup); drawCircle(Color(0xFF16261A), h * .08f, cup)
    drawLine(Color.Black.copy(alpha = .2f), cup, cup + Offset(h * .12f, -h * .02f), h * .02f, StrokeCap.Round); drawLine(Color(0xFFEDEDED), cup, cup - Offset(0f, h * .36f), h * .022f, StrokeCap.Round)
    golfPath.reset(); val top = cup - Offset(0f, h * .36f); golfPath.moveTo(top.x, top.y); golfPath.cubicTo(top.x + h * .1f, top.y + h * .02f, top.x + h * .14f, top.y - h * .02f, top.x + h * .22f, top.y + h * .06f); golfPath.lineTo(top.x, top.y + h * .14f); golfPath.close(); drawPath(golfPath, Color(0xFFE8394A))
    val b = c + Offset(-h * .18f, h * .2f); drawGolfBall(b, h * .085f); for (i in 1..3) drawCircle(Color.White.copy(alpha = .35f - i * .08f), h * .02f, b + (cup - b) * (i * .2f))
    drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f))
}
