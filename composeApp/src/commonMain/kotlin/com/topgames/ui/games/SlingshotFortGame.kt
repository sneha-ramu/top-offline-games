package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private class FortNote(val x: Float, val y: Float, val words: String, val big: Boolean) { var age = 0f }
private class FortPuff(val x: Float, val y: Float, val r: Float) { var age = 0f }

private class FortView {
    val dust = Motes(220); val path = Path(); val notes = ArrayList<FortNote>(); val puffs = ArrayList<FortPuff>(); val trail = ArrayList<Offset>()
    /** How far the fort has come in, how the band swings after a throw, how the next critter hops up to the sling. */
    var enter = 0f; var snap = 0f; var load = 1f; var shake = 0f; var time = 0f; var trailFor = 0f; var fear = 0f
    fun step(r: FortRun, dt: Float) {
        time += dt; enter = min(1f, enter + dt * 1.7f); snap *= exp(-5f * dt); load = min(1f, load + dt * 2.2f); shake *= exp(-7f * dt); dust.step(dt); fear = max(0f, fear - dt)
        notes.forEach { it.age += dt }; notes.removeAll { it.age > 1.1f }; puffs.forEach { it.age += dt }; puffs.removeAll { it.age > .7f }
        if (r.flyers.isNotEmpty()) { fear = 1f; trailFor += dt; if (trailFor > .035f) { trailFor = 0f; r.flyers.filter { !it.struck }.forEach { trail += Offset(it.body.x, it.body.y) }; while (trail.size > 120) trail.removeAt(0) } }
    }
    fun reset() { dust.clear(); notes.clear(); puffs.clear(); trail.clear(); enter = 0f; load = 1f; snap = 0f }
}

@Composable
internal fun SlingshotFortGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SlingshotFortBoard(game, state, store, endless) }
}

