package com.topgames.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val PIf = PI.toFloat()
private enum class Act { AIM, READY, RUN, FLY, AFTER }
private const val RUNUP = 1.05f
private const val FULL = RUNUP + .30f
private val Us = Kit(Color(0xFF2467E0), trousers = Color(0xFFF4F4F0), trim = Color(0xFFFFD45E), shorts = true, hat = Hat.NONE, socks = Color(0xFF2467E0), number = 10)
private val UsKeeper = Kit(Color(0xFFB7F03A), trousers = Color(0xFF23351A), trim = Color(0xFF23351A), shorts = true, hat = Hat.NONE, socks = Color(0xFFB7F03A), gloves = Color(0xFFFDFDFD), number = 1, sleeves = true)
private val Rivals = listOf(Color(0xFFD8344A), Color(0xFF14966A), Color(0xFFF2A51E), Color(0xFF7E44C4), Color(0xFFEFEFEF), Color(0xFF1AA7B8))
internal val PenaltyWords = listOf("Good luck", "Hold your nerve", "Fair play", "Keep it calm", "What a night", "Top corner")

internal fun boxBays(half: Float, near: Float, far: Float): List<Bay> {
    fun side(ax: Float, az: Float, bx: Float, bz: Float): List<Bay> { val n = (hypot(bx - ax, bz - az) / 4.8f).toInt().coerceAtLeast(1); return List(n) { i -> val a = i / n.toFloat(); val b = (i + 1f) / n; Bay(ax + (bx - ax) * a, az + (bz - az) * a, ax + (bx - ax) * b, az + (bz - az) * b) } }
    return side(-half, far, half, far) + side(half, far, half, near) + side(half, near, -half, near) + side(-half, near, -half, far)
}
private fun penaltyArena(ink: TextMeasurer, a: Color, b: Color) = Arena(boxBays(37f, -64f, 31f), listOf(V3(-40f, 0f, 58f), V3(40f, 0f, 58f), V3(-40f, 0f, -92f), V3(40f, 0f, -92f)), listOf(a, b), PenaltyWords, ink)

private class PenaltyScene(var s: PenaltyState) {
    val cam = SportCamera(); val man = CameraMan(V3(0f, 2f, -6f), V3(0f, 1f, 11f), 1.4f); var shape = .75f; var home = true
    val rival = Rivals[(s.level + s.won + 1) % Rivals.size]; val kicker = Kit(rival, trousers = rival.lit(-.45f), trim = Color.White, shorts = true, hat = Hat.NONE, socks = rival, skin = Color(0xFF9A6440), number = 9); val keeper = Kit(Color(0xFFFF9F2E), trousers = Color(0xFF2B2230), trim = Color(0xFF2B2230), shorts = true, hat = Hat.NONE, socks = Color(0xFFFF9F2E), gloves = Color(0xFFFDFDFD), skin = Color(0xFFEDBE98), number = 1, sleeves = true)
    var t = -9f; var clock = 0f; var since = 0f; var kick: Kick? = null; var result: KickResult? = null; var mine = s.kicking; var joy = 0f; var joyGoal = 0f; var told = false; var shout = ""; var shoutAt = -9f; var shoutColour = Color.White; var fade = 0f; val trail = ArrayList<V3>(); var finger: List<Offset> = emptyList(); var touched: Offset? = null; var touchAt = -9f
    /** Who takes this kick: 0 you (or Player 1), 1 the computer (or Player 2). */
    var shooter = if (s.two) s.shooter else if (s.kicking) 0 else 1
    val shooterKit get() = if (shooter == 0) Us else kicker
    val keeperKit get() = if (shooter == 0) keeper else UsKeeper
    fun yell(text: String, col: Color) { shout = text; shoutAt = clock; shoutColour = col }
    /** The ball, also after it was caught, hit the post or lies in the net. */
    fun ball(): V3 {
        val k = kick ?: return V3(0f, Penalty.BALL, 0f); if (t <= 0f) return V3(0f, Penalty.BALL, 0f); val r = result; if (t <= k.time) return k.at(t)
        val p = k.at(k.time); val u = t - k.time; val way = if (p.x >= 0) 1f else -1f
        return when (r?.end) {
            KickEnd.GOAL -> { val deep = Penalty.SPOT + 1.55f * (1f - exp(-5f * u)); val y = fall(p.y, 1.2f, u - .10f); V3((p.x * (1f + .03f * min(u, 1f))).coerceIn(-3.5f, 3.5f), y, deep - .35f * glide(u, .25f, .8f)) }
            KickEnd.SAVED -> V3(p.x + way * 3.4f * u * (1f - .22f * min(u, 2f)), fall(p.y, -2.4f, u), p.z - .25f - 2.6f * u * (1f - .2f * min(u, 2f)))
            KickEnd.POST -> V3(p.x - way * 1.6f * u, fall(p.y, 0f, u), p.z - .2f - 5.5f * u * (1f - .2f * min(u, 2f)))
            else -> { val e = min(u, 1.4f); val q = k.at(k.time + e); V3(q.x, fall(p.y, 0f, 0f).let { max(Penalty.BALL, q.y) }, min(q.z, 29f)) }
        }
    }
    private fun fall(y0: Float, down: Float, u: Float): Float { if (u <= 0f) return y0; val y = y0 - down * u - 4.9f * u * u; if (y > Penalty.BALL) return y; val land = (-down + sqrt(down * down + 4 * 4.9f * (y0 - Penalty.BALL).coerceAtLeast(0f))) / 9.8f; val v = u - land; return Penalty.BALL + max(0f, 2.2f * v - 4.9f * v * v) }
}

@Composable
internal fun PenaltyGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val mode = boardMode(game.id, state)
    key(mode) { PenaltyGround(game, state, store, mode) }
}

