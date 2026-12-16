package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private class VolleyView {
    val dust = Motes(240); val flash = FloatArray(VolleyRules.COLS * VolleyRules.ROWS); var time = 0f; var lastHit = 0f; var step = 0f; var aim: Offset? = null; var shake = 0f
    fun step(dt: Float) { time += dt; dust.step(dt); for (i in flash.indices) flash[i] = max(0f, flash[i] - dt * 5f); step = max(0f, step - dt * 3.5f); shake = max(0f, shake - dt * 3f) }
}

/** Colour of a block: cool for small numbers, warm for big ones, measured against the turn. */
private fun volleyHue(v: Int, turn: Int): Float { val k = (v / max(1f, turn * 1.2f)).coerceIn(0f, 1.6f) / 1.6f; return (190f - 200f * k + 360f) % 360f }
private fun volleyBlock(v: Int, turn: Int, dark: Boolean) = Color.hsl(volleyHue(v, turn), if (dark) .62f else .58f, if (dark) .56f else .62f)

@Composable
internal fun BallVolleyGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { BallVolleyBoard(game, state, store, endless) }
}

@Composable
private fun BallVolleyBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<VolleyState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(VolleyRun(saved ?: VolleyRules.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { VolleyView() }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var turn by remember(session) { mutableIntStateOf(run.turn) }; var balls by remember(session) { mutableIntStateOf(run.count) }
    var fast by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var flying by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { turn; balls; run.toState() }
    fun shout(s: String) { scope.launch { cheer = s; delay(1000); if (cheer == s) cheer = null } }
    fun load(s: VolleyState) { run = VolleyRun(s); turn = s.turn; balls = s.balls; finished = false; flying = false; view.dust.clear(); clock.pause() }

    fun react() {
        for (e in run.events) when (e.event) {
            VolleyEvent.LAUNCH -> { flying = true; store.playClip("volley_launch.wav", 0, .55f) }
            VolleyEvent.HIT -> { val i = (e.y.toInt()) * VolleyRules.COLS + e.x.toInt(); if (i in view.flash.indices) view.flash[i] = 1f; if (view.time - view.lastHit > .035f) { view.lastHit = view.time; store.playClip("volley_hit.wav", min(12, e.count % 13), .4f) } }
            VolleyEvent.BREAK -> { val c = volleyBlock(e.count, run.turn, dark); val r = view.dust.rng; repeat(12) { val a = r.nextFloat() * 6.283f; val v = 1.5f + r.nextFloat() * 3.5f; view.dust.add(e.x + cos(a) * .3f, e.y + sin(a) * .3f, cos(a) * v, sin(a) * v - 1f, .07f + .08f * r.nextFloat(), .5f + .3f * r.nextFloat(), if (it % 3 == 0) Color.White else c, 9f, 0f, kind = 1, spin = 400f) }
                store.playClip("volley_break.wav", r.nextInt(5), .55f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            VolleyEvent.RING -> { store.playClip("volley_ring.wav", 0, .6f); val r = view.dust.rng; repeat(10) { val a = it * .628f; view.dust.add(e.x, e.y, cos(a) * 2.4f, sin(a) * 2.4f, .06f, .45f, Color(0xFF8CF5C8), 0f, 0f) } }
            VolleyEvent.WALL -> {}
            VolleyEvent.LAND -> {}
            VolleyEvent.STEP -> { flying = false; view.step = 1f; turn = run.turn; balls = run.count; store.playClip("arcade_bump.wav", -5, .25f); clock.pace = 1f
                if (endless && run.turn > best && best > 0 && run.turn == best + 1) shout("Past your best!") }
            VolleyEvent.KNOCK -> { view.shake = 1f; store.playClip("arcade_poof.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("The bottom row was knocked away") }
            VolleyEvent.WON -> { finished = true; flying = false; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("Board cleared!"); val s = run.toState(); scope.launch { delay(1200); store.recordVaultWin(game, s.points, "Level $level cleared!", VolleyRules.stars(s.knocks)) } }
            VolleyEvent.OVER -> { finished = true; flying = false; val n = run.turn; store.updateVaultBestScore(game, n); scope.launch { delay(1200); store.recordVaultLoss(game, if (n > best && best > 0) "A new best!" else "The blocks reached the floor", "You lasted $n turns with ${run.count} balls." + if (best > n) " Your best is $best." else "") } }
        }
        run.events.clear()
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(dt); if (run.flying) { val want = if (fast) 3f else if (run.flight > 4f) 2f else 1f; clock.pace += (want - clock.pace) * min(1f, dt * 3f) } }) { run.step(1f / VolleyRules.HZ) }

    val total = VolleyRules.rows(level)
    ArcadeTable(tall = .6f..0.74f, wide = .6f..0.9f,
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Turns" else "Turns  ·  Best ${max(best, turn)}", "$turn", if (best > 0) turn / best.toFloat() else null, "$balls", "balls")
            else GoalCard(m, "Level $level", if (turn < total) "Row $turn of $total" else "Clear the board", min(1f, turn / total.toFloat()), "$balls", "balls") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished && !flying) { store.playTap(); load(if (endless) VolleyRules.new(1, true, Random.nextInt(1, 1_000_000)) else VolleyRules.new(level, false, 0)) } },
            { ToolTile(it, Icons.Rounded.FastForward, "Faster", active = fast) { store.playTap(); fast = !fast } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished && !flying) }) }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .semantics { contentDescription = "Turn $turn, $balls balls. Touch and drag to aim above the launcher, let go to send the volley" }
            .pointerInput(session) { awaitEachGesture {
                val d = awaitFirstDown(); if (finished || run.flying) return@awaitEachGesture
                val u = min(size.width / VolleyRules.COLS.toFloat(), size.height / VolleyRules.H); val ox = (size.width - u * VolleyRules.COLS) / 2; val oy = (size.height - u * VolleyRules.H) / 2
                fun field(p: Offset) = Offset((p.x - ox) / u, (p.y - oy) / u)
                clock.go(); view.aim = field(d.position); d.consume()
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull() ?: break; if (!c.pressed) { val a = view.aim; view.aim = null; if (a != null && run.launch(a.x, a.y)) react(); break }; view.aim = field(c.position); c.consume() }
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawVolleyField(run, view, clock, dark, ink) }
            StartCard(clock, "Drag to aim", "Let go to send every ball", show = !finished && !flying && run.turn <= 3 && !clock.ran, at = BiasAlignment(0f, .55f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 60.dp)) { Cheer(cheer) }
    }
}