@Composable
private fun SlingshotFortBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<FortState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) }
    var run by remember(session) { mutableStateOf(FortRun(saved ?: Fort.new(level, endless, Random.nextInt(1, 1_000_000)))) }
    /** The fort as it lay before the last throw, until everything is quiet again. */
    var kept by remember(session) { mutableStateOf(run.state) }
    val clock = remember(session) { GameClock() }; val view = remember(session) { FortView() }; val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val dark = Look.dark
    var finished by remember(session) { mutableStateOf(false) }; var over by remember(session) { mutableStateOf(false) }; var shots by remember(session) { mutableIntStateOf(run.shots) }; var points by remember(session) { mutableIntStateOf(run.points) }; var imps by remember(session) { mutableIntStateOf(run.impsLeft) }; var fort by remember(session) { mutableIntStateOf(run.state.fort) }
    var pull by remember(session) { mutableStateOf<Offset?>(null) }; var aimBy by remember(session) { mutableStateOf(Offset(-1.75f, .55f)) }; var keys by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { kept }
    fun shout(s: String) { scope.launch { cheer = s; delay(1100); if (cheer == s) cheer = null } }
    fun load(s: FortState) { run = FortRun(s); kept = run.state; view.reset(); shots = run.shots; points = run.points; imps = run.impsLeft; fort = s.fort; pull = null; keys = false; over = false; clock.pace = 1f }
    LaunchedEffect(session) { clock.go() }

    fun react() {
        var loud = 0f
        for (e in run.events) when (e.event) {
            FortEvent.THROW -> { store.playClip("arcade_sling.wav", (e.power * 4).toInt() - 2, .9f); view.snap = 1f; view.trail.clear() }
            FortEvent.KNOCK -> { if (e.power > loud) loud = e.power; repeat(4) { val r = view.dust.rng; view.dust.add(e.x, e.y, (r.nextFloat() - .5f) * 3f, -r.nextFloat() * 2f, .08f + .1f * r.nextFloat(), .5f, Color.White.copy(alpha = .7f), 1f, .3f) } }
            FortEvent.POWER -> { view.puffs += FortPuff(e.x, e.y, if (e.critter == FortCritter.BOOM) 3f else .9f); if (e.critter == FortCritter.BOOM) { view.shake = 1f; store.playClip("arcade_bump.wav", -3, 1f); haptic.performHapticFeedback(HapticFeedbackType.LongPress) } else store.playClip("arcade_hop.wav", if (e.critter == FortCritter.TRIO) 4 else 0, .9f) }
            FortEvent.BREAK -> { val t = e.thing!!; val k = t.piece.kind; store.playClip(when (k) { Fort.GLASS -> "arcade_glass_break.wav"; Fort.WOOD -> "arcade_wood_break.wav"; else -> "arcade_stone_break.wav" }, view.dust.rng.nextInt(-2, 3), .8f); points = run.points
                repeat(9) { val r = view.dust.rng; val at = (r.nextFloat() - .5f); val b = t.body; view.dust.add(b.worldX(at * t.piece.w, (r.nextFloat() - .5f) * t.piece.h), b.worldY(at * t.piece.w, (r.nextFloat() - .5f) * t.piece.h), b.vx * .4f + (r.nextFloat() - .5f) * 5f, b.vy * .4f - r.nextFloat() * 4f, .06f + .09f * r.nextFloat(), .7f + .5f * r.nextFloat(), Color.White, 10f, 0f, k + 1, (r.nextFloat() - .5f) * 900f) } }
            FortEvent.IMP -> { imps = run.impsLeft; points = run.points; store.playClip("arcade_poof.wav", 0, .9f); store.playClip("marimba_win_note.wav", listOf(0, 4, 7, 12)[(run.state.imps - imps - 1).coerceIn(0, 3)], .7f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); view.puffs += FortPuff(e.x, e.y, .8f); view.notes += FortNote(e.x, e.y - .3f, "+300", true)
                repeat(10) { val r = view.dust.rng; val a = it * .628f; view.dust.add(e.x, e.y, cos(a) * (2f + 2f * r.nextFloat()), sin(a) * 2.5f - 2f, .09f + .05f * r.nextFloat(), .9f, Color.White, 5f, 0f, 9, 300f) } }
            FortEvent.POOF -> if (e.power > 0f) { store.playClip("arcade_poof.wav", 3, .5f); view.puffs += FortPuff(e.x, e.y, .6f) }
            FortEvent.NEXT -> { view.load = 0f }
            FortEvent.WON -> { over = true; finished = !endless; clock.pace = .45f; val s = run.toState(); val more = Fort.bonus(s); val sum = s.bank + s.points + more; shout(if (Fort.stars(s) == 3) "Perfect throw!" else "The fort is yours!"); store.playEffect(FoleyEffect.SUGAR_SPECIAL); haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                if (endless) store.updateVaultBestScore(game, sum)
                scope.launch { val next = if (endless) withContext(Dispatchers.Default) { Fort.next(s) } else null; if (next != null) kept = next; delay(500); clock.pace = 1f; delay(1100); if (next != null) { store.playEffect(FoleyEffect.SUGAR_SWAP); load(next) } else store.recordVaultWin(game, s.points + more, "Level $level done!", Fort.stars(s)) } }
        }
        run.events.clear(); if (loud > 0f) store.playEffect(FoleyEffect.WOOD_THUD, -(loud * 3).toInt())
        if (!over && run.shots > kept.shots && !run.busy) kept = run.toState()
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = { dt -> react(); view.step(run, dt) }) { if (run.busy) run.step() }

    fun throwIt(p: Offset) {
        if (run.fire(p.x, p.y)) {
            shots = run.shots
            aimBy = p
            keys = false
            react()
        } else if (run.ready && !over) {
            shout(if (p.x > -.1f) "Drag left, then release" else "Pull a little further")
        }
    }
    val goalStars = Fort.par(run.state)
    ArcadeTable(tall = .56f..1.35f, wide = 1.2f..1.9f,
        top = { m, wide -> val n = if (imps == 1) "1 imp left" else "$imps imps left"; if (endless) GoalCard(m, "Fort ${fort + 1}  ·  $n", grouped(run.state.bank + points), if (best > 0) (run.state.bank + points) / best.toFloat() else null, "$shots", "thrown") else GoalCard(m, if (wide) "Level $level" else "Level $level  ·  Three stars with $goalStars", n, 1f - imps / max(1, run.state.imps).toFloat(), "$shots", "thrown") },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !over && shots > 0) { store.playTap(); load(if (endless) kept.let { k -> FortRunStart.again(k) } else Fort.new(level, false, 0)) } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !over) }) }
    ) { wide ->
        val shape = RoundedCornerShape(28.dp)
        fun scaleOf(w: Float, h: Float) = min(w / (if (wide) 13.4f else 12.5f), h / 9.6f)
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .arcadeKeys { k, d -> if (over) false else when (k) {
                in UpKeys, in DownKeys, in LeftKeys, in RightKeys -> { if (d) { clock.go(); keys = true; val a = atan2(aimBy.y, -aimBy.x) + (if (k in UpKeys) .05f else if (k in DownKeys) -.05f else 0f); val l = (hypot(aimBy.x, aimBy.y) + (if (k in LeftKeys) .08f else if (k in RightKeys) -.08f else 0f)).coerceIn(.5f, Fort.PULL); val b = a.coerceIn(-.35f, 1.35f); aimBy = Offset(-cos(b) * l, sin(b) * l) }; true }
                Key.Spacebar, Key.Enter -> { if (d) { clock.go(); if (run.ready) throwIt(aimBy) else run.power() }; true }
                else -> false } }
            .semantics { contentDescription = "A sling on the left and a fort with $imps imps on the right. Drag left anywhere and release to throw" }
            .pointerInput(session, wide) { awaitEachGesture {
                val first = awaitFirstDown(); first.consume(); clock.go(); if (over) return@awaitEachGesture
                if (!run.ready) { if (run.power()) react(); return@awaitEachGesture }
                val m = scaleOf(size.width.toFloat(), size.height.toFloat()); var last = first.position; var creak = 0f; pull = Offset.Zero; keys = false
                while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == first.id } ?: break; c.consume(); last = c.position; val p = (last - first.position) / (m * 1.05f); val long = p.getDistance(); val k = if (long > Fort.PULL) p * (Fort.PULL / long) else p; pull = Offset(min(.15f, k.x), k.y.coerceIn(-1.3f, 1.45f))
                    val step = min(long, Fort.PULL); if (kotlin.math.abs(step - creak) > .42f) { if (step > creak) store.playClip("arcade_stretch.wav", (step * 3).toInt(), .35f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); creak = step }
                    if (!c.pressed) break }
                val p = pull ?: Offset.Zero; pull = null; throwIt(p)
            } }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; drawFortBoard(run, view, clock, pull ?: if (keys && run.ready) aimBy else null, scaleOf(size.width, size.height), dark, level, ink) }
        }
        Box(Modifier.align(Alignment.TopCenter).padding(top = 40.dp)) { Cheer(cheer) }
    }
}

