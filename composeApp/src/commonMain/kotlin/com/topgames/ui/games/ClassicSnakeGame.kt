package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fence
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val OWN = "classic_snake__own"
@Serializable private data class SnakeOwn(val walls: Boolean = true, val skin: Int = 0)
private const val RIM = .62f

private class SnakeView {
    val line = SnakeLine(); val dust = Motes(120); val lumps = ArrayList<Float>(); val path = Path(); val scales = Path(); var time = 0f; var happy = 0f; var bends = 0; var slipX = 0f; var slipY = 0f; var popAt = -1; var popAge = 9f; var seen = -1; var fresh = 0f; var gulp = 9f
    fun step(r: SnakeRun, dt: Float) {
        time += dt; happy = max(0f, happy - dt); popAge += dt; gulp += dt; dust.step(dt); if (r.fruit != seen) { seen = r.fruit; fresh = 0f }; fresh = min(1f, fresh + dt * 3.4f)
        if (r.bends != bends) { bends = r.bends; slipX += r.slipX; slipY += r.slipY }; val k = exp(-16f * dt); slipX *= k; slipY *= k
        for (i in lumps.indices) lumps[i] += dt * (r.speed + 5f); lumps.removeAll { it > r.cells.size }
    }
}

@Composable
internal fun ClassicSnakeNewGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { ClassicSnakeBoard(game, state, store, endless) }
}

