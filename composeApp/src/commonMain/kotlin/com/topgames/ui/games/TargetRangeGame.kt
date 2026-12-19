package com.topgames.ui.games

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import com.topgames.core.games.RangeShot
import com.topgames.core.games.RangeState
import com.topgames.core.games.RangeTarget
import com.topgames.core.games.TargetRange
import com.topgames.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val RW = TargetRange.W
private const val RH = TargetRange.H

/** World units to pixels: the gallery in the middle, the scenery filling whatever room is left round it. */
private class RangeLay(val w: Float, val h: Float) {
    val u = min(w / RW, h / RH); val ox = (w - u * RW) / 2; val oy = (h - u * RH) / 2
    fun at(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
    fun world(p: Offset) = (p.x - ox) / u to (p.y - oy) / u
    val left get() = -ox / u; val right get() = RW + ox / u; val top get() = -oy / u; val bottom get() = RH + oy / u
}

/** A cork on its way. */
private class RangeCork(val sx: Float, val sy: Float, val shot: RangeShot, val born: Float) { var landed = false }
/** A target knocked off its shelf, tumbling away. */
private class RangeFall(val kind: Int, val variant: Int, var x: Float, var y: Float, var vx: Float, var vy: Float, val scale: Float, var turn: Float, val spin: Float, val flap: Boolean) { var age = 0f }
private class RangePop(val text: String, val x: Float, val y: Float, val gold: Boolean) { var age = 0f }

private class RangeView {
    var time = 0f; var aiming = false; var zoom = 0f; var hold = 0f; var after = 0f
    var ax = 5f; var ay = 6f
    var recoil = 0f; var shake = 0f
    val corks = ArrayList<RangeCork>(); val falls = ArrayList<RangeFall>(); val pops = ArrayList<RangePop>()
    val bits = Motes(260)
    var hint = false
    var sx = 0f; var sy = 0f
    fun swayed(): Pair<Float, Float> { val amp = .15f * (.22f + .78f * exp(-hold * 2.1f)); return ax + amp * sin(time * 1.7f) * cos(time * .63f) to ay + amp * .75f * sin(time * 2.3f + 1f) }
}

private fun rangeFair(level: Int) = ((level - 1) / 4) % 2 == 0

@Composable
internal fun TargetRangeGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { TargetRangeBoard(game, state, store, endless) }
}

