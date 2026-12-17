package com.topgames.ui.games

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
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
private val SnookerRed = Color(0xFFC8102E)
internal val SnookerColours = listOf(Color(0xFFFBF7EA), SnookerRed, Color(0xFFF7C928), Color(0xFF14824A), Color(0xFF6B3A1E), Color(0xFF1E54C9), Color(0xFFF07AA6), Color(0xFF15131A))
internal fun snookerColour(b: Int) = if (b == 0) SnookerColours[0] else if (b <= 15) SnookerColours[1] else SnookerColours[b - 14]
private val SnookerYou = Color(0xFF2F8FE8); private val SnookerRival = Color(0xFFE5533D)

/** Where the table lies on the screen: upright on a phone, on its side when there is width. */
private class SnookerLayout(size: Size, density: Float) {
    val lying = size.width > size.height * 1.15f
    val bar = 58f * density; private val rim = .105f; private val roomW = size.width - bar - 10f * density; private val roomH = size.height
    val u = if (lying) min(roomW / (Snooker.L + rim * 2), roomH / (Snooker.W + rim * 2)) else min(roomW / (Snooker.W + rim * 2), roomH / (Snooker.L + rim * 2))
    private val tw = u * ((if (lying) Snooker.L else Snooker.W) + rim * 2); private val th = u * ((if (lying) Snooker.W else Snooker.L) + rim * 2)
    val corner = Offset((size.width - bar - 10f * density - tw) / 2, (size.height - th) / 2); val table = Size(tw, th)
    val o = corner + Offset(rim * u, rim * u); val edge = rim * u
    fun at(x: Float, y: Float) = if (lying) Offset(o.x + (Snooker.L - y) * u, o.y + x * u) else Offset(o.x + x * u, o.y + y * u)
    fun back(p: Offset): Offset { val q = (p - o) / u; return if (lying) Offset(q.y, Snooker.L - q.x) else q }
    fun way(dx: Float, dy: Float) = if (lying) Offset(-dy, dx) else Offset(dx, dy)
    val barX = corner.x + tw + 10f * density + bar / 2; val spinAt = Offset(barX, corner.y + bar * .52f); val spinR = bar * .40f
    val pullTop = corner.y + bar * 1.16f; val pullEnd = corner.y + th - 4f * density; val pullLong = pullEnd - pullTop
}

private class SnookerScene(s: SnookerState) {
    var table = Snooker.table(s); val sunk = HashMap<Int, Float>(); val sunkAt = HashMap<Int, Pair<Float, Float>>(); var since = 0f
    fun reset(s: SnookerState) { val old = table.discs; table = Snooker.table(s); for (i in 0..21) { val a = old[i]; val b = table.discs[i]; b.qw = a.qw; b.qx = a.qx; b.qy = a.qy; b.qz = a.qz }; sunk.clear(); sunkAt.clear() }
}

@Composable
internal fun SnookerGame(game: VaultGame, state: TopGamesUiState, store: TopGamesStore) {
    val endless = !state.dailyModeActive && game.id in state.config.endlessGames
    key(endless) { SnookerRoom(game, state, store, endless) }
}

@Composable
private fun SnookerRoom(game: VaultGame, state: TopGamesUiState, store: TopGamesStore, endless: Boolean) {
    val session = state.gameSessionKey; val level = remember(session) { store.statsFor(game).currentLevel.coerceAtLeast(1) }
    val saved = rememberSavedGame<DuoSave<SnookerState>>(store, game.id, session) { d -> (d.solo == null || d.solo.endless == endless && (endless || d.solo.level == level)) && (d.solo ?: d.duo)?.xs?.size == 22 }
    fun seed() = Random.nextInt(1, 1_000_000)
    var solo by remember(session) { mutableStateOf(saved?.solo ?: Snooker.new(level, if (state.dailyModeActive) currentEpochDay().toInt() else seed(), endless, false)) }
    var duo by remember(session) { mutableStateOf(saved?.duo ?: Snooker.new(1, seed(), true, true)) }
    var two by remember(session) { mutableStateOf(saved?.two ?: false) }
    var finished by remember(session) { mutableStateOf(false) }
    AutoSaveGame(store, game.id, session, inProgress = !finished) { DuoSave(solo, duo, two) }
    key(two) {
        SnookerTable(game, store, if (two) duo else solo, { if (two) duo = it else solo = it }, two, endless, finished, state.dailyModeActive,
            onTwo = { if (it != two) { store.playTap(); two = it } },
            onEnd = { s ->
                val won = s.winner == 0
                if (!two && !endless) {
                    finished = true
                    if (s.challenge) { if (won) store.recordVaultWin(game, 100 + s.brk * 5 + level * 10, "Break of ${s.brk}!", snookerChallengeStars(s)) else store.recordVaultLoss(game, "Break of ${s.brk}", "You needed ${s.target}. The line-up waits for you") }
                    else if (won) store.recordVaultWin(game, 100 + (s.scores[0] - s.scores[1]).coerceAtLeast(0) * 2 + level * 10, "Frame won!", if (s.fouls == 0) 3 else if (s.fouls <= 2) 2 else 1)
                    else store.recordVaultLoss(game, "The computer wins", "${s.scores[0]} to ${s.scores[1]}. Play the frame again")
                } else {
                    val a = s.won + if (won) 1 else 0; val b = s.lost + if (won) 0 else 1
                    val next = Snooker.new(if (two) 1 else level + a, seed(), true, two, first = 1 - (s.turn.coerceIn(0, 1)), from = s.copy(won = a, lost = b))
                    if (!two) store.updateVaultBestScore(game, a * 100 + s.best); if (two) duo = next else solo = next
                }
            })
    }
}

private fun snookerChallengeStars(s: SnookerState): Int { val each = s.brk / s.shots.coerceAtLeast(1).toFloat(); return if (each >= 3.4f) 3 else if (each >= 2.4f) 2 else 1 }

private fun snookerWho(me: Int, two: Boolean, cap: Boolean = true) = if (two) "Player ${me + 1}" else if (me == 0) (if (cap) "You" else "you") else (if (cap) "The computer" else "the computer")

private fun snookerNote(r: SnookerResult, before: SnookerState, two: Boolean): String {
    val other = 1 - before.turn
    return when (r.note) {
        SnookerNote.FOUL, SnookerNote.FREE_BALL -> {
            val why = when { 0 in r.potted -> "The white went down"; r.first < 0 -> "No ball touched"; !before.isOn(r.first) && !before.freeBall -> "Hit the ${Snooker.name(r.first)} first"; else -> "Wrong ball down" }
            if (before.challenge) "$why. Foul" else "$why. ${r.foulPoints} to ${snookerWho(other, two, false)}" + if (r.note == SnookerNote.FREE_BALL) ". Free ball" else ""
        }
        SnookerNote.RESPOT_BLACK -> "Level! The black goes back on"
        else -> ""
    }
}