// ==================== DRAWING ====================

/** Follows the aim from the launcher, round the walls, to the first block it meets: the same bounces the balls will make. */
private fun volleyTrace(r: VolleyRun, a: Float, out: ArrayList<Offset>) {
    out.clear(); var x = r.launchX; var y = VolleyRules.H - VolleyRules.R; var dx = cos(a); var dy = -sin(a); out += Offset(x, y); var len = 0f; val rad = VolleyRules.R
    while (len < 9f) { x += dx * .05f; y += dy * .05f; len += .05f
        if (x < rad || x > VolleyRules.COLS - rad) { dx = -dx; out += Offset(x, y) }
        if (y < rad) { dy = -dy; out += Offset(x, y) }
        val c = x.toInt(); val row = y.toInt(); if (c in 0 until VolleyRules.COLS && row in 0 until VolleyRules.ROWS && r.at(c, row) > 0) break }
    out += Offset(x, y)
}
private val volleyPath = ArrayList<Offset>()

private fun DrawScope.drawVolleyField(r: VolleyRun, v: VolleyView, clock: GameClock, dark: Boolean, ink: TextMeasurer) {
    val u = min(size.width / VolleyRules.COLS, size.height / VolleyRules.H); val ox = (size.width - u * VolleyRules.COLS) / 2; val oy = (size.height - u * VolleyRules.H) / 2
    val k = if (clock.waiting) 1f else clock.blend; val t = v.time
    fun at(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
    // The court: deep ink at night, warm paper by day, with a faint grid of places.
    val top = if (dark) Color(0xFF1C1F3E) else Color(0xFFF3F1FF); val foot = if (dark) Color(0xFF2B2152) else Color(0xFFDCE2FA)
    drawRect(Brush.verticalGradient(listOf(top, foot)))
    for (row in 0 until VolleyRules.ROWS) for (c in 0 until VolleyRules.COLS) { val p = at(c + .5f, row + .5f); drawCircle(if (dark) Color.White else Color(0xFF5A5A9A), u * .035f, p, alpha = if (dark) .12f else .16f) }
    for (i in 0 until 3) drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf((if (dark) Color(0xFF6A4AE8) else Color(0xFFB8A8FF)).copy(alpha = .2f), Color.Transparent), at(VolleyRules.COLS * scatter(i, 3), VolleyRules.H * scatter(i, 4)), u * 4f), u * 4f, at(VolleyRules.COLS * scatter(i, 3), VolleyRules.H * scatter(i, 4)))
    // Danger line just above the floor.
    val danger = (0 until VolleyRules.COLS).any { r.at(it, VolleyRules.ROWS - 2) > 0 }
    val fl = oy + VolleyRules.ROWS * u
    drawLine(if (danger) Color(0xFFFF5A6A) else (if (dark) Color.White else Color(0xFF8A6A4A)), Offset(ox + u * .2f, fl), Offset(ox + VolleyRules.COLS * u - u * .2f, fl), u * .04f, alpha = if (danger) .55f + .3f * sin(t * 6f) else .18f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .2f, u * .16f)))
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, (if (dark) Color.Black else Color(0xFF8A6A4A)).copy(alpha = .12f)), oy + VolleyRules.H * u - u * .9f, oy + VolleyRules.H * u), Offset(0f, oy + VolleyRules.H * u - u * .9f), Size(size.width, u * .9f))
    val sh = if (v.shake > 0f) sin(t * 50f) * v.shake * u * .08f else 0f
    // Blocks and rings, sliding down a row as a new one comes.
    val slide = -v.step * v.step * u
    for (row in 0 until VolleyRules.ROWS) for (c in 0 until VolleyRules.COLS) { val value = r.at(c, row); if (value == 0) continue; val i = row * VolleyRules.COLS + c
        val p = at(c.toFloat(), row.toFloat()) + Offset(sh, slide)
        if (value < 0) { val m = p + Offset(u / 2, u / 2); val pulse = .5f + .5f * sin(t * 4f + c); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF8CF5C8).copy(alpha = .35f), Color.Transparent), m, u * .55f), u * .55f, m); drawCircle(Color(0xFF3DDC97), u * (.27f + .03f * pulse), m, style = Stroke(u * .07f)); drawCircle(Color.White, u * .09f, m); drawCircle(Color(0xFF3DDC97), u * .05f, m) ; continue }
        val g = VolleyRules.GAP * u / 2; val base = volleyBlock(value, r.turn, dark); val f = v.flash[i]; val col = lerp(base, Color.White, f * .5f); val pop = 1f + f * .05f
        val s = (u - 2 * g) * pop; val q = p + Offset(u / 2 - s / 2, u / 2 - s / 2); val cr = CornerRadius(u * .16f)
        drawRoundRect(Color.Black, q + Offset(0f, u * .06f), Size(s, s), cr, alpha = if (dark) .35f else .12f)
        drawRoundRect(Brush.verticalGradient(listOf(lerp(col, Color.White, .22f), col, lerp(col, Color.Black, .18f)), q.y, q.y + s), q, Size(s, s), cr)
        drawRoundRect(Color.White, q + Offset(s * .1f, s * .07f), Size(s * .8f, s * .16f), CornerRadius(s * .08f), alpha = .3f)
        drawRoundRect(lerp(col, Color.Black, .25f), q, Size(s, s), cr, style = Stroke(u * .025f), alpha = .5f)
        boardWords(ink, value.toString(), q + Offset(s / 2, s / 2 + u * .02f), (u / density) * (if (value >= 100) .3f else .36f), Color.White, shadow = true) }
    // The aim: dots that follow the bounce.
    v.aim?.let { a -> val ang = r.aim(a.x, a.y); if (ang != null) { volleyTrace(r, ang, volleyPath); var acc = 0f; for (j in 1 until volleyPath.size) { val p0 = volleyPath[j - 1]; val p1 = volleyPath[j]; val d = hypot(p1.x - p0.x, p1.y - p0.y); var s = (.32f - acc % .32f); while (s < d) { val q = p0 + (p1 - p0) * (s / d); val fade = 1f - (acc + s) / 9f; drawCircle(Color.White, u * .06f, at(q.x, q.y), alpha = .85f * fade); drawCircle(if (dark) Color(0xFF8CF5C8) else Color(0xFF3A7BD5), u * .04f, at(q.x, q.y), alpha = fade); s += .32f }; acc += d } } }
    // Balls with a short tail.
    for (b in r.balls) { val x = b.px + (b.x - b.px) * k; val y = b.py + (b.y - b.py) * k; val c = at(x, y); if (!b.home) { val back = Offset(b.vx, b.vy) * (-.018f * u); drawLine(Color.White, c, c + back, u * VolleyRules.R * 1.4f, StrokeCap.Round, alpha = .22f) }
        drawVolleyBall(c, u * VolleyRules.R, dark) }
    // The launcher waits on the floor with its number of balls.
    if (!r.flying && !r.done && !r.over) { val c = at(r.launchX, VolleyRules.H - VolleyRules.R); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .35f), Color.Transparent), c, u * .6f), u * .6f, c); drawVolleyBall(c, u * VolleyRules.R * 1.15f, dark)
        boardWords(ink, "${r.count}", c + Offset(0f, -u * .45f), (u / density) * .26f, if (dark) Color.White else Color(0xFF4A3A5A)) }
    v.dust.each { m -> val c = at(m.x, m.y); if (m.kind == 1) rotate(m.turn, c) { drawRect(m.color, c - Offset(m.r * u, m.r * u), Size(m.r * 2 * u, m.r * 2 * u), alpha = 1f - m.k) } else drawCircle(m.color, m.r * u, c, alpha = 1f - m.k) }
}