@Composable
private fun TargetRangeBoard(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }; val best = remember(session) { store.statsFor(game).bestScore }
    val saved = rememberSavedGame<RangeState>(store, game.id, session) { it.isUsable && it.endless == endless && (endless || it.level == level) && !TargetRange.lost(it) && !TargetRange.done(it) }
    var now by remember(session) { mutableStateOf(saved ?: TargetRange.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else Random.nextInt(1, 1_000_000), endless)) }
    val view = remember(session) { RangeView().also { it.time = now.time } }; val clock = remember(session) { GameClock() }
    val sprites = remember { MatchSprites() }; val ink = rememberTextMeasurer(); val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current
    var finished by remember(session) { mutableStateOf(false) }; var cheer by remember(session) { mutableStateOf<String?>(null) }; var intro by remember(session) { mutableStateOf(true) }
    var lay by remember(session) { mutableStateOf<RangeLay?>(null) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { now.copy(time = view.time) }
    fun shout(s: String, ms: Long = 1100) { scope.launch { cheer = s; delay(ms); if (cheer == s) cheer = null } }
    LaunchedEffect(session) { delay(3600); intro = false }
    val fair = rangeFair(if (endless) (now.wave + 3) / 2 else level)

    fun settle() {
        if (finished) return
        if (TargetRange.done(now)) {
            finished = true; val s = now
            scope.launch { delay(900); store.playClip("calm_win.wav", 0, .7f); haptic.performHapticFeedback(HapticFeedbackType.LongPress); delay(500); store.recordVaultWin(game, s.score, if (s.misses == 0) "Not one cork wasted!" else "Level $level cleared!", TargetRange.stars(s)) }
        } else if (TargetRange.lost(now)) {
            finished = true; val s = now
            if (endless) store.updateVaultBestScore(game, s.score)
            val tip = when {
                s.wind != 0f -> "Aim a little into the wind."
                s.laneSpeed.any { it != 0f } -> "Aim just ahead of moving targets."
                else -> "Hold on a target, then lift to shoot."
            }
            scope.launch { delay(1100); store.recordVaultLoss(game, if (endless) (if (s.score > best && best > 0) "A new best!" else "Out of corks") else "Out of corks",
                if (endless) "You scored ${grouped(s.score)} over ${s.wave} ${if (s.wave == 1) "round" else "rounds"}." else "${TargetRange.left(s)} ${if (TargetRange.left(s) == 1) "target was" else "targets were"} left. $tip") }
        }
    }

    fun shoot() {
        val (x, y) = view.swayed(); val shot = TargetRange.fire(now, x, y, view.time) ?: return
        now = shot.state; view.corks += RangeCork(view.ax, RH + 1.2f, shot, view.time); view.recoil = 1f; view.after = shot.flight + .32f; view.hint = false
        store.playClip("range_cork.wav", Random.nextInt(-1, 2), .75f); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (endless) store.updateVaultBestScore(game, now.score)
        if (shot.waveDone) scope.launch { delay(700); store.playClip("cannon_star.wav", 0, .6f); shout("Round ${now.wave}  ·  +2 corks", 1400) }
        settle()
    }

    /** The cork arrives: the target reacts, crumbs fly, points float up. */
    fun land(c: RangeCork) {
        c.landed = true; val s = c.shot; val g = s.target; val (ix, iy) = s.impact; val r = view.bits.rng
        if (g == null) {
            if (iy > 3.9f) repeat(9) { val a = r.nextFloat() * 6.283f; view.bits.add(ix, iy, cos(a) * .9f, sin(a) * .6f - .6f, .07f + .06f * r.nextFloat(), .55f, if (fair) Color(0xFFE9D6B8) else Color(0xFFE2B47C), 1.2f, .25f) }
            store.playClip("arcade_poof.wav", 2, .35f); return
        }
        val k = TargetRange.LaneScale[g.lane]; val (gx, gy) = TargetRange.place(now, g, c.born + s.flight); val v = g.id % 4
        when (g.kind) {
            TargetRange.BOTTLE -> { repeat(18) { val a = r.nextFloat() * 6.283f; val sp = 1.5f + r.nextFloat() * 3.5f; view.bits.add(gx, gy - .2f * k, cos(a) * sp, sin(a) * sp - 2.5f, (.05f + .06f * r.nextFloat()) * k, .7f + .3f * r.nextFloat(), RangeGlass[v].copy(alpha = .9f), 14f, kind = 2, spin = 600f) }
                repeat(6) { view.bits.add(gx, gy, (r.nextFloat() - .5f) * 3f, -r.nextFloat() * 3f, .03f * k, .4f, Color.White, 6f, kind = 3) }; store.playClip("arcade_glass_break.wav", r.nextInt(-1, 2), .55f) }
            TargetRange.CAN -> { view.falls += RangeFall(g.kind, v, gx, gy, (if (ix > gx) -1.2f else 1.2f) + (r.nextFloat() - .5f), -5.2f, k, 0f, (if (ix > gx) -1 else 1) * 640f, false); store.playClip("range_tin.wav", r.nextInt(-1, 2), .65f) }
            TargetRange.BALLOON -> { repeat(12) { val a = r.nextFloat() * 6.283f; view.bits.add(gx, gy, cos(a) * 2.6f, sin(a) * 2.6f, .07f * k, .5f, RangeBalloons[v], 5f, kind = 2, spin = 400f) }; repeat(10) { val a = r.nextFloat() * 6.283f; view.bits.add(gx, gy, cos(a) * 1.8f, sin(a) * 1.8f - 1f, .04f, .9f, RangeConfetti[it % RangeConfetti.size], 3f, kind = 4, spin = 300f) }; store.playClip("balloon_pop_${1 + r.nextInt(4)}.wav", 0, .6f) }
            TargetRange.PLATE -> { repeat(14) { val a = r.nextFloat() * 6.283f; val sp = 1.2f + r.nextFloat() * 3f; view.bits.add(gx, gy, cos(a) * sp, sin(a) * sp - 2f, (.06f + .07f * r.nextFloat()) * k, .8f, if (it % 3 == 0) Color(0xFFFFE2B8) else Color(0xFFD9733A), 13f, kind = 2, spin = 500f) }; store.playClip("smash_break.wav", r.nextInt(-1, 2), .5f) }
            else -> { view.falls += RangeFall(g.kind, v, gx, gy, (r.nextFloat() - .5f) * .6f, -1.2f, k, 0f, 0f, true); repeat(8) { view.bits.add(ix, iy, (r.nextFloat() - .5f) * 2.4f, -r.nextFloat() * 2.4f, .06f * k, .6f, Color(0xFFE8C48E), 10f, kind = 1, spin = 400f) }; store.playClip("range_card.wav", r.nextInt(-1, 2), .7f) }
        }
        if (s.ring == 3) { store.playClip("cannon_star.wav", 2, .55f); repeat(10) { val a = it * .628f; view.bits.add(ix, iy, cos(a) * 2.2f, sin(a) * 2.2f, .05f, .55f, Color(0xFFFFE07A), 0f, kind = 3) } }
        view.pops += RangePop(if (s.ring == 3) "Bullseye  +${s.points}" else "+${s.points}", gx, gy - .9f * k, s.ring == 3)
        view.shake = if (g.kind == TargetRange.BOTTLE || g.kind == TargetRange.PLATE) .6f else .3f
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val st = now.streak; if (st == 5 || st == 10 || st == 15) shout(if (st == 5) "Five in a row!" else if (st == 10) "Ten in a row!" else "Sharpshooter!")
    }

    fun frame(dt: Float) {
        val want = view.aiming || (view.after > 0f && view.zoom > .3f)
        view.zoom += ((if (want) 1f else 0f) - view.zoom) * min(1f, dt * (if (want) 9f else 6f))
        if (view.aiming) view.hold += dt; view.after = max(0f, view.after - dt)
        view.recoil = max(0f, view.recoil - dt * 5f); view.shake = max(0f, view.shake - dt * 3f)
        view.bits.step(dt)
        for (c in view.corks) if (!c.landed && view.time >= c.born + c.shot.flight) land(c)
        view.corks.removeAll { it.landed && view.time > it.born + it.shot.flight + .1f }
        for (f in view.falls) { f.age += dt; if (f.flap) { f.turn = min(90f, f.turn + dt * 420f) } else { f.vy += 16f * dt; f.x += f.vx * dt; f.y += f.vy * dt; f.turn += f.spin * dt } }
        view.falls.removeAll { it.age > 1.6f }
        for (p in view.pops) p.age += dt; view.pops.removeAll { it.age > 1.2f }
    }
    RunClock(clock, alive = state.activeOutcome == null, onFrame = ::frame) { view.time += 1f / clock.hz }

    val goal = if (endless) "" else "Hit all ${now.targets.size} targets"
    val introText = if (endless) "Round ${now.wave}  ·  every hit gives a cork back" else when {
        level == 1 -> "$goal  ·  hold to aim, let go to shoot"
        now.wind != 0f && now.laneSpeed.any { it != 0f } -> "$goal  ·  aim into the wind and ahead"
        now.wind != 0f -> "$goal  ·  aim a little into the wind"
        now.laneSpeed.any { it != 0f } -> "$goal  ·  aim ahead of the movers"
        else -> "$goal  ·  far ones drop a little"
    }
    ArcadeTable(tall = .70f..0.98f, wide = .92f..1.12f,
        top = { m, _ ->
            if (endless) GoalCard(m, "Endless  ·  Round ${now.wave}  ·  Best ${grouped(max(best, now.score))}", grouped(now.score), TargetRange.left(now).let { 1f - it / now.targets.size.toFloat() }, "${now.corks}", if (now.corks == 1) "cork" else "corks", low = now.corks <= 2)
            else GoalCard(m, "Level $level  ·  ${TargetRange.left(now)} to go", goal, 1f - TargetRange.left(now) / now.targets.size.toFloat(), "${now.corks}", if (now.corks == 1) "cork" else "corks", low = now.corks <= TargetRange.left(now) && now.corks <= 3)
        },
        tools = { m, wide -> ToolGrid(m, wide,
            { ToolTile(it, Icons.Rounded.Lightbulb, "Hint", now.hints, active = view.hint, ready = !finished) { if (!view.hint && now.hints > 0) { view.hint = true; now = now.copy(hints = now.hints - 1, hintsUsed = now.hintsUsed + 1); store.playClip("riddle_hint.wav", 0, .5f); clock.go() } } },
            { ToolTile(it, Icons.Rounded.Replay, "Start again", ready = !finished) { store.playTap(); now = TargetRange.new(level, Random.nextInt(1, 1_000_000), endless); view.time = 0f; view.corks.clear(); view.falls.clear(); view.pops.clear(); view.bits.clear(); view.hint = false; intro = true; scope.launch { delay(3200); intro = false } } },
            { if (!state.dailyModeActive) EndlessTool(it, store, game.id, endless, !finished) })
        }
    ) { _ ->
        val shape = RoundedCornerShape(28.dp); val dark = Look.dark
        Box(Modifier.fillMaxSize().clip(shape).border(3.dp, Look.Cream, shape)
            .semantics { contentDescription = "Shooting gallery. ${TargetRange.left(now)} targets left, ${now.corks} corks. Wind ${now.wind.roundToInt()}. Press and hold to look through the scope, move to aim, let go to shoot" }
            .arcadeKeys { k, d -> when {
                k in LeftKeys || k in RightKeys || k in UpKeys || k in DownKeys -> { if (d) { clock.go(); view.aiming = true; view.ax = (view.ax + (if (k in LeftKeys) -.12f else if (k in RightKeys) .12f else 0f)).coerceIn(.3f, RW - .3f); view.ay = (view.ay + (if (k in UpKeys) -.12f else if (k in DownKeys) .12f else 0f)).coerceIn(.6f, RH - .4f) }; true }
                k == Key.Spacebar || k == Key.Enter -> { if (!d && !finished) { view.aiming = false; shoot(); view.hold = 0f }; true }
                else -> false } }
            .pointerInput(session) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); if (finished) return@awaitEachGesture
                    clock.go(); val l = lay ?: return@awaitEachGesture
                    // A new press always chooses a new target. Residual zoom from
                    // the last cork should only affect the animation, never the aim.
                    val (x, y) = l.world(down.position)
                    view.ax = x.coerceIn(.3f, RW - .3f)
                    view.ay = y.coerceIn(.6f, RH - .4f)
                    view.aiming = true; view.hold = 0f; store.playClip("range_zoom.wav", 0, .5f); var last = down.position
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume()
                        val zz = 1f + 1.7f * soft(view.zoom); val d = (ch.position - last) / (l.u * zz * .85f); last = ch.position
                        view.ax = (view.ax + d.x).coerceIn(.3f, RW - .3f); view.ay = (view.ay + d.y).coerceIn(.6f, RH - .4f)
                        if (ch.changedToUp() || !ch.pressed) break
                    }
                    view.aiming = false; if (!finished) shoot(); view.hold = 0f
                }
            }
        ) {
            Canvas(Modifier.fillMaxSize()) { clock.frame; val l = RangeLay(size.width, size.height); if (lay?.w != l.w || lay?.h != l.h) lay = l; drawRange(l, now, view, fair, dark, sprites, ink) }
            StartCard(clock, "Hold to aim", "Let go to shoot", show = !finished && !clock.ran && !intro, at = BiasAlignment(0f, .84f))
            RangeIntro(introText, intro && !finished, Modifier.align(Alignment.TopCenter).padding(top = 12.dp, start = 12.dp, end = 12.dp))
        }
        Box(Modifier.align(Alignment.Center)) { Cheer(cheer) }
    }
}