@Composable
private fun SnookerTable(game: VaultGame, store: TopGamesStore, now: SnookerState, set: (SnookerState) -> Unit, two: Boolean, endless: Boolean, finished: Boolean, daily: Boolean, onTwo: (Boolean) -> Unit, onEnd: (SnookerState) -> Unit) {
    val scope = rememberCoroutineScope(); val haptic = LocalHapticFeedback.current; val ink = rememberTextMeasurer(); val sparks = remember { Sparks() }
    val scene = remember { SnookerScene(now) }; val clock = remember { SportClock(Snooker.DT) }
    var shown by remember { mutableStateOf(now) }; var busy by remember { mutableStateOf(false) }; var rolling by remember { mutableStateOf(false) }
    var angle by remember { mutableStateOf(Snooker.towards(now)) }; var power by remember { mutableStateOf(0f) }; var side by remember { mutableStateOf(0f) }; var follow by remember { mutableStateOf(0f) }
    var spinning by remember { mutableStateOf(false) }; var moving by remember { mutableStateOf(false) }; var looking by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(if (now.challenge && now.shots == 0) "Make ${now.target} in one visit" else if (now.breakOff && now.turn == 0) "Put the white in the D, then pull the bar" else "") }
    var cheer by remember { mutableStateOf<String?>(null) }
    val jab = remember { Animatable(0f) }; val show = remember { Animatable(0f) }
    LaunchedEffect(Unit) { show.animateTo(1f, tween(420)) }
    val latest by rememberUpdatedState(now)

    fun shoot(shot: SnookerShot) {
        if (rolling) return
        busy = true; val before = latest
        scope.launch {
            val pull = power.coerceAtLeast(.15f)
            jab.snapTo(0f); jab.animateTo(1f, tween((110 - 50 * pull).toInt(), easing = FastOutLinearInEasing))
            val done = withContext(Dispatchers.Default) { Snooker.play(before, shot) }
            scene.reset(before); Snooker.strike(scene.table, shot); store.playClip("pool_cue_hit.wav", 1, .30f + .6f * shot.power)
            power = 0f; side = 0f; follow = 0f; scene.since = 0f; note = ""
            val fresh = done.state; set(fresh); rolling = true
            while (rolling) delay(30)
            delay(120)
            shown = fresh; scene.reset(fresh)
            note = snookerNote(done, before, two); if (note.isNotEmpty()) store.playClip("sugar_no.wav", gain = .45f)
            if (done.points > 0) {
                val at = done.potted.firstOrNull { it != 0 }?.let { b -> val h = Snooker.Pockets.minBy { Snooker.far(it.x, it.y, scene.table.discs[b].x, scene.table.discs[b].y) }; h.x to h.y }
                if (at != null) { val lay = lastLayout; if (lay != null) { val p = lay.at(at.first, at.second); sparks.say("+${done.points}", p, Color(0xFFFFE27A)); sparks.burst(p, snookerColour(done.potted.first { it != 0 }), 26.dp.value * 2.2f, 8) } }
                val b = fresh.brk; if (fresh.turn == before.turn && b >= 20 && b / 10 > (b - done.points) / 10) { cheer = "Break of $b!"; store.playClip("crowd_clap.wav", gain = .5f); scope.launch { delay(1100); cheer = null } }
            }
            if (fresh.freeBall && fresh.turn == 0 && !two) note += "  Any ball counts as the ball on"
            angle = Snooker.towards(fresh)
            if (fresh.winner >= 0) {
                val win = fresh.winner == 0 || two
                if (win) { for (i in 0..5) sparks.burst(Offset(200f + i * 90f, 500f), snookerColour(16 + i), 70f, 12); store.playEffect(FoleyEffect.SUGAR_WIN); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                cheer = when { fresh.challenge -> if (fresh.winner == 0) "Target made!" else "Break of ${fresh.brk}"; two -> "Player ${fresh.winner + 1} wins!"; fresh.winner == 0 -> "Frame won!"; else -> "The computer wins" }
                delay(if (endless || two) 1700 else 650); onEnd(fresh)
                if (endless || two) { cheer = null; delay(60); shown = latest; scene.reset(latest); angle = Snooker.towards(latest); show.snapTo(0f); store.playClip("pool_rack.wav"); show.animateTo(1f, tween(420)); note = "" } else return@launch
            }
            busy = false
        }
    }
    LaunchedEffect(Unit) { if (now.winner >= 0) { busy = true; delay(400); onEnd(now); if (endless || two) { shown = latest; scene.reset(latest); busy = false } } }

    // The computer looks at the table, turns the cue and plays.
    LaunchedEffect(shown, busy, finished) {
        if (two || busy || finished || shown.turn != 1 || shown.winner >= 0 || shown.challenge) return@LaunchedEffect
        val s = latest; val idea = withContext(Dispatchers.Default) { Snooker.think(s) }
        delay(380)
        if (s.inHand) { val w = scene.table.discs[0]; val x0 = w.x; val y0 = w.y; val go = Animatable(0f); store.playClip("wood_piece_lift.wav", gain = .45f); go.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) { w.put(x0 + (idea.x - x0) * value, y0 + (idea.y - y0) * value); clock.frame++ }; val at = Snooker.place(s, idea.x, idea.y); set(at); shown = at.copy(); scene.reset(at) }
        val from = angle; var by = (idea.shot.angle - from).mod(2 * PIf); if (by > PIf) by -= 2 * PIf
        val turn = Animatable(0f); turn.animateTo(1f, tween((380 + 260 * abs(by)).toInt().coerceAtMost(950), easing = FastOutSlowInEasing)) { angle = from + by * value }
        delay(160); turn.snapTo(0f); turn.animateTo(1f, tween(430, easing = FastOutSlowInEasing)) { power = idea.shot.power * value }
        delay(90); shoot(idea.shot.copy(angle = angle))
    }

    SportLoop(clock, rolling || scene.sunk.isNotEmpty()) { dt ->
        if (rolling) {
            scene.table.step(dt) { what, p, _, v ->
                val loud = (v / 3.4f).coerceIn(0f, 1f)
                when (what) {
                    Touch.DISC -> if (v > .03f) { store.playClip("pool_ball_clack_hard.wav", if (loud > .5f) 1 else 2, .10f + .8f * loud); if (v > 2.6f) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    Touch.WALL -> if (v > .10f) store.playClip("pool_cushion_thud.wav", -1, .10f + .55f * loud)
                    Touch.POCKET -> { val i = scene.table.discs.indexOf(p); val h = Snooker.Pockets.minBy { Snooker.far(it.x, it.y, p.x, p.y) }; scene.sunk[i] = 0f; scene.sunkAt[i] = h.x to h.y; store.playClip("pool_pocket_drop.wav", -1, .45f + .5f * loud); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                }
            }
            scene.since += dt; val most = scene.table.discs.maxOf { if (it.live) it.speed else 0f }; clock.pace = if (scene.since > 2.5f && most < .45f) 2.4f else 1.1f
            if (scene.table.still && scene.sunk.values.all { it > .35f }) rolling = false
        }
        for (i in scene.sunk.keys.toList()) scene.sunk[i] = scene.sunk.getValue(i) + dt; if (!rolling) scene.sunk.keys.removeAll { scene.sunk.getValue(it) > .5f }
    }

    val free by rememberUpdatedState(!busy && !finished && shown.winner < 0 && (two || shown.turn == 0))
    SportTable(
        top = { m, _ ->
            val s = shown; val names = if (two) "Player 1" to "Player 2" else "You" to "Computer"
            if (s.challenge) GoalCard(m, "Level ${s.level}  ·  Line-up", "Break ${s.brk} of ${s.target}", progress = s.brk / s.target.toFloat(), middle = { SnookerOnLine(s, true) })
            else DuoCard(m, (if (two) "Two players  ·  ${s.won} to ${s.lost}" else if (endless) "Endless  ·  ${s.won} to ${s.lost}" else "Level ${s.level}  ·  ${s.reds} reds") + "  ·  ${s.remaining} left",
                Side(names.first, "${s.scores[0]}", s.turn == 0 && s.winner < 0, SnookerYou) { SnookerOnLine(s, s.turn == 0) },
                Side(names.second, "${s.scores[1]}", s.turn == 1 && s.winner < 0, SnookerRival) { SnookerOnLine(s, s.turn == 1) })
        },
        tools = { m, wide ->
            val pills: @Composable () -> Unit = { B5ModePills(listOf(if (now.challenge) "Line-up" else "Computer", "Two players"), if (two) 1 else 0) { if (!rolling) onTwo(it == 1) } }
            val more: (@Composable (Modifier) -> Unit)? = if (daily || two) null else { mm -> EndlessTool(mm, store, game.id, endless, !finished && !rolling) }
            if (wide) Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) { pills(); more?.invoke(Modifier.fillMaxWidth()) }
            else Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { pills() }; more?.invoke(Modifier.width(92.dp)) }
        },
        slim = .40f, broad = 2.2f
    ) { _ ->
        Box(Modifier.fillMaxSize().clipToBounds()) {
            Spacer(Modifier.fillMaxSize().drawWithCache { val lay = SnookerLayout(size, density); val pic = bakeSnookerTable(lay, size, density); lastTable = pic; onDrawBehind { drawImage(pic) } })
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = "Snooker table. ${if (shown.turn == 0) "Your turn" else "The other player's turn"}. ${shown.scores[0]} to ${shown.scores[1]}. Ball on: ${if (shown.onColour) "a colour" else if (shown.redsLeft > 0) "a red" else Snooker.name(shown.colourOn ?: 21)}" }.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume(); if (!free) return@awaitEachGesture
                    val lay = SnookerLayout(Size(size.width.toFloat(), size.height.toFloat()), density); val p = down.position; val w = scene.table.discs[0]; val white = lay.at(w.x, w.y)
                    val inD = lay.back(p).let { Snooker.inD(it.x, it.y) || hypot(it.x - Snooker.W / 2, it.y - Snooker.BAULK) < Snooker.DR * 1.15f && it.y > Snooker.BAULK - .05f }
                    val mode = when { (p - lay.spinAt).getDistance() < lay.spinR * 1.35f -> 1; p.x > lay.barX - lay.bar * .62f && p.y > lay.pullTop - lay.bar * .2f -> 2; latest.inHand && ((p - white).getDistance() < maxOf(lay.u * Snooker.R * 4f, 26.dp.toPx()) || inD) -> 3; else -> 0 }
                    val aimTrail = ArrayDeque<Pair<Long, Float>>(); var last = p; val start = angle; var turned = 0f; var moved = false; val s0 = side; val f0 = follow
                    if (mode == 1) spinning = true; if (mode == 0 || mode == 2) looking = true
                    if (mode == 3) { moving = true; store.playClip("wood_piece_lift.wav", gain = .45f); val b = lay.back(p); val s = Snooker.place(latest, b.x, b.y); if (s !== latest) { set(s); w.put(s.xs[0], s.ys[0]); clock.frame++ } }
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; ch.consume(); val q = ch.position; if ((q - p).getDistance() > 5.dp.toPx()) moved = true
                        when (mode) {
                            1 -> { val r = min(size.width, size.height) * .30f; var a = s0 + (q.x - p.x) / r; var b = f0 - (q.y - p.y) / r; val l = hypot(a, b); if (l > 1f) { a /= l; b /= l }; side = a; follow = b }
                            2 -> power = ((q.y - p.y) / (lay.pullLong * .62f)).coerceIn(0f, 1f)
                            3 -> { val b = lay.back(q); val s = Snooker.place(latest, b.x, b.y); if (s !== latest) { set(s); w.put(s.xs[0], s.ys[0]); note = ""; clock.frame++ } }
                            else -> if (moved && ch.pressed) { val a = atan2(last.y - white.y, last.x - white.x); val b = atan2(q.y - white.y, q.x - white.x); var d = b - a; if (d > PIf) d -= 2 * PIf; if (d < -PIf) d += 2 * PIf; if ((q - white).getDistance() > lay.u * Snooker.R * 2) turned += d * (if ((q - white).getDistance() > lay.u * .5f) .55f else 1f); angle = start + turned }
                        }
                        if (mode == 0) { if (ch.pressed) { aimTrail.addLast(ch.uptimeMillis to angle); if (aimTrail.size > 16) aimTrail.removeFirst() } else if (moved) aimTrail.lastOrNull { it.first <= ch.uptimeMillis - 150 }?.let { angle = it.second } }
                        last = q; if (!ch.pressed) break
                    }
                    if (mode == 0 && !moved) { val b = lay.back(p); val near = (1..21).filter { latest.up(it) }.minByOrNull { hypot(latest.xs[it] - b.x, latest.ys[it] - b.y) }?.takeIf { hypot(latest.xs[it] - b.x, latest.ys[it] - b.y) < Snooker.R * 2.6f }; val tx = near?.let { latest.xs[it] } ?: b.x; val ty = near?.let { latest.ys[it] } ?: b.y; angle = atan2(ty - w.y, tx - w.x); store.playTap() }
                    looking = false
                    if (mode == 2) { if (power > .04f) shoot(SnookerShot(angle, power, side, follow)) else power = 0f }
                    spinning = false; if (moving) { moving = false; store.playClip("wood_piece_place_heavy.wav", gain = .3f); angle = Snooker.towards(latest) }
                }
            }) {
                clock.frame; val lay = SnookerLayout(size, density); lastLayout = lay; drawSnookerBalls(lay, scene, clock.blend, show.value, rolling)
                val mineNow = shown.winner < 0 && !rolling && show.value >= 1f
                if (mineNow) drawSnookerAim(lay, scene, shown, angle, power, jab.value, jab.isRunning, moving, two || shown.turn == 0)
                if (mineNow && looking && !moving && (two || shown.turn == 0)) drawSnookerLoupe(lay, scene, shown, angle, clock.blend)
                if (latest.inHand && free && mineNow) { val c = lay.at(scene.table.discs[0].x, scene.table.discs[0].y); val r = lay.u * Snooker.R * 2.4f; drawCircle(Color.White.copy(alpha = .9f), r, c, style = Stroke(1.8.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * .5f, r * .35f)))) }
                drawSnookerBar(lay, if (rolling) 0f else power, free, side, follow)
                if (spinning) drawSnookerSpin(lay, side, follow)
            }
            SparkLayer(sparks, Modifier.fillMaxSize()); Cheer(cheer); if (cheer == null) NotePill(note, androidx.compose.ui.BiasAlignment(-.35f, .80f))
        }
    }
}