@Composable
private fun PenaltyGround(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, mode: BoardMode) {
    val endless = mode == BoardMode.ENDLESS; val two = mode == BoardMode.FRIENDS; val slot = mode.slot(game.id)
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<PenaltyState>(store, slot, session) { if (two) it.two else !it.two && it.endless == endless && (endless || it.level == level) }
    var now by remember(session) { mutableStateOf(saved ?: if (two) Penalty.duel(Random.nextInt(1, 1_000_000)) else Penalty.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    var seen by remember(session) { mutableStateOf(now) }; var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, slot, session, inProgress = !finished) { now }
    // For two: 0 nothing, 1 pass the phone to the keeper, 2 the shoot-out is won, 3 who shoots before the first kick of a sitting.
    var cover by remember(session) { mutableStateOf(if (two) (if (Penalty.winner(now) >= 0) 2 else 3) else 0) }; var pending by remember(session) { mutableStateOf<Kick?>(null) }
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember(session) { Sparks() }
    val scene = remember(session) { PenaltyScene(now) }; val clock = remember(session) { SportClock() }; val arena = remember(session) { penaltyArena(ink, Us.shirt, scene.rival) }; val rng = remember(session) { Random(now.seed + now.mine.size) }
    var act by remember(session) { mutableStateOf(if (now.kicking || two) Act.AIM else Act.READY) }; var awake by remember(session) { mutableStateOf(false) }
    val aimNote = "Swipe from the ball into the goal"; val keepNote = "Touch to get ready"
    fun shootNote() = "${duel2pName(now.shooter)}, swipe to shoot"
    var note by remember(session) { mutableStateOf(if (two) shootNote() else if (now.kicking) aimNote else keepNote) }; var cheer by remember(session) { mutableStateOf<String?>(null) }

    fun end() {
        val w = Penalty.winner(now); if (finished || w < 0) return
        if (two) { if (cover != 2) { cover = 2; store.playEffect(FoleyEffect.SUGAR_WIN) }; return }
        if (endless) scope.launch {
            cheer = if (w == 0) "Shoot-out won!" else "The computer wins"; if (w == 0) { store.playEffect(FoleyEffect.SUGAR_WIN); for (i in 0..5) sparks.burst(Offset(200f + i * 90f, 420f), listOf(Us.shirt, Color(0xFFFFD34D), Color.White)[i % 3], 70f, 12) }
            delay(1800); cheer = null; val a = now.won + if (w == 0) 1 else 0; store.updateVaultBestScore(game, a * 100); now = Penalty.new(level, Random.nextInt(1, 1_000_000), true, now.copy(won = a, lost = now.lost + if (w == 1) 1 else 0)); seen = now; scene.s = now; scene.kick = null; scene.result = null; scene.t = -9f; scene.mine = true; scene.fade = 1f; scene.home = true; scene.joyGoal = 0f; act = Act.AIM; note = ""
        } else { finished = true; scope.launch { delay(500); if (w == 0) store.recordVaultWin(game, 100 + (now.goals - now.against) * 50 + level * 10, "Shoot-out won!", Penalty.stars(now)) else store.recordVaultLoss(game, "Beaten on penalties", if (now.against - now.goals == 1) "One kick made the difference" else "Aim for the corners and bend the ball") } }
    }
    fun next() {
        val c = scene; if (Penalty.winner(now) >= 0) { act = Act.AFTER; c.since = -999f; end(); return }
        c.s = now; c.kick = null; c.result = null; c.trail.clear(); c.mine = now.kicking || two; c.shooter = if (two) now.shooter else if (now.kicking) 0 else 1; c.t = -9f; c.told = false; c.fade = 1f; c.home = true; c.joyGoal = 0f; c.touched = null
        if (two) { act = Act.AIM; note = shootNote() }
        else if (now.kicking) { act = Act.AIM; note = if (now.mine.size < 2 && !endless) aimNote else "" } else { act = Act.READY; note = if (awake) "" else keepNote; c.since = 0f }
    }
    fun shoot(x: Float, y: Float, hard: Float, bend: Float) {
        if (act != Act.AIM || finished || cover != 0) return
        // For two the kick is kept secret until the keeper has the phone.
        if (two) { pending = Penalty.kick(x, y, hard, bend, rng); note = ""; cover = 1; store.playTap(); return }
        val r = Penalty.shoot(now, Penalty.kick(x, y, hard, bend, rng)); scene.kick = r.kick; scene.result = r; now = Penalty.add(now, r.end == KickEnd.GOAL); scene.t = -.80f; act = Act.RUN; note = ""; store.playClip("ref_whistle.wav", gain = .5f)
    }
    /** For two: the keeper has the phone; the kicker runs up. */
    fun keep() { val c = scene; val k = pending ?: return; pending = null; cover = 0; c.mine = false; c.home = true; c.fade = 1f; c.kick = k; c.result = null; c.t = -FULL; act = Act.RUN; note = "${duel2pName(1 - now.shooter)}, touch where the ball goes"; store.playClip("ref_whistle.wav", gain = .5f) }
    fun theirs() { val c = scene; c.kick = Penalty.theirKick(now); c.result = null; c.t = -FULL; act = Act.RUN; note = if (now.theirs.size < 2 && now.won + now.lost == 0) "Touch the ring when it shows" else ""; store.playClip("ref_whistle.wav", gain = .5f) }
    fun dive(x: Float, y: Float) { val c = scene; val k = c.kick ?: return; if (c.result != null || c.mine || c.t < -.45f || c.t > k.time) return; val r = Penalty.save(now, k, x, y, c.t); c.result = r; note = ""; now = Penalty.add(now, r.end == KickEnd.GOAL); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); store.playClip("dart_throw.wav", -5, .6f) }
    fun tell(c: PenaltyScene, r: KickResult) {
        val good = if (two) true else (r.end == KickEnd.GOAL) == c.mine; val green = Color(0xFF8CF0B0); val red = Color(0xFFFF9C8C)
        c.yell(when (r.end) { KickEnd.GOAL -> "Goal!"; KickEnd.SAVED -> "Saved!"; KickEnd.POST -> "Off the post!"; KickEnd.WIDE -> if (r.kick.y > Penalty.TALL) "Over the bar!" else "Wide!" }, if (two) (if (r.end == KickEnd.GOAL) Color(0xFFFFD34D) else green) else if (good) (if (c.mine) Color(0xFFFFD34D) else green) else red); c.joyGoal = if (good) 1f else .25f
        when (r.end) { KickEnd.GOAL -> store.playClip("net_swish.wav"); KickEnd.SAVED -> store.playClip("glove_catch.wav"); KickEnd.POST -> store.playClip("goal_post.wav"); else -> {} }; store.playClip(if (good) "crowd_cheer.wav" else "crowd_ooh.wav", gain = .85f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); seen = now
    }

    SportLoop(clock, !finished || scene.clock < 1f) { dt ->
        val c = scene; c.clock += dt; c.joy += (c.joyGoal - c.joy) * dt * 3.5f; c.fade = (c.fade - dt * 3.4f).coerceAtLeast(0f); c.since += dt
        when (act) {
            Act.AIM -> {}; Act.READY -> if (awake && c.since > .9f) theirs()
            Act.RUN -> { c.t += dt; if (c.t >= 0f) { act = Act.FLY; c.trail.clear(); store.playClip("ball_kick.wav"); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } }
            Act.FLY -> { c.t += dt; val k = c.kick!!; if (c.t >= k.time) { val r = c.result ?: Penalty.still(k).also { c.result = it; now = Penalty.add(now, it.end == KickEnd.GOAL) }; tell(c, r); note = ""; act = Act.AFTER; c.since = 0f } }
            Act.AFTER -> { if (c.since > -50f) { c.t += dt; if (c.since > 1.75f) next() } }
        }
        if (act == Act.FLY || act == Act.AFTER && c.since in 0f..2f) { val b = c.ball(); if (c.trail.isEmpty() || (c.trail.last() - b).length > .28f) { c.trail += b; if (c.trail.size > 15) c.trail.removeAt(0) } else if (act == Act.AFTER && c.trail.size > 1 && c.clock % .04f < dt) c.trail.removeAt(0) }
        filmKick(c, act, dt)
    }

    SportTable(
        top = { m, _ ->
            val s = seen; val over = Penalty.winner(s) >= 0
            if (two) { val t = "Shoot-out ${s.won + s.lost + 1}" + if (s.round >= Penalty.EACH && !over) "  ·  Next goal decides" else "  ·  Five kicks each"
                fun side(who: Int) = Side(duel2pName(who), "${s.kicksOf(who).sum()}", s.shooter == who && !over, if (who == 0) Us.shirt else scene.rival.let { if (it.luminance() > .7f) Color(0xFF7C8798) else it }) { KickDots(s.kicksOf(who)) }
                DuoCard(m, t, side(0), side(1)); return@SportTable }
            val title = (if (endless) "Endless  ·  Shoot-out ${s.won + s.lost + 1}" else "Level ${s.level}") + if (s.round >= Penalty.EACH && !over) "  ·  Next goal decides" else "  ·  Best of five"
            DuoCard(m, title, Side("You", "${s.goals}", s.kicking && !over, Us.shirt) { KickDots(s.mine) }, Side("Computer", "${s.against}", !s.kicking && !over, scene.rival.let { if (it.luminance() > .7f) Color(0xFF7C8798) else it }) { KickDots(s.theirs) })
        },
        tools = { m, wide -> if (two) ToolGrid(m, wide, { FriendsTool(it, store, game.id, mode) }) else ToolGrid(m, wide, { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) }, { if (!state.dailyModeActive) FriendsTool(it, store, game.id, mode) }) }, slim = .70f, broad = 1.35f
    ) { _ ->
        Box(Modifier.fillMaxSize().sportFrame()) {
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = if (two) "${duel2pName(seen.shooter)} to shoot. ${duel2pName(0)} ${seen.kicksOf(0).sum()}, ${duel2pName(1)} ${seen.kicksOf(1).sum()}" else if (seen.kicking) "Your kick. ${seen.goals} to ${seen.against}" else "You are in goal. ${seen.goals} to ${seen.against}" }.pointerInput(session) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); val c = scene; val p = down.position
                    if (act == Act.READY && !awake) { awake = true; c.since = .3f; note = ""; store.playTap(); return@awaitEachGesture }
                    if (act == Act.RUN || act == Act.FLY) { planeAt(c.cam, p, Penalty.SPOT)?.let { if (!c.mine && c.result == null) { c.touched = p; c.touchAt = c.clock; dive(it.x, it.y) } }; return@awaitEachGesture }
                    if (act != Act.AIM) return@awaitEachGesture
                    val path = ArrayList<Offset>(); path += p; var last = down.uptimeMillis; val first = down.uptimeMillis
                    while (true) { val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); if ((ch.position - path.last()).getDistance() > 2f) { path += ch.position; last = ch.uptimeMillis }; c.finger = path.toList(); if (!ch.pressed) break }
                    c.finger = emptyList(); val way = path.last() - p
                    if (way.y < -40.dp.toPx()) {
                        val goal = planeAt(c.cam, path.last(), Penalty.SPOT) ?: return@awaitEachGesture; val long = way.getDistance(); var bulge = 0f; for (q in path) { val o = ((q.x - p.x) * -way.y + (q.y - p.y) * way.x) / long; if (abs(o) > abs(bulge)) bulge = o }
                        val m = c.cam.scale(V3(0f, 1f, Penalty.SPOT)); val b = bulge / m; val time = (last - first) / 1000f; shoot(near(goal.x, 3.35f), near(goal.y, 2.15f), 1f - ((time - .12f) / .50f).coerceIn(0f, 1f), if (abs(b) < .18f) 0f else b * 1.15f)
                    } else if (way.getDistance() > 10.dp.toPx() || path.size == 1) note = aimNote
                }
            }) {
                clock.frame; val c = scene; c.shape = size.width / size.height; if (c.home) { c.home = false; val (e, t, z) = kickView(c); c.man.jump(e, t, z) }; c.man.set(c.cam, size); drawPenalty(c, arena, ink, act)
                if (c.finger.size > 1) { val f = c.finger; for (i in 1 until f.size) drawLine(Color.White.copy(alpha = .25f + .6f * i / f.size), f[i - 1], f[i], (3f + 6f * i / f.size).dp.toPx(), StrokeCap.Round); drawCircle(Color.White, 11.dp.toPx(), f.last(), style = Stroke(3.dp.toPx())) }
                drawShout(ink, c.shout, c.clock - c.shoutAt, Offset(size.width / 2, size.height * .20f), min(size.width * .17f, size.height * .15f), c.shoutColour)
                if (c.fade > 0f) drawRect(Color(0xFF0A1026).copy(alpha = c.fade * c.fade * .92f))
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); if (cheer == null) NotePill(note, Alignment.TopCenter)
            if (two) {
                val s = seen; val w = Penalty.duelWinner(s); val keeper = 1 - s.shooter
                Duel2pCover(cover != 0, when (cover) { 1 -> keeper; 2 -> maxOf(w, 0); else -> s.shooter },
                    when (cover) { 1 -> "Pass to ${duel2pName(keeper)}"; 2 -> "${duel2pName(w)} wins!"; else -> "Shoot-out" },
                    when (cover) {
                        1 -> "${duel2pName(s.shooter)} has picked a spot. ${duel2pName(keeper)}, you are in goal: touch where the ball goes."
                        2 -> "${s.kicksOf(w).sum()} to ${s.kicksOf(1 - w).sum()}. Shoot-outs won: ${s.won + if (w == 0) 1 else 0} to ${s.lost + if (w == 1) 1 else 0}."
                        else -> if (s.mine.isEmpty()) "Five kicks each, then a kick each until one is ahead. ${duel2pName(s.shooter)} shoots first; ${duel2pName(1 - s.shooter)} keeps goal."
                            else "Player 1 ${s.kicksOf(0).sum()}, Player 2 ${s.kicksOf(1).sum()} so far. ${duel2pName(s.shooter)} shoots next; ${duel2pName(1 - s.shooter)} keeps goal."
                    },
                    when (cover) { 1 -> "I am in goal"; 2 -> "Play again"; else -> "Play" }) {
                    when (cover) {
                        1 -> keep()
                        2 -> { now = Penalty.duel(Random.nextInt(1, 1_000_000), now); seen = now; scene.s = now; cover = 3; next() }
                        else -> { cover = 0; store.playTap() }
                    }
                }
            }
        }
    }
}

