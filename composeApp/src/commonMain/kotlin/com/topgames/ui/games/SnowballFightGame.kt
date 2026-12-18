package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerId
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
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private val SnowTeam = listOf(Color(0xFFE5484D), Color(0xFF3F8CFF))

/** A finger pulling back on one side: where it started, where it is, and where it was a moment ago. */
private class SnowPull(val side: Int, val from: Offset) { var to = from; val past = ArrayList<Pair<Long, Offset>>() }
private class SnowPart(val kind: Int, val side: Int, var x: Float, var y: Float, var vx: Float, var vy: Float, val spin: Float) { var age = 0f; var rest = false }
private class SnowSplat(val x: Float, val y: Float, val at: Float, val wall: Boolean)

private class SnowView {
    val motes = Motes(240); var time = 0f
    val pulls = HashMap<PointerId, SnowPull>(); val aim = arrayOf(Pair(52f, .78f), Pair(52f, .78f)); val aiming = booleanArrayOf(false, false)
    val throwAt = floatArrayOf(-9f, -9f); val hitAt = FloatArray(6) { -9f }; val parts = ArrayList<SnowPart>(); val splats = ArrayList<SnowSplat>(); var winAt = -9f
    fun step(dt: Float) { time += dt; motes.step(dt); for (p in parts) if (!p.rest) { p.age += dt; p.vy -= 12f * dt; p.x += p.vx * dt; p.y += p.vy * dt; if (p.y < .12f) { p.y = .12f; if (abs(p.vy) < 1.5f) p.rest = true else { p.vy = -p.vy * .3f; p.vx *= .5f } } }
        if (parts.size > 30) parts.removeAt(0); splats.removeAll { time - it.at > 7f } }
}

@Composable
internal fun SnowballFightGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SnowballField(game, state, store, endless) }
}