private var lastLayout: SnookerLayout? = null
private var lastTable: ImageBitmap? = null

/** While you aim, a round glass in the far corner shows the white's path into the ball on, three times larger. */
private fun DrawScope.drawSnookerLoupe(lay: SnookerLayout, scene: SnookerScene, s: SnookerState, angle: Float, blend: Float) {
    val w = scene.table.discs[0]; val m = scene.table.look(w, cos(angle), sin(angle)) ?: return; val g = lay.at(m.x, m.y)
    val pic = lastTable ?: return; val one = lay.at(0f, 0f); val two = lay.at(Snooker.W, Snooker.L); val left = min(one.x, two.x); val right = max(one.x, two.x); val top = min(one.y, two.y); val bottom = max(one.y, two.y)
    val rad = min(right - left, bottom - top) * .19f; val k = 3.2f; val pad = rad * 1.18f
    val spots = listOf(Offset(left + pad, top + pad), Offset(right - pad, top + pad), Offset(left + pad, bottom - pad), Offset(right - pad, bottom - pad), Offset(left + pad, (top + bottom) / 2), Offset(right - pad, (top + bottom) / 2))
    val c = lay.at(w.x, w.y)
    fun line(p: Offset): Float { val d = g - c; val l2 = (d.x * d.x + d.y * d.y).coerceAtLeast(1f); val u = (((p.x - c.x) * d.x + (p.y - c.y) * d.y) / l2).coerceIn(-.6f, 1f); return (p - (c + d * u)).getDistance() }
    val at = spots.maxByOrNull { minOf((it - g).getDistance(), (it - c).getDistance() * 1.2f, line(it) * 1.1f) } ?: return
    drawCircle(Color.Black.copy(alpha = .35f), rad * 1.08f, at + Offset(0f, rad * .06f))
    val ring = Path().apply { addOval(androidx.compose.ui.geometry.Rect(at, rad)) }
    clipPath(ring) {
        withTransform({ translate(at.x, at.y); scale(k, k, Offset.Zero); translate(-g.x, -g.y) }) {
            drawImage(pic); drawSnookerBalls(lay, scene, blend, 1f, false); drawSnookerAim(lay, scene, s, angle, 0f, 0f, false, false, true)
        }
    }
    drawCircle(Color(0xFFF7E3B5), rad, at, style = Stroke(rad * .07f)); drawCircle(Color(0xFF6B4A2A), rad * 1.035f, at, style = Stroke(rad * .025f))
    drawArc(Color.White.copy(alpha = .35f), 200f, 70f, false, at - Offset(rad * .82f, rad * .82f), Size(rad * 1.64f, rad * 1.64f), style = Stroke(rad * .06f, cap = StrokeCap.Round))
}

