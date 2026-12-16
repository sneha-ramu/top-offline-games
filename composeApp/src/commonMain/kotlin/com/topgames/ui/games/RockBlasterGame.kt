package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Speed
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.topgames.core.*
import com.topgames.core.games.*
import com.topgames.ui.*
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val ROCK_OWN = "rock_blaster__own"
@Serializable private data class RockOwn(val slow: Boolean = false)
/** The strip of buttons under the field, in field units. */
private const val ROCK_STRIP = 3.3f
private val RockShipTint = Color(0xFF7DF9FF)
private val RockTints = listOf(Color(0xFFB8FF6A), Color(0xFFFF6EC7), Color(0xFFFFB347))
private val RockFoeTint = Color(0xFFFF6A4A)
private val RockSaucerTint = Color(0xFFC59BFF)
/** The five buttons: turn left, turn right, jump, thrust, fire. */
private val RockButtonX = floatArrayOf(1.15f, 3.05f, 5f, 6.95f, 8.85f)
private val RockButtonWords = listOf("Left", "Right", "Jump", "Thrust", "Fire")

private class RockView {
    val motes = Motes(320); var time = 0f; var shake = 0f; var flash = 0f; var held = 0; var keyTurn = 0; var keyThrust = false; var keyFire = false; var hum = 0f; var puff = 0f
    var jumpFrom = Offset.Zero; var jumpAge = 9f
    /** Points that float up from a broken rock or a downed saucer and fade. */
    val pops = ArrayList<RockPop>()
    /** Explosions: a white flash, a fireball and a ring of shock that runs out and fades. */
    val booms = ArrayList<RockBoom>()
    fun step(dt: Float) { time += dt; motes.step(dt); shake = max(0f, shake - dt * 2.2f); flash = max(0f, flash - dt * 2.5f); jumpAge += dt
        for (p in pops) p.age += dt; pops.removeAll { it.age > 1f }; for (b in booms) b.age += dt; booms.removeAll { it.age > .8f } }
}

private class RockBoom(val x: Float, val y: Float, val r: Float, val tint: Color) { var age = 0f }

private class RockPop(val x: Float, val y: Float, val text: String, val tint: Color) { var age = 0f
}

@Composable
internal fun RockBlasterGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { RockBlasterBoard(game, state, store, endless) }
}