/** One line at the start of each level, on a cream card so it reads over any scene. */
@Composable
private fun RangeIntro(text: String, show: Boolean, modifier: Modifier) {
    val k by animateFloatAsState(if (show) 1f else 0f, tween(if (show) 380 else 520))
    if (k < .01f) return
    Surface(modifier.graphicsLayer { alpha = k; translationY = (1f - k) * -18.dp.toPx() }, shape = CircleShape, color = Look.Cream, contentColor = Look.Ink, shadowElevation = 8.dp) {
        Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

// ==================== DRAWING ====================

private val RangeGlass = listOf(Color(0xFF4FB06A), Color(0xFFC98A2E), Color(0xFF4C8FD6), Color(0xFF3FA79B))
private val RangeBalloons = listOf(Color(0xFFF0435C), Color(0xFFFFC23A), Color(0xFF3E9BEA), Color(0xFF9B5CF0))
private val RangeConfetti = listOf(Color(0xFFFFD84A), Color(0xFF4FD1C5), Color(0xFFFF7AA8), Color(0xFF8FD14F), Color(0xFFFFFFFF))
private val RangeCans = listOf(Color(0xFFD8343F) to Color(0xFFFFF0DA), Color(0xFF2F7FD6) to Color(0xFFFFE07A), Color(0xFF2FA866) to Color(0xFFFFFFFF), Color(0xFFF28A2E) to Color(0xFF3A2A5A))

private fun DrawScope.drawRange(l: RangeLay, s: RangeState, v: RangeView, fair: Boolean, dark: Boolean, sprites: MatchSprites, ink: TextMeasurer) {
    val ze = soft(v.zoom); val z = 1f + 1.7f * ze
    val a = l.at(v.ax, v.ay); val c = Offset(size.width / 2, size.height / 2); val pivot = a + (c - a) * ze
    val shake = if (v.shake > 0f) Offset(sin(v.time * 61f) * v.shake * l.u * .05f, cos(v.time * 47f) * v.shake * l.u * .04f) else Offset.Zero
    withTransform({ translate(pivot.x - a.x * z + shake.x, pivot.y - a.y * z + shake.y); scale(z, z, Offset.Zero) }) {
        val still = sprites.get("rangebg$fair$dark", size.width.toInt().coerceAtLeast(8), size.height.toInt().coerceAtLeast(8)) { if (fair) drawFairStill(l, dark) else drawDesertStill(l, dark) }
        drawImage(still)
        if (fair) drawFairLive(l, s, v.time, dark, ink) else drawDesertLive(l, s, v.time, dark, ink)
        // Targets, far lane first so the near ones stand in front.
        for (lane in 2 downTo 0) for (g in s.targets) if (g.lane == lane && (g.hit < 0f || v.time < g.hit)) {
            val (x, y) = TargetRange.place(s, g, v.time); if (s.laneSpeed[lane] != 0f && !TargetRange.inView(x, lane) && (x < .9f || x > 9.1f)) continue
            putRangeTarget(sprites, g.kind, g.id % 4, l.at(x, y), l.u * TargetRange.LaneScale[lane], 0f)
        }
        if (fair) drawFairFront(l, s, v.time, dark) else drawDesertFront(l, s, v.time, dark)
        drawCorkRow(l, s.corks, v.recoil)
        for (f in v.falls) { val p = l.at(f.x, f.y); val al = (1.6f - f.age).coerceIn(0f, 1f)
            if (f.flap) withTransform({ scale(1f, cos(f.turn * PI.toFloat() / 180f).coerceAtLeast(.02f), p + Offset(0f, TargetRange.half(f.kind).second * l.u * f.scale * 1.45f)) }) { putRangeTarget(sprites, f.kind, f.variant, p, l.u * f.scale, 0f, al) }
            else rotate(f.turn, p) { putRangeTarget(sprites, f.kind, f.variant, p, l.u * f.scale, 0f, al) } }
        v.bits.each { m -> val p = l.at(m.x, m.y); val al = (1f - m.k).coerceIn(0f, 1f)
            when (m.kind) {
                1 -> rotate(m.turn, p) { drawRect(m.color, p - Offset(m.r * l.u, m.r * l.u * .6f), Size(m.r * 2 * l.u, m.r * 1.2f * l.u), alpha = al) }
                2 -> rotate(m.turn, p) { val q = Path().apply { moveTo(p.x, p.y - m.r * l.u); lineTo(p.x + m.r * l.u * .8f, p.y + m.r * l.u * .6f); lineTo(p.x - m.r * l.u * .7f, p.y + m.r * l.u * .4f); close() }; drawPath(q, m.color, alpha = al); drawPath(q, Color.White, alpha = al * .35f, style = Stroke(l.u * .01f)) }
                3 -> { drawCircle(m.color, m.r * l.u * 2.2f, p, alpha = al * .25f); drawCircle(m.color, m.r * l.u, p, alpha = al) }
                4 -> rotate(m.turn, p) { drawRect(m.color, p - Offset(m.r * l.u, m.r * l.u * .45f), Size(m.r * 2 * l.u, m.r * .9f * l.u), alpha = al) }
                else -> drawCircle(m.color, m.r * l.u * (1f + m.k), p, alpha = al * .7f)
            } }
        // Corks in flight shrink as they go further away.
        for (ck in v.corks) if (!ck.landed) { val t = ((v.time - ck.born) / ck.shot.flight).coerceIn(0f, 1f); val (ix, iy) = ck.shot.impact
            val p = l.at(ck.sx + (ix - ck.sx) * t, ck.sy + (iy - ck.sy) * t - sin(t * PI.toFloat()) * .25f); val k = (1f - t * .8f) * l.u * .16f * (1f - .4f * TargetRange.far(ck.shot.lane) * t)
            drawLine(Color.White.copy(alpha = .35f), p, p + (l.at(ck.sx, ck.sy) - p) * .08f, k * .5f, StrokeCap.Round); drawCorkPiece(p, k) }
        if (v.hint) drawRangeHint(l, s, v)
        for (p in v.pops) { val q = l.at(p.x, p.y - p.age * .7f); val al = (1.2f - p.age).coerceIn(0f, 1f) / 1f
            readableText(ink, p.text, q, (if (p.gold) 19f else 17f).dp.toPx() / z, if (p.gold) Color(0xFFFFE07A) else Color.White, alpha = al.coerceAtMost(1f)) }
    }
    drawWindTag(l, s, ink, dark)
    if (ze > .02f) drawScope(l, s, v, ze, z, ink)
}

private fun DrawScope.drawCorkPiece(c: Offset, r: Float) {
    drawCircle(Color(0xFF6A3E1C), r, c + Offset(r * .15f, r * .2f)); drawCircle(Color(0xFFC98A4E), r, c); drawCircle(Color(0xFFE8B87A), r * .55f, c - Offset(r * .25f, r * .25f))
}

/** The corks still to shoot, lying in a row on the counter. */
private fun DrawScope.drawCorkRow(l: RangeLay, n: Int, recoil: Float) {
    val shown = min(n, 14); val y = 10.62f; val gap = .5f; val x0 = RW / 2 - (shown - 1) * gap / 2
    for (i in 0 until shown) { val c = l.at(x0 + i * gap, y); val r = l.u * .17f
        drawOval(Color.Black.copy(alpha = .25f), Offset(c.x - r, c.y + r * .55f), Size(r * 2, r * .7f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE6B57A), Color(0xFFB57B44), Color(0xFF7A4A22)), c.y - r * .8f, c.y + r * .8f), c - Offset(r * .8f, r * .8f), Size(r * 1.6f, r * 1.6f), CornerRadius(r * .5f))
        drawOval(Color(0xFFF2CC94), Offset(c.x - r * .55f, c.y - r * .8f), Size(r * 1.1f, r * .5f)); for (d in 0..2) drawCircle(Color(0xFF8A5A2A), r * .07f, c + Offset((d - 1) * r * .28f, -r * .56f + (d % 2) * r * .1f)) }
    if (recoil > 0f) { val c = l.at(RW / 2, 11.4f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFF3C4).copy(alpha = .7f * recoil), Color.Transparent), c, l.u * 1.2f), l.u * 1.2f, c) }
}

/** Wind and lane distances: what a shooter reads before each shot. */
private fun DrawScope.drawWindTag(l: RangeLay, s: RangeState, ink: TextMeasurer, dark: Boolean) {
    val h = 30.dp.toPx(); val w = 118.dp.toPx(); val o = Offset(12.dp.toPx(), size.height - h - 12.dp.toPx())
    drawRoundRect(Color.Black.copy(alpha = .25f), o + Offset(0f, 3.dp.toPx()), Size(w, h), CornerRadius(h / 2))
    drawRoundRect(Color(0xFF2A1844).copy(alpha = .88f), o, Size(w, h), CornerRadius(h / 2)); drawRoundRect(Color.White.copy(alpha = .35f), o, Size(w, h), CornerRadius(h / 2), style = Stroke(1.2f.dp.toPx()))
    val c = o + Offset(h * .62f, h / 2); val wd = s.wind; val r = h * .32f
    if (wd == 0f) drawCircle(Color(0xFFBFEFFF), r * .45f, c) else { val sgn = if (wd > 0) 1f else -1f; val p = Path().apply { moveTo(c.x + sgn * r, c.y); lineTo(c.x - sgn * r * .2f, c.y - r * .8f); lineTo(c.x - sgn * r * .2f, c.y - r * .3f); lineTo(c.x - sgn * r, c.y - r * .3f); lineTo(c.x - sgn * r, c.y + r * .3f); lineTo(c.x - sgn * r * .2f, c.y + r * .3f); lineTo(c.x - sgn * r * .2f, c.y + r * .8f); close() }; drawPath(p, Color(0xFFBFEFFF)) }
    readableText(ink, if (wd == 0f) "No wind" else "Wind ${formatWind(abs(wd))}", o + Offset(h * 1.2f + (w - h * 1.2f) / 2, h / 2), 14.dp.toPx(), Color.White, FontWeight.Bold)
}
private fun formatWind(w: Float) = if (w % 1f == 0f) "${w.toInt()}" else if (w < 1f) "½" else "${w.toInt()}½"