/** The ball on and the break, under the name of the one at the table. */
@Composable
private fun SnookerOnLine(s: SnookerState, mine: Boolean) = Row(Modifier.fillMaxWidth().height(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    if (!mine || s.winner >= 0) { Text(if (s.best > 0 && !s.challenge) "Best break ${s.best}" else " ", color = Look.InkSoft, fontSize = 13.sp, lineHeight = 15.sp, maxLines = 1); return@Row }
    val balls = if (s.freeBall) listOf(SnookerColours[1], SnookerColours[2], SnookerColours[5]) else if (s.onColour) SnookerColours.drop(2) else if (s.redsLeft > 0) listOf(SnookerRed) else listOf(snookerColour(s.colourOn ?: 21))
    Canvas(Modifier.width((balls.size * 13 + 2).dp).fillMaxHeight()) { val r = size.height * .36f; balls.forEachIndexed { i, c -> val o = Offset(r + 1.dp.toPx() + i * 13.dp.toPx(), size.height / 2); drawCircle(Color.Black.copy(alpha = .22f), r, o + Offset(r * .15f, r * .25f)); drawSportBall(o, r, c) } }
    Text(if (s.freeBall) "Free ball" else "Break ${s.brk}", color = Look.InkSoft, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
}

// ==================== DRAWING ====================

/** The whole table, painted once: mahogany, leather pockets, cushions, and the cloth lit by the long lamp above. */
private fun bakeSnookerTable(lay: SnookerLayout, size: Size, density: Float): ImageBitmap = bake(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)) {
    val u = lay.u; val c = lay.corner; val t = lay.table; val rad = CornerRadius(u * .06f); val rng = Random(11); val e = lay.edge
    for (i in 7 downTo 1) drawRoundRect(Color.Black.copy(alpha = .05f), c + Offset(-i * 1.1f * density, i * 1.3f * density), Size(t.width + i * 2.2f * density, t.height + i * .7f * density), CornerRadius(u * .06f + i * density))
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF6E2E16), Color(0xFF4A1A0B), Color(0xFF2A0D05)), c, c + Offset(t.width, t.height)), c, t, rad)
    // Grain runs along each rail, with a darker band of polish near the cloth.
    fun grain(at: Offset, s: Size, along: Boolean) = repeat(26) { val k = rng.nextFloat(); val col = if (it % 3 == 0) Color(0xFFE09A62) else Color(0xFF1A0603); if (along) drawLine(col.copy(alpha = .09f), Offset(at.x, at.y + s.height * k), Offset(at.x + s.width, at.y + s.height * (k + .06f * (rng.nextFloat() - .5f))), 1.1f * density) else drawLine(col.copy(alpha = .09f), Offset(at.x + s.width * k, at.y), Offset(at.x + s.width * (k + .06f * (rng.nextFloat() - .5f)), at.y + s.height), 1.1f * density) }
    grain(c, Size(t.width, e), true); grain(c + Offset(0f, t.height - e), Size(t.width, e), true); grain(c + Offset(0f, e), Size(e, t.height - 2 * e), false); grain(c + Offset(t.width - e, e), Size(e, t.height - 2 * e), false)
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFC28E).copy(alpha = .55f), Color(0xFF2A0D05).copy(alpha = .5f)), c.y, c.y + t.height), c + Offset(density, density), Size(t.width - 2 * density, t.height - 2 * density), rad, style = Stroke(1.4f * density))
    drawRoundRect(Color.Black.copy(alpha = .28f), c + Offset(e * .55f, e * .55f), Size(t.width - e * 1.1f, t.height - e * 1.1f), CornerRadius(u * .03f), style = Stroke(e * .10f))
    // Cloth reaches under the cushions; the lamp lights the middle and leaves the ends a shade darker.
    val d = Snooker.DEEP * u; val a = lay.o - Offset(d, d); val bed = Size(t.width - 2 * e + 2 * d, t.height - 2 * e + 2 * d)
    drawRect(Color(0xFF1A0804), a - Offset(u * .006f, u * .006f), Size(bed.width + u * .012f, bed.height + u * .012f))
    drawRect(Color(0xFF1E7A33), a, bed)
    drawRect(com.topgames.ui.SafeBrush.radialGradient(0f to Color(0xFF3AAE52), .5f to Color(0xFF26923F), 1f to Color(0xFF15632A), center = a + Offset(bed.width / 2, bed.height / 2), radius = maxOf(bed.width, bed.height) * .58f), a, bed)
    val long = bed.height > bed.width
    for (k in 0..2) { val f = .18f + k * .32f; val g = if (long) Offset(a.x + bed.width / 2, a.y + bed.height * f) else Offset(a.x + bed.width * f, a.y + bed.height / 2); drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFFD9FFB0).copy(alpha = .10f), Color.Transparent), g, minOf(bed.width, bed.height) * .7f), a, bed) }
    repeat(3600) { val p = a + Offset(rng.nextFloat() * bed.width, rng.nextFloat() * bed.height); val n = if (long) Offset(0f, 2.4f * density) else Offset(-2.4f * density, 0f); drawLine((if (it % 2 == 0) Color.White else Color.Black).copy(alpha = .03f), p, p + n * rng.nextFloat(), density * .8f) }
    // Baulk line, the D and the six spots, in thin chalk.
    val chalk = Color.White.copy(alpha = .55f); val thin = 1.0f * density
    drawLine(chalk, lay.at(0f, Snooker.BAULK), lay.at(Snooker.W, Snooker.BAULK), thin)
    val dc = lay.at(Snooker.W / 2, Snooker.BAULK); val dr = Snooker.DR * u; val start = if (lay.lying) -90f else 0f
    drawArc(chalk, start, 180f, false, dc - Offset(dr, dr), Size(dr * 2, dr * 2), style = Stroke(thin))
    for ((x, y) in Snooker.Spots) drawCircle(Color.White.copy(alpha = .6f), u * .006f, lay.at(x, y))
    // Cushions: shadow on the cloth, the rubber, and its lit nose.
    for (q in Snooker.Cushions) {
        fun path(dx: Float, dy: Float) = Path().apply { q.forEachIndexed { i, (x, y) -> val p = lay.at(x, y) + Offset(dx, dy); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
        drawPath(path(u * .008f, u * .012f), Color.Black.copy(alpha = .24f))
        val p0 = lay.at(q[0].first, q[0].second); val p1 = lay.at(q[1].first, q[1].second); val mid = lay.at((q[2].first + q[3].first) / 2, (q[2].second + q[3].second) / 2); val far = (p0 + p1) / 2f
        val run = p1 - p0; val along = run / run.getDistance().coerceAtLeast(1f); val v = mid - far; val straight = v - along * (v.x * along.x + v.y * along.y)
        drawPath(path(0f, 0f), Brush.linearGradient(listOf(Color(0xFF2E9A47), Color(0xFF145A26)), far, far + straight)); drawLine(Color(0xFF9BE59F).copy(alpha = .55f), p0, p1, 1.3f * density, StrokeCap.Round)
    }
    // Pockets: a black leather drop with a rounded iron plate round the mouth.
    for ((i, p) in Snooker.Pockets.withIndex()) {
        val m = lay.at(p.x, p.y); val r = u * (if (i == 2 || i == 3) .052f else .060f)
        drawCircle(Brush.linearGradient(listOf(Color(0xFFDCD5C8), Color(0xFF6E665B), Color(0xFFB8AF9F)), m - Offset(r, r), m + Offset(r, r)), r * 1.34f, m)
        drawCircle(Color(0xFF15100D), r * 1.16f, m)
        drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.Black, .70f to Color(0xFF0A0706), 1f to Color(0xFF2F241E), center = m + Offset(r * .12f, r * .16f), radius = r * 1.1f), r * 1.05f, m)
    }
}