@Composable
private fun RockBlasterBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<RockState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(RockRun(saved ?: RockRules.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    var own by remember(session) { mutableStateOf(decodeSavedGame(store.loadGameJson(ROCK_OWN), RockOwn.serializer()) ?: RockOwn()) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { RockView() }; val ink = rememberTextMeasurer()
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var score by remember(session) { mutableIntStateOf(run.state.score) }; var left by remember(session) { mutableIntStateOf(rockMass(run.state)) }
    var lives by remember(session) { mutableIntStateOf(run.state.lives) }; var fails by remember(session) { mutableIntStateOf(run.state.fails) }; var wave by remember(session) { mutableIntStateOf(run.state.wave) }
    val total = remember(run) { if (endless) 1 else RockRules.bigRocks(RockRules.hard(level, false, 1)) * 7 }
    var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { score; left; lives; fails; run.toState() }
    fun shout(s: String, ms: Long = 1100) { scope.launch { cheer = s; rockWait(ms); if (cheer == s) cheer = null } }
    fun keep(o: RockOwn) { own = o; store.saveGameJson(ROCK_OWN, session, GameSaveJson.encodeToString(RockOwn.serializer(), o)) }
    fun burst(x: Float, y: Float, n: Int, colors: List<Color>, power: Float, lines: Int = 0) { val r = view.motes.rng
        repeat(n) { val a = r.nextFloat() * 6.283f; val v = power * (.25f + r.nextFloat()); view.motes.add(x, y, cos(a) * v, sin(a) * v, .03f + .05f * r.nextFloat(), .4f + .5f * r.nextFloat(), colors[r.nextInt(colors.size)], 0f) }
        repeat(lines) { val a = r.nextFloat() * 6.283f; val v = power * (.2f + .6f * r.nextFloat()); view.motes.add(x, y, cos(a) * v, sin(a) * v, .12f + .2f * r.nextFloat(), .7f + .5f * r.nextFloat(), colors[r.nextInt(colors.size)], 0f, kind = 1, spin = (r.nextFloat() - .5f) * 600f) } }
    /** A rock or ship blown apart: flash, fireball, shock ring, tumbling chunks of stone, sparks and a slow cloud of dust. */
    fun blast(x: Float, y: Float, rad: Float, tint: Color, chunks: Int, power: Float, stone: Boolean = true) { val r = view.motes.rng
        if (view.booms.size < 10) view.booms += RockBoom(x, y, rad, tint)
        repeat(chunks) { val a = r.nextFloat() * 6.283f; val v = power * (.3f + .7f * r.nextFloat())
            view.motes.add(x + cos(a) * rad * .35f, y + sin(a) * rad * .35f, cos(a) * v, sin(a) * v, rad * (.1f + .14f * r.nextFloat()), .7f + .7f * r.nextFloat(), if (stone) tint else lerp(tint, Color.White, .3f), 0f, kind = 2, spin = (r.nextFloat() - .5f) * 720f) }
        repeat(chunks / 2 + 2) { val a = r.nextFloat() * 6.283f; val v = power * .25f * r.nextFloat()
            view.motes.add(x + cos(a) * rad * .3f, y + sin(a) * rad * .3f, cos(a) * v, sin(a) * v, rad * (.22f + .2f * r.nextFloat()), 1.1f + .7f * r.nextFloat(), if (stone) Color(0xFFB8A8C8) else Color(0xFFCFE8FF), 0f, grow = rad * .7f, kind = 3) } }
    fun load(s: RockState) { run = RockRun(s); score = s.score; left = rockMass(s); lives = s.lives; fails = s.fails; wave = s.wave; finished = false; view.motes.clear(); clock.pause() }

    fun react() {
        var shots = 0
        for (e in run.events) when (e.event) {
            RockEvent.SHOT -> shots++
            RockEvent.BREAK -> { store.playClip("rock_break.wav", when (e.size) { 3 -> -5; 2 -> 0; else -> 5 }, .25f + .12f * e.size); burst(e.x, e.y, 6 + e.size * 4, listOf(RockTints[e.size - 1], Color.White, Color(0xFFFFE08A)), 1.8f + e.size * .9f, 1 + e.size); blast(e.x, e.y, RockRules.radius(e.size), RockTints[e.size - 1], 3 + e.size * 3, 1.2f + e.size * .5f)
                view.shake = max(view.shake, when (e.size) { 3 -> .4f; 2 -> .2f; else -> .08f })
                if (view.pops.size < 12) view.pops += RockPop(e.x, e.y, "+${RockRules.points(e.size)}", RockTints[e.size - 1]) }
            RockEvent.SAUCER -> { view.hum = 0f; store.playClip("rock_saucer.wav", if (e.size == 1) 4 else 0, .32f); shout(if (e.size == 1) "A small saucer!" else "A saucer!", 900) }
            RockEvent.SAUCER_SHOT -> store.playClip("rock_zap.wav", 0, .22f)
            RockEvent.SAUCER_DOWN -> { store.playClip("rock_boom.wav", 3, .5f); burst(e.x, e.y, 22, listOf(RockSaucerTint, Color.White, Color(0xFF9DF3FF)), 4f, 6); blast(e.x, e.y, .7f, RockSaucerTint, 8, 2.4f, stone = false); view.shake = max(view.shake, .35f); if (e.count > 0) view.pops += RockPop(e.x, e.y, "+${e.count}", RockSaucerTint) }
            RockEvent.SAUCER_GONE -> {}
            RockEvent.HIT -> { view.shake = 1f; view.flash = 1f; store.playClip("rock_boom.wav", -3, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); burst(e.x, e.y, 26, listOf(RockShipTint, Color.White, Color(0xFFFFE08A)), 3.5f, 7); blast(e.x, e.y, 1.1f, Color(0xFFFFB347), 10, 2.6f, stone = false)
                fails = run.state.fails; lives = run.state.lives; if (!endless) shout("Hit! The ship comes back", 1300) else if (run.state.lives > 0) shout(if (run.state.lives == 1) "Last ship, careful!" else "${run.state.lives} ships left", 1300) }
            RockEvent.BACK -> store.playClip("rock_jump.wav", 5, .3f)
            RockEvent.HYPER -> { view.jumpFrom = Offset(e.x, e.y); view.jumpAge = 0f; store.playClip("rock_jump.wav", 0, .45f) }
            RockEvent.HYPER_BACK -> { view.jumpFrom = Offset(e.x, e.y); view.jumpAge = 0f; burst(e.x, e.y, 12, listOf(RockShipTint, Color.White), 2f) }
            RockEvent.WAVE -> { wave = run.state.wave; store.playClip("rock_wave.wav", 0, .45f); shout("Wave ${run.state.wave}") }
            RockEvent.LIFE -> { lives = run.state.lives; store.playClip("jet_pickup.wav", 2, .5f); shout("An extra ship!") }
            RockEvent.CLEAR -> if (!endless) { finished = true; view.flash = .6f; store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress); shout("All clear!", 1500)
                val s = run.toState(); scope.launch { rockWait(1600); store.recordVaultWin(game, s.score, "Rocks cleared!", RockRules.stars(s.fails)) } } else { store.playEffect(FoleyEffect.SUGAR_SPECIAL); shout("Wave cleared!", 1300) }
            RockEvent.OVER -> { finished = true; val p = run.state.score; store.updateVaultBestScore(game, p); scope.launch { rockWait(900); store.recordVaultLoss(game, if (p > best && best > 0) "A new best!" else "Well flown!", "${grouped(p)} points, wave ${run.state.wave}." + if (best > p) " Your best is ${grouped(best)}." else "") } }
        }
        if (shots > 0) store.playClip("rock_fire.wav", 0, .22f)
        run.events.clear()
        val s = run.state; if (s.score != score) score = s.score; val m = rockMass(s); if (m != left) left = m
    }
    fun stepView(dt: Float) {
        view.step(dt); val s = run.state
        if (run.thrusting && run.alive && !finished) { view.puff -= dt; val r = view.motes.rng
            val bx = s.x - sin(s.angle) * .3f; val by = s.y + cos(s.angle) * .3f
            view.motes.add(bx, by, -sin(s.angle + (r.nextFloat() - .5f) * .6f) * 3f + s.vx, cos(s.angle + (r.nextFloat() - .5f) * .6f) * 3f + s.vy, .04f + .04f * r.nextFloat(), .3f, listOf(Color(0xFFFFE08A), Color(0xFFFF9A3C), Color(0xFFFF5A8A))[r.nextInt(3)], 0f)
            if (view.puff <= 0f) { view.puff = .26f; store.playClip("rock_thrust.wav", 0, .14f) } }
        if (s.saucer != null) { view.hum -= dt; if (view.hum <= 0f) { view.hum = .7f; store.playClip("rock_saucer.wav", if (s.saucer.small) 4 else 0, .16f) } }
    }
    fun sync() { run.turning = (view.keyTurn + (if (view.held and 1 != 0) -1 else 0) + (if (view.held and 2 != 0) 1 else 0)).coerceIn(-1, 1); run.thrusting = view.keyThrust || view.held and 8 != 0; run.firing = view.keyFire || view.held and 16 != 0 }
    clock.pace = if (own.slow) .8f else 1f
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); stepView(dt) }, onPause = { view.held = 0; view.keyTurn = 0; view.keyThrust = false; view.keyFire = false; sync() }) { run.step(1f / clock.hz) }
    LaunchedEffect(run, clock.waiting) { if (clock.waiting) clock.still { dt -> view.time += dt; true } }

    GameTable(ratio = { RockRules.W / (RockRules.H + ROCK_STRIP) },
        top = { m, wide -> if (endless) GoalCard(m, if (wide) "Wave $wave" else "Wave $wave  ·  Best ${grouped(max(best, score))}", grouped(score), if (best > 0) min(1f, score / best.toFloat()) else null, "$lives", if (lives == 1) "ship" else "ships", low = lives <= 1)
            else GoalCard(m, if (wide) "Level $level" else "Level $level  ·  Clear the rocks", grouped(score), 1f - left / total.toFloat(), "$fails", if (fails == 1) "hit" else "hits") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); load(RockRules.new(level, endless, Random.nextInt(1, 1_000_000))) } },
            { ToolTile(it, Icons.Rounded.Speed, "Slower", active = own.slow, ready = !finished) { store.playTap(); keep(own.copy(slow = !own.slow)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }) }
    ) { _ ->
        val shape = RoundedCornerShape(24.dp)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> when (k) {
                in LeftKeys -> { if (d) clock.go(); view.keyTurn = if (d) -1 else if (view.keyTurn < 0) 0 else view.keyTurn; sync(); true }
                in RightKeys -> { if (d) clock.go(); view.keyTurn = if (d) 1 else if (view.keyTurn > 0) 0 else view.keyTurn; sync(); true }
                in UpKeys -> { if (d) clock.go(); view.keyThrust = d; sync(); true }
                Key.Spacebar, Key.Enter -> { if (d) clock.go(); view.keyFire = d; sync(); true }
                Key.DirectionDown, Key.S, Key.H -> { if (d) { clock.go(); run.hyperspace() }; true }
                else -> false } }
            .semantics { contentDescription = "Your ship among drifting rocks. Buttons along the bottom: turn left, turn right, jump, thrust and fire. Score $score" }
            .pointerInput(session) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); val u = size.width / RockRules.W; var held = 0
                for (c in e.changes) { if (!c.pressed) continue; val p = c.position / u
                    val b = if (p.y < RockRules.H) 4 else when { p.x < 2.1f -> 0; p.x < 4.0f -> 1; p.x < 6.0f -> 2; p.x < 7.9f -> 3; else -> 4 }
                    if (b == 2) { if (c.changedToDown() && !finished) { clock.go(); run.hyperspace() } } else held = held or (1 shl b)
                    if (c.changedToDown() && !finished) clock.go(); c.consume() }
                if (finished) held = 0
                if (held != view.held) { if (held and (held xor view.held) != 0) store.playClip("rock_click.wav", 0, .18f); view.held = held; sync() } } } }
        ) {
            Canvas(Modifier.fillMaxSize().graphicsLayer {}) { val u = size.width / RockRules.W; drawRockSpace(u, dark) }
            Canvas(Modifier.fillMaxSize()) { clock.frame; val u = size.width / RockRules.W; drawRockScene(run, view, clock, u, ink) }
            StartCard(clock, "Tap to start", "Turn, thrust and fire", show = !finished, at = BiasAlignment(0f, -.2f))
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 40.dp)) { Cheer(cheer) }
    }
}