/** The dot to aim at for the nearest target, with the way the cork will bend. */
private fun DrawScope.drawRangeHint(l: RangeLay, s: RangeState, v: RangeView) {
    val g = s.targets.filter { it.hit < 0f }.filter { val (x, _) = TargetRange.place(s, it, v.time); TargetRange.inView(x, it.lane) }
        .minByOrNull { val (x, y) = TargetRange.place(s, it, v.time); (x - v.ax) * (x - v.ax) + (y - v.ay) * (y - v.ay) } ?: return
    val (hx, hy) = TargetRange.aimFor(s, g, v.time); val (tx, ty) = TargetRange.place(s, g, v.time + TargetRange.flight(g.lane)); val p = l.at(hx, hy); val q = l.at(tx, ty)
    val beat = .5f + .5f * sin(v.time * 6f)
    drawLine(Color(0xFFFFE07A).copy(alpha = .75f), p, q, l.u * .03f, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(l.u * .08f, l.u * .08f)))
    // A glowing ring round the target it means, and a clear sight mark where to hold.
    drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFE07A).copy(alpha = .45f * beat), Color.Transparent), q, l.u * 1.1f), l.u * 1.1f, q)
    drawCircle(Color(0xFFFFE07A), l.u * (.62f + .08f * beat), q, style = Stroke(l.u * .07f)); drawCircle(Color(0xFF2A1844).copy(alpha = .5f), l.u * (.62f + .08f * beat) + l.u * .05f, q, style = Stroke(l.u * .025f))
    drawCircle(Color(0xFFFFE07A).copy(alpha = .3f + .3f * beat), l.u * (.36f + .08f * beat), p)
    for (d in listOf(Offset(1f, 0f), Offset(-1f, 0f), Offset(0f, 1f), Offset(0f, -1f))) { drawLine(Color(0xFF2A1844), p + d * l.u * .14f, p + d * l.u * .42f, l.u * .09f, StrokeCap.Round); drawLine(Color.White, p + d * l.u * .14f, p + d * l.u * .42f, l.u * .045f, StrokeCap.Round) }
    drawCircle(Color.White, l.u * .07f, p); drawCircle(Color(0xFF2A1844), l.u * .07f, p, style = Stroke(l.u * .02f))
}

/** The scope: a dark ring round a bright lens, a fine cross with dots for holding over, distance and wind below. */
private fun DrawScope.drawScope(l: RangeLay, s: RangeState, v: RangeView, ze: Float, z: Float, ink: TextMeasurer) {
    val c = Offset(size.width / 2, size.height / 2); val small = min(size.width, size.height); val big = sqrt(size.width * size.width + size.height * size.height) / 2
    val r = big + (small * .45f - big) * ze
    val mask = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addOval(Rect(c, r)) }
    drawPath(mask, Color(0xFF0E0A18).copy(alpha = .9f * ze))
    drawCircle(SafeBrush.radialGradient(listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .45f * ze)), c, r), r, c)
    drawCircle(Brush.sweepGradient(listOf(Color(0xFF6B6F7E), Color(0xFFD9DCE6), Color(0xFF5A5E6C), Color(0xFF2E3140), Color(0xFF6B6F7E)), c), r + small * .018f, c, style = Stroke(small * .035f), alpha = ze)
    drawCircle(Color(0xFF1B1D28), r + small * .036f, c, style = Stroke(small * .006f), alpha = ze)
    // Lens glare.
    drawArc(Color.White.copy(alpha = .16f * ze), 200f, 70f, false, c - Offset(r * .86f, r * .86f), Size(r * 1.72f, r * 1.72f), style = Stroke(r * .06f, cap = StrokeCap.Round))
    // The reticle sways with the breath; dots every fifth of a world unit.
    val (sx, sy) = v.swayed(); val q = c + Offset((sx - v.ax) * l.u * z, (sy - v.ay) * l.u * z); val ink2 = Color(0xFF1E1426).copy(alpha = .85f * ze); val th = 1.6f.dp.toPx(); val gap = l.u * z * .2f
    drawLine(ink2, q - Offset(r * 1.2f, 0f), q - Offset(gap * .6f, 0f), th); drawLine(ink2, q + Offset(gap * .6f, 0f), q + Offset(r * 1.2f, 0f), th)
    drawLine(ink2, q - Offset(0f, r * 1.2f), q - Offset(0f, gap * .6f), th); drawLine(ink2, q + Offset(0f, gap * .6f), q + Offset(0f, r * 1.2f), th)
    for (i in 1..6) { val d = gap * i; drawCircle(ink2, th * (if (i % 5 == 0) 1.8f else 1.25f), q + Offset(0f, d)); drawCircle(ink2, th * 1.25f, q + Offset(d, 0f)); drawCircle(ink2, th * 1.25f, q - Offset(d, 0f)) }
    drawCircle(Color(0xFFFF4458).copy(alpha = ze), th * 1.4f, q); drawCircle(Color.White.copy(alpha = .6f * ze), th * 2.6f, q, style = Stroke(th * .5f))
    if (ze > .6f) {
        val lane = if (v.ay < 5.9f) 2 else if (v.ay < 8.4f) 1 else 0; val al = ((ze - .6f) / .4f).coerceIn(0f, 1f)
        readableText(ink, "${TargetRange.LaneMetres[lane]} m", c + Offset(-r * .42f, r * .74f), 15.dp.toPx(), Color.White, alpha = al)
        readableText(ink, if (s.wind == 0f) "Calm" else "Wind ${if (s.wind < 0) "←" else "→"} ${formatWind(abs(s.wind))}", c + Offset(r * .38f, r * .74f), 15.dp.toPx(), Color(0xFFBFEFFF), alpha = al)
    }
}

// ==================== THE FAIRGROUND STALL ====================

private fun DrawScope.drawFairStill(l: RangeLay, dark: Boolean) {
    val w = size.width; val h = size.height; val u = l.u
    // Night sky or a warm afternoon behind the stall, with the big wheel far away.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF151236), Color(0xFF3A2459), Color(0xFF6E3A63)) else listOf(Color(0xFF8ED0F2), Color(0xFFCFEAF6), Color(0xFFFFE7C7)), 0f, h))
    val wheel = l.at(RW * .82f, -.6f); val wr = u * 3f
    drawCircle(if (dark) Color(0xFF2A2050) else Color(0xFFB9D7EA), wr, wheel, style = Stroke(u * .12f)); for (i in 0 until 12) { val a = i * PI.toFloat() / 6; drawLine(if (dark) Color(0xFF2A2050) else Color(0xFFB9D7EA), wheel, wheel + Offset(cos(a), sin(a)) * wr, u * .05f); drawCircle(if (dark) Color(0xFFFFC46A) else Color(0xFFF7A6B9), u * .22f, wheel + Offset(cos(a), sin(a)) * wr) }
    // The back wall: striped canvas with soft folds, darker at the foot.
    val top = l.at(0f, 1.2f).y; val foot = l.at(0f, 10.3f).y; val n = 16; val sw = w / n
    for (i in 0 until n) { val x = i * sw; val base = if (i % 2 == 0) (if (dark) Color(0xFF9E2C3E) else Color(0xFFE0485A)) else (if (dark) Color(0xFFD9C9B8) else Color(0xFFFFF3E2))
        drawRect(Brush.horizontalGradient(listOf(base.dim(.08f), base.warm(.08f), base.dim(.12f)), x, x + sw), Offset(x, top), Size(sw + 1f, foot - top)) }
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .28f), Color.Transparent, Color.Black.copy(alpha = if (dark) .45f else .2f)), top, foot), Offset(0f, top), Size(w, foot - top))
    // Shelves for the middle and far lanes: planed wood on iron brackets, a shadow on the canvas below.
    for (lane in 2 downTo 1) { val y = TargetRange.LaneShelf[lane]; val k = TargetRange.LaneScale[lane]; val a = l.at(.6f, y); val b = l.at(9.4f, y + .3f * k)
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .32f), Color.Transparent), b.y, b.y + u * .7f * k), Offset(a.x, b.y), Size(b.x - a.x, u * .7f * k))
        for (bx in listOf(1.4f, 5f, 8.6f)) { val p = l.at(bx, y + .3f * k); drawLine(Color(0xFF3A2A2A), p, p + Offset(-u * .3f * k, u * .5f * k), u * .07f * k, StrokeCap.Round) }
        drawWood(a, Size(b.x - a.x, b.y - a.y), u * .08f * k, MatchWood.Maple, lane * 5 + 1) }
    // The counter for the near lane and its painted front.
    val ct = l.at(0f, TargetRange.LaneShelf[0]); drawWood(Offset(0f, ct.y), Size(w, u * .5f), u * .1f, MatchWood.Cherry, 11)
    val fr = ct.y + u * .5f; drawRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF3A1F4E) else Color(0xFF5B2B7A), if (dark) Color(0xFF241433) else Color(0xFF3F1B56)), fr, h), Offset(0f, fr), Size(w, h - fr))
    drawLine(Color(0xFFFFCF5A), Offset(0f, fr + u * .12f), Offset(w, fr + u * .12f), u * .05f); for (i in 0..9) { val p = Offset(w * (i + .5f) / 10f, fr + u * 1.3f); drawRangeStar(p, u * .2f, Color(0xFFFFCF5A).copy(alpha = .55f)) }
    // Side posts with velvet curtains: where sliding targets come round again.
    for (side in 0..1) { val x0 = if (side == 0) l.at(0f, 0f).x else l.at(9.1f, 0f).x; val x1 = if (side == 0) l.at(.9f, 0f).x else w; val xa = if (side == 0) 0f else x0
        val curtain = Path().apply { if (side == 0) { moveTo(0f, top); lineTo(x1 + u * .2f, top); quadraticTo(x1 - u * .25f, (top + foot) / 2, x1 + u * .15f, foot); lineTo(0f, foot) } else { moveTo(w, top); lineTo(x0 - u * .2f, top); quadraticTo(x0 + u * .25f, (top + foot) / 2, x0 - u * .15f, foot); lineTo(w, foot) }; close() }
        drawPath(curtain, Brush.horizontalGradient(listOf(Color(0xFF7A1430), Color(0xFFC23A52), Color(0xFF6A1028), Color(0xFFB03049), Color(0xFF5E0E24)), xa, xa + (x1 - xa)))
        for (f in 1..3) { val fx = if (side == 0) x1 * f / 4f else x0 + (w - x0) * f / 4f; drawLine(Color.Black.copy(alpha = .18f), Offset(fx, top), Offset(fx, foot), u * .06f) }
        val px = if (side == 0) x1 - u * .05f else x0 + u * .05f; drawRect(Brush.horizontalGradient(listOf(Color(0xFFFFE6A0), Color(0xFFE0A93A), Color(0xFF9A6A1C)), px - u * .14f, px + u * .14f), Offset(px - u * .14f, 0f), Size(u * .28f, foot)) }
    // The awning: red and cream scallops with a gold trim.
    val ab = l.at(0f, 1.25f).y; drawRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF7E1F33) else Color(0xFFD23A4E), if (dark) Color(0xFF5A1426) else Color(0xFFB02A40)), 0f, ab), Offset.Zero, Size(w, ab))
    val sc = u * .62f; var x = -sc * .5f; var k = 0
    while (x < w + sc) { drawCircle(Color.Black.copy(alpha = .2f), sc * .52f, Offset(x + sc / 2, ab + sc * .06f)); drawCircle(if (k % 2 == 0) (if (dark) Color(0xFFE8DCCB) else Color(0xFFFFF5E6)) else (if (dark) Color(0xFF9E2C3E) else Color(0xFFE0485A)), sc * .5f, Offset(x + sc / 2, ab - sc * .02f)); x += sc; k++ }
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE6A0), Color(0xFFD9A136)), ab - u * .5f, ab - u * .36f), Offset(0f, ab - u * .5f), Size(w, u * .14f))
}