private fun Disc.spun(x: Float, y: Float, z: Float): V3 {
    val tx = 2 * (qy * z - qz * y); val ty = 2 * (qz * x - qx * z); val tz = 2 * (qx * y - qy * x)
    return V3(x + qw * tx + qy * tz - qz * ty, y + qw * ty + qz * tx - qx * tz, z + qw * tz + qx * ty - qy * tx)
}

/** A snooker ball from above. The white carries six small red spots so its roll and spin show. */
internal fun DrawScope.drawSnookerBall(c: Offset, r: Float, b: Int, d: Disc?, way: (Float, Float) -> Offset = { x, y -> Offset(x, y) }) {
    val col = snookerColour(b); drawCircle(col, r, c)
    if (b == 0 && d != null) for (s in listOf(V3(1f, 0f, 0f), V3(-1f, 0f, 0f), V3(0f, 1f, 0f), V3(0f, -1f, 0f), V3(0f, 0f, 1f), V3(0f, 0f, -1f))) { val p = d.spun(s.x, s.y, s.z); if (p.z > .1f) { val w = way(p.x, p.y); val o = c + w * (r * .9f); drawCircle(Color(0xFFD23A45), r * .14f * p.z.coerceIn(.4f, 1f), o) } }
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White.copy(alpha = .40f), .38f to Color.Transparent, .78f to Color.Black.copy(alpha = .14f), 1f to Color.Black.copy(alpha = .52f), center = c - Offset(r * .34f, r * .40f), radius = r * 1.5f), r, c)
    drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.White.copy(alpha = .95f), Color.White.copy(alpha = 0f)), c - Offset(r * .36f, r * .44f), r * .32f), c - Offset(r * .68f, r * .72f), Size(r * .64f, r * .52f))
}