@Composable
private fun KickDots(kicks: List<Int>) = Canvas(Modifier.fillMaxWidth().height(16.dp)) {
    val show = if (kicks.size <= 5) kicks else kicks.takeLast(5); val r = min(size.height / 2, size.width / 12f) * .92f
    for (i in 0 until 5) { val c = Offset(r + i * r * 2.35f, size.height / 2); val v = show.getOrNull(i); if (v == null) drawCircle(Look.InkSoft.copy(alpha = .35f), r * .86f, c, style = Stroke(1.6.dp.toPx())) else { drawCircle(if (v == 1) Color(0xFF1B9A55) else Color(0xFFD8315B), r, c); val w = 2.dp.toPx(); if (v == 1) { drawLine(Color.White, c + Offset(-r * .42f, 0f), c + Offset(-r * .10f, r * .36f), w, StrokeCap.Round); drawLine(Color.White, c + Offset(-r * .10f, r * .36f), c + Offset(r * .46f, -r * .34f), w, StrokeCap.Round) } else { val q = r * .34f; drawLine(Color.White, c - Offset(q, q), c + Offset(q, q), w, StrokeCap.Round); drawLine(Color.White, c + Offset(-q, q), c + Offset(q, -q), w, StrokeCap.Round) } } }
}

/** A swipe that ends a little outside the goal is pulled back part of the way. */
private fun near(v: Float, edge: Float) = if (v > edge) edge + (v - edge) * .45f else if (v < -edge) -edge + (v + edge) * .45f else v