private fun DrawScope.drawFairLive(l: RangeLay, s: RangeState, t: Float, dark: Boolean, ink: TextMeasurer) {
    val u = l.u; val w = size.width
    // Bunting under the awning, swaying with the wind.
    val y0 = l.at(0f, 1.95f).y; val n = 14; val sw = w / n
    for (i in 0..n) { val x = i * sw; val sag = sin(i * PI.toFloat() / 2f).let { it * it } * u * .18f; val sway = sin(t * 1.6f + i * .7f) * 6f + s.wind * 2.2f
        val p = Offset(x, y0 + sag); rotate(sway, p) { val f = Path().apply { moveTo(p.x - sw * .38f, p.y); lineTo(p.x + sw * .38f, p.y); lineTo(p.x, p.y + u * .55f); close() }; drawPath(f, RangeConfetti[i % 4].dim(if (dark) .25f else 0f)); drawPath(f, Color.Black.copy(alpha = .12f), style = Stroke(u * .02f)) } }
    drawLine(Color(0xFF5A3A2A), Offset(0f, y0), Offset(w, y0), u * .03f)
    // String lights along the trim: they glow and breathe, brighter at night.
    val ly = l.at(0f, 1.42f).y; var i = 0; var x = u * .35f
    while (x < w) { val beat = .65f + .35f * sin(t * 2.2f + i * 1.3f); val c = Offset(x, ly + sin(i * .9f) * u * .04f); val warm = if (i % 3 == 0) Color(0xFFFFE08A) else if (i % 3 == 1) Color(0xFFFFB0C4) else Color(0xFFB8F0FF)
        drawCircle(SafeBrush.radialGradient(listOf(warm.copy(alpha = (if (dark) .55f else .25f) * beat), Color.Transparent), c, u * .45f), u * .45f, c); drawCircle(warm.warm(.4f), u * .09f, c); drawCircle(Color.White, u * .035f, c - Offset(u * .025f, u * .025f)); x += u * .72f; i++ }
    // The pennant on the right post shows the wind.
    drawWindFlag(l.at(9.35f, .15f), u * .9f, s.wind, t, Color(0xFFFFCF5A))
    // Lane distances on little tags.
    for (lane in 0..2) { val p = l.at(1.45f, TargetRange.LaneShelf[lane] + (if (lane == 0) .25f else .16f) * TargetRange.LaneScale[lane]); drawRangeTag(p, ink, "${TargetRange.LaneMetres[lane]} m", TargetRange.LaneScale[lane]) }
}

private fun DrawScope.drawFairFront(l: RangeLay, s: RangeState, t: Float, dark: Boolean) { if (dark) { val c = l.at(RW / 2, 6f); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFC27A).copy(alpha = .12f), Color.Transparent), c, l.u * 6f), l.u * 6f, c) } }

private fun DrawScope.drawRangeTag(c: Offset, ink: TextMeasurer, text: String, k: Float) {
    val w = 44.dp.toPx() * (.75f + .25f * k); val h = 20.dp.toPx() * (.75f + .25f * k)
    drawRoundRect(Color.Black.copy(alpha = .3f), c - Offset(w / 2, h / 2) + Offset(0f, 2.dp.toPx()), Size(w, h), CornerRadius(h * .3f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF5A3A26), Color(0xFF3A2416)), c.y - h / 2, c.y + h / 2), c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h * .3f))
    readableText(ink, text, c, 12.dp.toPx() * (.8f + .2f * k), Color(0xFFFFF1D6), FontWeight.Bold)
}

private fun DrawScope.drawWindFlag(pole: Offset, s: Float, wind: Float, t: Float, colour: Color) {
    drawLine(Color(0xFF6A4A2A), pole, pole + Offset(0f, s * 1.3f), s * .06f, StrokeCap.Round); drawCircle(Color(0xFFFFE08A), s * .07f, pole)
    val reach = .25f + .75f * (abs(wind) / 5f).coerceIn(0f, 1f); val dir = if (wind < 0) -1f else 1f; val len = s * .9f
    val p = Path(); val segs = 8
    for (k in 0..segs) { val f = k / segs.toFloat(); val x = dir * len * f * reach; val droop = len * f * (1f - reach) * 1.1f; val wv = sin(t * (3f + abs(wind)) - f * 5f) * s * .07f * f
        if (k == 0) p.moveTo(pole.x, pole.y + s * .05f) else p.lineTo(pole.x + x, pole.y + s * .05f + droop + wv) }
    for (k in segs downTo 0) { val f = k / segs.toFloat(); val x = dir * len * f * reach; val droop = len * f * (1f - reach) * 1.1f; val wv = sin(t * (3f + abs(wind)) - f * 5f) * s * .07f * f
        p.lineTo(pole.x + x - (if (reach < .4f) dir * s * .3f * (1f - f) else 0f), pole.y + s * .05f + droop + wv + s * .42f * (1f - f * .75f)) }
    p.close(); drawPath(p, colour); drawPath(p, Color.Black.copy(alpha = .18f), style = Stroke(s * .02f))
}

// ==================== THE DESERT RANGE ====================