private fun DrawScope.drawSnookerBalls(lay: SnookerLayout, scene: SnookerScene, blend: Float, show: Float, rolling: Boolean) {
    val r = lay.u * Snooker.R; val discs = scene.table.discs
    fun spot(d: Disc) = if (rolling) lay.at(d.px + (d.x - d.px) * blend, d.py + (d.y - d.py) * blend) else lay.at(d.x, d.y)
    for (i in 0..21) { val d = discs[i]; if (!d.live) continue; val c = spot(d); drawOval(com.topgames.ui.SafeBrush.radialGradient(listOf(Color.Black.copy(alpha = .50f), Color.Transparent), c + Offset(r * .35f, r * .55f), r * 1.4f), c + Offset(r * (.35f - 1.4f), r * (.55f - 1.25f)), Size(r * 2.8f, r * 2.5f), alpha = show) }
    for ((i, t) in scene.sunk) { if (t > .34f) continue; val d = discs[i]; val (hx, hy) = scene.sunkAt.getValue(i); val k = t / .34f; val c = lay.at(d.x + (hx - d.x) * k.coerceAtMost(1f), d.y + (hy - d.y) * k.coerceAtMost(1f)); val rr = r * (1f - .35f * k); drawSnookerBall(c, rr, i, d, lay::way); drawCircle(Color.Black.copy(alpha = (k * 1.1f).coerceIn(0f, 1f)), rr * 1.02f, c) }
    for (i in 0..21) { val d = discs[i]; if (!d.live) continue; val c = spot(d); val k = ((show * 1.5f) - (21 - i) * .025f).coerceIn(0f, 1f); if (k <= 0f) continue; val rr = r * (1f + .5f * (1f - k)); drawSnookerBall(c - Offset(0f, (1f - k) * r * 3f), rr, i, d, lay::way) }
}

private fun DrawScope.drawSnookerAim(lay: SnookerLayout, scene: SnookerScene, s: SnookerState, angle: Float, power: Float, jab: Float, jabbing: Boolean, moving: Boolean, mine: Boolean) {
    val w = scene.table.discs[0]; if (!w.live) return
    val c = lay.at(w.x, w.y); val dir = lay.way(cos(angle), sin(angle)); val r = lay.u * Snooker.R; val thin = 1.5.dp.toPx()
    val one = lay.at(0f, 0f); val two = lay.at(Snooker.W, Snooker.L)
    if (mine && !moving) clipRect(min(one.x, two.x), min(one.y, two.y), max(one.x, two.x), max(one.y, two.y)) { scene.table.look(w, cos(angle), sin(angle))?.let { m ->
        val g = lay.at(m.x, m.y); val from = c + dir * (r * 1.2f); if ((g - c).getDistance() > r * 2) drawLine(Color.White.copy(alpha = .85f), from, g - dir * r, thin, StrokeCap.Round)
        drawCircle(Color.White.copy(alpha = .16f), r, g); drawCircle(Color.White.copy(alpha = .95f), r, g, style = Stroke(thin))
        val b = m.disc; if (b != null) {
            val i = scene.table.discs.indexOf(b); val fine = s.isOn(i) || s.freeBall
            val full = -(m.nx * cos(angle) + m.ny * sin(angle)); val n = lay.way(-m.nx, -m.ny); val bc = lay.at(b.x, b.y)
            if (fine) { drawLine(Color(0xFFFFE27A), bc + n * (r * 1.15f), bc + n * (r * (1.5f + 12f * full)), thin * 1.3f, StrokeCap.Round); val tx = cos(angle) + m.nx * full; val ty = sin(angle) + m.ny * full; val l = hypot(tx, ty); if (l > .06f) { val q = lay.way(tx / l, ty / l); drawLine(Color.White.copy(alpha = .55f), g + q * r, g + q * (r * (1f + 7f * l)), thin, StrokeCap.Round) } }
            else { drawCircle(Color(0xFFE23B4E), r * .75f, g, style = Stroke(thin * 1.4f)); drawLine(Color(0xFFE23B4E), g - Offset(r * .5f, r * .5f), g + Offset(r * .5f, r * .5f), thin * 1.4f) }
        } else { val v = cos(angle) * m.nx + sin(angle) * m.ny; val q = lay.way(cos(angle) - 2 * v * m.nx, sin(angle) - 2 * v * m.ny); drawLine(Color.White.copy(alpha = .40f), g + q * r, g + q * (r * 7f), thin, StrokeCap.Round) }
    } }
    if (moving) return
    // An ash cue with an ebony butt and a brass ferrule, pulled back with the bar.
    val back = r * (1.5f + 9f * power) * (if (jabbing) 1f - jab else 1f) + r * .4f; val tip = c - dir * (r + back); val long = lay.u * 1.45f; val butt = tip - dir * long; val sd = Offset(-dir.y, dir.x); val w0 = r * .30f; val w1 = r * .62f
    val sh = Offset(r * .7f, r * 1.0f)
    fun taper(a: Float, b: Float, col: List<Color>) { val p = tip - dir * (long * a); val q = tip - dir * (long * b); val wa = w0 + (w1 - w0) * a; val wb = w0 + (w1 - w0) * b; val lit = if (sd.x * -.6f + sd.y * -.8f > 0) sd else -sd; val path = Path().apply { moveTo(p.x + sd.x * wa, p.y + sd.y * wa); lineTo(q.x + sd.x * wb, q.y + sd.y * wb); lineTo(q.x - sd.x * wb, q.y - sd.y * wb); lineTo(p.x - sd.x * wa, p.y - sd.y * wa); close() }; drawPath(path, Brush.linearGradient(col, p + lit * wb, p - lit * wb)) }
    drawLine(Color.Black.copy(alpha = .26f), tip + sh, butt + sh, w1 * 1.7f, StrokeCap.Round)
    taper(.012f, .66f, listOf(Color(0xFFFFF0D2), Color(0xFFE9CFA0), Color(0xFFAE8A55))); taper(.66f, .99f, listOf(Color(0xFF4A3A33), Color(0xFF1C1412), Color(0xFF070505)))
    for (k in listOf(.70f, .75f, .80f)) taper(k, k + .012f, listOf(Color(0xFFF7E3B5), Color(0xFFC9A35C)))
    taper(.012f, .028f, listOf(Color(0xFFFFF3CF), Color(0xFFD8B46A), Color(0xFF8E6A2A))); drawLine(Color(0xFF3A6FD8), tip - dir * (r * .02f), tip - dir * (r * .16f), w0 * 1.9f)
}