@Composable
private fun SnowballField(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<DuoSave<SnowState>>(store, game.id, session) { d -> (d.solo == null || d.solo.isUsable && d.solo.endless == endless && !d.solo.two && (endless || d.solo.level == level)) && (d.duo == null || d.duo.isUsable && d.duo.two) }
    var solo by remember(session) { mutableStateOf(saved?.solo ?: SnowRules.start(level, endless, false, Random.nextInt(1, 1_000_000))) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: SnowRules.start(level, false, true, Random.nextInt(1, 1_000_000))) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }
    var run by remember(session) { mutableStateOf(SnowRun(if (two) duo else solo)) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { SnowView() }
    val ink = rememberTextMeasurer(); val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var marks by remember(session) { mutableIntStateOf(0) }
    var bot by remember(session) { mutableStateOf(SnowBot(SnowRules.botError(level, endless, run.state.won), SnowRules.botPause(level, endless, run.state.won), run.state.seed)) }
    fun shout(s: String, ms: Long = 1100) { scope.launch { cheer = s; snowWait(ms); if (cheer == s) cheer = null } }
    fun keep() { if (two) duo = run.toState() else solo = run.toState() }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { marks; DuoSave(if (two) solo else run.toState(), if (two) run.toState() else duo, two) }
    fun name(side: Int) = if (two) listOf("Red", "Blue")[side] else listOf("You", "Computer")[side]
    fun fresh(s: SnowState) { run = SnowRun(s); bot = SnowBot(SnowRules.botError(level, endless, s.won), SnowRules.botPause(level, endless, s.won), s.seed); view.parts.clear(); view.splats.clear(); view.pulls.clear(); view.aiming.fill(false); keep(); marks++ }

    fun react() {
        val rng = view.motes.rng
        for (e in run.events) when (e.event) {
            SnowEvent.THROW -> { view.throwAt[e.side] = view.time; store.playClip("snow_throw.wav", Random.nextInt(-1, 2), .4f) }
            SnowEvent.READY -> if (two || e.side == 0) store.playClip("snow_scoop.wav", 0, .25f)
            SnowEvent.SPLAT -> { view.splats += SnowSplat(e.x, 0f, view.time, false); store.playClip("snow_splat.wav", Random.nextInt(-2, 2), .4f)
                repeat(8) { view.motes.add(e.x, .1f, (rng.nextFloat() - .5f) * 3f + e.vx * .1f, 1f + rng.nextFloat() * 3f, .07f + rng.nextFloat() * .05f, .6f, Color.White, pull = 10f, kind = 1) } }
            SnowEvent.WALL -> { view.splats += SnowSplat(e.x, e.y, view.time, true); store.playClip("snow_wall.wav", Random.nextInt(-1, 2), .5f); marks++
                repeat(12) { view.motes.add(e.x, e.y, (rng.nextFloat() - .5f) * 4f - e.vx * .12f, 1f + rng.nextFloat() * 4f, .08f + rng.nextFloat() * .08f, .9f, Color(0xFFF4F8FF), pull = 10f, kind = 1) } }
            SnowEvent.HAT, SnowEvent.HEAD, SnowEvent.TOPPLE -> { view.hitAt[e.index] = view.time; marks++
                val dir = if (e.vx > 0f) 1f else -1f
                when (e.event) {
                    SnowEvent.HAT -> { view.parts += SnowPart(0, e.side, e.x, 2.05f, dir * (1.5f + rng.nextFloat() * 2f), 4f + rng.nextFloat() * 2f, (rng.nextFloat() - .5f) * 900f); store.playClip("snow_pop.wav", 2, .45f) }
                    SnowEvent.HEAD -> { view.parts += SnowPart(1, e.side, e.x, 1.45f, dir * (2f + rng.nextFloat() * 1.5f), 3f + rng.nextFloat() * 1.5f, dir * 400f); store.playClip("snow_pop.wav", -3, .45f) }
                    else -> { store.playClip("snow_topple.wav", 0, .55f); view.parts += SnowPart(2, e.side, e.x + dir * .2f, .4f, dir * 1f, 2f, dir * 200f) }
                }
                store.playClip("snow_hit.wav", Random.nextInt(-1, 2), .45f)
                repeat(16) { val a = rng.nextFloat() * 6.283f; view.motes.add(e.x, e.y, cos(a) * 3f, sin(a) * 3f + 1.5f, .08f + rng.nextFloat() * .1f, .8f, Color.White, pull = 8f, kind = 1) }
                if (e.side == 0 && !two) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (e.event == SnowEvent.TOPPLE) { val left = run.state.standing(e.side); if (left > 0) shout(if (two) "${name(1 - e.side)} topples one! $left to go" else if (e.side == 1) "Down it goes! $left to go" else "One of yours is down", 1000) } }
            SnowEvent.REGROW -> marks++
            SnowEvent.HIT -> Unit
            SnowEvent.WIN -> { view.winAt = view.time; marks++; val s = run.toState(); val w = e.side; val mine = two || w == 0
                if (mine) { store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                store.playClip(if (mine) "crowd_cheer.wav" else "crowd_ooh.wav", gain = .4f)
                shout(if (two) "${name(w)} wins the round!" else if (w == 0) "You win!" else "The computer wins this one", 1800)
                scope.launch { snowWait(2200)
                    when {
                        two -> fresh(SnowRules.next(s, Random.nextInt(1, 1_000_000)))
                        endless && w == 0 -> { store.updateVaultBestScore(game, s.won + 1); fresh(SnowRules.next(s, Random.nextInt(1, 1_000_000))); shout("Round ${s.won + 2}", 900) }
                        endless -> { finished = true; store.updateVaultBestScore(game, s.won); store.recordVaultLoss(game, if (s.won > best && best > 0) "A new best!" else "Your snowmen are down", "You won ${s.won} ${if (s.won == 1) "round" else "rounds"} in a row." + if (best > s.won) " Your best is $best." else "") }
                        w == 0 -> { finished = true; store.recordVaultWin(game, 100 + level * 15 + s.hits[0] * 5 - s.lost(0) * 5, "Level $level won!", SnowRules.stars(s)) }
                        else -> { finished = true; store.recordVaultLoss(game, "Your snowmen are down", "Lob over their wall: drag further back for a longer throw") }
                    } } }
        }
        run.events.clear()
    }

    fun throwFor(side: Int, angle: Float, power: Float) { if (finished || !run.ready(side)) return; clock.go(); if (run.throwBall(side, angle, power)) { view.aim[side] = Pair(angle, power); react() } }

    RunClock(clock, alive = state.activeOutcome == null && !finished, onFrame = { dt -> view.step(dt) }) {
        val dt = 1f / clock.hz; run.step(dt)
        if (!two && run.state.winner < 0) bot.think(run, dt)?.let { (a, p) -> run.throwBall(1, a, p) }
        if (run.events.isNotEmpty()) react()
    }
    LaunchedEffect(finished) { if (finished) { var last = withFrameNanos { it }; val t0 = view.time; while (view.time - t0 < 1.6f) withFrameNanos { now -> view.step(((now - last) / 1e9f).coerceIn(0f, .05f)); last = now; clock.frame = now } } }

    val s = run.state; marks
    ArcadeTable(tall = 1.15f..1.6f, wide = 1.45f..2.1f,
        top = { m, _ ->
            val wind = s.wind; val windText = if (abs(wind) < .05f) "" else "  ·  Wind ${if (wind > 0f) "→" else "←"} ${(abs(wind) * 10).toInt() / 10f}"
            DuoCard(m, (if (two) "Two players  ·  Round ${s.round + 1}" else if (endless) "Endless  ·  Won ${s.won}" else "Level $level") + windText,
                Side(name(0), if (two) "${s.wins[0]}" else "${s.standing(0)}", s.winner < 0, SnowTeam[0]) { SnowmenRow(s, 0) },
                Side(name(1), if (two) "${s.wins[1]}" else "${s.standing(1)}", s.winner < 0, SnowTeam[1]) { SnowmenRow(s, 1) })
        },
        tools = { m, wide -> DuoTools(m, wide, two, { want -> if (want != two && !finished) { store.playTap(); keep(); two = want; run = SnowRun(if (two) duo else solo); view.pulls.clear(); view.aiming.fill(false); clock.pause(); marks++ } }) { mm ->
            if (two) ToolTile(mm, Icons.Rounded.Replay, "New game", ready = !finished) { store.playTap(); fresh(SnowRules.start(level, false, true, Random.nextInt(1, 1_000_000))); clock.pause() }
            else if (!state.dailyModeActive) EndlessTool(mm, store, game.id, endless, !finished)
            else ToolTile(mm, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); fresh(SnowRules.start(level, endless, false, Random.nextInt(1, 1_000_000))); clock.pause() }
        } }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> if (!d) return@arcadeKeys k in UpKeys || k in DownKeys || k in LeftKeys || k in RightKeys || k == Key.Spacebar
                val (a, p) = view.aim[0]
                when (k) { in UpKeys -> view.aim[0] = Pair((a + 2f).coerceIn(5f, 85f), p); in DownKeys -> view.aim[0] = Pair((a - 2f).coerceIn(5f, 85f), p)
                    in RightKeys -> view.aim[0] = Pair(a, (p + .02f).coerceIn(.15f, 1f)); in LeftKeys -> view.aim[0] = Pair(a, (p - .02f).coerceIn(.15f, 1f))
                    Key.Spacebar, Key.Enter -> { val (aa, pp) = view.aim[0]; throwFor(0, aa, pp) }; else -> return@arcadeKeys false }
                view.aiming[0] = k != Key.Spacebar && k != Key.Enter; clock.go(); true }
            .semantics { contentDescription = "Snowball fight. ${name(0)} on the left, ${name(1)} on the right. Drag back and let go to throw. ${s.standing(0)} and ${s.standing(1)} snowmen standing." }
            .pointerInput(session, two) {
                val reach = min(size.width, size.height) * .42f; val dead = 14.dp.toPx()
                fun aimOf(side: Int, from: Offset, to: Offset): Pair<Float, Float>? { val d = from - to; if (hypot(d.x, d.y) < dead) return null
                    val dx = d.x * (if (side == 0) 1f else -1f); val dy = -d.y; var a = atan2(dy, dx) * 180f / PI.toFloat()
                    a = if (a < -90f) 85f else if (a < 4f) 4f else if (a > 85f) 85f else a; return Pair(a, (hypot(d.x, d.y) / reach).coerceIn(.15f, 1f)) }
                awaitPointerEventScope { while (true) {
                    val e = awaitPointerEvent()
                    for (c in e.changes) {
                        if (c.pressed && !c.previousPressed) {
                            val side = if (two) (if (c.position.x < size.width / 2) 0 else 1) else 0
                            if (finished || view.pulls.values.any { it.side == side }) continue
                            view.pulls[c.id] = SnowPull(side, c.position).also { it.past += c.uptimeMillis to c.position }; c.consume(); clock.go()
                        } else if (c.pressed) { val p = view.pulls[c.id] ?: continue; p.to = c.position; p.past += c.uptimeMillis to c.position; while (p.past.size > 2 && c.uptimeMillis - p.past[1].first > 200) p.past.removeAt(0)
                            val aim = aimOf(p.side, p.from, p.to); if (aim != null) view.aim[p.side] = aim; view.aiming[p.side] = aim != null; c.consume()
                        } else if (c.previousPressed) { val p = view.pulls.remove(c.id) ?: continue; c.consume(); view.aiming[p.side] = false
                            // Throw with the aim from a moment before the finger lifted, so lifting it never nudges the throw.
                            val at = p.past.lastOrNull { it.first <= c.uptimeMillis - 150 }?.second ?: p.past.first().second
                            val aim = aimOf(p.side, p.from, if (hypot((at - p.to).x, (at - p.to).y) < dead * 3) at else p.to) ?: aimOf(p.side, p.from, p.to)
                            if (aim != null) throwFor(p.side, aim.first, aim.second)
                        }
                    }
                } }
            }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawSnowScene(run, view, dark, two, ink) }
            StartCard(clock, if (two) "Each take a side" else "Drag back, let go to throw", if (two) "Drag back on your half, let go to throw" else "Knock down their three snowmen", show = !finished, at = BiasAlignment(0f, -.25f))
            LevelGoalRibbon(if (two) "Two players · Knock down the other side's snowmen" else if (endless) "Endless · Win round after round" else "Level $level · Knock down all three of their snowmen", "$level/$endless/$two/${s.round}", gone = !clock.waiting, icon = Icons.Rounded.AcUnit)
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 70.dp)) { Cheer(cheer) }
    }
}