/** How much rock is left, counting a big rock as the seven hits it takes. */
private fun rockMass(s: RockState) = s.rocks.sumOf { when (it.size) { 3 -> 7; 2 -> 3; else -> 1 }.toInt() }

// ==================== DRAWING ====================

/** Deep space by night, a violet dusk by day: soft clouds of dust, a ringed planet and stars. Drawn once. */
private fun DrawScope.drawRockSpace(u: Float, dark: Boolean) {
    val fh = RockRules.H * u
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF05071A), Color(0xFF120E34), Color(0xFF1A0F2E)) else listOf(Color(0xFF1E2A6A), Color(0xFF4A3590), Color(0xFF8A4A8E)), 0f, fh), size = Size(size.width, fh))
    for (i in 0 until 7) { val c = Offset(size.width * scatter(i, 21), fh * scatter(i, 22)); val r = u * (2.5f + 3f * scatter(i, 23)); val tint = listOf(Color(0xFF4A6BFF), Color(0xFFFF5AB4), Color(0xFF5AE0FF))[i % 3]
        drawCircle(SafeBrush.radialGradient(listOf(tint.copy(alpha = if (dark) .14f else .18f), Color.Transparent), c, r), r, c) }
    // A far ringed planet.
    val pc = Offset(size.width * .8f, fh * .18f); val pr = u * .9f
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFC9A8), Color(0xFFB0587A), Color(0xFF3A1A40)), pc - Offset(pr * .4f, pr * .4f), pr * 1.8f), pr, pc, alpha = .85f)
    rotate(-18f, pc) { drawOval(Color(0xFFFFE0C0), pc - Offset(pr * 1.7f, pr * .32f), Size(pr * 3.4f, pr * .64f), alpha = .5f, style = Stroke(u * .06f)) }
    for (i in 0 until 90) { val c = Offset(size.width * scatter(i, 31), fh * scatter(i, 32)); val b = scatter(i, 33)
        drawCircle(Color.White, u * (.015f + .03f * b), c, alpha = .35f + .55f * b); if (b > .93f) { drawLine(Color.White, c - Offset(u * .12f, 0f), c + Offset(u * .12f, 0f), u * .015f, alpha = .5f); drawLine(Color.White, c - Offset(0f, u * .12f), c + Offset(0f, u * .12f), u * .015f, alpha = .5f) } }
    // The control strip: dark glass with a lit edge.
    drawRect(Brush.verticalGradient(listOf(Color(0xFF15183A), Color(0xFF0B0C22)), fh, size.height), Offset(0f, fh), Size(size.width, size.height - fh))
    drawLine(RockShipTint, Offset(0f, fh), Offset(size.width, fh), u * .04f, alpha = .6f)
}