private fun DrawScope.drawDesertStill(l: RangeLay, dark: Boolean) {
    val w = size.width; val h = size.height; val u = l.u; val horizon = l.at(0f, 3.35f).y
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF14123A), Color(0xFF3B2A66), Color(0xFFB0587A)) else listOf(Color(0xFF6CC3F0), Color(0xFFBDE6F7), Color(0xFFFFE3B5)), 0f, horizon))
    if (dark) { val r = Random(9); repeat(60) { drawCircle(Color.White.copy(alpha = .3f + .5f * r.nextFloat()), u * (.015f + .03f * r.nextFloat()), Offset(w * r.nextFloat(), horizon * .85f * r.nextFloat())) } }
    val orb = l.at(2.2f, .8f); drawCircle(SafeBrush.radialGradient(listOf((if (dark) Color(0xFFF4F0DC) else Color(0xFFFFF6C8)).copy(alpha = .6f), Color.Transparent), orb, u * 2.2f), u * 2.2f, orb); drawCircle(if (dark) Color(0xFFF4F0DC) else Color(0xFFFFF3B8), u * .62f, orb)
    if (dark) drawCircle(Color(0xFF2A2560), u * .52f, orb + Offset(u * .26f, -u * .14f))
    // Mesas: flat-topped rocks in two blue-grey rows of distance.
    fun mesa(x0: Float, x1: Float, top: Float, colour: Color) { val p = Path().apply { val a = l.at(x0, 3.4f); val b = l.at(x1, 3.4f); val t0 = l.at(x0 + .5f, top); val t1 = l.at(x1 - .5f, top); moveTo(a.x, a.y); lineTo(t0.x - u * .15f, t0.y + u * .25f); lineTo(t0.x, t0.y); lineTo(t1.x, t1.y); lineTo(t1.x + u * .2f, t1.y + u * .3f); lineTo(b.x, b.y); close() }
        drawPath(p, Brush.verticalGradient(listOf(colour.warm(.12f), colour.dim(.1f)), l.at(0f, top).y, horizon)) }
    val far = if (dark) Color(0xFF6A3F78) else Color(0xFFE6A27A); val near = if (dark) Color(0xFF52305E) else Color(0xFFD27F56)
    mesa(l.left - 1f, 2.8f, 2.1f, far); mesa(5.6f, 9.3f, 1.7f, far); mesa(8.2f, l.right + 1f, 2.5f, near); mesa(1.5f, 4.6f, 2.6f, near)
    // Sand, with soft dune stripes getting wider as they come closer.
    drawRect(Brush.verticalGradient(if (dark) listOf(Color(0xFF8A5368), Color(0xFF5E3A55), Color(0xFF3E2742)) else listOf(Color(0xFFF7D9A2), Color(0xFFEFC27F), Color(0xFFE0A766)), horizon, h), Offset(0f, horizon), Size(w, h - horizon))
    for (i in 0 until 9) { val y = horizon + (h - horizon) * (i / 9f).let { it * it } + u * .1f; drawLine(Color.White.copy(alpha = if (dark) .05f else .16f), Offset(0f, y), Offset(w, y + u * .15f), u * (.04f + .06f * i / 9f)) }
    // Fences for the far and middle lanes.
    for (lane in 2 downTo 1) { val y = TargetRange.LaneShelf[lane]; val k = TargetRange.LaneScale[lane]
        drawRect(Color.Black.copy(alpha = .18f), l.at(.4f, y + .28f * k), Size(l.u * 9.2f, u * .22f * k))
        for (px in 0..10) { val p = l.at(.55f + px * .89f, y); drawRect(Brush.horizontalGradient(listOf(Color(0xFFB98A5A), Color(0xFF7A5232)), p.x - u * .07f * k, p.x + u * .07f * k), Offset(p.x - u * .07f * k, p.y - u * .3f * k), Size(u * .14f * k, u * .62f * k)) }
        drawWood(l.at(.4f, y), Size(u * 9.2f, u * .26f * k), u * .06f * k, MatchWood.Walnut, lane * 3 + 2) }
    // The near table, sandbags in front of it.
    val ct = l.at(0f, TargetRange.LaneShelf[0]); drawWood(Offset(0f, ct.y), Size(w, u * .5f), u * .1f, MatchWood.Walnut, 17)
    val fr = ct.y + u * .5f; drawRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF4A2E2A) else Color(0xFF8A5A36), if (dark) Color(0xFF2E1C1E) else Color(0xFF5E3A20)), fr, h), Offset(0f, fr), Size(w, h - fr))
    var bx = -u * .3f; var row = 0; while (bx < w) { val c = Offset(bx + u * .55f, fr + u * 1.05f); drawRoundRect(Brush.verticalGradient(listOf(if (dark) Color(0xFF8E7A6A) else Color(0xFFE5D2AE), if (dark) Color(0xFF5A4A42) else Color(0xFFB59C74)), c.y - u * .3f, c.y + u * .3f), c - Offset(u * .55f, u * .3f), Size(u * 1.1f, u * .6f), CornerRadius(u * .25f)); bx += u * 1.05f; row++ }
    // Side walls of planks, where sliding targets go round.
    for (side in 0..1) { val a = if (side == 0) 0f else l.at(9.1f, 0f).x; val b = if (side == 0) l.at(.9f, 0f).x else w; val top = l.at(0f, 3.0f).y; val foot = ct.y
        drawRect(Color.Black.copy(alpha = .2f), Offset(if (side == 0) b else a - u * .25f, top), Size(u * .25f, foot - top))
        drawWood(Offset(a, top), Size(b - a, foot - top), u * .12f, MatchWood.Maple, 23 + side, upright = true)
        val mid = Offset((a + b) / 2, top + (foot - top) * .32f); drawCircle(Color(0xFFE0485A), u * .3f, mid); drawCircle(Color.White, u * .2f, mid); drawCircle(Color(0xFFE0485A), u * .1f, mid) }
}

private fun DrawScope.drawDesertLive(l: RangeLay, s: RangeState, t: Float, dark: Boolean, ink: TextMeasurer) {
    val u = l.u
    // A tumbleweed rolls through, carried by the wind.
    val speed = if (s.wind == 0f) .5f else s.wind * .35f; val span = l.right - l.left + 3f; val tx = l.left - 1.5f + ((t * speed).mod(span) + span).mod(span); val ty = 8.35f - abs(sin(t * 3f)) * .18f
    val tc = l.at(tx, ty); rotate(t * speed * 90f, tc) { for (k in 0..5) drawCircle(Color(0xFFB8925A).copy(alpha = .85f), u * (.32f - k * .03f), tc + Offset(cos(k * 1.1f), sin(k * 1.7f)) * u * .05f, style = Stroke(u * .035f)) }
    drawOval(Color.Black.copy(alpha = .12f), Offset(tc.x - u * .3f, l.at(0f, 8.62f).y), Size(u * .6f, u * .12f))
    // Dust drifting with the wind.
    val r = Random(4); repeat(16) { val x0 = r.nextFloat() * (l.right - l.left) + l.left; val y = 3.6f + r.nextFloat() * 6f; val x = l.left + ((x0 - l.left + t * (s.wind * .25f + .1f)).mod(l.right - l.left)); drawCircle(Color.White.copy(alpha = if (dark) .1f else .25f), u * (.03f + .03f * r.nextFloat()), l.at(x, y + sin(t + it) * .1f)) }
    if (dark) for (lane in 1..2) for (px in listOf(.55f, 9.45f)) { val p = l.at(px, TargetRange.LaneShelf[lane] - .55f * TargetRange.LaneScale[lane]); val beat = .8f + .2f * sin(t * 3f + px); drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFFFC46A).copy(alpha = .5f * beat), Color.Transparent), p, u * 1.2f), u * 1.2f, p); drawCircle(Color(0xFFFFE6A0), u * .1f, p) }
    // The windsock on its pole: fuller the stronger the wind.
    drawWindSock(l.at(.45f, 2.35f), u, s.wind, t)
    for (lane in 0..2) { val p = l.at(1.45f, TargetRange.LaneShelf[lane] + (if (lane == 0) .25f else .14f) * TargetRange.LaneScale[lane]); drawRangeTag(p, ink, "${TargetRange.LaneMetres[lane]} m", TargetRange.LaneScale[lane]) }
}

private fun DrawScope.drawDesertFront(l: RangeLay, s: RangeState, t: Float, dark: Boolean) {
    // Friendly cacti at the sides, in front of everything far away.
    for ((x, k) in listOf(l.left + .2f to 1.1f, l.right - .3f to .9f)) { if (x > .7f && x < 9.3f) continue; drawRangeCactus(l.at(x, 9.7f), l.u * k) }
}

private fun DrawScope.drawRangeCactus(foot: Offset, u: Float) {
    val green = Brush.horizontalGradient(listOf(Color(0xFF7FCB6A), Color(0xFF3F9A4E), Color(0xFF2A6E3A)), foot.x - u * .3f, foot.x + u * .3f)
    drawRoundRect(green, Offset(foot.x - u * .3f, foot.y - u * 2.6f), Size(u * .6f, u * 2.6f), CornerRadius(u * .3f))
    drawRoundRect(green, Offset(foot.x - u * .95f, foot.y - u * 1.9f), Size(u * .42f, u * .9f), CornerRadius(u * .21f)); drawRoundRect(green, Offset(foot.x - u * .95f, foot.y - u * 1.25f), Size(u * .8f, u * .36f), CornerRadius(u * .18f))
    drawRoundRect(green, Offset(foot.x + u * .5f, foot.y - u * 2.3f), Size(u * .4f, u * .95f), CornerRadius(u * .2f)); drawRoundRect(green, Offset(foot.x + u * .1f, foot.y - u * 1.6f), Size(u * .8f, u * .34f), CornerRadius(u * .17f))
    for (k in 0..3) drawLine(Color.White.copy(alpha = .25f), Offset(foot.x - u * .12f + k * u * .08f, foot.y - u * 2.4f), Offset(foot.x - u * .12f + k * u * .08f, foot.y - u * .2f), u * .02f)
    drawCircle(Color(0xFFFF8FB0), u * .14f, Offset(foot.x, foot.y - u * 2.62f))
}

private fun DrawScope.drawWindSock(pole: Offset, u: Float, wind: Float, t: Float) {
    drawLine(Color(0xFF8A8A9A), pole, pole + Offset(0f, u * 1.6f), u * .06f, StrokeCap.Round)
    val k = (abs(wind) / 5f).coerceIn(0f, 1f); val dir = if (wind < 0) -1f else 1f; val droop = 80f * (1f - (.15f + .85f * k))
    rotate(dir * droop + sin(t * 4f) * 4f * (1f - k * .5f), pole) { val len = u * 1.1f
        for (b in 0 until 4) { val x0 = len * b / 4f; val x1 = len * (b + 1) / 4f; val r0 = u * (.2f - .03f * b); val r1 = u * (.2f - .03f * (b + 1))
            val p = Path().apply { moveTo(pole.x + dir * x0, pole.y - r0); lineTo(pole.x + dir * x1, pole.y - r1); lineTo(pole.x + dir * x1, pole.y + r1); lineTo(pole.x + dir * x0, pole.y + r0); close() }
            drawPath(p, if (b % 2 == 0) Color(0xFFFF7A2E) else Color.White) } }
}