/** The place on the upright plane of the goal under a point of the picture. */
private fun planeAt(cam: SportCamera, p: Offset, z: Float): V3? {
    val a = (p.x - cam.w / 2) / cam.lens; val b = (cam.h * cam.mid - p.y) / cam.lens; val cp = cos(cam.pitch); val sp = sin(cam.pitch); val ahead = cp - b * sp; val up = sp + b * cp; val dx = a * cos(cam.yaw) + ahead * sin(cam.yaw); val dz = -a * sin(cam.yaw) + ahead * cos(cam.yaw)
    if (abs(dz) < 1e-4f) return null
    val k = (z - cam.eye.z) / dz; if (k <= 0f) return null
    return V3(cam.eye.x + dx * k, (cam.eye.y + up * k).coerceAtLeast(0f), z)
}

private fun kickView(c: PenaltyScene) = if (c.mine) Triple(V3(.55f, 2.05f, -6.6f), V3(0f, 1.02f, 11f), (c.shape * 17.6f / 9.4f).coerceIn(.9f, 1.42f)) else Triple(V3(0f, 3.0f, 25.5f), V3(0f, 1.55f + 2.4f * ((1.15f - c.shape) / .35f).coerceIn(0f, 1f), 6f), (c.shape * 14.5f / 8.7f).coerceIn(.8f, 1.9f))

private fun filmKick(c: PenaltyScene, act: Act, dt: Float) {
    val (e, t, z) = kickView(c); val k = c.kick
    if (act == Act.AIM || act == Act.READY || act == Act.RUN || k == null) { c.man.follow(e, t, z, dt, 4f); return }
    val b = c.ball(); if (c.mine) { val on = glide(c.t, -.05f, .75f); val ez = e.z + 7.4f * on; c.man.follow(V3(e.x + 1.5f * on, 2.05f + .35f * on, ez), V3(b.x.coerceIn(-4f, 4f) * .22f, 1.25f, 11f), min(z, c.shape * 17.6f / 9.4f) * (11f - ez) / 17.6f * 1.04f, dt, 5.5f) }
    else c.man.follow(V3(e.x, e.y - .3f, e.z - 2.2f * glide(c.t, .3f, 1.3f)), V3(b.x.coerceIn(-4f, 4f) * .20f, t.y - .1f, t.z + 2f), z, dt, 4f)
}

// ==================== DRAWING ====================