/** Endless "start again" builds the same fort once more and keeps the points of the forts before. */
private object FortRunStart { fun again(s: FortState): FortState = Fort.next(s.copy(fort = s.fort - 1, shots = 99, points = 0, imps = 1)).copy(bank = s.bank) }

private fun DrawScope.drawFortBoard(r: FortRun, v: FortView, clock: GameClock, pull: Offset?, m: Float, dark: Boolean, level: Int, ink: TextMeasurer) {
    val w = size.width; val h = size.height; val path = v.path; val t = v.time; val b = clock.blend; val groundY = h - max(m * 1.5f, min(m * 3.4f, h * .17f)); val x0 = w * .5f - (10.15f - 2.35f) / 2 * m; val s = v.shake * m * .12f
    val jolt = Offset(sin(t * 90f) * s, cos(t * 77f) * s); 
    fun px(x: Float) = x0 + x * m + jolt.x
    fun py(y: Float) = groundY + y * m + jolt.y
    val land = fortLand(if (r.state.endless) r.state.fort / 2 else (level - 1) / 4, dark); drawFortSky(land, dark, m, groundY, t, path); drawFortGround(land, m, groundY, path)

    // Where the last one flew, to aim better this time.
    for ((i, o) in v.trail.withIndex()) if (i % 2 == 0) drawCircle(Color.White, m * .05f, Offset(px(o.x), py(o.y)), alpha = .55f)
    val come = 1f - (1f - v.enter) * (1f - v.enter) * (1f - v.enter); val shift = (1f - come) * 9f
    for ((i, q) in r.things.withIndex()) if (q.piece.kind == Fort.ROCK) drawFortPiece(q.piece, Offset(px(q.body.x + shift), py(q.body.y)), m, 0f, 0f, i, path)
    for (q in r.things) { val o = q.body; if (o.y > -1f) { val k = (1f + o.y).coerceIn(.2f, 1f); drawOval(Color.Black, Offset(px(o.x + shift) - q.piece.w * m * .62f, groundY - m * .04f), Size(q.piece.w * m * 1.24f, m * .13f), alpha = .18f * k) } }
    for (q in r.things) if (q.piece.kind != Fort.ROCK) { val o = q.body; val c = Offset(px(o.drawX(b) + shift), py(o.drawY(b))); val deg = o.drawAngle(b) * 180f / PI.toFloat(); val seed = (q.piece.x * 37 + q.piece.y * 91).toInt()
        if (q.piece.kind == Fort.IMP) { val f = r.flyers.firstOrNull()?.body; val to = if (f != null) Offset(f.x - o.x, f.y - o.y) else Offset(-o.x, -1f); val l = max(.1f, to.getDistance()); drawFortImp(c, q.piece.w * .5f * m, deg, if (v.fear > .2f || q.crack > .2f) 1 else 0, t, to / l, seed, path) } else drawFortPiece(q.piece, c, m, deg, q.crack, seed, path) }

    // The sling, with the next critter in its band.
    val foot = Offset(px(0f), groundY); val rest = Offset(0f, Fort.SLING_Y); val far = foot + Offset(m * .34f, -m * 1.98f); val close = foot + Offset(-m * .30f, -m * 1.98f); drawFortSling(foot, m, false, path)
    for (i in 2 downTo 1) { val k = r.ahead(if (r.ready) i else i - 1); val hop = kotlin.math.abs(sin(t * 3.4f + i * 1.3f)).let { it * it } * .16f * (if ((t + i) % 4f < 1.85f) 1f else 0f); val rr = r.size(k) * .82f; val x = -.56f - i * .72f + (1f - v.load) * -.5f; drawOval(Color.Black, Offset(px(x - rr), groundY - m * .05f), Size(rr * 2 * m, m * .14f), alpha = .2f); drawFortCritter(k, Offset(px(x), py(-rr - hop)), rr * m, 0f, 0, t + i, Offset(.9f, -.2f), path, 1f - hop * .4f) }
    if (r.ready) {
        val a = if (pull != null) r.aim(pull.x, pull.y) else null; val up = v.load; val at = if (a != null) Offset(a[0], a[1]) else Offset(rest.x - (1f - up) * 1.2f, rest.y + (1f - up) * 1.5f - 4 * .7f * up * (1 - up)); val c = Offset(px(at.x), py(at.y)); val kind = r.critter; val rad = r.size(kind); val power = if (pull != null) (pull.getDistance() / Fort.PULL).coerceAtMost(1f) else 0f
        if (a != null && power > .18f && pull!!.x < -.1f) { var x = a[0]; var y = a[1]; var vy = a[3]; var i = 0; while (i < 26 && y < -.05f) { val dt = .062f; x += a[2] * dt; y += vy * dt + .5f * Fort.G * dt * dt; vy += Fort.G * dt; i++; if (i > 1 && x > .2f) { val q = 1f - i / 27f; drawCircle(Color(0xFF3A2450), m * (.05f + .075f * q), Offset(px(x), py(y)), alpha = .35f * q); drawCircle(Color.White, m * (.035f + .065f * q), Offset(px(x), py(y)), alpha = .35f + .65f * q) } } }
        val hold = c + Offset(-rad * m * .55f, rad * m * .12f); val deg = if (a != null && power > .1f) atan2(a[3], a[2]) * 180f / PI.toFloat() else 0f
        if (up > .9f) drawFortBand(far, hold, m, true); drawFortCritter(kind, c, rad * m, deg, if (power > .12f) 1 else 0, t, Offset(1f, if (a != null) (a[3] / 14f).coerceIn(-1f, 1f) else 0f), path, 1f - .10f * power)
        drawFortSling(foot, m, true, path); if (up > .9f) { drawFortBand(close, hold, m, false); drawOval(Color(0xFF6E3A1E), hold - Offset(m * .10f, m * .16f), Size(m * .20f, m * .32f)) } else drawFortBand(close, foot + Offset(0f, -m * 1.9f), m, false)
        if (pull == null && r.shots == 0 && v.enter >= 1f && r.state.fort == 0 && level <= 2) { val k = (t % 2.4f) / 2.4f; val p = easeIn(k, .1f, .6f) * (1f - easeIn(k, .78f, .84f)); drawFinger(c + Offset(-m * 1.5f * p, m * (.35f + .5f * p)), m * 1.5f, 1f - easeIn(k, .86f, .98f), k in .06f.. .8f) }
    } else { val sw = sin(t * 34f) * v.snap * .35f; val mid = foot + Offset(m * (sw + .02f), -m * (1.92f - sw * .2f)); drawFortBand(far, mid, m, true); drawFortSling(foot, m, true, path); drawFortBand(close, mid, m, false) }

    for (f in r.flyers) { val o = f.body; val c = Offset(px(o.drawX(b)), py(o.drawY(b))); val deg = if (f.struck) o.drawAngle(b) * 180f / PI.toFloat() else atan2(o.vy, o.vx) * 180f / PI.toFloat(); if (!f.used && !f.struck) { val q = (t * 1.6f) % 1f; drawCircle(Color.White, o.r * m * (1.2f + .8f * q), c, style = Stroke(m * .05f), alpha = .7f * (1 - q)) }
        drawFortCritter(f.kind, c, o.r * m, deg, if (f.struck) 3 else 2, t, Offset(1f, .1f), path, if (f.struck) 1f else 1f + min(.14f, o.speed * .008f)) }
    for (p in v.puffs) { val k = p.age / .7f; val c = Offset(px(p.x), py(p.y)); if (p.r > 1.5f) drawCircle(Color.White, p.r * m * (.2f + .8f * easeIn(k, 0f, .6f)), c, style = Stroke(m * .22f * (1 - k)), alpha = .8f * (1 - k)); for (i in 0 until 8) { val a = i * .785f + p.x; val d = min(p.r, 1.1f) * m * (.25f + .65f * easeIn(k, 0f, .8f)); drawCircle(Color.White, min(p.r, 1.1f) * m * .42f * (1f - k * .6f), c + Offset(cos(a) * d, sin(a) * d * .8f), alpha = .85f * (1 - k)) } }
    v.dust.each { d -> val c = Offset(px(d.x), py(min(d.y, -.04f))); val a = (1f - d.k * d.k); if (d.kind == 0) drawCircle(d.color, max(0f, d.r) * m, c, alpha = .7f * (1 - d.k)) else drawFortShard(d.kind, c, d.r * m, d.turn, a, path) }
    for (n in v.notes) { val k = n.age / 1.1f; boardWords(ink, n.words, Offset(px(n.x), py(n.y - .9f * easeIn(k, 0f, 1f))), 24f, Color(0xFF5A2A10), alpha = .55f * (1f - easeIn(k, .6f, 1f))); boardWords(ink, n.words, Offset(px(n.x) - density, py(n.y - .9f * easeIn(k, 0f, 1f)) - 2f * density), 24f, Color(0xFFFFE45C), alpha = 1f - easeIn(k, .6f, 1f)) }
}

