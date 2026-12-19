package com.topgames.ui.games

import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.sqrt
import kotlin.random.Random

private const val PIf = PI.toFloat()
internal val PoolColours = listOf(Color(0xFFF8F4E8), Color(0xFFF6BE1D), Color(0xFF1F57C8), Color(0xFFDB2C35), Color(0xFF6A34A8), Color(0xFFF0781E), Color(0xFF15814C), Color(0xFF8C2231), Color(0xFF1B1A20))
private val You = Color(0xFF2F8FE8); private val Rival = Color(0xFFE5533D)
private fun ballColour(n: Int) = PoolColours[if (n > 8) n - 8 else n]

/** Where the table lies on the screen. Upright on a phone, on its side when there is width. All game places go through [at] and [back]. */
private class PoolLayout(size: Size, density: Float) {
    val lying = size.width > size.height * 1.15f
    val bar = 58f * density; private val rim = .118f; private val roomW = size.width - bar - 10f * density; private val roomH = size.height
    val u = if (lying) min(roomW / (Pool.L + rim * 2), roomH / (Pool.W + rim * 2)) else min(roomW / (Pool.W + rim * 2), roomH / (Pool.L + rim * 2))
    private val tw = u * ((if (lying) Pool.L else Pool.W) + rim * 2); private val th = u * ((if (lying) Pool.W else Pool.L) + rim * 2)
    val corner = Offset((size.width - bar - 10f * density - tw) / 2, (size.height - th) / 2); val table = Size(tw, th)
    val o = corner + Offset(rim * u, rim * u); val edge = rim * u
    fun at(x: Float, y: Float) = if (lying) Offset(o.x + (Pool.L - y) * u, o.y + x * u) else Offset(o.x + x * u, o.y + y * u)
    fun back(p: Offset): Offset { val q = (p - o) / u; return if (lying) Offset(q.y, Pool.L - q.x) else q }
    fun way(dx: Float, dy: Float) = if (lying) Offset(-dy, dx) else Offset(dx, dy)
    /** The pull bar with the small white ball for spin above it. */
    val barX = corner.x + tw + 10f * density + bar / 2; val spinAt = Offset(barX, corner.y + bar * .52f); val spinR = bar * .40f
    val pullTop = corner.y + bar * 1.16f; val pullEnd = corner.y + th - 4f * density; val pullLong = pullEnd - pullTop
}

/** Balls rolling on the screen now. Not saved: the result is already known. */
private class PoolScene(s: PoolState) {
    var table = Pool.table(s); var rolling = false; val sunk = HashMap<Int, Float>(); val sunkAt = HashMap<Int, Pair<Float, Float>>()
    var quiet = 0f; var since = 0f
    fun reset(s: PoolState) { val old = table.discs; table = Pool.table(s); for (i in 0..15) { val a = old[i]; val b = table.discs[i]; b.qw = a.qw; b.qx = a.qx; b.qy = a.qy; b.qz = a.qz }; sunk.clear(); sunkAt.clear() }
    init { val r = Random(s.seed); for (d in table.discs) { var a = r.nextFloat() - .5f; var b = r.nextFloat() - .5f; var c = r.nextFloat() - .5f; val w = .8f; val l = sqrt(a * a + b * b + c * c + w * w); a /= l; b /= l; c /= l; d.qw = w / l; d.qx = a; d.qy = b; d.qz = c } }
}

@Composable
internal fun PoolGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { PoolRoom(game, state, store, endless) }
}

@Composable
private fun PoolRoom(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<PoolState>>(store, game.id, session) { d -> (d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level)) && (d.solo ?: d.duo)?.xs?.size == 16 }
    fun seed() = Random.nextInt(1, 1_000_000)
    var solo by remember(session) { mutableStateOf(saved?.solo ?: Pool.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else seed(), endless, false)) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: Pool.new(1, seed(), true, true)) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    key(two) {
        PoolTable(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, two, endless, finished, state.dailyModeActive,
            onTwo = { if (it != two) { store.playTap(); two = it } },
            onEnd = { s ->
                val won = s.winner == 0
                if (!two && !endless) { finished = true; if (won) store.recordVaultWin(game, 100 + TableCup(level).bonus + (3 - s.fouls.coerceAtMost(3)) * 50 + level * 10, TableCup(level).win(), Pool.stars(s)) else store.recordVaultLoss(game, "The computer wins", if (s.why == 1) "The black goes last" else if (s.why == 2) "The black must not go down with a foul" else "A good frame. Play it again") }
                else { val a = s.won + if (won) 1 else 0; val b = s.lost + if (won) 0 else 1; val next = Pool.new(if (two) 1 else level + a, seed(), true, two, first = s.winner, from = s.copy(won = a, lost = b)); if (!two) store.updateVaultBestScore(game, a * 100); if (two) duo = next else solo = next }
            })
    }
}

private fun noteWords(n: PoolNote, me: Int, two: Boolean): String {
    val other = if (two) (if (me == 0) "Player 2" else "Player 1") else if (me == 0) "The computer" else "You"; val may = if (other == "You") "You may move the white" else "$other may move the white"
    return when (n) { PoolNote.FOUL_WHITE -> "The white went down. $may"; PoolNote.FOUL_NOTHING -> "No ball touched. $may"; PoolNote.FOUL_WRONG -> "Wrong ball first. $may"; PoolNote.FOUL_RAIL -> "No cushion touched. $may"; PoolNote.REBREAK -> "Black on the break. Set up again"; else -> "" }
}