@Composable
private fun SnowmenRow(s: SnowState, side: Int) = Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
    for (i in 0 until 3) { val h = s.hp[side * 3 + i]
        Canvas(Modifier.size(14.dp, 18.dp)) { val a = if (h > 0) 1f else .25f; val w = size.width
            drawCircle(Color.White, w * .42f, Offset(w / 2, size.height * .72f), alpha = a); drawCircle(Look.Ink, w * .42f, Offset(w / 2, size.height * .72f), style = Stroke(1.2f), alpha = a * .5f)
            if (h >= 2) { drawCircle(Color.White, w * .3f, Offset(w / 2, size.height * .32f)); drawCircle(Look.Ink, w * .3f, Offset(w / 2, size.height * .32f), style = Stroke(1.2f), alpha = .5f) }
            if (h >= 3) drawRect(SnowTeam[side], Offset(w * .25f, 0f), Size(w * .5f, size.height * .14f)) }
    }
}

// ==================== DRAWING ====================

private class SnowGeo(val u: Float, val ground: Float, val left: Float) { fun at(x: Float, y: Float) = Offset(left + x * u, ground - y * u) }
private fun DrawScope.snowGeo(): SnowGeo { val u = size.width / (SnowRules.WIDE + .3f); val ground = size.height - max(u * 1.4f, size.height * .14f); return SnowGeo(u, ground, u * .3f) }