// ==================== TARGETS ====================

private fun DrawScope.putRangeTarget(sprites: MatchSprites, kind: Int, variant: Int, c: Offset, s: Float, turn: Float, alpha: Float = 1f) {
    val (hw, hh) = TargetRange.half(kind); val pw = (s * hw * 3.2f).roundToInt().coerceAtLeast(6); val ph = (s * hh * 3.2f + s * .9f).roundToInt().coerceAtLeast(6)
    val img = sprites.get("rt$kind/$variant", pw, ph) { drawRangeTarget(kind, variant, Offset(this.size.width / 2, s * hh * 1.6f), s) }
    putSprite(img, c + Offset(0f, (ph / 2f - s * hh * 1.6f)), pw.toFloat(), ph.toFloat(), alpha)
}

/** One target drawn with [s] pixels for a world unit, its middle at [c]. */
internal fun DrawScope.drawRangeTarget(kind: Int, variant: Int, c: Offset, s: Float) {
    val (hw, hh) = TargetRange.half(kind)
    when (kind) {
        TargetRange.BOARD -> {
            val r = hw * s; drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFC08A5C), Color(0xFF7A4E2C)), c.x - s * .07f, c.x + s * .07f), Offset(c.x - s * .07f, c.y + r * .8f), Size(s * .14f, s * .45f), CornerRadius(s * .03f))
            drawCircle(Color.Black.copy(alpha = .28f), r, c + Offset(s * .05f, s * .07f))
            val rings = listOf(Color(0xFFFFF4E2), Color(0xFFE0485A), Color(0xFFFFF4E2), Color(0xFFE0485A), Color(0xFFFFC94A))
            for ((i, col) in rings.withIndex()) { val rr = r * (1f - i * .2f); drawCircle(SafeBrush.radialGradient(listOf(col.warm(.25f), col, col.dim(.18f)), c - Offset(rr * .35f, rr * .35f), rr * 1.6f), rr, c) }
            drawCircle(Color(0xFF8A5A2E), r, c, style = Stroke(s * .05f)); drawCircle(Color.White.copy(alpha = .4f), r * .9f, c - Offset(0f, 0f), style = Stroke(s * .02f))
            drawArc(Color.White.copy(alpha = .35f), 200f, 60f, false, c - Offset(r * .78f, r * .78f), Size(r * 1.56f, r * 1.56f), style = Stroke(s * .05f, cap = StrokeCap.Round))
        }
        TargetRange.BOTTLE -> {
            val g = RangeGlass[variant]; val bw = hw * s; val top = c.y - hh * s; val body = c.y - hh * s * .25f; val foot = c.y + hh * s
            drawOval(Color.Black.copy(alpha = .25f), Offset(c.x - bw * 1.1f, foot - s * .05f), Size(bw * 2.2f, s * .14f))
            val p = Path().apply { moveTo(c.x - bw * .38f, top + s * .08f); lineTo(c.x + bw * .38f, top + s * .08f); lineTo(c.x + bw * .38f, body - s * .18f); quadraticTo(c.x + bw, body - s * .1f, c.x + bw, body + s * .1f); lineTo(c.x + bw, foot - s * .06f); quadraticTo(c.x + bw, foot, c.x + bw * .8f, foot); lineTo(c.x - bw * .8f, foot); quadraticTo(c.x - bw, foot, c.x - bw, foot - s * .06f); lineTo(c.x - bw, body + s * .1f); quadraticTo(c.x - bw, body - s * .1f, c.x - bw * .38f, body - s * .18f); close() }
            drawPath(p, Brush.horizontalGradient(listOf(g.warm(.35f), g, g.dim(.35f)), c.x - bw, c.x + bw), alpha = .92f)
            drawRoundRect(Color(0xFFFFF4E2), Offset(c.x - bw * .98f, body + s * .2f), Size(bw * 1.96f, s * .32f), CornerRadius(s * .02f)); drawRect(Color(0xFFE0485A), Offset(c.x - bw * .98f, body + s * .3f), Size(bw * 1.96f, s * .07f))
            drawRoundRect(Color.White.copy(alpha = .55f), Offset(c.x - bw * .7f, body), Size(bw * .22f, (foot - body) * .8f), CornerRadius(bw * .11f))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFE6B57A), Color(0xFF9A6A3A)), top - s * .02f, top + s * .14f), Offset(c.x - bw * .42f, top - s * .03f), Size(bw * .84f, s * .16f), CornerRadius(s * .03f))
            drawPath(p, g.dim(.5f), style = Stroke(s * .02f))
        }
        TargetRange.CAN -> {
            val (body, band) = RangeCans[variant]; val cw = hw * s; val ch = hh * s; val top = c.y - ch; val foot = c.y + ch
            drawOval(Color.Black.copy(alpha = .25f), Offset(c.x - cw * 1.15f, foot - s * .06f), Size(cw * 2.3f, s * .14f))
            drawRect(Brush.horizontalGradient(listOf(body.warm(.3f), body, body.dim(.4f)), c.x - cw, c.x + cw), Offset(c.x - cw, top + s * .05f), Size(cw * 2, ch * 2 - s * .1f))
            drawRect(band, Offset(c.x - cw, c.y - ch * .25f), Size(cw * 2, ch * .5f)); drawRangeStar(c, ch * .2f, body)
            drawOval(Brush.horizontalGradient(listOf(Color(0xFFF2F4F8), Color(0xFF9AA0AE)), c.x - cw, c.x + cw), Offset(c.x - cw, top - s * .02f), Size(cw * 2, s * .16f)); drawOval(Color(0xFF7A808E), Offset(c.x - cw * .8f, top + s * .015f), Size(cw * 1.6f, s * .09f), style = Stroke(s * .015f))
            drawRect(Brush.horizontalGradient(listOf(Color(0xFFD8DCE4), Color(0xFF8A90A0)), c.x - cw, c.x + cw), Offset(c.x - cw, foot - s * .08f), Size(cw * 2, s * .08f))
            drawRect(Color.White.copy(alpha = .4f), Offset(c.x - cw * .62f, top + s * .08f), Size(cw * .18f, ch * 1.7f))
        }
        TargetRange.BALLOON -> {
            val col = RangeBalloons[variant]; val rx = hw * s; val ry = hh * s
            val str = Path().apply { moveTo(c.x, c.y + ry + s * .06f); cubicTo(c.x + s * .15f, c.y + ry + s * .35f, c.x - s * .15f, c.y + ry + s * .6f, c.x + s * .05f, c.y + ry + s * .85f) }
            drawPath(str, Color(0xFFF2F2F2), style = Stroke(s * .02f))
            drawOval(SafeBrush.radialGradient(listOf(col.warm(.55f), col, col.dim(.35f)), c - Offset(rx * .35f, ry * .4f), ry * 1.5f), Offset(c.x - rx, c.y - ry), Size(rx * 2, ry * 2))
            val knot = Path().apply { moveTo(c.x - s * .06f, c.y + ry + s * .07f); lineTo(c.x + s * .06f, c.y + ry + s * .07f); lineTo(c.x, c.y + ry - s * .02f); close() }; drawPath(knot, col.dim(.2f))
            drawOval(Color.White.copy(alpha = .55f), Offset(c.x - rx * .55f, c.y - ry * .7f), Size(rx * .38f, ry * .5f))
        }
        TargetRange.PLATE -> {
            val r = hw * s; drawRect(Color(0xFF6A4A3A), Offset(c.x - s * .05f, c.y + r * .7f), Size(s * .1f, s * .38f)); drawRoundRect(Color(0xFF4A342A), Offset(c.x - s * .2f, c.y + r * .7f + s * .3f), Size(s * .4f, s * .08f), CornerRadius(s * .03f))
            drawCircle(Color.Black.copy(alpha = .25f), r, c + Offset(s * .04f, s * .06f))
            drawCircle(SafeBrush.radialGradient(listOf(Color(0xFFF7A15C), Color(0xFFD9733A), Color(0xFF9A4520)), c - Offset(r * .3f, r * .35f), r * 1.4f), r, c)
            drawCircle(Color(0xFFFFE2B8), r * .7f, c, style = Stroke(s * .05f)); drawCircle(Color(0xFF9A4520).copy(alpha = .5f), r * .45f, c, style = Stroke(s * .03f))
            for (i in 0 until 8) { val a = i * PI.toFloat() / 4; drawCircle(Color(0xFFFFE2B8), s * .03f, c + Offset(cos(a), sin(a)) * r * .86f) }
            drawArc(Color.White.copy(alpha = .4f), 200f, 70f, false, c - Offset(r * .8f, r * .8f), Size(r * 1.6f, r * 1.6f), style = Stroke(s * .04f, cap = StrokeCap.Round))
        }
        else -> {
            val r = hw * s; drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFC08A5C), Color(0xFF7A4E2C)), c.x - s * .06f, c.x + s * .06f), Offset(c.x - s * .06f, c.y + r * .5f), Size(s * .12f, s * .58f), CornerRadius(s * .03f))
            drawRangeStar(c + Offset(s * .04f, s * .06f), r * 1.05f, Color.Black.copy(alpha = .28f))
            drawRangeStar(c, r * 1.05f, Color(0xFFB0303F)); drawRangeStar(c, r * .88f, Color(0xFFFFC94A)); drawRangeStar(c - Offset(r * .06f, r * .08f), r * .55f, Color(0xFFFFE89A))
            drawCircle(Color(0xFF8A5A2E), s * .05f, c)
        }
    }
}