private fun DrawScope.drawVolleyBall(c: Offset, r: Float, dark: Boolean) {
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, if (dark) Color(0xFFDDE6FF) else Color(0xFFE8ECF4), if (dark) Color(0xFF9AA6D8) else Color(0xFFB0B8CC)), c - Offset(r * .35f, r * .4f), r * 1.4f), r, c)
    drawCircle(Color.Black, r, c, style = Stroke(r * .14f), alpha = if (dark) 0f else .12f)
}

// ==================== COVER AND GUIDE ====================

internal val BallVolleyCover: DrawScope.(TextMeasurer) -> Unit = { ink ->
    val w = size.width; val h = size.height; val u = min(w, h) / 5.2f; val ox = w / 2 - u * 2.5f; val oy = h * .12f
    val nums = listOf(listOf(3, 0, 7, 12, 0), listOf(0, 5, 0, -1, 9), listOf(2, 0, 0, 4, 0))
    for ((row, line) in nums.withIndex()) for ((c, value) in line.withIndex()) { val p = Offset(ox + c * u, oy + row * u)
        if (value < 0) { drawCircle(Color(0xFF3DDC97), u * .27f, p + Offset(u / 2, u / 2), style = Stroke(u * .07f)); continue }
        if (value == 0) continue; val col = volleyBlock(value, 8, false); val g = u * .05f
        drawRoundRect(Brush.verticalGradient(listOf(lerp(col, Color.White, .22f), col, lerp(col, Color.Black, .18f)), p.y, p.y + u), p + Offset(g, g), Size(u - 2 * g, u - 2 * g), CornerRadius(u * .16f))
        boardWords(ink, "$value", p + Offset(u / 2, u / 2), (u / density) * .38f, Color.White, shadow = true) }
    val l = Offset(w / 2 - u * .4f, h * .9f); val dir = Offset(.55f, -1f); for (j in 0 until 7) drawVolleyBall(l + dir * (u * (.15f + j * .38f)), u * .12f, false)
    drawVolleyBall(l, u * .16f, false); for (j in 1..6) drawCircle(Color(0xFF3A7BD5), u * .05f, l + Offset(-.55f, -1f) * (u * .42f * j), alpha = 1f - j / 7f)
}