private fun DrawScope.drawSnowScene(r: SnowRun, v: SnowView, dark: Boolean, two: Boolean, ink: TextMeasurer) {
    val s = r.state; val g = snowGeo(); val u = g.u
    drawSnowWorld(g, dark, v.time, s.wind)
    // Splats on the snow and on the walls.
    for (sp in v.splats) { val k = 1f - (v.time - sp.at) / 7f; val p = g.at(sp.x, sp.y); drawOval(Color.White, Offset(p.x - u * .35f, p.y - u * .08f), Size(u * .7f, u * .2f), alpha = k * .9f); drawOval(Color(0xFFDCE8F6), Offset(p.x - u * .2f, p.y - u * .04f), Size(u * .4f, u * .1f), alpha = k * .8f) }
    for (side in 0..1) drawSnowFort(g, side, s, v, dark)
    for (i in 0 until 6) drawSnowman(g, i, s.hp[i], v.time - v.hitAt[i], v.time, dark)
    for (p in v.parts) drawSnowPart(g, p, dark)
    for (side in 0..1) drawSnowKid(g, side, r, v, two, dark)
    // Aim: a short dotted start of the path from the thrower's hand, for whoever is pulling back.
    for (side in 0..1) if (v.aiming[side]) { val (a, pw) = v.aim[side]; var (vx, vy) = SnowRules.velocity(side, a, pw); var (x, y) = SnowRules.hand(side)
        for (k in 0 until 14) { repeat(4) { vx += s.wind * .01f; vy -= SnowRules.G * .01f; x += vx * .01f; y += vy * .01f }
            drawCircle(Color.White, u * (.11f - k * .005f), g.at(x, y), alpha = (1f - k / 14f) * .9f); drawCircle(SnowTeam[side], u * (.06f - k * .003f), g.at(x, y), alpha = (1f - k / 14f) * .8f) }
        val (hx, hy) = SnowRules.hand(side); val c = g.at(hx, hy + 1.1f)
        drawRoundRect(Color.Black.copy(alpha = .25f), c - Offset(u * .8f, u * .12f), Size(u * 1.6f, u * .24f), CornerRadius(u * .12f))
        drawRoundRect(SnowTeam[side], c - Offset(u * .78f, u * .1f), Size(u * 1.56f * pw, u * .2f), CornerRadius(u * .1f)) }
    // Snowballs in flight, with a soft trail; a little arrow at the top when one is above the picture.
    for (b in r.balls) { val p = g.at(b.x, b.y)
        for (k in 1..4) drawCircle(Color.White, u * SnowRules.BALL * (1f - k * .18f), g.at(b.x - b.vx * k * .02f, b.y - b.vy * k * .02f), alpha = .35f - k * .07f)
        if (p.y < 0f) { drawPath(Path().apply { moveTo(p.x, u * .15f); lineTo(p.x - u * .25f, u * .55f); lineTo(p.x + u * .25f, u * .55f); close() }, SnowTeam[b.side]); continue }
        drawOval(Color.Black.copy(alpha = .12f), Offset(p.x - u * .15f, g.ground - u * .05f), Size(u * .3f, u * .1f))
        drawCircle(SafeBrush.radialGradient(listOf(Color.White, Color(0xFFD8E6F6)), p - Offset(u * .06f, u * .06f), u * SnowRules.BALL * 1.4f), u * SnowRules.BALL * 1.15f, p) }
    v.motes.each { mo -> drawCircle(mo.color, mo.r * u * (1f - mo.k * .4f), g.at(mo.x, mo.y), alpha = 1f - mo.k) }
    // Falling snow in front of everything.
    for (k in 0 until 50) { val fx = ((scatter(k, 1) * size.width + sin(v.time * .7f + k) * u * .6f + v.time * s.wind * u * .4f) % size.width + size.width) % size.width
        val fy = (scatter(k, 2) * size.height + v.time * u * (.6f + .5f * scatter(k, 3))) % size.height; drawCircle(Color.White, u * (.04f + .05f * scatter(k, 4)), Offset(fx, fy), alpha = .75f) }
    if (s.winner >= 0) { val k = ((v.time - v.winAt) / .5f).coerceIn(0f, 1f); drawRect(Color.White, alpha = .15f * k)
        val text = if (two) "${listOf("Red", "Blue")[s.winner]} wins!" else if (s.winner == 0) "You win!" else "Computer wins"
        readableText(ink, text, Offset(size.width / 2, size.height * .32f), u * 1.3f * (.6f + .4f * k), if (s.winner == 0) Color(0xFFFFD0D2) else Color(0xFFCFE2FF), alpha = k) }
}