private fun DrawScope.drawRangeStar(c: Offset, r: Float, colour: Color) {
    val p = Path(); for (i in 0 until 10) { val a = (-90f + i * 36f) * PI.toFloat() / 180f; val d = if (i % 2 == 0) r else r * .48f; val q = c + Offset(cos(a) * d, sin(a) * d); if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }; p.close(); drawPath(p, colour)
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.guideShelf(y: Float, u: Float) = drawWood(Offset(size.width * .06f, y), Size(size.width * .88f, u * .3f), u * .08f, MatchWood.Maple, 4)

internal val TargetRangeGuide = arcadeGuide(
    GuidePage("Hold to look through", "Press and hold anywhere. The scope zooms in so you can line up your shot.", 3.4f) { t, _ ->
        val u = size.width / 6.5f; val y = size.height * .62f; guideShelf(y, u)
        val zoom = soft(t, .6f, 1.4f) * (1f - soft(t, 2.8f, 3.2f)); val c = Offset(size.width * .5f, y - u * .7f)
        withTransform({ scale(1f + zoom * 1.4f, 1f + zoom * 1.4f, c) }) { drawRangeTarget(TargetRange.BOARD, 0, c, u); drawRangeTarget(TargetRange.CAN, 1, Offset(size.width * .2f, y - u * .37f), u); drawRangeTarget(TargetRange.BOTTLE, 0, Offset(size.width * .8f, y - u * .58f), u) }
        if (zoom > .02f) { val r = size.minDimension * .4f; val m = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addOval(Rect(c, r)) }; drawPath(m, Color(0xFF0E0A18).copy(alpha = .85f * zoom)); drawCircle(Color(0xFF9AA0AE), r, c, style = Stroke(u * .12f), alpha = zoom); drawLine(Color.Black.copy(alpha = zoom), c - Offset(r, 0f), c + Offset(r, 0f), u * .03f); drawLine(Color.Black.copy(alpha = zoom), c - Offset(0f, r), c + Offset(0f, r), u * .03f); drawCircle(Color(0xFFFF4458).copy(alpha = zoom), u * .05f, c) }
        drawFinger(Offset(size.width * .5f, size.height * .86f), u * .8f, 1f - soft(t, 3f, 3.3f), pressed = t in .4f..2.9f)
    },
    GuidePage("Let go to shoot", "A cork flies where the cross is. Bottles shatter, balloons pop, cans tumble.", 3.2f) { t, _ ->
        val u = size.width / 6.5f; val y = size.height * .66f; guideShelf(y, u); val b = Offset(size.width * .5f, y - u * .58f)
        val fly = soft(t, .8f, 1.25f); val gone = t > 1.25f
        if (!gone) drawRangeTarget(TargetRange.BOTTLE, 2, b, u) else { val k = soft(t, 1.25f, 2.2f); val r = Random(3); repeat(14) { val a = r.nextFloat() * 6.28f; val d = u * (.3f + 1.4f * r.nextFloat()) * k; drawCircle(RangeGlass[2].copy(alpha = 1f - k), u * .07f, b + Offset(cos(a) * d, sin(a) * d + k * k * u)) } }
        if (fly in .01f..0.99f) drawCorkPiece(Offset(size.width * .5f, size.height * .95f) + (b - Offset(size.width * .5f, size.height * .95f)) * fly, u * .14f * (1f - fly * .6f))
        drawRangeTarget(TargetRange.BALLOON, 0, Offset(size.width * .2f, size.height * .3f + sin(t * 2f) * u * .1f), u * .8f); drawRangeTarget(TargetRange.CAN, 3, Offset(size.width * .82f, y - u * .37f), u)
        drawFinger(Offset(size.width * .5f, size.height * .9f), u * .8f, 1f - soft(t, 1.2f, 1.6f), pressed = t < .8f)
    },
    GuidePage("Mind the wind and distance", "Far targets drop a little, and wind pushes the cork. Aim a touch up and into the wind.", 3.6f) { t, _ ->
        val u = size.width / 6.5f; val y = size.height * .55f; guideShelf(y, u); val c = Offset(size.width * .55f, y - u * .7f)
        drawRangeTarget(TargetRange.BOARD, 0, c, u); drawWindFlag(Offset(size.width * .12f, size.height * .12f), u, 4f, t, Color(0xFFFFCF5A))
        val aim = c + Offset(-u * .55f, -u * .3f); val k = soft(t, 1f, 1.8f)
        drawCircle(Color(0xFFFFE07A).copy(alpha = .5f), u * .16f, aim); drawCircle(Color.White, u * .05f, aim)
        val start = Offset(size.width * .5f, size.height * .97f)
        if (k > 0f) { val p = Path().apply { moveTo(start.x, start.y); quadraticTo(aim.x - u * .2f, aim.y, c.x, c.y) }; drawPath(p, Color.White.copy(alpha = .6f * (1f - soft(t, 2.8f, 3.4f))), style = Stroke(u * .03f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(u * .1f, u * .08f)))) }
        if (t > 1.8f) drawCircle(Color(0xFFFFE07A), u * .1f * (1f + soft(t, 1.8f, 2.2f)), c, alpha = 1f - soft(t, 2.6f, 3.4f))
    },
    GuidePage("Lead the movers", "Some lanes slide. Aim a little ahead, so target and cork meet.", 3.4f) { t, _ ->
        val u = size.width / 6.5f; val y = size.height * .6f; guideShelf(y, u)
        val x = size.width * (.15f + .7f * ((t / 3.4f) % 1f)); val gone = t > 1.9f
        if (!gone) drawRangeTarget(TargetRange.STAR, 1, Offset(x, y - u * .8f), u) else { val k = soft(t, 1.9f, 2.4f); scale(1f, 1f - k, Offset(size.width * .65f, y)) { drawRangeTarget(TargetRange.STAR, 1, Offset(size.width * .65f, y - u * .8f), u) } }
        val aim = Offset(size.width * .65f, y - u * .8f); if (t < 1.9f) { drawCircle(Color.Black.copy(alpha = .6f), u * .35f, aim, style = Stroke(u * .03f)); drawCircle(Color(0xFFFF4458), u * .05f, aim) }
        if (t in 1.5f..1.9f) drawCorkPiece(Offset(size.width * .5f, size.height) + (aim - Offset(size.width * .5f, size.height)) * soft(t, 1.5f, 1.9f), u * .12f)
    }
)

internal val TargetRangeCover: DrawScope.(TextMeasurer) -> Unit = {
    val s = minOf(size.width, size.height) * .86f; val c = Offset(size.width / 2, size.height / 2); val u = s / 4.2f
    drawRangeTarget(TargetRange.BALLOON, 0, c + Offset(-u * 1.35f, -u * 1.1f), u * .9f); drawRangeTarget(TargetRange.BALLOON, 2, c + Offset(u * 1.45f, -u * 1.25f), u * .8f)
    drawRangeTarget(TargetRange.BOTTLE, 0, c + Offset(-u * 1.45f, u * .75f), u * 1f); drawRangeTarget(TargetRange.CAN, 0, c + Offset(u * 1.45f, u * .95f), u * 1f)
    drawRangeTarget(TargetRange.BOARD, 0, c, u * 1.5f)
    val r = s * .36f; drawCircle(Brush.sweepGradient(listOf(Color(0xFF6B6F7E), Color(0xFFE9ECF4), Color(0xFF4A4E5C), Color(0xFF2E3140), Color(0xFF6B6F7E)), c), r, c, style = Stroke(s * .05f))
    drawLine(Color(0xFF1E1426), c - Offset(r, 0f), c - Offset(r * .25f, 0f), s * .012f); drawLine(Color(0xFF1E1426), c + Offset(r * .25f, 0f), c + Offset(r, 0f), s * .012f)
    drawLine(Color(0xFF1E1426), c - Offset(0f, r), c - Offset(0f, r * .25f), s * .012f); drawLine(Color(0xFF1E1426), c + Offset(0f, r * .25f), c + Offset(0f, r), s * .012f)
    drawCircle(Color(0xFFFF4458), s * .018f, c)
}