// ==================== COVER AND GUIDE ====================

internal val SlingshotFortCover: DrawScope.(TextMeasurer) -> Unit = { _ ->
    val w = size.width; val h = size.height; val m = h / 3.5f; val y = h * .90f; val path = Path(); val l = fortLand(0, Look.dark); drawRect(Brush.verticalGradient(listOf(l.turf, l.turfDark), y, h), Offset(0f, y), Size(w, h - y)); fun at(x: Float, up: Float) = Offset(w * .5f + x * m, y - up * m)
    fun p(k: Int, x: Float, b: Float, ww: Float, hh: Float, i: Int, f: Int = 0, deg: Float = 0f) = drawFortPiece(Fort.piece(k, 0f, 0f, ww, hh, f), at(x, b + if (f == 1) hh / 3 else hh / 2), m, deg, 0f, i, path)
    p(Fort.WOOD, .72f, 0f, .30f, 1.12f, 1); p(Fort.STONE, 1.78f, 0f, .30f, 1.12f, 2); p(Fort.WOOD, 1.25f, 1.12f, 1.6f, .26f, 3); p(Fort.GLASS, 1.62f, 1.38f, .5f, .5f, 5); p(Fort.WOOD, 1.62f, 1.88f, .72f, .55f, 6, 1); drawFortImp(at(1.25f, .40f), m * .40f, 0f, 1, 1f, Offset(-.9f, -.4f), 0, path)
    for (i in 0..4) drawCircle(Color.White, m * (.04f + .012f * i), at(-1.85f + i * .28f, .95f + .34f * i - .035f * i * i), alpha = .9f)
    drawFortCritter(FortCritter.PIP, at(-.20f, 1.95f), m * .62f, 8f, 2, 1f, Offset(1f, .3f), path, 1.06f)
}