@Composable
private fun ClassicSnakeBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    var own by remember(session) { mutableStateOf(decodeSavedGame(store.loadGameJson(OWN), SnakeOwn.serializer()) ?: SnakeOwn()) }
    val saved = rememberSavedGame<SnakeState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(SnakeRun(saved ?: Snake.new(level, endless, Random.nextInt(1, 1_000_000), own.walls)).also { it.walls = own.walls }) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { SnakeView() }; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var eaten by remember(session) { mutableIntStateOf(run.eaten) }; var bumps by remember(session) { mutableIntStateOf(run.bumps) }; var points by remember(session) { mutableIntStateOf(run.points) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { eaten; bumps; run.toState() }
    fun shout(s: String) { scope.launch { cheer = s; delay(1200); if (cheer == s) cheer = null } }
    fun keep(o: SnakeOwn) { own = o; store.saveGameJson(OWN, session, GameSaveJson.encodeToString(SnakeOwn.serializer(), o)) }
    fun spray(cell: Int, c: Color, n: Int) { val r = view.dust.rng; repeat(n) { val a = r.nextFloat() * 6.28f; val v = 1f + 2.4f * r.nextFloat(); view.dust.add(cell % Snake.COLS + .5f, cell / Snake.COLS + .5f, cos(a) * v, sin(a) * v - 1f, .05f + .07f * r.nextFloat(), .45f + .3f * r.nextFloat(), if (it % 4 == 0) Color.White else c, 5f) } }

    fun react() {
        for (e in run.events) when (e.event) {
            SnakeEvent.TURN -> store.playClip("arcade_turn.wav", 0, .35f)
            SnakeEvent.EAT -> { eaten = run.eaten; points = run.points; store.playClip("arcade_bite.wav", listOf(0, 2, 4, 5, 7)[eaten % 5], .9f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); spray(e.cell, SnakeJuice[e.kind], 12); view.happy = .8f; view.gulp = 0f; view.popAt = e.cell; view.popAge = 0f; view.lumps += .2f; if (!endless && run.goal - eaten == 1) shout("One more!") else if (endless && eaten % 10 == 0) shout("$eaten fruits!") }
            SnakeEvent.GOLD -> { points = run.points; store.playClip("arcade_bite.wav", 0, .7f); store.playClip("arcade_gem.wav", 0, .9f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); spray(e.cell, SnakeJuice[5], 22); view.happy = 1.5f; view.gulp = 0f; view.popAt = e.cell; view.popAge = 0f; shout("Golden apple!") }
            SnakeEvent.BUMP -> { bumps = run.bumps; store.playEffect(FoleyEffect.CUSHION_THUD); haptic.performHapticFeedback(HapticFeedbackType.LongPress); spray(run.cells[0], Color(0xFFFFE27A), 7); if (!endless) shout("Oops! Swipe another way") }
            SnakeEvent.SLIP -> { store.playClip("arcade_poof.wav", 0, .8f); spray(e.cell, Color(0xFFEFE9F7), 14) }
            SnakeEvent.SHED -> { points = run.points; view.lumps.clear(); store.playEffect(FoleyEffect.SUGAR_SPECIAL); view.happy = 2f; shout("A fresh new skin!") }
            SnakeEvent.WON -> { finished = true; view.happy = 5f; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Yummy!"); val s = run.toState(); scope.launch { delay(900); store.recordVaultWin(game, s.points, "All fruit eaten!", Snake.stars(s.bumps)) } }
            SnakeEvent.OVER -> { finished = true; val p = run.points; store.updateVaultBestScore(game, p); scope.launch { delay(1000); store.recordVaultLoss(game, if (p > best && best > 0) "A new best!" else "Well played!", "${grouped(p)} points and ${run.eaten} fruits." + if (best > p) " Your best is ${grouped(best)}." else "") } }
        }
        run.events.clear()
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(run, dt) }) { run.step(1f / 120f) }
    // While it waits for the first touch the fruit still pops up.
    LaunchedEffect(run, clock.waiting) { if (clock.waiting) clock.still { dt -> view.step(run, dt); view.fresh < 1f } }
    fun turn(d: Int) { if (finished) return; clock.go(); run.turn(d); react() }

    val land = if (endless) 0 else (level - 1) / 2; val goal = run.goal
    GameTable(ratio = { (Snake.COLS + RIM * 2) / (Snake.ROWS + RIM * 2) },
        top = { m, _ -> if (endless) GoalCard(m, "$eaten fruits eaten", grouped(points), if (best > 0) points / best.toFloat() else null, if (best > 0) grouped(best) else null, if (best > 0) "best" else "") else GoalCard(m, "Level $level", "$eaten of $goal fruits", eaten / goal.toFloat(), "$bumps", if (bumps == 1) "bump" else "bumps") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Fence, "Hedge", active = own.walls, ready = !finished) { store.playTap(); keep(own.copy(walls = !own.walls)); run.walls = own.walls } },
            { ToolTile(it, Icons.Rounded.Palette, "Colour", ready = !finished) { store.playTap(); val open = SnakeSkins.indices.filter { i -> SnakeSkins[i].openAt <= level }; if (open.size < 2) store.showToast("New colours open from level 3") else { val n = open[(open.indexOf(own.skin) + 1).mod(open.size)]; keep(own.copy(skin = n)); shout(SnakeSkins[n].name) } } },
            { ToolTile(it, Icons.Rounded.Replay, "Restart", ready = !finished) { store.playTap(); clock.pause(); run = SnakeRun(Snake.new(level, endless, Random.nextInt(1, 1_000_000), own.walls)); eaten = 0; bumps = 0; points = 0; view.lumps.clear(); view.dust.clear() } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(26.dp); val l = snakeLand(land, dark)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> val t = when (k) { in UpKeys -> 0; in RightKeys -> 1; in DownKeys -> 2; in LeftKeys -> 3; else -> -1 }; if (t >= 0) { if (d) turn(t); true } else if (k == Key.Spacebar) { if (d) { if (clock.waiting) clock.go() else clock.pause() }; true } else false }
            .semantics { contentDescription = "A garden with your snake. $eaten fruits eaten. Swipe to turn" }
            .pointerInput(session) { awaitPointerEventScope { var from = Offset.Zero; var first = Offset.Zero; var moved = false; var fresh = false; val far = 15.dp.toPx(); while (true) { val c = awaitPointerEvent().changes.firstOrNull() ?: continue
                if (c.changedToDown()) { from = c.position; first = from; moved = false; fresh = clock.waiting; clock.go(); c.consume() } else if (c.pressed) { val d = c.position - from; if (max(abs(d.x), abs(d.y)) > far) { moved = true; from = c.position; turn(if (abs(d.x) > abs(d.y)) (if (d.x > 0) 1 else 3) else (if (d.y > 0) 2 else 0)) }; c.consume() }
                else if (c.previousPressed && !moved && (c.position - first).getDistance() >= far) {
                    // A fast flick may have no intermediate move event.
                    val d = c.position - first
                    turn(if (abs(d.x) > abs(d.y)) (if (d.x > 0) 1 else 3) else (if (d.y > 0) 2 else 0))
                    c.consume()
                } else if (c.previousPressed && !moved && !fresh && (c.position - first).getDistance() < far) { val u = size.width / (Snake.COLS + RIM * 2); val h = run.cells[0]; val hx = (h % Snake.COLS + .5f + RIM) * u; val hy = (h / Snake.COLS + .5f + RIM) * u; if (run.dizzy) { val d = c.position - Offset(hx, hy); turn(if (abs(d.x) > abs(d.y)) (if (d.x > 0) 1 else 3) else (if (d.y > 0) 2 else 0)) } else if (run.dir % 2 == 1) turn(if (c.position.y < hy) 0 else 2) else turn(if (c.position.x < hx) 3 else 1) } } } }
        ) {
            val garden = run.garden; val walls = own.walls
            Canvas(Modifier.fillMaxSize().graphicsLayer {}) { val u = size.width / (Snake.COLS + RIM * 2); drawSnakeGarden(garden, walls, l, dark, u, Offset(RIM * u, RIM * u), if (endless) 1 else level) }
            Canvas(Modifier.fillMaxSize().graphicsLayer {}) { clock.frame; val u = size.width / (Snake.COLS + RIM * 2); drawSnakeScene(run, view, clock, SnakeSkins[own.skin.coerceIn(0, SnakeSkins.lastIndex)], u, Offset(RIM * u, RIM * u), dark) }
            StartCard(clock, "Swipe to start", "Eat the fruit and mind the hedge".let { if (walls) it else "Eat the fruit, mind your tail" }, show = !finished, at = androidx.compose.ui.BiasAlignment(0f, -.35f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 36.dp)) { Cheer(cheer) }
    }
}