private fun DrawScope.drawSnowWorld(g: SnowGeo, dark: Boolean, t: Float, wind: Float) {
    val u = g.u; val w = size.width
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF0B1538), Color(0xFF2A2F6A), Color(0xFF6A5A9A)) else listOf(Color(0xFF7CC0F2), Color(0xFFBFE2F8), Color(0xFFEAF6FC)), 0f, g.ground))
    if (dark) { for (k in 0 until 40) drawCircle(Color.White, u * (.03f + .04f * scatter(k, 7)), Offset(w * scatter(k, 5), g.ground * .6f * scatter(k, 6)), alpha = .4f + .4f * abs(sin(t + k)))
        val mc = Offset(w * .8f, g.ground * .18f); drawCircle(SafeBrush.radialGradient(listOf(Color(0x55FFF4C8), Color.Transparent), mc, u * 3f), u * 3f, mc); drawCircle(Color(0xFFFFF6DA), u * .9f, mc)
        // Soft northern lights.
        for (k in 0..2) { val p = Path(); p.moveTo(0f, g.ground * (.15f + k * .06f)); var x = 0f; while (x <= w) { p.lineTo(x, g.ground * (.15f + k * .06f) + sin(x / w * 6f + t * .4f + k) * u * .8f); x += w / 30f }
            drawPath(p, Color(0xFF7CFFC8), style = Stroke(u * (.8f - k * .2f)), alpha = .12f) } }
    else { val sc = Offset(w * .82f, g.ground * .2f); drawCircle(SafeBrush.radialGradient(listOf(Color(0x99FFF3B0), Color.Transparent), sc, u * 3f), u * 3f, sc); drawCircle(Color(0xFFFFF0B0), u * .9f, sc)
        for (k in 0..2) drawPuffCloud(Offset(((w * scatter(k, 9) + t * u * (.15f + wind * .2f)) % (w * 1.3f)) - w * .15f, g.ground * (.12f + .1f * k)), u * (.6f + .15f * k), Color.White.copy(alpha = .85f)) }
    // Mountains with snowy caps.
    val far = if (dark) Color(0xFF3A4478) else Color(0xFFA9C4E2); val cap = if (dark) Color(0xFFC8D4F0) else Color.White
    for (k in 0..4) { val mx = w * (k / 4f) + u * scatter(k, 13) * 2f; val mh = u * (5f + 3f * scatter(k, 14)); val base = g.ground - u * 1.6f; val half = u * (4f + 2f * scatter(k, 15))
        drawPath(Path().apply { moveTo(mx - half, base); lineTo(mx, base - mh); lineTo(mx + half, base); close() }, far)
        drawPath(Path().apply { moveTo(mx - half * .3f, base - mh * .7f); lineTo(mx, base - mh); lineTo(mx + half * .3f, base - mh * .7f); lineTo(mx + half * .12f, base - mh * .64f); lineTo(mx - half * .05f, base - mh * .72f); lineTo(mx - half * .18f, base - mh * .63f); close() }, cap) }
    // Pines.
    val pine = if (dark) Color(0xFF1E3A4A) else Color(0xFF3E7A6A)
    for (k in 0 until 16) { val px = w * (k + scatter(k, 21) * .6f) / 15f; val ph = u * (1.8f + 1.4f * scatter(k, 22)); val base = g.ground - u * .9f
        for (tier in 0..2) { val tw = u * (.9f - tier * .22f); val ty = base - ph * tier * .3f; drawPath(Path().apply { moveTo(px - tw, ty); lineTo(px, ty - ph * .5f); lineTo(px + tw, ty); close() }, pine)
            drawPath(Path().apply { moveTo(px - tw * .5f, ty - ph * .25f); lineTo(px, ty - ph * .5f); lineTo(px + tw * .5f, ty - ph * .25f); close() }, cap, alpha = .85f) } }
    // A cabin with smoke in the middle distance.
    val cx = w * .5f; val cy = g.ground - u * 1.1f
    drawRect(if (dark) Color(0xFF5A3A2A) else Color(0xFF9A5A3A), Offset(cx - u * .9f, cy - u * 1.1f), Size(u * 1.8f, u * 1.1f))
    drawPath(Path().apply { moveTo(cx - u * 1.15f, cy - u * 1.05f); lineTo(cx, cy - u * 1.9f); lineTo(cx + u * 1.15f, cy - u * 1.05f); close() }, cap)
    drawRect(Color(0xFFFFD37A), Offset(cx - u * .3f, cy - u * .8f), Size(u * .4f, u * .35f), alpha = if (dark) 1f else .7f)
    for (k in 0 until 4) { val a = (t * .35f + k * .25f) % 1f; drawCircle(Color.White, u * (.18f + a * .35f), Offset(cx + u * .5f + a * u * (1f + wind), cy - u * 1.8f - a * u * 2f), alpha = (1f - a) * .5f) }
    // Snowy ground with drifts and sparkles.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFFB8C4E8), Color(0xFF8A96C8)) else listOf(Color(0xFFFFFFFF), Color(0xFFDCE8F6)), g.ground - u * 1f, size.height), Offset(0f, g.ground - u * 1f), Size(w, size.height))
    for (k in 0..6) drawOval(if (dark) Color(0xFFC8D2F0) else Color.White, Offset(w * k / 6f - u * 2f, g.ground - u * 1.3f + u * .3f * scatter(k, 30)), Size(u * 4f, u * .8f))
    for (k in 0 until 18) { val sx = w * scatter(k, 40); val sy = g.ground + (size.height - g.ground) * scatter(k, 41); val tw = abs(sin(t * 2f + k * 1.7f)); if (tw > .7f) drawHopTwinkleSnow(Offset(sx, sy), u * .12f * tw) }
}

private fun DrawScope.drawHopTwinkleSnow(c: Offset, r: Float) { drawLine(Color.White, c - Offset(r, 0f), c + Offset(r, 0f), r * .3f, StrokeCap.Round); drawLine(Color.White, c - Offset(0f, r), c + Offset(0f, r), r * .3f, StrokeCap.Round) }