@Composable
private fun PoolTable(game: VaultGame, store: TopGamesStore, now: PoolState, set: (PoolState) -> Unit, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (PoolState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember { Sparks() }
    val scene = remember { PoolScene(now) }; val clock = remember { SportClock(Pool.DT) }
    var shown by remember { mutableStateOf(now) }; var busy by remember { mutableStateOf(false) }; var rolling by remember { mutableStateOf(false) }
    var angle by remember { mutableStateOf(startAngle(now)) }; var power by remember { mutableStateOf(0f) }; var side by remember { mutableStateOf(0f) }; var follow by remember { mutableStateOf(0f) }
    var spinning by remember { mutableStateOf(false) }; var moving by remember { mutableStateOf(false) }; var note by remember { mutableStateOf(if (now.breaking && !two && now.turn == 0) "Pull the bar to break" else "") }; var cheer by remember { mutableStateOf<String?>(null) }
    val jab = remember { Animatable(0f) }; val show = remember { Animatable(0f) }; var ended by remember { mutableStateOf<PoolState?>(null) }
    LaunchedEffect(Unit) { show.animateTo(1f, tween(420)) }
    val latest by rememberUpdatedState(now)

    suspend fun awaitRack() {
        // onEnd replaces the state in the parent. Never reset to the finished rack.
        while (latest.winner >= 0) delay(16)
        shown = latest
        scene.reset(latest)
        angle = startAngle(latest)
    }
    fun shoot(shot: PoolShot) {
        if (busy && shown.turn == 0 || rolling) return
        busy = true; val before = latest
        scope.launch {
            val pull = power.coerceAtLeast(.15f)
            jab.snapTo(0f); jab.animateTo(1f, tween((110 - 50 * pull).toInt(), easing = FastOutLinearInEasing))
            val done = withContext(Dispatchers.Default) { Pool.play(before, shot) }
            scene.reset(before); Pool.strike(scene.table, shot); store.playClip("pool_cue_hit.wav", gain = .35f + .65f * shot.power)
            power = 0f; side = 0f; follow = 0f; scene.quiet = 0f; scene.since = 0f; note = ""
            val fresh = done.state; set(fresh); rolling = true; ended = if (fresh.winner >= 0) fresh else null
            while (rolling) delay(30)
            delay(120); val pots = done.potted.filter { it != 0 }
            shown = fresh; scene.reset(fresh)
            note = noteWords(done.note, before.turn, two); if (note.isNotEmpty()) store.playClip("sugar_no.wav", gain = .5f)
            if (before.plain < 0 && fresh.plain >= 0) { val mine = if (fresh.plain == 0) "plain" else "striped"; note = if (two) "Player 1 plays the $mine balls" else "You play the $mine balls" }
            if (done.note == PoolNote.REBREAK) { show.snapTo(0f); store.playClip("pool_rack.wav"); show.animateTo(1f, tween(420)) }
            if (pots.size > 1 && done.note == PoolNote.POTTED) { cheer = if (pots.size == 2) "Two at once!" else "Three at once!"; scope.launch { delay(1100); cheer = null } }
            angle = startAngle(fresh)
            if (fresh.winner >= 0) { val win = fresh.winner == 0 || two; if (win && (endless || two)) { for (i in 0..5) sparks.burst(Offset(200f + i * 90f, 500f), ballColour(1 + i), 70f, 12); store.playEffect(FoleyEffect.SUGAR_WIN) }; cheer = if (!endless && !two) null else if (two) "Player ${fresh.winner + 1} wins!" else if (fresh.winner == 0) "You win!" else "The computer wins"; delay(if (endless || two) 1700 else 180); onEnd(fresh); if (endless || two) { cheer = null; awaitRack(); show.snapTo(0f); store.playClip("pool_rack.wav"); show.animateTo(1f, tween(420)) } else return@launch }
            busy = false
        }
    }
    LaunchedEffect(Unit) { if (now.winner >= 0) { busy = true; delay(400); onEnd(now); if (endless || two) { awaitRack(); busy = false } } }

    // The computer looks at the table, turns the cue and plays.
    LaunchedEffect(shown, busy, finished) {
        if (two || busy || finished || shown.turn != 1 || shown.winner >= 0) return@LaunchedEffect
        val s = latest; val idea = withContext(Dispatchers.Default) { Pool.think(s) }
        delay(350)
        var at = s
        if (s.inHand && idea.ball >= 0) { val w = scene.table.discs[0]; val x0 = w.x; val y0 = w.y; val go = Animatable(0f); store.playClip("wood_piece_lift.wav", gain = .5f); go.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) { w.put(x0 + (idea.x - x0) * value, y0 + (idea.y - y0) * value); clock.frame++ }; at = Pool.place(s, idea.x, idea.y); set(at); shown = at.copy() ; scene.reset(at) }
        val from = angle; var by = (idea.shot.angle - from).mod(2 * PIf); if (by > PIf) by -= 2 * PIf
        val turn = Animatable(0f); turn.animateTo(1f, tween((380 + 260 * abs(by)).toInt().coerceAtMost(950), easing = FastOutSlowInEasing)) { angle = from + by * value }
        delay(160); turn.snapTo(0f); turn.animateTo(1f, tween(430, easing = FastOutSlowInEasing)) { power = idea.shot.power * value }
        delay(90); busy = true; shoot(idea.shot.copy(angle = angle))
    }

    SportLoop(clock, rolling || scene.sunk.isNotEmpty()) { dt ->
        if (rolling) {
            scene.table.step(dt) { what, p, _, v ->
                val loud = (v / 3.2f).coerceIn(0f, 1f)
                when (what) {
                    Touch.DISC -> if (v > .03f) { store.playClip("pool_ball_clack_hard.wav", if (loud > .5f) 0 else 1, .10f + .85f * loud); if (v > 2.5f) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    Touch.WALL -> if (v > .10f) store.playClip("pool_cushion_thud.wav", 0, .10f + .6f * loud)
                    Touch.POCKET -> { val i = scene.table.discs.indexOf(p); val h = Pool.Pockets.minBy { Pool.far(it.x, it.y, p.x, p.y) }; scene.sunk[i] = 0f; scene.sunkAt[i] = h.x to h.y; store.playClip("pool_pocket_drop.wav", gain = .5f + .5f * loud); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                }
            }
            scene.since += dt; val most = scene.table.discs.maxOf { if (it.live) it.speed else 0f }; clock.pace = if (scene.since > 2.5f && most < .45f) 2.2f else 1.1f
            if (scene.table.still && scene.sunk.values.all { it > .35f }) rolling = false
        }
        for (i in scene.sunk.keys.toList()) scene.sunk[i] = scene.sunk.getValue(i) + dt; if (!rolling) scene.sunk.keys.removeAll { scene.sunk.getValue(it) > .5f }
    }

    val free by rememberUpdatedState(!busy && !finished && shown.winner < 0 && (two || shown.turn == 0))
    SportTable(
        top = { m, _ ->
            val s = shown; val names = if (two) "Player 1" to "Player 2" else "You" to "Computer"
            fun tray(who: Int): @Composable () -> Unit = { BallTray(s, who, ink) }
            DuoCard(m, if (two) "Two players  ·  ${s.won} to ${s.lost}" else if (endless) "Endless  ·  ${s.won} to ${s.lost}" else TableCup(s.level).title,
                Side(names.first, "${s.left(0)}", s.turn == 0 && s.winner < 0, You, tray(0)), Side(names.second, "${s.left(1)}", s.turn == 1 && s.winner < 0, Rival, tray(1)))
        },
        tools = { m, wide -> DuoTools(m, wide, two, { if (!rolling) onTwo(it) }, if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && !rolling) }) },
        slim = .46f, broad = 2.0f
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = PoolLayout(size, density); val pic = bakeTable(lay, size, density, if (two || endless) 0 else TableCup(now.level).round); onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Pool table. ${if (shown.turn == 0) "Your turn" else "The other player's turn"}. ${shown.left(0)} of your balls left" }.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); if (!free) return@awaitEachGesture
                    val lay = PoolLayout(Size(size.width.toFloat(), size.height.toFloat()), density); val p = down.position; val w = scene.table.discs[0]; val white = lay.at(w.x, w.y)
                    val mode = when { (p - lay.spinAt).getDistance() < lay.spinR * 1.35f -> 1; p.x > lay.barX - lay.bar * .62f && p.y > lay.pullTop - lay.bar * .2f -> 2; latest.inHand && (p - white).getDistance() < maxOf(lay.u * Pool.R * 3f, 26.dp.toPx()) -> 3; else -> 0 }
                    var last = p; val start = angle; var turned = 0f; var moved = false; val s0 = side; val f0 = follow
                    if (mode == 1) spinning = true; if (mode == 3) { moving = true; store.playClip("wood_piece_lift.wav", gain = .5f) }
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); val q = ch.position; if ((q - p).getDistance() > 5.dp.toPx()) moved = true
                        when (mode) {
                            1 -> { val r = min(size.width, size.height) * .30f; var a = s0 + (q.x - p.x) / r; var b = f0 - (q.y - p.y) / r; val l = hypot(a, b); if (l > 1f) { a /= l; b /= l }; side = a; follow = b }
                            2 -> power = ((q.y - p.y) / (lay.pullLong * .62f)).coerceIn(0f, 1f)
                            3 -> { val b = lay.back(q); val s = Pool.place(latest, b.x, b.y); if (s !== latest) { set(s); w.put(s.xs[0], s.ys[0]); note = ""; clock.frame++ } }
                            else -> if (moved) { val a = atan2(last.y - white.y, last.x - white.x); val b = atan2(q.y - white.y, q.x - white.x); var d = b - a; if (d > PIf) d -= 2 * PIf; if (d < -PIf) d += 2 * PIf; if ((q - white).getDistance() > lay.u * Pool.R * 2) turned += d; angle = start + turned }
                        }
                        last = q; if (!ch.pressed) break
                    }
                    if (mode == 0 && !moved) { val b = lay.back(p); val near = (1..15).filter { latest.up(it) }.minByOrNull { hypot(latest.xs[it] - b.x, latest.ys[it] - b.y) }?.takeIf { hypot(latest.xs[it] - b.x, latest.ys[it] - b.y) < Pool.R * 1.8f }; val tx = near?.let { latest.xs[it] } ?: b.x; val ty = near?.let { latest.ys[it] } ?: b.y; angle = atan2(ty - w.y, tx - w.x); store.playTap() }
                    if (mode == 2) { if (power > .05f) shoot(PoolShot(angle, power, side, follow)) else power = 0f }
                    spinning = false; if (moving) { moving = false; store.playClip("wood_piece_place_heavy.wav", gain = .3f); angle = startAngle(latest) }
                }
            }) {
                clock.frame; val lay = PoolLayout(size, density); drawPoolBalls(lay, scene, shown, clock.blend, show.value, rolling, ink)
                val mineNow = shown.winner < 0 && !rolling && show.value >= 1f
                if (mineNow) drawAim(lay, scene, shown, angle, power, jab.value, jab.isRunning, moving, two || shown.turn == 0)
                if (latest.inHand && free && mineNow) { val c = lay.at(scene.table.discs[0].x, scene.table.discs[0].y); val r = lay.u * Pool.R * 1.75f; drawCircle(Color.White.copy(alpha = .9f), r, c, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * .5f, r * .35f)))) }
                drawPullBar(lay, if (rolling) 0f else power, free, side, follow)
                if (spinning) drawSpinBall(lay, side, follow)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); if (cheer == null) NotePill(note, androidx.compose.ui.BiasAlignment(-.35f, .80f))
        }
    }
}