private fun DrawScope.drawSnookerBar(lay: SnookerLayout, power: Float, ready: Boolean, side: Float, follow: Float) {
    val w = lay.bar * .70f; val x = lay.barX - w / 2; val y = lay.pullTop; val h = lay.pullLong; val dim = if (ready) 1f else .55f
    drawRoundRect(Color(0xFF231812).copy(alpha = .88f), Offset(x, y), Size(w, h), CornerRadius(w * .5f)); drawRoundRect(Color(0xFFE9CFA0).copy(alpha = .35f), Offset(x, y), Size(w, h), CornerRadius(w * .5f), style = Stroke(1.5.dp.toPx()))
    val go = h * .62f * power; val inner = w * .66f; val top = y + w * .2f
    if (power > .01f) drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF41D17C), Color(0xFFFFD045), Color(0xFFF2453D)), top, top + h * .62f), Offset(lay.barX - inner / 2, top), Size(inner, go + inner), CornerRadius(inner / 2), alpha = .9f)
    for (i in 1..5) drawLine(Color.White.copy(alpha = .35f * dim), Offset(x + w * .16f, top + h * .62f * i / 5), Offset(x + w * .34f, top + h * .62f * i / 5), 1.5.dp.toPx(), StrokeCap.Round)
    val cx = lay.barX; val t = top + go; val end = min(y + h - w * .12f, t + h * .86f); val cw = w * .14f
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFFFF0D2), Color(0xFFE0C08A), Color(0xFF9C7A45)), cx - cw, cx + cw), Offset(cx - cw * .72f, t), Size(cw * 1.44f, (end - t) * .64f), CornerRadius(cw * .5f), alpha = dim)
    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF4A3A33), Color(0xFF0C0807)), cx - cw, cx + cw), Offset(cx - cw, t + (end - t) * .62f), Size(cw * 2, (end - t) * .38f), CornerRadius(cw * .5f), alpha = dim); drawRoundRect(Color(0xFF3A6FD8), Offset(cx - cw * .72f, t), Size(cw * 1.44f, cw * .7f), CornerRadius(cw * .3f), alpha = dim)
    if (ready && power < .01f) for (i in 0..1) { val yy = top + h * (.40f + .05f * i); drawPath(Path().apply { moveTo(cx - w * .22f, yy); lineTo(cx, yy + w * .16f); lineTo(cx + w * .22f, yy) }, Color.White.copy(alpha = .85f - .3f * i), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    val s = lay.spinAt; val r = lay.spinR; drawCircle(Color(0xFF231812).copy(alpha = .88f), r * 1.2f, s); drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White, .6f to Color(0xFFF3EDDC), 1f to Color(0xFFB9B09A), center = s - Offset(r * .35f, r * .4f), radius = r * 1.6f), r, s, alpha = dim); drawCircle(Color(0xFF3A6FD8), r * .20f, s + Offset(side * r * .66f, -follow * r * .66f), alpha = dim)
}

private fun DrawScope.drawSnookerSpin(lay: SnookerLayout, side: Float, follow: Float) {
    val r = min(size.width, size.height) * .30f; val c = lay.corner + Offset(lay.table.width / 2, lay.table.height / 2); drawRoundRect(Color.Black.copy(alpha = .42f), lay.corner, lay.table, CornerRadius(lay.u * .06f)); drawCircle(Color.Black.copy(alpha = .3f), r * 1.04f, c + Offset(r * .05f, r * .1f))
    drawCircle(com.topgames.ui.SafeBrush.radialGradient(0f to Color.White, .55f to Color(0xFFF6F0E0), 1f to Color(0xFFB4AA94), center = c - Offset(r * .35f, r * .4f), radius = r * 1.6f), r, c)
    for (k in listOf(.35f, .70f)) drawCircle(Color(0xFFB0A58E).copy(alpha = .6f), r * k, c, style = Stroke(1.5.dp.toPx())); drawLine(Color(0xFFB0A58E).copy(alpha = .6f), c - Offset(r * .8f, 0f), c + Offset(r * .8f, 0f), 1.2.dp.toPx()); drawLine(Color(0xFFB0A58E).copy(alpha = .6f), c - Offset(0f, r * .8f), c + Offset(0f, r * .8f), 1.2.dp.toPx())
    val p = c + Offset(side, -follow) * (r * .70f); drawCircle(Color.Black.copy(alpha = .25f), r * .13f, p + Offset(r * .01f, r * .03f)); drawSportBall(p, r * .12f, Color(0xFF3A6FD8))
}

// ==================== HOW TO PLAY AND COVER ====================

private fun DrawScope.snookerCloth() {
    drawRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF34A64E), Color(0xFF186A2D)), center, size.maxDimension * .7f)); val h = size.height * .075f
    drawRect(Brush.verticalGradient(listOf(Color(0xFF6E2E16), Color(0xFF3A1208)), 0f, h), size = Size(size.width, h)); drawRect(Brush.verticalGradient(listOf(Color(0xFF145A26), Color(0xFF2E9A47)), h, h * 1.8f), Offset(0f, h), Size(size.width, h * .8f)); drawLine(Color(0xFF9BE59F).copy(alpha = .55f), Offset(0f, h * 1.8f), Offset(size.width, h * 1.8f), 1.5.dp.toPx())
}
private fun DrawScope.snookerHole(c: Offset, r: Float) { drawCircle(Brush.linearGradient(listOf(Color(0xFFDCD5C8), Color(0xFF6E665B)), c - Offset(r, r), c + Offset(r, r)), r * 1.28f, c); drawCircle(Color(0xFF0B0706), r * 1.08f, c) }
private fun DrawScope.guideSnookerBall(c: Offset, r: Float, b: Int) { drawCircle(Color.Black.copy(alpha = .28f), r, c + Offset(r * .3f, r * .42f)); drawSnookerBall(c, r, b, null) }
private fun DrawScope.guideSnookerCue(tip: Offset, dir: Offset, long: Float, r: Float) { drawLine(Color.Black.copy(alpha = .25f), tip + Offset(r * .5f, r * .7f), tip - dir * long + Offset(r * .5f, r * .7f), r * .6f, StrokeCap.Round); drawLine(Color(0xFFE9CFA0), tip, tip - dir * (long * .66f), r * .42f, StrokeCap.Round); drawLine(Color(0xFF1C1412), tip - dir * (long * .66f), tip - dir * long, r * .62f, StrokeCap.Round); drawLine(Color(0xFF3A6FD8), tip, tip - dir * (r * .2f), r * .44f) }