private fun DrawScope.drawSnowFort(g: SnowGeo, side: Int, s: SnowState, v: SnowView, dark: Boolean) {
    val u = g.u; val wx = SnowRules.wallX(side); val blocks = s.wall[side]; val bw = wx.endInclusive - wx.start
    val shade = if (dark) Color(0xFFAAB6DE) else Color(0xFFC8DAF0); val face = if (dark) Color(0xFFD8E0F8) else Color.White
    drawOval(Color.Black.copy(alpha = .08f), Offset(g.at(wx.start - .3f, 0f).x, g.ground - u * .15f), Size((bw + .6f) * u, u * .3f))
    for (k in 0 until blocks) { val y0 = k * SnowRules.BLOCK; val off = if (k % 2 == 0) 0f else .08f
        val tl = g.at(wx.start + off - .04f, y0 + SnowRules.BLOCK); drawRoundRect(shade, tl, Size(bw * u, SnowRules.BLOCK * u), CornerRadius(u * .14f))
        drawRoundRect(face, tl, Size(bw * u - u * .06f, SnowRules.BLOCK * u - u * .07f), CornerRadius(u * .14f))
        drawLine(Color.White, tl + Offset(u * .12f, u * .08f), tl + Offset(bw * u * .6f, u * .08f), u * .05f, StrokeCap.Round, alpha = .9f) }
    // A block growing back.
    val top = SnowRules.maxWall(s.level, s.endless || s.two, if (s.two) 2 else s.round)
    if (blocks < top) { val k = (s.regrow[side] / SnowRules.REGROW).coerceIn(0f, 1f); val tl = g.at(wx.start + .1f, (blocks + k) * SnowRules.BLOCK)
        drawRoundRect(face, tl, Size((bw - .2f) * u, SnowRules.BLOCK * k * u), CornerRadius(u * .12f), alpha = .7f) }
    // Flag on the outer corner, blowing with the wind.
    val fx = if (side == 0) wx.start + .1f else wx.endInclusive - .1f; val base = g.at(fx, blocks * SnowRules.BLOCK); val topP = base - Offset(0f, u * 1.6f)
    drawLine(Color(0xFF8A6A4A), base, topP, u * .07f, StrokeCap.Round)
    val dir = if (abs(s.wind) > .05f) (if (s.wind > 0f) 1f else -1f) else if (side == 0) 1f else -1f; val flap = sin(v.time * (5f + abs(s.wind) * 4f) + side) * u * .1f
    drawPath(Path().apply { moveTo(topP.x, topP.y); lineTo(topP.x + dir * u * (.8f + abs(s.wind) * .2f), topP.y + u * .25f + flap); lineTo(topP.x, topP.y + u * .55f); close() }, SnowTeam[side])
}

private fun DrawScope.drawSnowman(g: SnowGeo, i: Int, hp: Int, since: Float, t: Float, dark: Boolean) {
    val u = g.u; val side = i / 3; val x = SnowRules.spotX(i); val face = if (side == 0) 1f else -1f
    val wob = if (since < .5f) sin(since * 30f) * (1f - since / .5f) * 6f else 0f
    val body = g.at(x, .62f); val snow = if (dark) Color(0xFFE4EAFA) else Color.White; val shadeC = if (dark) Color(0xFFA8B4DA) else Color(0xFFC8DAF0)
    drawOval(Color.Black.copy(alpha = .1f), Offset(body.x - u * .8f, g.ground - u * .12f), Size(u * 1.6f, u * .25f))
    if (hp <= 0) { // A soft heap of snow with the scarf and carrot left on top.
        drawOval(shadeC, Offset(body.x - u * .8f, g.ground - u * .5f), Size(u * 1.6f, u * .6f)); drawOval(snow, Offset(body.x - u * .72f, g.ground - u * .52f), Size(u * 1.4f, u * .45f))
        drawLine(SnowTeam[side], Offset(body.x - u * .4f, g.ground - u * .35f), Offset(body.x + u * .3f, g.ground - u * .45f), u * .14f, StrokeCap.Round)
        drawPath(Path().apply { moveTo(body.x + u * .1f, g.ground - u * .5f); lineTo(body.x + u * .5f * face, g.ground - u * .55f); lineTo(body.x + u * .12f, g.ground - u * .58f); close() }, Color(0xFFFF8A3A)); return }
    rotate(wob, Offset(body.x, g.ground)) {
        // Stick arms.
        for (k in listOf(-1f, 1f)) { val sh = g.at(x + k * .45f, 1.0f); drawLine(Color(0xFF6A4A2A), sh, sh + Offset(k * u * .6f, -u * (.35f + .1f * sin(t * 2f + i))), u * .06f, StrokeCap.Round)
            drawLine(Color(0xFF6A4A2A), sh + Offset(k * u * .4f, -u * .25f), sh + Offset(k * u * .5f, -u * .45f), u * .04f, StrokeCap.Round) }
        drawCircle(shadeC, u * .64f, body); drawCircle(SafeBrush.radialGradient(listOf(snow, shadeC), body - Offset(u * .2f, u * .25f), u * .8f), u * .6f, body)
        for (k in 0..1) drawCircle(Color(0xFF2A2A3A), u * .06f, body + Offset(face * u * .1f, -u * (.15f - k * .25f)))
        if (hp >= 2) { val head = g.at(x, 1.45f); drawCircle(shadeC, u * .44f, head); drawCircle(SafeBrush.radialGradient(listOf(snow, shadeC), head - Offset(u * .15f, u * .18f), u * .6f), u * .41f, head)
            // Scarf, eyes, smile, carrot nose pointing at the other side.
            drawRoundRect(SnowTeam[side], Offset(head.x - u * .42f, head.y + u * .28f), Size(u * .84f, u * .18f), CornerRadius(u * .08f))
            drawRoundRect(lerp(SnowTeam[side], Color.Black, .15f), Offset(head.x - face * u * .3f - u * .08f, head.y + u * .34f), Size(u * .16f, u * .42f), CornerRadius(u * .06f))
            for (k in listOf(-1f, 1f)) drawCircle(Color(0xFF2A2A3A), u * .055f, head + Offset(face * u * .08f + k * u * .14f, -u * .1f))
            for (k in -2..2) drawCircle(Color(0xFF2A2A3A), u * .03f, head + Offset(face * u * .06f + k * u * .07f, u * .14f + abs(k) * -u * .02f))
            drawPath(Path().apply { moveTo(head.x + face * u * .05f, head.y - u * .02f); lineTo(head.x + face * u * .5f, head.y + u * .04f); lineTo(head.x + face * u * .05f, head.y + u * .08f); close() }, Color(0xFFFF8A3A))
            if (since < .4f && hp == 2) for (k in 0..2) drawHopTwinkleSnow(head + Offset((k - 1) * u * .3f, -u * .6f), u * .1f) }
        else drawRoundRect(SnowTeam[side], Offset(body.x - u * .5f, body.y - u * .66f), Size(u * 1f, u * .18f), CornerRadius(u * .08f))
        if (hp >= 3) drawSnowHat(g.at(x, 1.85f), u, side) }
}