/** Points the cue at something sensible, so the first look is useful. */
private fun startAngle(s: PoolState): Float = if (s.breaking) -PIf / 2 else Pool.towards(s)

@Composable
private fun BallTray(s: PoolState, who: Int, ink: TextMeasurer) = Canvas(Modifier.fillMaxWidth().height(17.dp)) {
    val r = min(size.height / 2, size.width / 14.5f) * .94f; val balls = if (s.plain < 0) emptyList() else if (s.plain == who) (1..7).toList() else (9..15).toList()
    for (i in 0 until 7) { val c = Offset(r + i * r * 2.12f, size.height / 2); val n = balls.getOrNull(i); drawCircle(Look.InkSoft.copy(alpha = .22f), r * .92f, c); if (n != null && s.up(n)) drawFlatBall(c, r, n) }
    if (s.plain >= 0 && s.left(who) == 0) { val c = Offset(r + 3 * r * 2.12f, size.height / 2); drawFlatBall(c, r, 8) }
}
private fun DrawScope.drawFlatBall(c: Offset, r: Float, n: Int) {
    val col = ballColour(n)
    if (n > 8) { drawCircle(PoolColours[0], r, c); drawRect(col, c - Offset(r * .86f, r * .5f), Size(r * 1.72f, r)) } else drawCircle(col, r, c)
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White.copy(alpha = .55f), .35f to Color.Transparent, 1f to Color.Black.copy(alpha = .40f), center = c - Offset(r * .35f, r * .4f), radius = r * 1.6f), r, c)
}

// ==================== DRAWING ====================