private fun DrawScope.rockGlow(p: Path, c: Color, w: Float, alpha: Float = 1f) {
    drawPath(p, c, alpha = .12f * alpha, style = Stroke(w * 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, c, alpha = .3f * alpha, style = Stroke(w * 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, c, alpha = alpha, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, Color.White, alpha = .75f * alpha, style = Stroke(w * .35f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** A place, and the same place one field over wherever a thing of [r] pokes over an edge. */
private inline fun rockCopies(x: Float, y: Float, r: Float, draw: (Float, Float) -> Unit) {
    val xs = if (x < r) listOf(x, x + RockRules.W) else if (x > RockRules.W - r) listOf(x, x - RockRules.W) else listOf(x)
    val ys = if (y < r) listOf(y, y + RockRules.H) else if (y > RockRules.H - r) listOf(y, y - RockRules.H) else listOf(y)
    for (a in xs) for (b in ys) draw(a, b)
}
private fun rockBlend(a: Float, b: Float, k: Float, size: Float) = if (abs(b - a) > size / 2) b else a + (b - a) * k

private val RockDeep = Color(0xFF181226)

/** A solid tumbling rock lit from the upper left: a shaded body, lumps, craters with a lit lip, and a neon rim light on the far side. */
private fun DrawScope.drawRock(c: Offset, size: Int, id: Int, turn: Float, u: Float, path: Path) {
    val r = RockRules.radius(size) * u; val o = RockRules.outline(id); val tint = RockTints[size - 1]
    path.rewind(); for (i in o.indices) { val a = turn + i * 2 * PI.toFloat() / o.size; val q = c + Offset(cos(a), sin(a)) * (r * o[i]); if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y) }; path.close()
    val lit = lerp(Color(0xFFE6D8D2), tint, .22f); val mid = lerp(Color(0xFF7C6878), tint, .16f)
    drawCircle(SafeBrush.radialGradient(listOf(tint.copy(alpha = .26f), tint.copy(alpha = .08f), Color.Transparent), c, r * 1.55f), r * 1.55f, c)
    drawPath(path, SafeBrush.radialGradient(listOf(lit, mid, RockDeep), c - Offset(r * .45f, r * .5f), r * 1.8f))
    clipPath(path) {
        // Lumps and hollows in the stone.
        for (k in 0..3) { val a = turn + .7f + k * 1.7f + id; val fc = c + Offset(cos(a), sin(a)) * (r * .62f); drawCircle(RockDeep, r * (.26f + .07f * ((id + k) % 3)), fc, alpha = .2f) }
        for (k in 0..1) { val a = turn + 2.4f + k * 3.1f + id * .7f; val fc = c + Offset(cos(a), sin(a)) * (r * .35f); drawCircle(lit, r * .16f, fc, alpha = .18f) }
        // Craters: a dark bowl, its upper-left wall in shadow, a lit lip on the lower right.
        for (k in 0..2) { val a = turn + 1.3f + k * 2.1f; val cc = c + Offset(cos(a), sin(a)) * (r * (.42f - k * .1f)); val cr = r * (.2f - k * .045f)
            drawCircle(RockDeep, cr, cc, alpha = .55f); drawCircle(mid, cr * .8f, cc + Offset(cr * .2f, cr * .2f), alpha = .85f)
            drawArc(lit, -20f, 130f, false, cc - Offset(cr, cr), Size(cr * 2, cr * 2), alpha = .7f, style = Stroke(u * .028f, cap = StrokeCap.Round)) }
        // The night side.
        drawRect(Brush.linearGradient(listOf(Color.Transparent, RockDeep.copy(alpha = .6f)), c - Offset(r * .1f, r * .1f), c + Offset(r, r)), c - Offset(r * 1.3f, r * 1.3f), Size(r * 2.6f, r * 2.6f))
    }
    drawPath(path, RockDeep, alpha = .7f, style = Stroke(u * .025f, join = StrokeJoin.Round))
    // Rim light: neon on the far edge, a soft white catch on the near one.
    val rim = Brush.linearGradient(listOf(Color.Transparent, Color.Transparent, tint), c - Offset(r, r), c + Offset(r * .8f, r * .8f))
    drawPath(path, rim, alpha = .35f, style = Stroke(u * .16f, join = StrokeJoin.Round)); drawPath(path, rim, style = Stroke(u * .05f, join = StrokeJoin.Round))
    drawPath(path, Brush.linearGradient(listOf(Color.White.copy(alpha = .6f), Color.Transparent), c - Offset(r, r), c), style = Stroke(u * .03f, join = StrokeJoin.Round))
}

/** A broken-off chunk of rock or hull, tumbling. */
private fun DrawScope.drawRockChunk(c: Offset, r: Float, turn: Float, tint: Color, alpha: Float, path: Path) {
    val a = turn * PI.toFloat() / 180f; path.rewind()
    for (i in 0..3) { val q = a + i * 1.65f + (if (i == 2) .3f else 0f); val d = r * (if (i % 2 == 0) 1f else .72f); val p = c + Offset(cos(q), sin(q)) * d; if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }; path.close()
    drawPath(path, Brush.linearGradient(listOf(lerp(Color(0xFFE6D8D2), tint, .3f), RockDeep), c - Offset(r, r), c + Offset(r, r)), alpha = alpha)
    drawPath(path, tint, alpha = alpha * .8f, style = Stroke(r * .22f, join = StrokeJoin.Round))
}

/** The ship: swept blue wings with blinking tip lights, a bright hull and glass cockpit, and a glowing engine. */
private fun DrawScope.drawRockShip(c: Offset, angle: Float, u: Float, thrust: Boolean, t: Float, alpha: Float, path: Path) {
    rotate(angle * 180f / PI.toFloat(), c) {
        val ex = c + Offset(0f, u * .26f)
        drawCircle(SafeBrush.radialGradient(listOf(RockShipTint.copy(alpha = .2f * alpha), Color.Transparent), c, u * .7f), u * .7f, c)
        if (thrust) { val f = .42f + .16f * sin(t * 47f) + .07f * sin(t * 83f); val gc = ex + Offset(0f, u * .3f)
            drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFC46A).copy(alpha = .6f * alpha), Color(0xFFFF5A3C).copy(alpha = .2f * alpha), Color.Transparent), gc, u * .85f), u * .85f, gc)
            for ((w, l, col) in listOf(Triple(.16f, .28f + f, Color(0xFFFF5A3C)), Triple(.11f, .2f + f * .75f, Color(0xFFFFB347)), Triple(.05f, .1f + f * .45f, Color(0xFFFFF6D0)))) {
                path.rewind(); path.moveTo(ex.x - u * w, ex.y - u * .02f); path.quadraticTo(ex.x - u * w * .8f, ex.y + u * l * .5f, ex.x, ex.y + u * l); path.quadraticTo(ex.x + u * w * .8f, ex.y + u * l * .5f, ex.x + u * w, ex.y - u * .02f); path.close()
                drawPath(path, col, alpha = alpha) } }
        else drawCircle(SafeBrush.radialGradient(listOf(Color(0xFF9DF3FF).copy(alpha = .55f * alpha), Color.Transparent), ex, u * .24f), u * .24f, ex)
        // Wings.
        path.rewind(); path.moveTo(c.x, c.y - u * .2f); path.lineTo(c.x + u * .36f, c.y + u * .28f); path.lineTo(c.x + u * .26f, c.y + u * .36f); path.lineTo(c.x, c.y + u * .22f)
        path.lineTo(c.x - u * .26f, c.y + u * .36f); path.lineTo(c.x - u * .36f, c.y + u * .28f); path.close()
        drawPath(path, Brush.horizontalGradient(listOf(Color(0xFF26307A), Color(0xFF6A8CF0), Color(0xFF26307A)), c.x - u * .36f, c.x + u * .36f), alpha)
        drawPath(path, RockShipTint, alpha = .9f * alpha, style = Stroke(u * .028f, join = StrokeJoin.Round))
        // Hull.
        path.rewind(); path.moveTo(c.x, c.y - u * .5f); path.quadraticTo(c.x + u * .15f, c.y - u * .1f, c.x + u * .11f, c.y + u * .26f); path.lineTo(c.x - u * .11f, c.y + u * .26f); path.quadraticTo(c.x - u * .15f, c.y - u * .1f, c.x, c.y - u * .5f); path.close()
        drawPath(path, Brush.horizontalGradient(listOf(Color(0xFF7C8AAE), Color(0xFFF4F8FF), Color(0xFF5A6890)), c.x - u * .14f, c.x + u * .14f), alpha)
        drawPath(path, Color(0xFF141A44), alpha = .75f * alpha, style = Stroke(u * .02f))
        drawRect(Color(0xFF2E3350), Offset(c.x - u * .08f, c.y + u * .22f), Size(u * .16f, u * .06f), alpha = alpha)
        // Cockpit glass.
        drawOval(Brush.verticalGradient(listOf(Color(0xFFC8FFFF), Color(0xFF1E78C0)), c.y - u * .28f, c.y - u * .03f), Offset(c.x - u * .055f, c.y - u * .28f), Size(u * .11f, u * .25f), alpha = alpha)
        drawOval(Color.White, Offset(c.x - u * .036f, c.y - u * .25f), Size(u * .034f, u * .09f), alpha = .85f * alpha)
        val on = sin(t * 6f) > 0f
        drawCircle(Color(0xFFFF4A6A), u * .04f, Offset(c.x - u * .32f, c.y + u * .3f), alpha = (if (on) 1f else .3f) * alpha)
        drawCircle(Color(0xFF6AFF9A), u * .04f, Offset(c.x + u * .32f, c.y + u * .3f), alpha = (if (on) .3f else 1f) * alpha)
    }
}