private val area = Path()
private val Grass = listOf(V3(-37f, 0f, -64f), V3(37f, 0f, -64f), V3(37f, 0f, 31f), V3(-37f, 0f, 31f))
private val Around = List(40) { val a = it * 2 * PIf / 40; V3(sin(a), 0f, cos(a)) }
private fun DrawScope.drawPitch(cam: SportCamera) {
    val hz = cam.horizon.coerceIn(-10f, size.height); cam.ground(Grass, area)?.let { drawPath(it, Brush.verticalGradient(listOf(Color(0xFF1F6B38), Color(0xFF2E8A45)), hz, size.height)) }
    for (i in 0 until 18) { val z = -60f + i * 5.5f - .5f; cam.ground(listOf(V3(-36f, 0f, z), V3(36f, 0f, z), V3(36f, 0f, z + 5.5f), V3(-36f, 0f, z + 5.5f)), area)?.let { drawPath(it, if (i % 2 == 0) Color(0xFF3A9A4C) else Color(0xFF4BAF5B)) } }
    cam.ground(Grass, area)?.let { drawPath(it, Brush.verticalGradient(0f to Color(0xFF08243A).copy(alpha = .46f), .30f to Color(0xFF08243A).copy(alpha = .08f), 1f to Color.Transparent, startY = hz, endY = size.height)) }
    val white = Color.White.copy(alpha = .90f); fun l(x0: Float, z0: Float, x1: Float, z1: Float) { val n = 6; for (i in 0 until n) cam.line(this, V3(x0 + (x1 - x0) * i / n, 0f, z0 + (z1 - z0) * i / n), V3(x0 + (x1 - x0) * (i + 1) / n, 0f, z0 + (z1 - z0) * (i + 1) / n), .12f, white) }
    l(-34f, 11f, 34f, 11f); l(-9.16f, 11f, -9.16f, 5.5f); l(9.16f, 11f, 9.16f, 5.5f); l(-9.16f, 5.5f, 9.16f, 5.5f); l(-20.16f, 11f, -20.16f, -5.5f); l(20.16f, 11f, 20.16f, -5.5f); l(-20.16f, -5.5f, 20.16f, -5.5f)
    for (i in 0 until 40) { val a = Around[i] * 9.15f; val b = Around[(i + 1) % 40] * 9.15f; if (a.z < -5.4f && b.z < -5.4f) cam.line(this, a, b, .12f, white) }
    // Worn grass round the spot and on the goal line.
    for ((o, r) in listOf(V3(0f, 0f, -.2f) to 1.1f, V3(0f, 0f, 10.6f) to 2.2f)) cam.ground(Around.map { o + V3(it.x * r, 0f, it.z * r * .55f) }, area)?.let { drawPath(it, Color(0xFFB79A58).copy(alpha = .20f)) }
    cam.ground(Around.map { it * .14f }, area)?.let { drawPath(it, Color.White) }
}