private fun woodGrain(d: DrawScope, at: Offset, size: Size, along: Boolean, rng: Random) = with(d) { repeat(16) { val k = rng.nextFloat(); val c = if (it % 2 == 0) Color(0xFF2A1008) else Color(0xFFD08A4E); if (along) drawLine(c.copy(alpha = .10f), Offset(at.x, at.y + size.height * k), Offset(at.x + size.width, at.y + size.height * (k + .05f * (rng.nextFloat() - .5f))), 1.2f) else drawLine(c.copy(alpha = .10f), Offset(at.x + size.width * k, at.y), Offset(at.x + size.width * (k + .05f * (rng.nextFloat() - .5f)), at.y + size.height), 1.2f) } }

/** The whole table, painted once: wood, brass corners, cushions, cloth under a lamp, pockets with leather. */
private fun bakeTable(lay: PoolLayout, size: Size, density: Float, round: Int): ImageBitmap = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) {
    val u = lay.u; val c = lay.corner; val t = lay.table; val rad = CornerRadius(u * .085f); val rng = Random(6)
    for (i in 6 downTo 1) drawRoundRect(Color.Black.copy(alpha = .055f), c + Offset(-i * 1.2f * density, (i * 1.1f) * density), Size(t.width + i * 2.4f * density, t.height + i * .6f * density), CornerRadius(u * .085f + i * density))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF9A5A30), Color(0xFF6B3519), Color(0xFF4A210E)), c, c + Offset(t.width, t.height)), c, t, rad)
    val e = lay.edge
    woodGrain(this, c, Size(t.width, e), true, rng); woodGrain(this, c + Offset(0f, t.height - e), Size(t.width, e), true, rng); woodGrain(this, c + Offset(0f, e), Size(e, t.height - 2 * e), false, rng); woodGrain(this, c + Offset(t.width - e, e), Size(e, t.height - 2 * e), false, rng)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE9B27C).copy(alpha = .75f), Color(0xFF3A170A).copy(alpha = .6f)), c.y, c.y + t.height), c + Offset(density, density), Size(t.width - 2 * density, t.height - 2 * density), rad, style = Stroke(1.6f * density))
    val cloth = when (round) {
        1 -> listOf(Color(0xFF2493BF), Color(0xFF12669B), Color(0xFF0A3C69))
        2 -> listOf(Color(0xFF8960B9), Color(0xFF603F93), Color(0xFF382453))
        else -> listOf(Color(0xFF22A06E), Color(0xFF168058), Color(0xFF0C553B))
    }
    // Cloth reaches under the cushions.
    val d = Pool.DEEP * u; val a = lay.o - Offset(d, d); val bed = Size(t.width - 2 * e + 2 * d, t.height - 2 * e + 2 * d)
    drawRect(Color(0xFF2A1208), a - Offset(u * .008f, u * .008f), Size(bed.width + u * .016f, bed.height + u * .016f))
    drawRect(com.topgames.ui.SafeBrush.radialGradient(0f to cloth[0], .55f to cloth[1], 1f to cloth[2], center = a + Offset(bed.width / 2, bed.height * .45f), radius = maxOf(bed.width, bed.height) * .62f), a, bed)
    repeat(2600) { val p = a + Offset(rng.nextFloat() * bed.width, rng.nextFloat() * bed.height); drawLine((if (it % 2 == 0) Color.White else Color.Black).copy(alpha = .035f), p, p + Offset(rng.nextFloat() * 3f * density, rng.nextFloat() * 1.2f * density), density * .8f) }
    val l0 = lay.at(0f, Pool.HeadY); val l1 = lay.at(Pool.W, Pool.HeadY); drawLine(Color.White.copy(alpha = .22f), l0, l1, 1.2f * density); drawCircle(Color.White.copy(alpha = .4f), u * .006f, lay.at(Pool.W / 2, Pool.HeadY)); drawCircle(Color.White.copy(alpha = .4f), u * .006f, lay.at(Pool.W / 2, Pool.L * .25f))
    // Cushions: a shadow on the cloth, the rubber, its lit top edge.
    for (q in Pool.Cushions) {
        fun path(dx: Float, dy: Float) = Path().apply { q.forEachIndexed { i, (x, y) -> val p = lay.at(x, y) + Offset(dx, dy); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
        drawPath(path(u * .010f, u * .014f), Color.Black.copy(alpha = .22f)); drawPath(path(0f, 0f), cloth[2])
        val p0 = lay.at(q[0].first, q[0].second); val p1 = lay.at(q[1].first, q[1].second); val mid = lay.at((q[2].first + q[3].first) / 2, (q[2].second + q[3].second) / 2); val far = (p0 + p1) / 2f
        val run = p1 - p0; val along = run / run.getDistance().coerceAtLeast(1f); val v = mid - far; val straight = v - along * (v.x * along.x + v.y * along.y)
        drawPath(path(0f, 0f), Brush.linearGradient(listOf(cloth[0], cloth[2]), far, far + straight)); drawLine(cloth[0].lit(.34f).copy(alpha = .65f), p0, p1, 1.5f * density, StrokeCap.Round)
    }
    // Pockets with a leather rim and brass.
    for ((i, p) in Pool.Pockets.withIndex()) {
        val m = lay.at(p.x, p.y); val r = u * (if (i == 2 || i == 3) .058f else .066f)
        drawCircle(Brush.linearGradient(listOf(Color(0xFFF6D894), Color(0xFF9B6A24), Color(0xFFE7BD6A)), m - Offset(r, r), m + Offset(r, r)), r * 1.30f, m); drawCircle(Color(0xFF1E130E), r * 1.14f, m)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.Black, .72f to Color(0xFF090605), 1f to Color(0xFF2C1C14), center = m + Offset(r * .1f, r * .14f), radius = r * 1.08f), r * 1.04f, m)
    }
    // Pearl marks on the wood.
    fun mark(x: Float, y: Float) { val p = lay.at(x, y); val r = u * .0085f; drawPath(Path().apply { moveTo(p.x, p.y - r * 1.5f); lineTo(p.x + r, p.y); lineTo(p.x, p.y + r * 1.5f); lineTo(p.x - r, p.y); close() }, Color(0xFFF3E6CC)) }
    val out = .083f; for (k in 1..3) { mark(Pool.W * k / 4, -out); mark(Pool.W * k / 4, Pool.L + out) }; for (k in listOf(1, 2, 3, 5, 6, 7)) { mark(-out, Pool.L * k / 8); mark(Pool.W + out, Pool.L * k / 8) }
}