private fun DrawScope.drawRockSaucer(c: Offset, small: Boolean, u: Float, t: Float, path: Path) {
    val s = u * (if (small) .62f else 1f)
    path.rewind(); path.moveTo(c.x - s * .5f, c.y); path.lineTo(c.x - s * .25f, c.y - s * .14f); path.lineTo(c.x + s * .25f, c.y - s * .14f); path.lineTo(c.x + s * .5f, c.y); path.lineTo(c.x + s * .25f, c.y + s * .15f); path.lineTo(c.x - s * .25f, c.y + s * .15f); path.close()
    path.moveTo(c.x - s * .5f, c.y); path.lineTo(c.x + s * .5f, c.y)
    path.moveTo(c.x - s * .18f, c.y - s * .14f); path.quadraticTo(c.x, c.y - s * .42f, c.x + s * .18f, c.y - s * .14f)
    drawPath(path, RockSaucerTint.copy(alpha = .2f)); rockGlow(path, RockSaucerTint, u * .045f)
    for (i in 0..2) drawCircle(listOf(Color(0xFF9DF3FF), Color(0xFFFFE08A), Color(0xFFFF8AD8))[(i + (t * 6f).toInt()) % 3], u * .035f, c + Offset((i - 1) * s * .22f, s * .07f))
}