private fun DrawScope.drawSnowHat(c: Offset, u: Float, side: Int) {
    drawRoundRect(Color(0xFF2A2A3A), Offset(c.x - u * .42f, c.y - u * .06f), Size(u * .84f, u * .12f), CornerRadius(u * .05f))
    drawRect(Color(0xFF2A2A3A), Offset(c.x - u * .27f, c.y - u * .55f), Size(u * .54f, u * .52f))
    drawRect(SnowTeam[side], Offset(c.x - u * .27f, c.y - u * .2f), Size(u * .54f, u * .11f))
}

private fun DrawScope.drawSnowPart(g: SnowGeo, p: SnowPart, dark: Boolean) {
    val c = g.at(p.x, p.y); val u = g.u; val a = if (p.rest) .9f else 1f
    rotate(if (p.rest) p.spin * .3f else p.age * p.spin, c) { when (p.kind) {
        0 -> drawSnowHat(c + Offset(0f, u * .2f), u, p.side)
        1 -> { drawCircle(if (dark) Color(0xFFE4EAFA) else Color.White, u * .38f, c, alpha = a); drawCircle(Color(0xFF2A2A3A), u * .05f, c + Offset(-u * .1f, -u * .08f)); drawCircle(Color(0xFF2A2A3A), u * .05f, c + Offset(u * .1f, -u * .08f))
            drawPath(Path().apply { moveTo(c.x, c.y); lineTo(c.x + u * .4f, c.y + u * .05f); lineTo(c.x, c.y + u * .1f); close() }, Color(0xFFFF8A3A)) }
        else -> drawLine(Color(0xFF6A4A2A), c - Offset(u * .4f, 0f), c + Offset(u * .4f, 0f), u * .06f, StrokeCap.Round)
    } }
}