/** Turns a point of the ball by the way it lies. */
private fun Disc.turned(x: Float, y: Float, z: Float): V3 {
    val tx = 2 * (qy * z - qz * y); val ty = 2 * (qz * x - qx * z); val tz = 2 * (qx * y - qy * x)
    return V3(x + qw * tx + qy * tz - qz * ty, y + qw * ty + qz * tx - qx * tz, z + qw * tz + qx * ty - qy * tx)
}

private val band = Path(); private val round = Path()
/** A ball seen from above, with its stripe and number where they really are after all that rolling. [way] maps table directions to the screen. */
internal fun DrawScope.drawPoolBall(c: Offset, r: Float, n: Int, d: Disc, label: TextLayoutResult?, way: (Float, Float) -> Offset) {
    val col = ballColour(n); val base = if (n == 0 || n > 8) PoolColours[0] else col
    drawCircle(base, r, c)
    if (n > 8) {
        val axis = d.turned(0f, 0f, 1f); val e1 = d.turned(1f, 0f, 0f); val e2 = d.turned(0f, 1f, 0f); val h = .50f; val k = .866f; val seg = 20
        round.rewind(); round.addOval(androidx.compose.ui.geometry.Rect(c - Offset(r, r), Size(r * 2, r * 2))); band.rewind()
        for (i in 0 until seg) {
            val a = i * 2 * PIf / seg; val b = (i + 1.06f) * 2 * PIf / seg; val p = e1 * cos(a) + e2 * sin(a); val q = e1 * cos(b) + e2 * sin(b)
            if ((p.z + q.z) / 2 < -.12f) continue
            fun put(v: V3) = way(v.x, v.y).let { c + it * r }
            val a1 = put(p * k + axis * h); val a2 = put(q * k + axis * h); val a3 = put(q * k * 1.15f); val a4 = put(q * k - axis * h); val a5 = put(p * k - axis * h); val a6 = put(p * k * 1.15f)
            band.moveTo(a1.x, a1.y); band.lineTo(a2.x, a2.y); band.lineTo(a3.x, a3.y); band.lineTo(a4.x, a4.y); band.lineTo(a5.x, a5.y); band.lineTo(a6.x, a6.y); band.close()
        }
        clipPath(round) { drawPath(band, col) }
    }
    if (n > 0) for (s in listOf(1f, -1f)) {
        val p = d.turned(s, 0f, 0f); if (p.z < .12f) continue
        val o = c + way(p.x, p.y) * (r * .88f); val w = way(p.x, p.y); val deg = atan2(w.y, w.x) * 180f / PIf; val rr = r * .46f
        withTransform({ rotate(deg, o); scale(p.z.coerceIn(.1f, 1f), 1f, o) }) { drawCircle(PoolColours[0], rr, o) }
        if (label != null && p.z > .3f) { val up = d.turned(0f, 0f, 1f); val v = way(up.x, up.y); val lie = atan2(v.x, -v.y) * 180f / PIf; withTransform({ rotate(deg, o); scale(p.z, 1f, o); rotate(lie - deg, o) }) { drawText(label, Color(0xFF17151C), o - Offset(label.size.width / 2f, label.size.height / 2f)) } }
    } else for (s in listOf(V3(1f, 0f, 0f), V3(-1f, 0f, 0f), V3(0f, 1f, 0f), V3(0f, -1f, 0f), V3(0f, 0f, 1f), V3(0f, 0f, -1f))) { val p = d.turned(s.x, s.y, s.z); if (p.z > .1f) { val o = c + way(p.x, p.y) * (r * .92f); val w = way(p.x, p.y); withTransform({ rotate(atan2(w.y, w.x) * 180f / PIf, o); scale(p.z, 1f, o) }) { drawCircle(Color(0xFFD84A55), r * .10f, o) } } }
    // Light from the upper left, a dark foot and the lamp mirrored on top.
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White.copy(alpha = .38f), .40f to Color.Transparent, .78f to Color.Black.copy(alpha = .16f), 1f to Color.Black.copy(alpha = .50f), center = c - Offset(r * .34f, r * .40f), radius = r * 1.5f), r, c)
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .95f), Color.White.copy(alpha = 0f)), c - Offset(r * .36f, r * .44f), r * .30f), c - Offset(r * .66f, r * .70f), Size(r * .60f, r * .50f))
    drawArc(Color.White.copy(alpha = .16f), 20f, 70f, false, c - Offset(r * .88f, r * .88f), Size(r * 1.76f, r * 1.76f), style = Stroke(r * .10f))
}

private fun DrawScope.labelFor(ink: TextMeasurer, n: Int, r: Float) = if (n == 0) null else ink.measure("${n}", TextStyle(fontSize = (r * (if (n > 9) .50f else .62f) / density).sp / fontScale, fontWeight = FontWeight.Black))

private fun DrawScope.drawPoolBalls(lay: PoolLayout, scene: PoolScene, s: PoolState, blend: Float, show: Float, rolling: Boolean, ink: TextMeasurer) {
    val r = lay.u * Pool.R; val discs = scene.table.discs
    fun spot(d: Disc) = if (rolling) lay.at(d.px + (d.x - d.px) * blend, d.py + (d.y - d.py) * blend) else lay.at(d.x, d.y)
    for (i in 0..15) { val d = discs[i]; if (!d.live) continue; val c = spot(d); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .50f), Color.Transparent), c + Offset(r * .42f, r * .55f), r * 1.35f), c + Offset(r * (.42f - 1.35f), r * (.55f - 1.2f)), Size(r * 2.7f, r * 2.4f), alpha = show) }
    for ((i, t) in scene.sunk) { if (t > .34f) continue; val d = discs[i]; val (hx, hy) = scene.sunkAt.getValue(i); val k = (t / .34f); val c = lay.at(d.x + (hx - d.x) * k.coerceAtMost(1f), d.y + (hy - d.y) * k.coerceAtMost(1f)); val rr = r * (1f - .35f * k); drawPoolBall(c, rr, i, d, null, lay::way); drawCircle(Color.Black.copy(alpha = (k * 1.1f).coerceIn(0f, 1f)), rr * 1.02f, c) }
    for (i in 0..15) { val d = discs[i]; if (!d.live) continue; val c = spot(d); val k = ((show * 1.5f) - i * .03f).coerceIn(0f, 1f); if (k <= 0f) continue; val rr = r * (1f + .5f * (1f - k)); drawPoolBall(c - Offset(0f, (1f - k) * r * 3f), rr, i, d, labelFor(ink, i, rr), lay::way) }
}