private fun DrawScope.volleyDemo(): Pair<Float, Offset> { val dark = Look.dark; drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF1C1F3E), Color(0xFF2B2152)) else listOf(Color(0xFFF3F1FF), Color(0xFFDCE2FA)))); val u = min(size.width / 7f, size.height / 10.4f); return u to Offset((size.width - u * 7) / 2, (size.height - u * 10.4f) / 2) }

internal val BallVolleyGuide = arcadeGuide(
    GuidePage("Drag to aim", "Touch and drag. The dotted line shows how the balls will bounce. Let go to send them all.", 3f) { t, _ ->
        val (u, o) = volleyDemo(); val l = o + Offset(3.5f * u, 9.9f * u); val a = 1.0f + .4f * sin(t * 1.5f); val tip = l + Offset(cos(a), -sin(a)) * (u * 4f)
        for (j in 1..10) drawCircle(Color(0xFF3A7BD5), u * .06f, l + Offset(cos(a), -sin(a)) * (u * .5f * j), alpha = 1f - j / 11f)
        drawVolleyBall(l, u * .18f, Look.dark); drawFinger(tip, size.width * .16f, 1f, true)
    },
    GuidePage("Every touch counts", "Each touch takes one from a block's number. At nought it breaks.", 3f) { t, _ ->
        val (u, o) = volleyDemo(); val n = max(0, 5 - (t * 2f).toInt()); val p = o + Offset(2.5f * u, 3f * u)
        if (n > 0) { val col = volleyBlock(n, 4, Look.dark); drawRoundRect(col, p, Size(u * 2f, u * 2f), CornerRadius(u * .3f)) }
        val bx = o.x + 3.5f * u; val by = o.y + (5f + 2.5f * abs(sin(t * 3.1416f * 2f))) * u; drawVolleyBall(Offset(bx, by), u * .18f, Look.dark)
    },
    GuidePage("Rings add a ball", "Fly through a green ring and the next volley has one more ball.", 3f) { t, _ ->
        val (u, o) = volleyDemo(); val m = o + Offset(3.5f * u, 4f * u); if (t < 1.5f) drawCircle(Color(0xFF3DDC97), u * .5f, m, style = Stroke(u * .12f)); val y = 9f - t * 3f; drawVolleyBall(o + Offset(3.5f * u, y * u), u * .2f, Look.dark)
    },
    GuidePage("Keep them off the floor", "The blocks step down each turn. Clear the rows of a level; in Endless, last as long as you can.", 3f) { t, _ ->
        val (u, o) = volleyDemo(); val s = (t % 1.5f) / 1.5f; for (c in 0..6) if (c % 2 == 0) { val col = volleyBlock(c + 2, 6, Look.dark); drawRoundRect(col, o + Offset(c * u + u * .05f, (6f + s) * u), Size(u * .9f, u * .9f), CornerRadius(u * .16f)) }
        drawLine(Color(0xFFFF5A6A), o + Offset(0f, 9f * u), o + Offset(7f * u, 9f * u), u * .05f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .2f, u * .16f)))
    }
)