private fun DrawScope.drawRockScene(r: RockRun, v: RockView, clock: GameClock, u: Float, ink: TextMeasurer) {
    val s = r.state; val b = r.before; val k = if (clock.waiting) 1f else clock.blend; val t = v.time; val fh = RockRules.H * u; val path = Path()
    val shake = if (v.shake > 0f) Offset(sin(t * 70f) * v.shake * u * .1f, cos(t * 63f) * v.shake * u * .08f) else Offset.Zero
    clipRect(0f, 0f, size.width, fh) {
        // A living sky: near stars twinkle and drift slowly past, a little faster when the ship is thrusting.
        for (i in 0 until 26) { val sp = .08f + .14f * scatter(i, 61); val x = ((scatter(i, 62) * RockRules.W - t * sp - s.x * .03f * (1f + i % 3)) % RockRules.W + RockRules.W) % RockRules.W
            val y = ((scatter(i, 63) * RockRules.H - s.y * .03f * (1f + i % 3)) % RockRules.H + RockRules.H) % RockRules.H; val tw = .5f + .5f * sin(t * (1.5f + 2f * scatter(i, 64)) + i)
            drawCircle(Color.White, u * (.025f + .02f * tw), Offset(x * u, y * u), alpha = .25f + .55f * tw) }
        translate(shake.x, shake.y) {
        val old = HashMap<Int, RockBody>(b.rocks.size * 2); for (q in b.rocks) old[q.id] = q
        for (q in s.rocks) { val p = old[q.id]; val x = if (p != null) rockBlend(p.x, q.x, k, RockRules.W) else q.x; val y = if (p != null) rockBlend(p.y, q.y, k, RockRules.H) else q.y
            rockCopies(x, y, RockRules.radius(q.size) * 1.1f) { a, c -> drawRock(Offset(a * u, c * u), q.size, q.id, q.turn, u, path) } }
        s.saucer?.let { q -> drawRockSaucer(Offset(q.x * u, q.y * u), q.small, u, t, path) }
        for (q in s.shots) { val c = Offset(q.x * u, q.y * u); val tint = if (q.foe) RockFoeTint else RockShipTint; val tail = Offset(q.vx, q.vy) * (u * .03f)
            drawLine(tint, c - tail, c, u * .07f, StrokeCap.Round, alpha = .45f); drawCircle(tint, u * .12f, c, alpha = .3f); drawCircle(Color.White, u * .05f, c) }
        // Explosions under the debris: fireball, white flash and the ring of shock.
        for (bm in v.booms) { val a = bm.age; val c = Offset(bm.x * u, bm.y * u); val rr = bm.r * u
            val g = 1f - a / .8f; val gr = rr * (1.1f + 1.4f * a); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE6A0).copy(alpha = .6f * g * g), Color(0xFFFF6A3C).copy(alpha = .3f * g), Color.Transparent), c, gr), gr, c)
            if (a < .22f) { val q = a / .22f; val fr = rr * (.7f + 1.5f * q); drawCircle(SafeBrush.radialGradient(listOf(Color.White.copy(alpha = 1f - q), bm.tint.copy(alpha = (1f - q) * .7f), Color.Transparent), c, fr), fr, c) }
            val q = min(1f, a / .5f); val e = 1f - (1f - q) * (1f - q) * (1f - q)
            if (q < 1f) { drawCircle(bm.tint, rr * (.4f + 2.3f * e), c, alpha = (1f - q) * .85f, style = Stroke(u * (.14f * (1f - e) + .02f))); drawCircle(Color.White, rr * (.4f + 2.3f * e), c, alpha = (1f - q) * .6f, style = Stroke(u * .02f)) } }
        v.motes.each { m -> val c = Offset(m.x * u, m.y * u)
            when (m.kind) {
                1 -> { val a = m.turn * PI.toFloat() / 180f; val d = Offset(cos(a), sin(a)) * (m.r * u); drawLine(m.color, c - d, c + d, u * .04f, StrokeCap.Round, alpha = (1f - m.k)) }
                2 -> drawRockChunk(c, m.r * u, m.turn, m.color, 1f - m.k * m.k, path)
                3 -> drawCircle(SafeBrush.radialGradient(listOf(m.color.copy(alpha = .3f * (1f - m.k)), Color.Transparent), c, m.r * u + 1f), m.r * u + 1f, c)
                else -> drawCircle(m.color, m.r * u * (1f - .5f * m.k), c, alpha = 1f - m.k) } }
        if (v.jumpAge < .6f) { val a = v.jumpAge / .6f; for (i in 0..2) drawCircle(RockShipTint, u * (.2f + a * (1.2f + i * .4f)), Offset(v.jumpFrom.x * u, v.jumpFrom.y * u), alpha = (1f - a) * .7f, style = Stroke(u * .04f)) }
        if (r.alive && !r.over) { val x = rockBlend(b.x, s.x, k, RockRules.W); val y = rockBlend(b.y, s.y, k, RockRules.H); val a = b.angle + (s.angle - b.angle) * k
            val blink = if (s.safe > 0f && s.safe < .8f && sin(t * 30f) < 0f) .35f else 1f
            rockCopies(x, y, .5f) { px, py -> val c = Offset(px * u, py * u); drawRockShip(c, a, u, r.thrusting, t, blink, path)
                if (s.safe > 0f) { drawCircle(RockShipTint, u * .62f, c, alpha = .12f); drawCircle(RockShipTint, u * .62f, c, alpha = .5f * blink, style = Stroke(u * .035f)) } } }
        // Points float up from where they were won, easing out as they fade.
        for (p in v.pops) { val a = p.age; val rise = 1f - (1f - a) * (1f - a); val pop = if (a < .15f) .6f + a / .15f * .55f else 1.15f - min(.15f, (a - .15f)) 
            boardWords(ink, p.text, Offset(p.x * u, (p.y - .3f - rise * .9f) * u), u * .46f * pop / density, lerp(p.tint, Color.White, .45f), shadow = true, alpha = if (a < .6f) 1f else (1f - a) / .4f, outline = Color(0xFF0A0820)) }
        if (s.calm > 0f && s.endless) boardWords(ink, "Wave ${s.wave + 1}", Offset(size.width / 2, fh * .42f), u * .55f / density, Color.White, shadow = true, outline = Color(0xD0160C26), alpha = min(1f, (2.2f - s.calm) * 2f))
    } }
    if (v.flash > 0f) drawRect(Color.White, size = Size(size.width, fh), alpha = v.flash * .25f)
    drawRockButtons(v.held or (if (v.keyTurn < 0) 1 else 0) or (if (v.keyTurn > 0) 2 else 0) or (if (v.keyThrust) 8 else 0) or (if (v.keyFire) 16 else 0) or (if (s.hyper > 0f) 4 else 0), s.cool > 0f, u, fh, ink, path)
}