private fun DrawScope.drawAim(lay: PoolLayout, scene: PoolScene, s: PoolState, angle: Float, power: Float, jab: Float, jabbing: Boolean, moving: Boolean, mine: Boolean) {
    val w = scene.table.discs[0]; if (!w.live) return
    val c = lay.at(w.x, w.y); val dir = lay.way(cos(angle), sin(angle)); val r = lay.u * Pool.R; val thin = 1.7.dp.toPx()
    val one = lay.at(0f, 0f); val two = lay.at(Pool.W, Pool.L)
    if (mine && !moving) clipRect(min(one.x, two.x), min(one.y, two.y), max(one.x, two.x), max(one.y, two.y)) { scene.table.look(w, cos(angle), sin(angle))?.let { m ->
        val g = lay.at(m.x, m.y); val from = c + dir * (r * 1.15f); if ((g - c).getDistance() > r * 2) drawLine(Color.White.copy(alpha = .85f), from, g - dir * r, thin, StrokeCap.Round)
        drawCircle(Color.White.copy(alpha = .14f), r, g); drawCircle(Color.White.copy(alpha = .95f), r, g, style = Stroke(thin))
        val b = m.disc; if (b != null) {
            val i = scene.table.discs.indexOf(b); val black = s.plain >= 0 && s.left(s.turn) == 0; val fine = s.breaking || if (s.plain < 0) i != 8 else if (black) i == 8 else s.mine(i, s.turn)
            val full = -(m.nx * cos(angle) + m.ny * sin(angle)); val n = lay.way(-m.nx, -m.ny); val bc = lay.at(b.x, b.y)
            if (fine) { drawLine(Color(0xFFFFE27A), bc + n * (r * 1.1f), bc + n * (r * (1.4f + 7.5f * full)), thin * 1.25f, StrokeCap.Round); val tx = cos(angle) + m.nx * full; val ty = sin(angle) + m.ny * full; val l = hypot(tx, ty); if (l > .06f) { val q = lay.way(tx / l, ty / l); drawLine(Color.White.copy(alpha = .55f), g + q * r, g + q * (r * (1f + 5f * l)), thin, StrokeCap.Round) } }
            else { drawCircle(Color(0xFFE23B4E), r * .62f, g, style = Stroke(thin * 1.5f)); drawLine(Color(0xFFE23B4E), g - Offset(r * .42f, r * .42f), g + Offset(r * .42f, r * .42f), thin * 1.5f) }
        } else { val v = cos(angle) * m.nx + sin(angle) * m.ny; val q = lay.way(cos(angle) - 2 * v * m.nx, sin(angle) - 2 * v * m.ny); drawLine(Color.White.copy(alpha = .40f), g + q * r, g + q * (r * 5f), thin, StrokeCap.Round) }
    } }
    if (moving) return
    // The cue: it is pulled back with the bar and jabs forward.
    val back = r * (1.5f + 7.5f * power) * (if (jabbing) 1f - jab else 1f) + r * .3f; val tip = c - dir * (r + back); val long = lay.u * 1.18f; val butt = tip - dir * long; val side = Offset(-dir.y, dir.x); val w0 = r * .20f; val w1 = r * .46f
    val sh = Offset(r * .6f, r * .9f)
    fun taper(a: Float, b: Float, col: List<Color>) { val p = tip - dir * (long * a); val q = tip - dir * (long * b); val wa = w0 + (w1 - w0) * a; val wb = w0 + (w1 - w0) * b; val lit = if (side.x * -.6f + side.y * -.8f > 0) side else -side; val path = Path().apply { moveTo(p.x + side.x * wa, p.y + side.y * wa); lineTo(q.x + side.x * wb, q.y + side.y * wb); lineTo(q.x - side.x * wb, q.y - side.y * wb); lineTo(p.x - side.x * wa, p.y - side.y * wa); close() }; drawPath(path, Brush.linearGradient(col, p + lit * wb, p - lit * wb)) }
    drawLine(Color.Black.copy(alpha = .26f), tip + sh, butt + sh, w1 * 1.7f, StrokeCap.Round)
    taper(.012f, .56f, listOf(Color(0xFFFFE9BE), Color(0xFFE8BE7C), Color(0xFFA9763B))); taper(.56f, .60f, listOf(Color(0xFFFFF2C8), Color(0xFFD9A647), Color(0xFF8A5F1D))); taper(.60f, .97f, listOf(Color(0xFF8E4A3A), Color(0xFF4E1F1A), Color(0xFF230B0A))); taper(.70f, .86f, listOf(Color(0xFF5A6172), Color(0xFF2A2E3A), Color(0xFF13151C))); taper(.97f, 1f, listOf(Color(0xFF444444), Color(0xFF111111)))
    taper(.006f, .03f, listOf(Color.White, Color(0xFFEDE6D6), Color(0xFFB9AF98))); drawLine(Color(0xFF2C7FD0), tip - dir * (r * .02f), tip - dir * (r * .16f), w0 * 1.9f)
}