private class FortDemo(val m: Float, val y: Float, val path: Path, val scope: DrawScope) { fun at(x: Float, up: Float) = Offset(x * m, y - up * m) }
private fun DrawScope.fortDemo(t: Float): FortDemo { val m = size.width / 9f; val y = size.height * .86f; val p = Path(); val l = fortLand(0, Look.dark); drawFortSky(l, Look.dark, m, y, t, p); drawFortGround(l, m, y, p); return FortDemo(m, y, p, this) }
private fun DrawScope.demoPiece(d: FortDemo, k: Int, x: Float, up: Float, w: Float, h: Float, i: Int, deg: Float = 0f, form: Int = 0) = drawFortPiece(Fort.piece(k, 0f, 0f, w, h, form), d.at(x, up + if (form == 1) h / 3 else h / 2), d.m, deg, 0f, i, d.path)

internal val SlingshotFortGuide = arcadeGuide(
    GuidePage("Pull back and let go", "Drag left anywhere to stretch the sling. The dots show where your critter will fly.", 3.6f) { t, _ ->
        val d = fortDemo(t); val foot = d.at(2f, 0f); val k = easeIn(t, .3f, 1.5f); val gone = t > 1.9f; val px = -1.5f * k; val py = .7f * k
        demoPiece(d, Fort.WOOD, 6.5f, 0f, .34f, 1.3f, 1, if (t > 2.5f) 60f * easeIn(t, 2.5f, 2.9f) else 0f); demoPiece(d, Fort.WOOD, 7.9f, 0f, .34f, 1.3f, 2); if (t < 2.5f) { demoPiece(d, Fort.WOOD, 7.2f, 1.3f, 2f, .28f, 3); drawFortImp(d.at(7.2f, .4f), d.m * .40f, 0f, if (gone) 1 else 0, t, Offset(-1f, -.4f), 0, d.path) } else { demoPiece(d, Fort.WOOD, 7.4f, .4f * (1f - easeIn(t, 2.5f, 2.9f)), 2f, .28f, 3, 14f); for (i in 0..6) { val a = i * .9f; val q = easeIn(t, 2.5f, 3.2f); drawFortShard(9, d.at(7.2f + cos(a) * 1.4f * q, .6f + sin(a) * 1.2f * q), d.m * .13f, t * 200, 1f - q, d.path) } }
        drawFortSling(foot, d.m, false, d.path); val c = foot + Offset(px * d.m, (py - 1.95f) * d.m)
        if (!gone) { drawFortBand(foot + Offset(d.m * .34f, -d.m * 1.98f), c, d.m, true); if (k > .3f) for (i in 1..16) { val s = i * .075f; val x = px + 8f * k * s; val y = py - 1.95f - 5.6f * k * s + 5f * s * s; if (y < 0) drawCircle(Color.White, d.m * (.11f - .004f * i), foot + Offset(x * d.m, y * d.m)) }; drawFortCritter(FortCritter.PIP, c, d.m * .42f, -20f * k, 1, t, Offset(1f, -.3f), d.path) }
        drawFortSling(foot, d.m, true, d.path); if (!gone) { drawFortBand(foot + Offset(-d.m * .30f, -d.m * 1.98f), c, d.m, false); drawFinger(c + Offset(0f, d.m * .3f), d.m * 1.3f, 1f, true) } else { val s = (t - 1.9f) * 1.05f; val hit = t > 2.5f; val x = if (hit) 4.5f + (t - 2.5f) * .3f else px + 8.4f * s; val y = if (hit) -.42f else min(-.42f, py - 1.95f - 5.6f * s + 5.6f * s * s); drawFortCritter(FortCritter.PIP, foot + Offset(x * d.m, y * d.m), d.m * .42f, if (hit) 0f else -20f + 60f * s, if (hit) 3 else 2, t, Offset(1f, 0f), d.path) }
    },
    GuidePage("Tap while it flies", "Red ones dash, blue ones split in three, and green ones make a big push.", 4.5f) { t, _ ->
        val d = fortDemo(t); val n = (t / 1.5f).toInt().coerceAtMost(2); val q = t - n * 1.5f; val tap = q > .6f; val kind = FortCritter.entries[n]; val x = 1f + q * 4f; val y = 1.6f + 2.4f * q - 1.6f * q * q
        when (kind) { FortCritter.PIP -> { val f = if (tap) (q - .6f) * 5f else 0f; if (tap) for (i in 1..4) drawLine(Color.White, d.at(x + f - .6f - i * .2f, y - .25f + i * .12f), d.at(x + f - 1.2f - i * .2f, y - .25f + i * .12f), d.m * .06f, StrokeCap.Round, alpha = .7f); drawFortCritter(kind, d.at(x + f, y), d.m * .5f, 0f, 2, t, Offset(1f, 0f), d.path, if (tap) 1.12f else 1f) }
            FortCritter.TRIO -> if (!tap) drawFortCritter(kind, d.at(x, y), d.m * .46f, -8f, 2, t, Offset(1f, 0f), d.path) else for (i in -1..1) drawFortCritter(kind, d.at(x, y + i * (q - .6f) * 1.7f), d.m * .36f, -i * 14f, 2, t, Offset(1f, 0f), d.path)
            FortCritter.BOOM -> { val k = easeIn(q, .6f, 1.1f); val bx = min(x, 3.6f); val by = if (tap) 2.6f else y; for (i in -1..1) demoPiece(d, Fort.WOOD, 5.6f + i * .75f + k * (1.5f + i * .4f), k * (1 - k) * 4f, .6f, .6f, i + 4, k * 200f * (i + 1.5f)); if (tap) drawCircle(Color.White, d.m * (.4f + 2.6f * k), d.at(bx, by), style = Stroke(d.m * .22f * (1 - k)), alpha = 1 - k); drawFortCritter(kind, d.at(bx, by), d.m * .6f, 0f, if (tap && q < .9f) 1 else 2, t, Offset(1f, 0f), d.path) } }
        drawFinger(d.at(7.6f, 1.2f), d.m * 1.3f, 1f, q in .5f.. .8f)
    },
    GuidePage("Glass, wood and stone", "Glass breaks easily, wood takes a good knock, and stone needs a heavy one.", 3.6f) { t, _ ->
        val d = fortDemo(t); for (i in 0..2) { val x = 1.7f + i * 2.8f; val hit = .5f + i * .9f; val q = t - hit; val broke = q > .12f; if (!broke) demoPiece(d, i, x, 0f, 1.25f, 1.25f, i + 2) else for (s in 0 until 9) { val a = scatter(s + i * 9, 1) * 6.28f; val k = (q - .12f); val v = 1.5f + 2f * scatter(s + i * 9, 2); val up = max(.1f, .7f + sin(a) * v * k + 1.6f * k - 5f * k * k); drawFortShard(i + 1, d.at(x + cos(a) * v * min(k, .6f), up), d.m * (.16f + .08f * scatter(s, 3)), k * 300f * (s % 3 - 1), 1f, d.path) }
            val y = if (q < .12f) 1.6f + max(0f, (.12f - q) * 6f) else 1.6f + 1.6f * sin(min(1f, (q - .12f) / .7f) * 3.14f) - 1.1f * min(1f, (q - .12f) / .7f); if (q > -.6f) drawFortCritter(listOf(FortCritter.TRIO, FortCritter.PIP, FortCritter.BOOM)[i], d.at(x, max(y, .5f)), d.m * (.36f + .09f * i), 0f, if (q < .12f) 2 else 0, t, Offset(0f, .6f), d.path) }
    },
    GuidePage("Fewer throws, more stars", "Knock out every imp to win. You never run out of critters, so take your time.", 3f) { t, _ ->
        val d = fortDemo(t); for (i in 0..2) { val q = (t * 2.4f - i * .5f); val k = easeIn(q, 1f, 2f); val c = d.at(2.1f + i * 2.4f, 2.7f + (if (i == 1) .4f else 0f)); drawFortShard(9, c, d.m * .62f, 0f, .25f, d.path); if (k > 0f) drawFortShard(9, c, d.m * .62f * (1f + .4f * sin(k * 3.14f)) * k, (1 - k) * 90f, 1f, d.path) }
        for ((i, k) in FortCritter.entries.withIndex()) { val hop = kotlin.math.abs(sin(t * 4.2f + i * .8f)); drawFortCritter(k, d.at(2.2f + i * 2.3f, .52f + hop * .55f), d.m * (.46f + .06f * i), 0f, 0, t, Offset(.2f, -.8f), d.path, 1f - .08f * hop) }
    }
)