internal val SnookerGuide = listOf(
    GuidePage("Aim with the ghost ball", "Drag on the table to turn the cue, or tap a ball. The ring shows where the white will touch.", 3.2f) { t, _ ->
        snookerCloth(); val r = size.height * .07f; val hole = Offset(size.width * .86f, size.height * .22f); snookerHole(hole, r * 1.5f); val ball = Offset(size.width * .60f, size.height * .44f); val w = Offset(size.width * .24f, size.height * .74f)
        val n = (hole - ball) / (hole - ball).getDistance(); val ghost = ball - n * (r * 2); val k = glide(t, .4f, 1.6f); val aim = ghost + Offset(r * 1.4f, r * 2.4f) * (1f - k); val dir = (aim - w) / (aim - w).getDistance()
        drawLine(Color.White.copy(alpha = .85f), w + dir * r, aim - dir * r, 2.dp.toPx()); drawCircle(Color.White, r, aim, style = Stroke(2.dp.toPx())); if (k > .95f) drawLine(Color(0xFFFFE27A), ball + n * r, hole - n * r, 3.dp.toPx(), StrokeCap.Round)
        guideSnookerBall(ball, r, 1); guideSnookerBall(w, r, 0); guideSnookerCue(w - dir * (r * 1.7f), dir, r * 12f, r); drawFinger(Offset(size.width * (.70f + .05f * (1 - k)), size.height * (.84f - .10f * k)), r * 2.2f, 1f - glide(t, 1.9f, 2.4f), t > .3f && t < 1.8f)
    },
    GuidePage("Pull the bar to strike", "Pull further for a harder shot. The small white ball on top sets spin.", 3.0f) { t, _ ->
        snookerCloth(); val r = size.height * .07f; val pull = glide(t, .4f, 1.3f) * (if (t > 1.5f) 0f else 1f); val go = (t - 1.5f).coerceAtLeast(0f); val x = size.width * .28f + (go * size.width * .9f).coerceAtMost(size.width * .30f - r * 2); val x2 = size.width * .58f + (go - .30f).coerceAtLeast(0f) * size.width * .7f; val y = size.height * .55f
        if (x2 < size.width * .76f) guideSnookerBall(Offset(x2, y), r, 21); guideSnookerBall(Offset(x, y), r, 0); guideSnookerCue(Offset(size.width * .28f - r * (1.5f + 2.5f * pull) + (if (go > 0) r * .6f else 0f), y), Offset(1f, 0f), r * 12f, r)
        val bw = size.width * .09f; val o = Offset(size.width * .86f, size.height * .18f); val h = size.height * .66f; drawRoundRect(Color(0xFF231812).copy(alpha = .9f), o, Size(bw, h), CornerRadius(bw / 2)); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF41D17C), Color(0xFFFFD045), Color(0xFFF2453D)), o.y, o.y + h), o + Offset(bw * .2f, bw * .2f), Size(bw * .6f, (h - bw * .4f) * (.14f + .66f * pull)), CornerRadius(bw * .3f)); drawFinger(o + Offset(bw * .5f, h * (.12f + .62f * glide(t, .4f, 1.3f))), r * 2.2f, 1f - glide(t, 1.5f, 1.9f), t > .3f && t < 1.5f)
    },
    GuidePage("A red, then a colour", "A red is one point. Then pot any colour: yellow 2 up to black 7. It comes back on its spot.", 3.6f) { t, ink ->
        snookerCloth(); val r = size.height * .062f; val y = size.height * .46f
        for (i in 0..6) { val x = size.width * (.13f + i * .124f); val pop = glide(t, .3f + i * .3f, .5f + i * .3f); guideSnookerBall(Offset(x, y - pop * r * .6f), r * (1f + .18f * pop), if (i == 0) 1 else 15 + i) }
        for (i in 0..6) { val x = size.width * (.13f + i * .124f); val m = ink.measure("${i + 1}", androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = (r * .9f / density).sp / fontScale, fontWeight = FontWeight.Black)); drawText(m, topLeft = Offset(x - m.size.width / 2f, y + r * 1.6f)) }
    },
    GuidePage("Fouls give points away", "Missing the ball on or potting the white gives at least 4 to the other player. Then the colours to the black.", 3.4f) { t, _ ->
        snookerCloth(); val r = size.height * .07f; val hole = Offset(size.width * .80f, size.height * .30f); snookerHole(hole, r * 1.5f); val k = glide(t, .5f, 1.6f); val w = Offset(size.width * .22f, size.height * .72f) + (hole - Offset(size.width * .22f, size.height * .72f)) * k
        if (k < .98f) guideSnookerBall(w, r * (1f - .3f * glide(t, 1.4f, 1.6f)), 0); val a = glide(t, 1.7f, 2.0f); if (a > 0f) { drawCircle(Color(0xFFE23B4E).copy(alpha = a), r * 1.6f, hole, style = Stroke(3.dp.toPx())); drawLine(Color(0xFFE23B4E).copy(alpha = a), hole - Offset(r, r), hole + Offset(r, r), 3.dp.toPx()) }
        guideSnookerBall(Offset(size.width * .55f, size.height * .62f), r, 1)
    }
)

internal fun DrawScope.drawSnookerCover() {
    val h = min(size.width * .86f, size.height * .86f); val c = center; val w = min(size.width * .86f, h * 1.6f); val o = c - Offset(w / 2, h / 2)
    drawRoundRect(Color.Black.copy(alpha = .28f), o + Offset(0f, h * .04f), Size(w, h), CornerRadius(h * .12f)); drawRoundRect(Brush.linearGradient(listOf(Color(0xFF7A3418), Color(0xFF2A0D05)), o, o + Offset(w, h)), o, Size(w, h), CornerRadius(h * .12f))
    drawRoundRect(com.topgames.ui.SafeBrush.radialGradient(listOf(Color(0xFF3AAE52), Color(0xFF15632A)), c, w * .6f), o + Offset(h * .08f, h * .08f), Size(w - h * .16f, h * .84f), CornerRadius(h * .05f))
    snookerHole(o + Offset(w - h * .11f, h * .11f), h * .07f); snookerHole(o + Offset(h * .11f, h * .89f), h * .07f); snookerHole(o + Offset(w / 2, h * .11f), h * .06f)
    val r = h * .062f; val apex = c + Offset(w * .02f, 0f)
    for (row in 0..4) for (i in 0..row) guideSnookerBall(apex + Offset(row * r * 1.74f, (i - row / 2f) * r * 2.02f), r, 1)
    guideSnookerBall(apex - Offset(r * 2.3f, 0f), r, 20); guideSnookerBall(apex + Offset(r * 10.4f, 0f), r, 21); guideSnookerBall(c - Offset(w * .26f, -h * .18f), r * 1.05f, 0)
    guideSnookerCue(c - Offset(w * .26f, -h * .18f) - Offset(r * 1.4f, r * .2f), Offset(.99f, .12f), w * .32f, r * 1.1f)
}