private fun DrawScope.drawPullBar(lay: PoolLayout, power: Float, ready: Boolean, side: Float, follow: Float) {
    val w = lay.bar * .70f; val x = lay.barX - w / 2; val y = lay.pullTop; val h = lay.pullLong; val dim = if (ready) 1f else .55f
    drawRoundRect(Color(0xFF1C1430).copy(alpha = .86f), Offset(x, y), Size(w, h), CornerRadius(w * .5f)); drawRoundRect(Color.White.copy(alpha = .28f), Offset(x, y), Size(w, h), CornerRadius(w * .5f), style = Stroke(1.5.dp.toPx()))
    val go = h * .62f * power; val inner = w * .66f; val top = y + w * .2f; val long = h - w * .4f
    if (power > .01f) drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF41D17C), Color(0xFFFFD045), Color(0xFFF2453D)), top, top + h * .62f), Offset(lay.barX - inner / 2, top), Size(inner, go + inner), CornerRadius(inner / 2), alpha = .9f)
    for (i in 1..5) drawLine(Color.White.copy(alpha = .35f * dim), Offset(x + w * .16f, top + h * .62f * i / 5), Offset(x + w * .34f, top + h * .62f * i / 5), 1.5.dp.toPx(), StrokeCap.Round)
    // A small cue standing in the slot.
    val cx = lay.barX; val t = top + go; val b = top + long - (h * .62f - go).coerceAtLeast(0f) * .0f; val end = min(y + h - w * .12f, t + long * .86f); if (b > 0) { val cw = w * .15f
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFFE9BE), Color(0xFFDCA961), Color(0xFF94642D)), cx - cw, cx + cw), Offset(cx - cw * .72f, t), Size(cw * 1.44f, (end - t) * .58f), CornerRadius(cw * .5f), alpha = dim)
        drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF8E4A3A), Color(0xFF3A1512)), cx - cw, cx + cw), Offset(cx - cw, t + (end - t) * .56f), Size(cw * 2, (end - t) * .44f), CornerRadius(cw * .5f), alpha = dim); drawRoundRect(Color(0xFF2C7FD0), Offset(cx - cw * .72f, t), Size(cw * 1.44f, cw * .7f), CornerRadius(cw * .3f), alpha = dim) }
    if (ready && power < .01f) for (i in 0..1) { val yy = top + h * (.40f + .05f * i); drawPath(Path().apply { moveTo(cx - w * .22f, yy); lineTo(cx, yy + w * .16f); lineTo(cx + w * .22f, yy) }, Color.White.copy(alpha = .85f - .3f * i), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    val s = lay.spinAt; val r = lay.spinR; drawCircle(Color(0xFF1C1430).copy(alpha = .86f), r * 1.2f, s); drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White, .6f to Color(0xFFF3EDDC), 1f to Color(0xFFB9B09A), center = s - Offset(r * .35f, r * .4f), radius = r * 1.6f), r, s, alpha = dim); drawCircle(Color(0xFFE0343F), r * .20f, s + Offset(side * r * .66f, -follow * r * .66f), alpha = dim)
}

private fun DrawScope.drawSpinBall(lay: PoolLayout, side: Float, follow: Float) {
    val r = min(size.width, size.height) * .30f; val c = lay.corner + Offset(lay.table.width / 2, lay.table.height / 2); drawRoundRect(Color.Black.copy(alpha = .42f), lay.corner, lay.table, CornerRadius(lay.u * .085f)); drawCircle(Color.Black.copy(alpha = .3f), r * 1.04f, c + Offset(r * .05f, r * .1f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White, .55f to Color(0xFFF6F0E0), 1f to Color(0xFFB4AA94), center = c - Offset(r * .35f, r * .4f), radius = r * 1.6f), r, c)
    for (k in listOf(.35f, .70f)) drawCircle(Color(0xFFB0A58E).copy(alpha = .6f), r * k, c, style = Stroke(1.5.dp.toPx())); drawLine(Color(0xFFB0A58E).copy(alpha = .6f), c - Offset(r * .8f, 0f), c + Offset(r * .8f, 0f), 1.2.dp.toPx()); drawLine(Color(0xFFB0A58E).copy(alpha = .6f), c - Offset(0f, r * .8f), c + Offset(0f, r * .8f), 1.2.dp.toPx())
    val p = c + Offset(side, -follow) * (r * .70f); drawCircle(Color.Black.copy(alpha = .25f), r * .13f, p + Offset(r * .01f, r * .03f)); drawSportBall(p, r * .12f, Color(0xFFE0343F))
}

// ==================== HOW TO PLAY AND COVER ====================

/** A corner of the cloth for the guide. */
private fun DrawScope.drawCloth() { drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF22A06E), Color(0xFF0E6546)), center, size.maxDimension * .7f)); val h = size.height * .07f; drawRect(Brush.verticalGradient(listOf(Color(0xFF8A4D28), Color(0xFF5A2B14)), 0f, h), size = Size(size.width, h)); drawRect(Brush.verticalGradient(listOf(Color(0xFF0B5238), Color(0xFF1C9266)), h, h * 1.8f), Offset(0f, h), Size(size.width, h * .8f)); drawLine(Color(0xFF5FD3A4).copy(alpha = .6f), Offset(0f, h * 1.8f), Offset(size.width, h * 1.8f), 1.5.dp.toPx()) }
private fun DrawScope.guideHole(c: Offset, r: Float) { drawCircle(Brush.linearGradient(listOf(Color(0xFFF6D894), Color(0xFF9B6A24)), c - Offset(r, r), c + Offset(r, r)), r * 1.25f, c); drawCircle(Color(0xFF0B0706), r * 1.08f, c) }
private fun DrawScope.guideBall(c: Offset, r: Float, n: Int, ink: TextMeasurer, roll: Float = 0f, dx: Float = 1f, dy: Float = 0f) { drawCircle(Color.Black.copy(alpha = .28f), r, c + Offset(r * .3f, r * .42f)); 
    // Lies with the number on top and upright, then rolls [roll] pixels towards (dx, dy). The ball's own axes are a quarter turn off the picture's.
    val a = roll / r / 2; val d = Disc(0f, 0f, 1f); val co = cos(a) * .7071f; val k = sin(a) * .7071f; val ax = dy; val ay = -dx
    d.qw = co + ax * k; d.qx = -ay * k; d.qy = ax * k - co; d.qz = ay * k
    drawPoolBall(c, r, n, d, labelFor(ink, n, r)) { x, y -> Offset(-y, x) } }
private fun DrawScope.guideCue(tip: Offset, dir: Offset, long: Float, r: Float) { drawLine(Color.Black.copy(alpha = .25f), tip + Offset(r * .5f, r * .7f), tip - dir * long + Offset(r * .5f, r * .7f), r * .6f, StrokeCap.Round); drawLine(Color(0xFFE8BE7C), tip, tip - dir * (long * .6f), r * .42f, StrokeCap.Round); drawLine(Color(0xFF5A241D), tip - dir * (long * .6f), tip - dir * long, r * .62f, StrokeCap.Round); drawLine(Color(0xFF2C7FD0), tip, tip - dir * (r * .2f), r * .44f) }