/** A child in a team coat behind the wall: pops up to aim, swings the arm to throw, bends to make the next snowball, and ducks when one flies close. */
private fun DrawScope.drawSnowKid(g: SnowGeo, side: Int, r: SnowRun, v: SnowView, two: Boolean, dark: Boolean) {
    val u = g.u; val (hx, _) = SnowRules.hand(side); val face = if (side == 0) 1f else -1f
    val sinceThrow = v.time - v.throwAt[side]; val reloading = !r.ready(side) && r.state.winner < 0
    val close = r.balls.any { it.side != side && abs(it.x - hx) < 2.2f && it.y < 3.5f }
    val up = when { close -> .55f; v.aiming[side] -> 1f; sinceThrow < .35f -> 1f; reloading -> .7f; else -> .82f }
    val bodyTop = g.at(hx - face * .35f, .3f + 1.45f * up)
    val coat = SnowTeam[side]; val coatDark = lerp(coat, Color.Black, .25f)
    // Legs and boots.
    for (k in listOf(-1f, 1f)) { val hip = Offset(bodyTop.x + k * u * .16f, bodyTop.y + u * .75f); drawLine(Color(0xFF2E3A5A), hip, Offset(hip.x + k * u * .06f, g.ground - u * .15f), u * .2f, StrokeCap.Round); drawRoundRect(Color(0xFF4A2E1E), Offset(hip.x - u * .14f + k * u * .06f, g.ground - u * .22f), Size(u * .3f, u * .2f), CornerRadius(u * .08f)) }
    // Coat.
    drawRoundRect(Brush.verticalGradient(listOf(coat, coatDark), bodyTop.y, bodyTop.y + u * .85f), Offset(bodyTop.x - u * .34f, bodyTop.y), Size(u * .68f, u * .85f), CornerRadius(u * .25f))
    drawLine(Color.White.copy(alpha = .6f), Offset(bodyTop.x, bodyTop.y + u * .1f), Offset(bodyTop.x, bodyTop.y + u * .8f), u * .03f)
    // Throwing arm: back while aiming, sweeping through just after a throw, down to scoop while making the next snowball.
    val shoulder = Offset(bodyTop.x + face * u * .2f, bodyTop.y + u * .2f)
    val ang = when { v.aiming[side] -> (180f - v.aim[side].first) * (PI.toFloat() / 180f); sinceThrow < .3f -> ((sinceThrow / .3f) * 1.6f - .2f); reloading -> 2.0f; else -> .9f }
    val hand = shoulder + Offset(cos(ang) * u * .6f * face, -sin(ang) * u * .6f + (if (reloading) u * .4f else 0f))
    drawLine(coatDark, shoulder, hand, u * .17f, StrokeCap.Round); drawCircle(Color(0xFFFFE15A), u * .1f, hand)
    if (r.ready(side) && (v.aiming[side] || sinceThrow > .3f)) drawCircle(Color.White, u * .14f, hand + Offset(0f, -u * .05f))
    drawLine(coatDark, Offset(bodyTop.x - face * u * .25f, bodyTop.y + u * .25f), Offset(bodyTop.x - face * u * .45f, bodyTop.y + u * .6f), u * .16f, StrokeCap.Round)
    // Head with a bobble hat and rosy cheeks.
    val head = Offset(bodyTop.x, bodyTop.y - u * .25f)
    drawCircle(Color(0xFFFFD9B8), u * .3f, head)
    drawArc(coatDark, 180f, 180f, true, Offset(head.x - u * .32f, head.y - u * .38f), Size(u * .64f, u * .6f))
    drawRect(Color.White, Offset(head.x - u * .32f, head.y - u * .1f), Size(u * .64f, u * .09f))
    drawCircle(Color.White, u * .1f, Offset(head.x, head.y - u * .38f))
    val look = if (close) -.04f else 0f
    drawCircle(Color(0xFF2A2A3A), u * .04f, head + Offset(face * u * .1f, u * (.04f + look))); drawCircle(Color(0xFFFF9AAE), u * .06f, head + Offset(face * u * .17f, u * .14f), alpha = .7f)
    if (close) drawOval(Color(0xFF6A2A3A), Offset(head.x + face * u * .04f - u * .04f, head.y + u * .14f), Size(u * .08f, u * .08f))
    else drawArc(Color(0xFF6A2A3A), 10f, 160f, false, Offset(head.x + face * u * .02f - u * .07f, head.y + u * .08f), Size(u * .14f, u * .08f), style = Stroke(u * .03f))
    // A little reload ring over the head when the next snowball is being made.
    if (reloading) { val k = 1f - (r.cool[side] / SnowRules.RELOAD).coerceIn(0f, 1f); drawArc(Color.White, -90f, 360f * k, false, Offset(head.x - u * .22f, head.y - u * 1.05f), Size(u * .44f, u * .44f), style = Stroke(u * .07f, cap = StrokeCap.Round), alpha = .9f) }
}

// ==================== COVER AND GUIDE ====================

private fun DrawScope.drawSnowDemo(ink: TextMeasurer, t: Float, hp: List<Int>, balls: List<Pair<Float, Float>>, aiming: Boolean = false, aim: Pair<Float, Float> = Pair(55f, .8f), two: Boolean = false) {
    val r = SnowRun(SnowRules.start(5, false, two, 2).copy(hp = hp, wind = 0f))
    for ((x, y) in balls) r.balls += SnowBall(if (x < SnowRules.WIDE / 2) 0 else 1, x, y, if (x < SnowRules.WIDE / 2) 6f else -6f, 2f)
    val v = SnowView().also { it.time = t; it.aiming[0] = aiming; it.aim[0] = aim }
    drawSnowScene(r, v, Look.dark, two, ink)
}

internal val SnowballFightCover: DrawScope.(TextMeasurer) -> Unit = { ink -> clipRect { drawSnowDemo(ink, 1f, listOf(3, 3, 2, 3, 1, 3), listOf(Pair(6.8f, 5.6f), Pair(9.4f, 4.4f)), aiming = true) } }

internal val SnowballFightGuide = arcadeGuide(
    GuidePage("Drag back to aim", "Pull back from anywhere and let go. Pull further for a longer throw.", 2.6f) { t, ink ->
        val k = (t % 2.6f) / 2.6f; drawSnowDemo(ink, t, List(6) { 3 }, emptyList(), aiming = k < .7f, aim = Pair(40f + 20f * k, .5f + .4f * k))
        drawFinger(Offset(size.width * (.35f - .12f * min(1f, k / .7f)), size.height * (.55f + .12f * min(1f, k / .7f))), size.width * .08f, 1f, k < .7f) },
    GuidePage("Hit their snowmen", "Each snowman takes three hits: hat, head, then down. Knock all three over to win.", 2.6f) { t, ink ->
        val k = (t % 2.6f) / 2.6f; val step = (k * 3).toInt(); drawSnowDemo(ink, t, listOf(3, 3, 3, 3, 3 - step, 3), listOf(Pair(6.8f + k * 4.5f, 6f - k * 3.4f))) },
    GuidePage("Walls get knocked down", "A wall loses a block when hit, and slowly builds back up. Lob high to go over it.", 2.6f) { t, ink -> drawSnowDemo(ink, t, listOf(3, 3, 3, 2, 3, 1), listOf(Pair(8.3f, 6.4f))) },
    GuidePage("Play a friend", "Choose Two players: one takes the left half of the screen, one the right.", 2.6f) { t, ink -> drawSnowDemo(ink, t, listOf(2, 3, 1, 3, 2, 3), listOf(Pair(5.6f, 4.4f), Pair(9.4f, 4.8f)), two = true) }
)

private suspend fun snowWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