/** Follows the squares of the snake, in one long line that may leave the garden and come in on the other side. */
private fun SnakeView.trace(r: SnakeRun, f: Float) {
    line.clear(); var x = r.cells[0] % Snake.COLS + .5f; var y = r.cells[0] / Snake.COLS + .5f
    for (i in r.cells.indices) { val from = if (i == 0) f else 1f; val to = if (i == r.cells.lastIndex) (if (r.still) 1f else f) else 0f; val n = 9; for (q in 0..n) { val t = from + (to - from) * q / n; if (from < to) break; var px = x + r.px(i, t); var py = y + r.py(i, t); if (i == 0 || i == 1) { val d = (if (i == 0) f - t else f + 1 - t); val k = (1f - d / .9f).coerceIn(0f, 1f); px += slipX * k; py += slipY * k }; line.add(px, py) }; val e = r.entry(i); x -= Snake.DX[e]; y -= Snake.DY[e] }
}

private fun DrawScope.drawSnakeScene(r: SnakeRun, v: SnakeView, clock: GameClock, skin: SnakeSkin, u: Float, o: Offset, dark: Boolean) {
    val w = Snake.COLS * u; val h = Snake.ROWS * u; val t = v.time; fun mid(c: Int) = o + Offset((c % Snake.COLS + .5f) * u, (c / Snake.COLS + .5f) * u)
    val f = if (r.moving && !clock.waiting) max(0f, r.f - (1f - clock.blend) * r.speed / 120f) else r.f; v.trace(r, f)
    if (r.fruit >= 0) { val k = if (v.fresh < 1f) 1.1f * easeIn(v.fresh, 0f, .7f) - .1f * easeIn(v.fresh, .7f, 1f) else 1f; if (k > .02f) drawSnakeFruit(r.kind, mid(r.fruit), u * 1.06f * k, t, v.path) }
    if (r.gold >= 0 && (r.goldFor > 10 || sin(t * 14f) > -.4f)) drawSnakeFruit(5, mid(r.gold), u * 1.08f, t, v.path)
    val head = Offset(v.line.x[0], v.line.y[0]); val aim = if (r.fruit >= 0) Offset(r.fruit % Snake.COLS + .5f, r.fruit / Snake.COLS + .5f) - head else Offset(1f, 0f); val near = aim.getDistance(); val gold = if (r.gold >= 0) (Offset(r.gold % Snake.COLS + .5f, r.gold / Snake.COLS + .5f) - head).getDistance() else 99f
    val mouth = if (v.gulp < .16f) 1f - v.gulp / .16f else ((1.7f - min(near, gold)) / 1.1f).coerceIn(0f, 1f); val flick = (t % 2.1f).let { if (it < .5f) sin(it / .5f * PI.toFloat()) else 0f }
    val look = SnakeLook(if (r.dizzy || r.over) 2 else if (v.happy > 0f) 1 else 0, if (r.dizzy || r.over) 0f else mouth, flick, (t % 3.3f) > 3.18f, aim / max(.4f, near), t)
    // Where it leaves the garden it comes in again opposite, so it is drawn once for every side it touches.
    var lx = 9e9f; var hx = -9e9f; var ly = 9e9f; var hy = -9e9f; for (i in 0 until v.line.n) { lx = min(lx, v.line.x[i]); hx = max(hx, v.line.x[i]); ly = min(ly, v.line.y[i]); hy = max(hy, v.line.y[i]) }
    fun shifts(lo: Float, hi: Float, n: Int): IntRange = kotlin.math.ceil(-(hi + .6f) / n).toInt()..kotlin.math.floor((n - (lo - .6f)) / n).toInt()
    val sx = if (lx > .2f && hx < Snake.COLS - .2f) 0..0 else shifts(lx, hx, Snake.COLS); val sy = if (ly > .2f && hy < Snake.ROWS - .2f) 0..0 else shifts(ly, hy, Snake.ROWS)
    if (sx.first == 0 && sx.last == 0 && sy.first == 0 && sy.last == 0) drawSnake(v.line, skin, u, o, look, v.lumps, v.path, v.scales) else clipRect(o.x - u * .1f, o.y - u * .1f, o.x + w + u * .1f, o.y + h + u * .1f) { for (a in sx) for (b in sy) drawSnake(v.line, skin, u, o + Offset(a * w, b * h), look, v.lumps, v.path, v.scales) }
    if (r.dizzy) for (d in 0..3) if (d != (r.entry(0) + 2) % 4 && !r.blocked(Snake.beside(r.cells[0], d, r.walls))) { val q = .85f + .14f * sin(t * 6f); val c = mid(r.cells[0]) + Offset(Snake.DX[d].toFloat(), Snake.DY[d].toFloat()) * (u * q); rotate(d * 90f, c) { drawCircle(Color.Black, u * .30f, c + Offset(0f, u * .04f), alpha = .22f); drawCircle(Color.White, u * .30f, c); v.path.rewind(); v.path.moveTo(c.x - u * .12f, c.y + u * .06f); v.path.lineTo(c.x, c.y - u * .09f); v.path.lineTo(c.x + u * .12f, c.y + u * .06f); drawPath(v.path, skin.deep, style = Stroke(u * .075f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
    if (v.popAge < .45f && v.popAt >= 0) { val a = v.popAge / .45f; drawCircle(Color.White, u * (.3f + .8f * a), mid(v.popAt), alpha = .8f * (1 - a), style = Stroke(u * .10f * (1 - a) + .5f)) }
    v.dust.each { m -> drawCircle(m.color, m.r * u * (1f - .4f * m.k), o + Offset(m.x, m.y) * u, alpha = 1f - m.k) }
}

// ==================== COVER AND GUIDE ====================

private fun snakeLine(points: Int, way: (Float) -> Offset): SnakeLine { val l = SnakeLine(); for (i in 0..points) { val p = way(i / points.toFloat()); l.add(p.x, p.y) }; return l }

internal val ClassicSnakeCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val bh = h * .86f; val bw = min(w * .86f, bh * 1.62f); val x0 = (w - bw) / 2; val y0 = (h - bh) / 2; val r = CornerRadius(bh * .13f); val l = snakeLand(0, Look.dark); val path = Path(); val u = bh / 4.4f
    drawRoundRect(Color.Black, Offset(x0, y0 + h * .03f), Size(bw, bh), r, alpha = .22f); clipPath(Path().apply { addRoundRect(RoundRect(Rect(x0, y0, x0 + bw, y0 + bh), r)) }) { drawRect(l.lawn, Offset(x0, y0), Size(bw, bh)); for (a in 0..8) for (b in 0..5) if ((a + b) % 2 == 0) drawRect(l.lawn2, Offset(x0 + a * u, y0 + b * u), Size(u, u)); for (i in 0 until 12) drawSnakeFlower(Offset(x0 + bw * scatter(i, 41), y0 + bh * scatter(i, 42)), u * .10f, l.petal[i % 3]) }
    drawRoundRect(Color.White, Offset(x0, y0), Size(bw, bh), r, style = Stroke(u * .08f), alpha = .6f)
    val s = snakeLine(190) { t -> val a = 1f - t; Offset(bw / u * (.10f + .66f * a), bh / u * (.50f + .27f * sin(a * 9.2f + 2.55f))) }; drawSnake(s, SnakeSkins[0], u * 1.1f, Offset(x0 - bw * .035f, y0 - bh * .05f), SnakeLook(1, .75f, eye = Offset(1f, 0f)), listOf(2.2f), path, Path()); drawSnakeFruit(0, Offset(x0 + bw * .91f, y0 + bh * .40f), u * 1.25f, .5f, path)
}

/** A small garden for the guide, [draw] gets the size of a square. */
private fun DrawScope.snakeDemo(land: Int = 0, block: (Float) -> Unit) { val u = size.width / 7f; val l = snakeLand(land, Look.dark); drawRect(l.lawn); for (a in 0..6) for (b in 0..6) if ((a + b) % 2 == 0) drawRoundRect(l.lawn2, Offset(a * u, b * u), Size(u, u), CornerRadius(u * .2f)); for (i in 0 until 7) drawSnakeFlower(Offset(size.width * scatter(i, 61), size.height * scatter(i, 62)), u * .08f, l.petal[i % 3]); block(u) }
/** The last [long] squares of a way that is made of straight lines with round bends. */
private fun wayLine(way: List<Offset>, at: Float, long: Float): SnakeLine { val l = SnakeLine(); var d = at; while (d > at - long) { val p = wayAt(way, d); l.add(p.x, p.y); d -= .06f }; return l }
private fun wayAt(way: List<Offset>, d: Float): Offset { if (d <= 0f) { val a = way[0]; val b = way[1]; return a + (a - b) / (b - a).getDistance() * -d }
    fun raw(q: Float): Offset { var left = q; for (i in 0 until way.lastIndex) { val n = (way[i + 1] - way[i]).getDistance(); if (left <= n || i == way.lastIndex - 1) return way[i] + (way[i + 1] - way[i]) * (left / n); left -= n }; return way.last() }
    // Averaging along the way rounds the corners.
    var s = Offset.Zero; for (i in -4..4) s += raw(max(0f, d + i * .11f)); return s / 9f }

internal val ClassicSnakeGuide = arcadeGuide(
    GuidePage("Swipe to turn", "Swipe anywhere and the snake turns that way. Arrow keys work too.", 3.2f) { t, _ -> snakeDemo(0) { u ->
        val rows = size.height / u; val low = rows * .62f; val way = listOf(Offset(0f, low), Offset(3.5f, low), Offset(3.5f, 1.1f), Offset(8.5f, 1.1f)); val p = Path(); val at = .6f + t * 2.4f; drawSnake(wayLine(way, at, 3.4f), SnakeSkins[0], u, Offset.Zero, SnakeLook(0, tongue = if (t % 1.2f < .4f) sin(t % 1.2f / .4f * PI.toFloat()) else 0f, eye = Offset(1f, 0f), time = t), emptyList(), p, Path())
        val q = easeIn(t, .65f, 1.05f); val q2 = easeIn(t, 1.9f, 2.3f); val tip = if (t < 1.5f) Offset(u * 5.3f, size.height * (.80f - .32f * q)) else Offset(u * (4.6f + 1.4f * q2), size.height * .66f); drawFinger(tip, u * 1.0f, 1f, t in .6f..1.1f || t in 1.85f..2.35f) } },
    GuidePage("Eat and grow", "Every fruit makes the snake longer. Golden apples are extra and do not stay for ever.", 3.4f) { t, _ -> snakeDemo(2) { u ->
        val y = size.height / u * .5f; val p = Path(); val at = t * 2.35f; val line = snakeLine(120) { k -> val d = at - k * (2.4f + .9f * easeIn(t, .9f, 1.6f) + .9f * easeIn(t, 2.0f, 2.7f)); Offset(d, y + .34f * sin(d * 1.5f)) }; val a = 2.2f; val b = 4.8f; if (at < a) drawSnakeFruit(2, Offset(a * u + u * .4f, (y + .34f * sin(a * 1.5f)) * u), u, t, p); if (at < b) drawSnakeFruit(5, Offset(b * u + u * .4f, (y + .34f * sin(b * 1.5f)) * u), u, t, p)
        val d = min(if (at < a) a - at else 9f, if (at < b) b - at else 9f); drawSnake(line, SnakeSkins[1], u, Offset.Zero, SnakeLook(if (d > 1.6f) 1 else 0, ((1.5f - d) / 1f).coerceIn(0f, 1f), eye = Offset(1f, 0f), time = t), listOf((at - a) * 2f, (at - b) * 2f).filter { it > 0f }, p, Path()) } },
    GuidePage("Do not bump", "Mind stones, the hedge and your own tail. After a bump simply swipe another way.", 3.4f) { t, _ -> snakeDemo(0) { u ->
        val y = size.height / u * .62f; val l = snakeLand(0, Look.dark); val p = Path(); drawSnakeRock(Offset(5f * u, y * u), u * 1.25f, l, p); val way = listOf(Offset(0f, y), Offset(4.05f, y), Offset(4.05f, -3f)); val at = if (t < 1.1f) .6f + t * 3.1f else if (t < 2.05f) 4.0f else 4.0f + (t - 2.05f) * 2.7f
        val dizzy = t in 1.1f..2.05f; drawSnake(wayLine(way, at, 3.3f), SnakeSkins[4], u, Offset(if (t in 1.1f..1.3f) u * .06f * sin(t * 70f) else 0f, 0f), SnakeLook(if (dizzy) 2 else 0, eye = Offset(1f, 0f), time = t), emptyList(), p, Path()); if (t in 1.4f..2.3f) drawFinger(Offset(u * 2.6f, size.height * (.92f - .34f * easeIn(t, 1.65f, 2.05f))), u, 1f, t > 1.6f) } },
    GuidePage("Open the hedge", "Switch the hedge off and the snake slips out on one side and comes back on the other.", 3.4f) { t, _ -> snakeDemo(3) { u ->
        val y = size.height / u * .5f; val p = Path(); val x = (t / 3.4f) * 7f + 3.2f; for (k in 0..1) { val o = x - k * 7f; drawSnake(snakeLine(90) { q -> val d = o - q * 3.4f; Offset(d, y + .25f * sin((d + k * 7f) * 1.7f)) }, SnakeSkins[2], u, Offset.Zero, SnakeLook(1, tongue = max(0f, sin(t * 5f)), eye = Offset(1f, 0f), time = t), emptyList(), p, Path()) }; for (s in 0..1) for (i in 0..5) drawLine(Color.White, Offset(if (s == 0) u * .10f else size.width - u * .10f, size.height * (i + .2f) / 6f), Offset(if (s == 0) u * .10f else size.width - u * .10f, size.height * (i + .7f) / 6f), u * .06f, StrokeCap.Round, alpha = .85f) } }
)