internal val PoolGuide = listOf(
    GuidePage("Turn the cue to aim", "Drag anywhere on the table. The ring shows where the white will touch, the yellow line where the ball goes.", 3.2f) { t, ink ->
        drawCloth(); val r = size.height * .075f; val hole = Offset(size.width * .86f, size.height * .20f); guideHole(hole, r * 1.5f); val ball = Offset(size.width * .60f, size.height * .42f); val w = Offset(size.width * .24f, size.height * .72f)
        val n = (hole - ball) / (hole - ball).getDistance(); val ghost = ball - n * (r * 2); val k = glide(t, .4f, 1.6f); val aim = ghost + Offset(r * 1.4f, r * 2.4f) * (1f - k); val dir = (aim - w) / (aim - w).getDistance()
        drawLine(Color.White.copy(alpha = .85f), w + dir * r, aim - dir * r, 2.dp.toPx()); drawCircle(Color.White, r, aim, style = Stroke(2.dp.toPx())); if (k > .95f) drawLine(Color(0xFFFFE27A), ball + n * r, hole - n * r, 3.dp.toPx(), StrokeCap.Round)
        guideBall(ball, r, 3, ink); guideBall(w, r, 0, ink); guideCue(w - dir * (r * 1.7f), dir, r * 12f, r); drawFinger(Offset(size.width * (.70f + .05f * (1 - k)), size.height * (.82f - .10f * k)), r * 2.1f, 1f - glide(t, 1.9f, 2.4f), t > .3f && t < 1.8f)
    },
    GuidePage("Pull the bar and let go", "The further you pull, the harder the shot. Push it back up if you change your mind.", 3.0f) { t, ink ->
        drawCloth(); val r = size.height * .075f; val pull = glide(t, .4f, 1.3f) * (if (t > 1.5f) 0f else 1f); val go = (t - 1.5f).coerceAtLeast(0f); val x = size.width * .30f + (go * size.width * .9f).coerceAtMost(size.width * .30f - r * 2); val x2 = size.width * .60f + (go - .30f).coerceAtLeast(0f) * size.width * .7f; val y = size.height * .52f
        if (x2 < size.width * .78f) guideBall(Offset(x2, y), r, 11, ink, x2 - size.width * .6f); guideBall(Offset(x, y), r, 0, ink, x - size.width * .3f); guideCue(Offset(size.width * .30f - r * (1.5f + 2.5f * pull) + (if (go > 0) r * .6f else 0f), y), Offset(1f, 0f), r * 12f, r)
        val bw = size.width * .09f; val o = Offset(size.width * .85f, size.height * .18f); val h = size.height * .66f; drawRoundRect(Color(0xFF1C1430).copy(alpha = .9f), o, Size(bw, h), CornerRadius(bw / 2)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF41D17C), Color(0xFFFFD045), Color(0xFFF2453D)), o.y, o.y + h), o + Offset(bw * .2f, bw * .2f), Size(bw * .6f, (h - bw * .4f) * (.14f + .66f * pull)), CornerRadius(bw * .3f)); drawFinger(o + Offset(bw * .5f, h * (.12f + .62f * glide(t, .4f, 1.3f))), r * 2.1f, 1f - glide(t, 1.5f, 1.9f), t > .3f && t < 1.5f)
    },
    GuidePage("Spin the white ball", "Drag on the small white ball. High makes it follow, low brings it back, the sides turn it off the cushion.", 3.4f) { t, ink ->
        drawCloth(); val r = size.height * .075f; val low = t < 1.7f; val u = if (low) t else t - 1.7f; val f = if (low) -1f else 1f; val y = size.height * .70f; val hit = size.width * .55f; val x = if (u < .6f) size.width * .25f + (hit - r * 2 - size.width * .25f) * glide(u, .1f, .6f).let { it * it } else hit - r * 2 + f * size.width * .20f * glide(u, .6f, 1.5f); val x2 = hit + size.width * .34f * glide(u, .6f, 1.4f)
        guideBall(Offset(x2, y), r, 5, ink, x2 - hit); guideBall(Offset(x, y), r, 0, ink, x - size.width * .25f); val c = Offset(size.width * .5f, size.height * .33f); val rr = size.height * .16f; drawCircle(Color.Black.copy(alpha = .25f), rr, c + Offset(rr * .08f, rr * .14f)); drawCircle(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White, Color(0xFFC9BFA8)), c - Offset(rr * .3f, rr * .4f), rr * 1.6f), rr, c); drawCircle(Color(0xFFE0343F), rr * .17f, c - Offset(0f, f * rr * .62f))
    },
    GuidePage("Pot your seven, then the black", "Your first ball decides: plain or striped. Clear all seven, then the black ball wins the frame.", 3.6f) { t, ink ->
        drawCloth(); val r = size.height * .072f; for (i in 0 until 7) { val gone = glide(t, .3f + i * .22f, .5f + i * .22f); if (gone < 1f) guideBall(Offset(size.width * (.17f + i * .11f), size.height * .42f + gone * r), r * (1f - gone), i + 1, ink) }
        val k = glide(t, 2.1f, 2.5f); guideBall(Offset(size.width * .5f, size.height * .70f), r * (1.2f + .25f * k), 8, ink); if (k > 0f) drawCircle(Color(0xFFFFE27A).copy(alpha = k), r * (1.7f + .25f * k), Offset(size.width * .5f, size.height * .70f), style = Stroke(3.dp.toPx()))
    }
)

internal fun DrawScope.drawPoolCover(ink: TextMeasurer) {
    val h = min(size.width * .86f, size.height * .86f); val c = center; val w = min(size.width * .86f, h * 1.55f); val o = c - Offset(w / 2, h / 2)
    drawRoundRect(Color.Black.copy(alpha = .28f), o + Offset(0f, h * .04f), Size(w, h), CornerRadius(h * .16f)); drawRoundRect(Brush.linearGradient(listOf(Color(0xFFA9683A), Color(0xFF5A2B14)), o, o + Offset(w, h)), o, Size(w, h), CornerRadius(h * .16f)); drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF27AE78), Color(0xFF0E6546)), c, w * .6f), o + Offset(h * .09f, h * .09f), Size(w - h * .18f, h * .82f), CornerRadius(h * .08f))
    guideHole(o + Offset(w - h * .13f, h * .13f), h * .085f); guideHole(o + Offset(h * .13f, h * .87f), h * .085f)
    val r = h * .135f; guideBall(c + Offset(-r * 1.15f, -r * .75f), r, 1, ink, r * .35f); guideBall(c + Offset(r * 1.1f, -r * .95f), r, 11, ink, -r * .3f, .3f, 1f); guideBall(c + Offset(0f, r * 1.0f), r * 1.12f, 8, ink, r * .15f, 1f, .6f); guideBall(c + Offset(r * 2.3f, r * 1.05f), r * .95f, 0, ink, r)
}