/** Net and frame. [hit] is where a ball went in and [push] how far it pushes the net out now. */
private fun DrawScope.drawNet(cam: SportCamera, hit: V3?, push: Float, alpha: Float) {
    val g = Penalty.SPOT; val w = Penalty.HALF; val h = Penalty.TALL; val deep = 1.9f; val col = Color(0xFFF2F6FF).copy(alpha = alpha)
    fun out(p: V3): V3 { if (hit == null || push <= 0f) return p; val dx = p.x - hit.x; val dy = p.y - hit.y; return p.copy(z = p.z + push * exp(-(dx * dx + dy * dy) * 1.3f)) }
    fun back(u: Float, v: Float) = out(V3(-w + 2 * w * u, h * v, g + deep - (deep - .9f) * v * v))
    val thick = max(1f, cam.scale(V3(0f, 1f, g + 1.5f)) * .013f)
    fun thread(n: Int, f: (Float) -> V3) { val p = Path(); for (i in 0..n) { val q = cam.at(f(i / n.toFloat())); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; drawPath(p, col, style = Stroke(thick)) }
    for (i in 0..26) { val u = i / 26f; thread(10) { back(u, it) }; thread(3) { out(V3(-w + 2 * w * u, h, g + .9f * it)) } }
    for (j in 0..9) { val v = j / 9f; thread(26) { back(it, v) } }; for (j in 1..3) thread(8) { V3(-w + 2 * w * it, h, g + .9f * j / 3f) }
    for (s in listOf(-w, w)) { for (j in 0..9) { val v = j / 9f; thread(4) { V3(s, h * v, g + (deep - (deep - .9f) * v * v) * it) } }; for (j in 1..5) { val q = j / 6f; thread(8) { V3(s, h * it, g + (deep - (deep - .9f) * it * it) * q) } } }
}
private fun DrawScope.drawPosts(cam: SportCamera) {
    val g = Penalty.SPOT; val w = Penalty.HALF + Penalty.POST; val h = Penalty.TALL + Penalty.POST
    for (s in listOf(-w, w)) { cam.line(this, V3(s, 0f, g), V3(s + .5f, 0f, g + 1.6f), .10f, Color.Black.copy(alpha = .22f)); cam.line(this, V3(s, 0f, g + 1.9f), V3(s, h, g + .9f), .05f, Color(0xFFB9C2D4)) }
    cam.line(this, V3(-w, 0f, g), V3(w, 0f, g), .12f, Color.Black.copy(alpha = .15f))
    for ((a, b) in listOf(V3(-w, 0f, g) to V3(-w, h, g), V3(w, 0f, g) to V3(w, h, g), V3(-w, h, g) to V3(w, h, g))) { cam.line(this, a, b, .135f, Color(0xFF8E99AE), StrokeCap.Round); cam.line(this, a, b, .115f, Color(0xFFF4F7FC), StrokeCap.Round); val o = if (a.y == b.y) V3(0f, .022f, 0f) else V3(-.022f, 0f, 0f); cam.line(this, a + o, b + o, .045f, Color.White, StrokeCap.Round) }
}

/** The keeper diving so that his hands come to the right place at the right time. */
private fun DrawScope.drawKeeper(cam: SportCamera, d: Dive?, t: Float, time: Float, kit: Kit, ink: TextMeasurer, happy: Int) {
    val z = Penalty.SPOT - .35f; val k = if (d == null) 0f else ((t - d.start) / d.long).coerceIn(0f, 1f)
    if (d == null || k <= 0f) { val sway = .22f * sin(time * 2.2f); drawFigure(cam, V3(if (happy != 0) 0f else sway, 0f, z), PIf, if (happy > 0) Moves.cheer(time) else if (happy < 0) Moves.sad else Moves.ready(time * 1.6f), kit, ink = ink); return }
    val side = if (d.x >= 0) 1f else -1f; val far = abs(d.x); val down = (t - d.start - d.long).coerceAtLeast(0f); val sink = glide(down, .05f, .55f)
    if (far < .80f) { val q = k * (2 - k); val p = Moves.ready(time).with(lh = V3(-d.x - .10f, d.y, .42f).let { V3(it.x * q, .62f + (it.y - .62f) * q, .42f) }, rh = V3((-d.x + .10f) * q, .62f + (d.y - .62f) * q, .42f), lean = V3(-d.x * .3f * q, .42f + .08f * q * glide(d.y, .8f, 1.8f), .2f)); drawFigure(cam, V3(d.x * .45f * q, 0f, z), PIf, if (happy > 0 && down > .7f) Moves.cheer(time) else p, kit, ink = ink); return }
    val high = ((d.y - .50f) / 1.22f).coerceIn(0f, 1.35f); val full = glide(far, .4f, 2.1f); val stretch = k * (.45f + .55f * full); val reach = if (stretch < .4f) .34f + .44f * (stretch / .4f) else .78f + 1.18f * ((stretch - .4f) / .6f).let { it * (2 - it) }
    val x = d.x - side * reach; val lie = high * (1f - sink); drawFigure(cam, V3(x * min(1f, k * 1.6f) + (if (k < .62f) 0f else 0f), 0f, z), PIf, Moves.dive(stretch, if (sink > 0f) lie - .22f * sink else high), kit, left = side > 0, ink = ink)
}

private class Thing(val far: Float, val draw: () -> Unit)
private fun DrawScope.drawPenalty(c: PenaltyScene, arena: Arena, ink: TextMeasurer, act: Act) {
    val cam = c.cam; val time = c.clock; arena.draw(this, cam, time, c.joy); drawPitch(cam); val r = c.result; val k = c.kick; val b = c.ball(); val behind = cam.eye.z > Penalty.SPOT
    val inNet = k != null && r?.end == KickEnd.GOAL && c.t > k.time; val u = if (k != null) c.t - k.time else 0f; val push = if (inNet) .95f * glide(u, .06f, .18f) * exp(-2.2f * (u - .12f).coerceAtLeast(0f)) * (1f + .25f * sin(u * 18f)) else 0f
    if (!behind) drawNet(cam, if (inNet) b else null, push, .50f)
    val all = ArrayList<Thing>(); all += Thing(cam.far(V3(0f, 1f, Penalty.SPOT)) + if (behind) 0f else .02f) { drawPosts(cam) }
    // The one who kicks: waits, runs, kicks, and is glad or sad.
    run {
        val t = if (act == Act.AIM || act == Act.READY) -9f else c.t; val kit = c.shooterKit; val run = if (c.mine) .46f else RUNUP; val start = V3(-.10f - run * 1.5f, 0f, -.34f - run * 4.4f); val end = V3(-.10f, 0f, -.34f); val face = kotlin.math.atan2(end.x - start.x, end.z - start.z); val done = if (c.told || act == Act.AFTER) (if (r?.end == KickEnd.GOAL) 1 else -1) else 0
        if (t < -.34f - run) person(all, cam, start, face, Moves.idle(time), kit, ink)
        else if (t < -.34f) { val q = ((t + .34f + run) / run); person(all, cam, start.to(end, q), face, Moves.run(q * run * 1.9f - (run * 1.9f) + .25f + 4f, .85f), kit, ink) }
        else if (t < .60f) person(all, cam, end, face * (1f - glide(t, -.3f, 0f)), Moves.kick.at(t), kit, ink)
        else person(all, cam, end + V3(0f, 0f, .60f), if (done > 0 && c.mine) PIf * glide(t, 1.1f, 1.5f) else 0f, if (done > 0) Moves.cheer(time) else if (done < 0) Moves.sad else Moves.stand, kit, ink)
    }
    val keeper = c.keeperKit; val kept = if (act != Act.AFTER || r == null || u < .5f) 0 else if (r.end != KickEnd.GOAL) 1 else -1
    all += Thing(cam.far(V3(0f, 1f, Penalty.SPOT - .35f))) { drawKeeper(cam, r?.dive, c.t, time, keeper, ink, kept) }
    // Where the ball will arrive, when you keep the goal.
    if (!c.mine && k != null && act == Act.FLY) { val from = Penalty.shows(c.s, k); if (c.t > from) all += Thing(-1f) { val o = cam.at(V3(k.x, k.y, Penalty.SPOT)); val s = cam.scale(V3(k.x, k.y, Penalty.SPOT)); val q = 1f - ((c.t - from) / (k.time - from)).coerceIn(0f, 1f); val a = glide(c.t, from, from + .08f); drawCircle(Color(0xFFFFD34D).copy(alpha = .25f * a), s * .30f, o); drawCircle(Color(0xFFFFD34D).copy(alpha = a), s * (.26f + .75f * q), o, style = Stroke(3.dp.toPx())); drawCircle(Color.White.copy(alpha = a), s * .24f, o, style = Stroke(2.dp.toPx())) } }
    c.touched?.let { q -> val a = (c.clock - c.touchAt) / .4f; if (a < 1f) all += Thing(-2f) { drawCircle(Color.White.copy(alpha = 1f - a), (14f + 30f * a).dp.toPx(), q, style = Stroke(3.dp.toPx())) } }
    all += Thing(cam.far(b) - .12f) {
        val s = cam.scale(b); val rr = max(s * .125f, 4.2.dp.toPx()); val o = cam.at(b); val g = cam.at(V3(b.x, 0f, b.z)); val w = max(cam.scale(V3(b.x, 0f, b.z)) * .14f, 4.dp.toPx()); drawOval(Color.Black.copy(alpha = (.42f - b.y * .07f).coerceAtLeast(.14f)), g - Offset(w, w * .32f), Size(w * 2, w * .64f))
        val n = c.trail.size; for (i in 0 until n) { val q = c.trail[i]; val f = i / n.toFloat(); drawCircle(Color.White.copy(alpha = .03f + .20f * f), max(cam.scale(q) * .12f, 3.dp.toPx()) * (.35f + .6f * f), cam.at(q)) }
        drawFootball(o, rr, if (c.t > 0f && k != null) min(c.t, k.time + .6f) * 13f else 0f)
    }
    all.sortByDescending { it.far }; for (a in all) a.draw(); if (behind) drawNet(cam, if (inNet) b else null, push, .30f)
}
private fun DrawScope.person(all: ArrayList<Thing>, cam: SportCamera, at: V3, face: Float, pose: Pose, kit: Kit, ink: TextMeasurer) { if (cam.sees(at, 1f)) all += Thing(cam.far(at)) { drawFigure(cam, at, face, pose, kit, ink = ink) } }

/** A white ball with dark patches that turn as it spins. */
internal fun DrawScope.drawFootball(c: Offset, r: Float, spin: Float) {
    drawSportBall(c, r, Color(0xFFFAFBFD)); val phi = 1.618f; val l = sqrt(1f + phi * phi)
    for (i in 0 until 12) { val s1 = if (i and 1 == 0) 1f else -1f; val s2 = (if (i and 2 == 0) phi else -phi); val v = when (i / 4) { 0 -> V3(0f, s1, s2); 1 -> V3(s1, s2, 0f); else -> V3(s2, 0f, s1) } * (1f / l); val y = v.y * cos(spin) - v.z * sin(spin); val z = v.y * sin(spin) + v.z * cos(spin); if (z < .18f) continue; val o = c + Offset(v.x, -y) * (r * .90f); val d = hypot(v.x, y).coerceAtLeast(.001f); val ux = v.x / d; val uy = -y / d; val p = Path(); for (j in 0 until 5) { val a = j * 2 * PIf / 5 + i; val e = cos(a) * r * .30f; val f = sin(a) * r * .30f; val g = e * z; val q = Offset(o.x + g * ux - f * uy, o.y + g * uy + f * ux); if (j == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close(); drawPath(p, Color(0xFF20242F).copy(alpha = .92f)) }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White.copy(alpha = .35f), .45f to Color.Transparent, 1f to Color.Black.copy(alpha = .34f), center = c - Offset(r * .35f, r * .42f), radius = r * 1.5f), r, c)
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.guideGoal(eye: V3, to: V3, zoom: Float, draw: (SportCamera) -> Unit) {
    val cam = SportCamera(); cam.zoom = zoom; cam.fit(size); cam.look(eye, to); val hz = cam.horizon; drawRect(Brush.verticalGradient(listOf(Color(0xFF0A1130), Color(0xFF2B3C78)), 0f, hz.coerceAtLeast(1f))); val rows = 7; val top = hz - size.height * .30f; val rh = (hz - top) / rows; val n = 34
    for (r in 0 until rows) for (i in 0..n) drawCircle(listOf(Color(0xFF2467E0), Color(0xFFD8344A), Color(0xFFE8E4DA), Color(0xFFF0B63C))[(i * 7 + r * 3) % 4].lit(-.40f + .04f * r), rh * .48f, Offset(size.width * (i + (r % 2) * .5f) / n, top + r * rh + rh * .5f)); drawRect(Color(0xFF223A86), Offset(0f, hz - rh), Size(size.width, rh * 1.1f)); drawPitch(cam); draw(cam)
}
private fun DrawScope.guideBallAt(cam: SportCamera, b: V3, spin: Float) { val g = cam.at(b.copy(y = 0f)); val w = max(cam.scale(b) * .15f, 5f); drawOval(Color.Black.copy(alpha = .3f), g - Offset(w, w * .3f), Size(w * 2, w * .6f)); drawFootball(cam.at(b), max(cam.scale(b) * .14f, 5.dp.toPx()), spin) }
private val GuideRival = Kit(Color(0xFFFF9F2E), trousers = Color(0xFF2B2230), shorts = true, hat = Hat.NONE, socks = Color(0xFFFF9F2E), gloves = Color.White, sleeves = true)

internal val PenaltyGuide = listOf(
    GuidePage("Swipe to shoot", "Swipe from the ball to the place in the goal where it should go. A quick swipe is a hard shot.", 3.0f) { t, ink ->
        guideGoal(V3(0f, 2.1f, -6.5f), V3(0f, .9f, 11f), 1.75f) { cam -> val k = Kick(2.7f, 1.9f, .62f, 0f); val go = t - 1.3f; val b = k.at(go.coerceIn(0f, k.time)); drawNet(cam, b, if (go > k.time) .8f * exp(-2f * (go - k.time)) else 0f, .5f); drawPosts(cam); drawKeeper(cam, if (go > 0f) Dive(-1.9f, .9f, .1f, .5f) else null, go, t, GuideRival, ink, 0); guideBallAt(cam, b, go.coerceAtLeast(0f) * 12f); val a = cam.at(V3(0f, .1f, 0f)); val z = cam.at(V3(2.7f, 1.9f, 11f)); val q = glide(t, .6f, 1.2f); if (t in .3f..2.1f) { val p = a + (z - a) * q; drawLine(Color.White.copy(alpha = .75f * (1f - glide(t, 1.5f, 2.1f))), a, p, 5.dp.toPx(), StrokeCap.Round); drawFinger(p, size.height * .17f, 1f - glide(t, 1.5f, 2f), t < 1.3f) } }
    },
    GuidePage("Bend it round the keeper", "Swipe in a curve and the ball flies in a curve. The keeper reads it late.", 3.0f) { t, ink ->
        guideGoal(V3(0f, 2.1f, -6.5f), V3(0f, .9f, 11f), 1.75f) { cam -> val k = Kick(-2.5f, 1.3f, .80f, -1.5f); val go = t - 1.3f; val b = k.at(go.coerceIn(0f, k.time)); drawNet(cam, b, if (go > k.time) .8f * exp(-2f * (go - k.time)) else 0f, .5f); drawPosts(cam); drawKeeper(cam, if (go > 0f) Dive(1.5f, .9f, .2f, .5f) else null, go, t, GuideRival, ink, 0); val q = glide(t, .5f, 1.2f); var last: Offset? = null; if (t < 2.2f) for (i in 0..20) { val f = i / 20f; if (f > q) break; val p = cam.at(k.at(f * k.time)); last?.let { drawLine(Color.White.copy(alpha = .75f * (1f - glide(t, 1.6f, 2.2f))), it, p, 5.dp.toPx(), StrokeCap.Round) }; last = p }; guideBallAt(cam, b, go.coerceAtLeast(0f) * 12f); if (t in .3f..2f) last?.let { drawFinger(it, size.height * .17f, 1f - glide(t, 1.5f, 2f), t < 1.3f) } }
    },
    GuidePage("Then stand in goal", "Touch the place where the ball will arrive. A ring shows it while the ball is on its way.", 3.0f) { t, ink ->
        guideGoal(V3(0f, 3.0f, 25f), V3(0f, .9f, 6f), 1.45f) { cam -> val k = Kick(-2.3f, 1.4f, .95f, 0f); val go = t - .9f; val d = Dive(-2.3f, 1.4f, .5f, .40f); val u = go - k.time; drawFigure(cam, V3(-.1f, 0f, -.34f), 0f, Moves.kick.at(go), Kit(Rivals[0], hat = Hat.NONE, shorts = true, trousers = Color.White)); val b = if (u < 0f) k.at(go.coerceAtLeast(0f)) else V3(-2.3f - 2.4f * u, max(.11f, 1.4f + 1.5f * u - 4.9f * u * u), 10.7f - 2f * u); guideBallAt(cam, b, go.coerceAtLeast(0f) * 12f); drawKeeper(cam, if (go > 0f) d else null, go, t, UsKeeper, ink, 0); drawPosts(cam); drawNet(cam, null, 0f, .28f); val o = cam.at(V3(-2.3f, 1.4f, 11f)); val s = cam.scale(V3(0f, 1f, 11f)); if (go in .1f..k.time) drawCircle(Color(0xFFFFD34D), s * (.3f + .8f * (1f - go / k.time)), o, style = Stroke(3.dp.toPx())); if (t in .9f..2.3f) drawFinger(o, size.height * .17f, 1f - glide(t, 1.9f, 2.3f), t > 1.35f) }
    },
    GuidePage("Five kicks each", "Who scores more wins. When it is level after five, the next difference decides.", 3.4f) { t, ink ->
        // Both takers stand before the goal, each with a row of five kicks over the head.
        guideGoal(V3(0f, 1.5f, -5f), V3(0f, 1.15f, 3f), 1.30f) { cam -> drawNet(cam, null, 0f, .28f); drawPosts(cam); val end = t > 2.9f
            drawFigure(cam, V3(-1.15f, 0f, 0f), PIf, if (end) Moves.cheer(t) else Moves.ready(t), Us, ink = ink); drawFigure(cam, V3(1.15f, 0f, 0f), PIf, if (end) Moves.sad else Moves.ready(t + .7f), Kit(Rivals[0], trousers = Color.White, shorts = true, hat = Hat.NONE, socks = Rivals[0], number = 9), ink = ink) }
        val a = listOf(1, 1, 0, 1, 1); val b = listOf(1, 0, 1, 0); val r = size.width * .036f
        for (row in 0..1) { val mid = size.width * (if (row == 0) .26f else .74f); val w = r * 11.6f; drawRoundRect(Color(0xFF101A3C).copy(alpha = .82f), Offset(mid - w / 2, size.height * .06f), Size(w, r * 3.2f), androidx.compose.ui.geometry.CornerRadius(r * 1.6f)) }
        for (row in 0..1) for (i in 0 until 5) { val c = Offset(size.width * (if (row == 0) .26f else .74f) + r * 2.2f * (i - 2), size.height * .06f + r * 1.6f); val v = (if (row == 0) a else b).getOrNull(i); val at = .3f + i * .5f + row * .25f; drawCircle(Color.White.copy(alpha = .25f), r, c); if (v != null && t > at) { val k = glide(t, at, at + .18f); drawCircle(if (v == 1) Color(0xFF23B566) else Color(0xFFD8315B), r * (1.25f - .25f * k), c); val w = r * .20f; if (v == 1) { drawLine(Color.White, c + Offset(-r * .42f, 0f), c + Offset(-r * .10f, r * .36f), w, StrokeCap.Round); drawLine(Color.White, c + Offset(-r * .10f, r * .36f), c + Offset(r * .46f, -r * .34f), w, StrokeCap.Round) } else { val q = r * .34f; drawLine(Color.White, c - Offset(q, q), c + Offset(q, q), w, StrokeCap.Round); drawLine(Color.White, c + Offset(-q, q), c + Offset(q, -q), w, StrokeCap.Round) } } }
    }
)

internal fun DrawScope.drawPenaltyCover(ink: TextMeasurer) {
    val h = min(size.width * .84f, size.height * .84f); val c = center; val cam = SportCamera(); cam.zoom = h / size.height * 2.15f; cam.fit(size); cam.look(V3(0f, 1.2f, .2f), V3(0f, 1.25f, 11f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFF3E66C8), 1f to Color(0xFF12204C), center = c - Offset(0f, h * .2f), radius = h * .7f), h * .5f, c); drawArc(Color(0xFF45A957), 12f, 156f, false, c - Offset(h * .5f, h * .5f), Size(h, h)); drawCircle(Color.White.copy(alpha = .85f), h * .5f, c, style = Stroke(h * .022f)); drawNet(cam, V3(2.2f, 1.7f, 12f), .3f, .65f); drawPosts(cam); drawKeeper(cam, Dive(-2.3f, 1.5f, 0f, .4f), .42f, 0f, GuideRival, ink, 0)
    val b = c + Offset(h * .17f, h * .24f); for (i in 1..6) drawCircle(Color.White.copy(alpha = .34f - i * .05f), h * (.125f - i * .012f), b + Offset(-h * .045f * i, h * .030f * i)); drawFootball(b, h * .165f, .5f)
}