/** The five round buttons, lit while pressed. */
private fun DrawScope.drawRockButtons(held: Int, cooling: Boolean, u: Float, top: Float, ink: TextMeasurer, path: Path) {
    val cy = top + u * 1.45f
    for (i in 0..4) {
        val c = Offset(RockButtonX[i] * u, cy); val r = u * (if (i == 2) .62f else .86f); val on = held and (1 shl i) != 0
        val tint = when (i) { 3 -> Color(0xFFFFA64A); 4 -> Color(0xFFFF6EC7); 2 -> RockSaucerTint; else -> RockShipTint }
        drawCircle(Color.Black, r, c + Offset(0f, u * .07f), alpha = .4f)
        drawCircle(SafeBrush.radialGradient(listOf(tint.copy(alpha = if (on) .75f else .22f), tint.copy(alpha = if (on) .35f else .06f)), c - Offset(r * .3f, r * .3f), r * 1.4f), r, c)
        drawCircle(tint, r, c, alpha = if (on) 1f else .7f, style = Stroke(u * .05f)); if (on) drawCircle(tint, r * 1.15f, c, alpha = .25f, style = Stroke(u * .1f))
        val g = if (i == 2 && cooling) .35f else 1f; val w = u * .07f; val ic = Color.White.copy(alpha = g)
        path.rewind()
        when (i) {
            0, 1 -> { val sgn = if (i == 0) 1f else -1f; val rr = r * .4f
                path.addArc(androidx.compose.ui.geometry.Rect(c - Offset(rr, rr), Size(rr * 2, rr * 2)), if (i == 0) 0f else 180f, if (i == 0) -270f else 270f)
                drawPath(path, ic, style = Stroke(w, cap = StrokeCap.Round))
                val end = c + Offset(0f, rr); path.rewind(); path.moveTo(end.x + sgn * r * .2f, end.y); path.lineTo(end.x - sgn * r * .04f, end.y - r * .17f); path.lineTo(end.x - sgn * r * .04f, end.y + r * .17f); path.close()
                drawPath(path, ic) }
            2 -> for (q in 0..2) drawCircle(ic, r * (.16f + q * .12f), c, style = Stroke(w * .7f))
            3 -> { path.moveTo(c.x, c.y - r * .45f); path.quadraticTo(c.x + r * .42f, c.y, c.x, c.y + r * .42f); path.quadraticTo(c.x - r * .42f, c.y, c.x, c.y - r * .45f); path.close(); drawPath(path, ic, style = Stroke(w, join = StrokeJoin.Round)); drawCircle(ic, r * .1f, c + Offset(0f, r * .12f)) }
            else -> { for (q in 0 until 8) { val a = q * PI.toFloat() / 4; drawLine(ic, c + Offset(cos(a), sin(a)) * (r * .2f), c + Offset(cos(a), sin(a)) * (r * (if (q % 2 == 0) .48f else .36f)), w, StrokeCap.Round) }; drawCircle(ic, r * .1f, c) }
        }
        boardWords(ink, RockButtonWords[i], Offset(c.x, top + u * 2.85f), 12f, Color.White.copy(alpha = .8f), FontWeight.Bold)
    }
}


// ==================== COVER AND GUIDE ====================

/** A small field for the guide and the cover: space, then whatever [block] draws, with [u] the size of one unit. */
private fun DrawScope.rockDemo(units: Float, block: DrawScope.(u: Float) -> Unit) {
    val u = size.width / units
    drawRect(Brush.verticalGradient(if (Look.dark) listOf(Color(0xFF05071A), Color(0xFF120E34)) else listOf(Color(0xFF1E2A6A), Color(0xFF6A3F8F))))
    for (i in 0 until 40) { val b = scatter(i, 33); drawCircle(Color.White, u * (.015f + .03f * b), Offset(size.width * scatter(i, 31), size.height * scatter(i, 32)), alpha = .35f + .5f * b) }
    block(u)
}

internal val RockBlasterCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val bh = h * .86f; val bw = min(w * .86f, bh * 1.62f); val x0 = (w - bw) / 2; val y0 = (h - bh) / 2; val path = Path()
    drawRoundRect(Color.Black, Offset(x0, y0 + h * .03f), Size(bw, bh), CornerRadius(bh * .12f), alpha = .22f)
    clipRect(x0, y0, x0 + bw, y0 + bh) { translate(x0, y0) {
        val u = bh / 4f
        drawRect(Brush.verticalGradient(if (Look.dark) listOf(Color(0xFF05071A), Color(0xFF1A1040)) else listOf(Color(0xFF1E2A6A), Color(0xFF7A3F8F))), size = Size(bw, bh))
        for (i in 0 until 30) { val b = scatter(i, 33); drawCircle(Color.White, u * (.015f + .03f * b), Offset(bw * scatter(i, 31), bh * scatter(i, 32)), alpha = .4f + .5f * b) }
        drawRock(Offset(bw * .72f, bh * .36f), 3, 4, .3f, u * 1.15f, path); drawRock(Offset(bw * .9f, bh * .8f), 2, 9, 1f, u, path); drawRock(Offset(bw * .5f, bh * .14f), 1, 12, 2f, u, path)
        val sc = Offset(bw * .24f, bh * .66f); val a = .95f; drawRockShip(sc, a, u * 1.3f, true, .3f, 1f, path)
        for (i in 1..3) { val c = sc + Offset(sin(a), -cos(a)) * (u * (.55f + i * .42f)); drawCircle(RockShipTint, u * .1f, c, alpha = .35f); drawCircle(Color.White, u * .045f, c) }
    } }
    drawRoundRect(Color.White, Offset(x0, y0), Size(bw, bh), CornerRadius(bh * .12f), style = Stroke(bh * .015f), alpha = .6f)
}

internal val RockBlasterGuide = arcadeGuide(
    GuidePage("Turn, thrust and fire", "Hold the round buttons to turn and thrust. Hold Fire, or tap the sky, to shoot.", 3f) { t, ink -> rockDemo(10f) { u ->
        val fh = size.height - u * 3.3f; val a = sin(t * 1.4f) * 1.2f; val c = Offset(size.width / 2, fh * .55f); drawRockShip(c, a, u * 1.3f, t % 1.5f > .7f, t, 1f, Path())
        for (i in 0..2) { val q = ((t * 2.5f + i / 3f) % 1f); drawCircle(Color.White, u * .06f, c + Offset(sin(a), -cos(a)) * (u * (.8f + q * 3f)), alpha = 1f - q) }
        drawRect(Color(0xFF0B0C22), Offset(0f, fh), Size(size.width, size.height - fh)); drawRockButtons(if (a > 0f) 2 or 16 else 1 or 16, false, u, fh, ink, Path()) } },
    GuidePage("Break the rocks", "A big rock splits in two, then two again. Small ones turn to dust. Clear them all.", 3f) { t, _ -> rockDemo(8f) { u ->
        val c = Offset(size.width * .55f, size.height * .45f); val p = Path()
        if (t < 1f) drawRock(c, 3, 3, t * .4f, u, p) else if (t < 2f) for (i in -1..1 step 2) drawRock(c + Offset(i * (t - 1f) * u * 1.4f, -(t - 1f) * u * .4f * i), 2, 5 + i, t, u, p)
        else for (i in 0..3) { val a = i * 1.6f + .5f; drawRock(c + Offset(cos(a), sin(a)) * ((t - 2f) * u * 1.8f + u * .6f), 1, 9 + i, t, u, p) }
        drawRockShip(Offset(size.width * .15f, size.height * .6f), 1.35f, u * 1.2f, false, t, 1f, p) } },
    GuidePage("Mind the saucers", "Saucers fly across and shoot. The small one aims at you, and is worth the most.", 3f) { t, _ -> rockDemo(8f) { u ->
        val p = Path(); val sc = Offset(size.width * (.1f + t / 3f * .8f), size.height * .3f); drawRockSaucer(sc, false, u * 1.2f, t, p)
        for (i in 0..1) { val q = ((t * .9f + i * .5f) % 1f); val c = sc + Offset(-u * q * 1.5f, u * q * 3f); drawCircle(RockFoeTint, u * .12f, c, alpha = .35f); drawCircle(Color.White, u * .05f, c) }
        drawRockShip(Offset(size.width * .4f, size.height * .78f), 0f, u * 1.2f, false, t, 1f, p) } },
    GuidePage("Jump away", "In a tight spot, Jump takes you somewhere else at random. It may not be safer!", 3f) { t, _ -> rockDemo(8f) { u ->
        val p = Path(); drawRock(Offset(size.width * .3f, size.height * .4f), 3, 7, t * .3f, u, p); drawRock(Offset(size.width * .45f, size.height * .7f), 2, 8, t * .5f, u, p)
        val a = Offset(size.width * .36f, size.height * .56f); val b = Offset(size.width * .78f, size.height * .3f); val k = (t % 3f)
        if (k < 1f) drawRockShip(a, .4f, u * 1.2f, false, t, 1f, p) else if (k < 1.5f) { val q = (k - 1f) / .5f; for (i in 0..2) { drawCircle(RockShipTint, u * (.2f + q * (1f + i * .4f)), a, alpha = 1f - q, style = Stroke(u * .04f)); drawCircle(RockShipTint, u * (.2f + q * (1f + i * .4f)), b, alpha = q, style = Stroke(u * .04f)) } }
        else drawRockShip(b, .4f, u * 1.2f, false, t, 1f, p) } }
)

/** Waits on the screen's own frames rather than a timer thread, so it keeps pace with the game. */
private suspend fun rockWait(ms: Long) { val t0 = withFrameMillis { it }; while (withFrameMillis { it } - t0 < ms) Unit }
